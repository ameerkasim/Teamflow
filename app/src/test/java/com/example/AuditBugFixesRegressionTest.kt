package com.example

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.findActivity
import com.example.data.local.CachedTaskEntity
import com.example.data.local.TeamFlowLocalDatabase
import com.example.data.firebase.UiState
import com.example.data.model.ScheduleStatus
import com.example.data.model.ScheduledTaskItem
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.WorkspaceSharedFile
import com.example.data.repository.computeScheduledPublishDates
import com.example.data.repository.filterDuePendingScheduledTasks
import com.example.data.repository.recoverSharedFilesPermissionDenied
import com.example.ui.components.validateTaskEditorInput
import com.example.util.AttachmentHelper
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditBugFixesRegressionTest {

    @Test
    fun `cached task dao isolates cache by user and prunes deleted tasks`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TeamFlowLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.cachedTaskDao()
            val task1 = TaskItem(id = "t1", teamId = "team_1", title = "Audit Task 1", status = TaskStatus.ASSIGNED.name)
            val task2 = TaskItem(id = "t2", teamId = "team_1", title = "Audit Task 2", status = TaskStatus.IN_PROGRESS.name)

            dao.replaceTasksForTeamAndUser(
                teamId = "team_1",
                cachedForUid = "uid_admin",
                tasks = listOf(
                    CachedTaskEntity.fromTaskItem(task1, cachedForUid = "uid_admin"),
                    CachedTaskEntity.fromTaskItem(task2, cachedForUid = "uid_admin")
                )
            )

            assertEquals(2, dao.getTasksForTeamAndUser("team_1", "uid_admin").size)
            assertTrue(dao.getTasksForTeamAndUser("team_1", "uid_other_member").isEmpty())

            // Simulate task2 deletion in Firestore
            dao.replaceTasksForTeamAndUser(
                teamId = "team_1",
                cachedForUid = "uid_admin",
                tasks = listOf(CachedTaskEntity.fromTaskItem(task1, cachedForUid = "uid_admin"))
            )
            val remaining = dao.getTasksForTeamAndUser("team_1", "uid_admin")
            assertEquals(1, remaining.size)
            assertEquals("t1", remaining.first().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `cached task entity preserves multiple description image urls containing commas`() {
        val url1 = "https://firebasestorage.googleapis.com/v0/b/app/o/a%2Cb.jpg?alt=media&token=abc,123"
        val url2 = "https://firebasestorage.googleapis.com/v0/b/app/o/second.png?alt=media&token=xyz"
        val original = TaskItem(
            id = "t_multi_url",
            teamId = "team_1",
            title = "Multi Photo Task",
            priority = TaskPriority.MEDIUM.name,
            status = TaskStatus.ASSIGNED.name,
            descriptionImageUrls = listOf(url1, url2)
        )

        val restored = CachedTaskEntity.fromTaskItem(original, cachedForUid = "u1").toTaskItem()
        assertEquals(listOf(url1, url2), restored.descriptionImageUrls)
    }

    @Test
    fun `attachment helper handles remote voice memo urls without base64 crash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val voiceUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/memo.3gp?alt=media"
        val attachment = TaskAttachment(
            id = "att_voice_1",
            taskId = "task_1",
            teamId = "team_1",
            fileName = "voice_memo_1.3gp",
            mimeType = "audio/3gpp",
            sizeBytes = 2048L,
            previewBase64 = voiceUrl
        )

        assertNull(AttachmentHelper.decodeBase64Bitmap(voiceUrl))
        assertNull(AttachmentHelper.resolveAttachmentFile(context, attachment))

        val viewResult = AttachmentHelper.openOrShareAttachment(context, attachment, shareOnly = false)
        assertTrue(viewResult.isSuccess)
        val appShadow = shadowOf(context as Application)
        val viewIntent = appShadow.nextStartedActivity
        assertNotNull(viewIntent)
        assertEquals(Intent.ACTION_VIEW, viewIntent.action)
        assertEquals(Uri.parse(voiceUrl), viewIntent.data)

        val shareResult = AttachmentHelper.openOrShareAttachment(context, attachment, shareOnly = true)
        assertTrue(shareResult.isSuccess)
        val shareChooser = appShadow.nextStartedActivity
        assertNotNull(shareChooser)
        assertEquals(Intent.ACTION_CHOOSER, shareChooser.action)
    }

    @Test
    fun `attachment helper rejects streams over 10MB limit before exhausting memory`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "com.example.test.oversize"
        Robolectric.buildContentProvider(OversizeFakeProvider::class.java).create(authority)

        val uri = Uri.parse("content://$authority/huge.pdf")
        val result = AttachmentHelper.prepareFromUri(context, uri)
        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("10 MB"))
    }

    @Test
    fun `validateTaskEditorInput enforces firestore task schema constraints`() {
        val valid = validateTaskEditorInput(
            title = "  Ship Release Build  ",
            selectedAssigneeCount = 2,
            startDate = "2026-12-01",
            dueDate = "2026-12-05",
            dueTime = "",
            estimatedHoursText = "8.5",
            tagsText = "android, release, qa"
        )
        assertNull(valid.error)
        assertEquals("Ship Release Build", valid.cleanTitle)
        assertEquals("18:00", valid.cleanDueTime)
        assertEquals(8.5, valid.parsedHours, 0.001)
        assertEquals(listOf("android", "release", "qa"), valid.cleanTags)

        assertNotNull(
            validateTaskEditorInput("A", 1, "2026-12-01", "2026-12-05", "18:00", "2", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 0, "2026-12-01", "2026-12-05", "18:00", "2", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026", "2026-12-05", "18:00", "2", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12", "18:00", "2", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "9", "2", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "18:00", "-1", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "18:00", "501", "").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "18:00", "abc", "").error
        )
        assertNotNull(
            validateTaskEditorInput(
                "Valid",
                1,
                "2026-12-01",
                "2026-12-05",
                "18:00",
                "2",
                "1,2,3,4,5,6,7,8,9,10,11"
            ).error
        )
    }

    @Test
    fun `findActivity unwraps nested ContextWrapper and returns null for application context`() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val themed = ContextThemeWrapper(activity, android.R.style.Theme_Material_Light)
        val nested = ContextWrapper(themed)

        assertSame(activity, nested.findActivity())
        assertNull(ApplicationProvider.getApplicationContext<Context>().findActivity())
    }

    @Test
    fun `manifest default notification icon uses monochrome vector drawable`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_notification_ttm))

        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        val iconRes = appInfo.metaData.getInt("com.google.firebase.messaging.default_notification_icon")
        assertEquals(R.drawable.ic_notification_ttm, iconRes)
    }

    @Test
    fun `scheduled task reminder filter only selects due PENDING tasks`() {
        val nowMillis = 1_764_800_000_000L
        val duePending = ScheduledTaskItem(
            id = "s_due",
            title = "Due Task",
            status = ScheduleStatus.PENDING,
            scheduledPublishAtMillis = nowMillis - 10_000L
        )
        val futurePending = ScheduledTaskItem(
            id = "s_future",
            title = "Future Task",
            status = ScheduleStatus.PENDING,
            scheduledPublishAtMillis = nowMillis + 60_000L
        )
        val duePublished = ScheduledTaskItem(
            id = "s_pub",
            title = "Already Published",
            status = ScheduleStatus.PUBLISHED,
            scheduledPublishAtMillis = nowMillis - 10_000L
        )
        val dueCancelled = ScheduledTaskItem(
            id = "s_cancel",
            title = "Cancelled",
            status = ScheduleStatus.CANCELLED,
            scheduledPublishAtMillis = nowMillis - 10_000L
        )

        val result = filterDuePendingScheduledTasks(
            listOf(duePending, futurePending, duePublished, dueCancelled),
            nowMillis = nowMillis
        )
        assertEquals(listOf("s_due"), result.map { it.id })
    }

    @Test
    fun `computeScheduledPublishDates handles IST date rollover and explicit dueDate fallback`() {
        // 2026-12-03 20:15 UTC == 2026-12-04 01:45 IST
        val nowMillis = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(2026, java.util.Calendar.DECEMBER, 3, 20, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val durationBased = computeScheduledPublishDates(
            nowMillis = nowMillis,
            dueDurationHours = 48.0,
            dueDate = "",
            dueTime = ""
        )
        assertEquals("2026-12-04", durationBased.startDate)
        assertEquals("2026-12-06", durationBased.dueDate)
        assertEquals("01:45", durationBased.dueTime)
        assertEquals(nowMillis + 48L * 3_600_000L, durationBased.deadlineMillis)

        val explicitFallback = computeScheduledPublishDates(
            nowMillis = nowMillis,
            dueDurationHours = null,
            dueDate = "2026-12-10",
            dueTime = "17:30"
        )
        assertEquals("2026-12-04", explicitFallback.startDate)
        assertEquals("2026-12-10", explicitFallback.dueDate)
        assertEquals("17:30", explicitFallback.dueTime)
        assertEquals(
            IstTime.parseIstDateTimeToMillis("2026-12-10", "17:30"),
            explicitFallback.deadlineMillis
        )
    }

    @Test
    fun `invite token helper accepts firebase hosting domains while preserving teamflow web host`() {
        assertEquals("teamflow.app", InviteTokenHelper.WEB_LINK_HOST)
        val rawToken = "ValidToken1234567890_AbCd"
        val webAppUrl = "https://gen-lang-client-0654512471.web.app/invite?token=$rawToken"
        val firebaseAppUrl = "https://gen-lang-client-0654512471.firebaseapp.com/invite?token=$rawToken"

        assertTrue(InviteTokenHelper.isTeamFlowInviteUrl(webAppUrl))
        assertTrue(InviteTokenHelper.isTeamFlowInviteUrl(firebaseAppUrl))
        assertEquals(rawToken, InviteTokenHelper.extractTokenFromInput(webAppUrl))
        assertEquals(rawToken, InviteTokenHelper.extractTokenFromInput(firebaseAppUrl))
    }

    @Test
    fun `shared files permission denied recovers to empty list without failing workspace combine while preserving core errors`() = runBlocking {
        val permissionDenied = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val rawSharedFilesFlow = flow<List<WorkspaceSharedFile>> {
            throw permissionDenied
        }
        val tasksFlow = flowOf(
            listOf(TaskItem(id = "t1", teamId = "team_1", title = "Assigned Task"))
        )

        // Reproduce v1.0.4 failure: without recovery, combine fails entire workspace load with PERMISSION_DENIED
        val brokenState = combine(tasksFlow, rawSharedFilesFlow) { tasks, files ->
            UiState.Success(tasks.size to files.size) as UiState<Pair<Int, Int>>
        }.catch { err ->
            emit(UiState.Error(err.message.orEmpty()))
        }.first()
        assertTrue(brokenState is UiState.Error)
        assertTrue((brokenState as UiState.Error).message.contains("Missing or insufficient permissions"))

        // Verify fix: with recoverSharedFilesPermissionDenied, Admin/Member workspace combine succeeds
        var loggedException: FirebaseFirestoreException? = null
        val fixedSharedFilesFlow = rawSharedFilesFlow.recoverSharedFilesPermissionDenied { err ->
            loggedException = err
        }
        val recoveredState = combine(tasksFlow, fixedSharedFilesFlow) { tasks, files ->
            UiState.Success(tasks.size to files.size) as UiState<Pair<Int, Int>>
        }.catch { err ->
            emit(UiState.Error(err.message.orEmpty()))
        }.first()
        assertTrue(recoveredState is UiState.Success)
        assertEquals(1 to 0, (recoveredState as UiState.Success).data)
        assertNotNull(loggedException)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, loggedException?.code)

        // Non-shared-files core permission errors must still propagate (security boundary preserved)
        val failingTasksFlow = flow<List<TaskItem>> { throw permissionDenied }
        val coreErrorState = combine(failingTasksFlow, fixedSharedFilesFlow) { tasks, files ->
            UiState.Success(tasks.size to files.size) as UiState<Pair<Int, Int>>
        }.catch { err ->
            emit(UiState.Error(err.message.orEmpty()))
        }.first()
        assertTrue(coreErrorState is UiState.Error)
        assertFalse((coreErrorState as UiState.Error).message.isBlank())
    }

    @Test
    fun `firebase named database id and app identity match production configuration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            "ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41",
            context.getString(R.string.firestore_database_id)
        )
        assertEquals("com.aistudio.teamflow.kxmpzq", BuildConfig.APPLICATION_ID)
        assertEquals(13, BuildConfig.VERSION_CODE)
        assertEquals("1.1.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun `validateTaskEditorInput supports optional maxPointsOverride and PointsCalculator formats obtained over total`() {
        val blankOverride = validateTaskEditorInput(
            title = "Auto Points Task",
            selectedAssigneeCount = 1,
            startDate = "2026-12-01",
            dueDate = "2026-12-05",
            dueTime = "18:00",
            estimatedHoursText = "4",
            tagsText = "sprint1, ui",
            maxPointsText = ""
        )
        assertNull(blankOverride.error)
        assertNull(blankOverride.parsedMaxPointsOverride)
        assertEquals(listOf("sprint1", "ui"), blankOverride.cleanTags)

        val validOverride = validateTaskEditorInput(
            title = "Manual Marks Task",
            selectedAssigneeCount = 1,
            startDate = "2026-12-01",
            dueDate = "2026-12-05",
            dueTime = "18:00",
            estimatedHoursText = "4",
            tagsText = "exam",
            maxPointsText = "50"
        )
        assertNull(validOverride.error)
        assertEquals(50.0, validOverride.parsedMaxPointsOverride ?: 0.0, 0.001)

        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "18:00", "4", "", maxPointsText = "0").error
        )
        assertNotNull(
            validateTaskEditorInput("Valid", 1, "2026-12-01", "2026-12-05", "18:00", "4", "", maxPointsText = "10001").error
        )

        assertEquals("— / 100 pts", PointsCalculator.formatObtainedOverTotal(null, 100.0))
        assertEquals("42.5 / 50 pts", PointsCalculator.formatObtainedOverTotal(42.5, 50.0))

        val pendingWithMarks = TaskAssignment(
            id = "t1_m1",
            taskId = "t1",
            memberUid = "m1",
            approvalStatus = SubmissionReviewStatus.PENDING.name,
            obtainedMarks = 38.0,
            finalPoints = 0.0
        )
        assertEquals(38.0, PointsCalculator.effectiveObtainedMarks(pendingWithMarks) ?: -1.0, 0.001)

        val pendingSubmissionWithMarks = TaskSubmission(
            id = "sub1",
            taskId = "t1",
            memberUid = "m1",
            reviewStatus = SubmissionReviewStatus.PENDING.name,
            obtainedMarks = 44.0
        )
        assertEquals(44.0, PointsCalculator.effectiveObtainedMarks(pendingSubmissionWithMarks, null) ?: -1.0, 0.001)
    }

    class OversizeFakeProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
                addRow(arrayOf<Any>("huge.pdf", 11L * 1024L * 1024L))
            }
        }

        override fun getType(uri: Uri): String = "application/pdf"

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int = 0

        override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
            return null
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            return null
        }
    }
}
