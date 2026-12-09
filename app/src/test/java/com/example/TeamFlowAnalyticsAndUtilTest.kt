package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AccountStatus
import com.example.data.model.AnnouncementPriority
import com.example.data.model.ApprovalHistory
import com.example.data.model.DailyUpdate
import com.example.data.model.MemberRole
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TeamMember
import com.example.data.firebase.FirebaseStorageHelper
import com.example.notifications.FcmPayloadParser
import com.example.notifications.FcmTokenManager
import com.example.util.AnalyticsCalculator
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.data.model.PointTransaction
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskSubmission
import androidx.core.content.FileProvider
import com.example.data.local.CachedTaskEntity
import com.example.data.local.TeamFlowLocalDatabase
import com.example.ui.screens.filterTasksForList
import com.example.ui.screens.matchesGlobalSearch
import com.example.data.model.ReportType
import com.example.data.model.Team
import com.example.data.model.WorkPreviewItem
import com.example.data.model.WorkspaceType
import com.example.util.LeaderboardPeriod
import com.example.util.LocalNotificationHelper
import com.example.util.OfficeReportGenerator
import com.example.util.PdfReportGenerator
import com.example.util.PointsCalculator
import com.example.util.ProfileFieldHelper
import com.example.util.ProofGridFilter
import com.example.util.WorkPreviewFilter
import com.google.firebase.Timestamp
import java.io.File
import java.util.Date
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TeamFlowAnalyticsAndUtilTest {

    @Test
    fun `ist timezone and monday to sunday week range are consistent`() {
        assertEquals("Asia/Kolkata", IstTime.timeZone.id)
        val week = IstTime.weekDatesMondayToSunday(0)
        assertEquals(7, week.size)
        assertTrue(week.first() <= week.last())
        assertEquals("Mon", IstTime.shortDayLabel(week.first()))
        assertEquals("Sun", IstTime.shortDayLabel(week.last()))
    }

    @Test
    fun `overdue logic ignores approved cancelled and archived tasks`() {
        val pastDue = IstTime.daysAgoDate(3)
        val approved = TaskItem(id = "1", status = TaskStatus.APPROVED.name, dueDate = pastDue)
        val cancelled = TaskItem(id = "2", status = TaskStatus.CANCELLED.name, dueDate = pastDue)
        val archived = TaskItem(id = "3", status = TaskStatus.IN_PROGRESS.name, dueDate = pastDue, archived = true)
        val activeOverdue = TaskItem(id = "4", status = TaskStatus.IN_PROGRESS.name, dueDate = pastDue)

        assertFalse(IstTime.isTaskOverdue(approved))
        assertFalse(IstTime.isTaskOverdue(cancelled))
        assertFalse(IstTime.isTaskOverdue(archived))
        assertTrue(IstTime.isTaskOverdue(activeOverdue))
    }

    @Test
    fun `analytics completion rate counts only approved tasks among non cancelled`() {
        val members = listOf(
            TeamMember(uid = "u1", displayName = "Aarav", role = MemberRole.ADMIN.name, accountStatus = AccountStatus.ACTIVE.name),
            TeamMember(uid = "u2", displayName = "Diya", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name)
        )
        val futureDue = IstTime.daysFromNowDate(5)
        val pastDue = IstTime.daysAgoDate(2)
        val tasks = listOf(
            TaskItem(id = "t1", status = TaskStatus.APPROVED.name, assigneeUids = listOf("u2"), dueDate = futureDue, loggedHours = 4.0),
            TaskItem(id = "t2", status = TaskStatus.SUBMITTED.name, assigneeUids = listOf("u2"), dueDate = futureDue, loggedHours = 2.0),
            TaskItem(id = "t3", status = TaskStatus.IN_PROGRESS.name, assigneeUids = listOf("u2"), dueDate = pastDue, loggedHours = 1.5),
            TaskItem(id = "t4", status = TaskStatus.CANCELLED.name, assigneeUids = listOf("u2"), dueDate = pastDue)
        )

        val snapshot = AnalyticsCalculator.computeTeamAnalytics(members, tasks)
        assertEquals(2, snapshot.totalMembers)
        assertEquals(4, snapshot.totalTasks)
        assertEquals(1, snapshot.approvedCount)
        assertEquals(1, snapshot.pendingApprovalCount)
        assertEquals(1, snapshot.overdueCount)
        // 1 approved out of 3 non-cancelled tasks = 33%
        assertEquals(33, snapshot.completionRatePercent)

        val updates = listOf(
            DailyUpdate(id = "d1", memberUid = "u2", date = IstTime.todayDate(), completedToday = "API work", hoursWorked = 6.5)
        )
        val approvals = listOf(
            ApprovalHistory(id = "a1", memberUid = "u2", decision = SubmissionReviewStatus.REJECTED.name)
        )
        val perf = AnalyticsCalculator.computeMemberPerformance(members, tasks, updates, approvals)
        val diya = perf.first { it.memberUid == "u2" }
        assertEquals(3, diya.assignedCount)
        assertEquals(1, diya.approvedCount)
        assertEquals(1, diya.rejectionCount)
        assertEquals(1, diya.dailyUpdatesCount)
        assertEquals(7.5, diya.totalHoursLogged, 0.01)
    }

    @Test
    fun `safe enum deserializers fall back cleanly on unknown strings`() {
        assertEquals(TaskStatus.ASSIGNED, TaskStatus.fromRaw("UNKNOWN_STATUS"))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromRaw(null))
        assertEquals(MemberRole.MEMBER, MemberRole.fromRaw("SUPERADMIN"))
        assertEquals(SubmissionReviewStatus.PENDING, SubmissionReviewStatus.fromRaw("INVALID"))
        assertEquals(AnnouncementPriority.NORMAL, AnnouncementPriority.fromRaw("CRITICAL"))
    }

    @Test
    fun `fileprovider resolves report pdf uri in cache reports directory`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val samplePdf = File(reportsDir, "weekly_team_test.pdf").apply {
            writeBytes("%PDF-1.4\n".toByteArray())
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            samplePdf
        )
        assertEquals("${context.packageName}.fileprovider", uri.authority)
        assertTrue(uri.toString().endsWith(".pdf"))
        val readBack = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        assertTrue(readBack != null && String(readBack).startsWith("%PDF-"))
        assertEquals("512 B", AttachmentHelper.formatSize(512L))
        assertEquals("2 KB", AttachmentHelper.formatSize(2048L))

        val cameraUriRes = FirebaseStorageHelper.createCameraTempImageUri(context)
        assertTrue(cameraUriRes.isSuccess)
        val cameraUri = cameraUriRes.getOrThrow()
        assertEquals("${context.packageName}.fileprovider", cameraUri.authority)
        assertTrue(cameraUri.toString().contains("teamflow_camera"))
    }

    @Test
    fun `time based points formula calculates max points and auto earned points across durations`() {
        val start = 1_700_000_000_000L
        val hour = 3_600_000L

        assertEquals(6.0, PointsCalculator.calculateMaxPoints(start, start + 12 * hour), 0.001)
        assertEquals(12.0, PointsCalculator.calculateMaxPoints(start, start + 24 * hour), 0.001)
        assertEquals(24.0, PointsCalculator.calculateMaxPoints(start, start + 48 * hour), 0.001)
        assertEquals(36.0, PointsCalculator.calculateMaxPoints(start, start + 72 * hour), 0.001)

        // 24h task -> 12.0 max points; submitted 4h after assignment -> 12 - (4 * 0.5) = 10.0
        assertEquals(10.0, PointsCalculator.calculateAutoEarnedPoints(start, start + 24 * hour, start + 4 * hour), 0.001)
        // Continuous fractional hours: 2.5h elapsed -> 12 - 1.25 = 10.75
        assertEquals(10.75, PointsCalculator.calculateAutoEarnedPoints(start, start + 24 * hour, start + (2.5 * hour).toLong()), 0.001)
        // Submitted at or after deadline -> 0.0 auto points (0 floor)
        assertEquals(0.0, PointsCalculator.calculateAutoEarnedPoints(start, start + 24 * hour, start + 24 * hour), 0.001)
        assertEquals(0.0, PointsCalculator.calculateAutoEarnedPoints(start, start + 24 * hour, start + 30 * hour), 0.001)
    }

    @Test
    fun `leaderboard excludes admins and deactivated members and filters period windows`() {
        val members = listOf(
            TeamMember(uid = "admin1", displayName = "Leader", role = MemberRole.ADMIN.name, accountStatus = AccountStatus.ACTIVE.name),
            TeamMember(uid = "m1", displayName = "Rohan", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name),
            TeamMember(uid = "m2", displayName = "Meera", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name),
            TeamMember(uid = "m3", displayName = "Inactive", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.DEACTIVATED.name)
        )
        // Fixed reference Wednesday 12:00 IST in current week
        val (weekStart, _) = IstTime.currentWeekRangeMillisIst()
        val inWeekMillis = weekStart + (2 * 3_600_000L)
        val (monthStart, _) = IstTime.currentMonthRangeMillisIst()
        val oldMonthMillis = monthStart - (10L * 24L * 3_600_000L)

        val txs = listOf(
            PointTransaction(id = "t1_m1", taskId = "t1", memberUid = "m1", memberName = "Rohan", autoPoints = 10.0, finalPoints = 10.0, awardedAtMillis = inWeekMillis),
            PointTransaction(id = "t2_m1", taskId = "t2", memberUid = "m1", memberName = "Rohan", autoPoints = 8.0, manualAdjustedPoints = 11.0, finalPoints = 11.0, awardedAtMillis = oldMonthMillis),
            PointTransaction(id = "t1_m2", taskId = "t1", memberUid = "m2", memberName = "Meera", autoPoints = 12.0, finalPoints = 12.0, awardedAtMillis = inWeekMillis),
            PointTransaction(id = "t1_admin1", taskId = "t1", memberUid = "admin1", memberName = "Leader", autoPoints = 50.0, finalPoints = 50.0, awardedAtMillis = inWeekMillis)
        )

        val lifetime = PointsCalculator.computeLeaderboard(LeaderboardPeriod.LIFETIME, txs, members)
        assertEquals(listOf("m1", "m2"), lifetime.map { it.memberUid })
        assertEquals(21.0, lifetime.first().totalPoints, 0.001)
        assertEquals(3.0, lifetime.first().adjustmentDeltaTotal, 0.001)

        val weekly = PointsCalculator.computeLeaderboard(LeaderboardPeriod.WEEKLY, txs, members)
        assertEquals(listOf("m2", "m1"), weekly.map { it.memberUid })
        assertEquals(12.0, weekly.first().totalPoints, 0.001)
        assertEquals(10.0, weekly[1].totalPoints, 0.001)

        val activeNonAdmin = members.filter { it.parsedRole == MemberRole.MEMBER && it.parsedStatus == AccountStatus.ACTIVE }
        assertEquals(listOf("m1", "m2"), activeNonAdmin.map { it.uid })
    }

    @Test
    fun `task category summary and pdf payload handle submitted and missing members cleanly`() {
        val start = 1_700_000_000_000L
        val hour = 3_600_000L
        val task = TaskItem(
            id = "task1",
            teamId = "team1",
            title = "API Integration",
            category = "Backend",
            assigneeUids = listOf("m1", "m2"),
            assigneeNames = listOf("Rohan", "Meera"),
            assignedAtMillis = start,
            deadlineAtMillis = start + 24 * hour,
            maxPoints = 12.0
        )
        val members = listOf(
            TeamMember(uid = "m1", displayName = "Rohan", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name),
            TeamMember(uid = "m2", displayName = "Meera", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name)
        )
        val sub = TaskSubmission(
            id = "sub1",
            taskId = "task1",
            memberUid = "m1",
            memberName = "Rohan",
            workCompleted = "Integrated REST endpoints",
            submittedAtMillis = start + 2 * hour,
            autoCalculatedPoints = 11.0,
            reviewStatus = SubmissionReviewStatus.APPROVED.name,
            reviewFeedback = "Clean work"
        )
        val att = TaskAttachment(
            id = "att1",
            taskId = "task1",
            uploaderUid = "m1",
            fileName = "proof.pdf"
        )
        val assignments = listOf(
            TaskAssignment(
                id = "task1_m1",
                taskId = "task1",
                memberUid = "m1",
                memberName = "Rohan",
                workStatus = "APPROVED",
                submissionStatus = "SUBMITTED",
                submissionCount = 1L,
                firstSubmittedAtMillis = start + 2 * hour,
                lastSubmittedAtMillis = start + 2 * hour,
                timeTakenMillis = 2 * hour,
                maxPoints = 12.0,
                autoPoints = 11.0,
                finalPoints = 11.0,
                approvalStatus = SubmissionReviewStatus.APPROVED.name,
                latestFeedback = "Clean work",
                proofCount = 1L
            )
        )

        val summaries = PointsCalculator.computeTaskCategorySummaries(
            tasks = listOf(task),
            storedAssignments = assignments,
            submissions = listOf(sub),
            attachments = listOf(att),
            members = members,
            pointTransactions = emptyList()
        )
        assertEquals(1, summaries.size)
        val s = summaries.first()
        assertEquals(2, s.totalAssignedMembers)
        assertEquals(1, s.submittedCount)
        assertEquals(1, s.approvedCount)
        assertEquals(11.0, s.totalFinalizedPointsEarned, 0.001)

        val payload = PdfReportGenerator.buildTaskReportPayload(s, listOf(sub), listOf(att))
        assertEquals(2, payload.rows.size)
        assertEquals("Integrated REST endpoints", payload.rows[0].responseMessage)
        assertEquals("Not Submitted", payload.rows[1].submissionTimeLabel)
        assertEquals("No proof uploaded", payload.rows[1].proofSummary)
    }

    @Test
    fun `attachment helper supports jpg png webp pdf doc docx and mp4 mime types`() {
        assertTrue(AttachmentHelper.isMimeAllowed("image/jpeg"))
        assertTrue(AttachmentHelper.isMimeAllowed("image/png"))
        assertTrue(AttachmentHelper.isMimeAllowed("image/webp"))
        assertTrue(AttachmentHelper.isMimeAllowed("application/pdf"))
        assertTrue(AttachmentHelper.isMimeAllowed("application/msword"))
        assertTrue(AttachmentHelper.isMimeAllowed("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertTrue(AttachmentHelper.isMimeAllowed("video/mp4"))
        assertFalse(AttachmentHelper.isMimeAllowed("application/x-msdownload"))
    }

    @Test
    fun `global task search filters by title assignee priority and multi token queries`() {
        val members = listOf(
            TeamMember(uid = "u1", displayName = "Rohan Verma", email = "rohan@team.dev", role = MemberRole.MEMBER.name),
            TeamMember(uid = "u2", displayName = "Meera Nair", email = "meera@team.dev", role = MemberRole.MEMBER.name)
        )
        val task1 = TaskItem(
            id = "t1",
            title = "Payment Gateway Audit",
            priority = TaskPriority.HIGH.name,
            status = TaskStatus.IN_PROGRESS.name,
            assigneeUids = listOf("u1"),
            assigneeNames = listOf("Rohan Verma"),
            dueDate = "2099-12-01"
        )
        val task2 = TaskItem(
            id = "t2",
            title = "Onboarding Copy Polish",
            priority = TaskPriority.URGENT.name,
            status = TaskStatus.ASSIGNED.name,
            assigneeUids = listOf("u2"),
            assigneeNames = emptyList(),
            dueDate = "2099-12-02"
        )
        val task3 = TaskItem(
            id = "t3",
            title = "Archive Migration",
            priority = TaskPriority.LOW.name,
            status = TaskStatus.APPROVED.name,
            assigneeUids = listOf("u1"),
            assigneeNames = listOf("Rohan Verma"),
            archived = true,
            dueDate = "2099-12-03"
        )
        val allTasks = listOf(task1, task2, task3)

        assertTrue(task1.matchesGlobalSearch("gateway", members))
        assertTrue(task1.matchesGlobalSearch("rohan", members))
        assertTrue(task1.matchesGlobalSearch("high", members))
        assertTrue(task1.matchesGlobalSearch("rohan high", members))
        assertFalse(task1.matchesGlobalSearch("urgent", members))
        assertTrue(task2.matchesGlobalSearch("meera", members))

        val byPriority = filterTasksForList(
            tasks = allTasks,
            members = members,
            selectedStatusTab = "ALL",
            searchQuery = "urgent",
            selectedPriorityFilter = null,
            selectedMemberFilter = null,
            showArchived = false,
            sortBy = "DUE_DATE"
        )
        assertEquals(listOf("t2"), byPriority.map { it.id })

        val byAssigneeAndTitle = filterTasksForList(
            tasks = allTasks,
            members = members,
            selectedStatusTab = "ALL",
            searchQuery = "rohan payment",
            selectedPriorityFilter = null,
            selectedMemberFilter = null,
            showArchived = false,
            sortBy = "DUE_DATE"
        )
        assertEquals(listOf("t1"), byAssigneeAndTitle.map { it.id })
    }

    @Test
    fun `fcm payload parser routes task assignment and approval notifications accurately`() {
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS,
            FcmPayloadParser.channelIdForType(FcmPayloadParser.TYPE_TASK_ASSIGNED)
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType(FcmPayloadParser.TYPE_SUBMISSION_APPROVED)
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_APPROVALS,
            FcmPayloadParser.channelIdForType(FcmPayloadParser.TYPE_TASK_APPROVED)
        )
        assertEquals(
            FcmPayloadParser.CHANNEL_ID_ALERTS,
            FcmPayloadParser.channelIdForType("GENERAL_ALERT")
        )

        val assignedPayload = FcmPayloadParser.parseDataPayload(
            data = mapOf(
                "notificationId" to "notif_101",
                "teamId" to "team_abc",
                "taskId" to "task_xyz",
                "type" to FcmPayloadParser.TYPE_TASK_ASSIGNED,
                "targetType" to "TASK",
                "title" to "New Task Assigned: Ship FCM",
                "body" to "Priority: HIGH • Due 2026-12-02",
                "actorName" to "Lead"
            )
        )
        assertNotNull(assignedPayload)
        assertEquals("team_abc", assignedPayload!!.teamId)
        assertEquals("task_xyz", assignedPayload.taskId)
        assertEquals(FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS, assignedPayload.channelId)

        val tapIntent = Intent().apply {
            putExtra(FcmPayloadParser.EXTRA_TEAM_ID, "team_abc")
            putExtra(FcmPayloadParser.EXTRA_TASK_ID, "task_xyz")
            putExtra(FcmPayloadParser.EXTRA_TYPE, FcmPayloadParser.TYPE_SUBMISSION_APPROVED)
            putExtra(FcmPayloadParser.EXTRA_TARGET_TYPE, "TASK")
            putExtra(FcmPayloadParser.EXTRA_NOTIFICATION_ID, "notif_202")
        }
        val target = FcmPayloadParser.extractNavigationTarget(tapIntent)
        assertNotNull(target)
        assertEquals("team_abc", target!!.teamId)
        assertEquals("task_xyz", target.taskId)
        assertEquals("notif_202", target.notificationId)
        assertNull(FcmPayloadParser.extractNavigationTarget(Intent()))
    }

    @Test
    fun `fcm token manager hashes tokens safely and creates rules compliant payloads`() {
        val hash = FcmTokenManager.hashToken("sample_fcm_registration_token_abc123")
        assertEquals(64, hash.length)
        assertTrue(hash.matches(Regex("^[a-f0-9]{64}$")))

        val createMap = FcmTokenManager.buildCreateTokenMap(
            uid = "user_1",
            token = "sample_fcm_registration_token_abc123",
            notificationsEnabled = true,
            appVersion = "1.0"
        )
        assertEquals("user_1", createMap["userId"])
        assertEquals("ANDROID", createMap["platform"])
        assertEquals(true, createMap["notificationsEnabled"])
        assertTrue(createMap.containsKey("createdAt"))
        assertTrue(createMap.containsKey("updatedAt"))

        val updateMap = FcmTokenManager.buildUpdateTokenMap(
            token = "sample_fcm_registration_token_abc123",
            notificationsEnabled = false,
            appVersion = "1.0"
        )
        assertFalse(updateMap.containsKey("userId"))
        assertFalse(updateMap.containsKey("createdAt"))
        assertEquals(false, updateMap["notificationsEnabled"])
    }

    @Test
    fun `local notification helper registers assignment approval and alert channels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LocalNotificationHelper.ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        assertNotNull(manager)
        assertNotNull(manager!!.getNotificationChannel(FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS))
        assertNotNull(manager.getNotificationChannel(FcmPayloadParser.CHANNEL_ID_APPROVALS))
        assertNotNull(manager.getNotificationChannel(FcmPayloadParser.CHANNEL_ID_ALERTS))
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            manager.getNotificationChannel(FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS).importance
        )
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            manager.getNotificationChannel(FcmPayloadParser.CHANNEL_ID_APPROVALS).importance
        )
    }

    @Test
    fun `30 day productivity analytics buckets completed vs pending tasks and excludes cancelled or archived`() {
        val anchorToday = "2026-11-27"
        val dayMinus1 = "2026-11-26"
        val dayMinus5 = "2026-11-22"
        val futureDue = "2026-12-03"
        val approvedAtMinus5 = Timestamp(Date(IstTime.parseIstDateTimeToMillis(dayMinus5, "15:00")))
        val approvedAtToday = Timestamp(Date(IstTime.parseIstDateTimeToMillis(anchorToday, "11:00")))

        val tasks = listOf(
            TaskItem(
                id = "t_done_today",
                status = TaskStatus.APPROVED.name,
                dueDate = anchorToday,
                approvedAt = approvedAtToday
            ),
            TaskItem(
                id = "t_done_minus5",
                status = TaskStatus.APPROVED.name,
                dueDate = dayMinus5,
                approvedAt = approvedAtMinus5
            ),
            TaskItem(
                id = "t_pending_due_minus1",
                status = TaskStatus.IN_PROGRESS.name,
                startDate = dayMinus5,
                dueDate = dayMinus1
            ),
            TaskItem(
                id = "t_pending_future_due_started_today",
                status = TaskStatus.ASSIGNED.name,
                startDate = anchorToday,
                dueDate = futureDue
            ),
            TaskItem(
                id = "t_cancelled",
                status = TaskStatus.CANCELLED.name,
                startDate = anchorToday,
                dueDate = anchorToday
            ),
            TaskItem(
                id = "t_archived",
                status = TaskStatus.APPROVED.name,
                startDate = anchorToday,
                dueDate = anchorToday,
                approvedAt = approvedAtToday,
                archived = true
            )
        )

        val summary = AnalyticsCalculator.computeLast30DaysProductivity(tasks, todayIso = anchorToday)
        assertEquals(30, summary.days.size)
        assertEquals("2026-10-29", summary.days.first().isoDate)
        assertEquals(anchorToday, summary.days.last().isoDate)
        assertEquals(2, summary.totalCompleted)
        assertEquals(2, summary.totalPending)

        val day5Point = summary.days.first { it.isoDate == dayMinus5 }
        assertEquals(1, day5Point.completedCount)
        assertEquals(0, day5Point.pendingCount)

        val day1Point = summary.days.first { it.isoDate == dayMinus1 }
        assertEquals(0, day1Point.completedCount)
        assertEquals(1, day1Point.pendingCount)

        val todayPoint = summary.days.last()
        assertEquals(1, todayPoint.completedCount)
        assertEquals(1, todayPoint.pendingCount)
    }

    @Test
    fun `task descriptionImageUrls serializes safely and firebase storage camera helper creates fileprovider uri`() {
        val urls = (1..8).map { "https://firebasestorage.googleapis.com/v0/b/bucket/o/img_$it.jpg" }
        val taskWithPhotos = TaskItem(
            teamId = "team_1",
            adminUid = "admin_1",
            title = "Inspect Prototype",
            description = "Verify hardware mount",
            descriptionImageUrls = urls + urls.first()
        )
        val createMap = taskWithPhotos.toCreateMap()
        val serialized = createMap["descriptionImageUrls"] as? List<*>
        assertNotNull(serialized)
        assertEquals(6, serialized!!.size)

        val taskWithoutPhotos = TaskItem(
            teamId = "team_1",
            adminUid = "admin_1",
            title = "Plain Task"
        )
        assertFalse(taskWithoutPhotos.toCreateMap().containsKey("descriptionImageUrls"))

        assertEquals(
            "teams/team_alpha/tasks/task_42/description_images/photo_1.jpg",
            FirebaseStorageHelper.buildTaskDescriptionImageStoragePath("team_alpha", "task_42", "photo_1.jpg")
        )
    }

    @Test
    fun `voice memo storage path formats correctly`() {
        val path = FirebaseStorageHelper.buildTaskVoiceMemoStoragePath("team_1", "task_99", "memo_01.3gp")
        assertEquals("teams/team_1/tasks/task_99/voice_memos/memo_01.3gp", path)
    }

    @Test
    fun `cached task entity roundtrip preserves all essential fields`() {
        val original = TaskItem(
            id = "t_cached_1",
            teamId = "team_alpha",
            adminUid = "admin_1",
            title = "Voice Memo Verification",
            description = "Test description with audio proof",
            priority = TaskPriority.HIGH.name,
            status = TaskStatus.IN_PROGRESS.name,
            assigneeUids = listOf("u1", "u2"),
            assigneeNames = listOf("Aarav", "Diya"),
            startDate = "2026-11-27",
            dueDate = "2026-12-01",
            assignedAtMillis = 1700000000000L,
            deadlineAtMillis = 1700086400000L,
            maxPoints = 12.0,
            category = "Mobile Dev",
            descriptionImageUrls = listOf("https://storage.googleapis.com/img1.jpg")
        )

        val entity = CachedTaskEntity.fromTaskItem(original)
        assertEquals(original.id, entity.id)
        assertEquals(original.teamId, entity.teamId)
        assertEquals(original.title, entity.title)
        assertEquals(original.priority, entity.priority)
        assertEquals(original.status, entity.status)
        assertEquals("u1,u2", entity.assigneeUids)
        assertEquals("Aarav|Diya", entity.assigneeNames)
        assertEquals("https://storage.googleapis.com/img1.jpg", entity.descriptionImageUrls)

        val restored = entity.toTaskItem()
        assertEquals(original.id, restored.id)
        assertEquals(original.teamId, restored.teamId)
        assertEquals(original.title, restored.title)
        assertEquals(original.description, restored.description)
        assertEquals(original.priority, restored.priority)
        assertEquals(original.status, restored.status)
        assertEquals(original.assigneeUids, restored.assigneeUids)
        assertEquals(original.assigneeNames, restored.assigneeNames)
        assertEquals(original.startDate, restored.startDate)
        assertEquals(original.dueDate, restored.dueDate)
        assertEquals(original.maxPoints, restored.maxPoints, 0.001)
        assertEquals(original.category, restored.category)
        assertEquals(original.descriptionImageUrls, restored.descriptionImageUrls)
    }

    @Test
    fun `room local database caches and observes tasks offline`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, TeamFlowLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.cachedTaskDao()

            val task1 = TaskItem(id = "t1", teamId = "team_alpha", title = "Setup Room Cache", status = TaskStatus.ASSIGNED.name)
            val task2 = TaskItem(id = "t2", teamId = "team_alpha", title = "Record Voice Memo", status = TaskStatus.IN_PROGRESS.name)
            val taskOtherTeam = TaskItem(id = "t3", teamId = "team_beta", title = "Other Team Task", status = TaskStatus.APPROVED.name)

            dao.insertTasks(listOf(
                CachedTaskEntity.fromTaskItem(task1),
                CachedTaskEntity.fromTaskItem(task2),
                CachedTaskEntity.fromTaskItem(taskOtherTeam)
            ))

            val teamAlphaTasks = dao.getTasksForTeam("team_alpha")
            assertEquals(2, teamAlphaTasks.size)
            assertEquals(listOf("t1", "t2"), teamAlphaTasks.map { it.id }.sorted())

            val singleTask = dao.getTaskById("t2")
            assertNotNull(singleTask)
            assertEquals("Record Voice Memo", singleTask!!.title)

            // Clear and replace
            dao.clearTasksForTeam("team_alpha")
            val emptyList = dao.getTasksForTeam("team_alpha")
            assertTrue(emptyList.isEmpty())

            // team_beta should still be intact
            val teamBetaTasks = dao.getTasksForTeam("team_beta")
            assertEquals(1, teamBetaTasks.size)
            assertEquals("t3", teamBetaTasks.first().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `office report generator creates valid docx and xlsx zip packages`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cacheDir = context.cacheDir
        val team = Team(
            id = "team_office",
            name = "CSE Skill Cell",
            workspaceType = WorkspaceType.COLLEGE.name
        )
        val tasks = listOf(
            TaskItem(
                id = "t1",
                teamId = team.id,
                title = "Build Jetpack UI",
                category = "Mobile",
                status = TaskStatus.APPROVED.name,
                dueDate = "2026-12-20",
                dueTime = "18:00",
                progressPercent = 100L,
                loggedHours = 3.5,
                assigneeNames = listOf("Ananya")
            )
        )
        val perf = AnalyticsCalculator.computeMemberPerformance(
            members = listOf(TeamMember(uid = "u1", displayName = "Ananya", role = MemberRole.MEMBER.name)),
            tasks = tasks,
            dailyUpdates = emptyList(),
            approvalHistory = emptyList()
        )

        val docxFile = File(cacheDir, "test_report.docx").apply { delete() }
        OfficeReportGenerator.writeWorkspaceDocxToFile(
            outFile = docxFile,
            team = team,
            reportType = ReportType.TASK_SUMMARY,
            dateRangeLabel = "All Time",
            tasks = tasks,
            dailyUpdates = emptyList(),
            memberPerformance = perf,
            generatedByName = "Admin"
        )
        assertTrue(docxFile.exists() && docxFile.length() > 100L)
        ZipFile(docxFile).use { zip ->
            assertNotNull(zip.getEntry("[Content_Types].xml"))
            assertNotNull(zip.getEntry("word/document.xml"))
        }

        val xlsxFile = File(cacheDir, "test_report.xlsx").apply { delete() }
        OfficeReportGenerator.writeWorkspaceXlsxToFile(
            outFile = xlsxFile,
            team = team,
            reportType = ReportType.TASK_SUMMARY,
            dateRangeLabel = "All Time",
            tasks = tasks,
            dailyUpdates = emptyList(),
            memberPerformance = perf,
            generatedByName = "Admin"
        )
        assertTrue(xlsxFile.exists() && xlsxFile.length() > 100L)
        ZipFile(xlsxFile).use { zip ->
            assertNotNull(zip.getEntry("[Content_Types].xml"))
            assertNotNull(zip.getEntry("xl/workbook.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
        }
    }

    @Test
    fun `analytics progress metrics calculate accurate completion and status counts`() {
        val tasks = listOf(
            TaskItem(id = "1", status = TaskStatus.ASSIGNED.name, assigneeUids = listOf("m1")),
            TaskItem(id = "2", status = TaskStatus.IN_PROGRESS.name, assigneeUids = listOf("m1")),
            TaskItem(id = "3", status = TaskStatus.SUBMITTED.name, assigneeUids = listOf("m1")),
            TaskItem(id = "4", status = TaskStatus.APPROVED.name, assigneeUids = listOf("m1", "m2")),
            TaskItem(id = "5", status = TaskStatus.CANCELLED.name, assigneeUids = listOf("m1")),
            TaskItem(id = "6", status = TaskStatus.APPROVED.name, archived = true, assigneeUids = listOf("m1"))
        )

        val overall = AnalyticsCalculator.computeTaskProgressMetrics(tasks)
        assertEquals(4, overall.totalTasks)
        assertEquals(1, overall.pendingCount)
        assertEquals(1, overall.inProgressCount)
        assertEquals(1, overall.submittedCount)
        assertEquals(1, overall.approvedCount)
        assertEquals(25, overall.completionPercent)

        val memberTwo = AnalyticsCalculator.computeTaskProgressMetrics(tasks, memberUid = "m2")
        assertEquals(1, memberTwo.totalTasks)
        assertEquals(100, memberTwo.completionPercent)
    }

    @Test
    fun `attachment helper allows multi format docs and resolves mime types safely`() {
        val allowedNames = listOf(
            "diagram.png", "photo.jpg", "banner.webp", "anim.gif",
            "spec.pdf", "notes.doc", "notes.docx", "slides.ppt", "slides.pptx",
            "sheet.xls", "sheet.xlsx", "readme.txt", "data.csv", "bundle.zip", "letter.rtf"
        )
        allowedNames.forEach { name ->
            assertTrue("Expected allowed: $name", AttachmentHelper.isFileAllowed("application/octet-stream", name))
            assertFalse(AttachmentHelper.resolveMimeType("application/octet-stream", name) == "application/octet-stream")
        }
        assertFalse(AttachmentHelper.isFileAllowed("application/octet-stream", "malware.exe"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            AttachmentHelper.resolveMimeType(null, "deck.pptx")
        )
    }

    @Test
    fun `work preview filter matches user name workspace name and task title`() {
        val items = listOf(
            WorkPreviewItem(
                id = "1",
                teamId = "t_cse",
                teamName = "CSE III Year",
                workspaceType = WorkspaceType.CLASS,
                taskId = "task_1",
                taskTitle = "REST API Integration",
                submissionId = "sub_1",
                memberUid = "u1",
                memberName = "Karthik Raja",
                submittedAtMillis = 1000L,
                reviewStatus = SubmissionReviewStatus.PENDING,
                workCompleted = "Done"
            ),
            WorkPreviewItem(
                id = "2",
                teamId = "t_college",
                teamName = "College Skill Cell",
                workspaceType = WorkspaceType.COLLEGE,
                taskId = "task_2",
                taskTitle = "Resume Workshop",
                submissionId = "sub_2",
                memberUid = "u2",
                memberName = "Priya Devi",
                submittedAtMillis = 2000L,
                reviewStatus = SubmissionReviewStatus.APPROVED,
                workCompleted = "Done"
            )
        )

        assertEquals(2, WorkPreviewFilter.filter(items, "").size)
        assertEquals(listOf("1"), WorkPreviewFilter.filter(items, "Karthik").map { it.id })
        assertEquals(listOf("2"), WorkPreviewFilter.filter(items, "Skill Cell").map { it.id })
        assertEquals(listOf("1"), WorkPreviewFilter.filter(items, "REST API").map { it.id })
        assertTrue(WorkPreviewFilter.filter(items, "Nonexistent").isEmpty())
    }

    @Test
    fun `task status bar computation counts Assigned, In Progress, Submitted, and Approved while excluding cancelled or archived`() {
        val tasks = listOf(
            TaskItem(id = "b1", status = TaskStatus.ASSIGNED.name, assigneeUids = listOf("m1"), estimatedHours = 3.0),
            TaskItem(id = "b2", status = TaskStatus.IN_PROGRESS.name, assigneeUids = listOf("m1"), estimatedHours = 5.0, loggedHours = 3.0),
            TaskItem(id = "b3", status = TaskStatus.SUBMITTED.name, assigneeUids = listOf("m2"), estimatedHours = 4.0, loggedHours = 3.5),
            TaskItem(id = "b4", status = TaskStatus.APPROVED.name, assigneeUids = listOf("m1"), estimatedHours = 2.0, loggedHours = 2.0),
            TaskItem(id = "b5", status = TaskStatus.APPROVED.name, assigneeUids = listOf("m2"), estimatedHours = 2.0, loggedHours = 1.5),
            TaskItem(id = "b6", status = TaskStatus.CANCELLED.name, assigneeUids = listOf("m1")),
            TaskItem(id = "b7", status = TaskStatus.APPROVED.name, assigneeUids = listOf("m1"), archived = true)
        )

        val summary = AnalyticsCalculator.computeTaskStatusBarData(tasks, memberUid = null)
        assertEquals(5, summary.totalActiveTasks)
        assertEquals(listOf("Assigned", "In Progress", "Submitted", "Approved"), summary.bars.map { it.label })
        assertEquals(1, summary.bars.first { it.stageKey == "ASSIGNED" }.count)
        assertEquals(1, summary.bars.first { it.stageKey == "IN_PROGRESS" }.count)
        assertEquals(1, summary.bars.first { it.stageKey == "SUBMITTED" }.count)
        assertEquals(2, summary.bars.first { it.stageKey == "APPROVED" }.count)
        assertEquals(2, summary.maxCount)
        assertEquals(40, summary.overallCompletionPercent)

        val scopedM1 = AnalyticsCalculator.computeTaskStatusBarData(tasks, memberUid = "m1")
        assertEquals(3, scopedM1.totalActiveTasks)
        assertEquals(1, scopedM1.bars.first { it.stageKey == "ASSIGNED" }.count)
        assertEquals(1, scopedM1.bars.first { it.stageKey == "IN_PROGRESS" }.count)
        assertEquals(0, scopedM1.bars.first { it.stageKey == "SUBMITTED" }.count)
        assertEquals(1, scopedM1.bars.first { it.stageKey == "APPROVED" }.count)
    }

    @Test
    fun `profile field helper merges academic year cleanly and proof grid filter dedupes and paginates`() {
        assertEquals("3rd Year", ProfileFieldHelper.extractYearFromSkills(listOf("Kotlin", "3rd Year")))
        assertEquals(listOf("4th Year", "Kotlin"), ProfileFieldHelper.mergeYearIntoSkills("4th Year", listOf("Kotlin", "2nd Year")))
        assertEquals(listOf("Compose"), ProfileFieldHelper.mergeYearIntoSkills("", listOf("3rd Year", "Compose")))

        val attachments = buildList {
            add(TaskAttachment(id = "ref_1", uploaderName = "Admin", fileName = "brief.pdf", isReferenceDoc = true))
            repeat(30) { idx ->
                add(
                    TaskAttachment(
                        id = if (idx == 1) "att_0" else "att_$idx",
                        uploaderName = if (idx % 2 == 0) "Karthik" else "Meera",
                        fileName = "proof_$idx.png",
                        isReferenceDoc = false
                    )
                )
            }
        }
        assertEquals(24, ProofGridFilter.filterAndPaginate(attachments, "", limit = 24).size)
        val dedupedAll = ProofGridFilter.filterAndPaginate(attachments, "", limit = Int.MAX_VALUE)
        assertEquals(29, dedupedAll.size)
        assertTrue(ProofGridFilter.filterAndPaginate(attachments, "meera", Int.MAX_VALUE).all { it.uploaderName == "Meera" })
        assertTrue(ProofGridFilter.filterAndPaginate(attachments, "unknown", Int.MAX_VALUE).isEmpty())
    }
}
