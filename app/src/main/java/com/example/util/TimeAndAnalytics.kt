package com.example.util

import com.example.data.model.ApprovalHistory
import com.example.data.model.AssignmentStatus
import com.example.data.model.AssignmentSubmissionStatus
import com.example.data.model.AssignmentWorkStatus
import com.example.data.model.DailyUpdate
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.PointTransaction
import com.example.data.model.ProofStatus
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSeenStatus
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.TeamMember
import com.example.data.model.WorkPreviewItem
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

object IstTime {
    val timeZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    const val DAILY_UPDATE_DEADLINE_IST = "16:00"

    enum class DailyUpdateTimeliness(val label: String) {
        SUBMITTED_ON_TIME("On Time (<= 4:00 PM IST)"),
        SUBMITTED_LATE("Late (> 4:00 PM IST)"),
        NOT_SUBMITTED("Not Submitted")
    }

    private fun dateFormat(pattern: String): SimpleDateFormat =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = this@IstTime.timeZone }

    fun todayDate(): String = dateFormat("yyyy-MM-dd").format(Date())

    fun nowTime(): String = dateFormat("HH:mm").format(Date())

    fun istDateString(millis: Long): String = dateFormat("yyyy-MM-dd").format(Date(millis))

    fun istTimeString(millis: Long): String = dateFormat("HH:mm").format(Date(millis))

    fun todayReadable(): String = dateFormat("EEE, dd MMM yyyy").format(Date())

    fun nowReadableIst(): String = "${dateFormat("dd MMM yyyy, hh:mm a").format(Date())} IST"

    fun daysAgoDate(daysAgo: Int): String {
        val cal = Calendar.getInstance(timeZone)
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return dateFormat("yyyy-MM-dd").format(cal.time)
    }

    fun daysFromNowDate(daysAhead: Int): String {
        val cal = Calendar.getInstance(timeZone)
        cal.add(Calendar.DAY_OF_YEAR, daysAhead)
        return dateFormat("yyyy-MM-dd").format(cal.time)
    }

    fun formatTimestamp(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "Just now"
        return dateFormat("dd MMM, hh:mm a").format(date)
    }

    fun timestampToDateString(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return todayDate()
        return dateFormat("yyyy-MM-dd").format(date)
    }

    fun weekDatesMondayToSunday(weekOffset: Int = 0): List<String> {
        val cal = Calendar.getInstance(timeZone)
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val diffFromMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
        cal.add(Calendar.DAY_OF_YEAR, diffFromMonday + (weekOffset * 7))

        val fmt = dateFormat("yyyy-MM-dd")
        return (0 until 7).map { offset ->
            val day = cal.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, offset)
            fmt.format(day.time)
        }
    }

    fun shortDayLabel(isoDate: String): String {
        return try {
            val parsed = dateFormat("yyyy-MM-dd").parse(isoDate) ?: return isoDate
            dateFormat("EEE").format(parsed)
        } catch (_: Exception) {
            isoDate.takeLast(5)
        }
    }

    fun shortMonthDayLabel(isoDate: String): String {
        return try {
            val parsed = dateFormat("yyyy-MM-dd").parse(isoDate) ?: return isoDate
            dateFormat("dd MMM").format(parsed)
        } catch (_: Exception) {
            isoDate.takeLast(5)
        }
    }

    fun lastNDaysDates(days: Int = 30, todayIso: String? = null): List<String> {
        val count = days.coerceAtLeast(1)
        val anchorDate = try {
            val clean = todayIso?.trim()?.takeIf { it.isNotBlank() }
            if (clean != null) {
                dateFormat("yyyy-MM-dd").apply { isLenient = false }.parse(clean) ?: Date()
            } else {
                Date()
            }
        } catch (_: Exception) {
            Date()
        }
        val cal = Calendar.getInstance(timeZone).apply { time = anchorDate }
        val fmt = dateFormat("yyyy-MM-dd")
        return (count - 1 downTo 0).map { offset ->
            val day = cal.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, -offset)
            fmt.format(day.time)
        }
    }

    fun isTaskOverdue(task: TaskItem): Boolean {
        val st = task.parsedStatus
        if (st == TaskStatus.APPROVED || st == TaskStatus.CANCELLED || task.archived) return false
        val today = todayDate()
        if (task.dueDate.isBlank()) return false
        if (task.dueDate < today) return true
        if (task.dueDate == today && task.dueTime.isNotBlank()) {
            return task.dueTime < nowTime()
        }
        return false
    }

    fun isDueToday(task: TaskItem): Boolean {
        val st = task.parsedStatus
        return st != TaskStatus.APPROVED && st != TaskStatus.CANCELLED && !task.archived &&
            task.dueDate == todayDate()
    }

    fun isDeadlineApproaching(task: TaskItem): Boolean {
        val st = task.parsedStatus
        if (st == TaskStatus.APPROVED || st == TaskStatus.CANCELLED || task.archived) return false
        val today = todayDate()
        val limit = daysFromNowDate(2)
        return task.dueDate in today..limit
    }

    fun parseIstDateTimeToMillis(dateStr: String, timeStr: String = "18:00"): Long {
        val cleanDate = dateStr.trim()
        if (cleanDate.isBlank()) return System.currentTimeMillis()
        val cleanTime = timeStr.trim().ifBlank { "18:00" }
        val patterns = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd")
        for (pattern in patterns) {
            try {
                val input = if (pattern == "yyyy-MM-dd") cleanDate else "$cleanDate $cleanTime"
                val parsed = dateFormat(pattern).apply { isLenient = false }.parse(input)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    fun formatMillisIst(millis: Long): String {
        if (millis <= 0L) return "Not recorded"
        return "${dateFormat("dd MMM yyyy, hh:mm a").format(Date(millis))} IST"
    }

    fun formatDurationMillis(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalMinutes = (millis / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours >= 24L -> {
                val days = hours / 24L
                val remHours = hours % 24L
                "${days}d ${remHours}h ${mins}m"
            }
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    fun currentWeekRangeMillisIst(referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val dayOfWeek = get(Calendar.DAY_OF_WEEK)
            val diffFromMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
            add(Calendar.DAY_OF_YEAR, diffFromMonday)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 7)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    fun currentMonthRangeMillisIst(referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    fun parseIstDateTimeOrNull(dateStr: String, timeStr: String = "00:00"): Long? {
        val cleanDate = dateStr.trim()
        if (cleanDate.isBlank()) return null
        val cleanTime = timeStr.trim().ifBlank { "00:00" }
        val patterns = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd")
        for (pattern in patterns) {
            try {
                val input = if (pattern == "yyyy-MM-dd") cleanDate else "$cleanDate $cleanTime"
                val parsed = dateFormat(pattern).apply { isLenient = false }.parse(input)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun isoToIstDayStartMillis(isoDate: String): Long? =
        parseIstDateTimeOrNull(isoDate, "00:00")

    fun dailyUpdateDeadlineMillis(isoDate: String): Long? =
        parseIstDateTimeOrNull(isoDate, DAILY_UPDATE_DEADLINE_IST)

    fun dailyUpdateSubmissionMillis(update: DailyUpdate): Long {
        if (update.submittedAtMillis > 0L) return update.submittedAtMillis
        return update.updatedAt?.toDate()?.time ?: update.createdAt?.toDate()?.time ?: 0L
    }

    fun computeDailyUpdateTimeliness(isoDate: String, submittedMillis: Long): DailyUpdateTimeliness {
        if (submittedMillis <= 0L) return DailyUpdateTimeliness.NOT_SUBMITTED
        val deadline = dailyUpdateDeadlineMillis(isoDate)
        return if (deadline != null && submittedMillis > deadline) {
            DailyUpdateTimeliness.SUBMITTED_LATE
        } else {
            DailyUpdateTimeliness.SUBMITTED_ON_TIME
        }
    }

    fun computeDailyUpdateTimeliness(update: DailyUpdate?): DailyUpdateTimeliness {
        if (update == null) return DailyUpdateTimeliness.NOT_SUBMITTED
        return computeDailyUpdateTimeliness(update.date, dailyUpdateSubmissionMillis(update))
    }

    fun effectiveTaskStartTime(task: TaskItem): String {
        val clean = task.startTime?.trim().orEmpty()
        return clean.ifBlank { "09:00" }
    }

    fun effectiveAccessWindowExpiresAtMillis(task: TaskItem): Long {
        val est = task.estimatedHours
        if (!est.isFinite() || est <= 0.0) return 0L
        if (task.accessWindowExpiresAtMillis > 0L) return task.accessWindowExpiresAtMillis
        val startMillis = parseIstDateTimeOrNull(task.startDate, effectiveTaskStartTime(task))
            ?: PointsCalculator.effectiveAssignedAtMillis(task)
        return (startMillis + est * 3_600_000.0).roundToLong()
    }

    fun isTaskAccessWindowLockedForMember(
        task: TaskItem,
        assignment: TaskAssignment?,
        isPrivileged: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (isPrivileged) return false
        val st = task.parsedStatus
        if (task.archived || st == TaskStatus.APPROVED || st == TaskStatus.CANCELLED) return false
        val expiresAt = effectiveAccessWindowExpiresAtMillis(task)
        if (expiresAt <= 0L || nowMillis <= expiresAt) return false

        if (assignment != null) {
            if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name ||
                assignment.submissionCount > 0L ||
                assignment.parsedWorkStatus == AssignmentWorkStatus.IN_PROGRESS ||
                assignment.parsedWorkStatus == AssignmentWorkStatus.SUBMITTED ||
                assignment.parsedWorkStatus == AssignmentWorkStatus.APPROVED
            ) {
                return false
            }
            val seenMs = assignment.effectiveSeenAtMillis
            if (assignment.seen && seenMs > 0L && seenMs <= expiresAt) {
                return false
            }
        }
        return true
    }
}

data class TeamAnalyticsSnapshot(
    val totalMembers: Int,
    val activeMembers: Int,
    val totalTasks: Int,
    val assignedCount: Int,
    val inProgressCount: Int,
    val submittedCount: Int,
    val approvedCount: Int,
    val rejectedCount: Int,
    val blockedCount: Int,
    val cancelledCount: Int,
    val pendingApprovalCount: Int,
    val overdueCount: Int,
    val completionRatePercent: Int
)

data class MemberPerformanceSnapshot(
    val memberUid: String,
    val displayName: String,
    val roleLabel: String,
    val assignedCount: Int,
    val approvedCount: Int,
    val inProgressCount: Int,
    val submittedCount: Int,
    val overdueCount: Int,
    val onTimeRatePercent: Int,
    val submissionRatePercent: Int,
    val rejectionCount: Int,
    val dailyUpdatesCount: Int,
    val totalHoursLogged: Double
)

data class WeeklyDayBreakdown(
    val isoDate: String,
    val dayLabel: String,
    val assignedCount: Int,
    val startedOrActiveCount: Int,
    val submittedCount: Int,
    val approvedCount: Int,
    val overdueCount: Int,
    val dailyUpdatesCount: Int
)

data class DailyProductivityPoint(
    val isoDate: String,
    val shortDateLabel: String,
    val completedCount: Int,
    val pendingCount: Int
)

data class Productivity30DaySummary(
    val days: List<DailyProductivityPoint>,
    val totalCompleted: Int,
    val totalPending: Int,
    val windowStartLabel: String,
    val windowEndLabel: String
)

data class TaskProgressMetrics(
    val totalTasks: Int,
    val completionPercent: Int,
    val completedCount: Int,
    val pendingCount: Int,
    val inProgressCount: Int,
    val submittedCount: Int,
    val approvedCount: Int
)

data class TaskStatusBarItem(
    val stageKey: String,
    val label: String,
    val count: Int,
    val percentOfActive: Int,
    val loggedHours: Double,
    val estimatedHours: Double
)

data class TaskStatusBarSummary(
    val bars: List<TaskStatusBarItem>,
    val totalActiveTasks: Int,
    val overallCompletionPercent: Int,
    val maxCount: Int
)

object ProfileFieldHelper {
    val DEPARTMENT_OPTIONS: List<String> = listOf(
        "CSE", "ECE", "MECH", "CIVIL", "AI&DS", "IT", "EEE"
    )

    val YEAR_OPTIONS: List<String> = listOf(
        "1st Year",
        "2nd Year",
        "3rd Year",
        "4th Year",
        "Faculty / Staff",
        "Admin / Coordinator"
    )

    private val YEAR_REGEX = Regex("^(1st|2nd|3rd|4th)\\s*year$", RegexOption.IGNORE_CASE)

    fun isYearValue(value: String): Boolean {
        val norm = value.trim()
        if (norm.isEmpty()) return false
        return YEAR_OPTIONS.any { it.equals(norm, ignoreCase = true) } || YEAR_REGEX.matches(norm)
    }

    fun extractYearFromSkills(skills: List<String>?): String {
        if (skills.isNullOrEmpty()) return ""
        for (raw in skills) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            YEAR_OPTIONS.firstOrNull { it.equals(clean, ignoreCase = true) }?.let { return it }
            if (YEAR_REGEX.matches(clean)) return clean
        }
        return ""
    }

    fun mergeYearIntoSkills(selectedYear: String, existingSkills: List<String>?): List<String> {
        val cleanYear = selectedYear.trim()
        val preserved = existingSkills.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isYearValue(it) }
        val merged = if (cleanYear.isNotEmpty()) listOf(cleanYear) + preserved else preserved
        return merged.distinct().take(15)
    }
}

object ProofGridFilter {
    fun filterAndPaginate(
        attachments: List<TaskAttachment>,
        query: String,
        limit: Int = Int.MAX_VALUE
    ): List<TaskAttachment> {
        val distinct = attachments
            .filter { !it.isReferenceDoc }
            .distinctBy { it.id }
        val cleanQuery = query.trim().lowercase()
        val filtered = if (cleanQuery.isEmpty()) {
            distinct
        } else {
            distinct.filter { it.uploaderName.lowercase().contains(cleanQuery) }
        }
        return if (limit > 0 && filtered.size > limit) filtered.take(limit) else filtered
    }
}

object WorkPreviewFilter {
    fun filter(items: List<WorkPreviewItem>, query: String): List<WorkPreviewItem> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val searchable = "${item.memberName} ${item.teamName} ${item.taskTitle}".lowercase()
            tokens.all { token -> searchable.contains(token) }
        }
    }
}

object AnalyticsCalculator {

    fun computeTeamAnalytics(
        members: List<TeamMember>,
        tasks: List<TaskItem>
    ): TeamAnalyticsSnapshot {
        val nonArchived = tasks.filter { !it.archived }
        val assigned = nonArchived.count { it.parsedStatus == TaskStatus.ASSIGNED }
        val inProgress = nonArchived.count { it.parsedStatus == TaskStatus.IN_PROGRESS }
        val submitted = nonArchived.count { it.parsedStatus == TaskStatus.SUBMITTED }
        val approved = nonArchived.count { it.parsedStatus == TaskStatus.APPROVED }
        val rejected = nonArchived.count { it.parsedStatus == TaskStatus.REJECTED }
        val blocked = nonArchived.count { it.parsedStatus == TaskStatus.BLOCKED }
        val cancelled = nonArchived.count { it.parsedStatus == TaskStatus.CANCELLED }
        val overdue = nonArchived.count { IstTime.isTaskOverdue(it) }

        val activeScope = (nonArchived.size - cancelled).coerceAtLeast(0)
        // Official team analytics: only approved tasks count as completed
        val completionPct = if (activeScope > 0) ((approved * 100.0) / activeScope).toInt() else 0

        return TeamAnalyticsSnapshot(
            totalMembers = members.size,
            activeMembers = members.count { it.accountStatus == "ACTIVE" },
            totalTasks = nonArchived.size,
            assignedCount = assigned,
            inProgressCount = inProgress,
            submittedCount = submitted,
            approvedCount = approved,
            rejectedCount = rejected,
            blockedCount = blocked,
            cancelledCount = cancelled,
            pendingApprovalCount = submitted,
            overdueCount = overdue,
            completionRatePercent = completionPct
        )
    }

    fun computeTaskProgressMetrics(
        tasks: List<TaskItem>,
        memberUid: String? = null
    ): TaskProgressMetrics {
        val scoped = tasks.filter { task ->
            !task.archived &&
                task.parsedStatus != TaskStatus.CANCELLED &&
                (memberUid == null || memberUid in task.assigneeUids)
        }
        val total = scoped.size
        val pendingCount = scoped.count { it.parsedStatus == TaskStatus.ASSIGNED }
        val inProgressCount = scoped.count { it.parsedStatus == TaskStatus.IN_PROGRESS }
        val submittedCount = scoped.count { it.parsedStatus == TaskStatus.SUBMITTED }
        val approvedCount = scoped.count { it.parsedStatus == TaskStatus.APPROVED }
        val completedCount = approvedCount
        val completionPercent = if (total > 0) ((completedCount * 100.0) / total).toInt() else 0
        return TaskProgressMetrics(
            totalTasks = total,
            completionPercent = completionPercent.coerceIn(0, 100),
            completedCount = completedCount,
            pendingCount = pendingCount,
            inProgressCount = inProgressCount,
            submittedCount = submittedCount,
            approvedCount = approvedCount
        )
    }

    fun computeMemberPerformance(
        members: List<TeamMember>,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        approvalHistory: List<ApprovalHistory>
    ): List<MemberPerformanceSnapshot> {
        return members.map { member ->
            val memberTasks = tasks.filter { !it.archived && member.uid in it.assigneeUids }
            val activeTasks = memberTasks.filter { it.parsedStatus != TaskStatus.CANCELLED }
            val approvedTasks = activeTasks.filter { it.parsedStatus == TaskStatus.APPROVED }
            val submittedOrApproved = activeTasks.count {
                it.parsedStatus in setOf(TaskStatus.SUBMITTED, TaskStatus.APPROVED)
            }
            val onTimeApproved = approvedTasks.count { task ->
                val approvedDate = IstTime.timestampToDateString(task.approvedAt)
                task.dueDate.isBlank() || approvedDate <= task.dueDate
            }
            val memberUpdates = dailyUpdates.filter { it.memberUid == member.uid }
            val memberRejections = approvalHistory.count {
                it.memberUid == member.uid &&
                    (it.decision == SubmissionReviewStatus.REJECTED.name ||
                        it.decision == SubmissionReviewStatus.CHANGES_REQUESTED.name)
            }
            val hoursFromTasks = memberTasks.sumOf { it.loggedHours }
            val hoursFromUpdates = memberUpdates.sumOf { it.hoursWorked }

            MemberPerformanceSnapshot(
                memberUid = member.uid,
                displayName = member.displayName,
                roleLabel = member.parsedRole.label,
                assignedCount = activeTasks.size,
                approvedCount = approvedTasks.size,
                inProgressCount = activeTasks.count { it.parsedStatus == TaskStatus.IN_PROGRESS },
                submittedCount = activeTasks.count { it.parsedStatus == TaskStatus.SUBMITTED },
                overdueCount = activeTasks.count { IstTime.isTaskOverdue(it) },
                onTimeRatePercent = if (approvedTasks.isNotEmpty()) (onTimeApproved * 100) / approvedTasks.size else 0,
                submissionRatePercent = if (activeTasks.isNotEmpty()) (submittedOrApproved * 100) / activeTasks.size else 0,
                rejectionCount = memberRejections,
                dailyUpdatesCount = memberUpdates.size,
                totalHoursLogged = maxOf(hoursFromTasks, hoursFromUpdates)
            )
        }
    }

    fun computeWeeklyBreakdowns(
        weekDates: List<String>,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>
    ): List<WeeklyDayBreakdown> {
        return weekDates.map { date ->
            val assignedOnDay = tasks.count {
                it.startDate == date || IstTime.timestampToDateString(it.createdAt) == date
            }
            val activeOnDay = tasks.count {
                it.parsedStatus == TaskStatus.IN_PROGRESS &&
                    IstTime.timestampToDateString(it.updatedAt) == date
            }
            val submittedOnDay = tasks.count {
                it.parsedStatus == TaskStatus.SUBMITTED &&
                    IstTime.timestampToDateString(it.updatedAt) == date
            }
            val approvedOnDay = tasks.count {
                it.parsedStatus == TaskStatus.APPROVED &&
                    IstTime.timestampToDateString(it.approvedAt ?: it.updatedAt) == date
            }
            val overdueDueOnDay = tasks.count {
                it.dueDate == date && IstTime.isTaskOverdue(it)
            }
            val updatesOnDay = dailyUpdates.count { it.date == date }

            WeeklyDayBreakdown(
                isoDate = date,
                dayLabel = IstTime.shortDayLabel(date),
                assignedCount = assignedOnDay,
                startedOrActiveCount = activeOnDay,
                submittedCount = submittedOnDay,
                approvedCount = approvedOnDay,
                overdueCount = overdueDueOnDay,
                dailyUpdatesCount = updatesOnDay
            )
        }
    }

    fun computeLast30DaysProductivity(
        tasks: List<TaskItem>,
        todayIso: String = IstTime.todayDate()
    ): Productivity30DaySummary {
        val windowDates = IstTime.lastNDaysDates(days = 30, todayIso = todayIso)
        val windowStart = windowDates.first()
        val windowEnd = windowDates.last()
        val completedCounts = mutableMapOf<String, Int>()
        val pendingCounts = mutableMapOf<String, Int>()

        tasks
            .filter { !it.archived && it.parsedStatus != TaskStatus.CANCELLED }
            .forEach { task ->
                if (task.parsedStatus == TaskStatus.APPROVED) {
                    val completedDate = (task.approvedAt ?: task.updatedAt)
                        ?.let { IstTime.timestampToDateString(it) }
                        ?: task.dueDate.takeIf { it.length >= 10 }
                        ?: windowEnd
                    if (completedDate in windowStart..windowEnd) {
                        completedCounts[completedDate] = (completedCounts[completedDate] ?: 0) + 1
                    }
                } else {
                    val pendingDate = when {
                        task.dueDate.length >= 10 && task.dueDate in windowStart..windowEnd -> task.dueDate
                        task.startDate.length >= 10 && task.startDate in windowStart..windowEnd -> task.startDate
                        task.createdAt != null -> IstTime.timestampToDateString(task.createdAt)
                        task.updatedAt != null -> IstTime.timestampToDateString(task.updatedAt)
                        else -> windowEnd
                    }
                    if (pendingDate in windowStart..windowEnd) {
                        pendingCounts[pendingDate] = (pendingCounts[pendingDate] ?: 0) + 1
                    }
                }
            }

        val points = windowDates.map { iso ->
            DailyProductivityPoint(
                isoDate = iso,
                shortDateLabel = IstTime.shortMonthDayLabel(iso),
                completedCount = completedCounts[iso] ?: 0,
                pendingCount = pendingCounts[iso] ?: 0
            )
        }

        return Productivity30DaySummary(
            days = points,
            totalCompleted = points.sumOf { it.completedCount },
            totalPending = points.sumOf { it.pendingCount },
            windowStartLabel = IstTime.shortMonthDayLabel(windowStart),
            windowEndLabel = IstTime.shortMonthDayLabel(windowEnd)
        )
    }

    fun computeTaskStatusBarData(
        tasks: List<TaskItem>,
        memberUid: String? = null
    ): TaskStatusBarSummary {
        val scoped = tasks.filter { task ->
            !task.archived &&
                task.parsedStatus != TaskStatus.CANCELLED &&
                (memberUid == null || memberUid in task.assigneeUids)
        }

        val stages = listOf(
            Triple("ASSIGNED", "Assigned", TaskStatus.ASSIGNED),
            Triple("IN_PROGRESS", "In Progress", TaskStatus.IN_PROGRESS),
            Triple("SUBMITTED", "Submitted", TaskStatus.SUBMITTED),
            Triple("APPROVED", "Approved", TaskStatus.APPROVED)
        )

        val total = scoped.size
        val bars = stages.map { (stageKey, label, targetStatus) ->
            val group = scoped.filter { it.parsedStatus == targetStatus }
            val count = group.size
            val percentOfActive = if (total > 0) ((count * 100.0) / total).toInt().coerceIn(0, 100) else 0
            TaskStatusBarItem(
                stageKey = stageKey,
                label = label,
                count = count,
                percentOfActive = percentOfActive,
                loggedHours = PointsCalculator.round2(group.sumOf { it.loggedHours }),
                estimatedHours = PointsCalculator.round2(group.sumOf { it.estimatedHours })
            )
        }

        val approvedCount = scoped.count { it.parsedStatus == TaskStatus.APPROVED }
        val overallCompletionPercent = if (total > 0) {
            ((approvedCount * 100.0) / total).toInt().coerceIn(0, 100)
        } else 0

        return TaskStatusBarSummary(
            bars = bars,
            totalActiveTasks = total,
            overallCompletionPercent = overallCompletionPercent,
            maxCount = bars.maxOfOrNull { it.count } ?: 0
        )
    }
}

enum class LeaderboardPeriod(val label: String, val subtitle: String) {
    LIFETIME("Lifetime", "All finalized points earned across sprints"),
    WEEKLY("Weekly", "Current Monday–Sunday (IST) finalized points"),
    MONTHLY("Monthly", "Current calendar month (IST) finalized points")
}

data class LeaderboardEntry(
    val rank: Int,
    val memberUid: String,
    val displayName: String,
    val totalPoints: Double,
    val autoPointsTotal: Double,
    val adjustmentDeltaTotal: Double,
    val approvedTasksCount: Int
)

data class TaskCategorySummary(
    val task: TaskItem,
    val assignments: List<TaskAssignment>,
    val totalAssignedMembers: Int,
    val completedCount: Int,
    val pendingReviewCount: Int,
    val submittedCount: Int,
    val approvedCount: Int,
    val maxAvailablePoints: Double,
    val totalFinalizedPointsEarned: Double,
    val assignedAtMillis: Long,
    val deadlineAtMillis: Long
)

object PointsCalculator {

    private const val MILLIS_PER_HOUR = 3_600_000.0

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun formatMarkNumber(value: Double): String {
        val rounded = round2(value)
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            "%.2f".format(Locale.US, rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun formatPoints(value: Double): String = "${formatMarkNumber(value)} pts"

    fun formatObtainedOverTotal(obtained: Double?, total: Double): String {
        val totalLabel = formatMarkNumber(total.coerceAtLeast(0.0))
        val obtainedLabel = obtained?.let { formatMarkNumber(it.coerceAtLeast(0.0)) } ?: "—"
        return "$obtainedLabel / $totalLabel pts"
    }

    fun effectiveObtainedMarks(assignment: TaskAssignment): Double? {
        assignment.obtainedMarks?.let { return round2(it.coerceAtLeast(0.0)) }
        if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
            return round2(assignment.finalPoints.coerceAtLeast(0.0))
        }
        return null
    }

    fun effectiveObtainedMarks(
        submission: TaskSubmission,
        assignment: TaskAssignment? = null
    ): Double? {
        submission.obtainedMarks?.let { return round2(it.coerceAtLeast(0.0)) }
        assignment?.obtainedMarks?.let { return round2(it.coerceAtLeast(0.0)) }
        if (submission.parsedReviewStatus == SubmissionReviewStatus.APPROVED && assignment != null) {
            return round2(assignment.finalPoints.coerceAtLeast(0.0))
        }
        return null
    }

    fun calculateDurationHours(assignedAtMillis: Long, deadlineAtMillis: Long): Double {
        if (assignedAtMillis <= 0L || deadlineAtMillis <= assignedAtMillis) return 0.0
        return max(0.0, (deadlineAtMillis - assignedAtMillis) / MILLIS_PER_HOUR)
    }

    fun calculateMaxPoints(assignedAtMillis: Long, deadlineAtMillis: Long): Double {
        val durationHours = calculateDurationHours(assignedAtMillis, deadlineAtMillis)
        return round2(durationHours / 2.0)
    }

    fun calculateElapsedHours(assignedAtMillis: Long, firstValidSubmissionAtMillis: Long): Double {
        if (assignedAtMillis <= 0L || firstValidSubmissionAtMillis <= 0L) return 0.0
        return max(0.0, (firstValidSubmissionAtMillis - assignedAtMillis) / MILLIS_PER_HOUR)
    }

    fun calculateAutoEarnedPoints(
        assignedAtMillis: Long,
        deadlineAtMillis: Long,
        firstValidSubmissionAtMillis: Long
    ): Double {
        if (assignedAtMillis <= 0L || deadlineAtMillis <= assignedAtMillis || firstValidSubmissionAtMillis <= 0L) {
            return 0.0
        }
        if (firstValidSubmissionAtMillis >= deadlineAtMillis) {
            return 0.0
        }
        val maxPoints = calculateMaxPoints(assignedAtMillis, deadlineAtMillis)
        val elapsedHours = calculateElapsedHours(assignedAtMillis, firstValidSubmissionAtMillis)
        return round2(max(0.0, maxPoints - (elapsedHours * 0.5)))
    }

    fun effectiveAssignedAtMillis(task: TaskItem): Long {
        if (task.assignedAtMillis > 0L) return task.assignedAtMillis
        val createdMillis = task.createdAt?.toDate()?.time
        if (createdMillis != null && createdMillis > 0L) return createdMillis
        return IstTime.parseIstDateTimeToMillis(task.startDate, IstTime.effectiveTaskStartTime(task))
    }

    fun effectiveDeadlineAtMillis(task: TaskItem): Long {
        if (task.deadlineAtMillis > 0L) return task.deadlineAtMillis
        return IstTime.parseIstDateTimeToMillis(task.dueDate, task.dueTime.ifBlank { "18:00" })
    }

    fun effectiveMaxPoints(task: TaskItem): Double {
        if (task.maxPoints > 0.0) return round2(task.maxPoints)
        return calculateMaxPoints(effectiveAssignedAtMillis(task), effectiveDeadlineAtMillis(task))
    }

    data class EffectivePriorityResult(
        val priority: TaskPriority,
        val manualPriority: TaskPriority,
        val escalated: Boolean,
        val reason: String? = null
    )

    private fun maxTaskPriority(a: TaskPriority, b: TaskPriority): TaskPriority =
        if (a.sortWeight >= b.sortWeight) a else b

    fun effectiveTaskPriority(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis()
    ): EffectivePriorityResult {
        val manualPriority = TaskPriority.fromRaw(task.manualPriority ?: task.priority)
        val storedPriority = TaskPriority.fromRaw(task.priority)
        val basePriority = maxTaskPriority(manualPriority, storedPriority)
        val status = task.parsedStatus
        if (task.archived || status == TaskStatus.APPROVED || status == TaskStatus.CANCELLED) {
            return EffectivePriorityResult(
                priority = basePriority,
                manualPriority = manualPriority,
                escalated = false
            )
        }

        val assignedMs = effectiveAssignedAtMillis(task)
        val deadlineMs = effectiveDeadlineAtMillis(task)
        val todayIst = IstTime.istDateString(nowMillis)
        val assignedDayIst = IstTime.istDateString(assignedMs)
        val todayDayStart = IstTime.isoToIstDayStartMillis(todayIst) ?: 0L
        val assignedDayStart = IstTime.isoToIstDayStartMillis(assignedDayIst) ?: 0L
        val elapsedDaysIst = max(0L, floor((todayDayStart - assignedDayStart) / 86_400_000.0).toLong())
        val hoursRemaining = (deadlineMs - nowMillis) / 3_600_000.0
        val totalWindow = max(1L, deadlineMs - assignedMs).toDouble()
        val progressRatio = max(0.0, (nowMillis - assignedMs) / totalWindow)

        var computed = basePriority
        var reason: String? = null

        when {
            nowMillis > deadlineMs -> {
                computed = TaskPriority.URGENT
                reason = "Overdue deadline"
            }
            task.dueDate == todayIst || (hoursRemaining > 0.0 && hoursRemaining <= 4.0) -> {
                computed = maxTaskPriority(basePriority, TaskPriority.URGENT)
                reason = if (task.dueDate == todayIst) "Due today (IST)" else "Due within 4 hours"
            }
            progressRatio >= 0.7 || (hoursRemaining > 0.0 && hoursRemaining <= 24.0) -> {
                computed = maxTaskPriority(basePriority, TaskPriority.HIGH)
                reason = "Approaching deadline"
            }
            elapsedDaysIst >= 1L || progressRatio >= 0.35 -> {
                computed = maxTaskPriority(basePriority, TaskPriority.MEDIUM)
                reason = "Aging active task"
            }
        }

        val effectivePriority = maxTaskPriority(basePriority, computed)
        val escalated = effectivePriority.sortWeight > manualPriority.sortWeight
        return EffectivePriorityResult(
            priority = effectivePriority,
            manualPriority = manualPriority,
            escalated = escalated,
            reason = if (escalated) reason else null
        )
    }

    fun buildEffectiveAssignmentsForTask(
        task: TaskItem,
        storedAssignments: List<TaskAssignment>,
        members: List<TeamMember>,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>
    ): List<TaskAssignment> {
        val memberLookup = members.associateBy { it.uid }
        val existingByMember = storedAssignments
            .filter { it.taskId == task.id && it.parsedAssignmentStatus != AssignmentStatus.REMOVED }
            .associateBy { it.memberUid }

        val assignedAt = effectiveAssignedAtMillis(task)
        val deadlineAt = effectiveDeadlineAtMillis(task)
        val taskMaxPoints = effectiveMaxPoints(task)

        val orderedUids = (task.assigneeUids + existingByMember.keys).distinct()
        return orderedUids.mapIndexedNotNull { idx, uid ->
            val stored = existingByMember[uid]
            if (stored != null) {
                stored
            } else if (uid in task.assigneeUids) {
                val memberName = memberLookup[uid]?.displayName
                    ?: task.assigneeNames.getOrNull(idx)
                    ?: "Member"
                val memberSubs = submissions
                    .filter { it.taskId == task.id && it.memberUid == uid }
                    .sortedBy { it.revisionNumber }
                val memberProofCount = attachments.count { it.taskId == task.id && it.uploaderUid == uid }
                val firstSub = memberSubs.firstOrNull()
                val lastSub = memberSubs.lastOrNull()
                val firstSubMillis = firstSub?.let {
                    if (it.submittedAtMillis > 0L) it.submittedAtMillis else it.createdAt?.toDate()?.time ?: 0L
                } ?: 0L
                val lastSubMillis = lastSub?.let {
                    if (it.submittedAtMillis > 0L) it.submittedAtMillis else it.createdAt?.toDate()?.time ?: 0L
                } ?: 0L
                val autoPts = if (firstSubMillis > 0L) {
                    calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubMillis)
                } else 0.0
                val approvalStatus = lastSub?.reviewStatus ?: if (task.parsedStatus == TaskStatus.APPROVED) {
                    SubmissionReviewStatus.APPROVED.name
                } else "NOT_SUBMITTED"
                val finalPts = if (approvalStatus == SubmissionReviewStatus.APPROVED.name) autoPts else 0.0
                val workStatus = when {
                    approvalStatus == SubmissionReviewStatus.APPROVED.name -> AssignmentWorkStatus.APPROVED.name
                    approvalStatus == SubmissionReviewStatus.REJECTED.name -> AssignmentWorkStatus.REJECTED.name
                    lastSub != null -> AssignmentWorkStatus.SUBMITTED.name
                    task.parsedStatus == TaskStatus.IN_PROGRESS -> AssignmentWorkStatus.IN_PROGRESS.name
                    task.parsedStatus == TaskStatus.BLOCKED -> AssignmentWorkStatus.BLOCKED.name
                    else -> AssignmentWorkStatus.NOT_STARTED.name
                }
                TaskAssignment(
                    id = "${task.id}_$uid",
                    teamId = task.teamId,
                    taskId = task.id,
                    taskTitle = task.title,
                    adminUid = task.adminUid,
                    memberUid = uid,
                    memberName = memberName,
                    memberEmail = memberLookup[uid]?.email,
                    assignmentStatus = AssignmentStatus.ASSIGNED.name,
                    workStatus = workStatus,
                    progressPercent = lastSub?.progressPercent ?: task.progressPercent,
                    loggedHours = memberSubs.sumOf { it.hoursSpent }.takeIf { it > 0.0 } ?: task.loggedHours,
                    submissionStatus = when {
                        memberSubs.size > 1 -> AssignmentSubmissionStatus.RESUBMITTED.name
                        memberSubs.size == 1 -> AssignmentSubmissionStatus.SUBMITTED.name
                        else -> AssignmentSubmissionStatus.NOT_SUBMITTED.name
                    },
                    submissionCount = memberSubs.size.toLong(),
                    latestSubmissionId = lastSub?.id,
                    latestSubmissionSummary = lastSub?.workCompleted ?: task.latestSubmissionSummary,
                    assignedAtMillis = assignedAt,
                    deadlineAtMillis = deadlineAt,
                    firstSubmittedAt = firstSub?.createdAt,
                    firstSubmittedAtMillis = firstSubMillis,
                    lastSubmittedAt = lastSub?.createdAt,
                    lastSubmittedAtMillis = lastSubMillis,
                    timeTakenMillis = if (firstSubMillis > assignedAt && assignedAt > 0L) firstSubMillis - assignedAt else 0L,
                    maxPoints = taskMaxPoints,
                    autoPoints = autoPts,
                    obtainedMarks = lastSub?.obtainedMarks,
                    finalPoints = finalPts,
                    approvalStatus = approvalStatus,
                    latestFeedback = lastSub?.reviewFeedback ?: task.latestFeedback,
                    proofStatus = if (memberProofCount > 0) ProofStatus.UPLOADED.name else ProofStatus.NONE.name,
                    proofCount = memberProofCount.toLong()
                )
            } else null
        }
    }

    data class TaskSeenSummary(
        val totalAssignees: Int,
        val seenCount: Int,
        val submittedCount: Int,
        val notSeenCount: Int
    ) {
        val viewedOrSubmittedCount: Int get() = seenCount + submittedCount

        val ownerBadgeText: String
            get() = when {
                totalAssignees <= 0 -> "No Assignees"
                submittedCount == totalAssignees -> "Submitted ($submittedCount/$totalAssignees)"
                notSeenCount == 0 && submittedCount > 0 -> "Seen $totalAssignees/$totalAssignees • $submittedCount Sub"
                notSeenCount == 0 -> "All Seen ($totalAssignees/$totalAssignees)"
                viewedOrSubmittedCount == 0 -> "Not Seen (0/$totalAssignees)"
                else -> "Seen $viewedOrSubmittedCount/$totalAssignees"
            }
    }

    fun summarizeTaskSeen(
        task: TaskItem,
        storedAssignments: List<TaskAssignment>,
        members: List<TeamMember> = emptyList(),
        submissions: List<TaskSubmission> = emptyList(),
        attachments: List<TaskAttachment> = emptyList()
    ): TaskSeenSummary {
        val effective = buildEffectiveAssignmentsForTask(
            task = task,
            storedAssignments = storedAssignments,
            members = members,
            submissions = submissions,
            attachments = attachments
        )
        val seenCount = effective.count { it.effectiveSeenStatus == TaskSeenStatus.SEEN }
        val submittedCount = effective.count { it.effectiveSeenStatus == TaskSeenStatus.SUBMITTED }
        val notSeenCount = effective.count { it.effectiveSeenStatus == TaskSeenStatus.NOT_SEEN }
        return TaskSeenSummary(
            totalAssignees = effective.size,
            seenCount = seenCount,
            submittedCount = submittedCount,
            notSeenCount = notSeenCount
        )
    }

    fun computeTaskCategorySummaries(
        tasks: List<TaskItem>,
        storedAssignments: List<TaskAssignment>,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>,
        members: List<TeamMember>,
        pointTransactions: List<PointTransaction>
    ): List<TaskCategorySummary> {
        val txByTask = pointTransactions.groupBy { it.taskId }
        return tasks.filter { !it.archived }.map { task ->
            val assignments = buildEffectiveAssignmentsForTask(
                task = task,
                storedAssignments = storedAssignments,
                members = members,
                submissions = submissions,
                attachments = attachments
            )
            val totalMembers = assignments.size.coerceAtLeast(task.assigneeUids.size)
            val approvedCount = assignments.count { it.approvalStatus == SubmissionReviewStatus.APPROVED.name }
            val pendingReviewCount = assignments.count {
                it.approvalStatus == SubmissionReviewStatus.PENDING.name ||
                    it.approvalStatus == SubmissionReviewStatus.CHANGES_REQUESTED.name
            }
            val submittedCount = assignments.count {
                it.parsedSubmissionStatus != AssignmentSubmissionStatus.NOT_SUBMITTED
            }
            val txTotal = txByTask[task.id]?.sumOf { it.finalPoints } ?: 0.0
            val assignmentPointsTotal = assignments
                .filter { it.approvalStatus == SubmissionReviewStatus.APPROVED.name }
                .sumOf { it.finalPoints }
            val finalizedEarned = round2(maxOf(txTotal, assignmentPointsTotal))

            TaskCategorySummary(
                task = task,
                assignments = assignments,
                totalAssignedMembers = totalMembers,
                completedCount = approvedCount,
                pendingReviewCount = pendingReviewCount,
                submittedCount = submittedCount,
                approvedCount = approvedCount,
                maxAvailablePoints = effectiveMaxPoints(task),
                totalFinalizedPointsEarned = finalizedEarned,
                assignedAtMillis = effectiveAssignedAtMillis(task),
                deadlineAtMillis = effectiveDeadlineAtMillis(task)
            )
        }
    }

    fun computeLeaderboard(
        period: LeaderboardPeriod,
        transactions: List<PointTransaction>,
        members: List<TeamMember>,
        referenceMillis: Long = System.currentTimeMillis(),
        pointAdjustments: List<PointAdjustment> = emptyList()
    ): List<LeaderboardEntry> {
        val periodStartMillis = when (period) {
            LeaderboardPeriod.LIFETIME -> 0L
            LeaderboardPeriod.WEEKLY -> IstTime.currentWeekRangeMillisIst(referenceMillis).first
            LeaderboardPeriod.MONTHLY -> IstTime.currentMonthRangeMillisIst(referenceMillis).first
        }
        val filteredTx = when (period) {
            LeaderboardPeriod.LIFETIME -> transactions
            LeaderboardPeriod.WEEKLY -> {
                val (start, end) = IstTime.currentWeekRangeMillisIst(referenceMillis)
                transactions.filter { it.awardedAtMillis in start..end }
            }
            LeaderboardPeriod.MONTHLY -> {
                val (start, end) = IstTime.currentMonthRangeMillisIst(referenceMillis)
                transactions.filter { it.awardedAtMillis in start..end }
            }
        }
        val scopedManualAdj = pointAdjustments.filter { adj ->
            val isLeaderboardManual =
                adj.adjustmentType == "LEADERBOARD_MANUAL" || adj.taskId == "LEADERBOARD_MANUAL"
            if (!isLeaderboardManual) return@filter false
            if (period == LeaderboardPeriod.LIFETIME) return@filter true
            val ms = adj.createdAt?.toDate()?.time ?: 0L
            ms <= 0L || ms >= periodStartMillis
        }
        val manualDeltaByMember = scopedManualAdj.groupBy { it.memberUid }.mapValues { (_, list) ->
            round2(
                list.sumOf { adj ->
                    adj.deltaPoints ?: (adj.adjustedPoints - adj.previousPoints)
                }
            )
        }
        val txByMember = filteredTx.groupBy { it.memberUid }
        val activeMembers = members.filter {
            it.parsedRole == MemberRole.MEMBER && it.accountStatus == "ACTIVE"
        }
        val rows = activeMembers.map { member ->
            val list = txByMember[member.uid].orEmpty()
            val txTotal = list.sumOf { it.finalPoints }
            val autoTotal = round2(list.sumOf { it.autoPoints })
            val txAdjDelta = list.sumOf { it.finalPoints - it.autoPoints }
            val manualDelta = manualDeltaByMember[member.uid] ?: 0.0
            val total = round2(max(0.0, txTotal + manualDelta))
            val adjDelta = round2(txAdjDelta + manualDelta)
            LeaderboardEntry(
                rank = 0,
                memberUid = member.uid,
                displayName = member.displayName,
                totalPoints = total,
                autoPointsTotal = autoTotal,
                adjustmentDeltaTotal = adjDelta,
                approvedTasksCount = list.size
            )
        }.sortedWith(
            compareByDescending<LeaderboardEntry> { it.totalPoints }
                .thenByDescending { it.approvedTasksCount }
                .thenBy { it.displayName.lowercase() }
        )
        return rows.mapIndexed { idx, item -> item.copy(rank = idx + 1) }
    }
}

