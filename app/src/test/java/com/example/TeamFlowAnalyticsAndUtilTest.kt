package com.example

import android.content.Context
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
import com.example.util.AnalyticsCalculator
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.data.model.PointTransaction
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskSubmission
import androidx.core.content.FileProvider
import com.example.util.LeaderboardPeriod
import com.example.util.PdfReportGenerator
import com.example.util.PointsCalculator
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
