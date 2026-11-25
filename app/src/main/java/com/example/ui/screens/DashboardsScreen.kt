package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.ui.components.AnnouncementPriorityBadge
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MemberPerformanceChart
import com.example.ui.components.OverdueBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TaskStatusDistributionChart
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.WeeklyProductivityChart
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.PremiumGold
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AnalyticsCalculator
import com.example.util.IstTime

@Composable
fun AdminDashboardScreen(
    bundle: WorkspaceDataBundle,
    onCreateTaskClick: () -> Unit,
    onOpenTask: (String) -> Unit,
    onGoToApprovals: () -> Unit,
    onGoToTasks: () -> Unit,
    onGoToAnnouncements: () -> Unit
) {
    val analytics = bundle.analytics
    val memberPerf = bundle.memberPerformance
    val weekDates = remember { IstTime.weekDatesMondayToSunday(0) }
    val weeklyBreakdowns = remember(weekDates, bundle.tasks, bundle.dailyUpdates) {
        AnalyticsCalculator.computeWeeklyBreakdowns(weekDates, bundle.tasks, bundle.dailyUpdates)
    }

    val pendingReviewTasks = remember(bundle.tasks) {
        bundle.tasks.filter { it.parsedStatus == TaskStatus.SUBMITTED && !it.archived }
    }
    val overdueTasks = remember(bundle.tasks) {
        bundle.tasks.filter { IstTime.isTaskOverdue(it) }
    }
    val upcomingDeadlines = remember(bundle.tasks) {
        bundle.tasks
            .filter { !it.archived && it.parsedStatus !in setOf(TaskStatus.APPROVED, TaskStatus.CANCELLED) }
            .sortedBy { it.dueDate }
            .take(5)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Hero Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(ForestGreen, DarkNavy)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bundle.team.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${IstTime.todayReadable()} • ${bundle.team.timezone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForestGreenContainer
                                )
                            }
                            Surface(
                                color = PremiumGold,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ADMIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkNavy,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onCreateTaskClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_quick_assign_task")
                            ) {
                                Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Assign Task")
                            }
                            OutlinedButton(
                                onClick = onGoToApprovals,
                                border = BorderStroke(1.dp, PremiumGold),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, tint = PremiumGold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Review (${analytics.pendingApprovalCount})", color = PureWhite)
                            }
                        }
                    }
                }
            }
        }

        // 9 Summary KPI Cards (3x3 responsive rows)
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "Workspace Overview", subtitle = "Live Firestore metrics")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Team Members",
                        value = analytics.totalMembers.toString(),
                        subtitle = "${analytics.activeMembers} active",
                        icon = Icons.Rounded.Group,
                        accentColor = ForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Total Tasks",
                        value = analytics.totalTasks.toString(),
                        subtitle = "${analytics.completionRatePercent}% approved",
                        icon = Icons.AutoMirrored.Rounded.Assignment,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToTasks
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Assigned",
                        value = analytics.assignedCount.toString(),
                        icon = Icons.Rounded.PendingActions,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "In Progress",
                        value = analytics.inProgressCount.toString(),
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Submitted",
                        value = analytics.submittedCount.toString(),
                        icon = Icons.Rounded.UploadFile,
                        accentColor = ForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Approved",
                        value = analytics.approvedCount.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Pending Review",
                        value = analytics.pendingApprovalCount.toString(),
                        icon = Icons.AutoMirrored.Rounded.FactCheck,
                        accentColor = PremiumGold,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToApprovals
                    )
                    KpiMetricCard(
                        title = "Overdue",
                        value = analytics.overdueCount.toString(),
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = DangerRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Analytics Charts (Real Database Data)
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeeklyProductivityChart(breakdowns = weeklyBreakdowns)
                TaskStatusDistributionChart(analytics = analytics)
                MemberPerformanceChart(stats = memberPerf)
            }
        }

        // Pending Approvals Queue
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Pending Approvals (${pendingReviewTasks.size})",
                    subtitle = "Submitted work awaiting admin decision",
                    actionLabel = "Open Queue",
                    onAction = onGoToApprovals
                )
                if (pendingReviewTasks.isEmpty()) {
                    TeamFlowEmptyState(
                        title = "All Caught Up",
                        subtitle = "No task submissions are currently waiting for review."
                    )
                } else {
                    pendingReviewTasks.take(4).forEach { task ->
                        DashboardTaskCompactCard(task = task, onClick = { onOpenTask(task.id) })
                    }
                }
            }
        }

        // Overdue & Upcoming Deadlines
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Deadlines & Overdue (${overdueTasks.size} overdue)",
                    actionLabel = "All Tasks",
                    onAction = onGoToTasks
                )
                if (upcomingDeadlines.isEmpty()) {
                    Text(
                        "No active deadlines right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    upcomingDeadlines.forEach { task ->
                        DashboardTaskCompactCard(task = task, onClick = { onOpenTask(task.id) })
                    }
                }
            }
        }

        // Latest Announcements & Recent Activity
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Latest Announcements",
                    actionLabel = "Manage",
                    onAction = onGoToAnnouncements
                )
                if (bundle.announcements.isEmpty()) {
                    Text(
                        "No announcements published yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bundle.announcements.take(2).forEach { ann ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ann.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    AnnouncementPriorityBadge(ann.parsedPriority)
                                }
                                Text(
                                    ann.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (bundle.activityLogs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recent Team Activity",
                    subtitle = "Immutable audit trail",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
            items(bundle.activityLogs.take(6), key = { it.id }) { log ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${log.actorName} • ${log.targetTitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                log.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            IstTime.formatTimestamp(log.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MemberDashboardScreen(
    memberName: String,
    bundle: WorkspaceDataBundle,
    onOpenTask: (String) -> Unit,
    onStartTask: (TaskItem) -> Unit,
    onGoToTasks: () -> Unit,
    onOpenDailyUpdate: () -> Unit,
    onGoToNotifications: () -> Unit,
    onGoToReports: () -> Unit
) {
    val myTasks = remember(bundle.tasks) { bundle.tasks.filter { !it.archived } }
    val approvedCount = remember(myTasks) { myTasks.count { it.parsedStatus == TaskStatus.APPROVED } }
    val pendingCount = remember(myTasks) {
        myTasks.count { it.parsedStatus in setOf(TaskStatus.ASSIGNED, TaskStatus.REJECTED, TaskStatus.BLOCKED) }
    }
    val inProgressCount = remember(myTasks) { myTasks.count { it.parsedStatus == TaskStatus.IN_PROGRESS } }
    val overdueCount = remember(myTasks) { myTasks.count { IstTime.isTaskOverdue(it) } }
    val activeScope = myTasks.count { it.parsedStatus != TaskStatus.CANCELLED }
    val completionPct = if (activeScope > 0) (approvedCount * 100) / activeScope else 0

    val focusTasks = remember(myTasks) {
        myTasks.filter { task ->
            val st = task.parsedStatus
            st != TaskStatus.APPROVED && st != TaskStatus.CANCELLED && (
                IstTime.isDueToday(task) ||
                    task.parsedPriority == TaskPriority.URGENT ||
                    task.parsedPriority == TaskPriority.HIGH ||
                    st == TaskStatus.REJECTED ||
                    IstTime.isTaskOverdue(task)
                )
        }.sortedByDescending { it.parsedPriority.sortWeight }
    }

    val weekDates = remember { IstTime.weekDatesMondayToSunday(0) }
    val weeklyBreakdowns = remember(weekDates, myTasks, bundle.dailyUpdates) {
        AnalyticsCalculator.computeWeeklyBreakdowns(weekDates, myTasks, bundle.dailyUpdates)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("member_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Personalized Welcome Banner
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(ForestGreen, DarkNavy)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Good day, $memberName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${IstTime.todayReadable()} • ${bundle.team.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForestGreenContainer
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Official Approval Completion",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForestGreenContainer
                                )
                                Text(
                                    "$completionPct% ($approvedCount/$activeScope)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PremiumGold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { completionPct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = PremiumGold,
                                trackColor = PureWhite.copy(alpha = 0.2f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionHeader(title = "Quick Actions")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Rounded.EditCalendar,
                        label = "Daily Update",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDailyUpdate
                    )
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Rounded.Assignment,
                        label = "My Tasks",
                        modifier = Modifier.weight(1f),
                        onClick = onGoToTasks
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.Notifications,
                        label = "Alerts (${bundle.unreadNotificationCount})",
                        modifier = Modifier.weight(1f),
                        onClick = onGoToNotifications
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.Assessment,
                        label = "My Reports",
                        modifier = Modifier.weight(1f),
                        onClick = onGoToReports
                    )
                }
            }
        }

        // Personal KPIs
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Assigned",
                        value = myTasks.size.toString(),
                        icon = Icons.AutoMirrored.Rounded.Assignment,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Approved",
                        value = approvedCount.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "In Progress",
                        value = inProgressCount.toString(),
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Pending Action",
                        value = pendingCount.toString(),
                        icon = Icons.Rounded.PendingActions,
                        accentColor = ForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Overdue",
                        value = overdueCount.toString(),
                        icon = Icons.Rounded.Schedule,
                        accentColor = DangerRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Today's Focus
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Today's Focus (${focusTasks.size})",
                    subtitle = "Urgent, due today, or requiring resubmission",
                    actionLabel = "All Tasks",
                    onAction = onGoToTasks
                )
                if (focusTasks.isEmpty()) {
                    TeamFlowEmptyState(
                        title = "Clear Focus Queue",
                        subtitle = "No urgent deadlines or rejected tasks right now.",
                        actionLabel = "Log Daily Update",
                        onAction = onOpenDailyUpdate
                    )
                } else {
                    focusTasks.take(5).forEach { task ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TaskPriorityBadge(task.parsedPriority)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaskStatusBadge(task.parsedStatus)
                                    if (IstTime.isTaskOverdue(task)) OverdueBadge()
                                    Text(
                                        text = "Due ${task.dueDate} ${task.dueTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (task.parsedStatus == TaskStatus.ASSIGNED) {
                                    OutlinedButton(
                                        onClick = { onStartTask(task) },
                                        modifier = Modifier.height(36.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Start Task", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Weekly Activity Chart
        item {
            WeeklyProductivityChart(
                breakdowns = weeklyBreakdowns,
                modifier = Modifier.widthIn(max = 760.dp)
            )
        }

        // Recent Admin Feedback
        val feedbackTasks = myTasks.filter { !it.latestFeedback.isNullOrBlank() }.take(3)
        if (feedbackTasks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(title = "Recent Admin Feedback")
                    feedbackTasks.forEach { task ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    TaskStatusBadge(task.parsedStatus)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    task.latestFeedback.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSlate),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = ForestGreen, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardTaskCompactCard(
    task: TaskItem,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSlate),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TaskPriorityBadge(task.parsedPriority)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskStatusBadge(task.parsedStatus)
                if (IstTime.isTaskOverdue(task)) OverdueBadge()
                Text(
                    text = "${task.assigneeNames.joinToString()} • Due ${task.dueDate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
