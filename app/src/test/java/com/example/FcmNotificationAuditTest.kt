package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WorkspacePreferences
import com.example.notifications.FcmPayloadParser
import com.example.notifications.FcmTokenManager
import com.example.notifications.NotificationDestination
import com.example.util.LocalNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FcmNotificationAuditTest {

    @Test
    fun `parseDataPayload extracts primary and fallback keys with assignment channel`() {
        val payload = FcmPayloadParser.parseDataPayload(
            data = mapOf(
                "notificationId" to "notif_101",
                "workspaceId" to "team_alpha",
                "targetId" to "task_55",
                "notificationType" to "TASK_ASSIGNED",
                "targetType" to "TASK",
                "actorName" to "Admin Priya"
            ),
            fallbackTitle = "New Task Assigned: Ship FCM",
            fallbackBody = "Due today at 6 PM"
        )

        assertNotNull(payload)
        assertEquals("notif_101", payload!!.notificationId)
        assertEquals("team_alpha", payload.teamId)
        assertEquals("task_55", payload.taskId)
        assertEquals("TASK_ASSIGNED", payload.type)
        assertEquals("TASK", payload.targetType)
        assertEquals(FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS, payload.channelId)
        assertEquals("New Task Assigned: Ship FCM", payload.title)
        assertEquals("Due today at 6 PM", payload.body)
    }

    @Test
    fun `extractNavigationTarget parses launcher intent extras from background tap`() {
        val intent = Intent().apply {
            putExtra("teamId", "team_beta")
            putExtra("taskId", "task_900")
            putExtra("type", "TASK_ASSIGNED")
            putExtra("targetType", "TASK")
            putExtra("notificationId", "notif_900")
        }

        val target = FcmPayloadParser.extractNavigationTarget(intent)
        assertNotNull(target)
        assertEquals("team_beta", target!!.teamId)
        assertEquals("task_900", target.taskId)
        assertEquals("TASK_ASSIGNED", target.type)
        assertEquals("TASK", target.targetType)
        assertEquals("notif_900", target.notificationId)
    }

    @Test
    fun `channelIdForType separates assignments approvals and workspace alerts`() {
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS,
            FcmPayloadParser.channelIdForType("TASK_ASSIGNED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS,
            FcmPayloadParser.channelIdForType("SCHEDULED_TASK_PUBLISHED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType("SUBMISSION_APPROVED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType("SUBMISSION_RECEIVED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ALERTS,
            FcmPayloadParser.channelIdForType("ANNOUNCEMENT")
        )
    }

    @Test
    fun `FcmTokenManager hashes raw tokens cleanly and builds schema compliant maps`() {
        val raw = "fcm_token_example_device_1234567890"
        val hash = FcmTokenManager.hashToken(raw)
        assertNotEquals(raw, hash)
        assertTrue(hash.length >= 32)
        assertEquals(hash, FcmTokenManager.hashToken(raw))

        val createMap = FcmTokenManager.buildCreateTokenMap("uid_123", raw, true, "1.0.1")
        assertEquals("uid_123", createMap["userId"])
        assertEquals(raw, createMap["token"])
        assertEquals("ANDROID", createMap["platform"])
        assertEquals(true, createMap["notificationsEnabled"])
        assertEquals("1.0.1", createMap["appVersion"])
    }

    @Test
    fun `ensureChannels registers all required high-importance Android notification channels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LocalNotificationHelper.ensureChannels(context)
        val mgr = context.getSystemService(NotificationManager::class.java)
        val channels = mgr.notificationChannels.associateBy { it.id }

        assertNotNull(channels[FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS])
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            channels[FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS]!!.importance
        )
        assertNotNull(channels[FcmPayloadParser.CHANNEL_ID_APPROVALS])
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            channels[FcmPayloadParser.CHANNEL_ID_APPROVALS]!!.importance
        )
        assertNotNull(channels[FcmPayloadParser.CHANNEL_ID_ALERTS])
    }

    @Test
    fun `WorkspacePreferences persists pending FCM tokens and fast notification toggle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = WorkspacePreferences(context)

        assertTrue(prefs.isNotificationsEnabledFast("uid_fast_1"))
        prefs.saveNotificationsEnabledFast("uid_fast_1", false)
        assertFalse(prefs.isNotificationsEnabledFast("uid_fast_1"))

        prefs.savePendingFcmToken("fcm_pending_token_1234567890")
        assertEquals("fcm_pending_token_1234567890", prefs.consumePendingFcmToken())
        assertNull(prefs.consumePendingFcmToken())
    }

    @Test
    fun `LocalNotificationHelper deduplicates doc IDs persistently and builds teamflow tags`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("teamflow_notif_abc", LocalNotificationHelper.buildNotificationTag(" notif_abc "))
        assertNull(LocalNotificationHelper.buildNotificationTag("  "))

        val uniqueDocId = "notif_dedup_${System.nanoTime()}"
        assertTrue(LocalNotificationHelper.markDocDisplayedIfFresh(context, uniqueDocId))
        assertFalse(LocalNotificationHelper.markDocDisplayedIfFresh(context, uniqueDocId))
    }

    @Test
    fun `channelIdForType maps rejections, assignment updates, and cancellations accurately`() {
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS,
            FcmPayloadParser.channelIdForType("TASK_ASSIGNMENT_UPDATED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType("SUBMISSION_REJECTED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType("CHANGES_REQUESTED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType("TASK_REJECTED")
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ALERTS,
            FcmPayloadParser.channelIdForType("TASK_CANCELLED")
        )
    }

    @Test
    fun `resolveDestination routes notification categories by role and target`() {
        assertEquals(
            NotificationDestination.TASK_DETAIL,
            FcmPayloadParser.resolveDestination("TASK", "TASK_ASSIGNED", "task_12", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.ANNOUNCEMENTS,
            FcmPayloadParser.resolveDestination("ANNOUNCEMENT", "ANNOUNCEMENT", "ann_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.SCHEDULED_TASKS,
            FcmPayloadParser.resolveDestination("SCHEDULED_TASK", "TASK_REMINDER", "sched_1", isAdmin = true)
        )
        assertEquals(
            NotificationDestination.ALERTS_LIST,
            FcmPayloadParser.resolveDestination("SCHEDULED_TASK", "TASK_REMINDER", "sched_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.TEAM_JOIN_REQUESTS,
            FcmPayloadParser.resolveDestination("JOIN_REQUEST", "JOIN_REQUEST_SUBMITTED", "req_1", isAdmin = true)
        )
        assertEquals(
            NotificationDestination.ALERTS_LIST,
            FcmPayloadParser.resolveDestination("JOIN_REQUEST", "JOIN_REQUEST_SUBMITTED", "req_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.WORKSPACE,
            FcmPayloadParser.resolveDestination("TEAM", "ROLE_UPDATED", "team_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.WORKSPACE,
            FcmPayloadParser.resolveDestination("", "OWNERSHIP_TRANSFERRED", "team_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.WORKSPACE,
            FcmPayloadParser.resolveDestination("TEAM", "JOIN_REQUEST_APPROVED", "team_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.WORKSPACE,
            FcmPayloadParser.resolveDestination("TEAM", "JOIN_REQUEST_REJECTED", "team_1", isAdmin = false)
        )
        assertEquals(
            NotificationDestination.UPDATES,
            FcmPayloadParser.resolveDestination("DAILY_UPDATE", "DAILY_UPDATE", "upd_1", isAdmin = true)
        )
        assertEquals(
            NotificationDestination.ALERTS_LIST,
            FcmPayloadParser.resolveDestination("UNKNOWN", "UNKNOWN", "", isAdmin = false)
        )
    }

    @Test
    fun `formatDisplayMessage prefixes sender cleanly without duplicating`() {
        assertEquals(
            "From Admin Priya: Deadline extended to Friday",
            LocalNotificationHelper.formatDisplayMessage("Deadline extended to Friday", "Admin Priya")
        )
        assertEquals(
            "From Admin Priya: Already prefixed",
            LocalNotificationHelper.formatDisplayMessage("From Admin Priya: Already prefixed", "Admin Priya")
        )
        assertEquals(
            "Task cancelled by owner",
            LocalNotificationHelper.formatDisplayMessage("Task cancelled by owner", "ISSAC TEAM TASK MANAGEMENT")
        )
    }
}
