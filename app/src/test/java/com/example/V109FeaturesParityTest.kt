package com.example

import com.example.data.model.AccountStatus
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateApprovalStatus
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.PointTransaction
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TeamMember
import com.example.notifications.FcmPayloadParser
import com.example.notifications.NotificationDestination
import com.example.util.IstTime
import com.example.util.LeaderboardPeriod
import com.example.util.PointsCalculator
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class V109FeaturesParityTest {

    @Test
    fun accessWindow_zeroHoursNeverLocksAndExpiredUnopenedLocksMember() {
        val startMillis = IstTime.parseIstDateTimeToMillis("2026-04-01", "10:00")
        val twoHoursAfterStart = startMillis + 2L * 3_600_000L + 60_000L

        val unlockedZeroEstTask = TaskItem(
            id = "t_zero",
            teamId = "team1",
            title = "No opening lock",
            status = TaskStatus.ASSIGNED.name,
            startDate = "2026-04-01",
            startTime = "10:00",
            estimatedHours = 0.0,
            accessWindowExpiresAtMillis = 0L
        )
        assertFalse(
            IstTime.isTaskAccessWindowLockedForMember(
                task = unlockedZeroEstTask,
                assignment = TaskAssignment(taskId = "t_zero", memberUid = "m1", seen = false),
                isPrivileged = false,
                nowMillis = twoHoursAfterStart
            )
        )

        val lockedTask = TaskItem(
            id = "t_locked",
            teamId = "team1",
            title = "Two hour window",
            status = TaskStatus.ASSIGNED.name,
            startDate = "2026-04-01",
            startTime = "10:00",
            estimatedHours = 2.0
        )
        assertTrue(
            IstTime.isTaskAccessWindowLockedForMember(
                task = lockedTask,
                assignment = TaskAssignment(taskId = "t_locked", memberUid = "m1", seen = false),
                isPrivileged = false,
                nowMillis = twoHoursAfterStart
            )
        )
        assertFalse(
            IstTime.isTaskAccessWindowLockedForMember(
                task = lockedTask,
                assignment = TaskAssignment(
                    taskId = "t_locked",
                    memberUid = "m1",
                    seen = true,
                    seenAtMillis = startMillis + 15_000L
                ),
                isPrivileged = false,
                nowMillis = twoHoursAfterStart
            )
        )
        assertFalse(
            IstTime.isTaskAccessWindowLockedForMember(
                task = lockedTask,
                assignment = null,
                isPrivileged = true,
                nowMillis = twoHoursAfterStart
            )
        )
    }

    @Test
    fun effectiveTaskPriority_escalatesWithAgeAndProximityWithoutEscalatingCompleted() {
        val baseMillis = IstTime.parseIstDateTimeToMillis("2026-04-10", "09:00")
        val lowTaskDueTomorrow = TaskItem(
            id = "p0",
            priority = TaskPriority.LOW.name,
            status = TaskStatus.IN_PROGRESS.name,
            startDate = "2026-04-01",
            startTime = "09:00",
            dueDate = "2026-04-11",
            dueTime = "09:00"
        )
        val effDueTomorrow = PointsCalculator.effectiveTaskPriority(lowTaskDueTomorrow, nowMillis = baseMillis)
        assertEquals(TaskPriority.HIGH, effDueTomorrow.priority)
        assertTrue(effDueTomorrow.escalated)

        val lowTaskDueToday = lowTaskDueTomorrow.copy(
            id = "p1",
            dueDate = "2026-04-10",
            dueTime = "18:00"
        )
        val effDueToday = PointsCalculator.effectiveTaskPriority(lowTaskDueToday, nowMillis = baseMillis)
        assertEquals(TaskPriority.URGENT, effDueToday.priority)
        assertTrue(effDueToday.escalated)

        val overdueLowTask = lowTaskDueToday.copy(dueDate = "2026-04-09", dueTime = "18:00")
        val effOverdue = PointsCalculator.effectiveTaskPriority(overdueLowTask, nowMillis = baseMillis)
        assertEquals(TaskPriority.URGENT, effOverdue.priority)
        assertTrue(effOverdue.escalated)

        val approvedTask = overdueLowTask.copy(status = TaskStatus.APPROVED.name)
        val effApproved = PointsCalculator.effectiveTaskPriority(approvedTask, nowMillis = baseMillis)
        assertEquals(TaskPriority.LOW, effApproved.priority)
        assertFalse(effApproved.escalated)
    }

    @Test
    fun dailyUpdateTimeliness_evaluates4PmIstCutoff() {
        val beforeCutoffMillis = IstTime.parseIstDateTimeToMillis("2026-04-10", "15:59")
        val atCutoffMillis = IstTime.parseIstDateTimeToMillis("2026-04-10", "16:00")
        val afterCutoffMillis = IstTime.parseIstDateTimeToMillis("2026-04-10", "16:01")

        val onTimeUpdate = DailyUpdate(
            id = "d1",
            date = "2026-04-10",
            submittedAtMillis = beforeCutoffMillis
        )
        val exactUpdate = DailyUpdate(
            id = "d2",
            date = "2026-04-10",
            createdAt = Timestamp(Date(atCutoffMillis))
        )
        val lateUpdate = DailyUpdate(
            id = "d3",
            date = "2026-04-10",
            submittedAtMillis = afterCutoffMillis
        )

        assertEquals(IstTime.DailyUpdateTimeliness.SUBMITTED_ON_TIME, IstTime.computeDailyUpdateTimeliness(onTimeUpdate))
        assertEquals(IstTime.DailyUpdateTimeliness.SUBMITTED_ON_TIME, IstTime.computeDailyUpdateTimeliness(exactUpdate))
        assertEquals(IstTime.DailyUpdateTimeliness.SUBMITTED_LATE, IstTime.computeDailyUpdateTimeliness(lateUpdate))
        assertEquals(IstTime.DailyUpdateTimeliness.NOT_SUBMITTED, IstTime.computeDailyUpdateTimeliness(null))
        assertEquals(DailyUpdateApprovalStatus.PENDING, onTimeUpdate.parsedApprovalStatus)
    }

    @Test
    fun leaderboard_appliesManualDeltaAndClampsAtZero() {
        val nowMillis = IstTime.parseIstDateTimeToMillis("2026-04-10", "12:00")
        val m1 = TeamMember(uid = "m1", displayName = "Asha", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name)
        val m2 = TeamMember(uid = "m2", displayName = "Bilal", role = MemberRole.MEMBER.name, accountStatus = AccountStatus.ACTIVE.name)
        val txs = listOf(
            PointTransaction(
                id = "tx1",
                memberUid = "m1",
                memberName = "Asha",
                taskId = "t1",
                autoPoints = 20.0,
                finalPoints = 20.0,
                awardedAtMillis = nowMillis - 10_000L
            ),
            PointTransaction(
                id = "tx2",
                memberUid = "m2",
                memberName = "Bilal",
                taskId = "t1",
                autoPoints = 15.0,
                finalPoints = 15.0,
                awardedAtMillis = nowMillis - 10_000L
            )
        )
        val adjustments = listOf(
            PointAdjustment(
                id = "adj1",
                taskId = "LEADERBOARD_MANUAL",
                adjustmentType = "LEADERBOARD_MANUAL",
                memberUid = "m2",
                memberName = "Bilal",
                deltaPoints = 25.0,
                createdAt = Timestamp(Date(nowMillis - 5_000L))
            ),
            PointAdjustment(
                id = "adj2",
                taskId = "LEADERBOARD_MANUAL",
                adjustmentType = "LEADERBOARD_MANUAL",
                memberUid = "m1",
                memberName = "Asha",
                deltaPoints = -50.0,
                createdAt = Timestamp(Date(nowMillis - 4_000L))
            )
        )

        val entries = PointsCalculator.computeLeaderboard(
            period = LeaderboardPeriod.LIFETIME,
            transactions = txs,
            members = listOf(m1, m2),
            referenceMillis = nowMillis,
            pointAdjustments = adjustments
        )

        assertEquals(2, entries.size)
        assertEquals("m2", entries[0].memberUid)
        assertEquals(40.0, entries[0].totalPoints, 0.01)
        assertEquals("m1", entries[1].memberUid)
        assertEquals(0.0, entries[1].totalPoints, 0.01)
    }

    @Test
    fun notificationPayload_routesLeaderboardAndDailyUpdateReviewCorrectly() {
        assertEquals(
            NotificationDestination.LEADERBOARD,
            FcmPayloadParser.resolveDestination(
                targetType = "LEADERBOARD",
                type = "LEADERBOARD_ADJUSTED",
                targetId = "",
                isAdmin = false
            )
        )
        assertEquals(
            NotificationDestination.UPDATES,
            FcmPayloadParser.resolveDestination(
                targetType = "DAILY_UPDATE",
                type = "DAILY_UPDATE_APPROVED",
                targetId = "u1",
                isAdmin = false
            )
        )
        assertEquals(
            NotificationDestination.TASK_DETAIL,
            FcmPayloadParser.resolveDestination(
                targetType = "TASK",
                type = "POINTS_ADJUSTED",
                targetId = "task_123",
                isAdmin = false
            )
        )
    }
}
