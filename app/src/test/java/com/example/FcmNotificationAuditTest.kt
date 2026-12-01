package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.notifications.FcmPayloadParser
import com.example.notifications.FcmTokenManager
import com.example.util.LocalNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
}
