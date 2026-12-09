package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AssignmentStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.repository.filterDuePendingScheduledTasks
import com.example.ui.components.AccessWindowLockedBadge
import com.example.ui.components.AnnouncementPriorityBadge
import com.example.ui.components.JoinRequestsActivityLogCard
import com.example.ui.components.JoinRequestsStatusVisualizerCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MemberDeliveryProgressCard
import com.example.ui.components.OverdueBadge
import com.example.ui.components.OverlappingAvatarGroup
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.ScheduledTaskReminderBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskSeenSummaryBadge
import com.example.ui.components.TaskStatusBarChartCard
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.WorkspaceTypeBadge
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGrey
import com.example.ui.theme.SoftGreyText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftLimeContainer
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AnalyticsCalculator
import com.example.util.IstTime
import com.example.util.PointsCalculator
import java.util.Calendar

private fun istTimeGreeting(): String {
    val hour = Calendar.getInstance(IstTime.timeZone).get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun AdminDashboardScreen(
    bundle: WorkspaceDataBundle,
    userName: String = "Workspace Leader",
    onCreateTaskClick: () -> Unit,
    onOpenTask: (String) -> Unit,
    onGoToApprovals: () -> Unit,
    onGoToTasks: () -> Unit,
    onViewPendingScheduledTasks: () -> Unit = onGoToTasks,
    onCheckDueScheduledReminders: () -> Unit = {},
    onGoToAnnouncements: () -> Unit,
    onGoToJoinRequests: () -> Unit = {}
) {
    val analytics = bundle.analytics
    val memberPerf = bundle.memberPerformance
    val statusBarSummary = remember(bundle.tasks) {
        AnalyticsCalculator.computeTaskStatusBarData(bundle.tasks)
    }
    val greeting = remember { istTimeGreeting() }

    LaunchedEffect(bundle.team.id, bundle.scheduledTasks) {
        onCheckDueScheduledReminders()
    }

    val duePendingCount = remember(bundle.scheduledTasks) {
        filterDuePendingScheduledTasks(bundle.scheduledTasks, System.currentTimeMillis()).size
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
            .background(SoftBackground)
            .testTag("admin_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (duePendingCount > 0) {
            item {
                ScheduledTaskReminderBanner(
                    pendingCount = duePendingCount,
                    onViewScheduled = onViewPendingScheduledTasks,
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                )
            }
        }
        // Welcome Hero Card with Soft Pastel Gradient
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.8f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PastelHeroBrush)
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$greeting,",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PrimaryBlack.copy(alpha = 0.72f),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = userName,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = PrimaryBlack,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${IstTime.todayReadable()} • ${bundle.team.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryBlack.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = PureWhite.copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, PureWhite)
                                ) {
                                    Text(
                                        text = bundle.currentUserRole.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                WorkspaceTypeBadge(bundle.team.parsedWorkspaceType)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onCreateTaskClick,
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlack,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("admin_quick_assign_task")
                            ) {
                                Icon(Icons.Outlined.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Assign Task", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Button(
                                onClick = onGoToApprovals,
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PureWhite,
                                    contentColor = PrimaryBlack
                                ),
                                border = BorderStroke(1.dp, SoftBorder),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.FactCheck,
                                    contentDescription = null,
                                    tint = PrimaryBlack,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Review (${analytics.pendingApprovalCount})",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Workspace Overview (All 8 KPI Statistic Cards)
        item {
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                val isWide = maxWidth >= 660.dp
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Workspace Overview",
                        subtitle = "Real-time team and task metrics"
                    )
                    val kpiCards = listOf(
                        Triple("Team Members", analytics.totalMembers.toString(), "${analytics.activeMembers} active") to Triple(Icons.Outlined.Group, PrimaryBlack, SoftPeach),
                        Triple("Total Tasks", analytics.totalTasks.toString(), "${analytics.completionRatePercent}% approved") to Triple(Icons.AutoMirrored.Outlined.Assignment, AccentBlue, SoftBlueContainer),
                        Triple("Assigned Tasks", analytics.assignedCount.toString(), "Queued to start") to Triple(Icons.Outlined.PendingActions, SoftGreyText, SoftGrey),
                        Triple("In Progress", analytics.inProgressCount.toString(), "Active work") to Triple(Icons.AutoMirrored.Outlined.TrendingUp, SoftLavenderText, SoftLavender),
                        Triple("Submitted", analytics.submittedCount.toString(), "Ready for review") to Triple(Icons.Outlined.UploadFile, AccentBlue, SoftBlueContainer),
                        Triple("Approved", analytics.approvedCount.toString(), "Completed") to Triple(Icons.Outlined.CheckCircle, LimeGreenText, SoftLimeContainer),
                        Triple("Pending", analytics.pendingApprovalCount.toString(), "Awaiting action") to Triple(Icons.AutoMirrored.Outlined.FactCheck, SoftOrangeText, SoftOrangeContainer),
                        Triple("Overdue", analytics.overdueCount.toString(), "Needs attention") to Triple(Icons.Outlined.WarningAmber, SoftRedText, SoftRedContainer)
                    )
                    val columns = if (isWide) 4 else 2
                    kpiCards.chunked(columns).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { (textTriple, styleTriple) ->
                                val (title, value, sub) = textTriple
                                val (icon, fg, bg) = styleTriple
                                val clickHandler: (() -> Unit)? = when (title) {
                                    "Total Tasks" -> onGoToTasks
                                    "Pending", "Submitted" -> onGoToApprovals
                                    else -> null
                                }
                                KpiMetricCard(
                                    title = title,
                                    value = value,
                                    subtitle = sub,
                                    icon = icon,
                                    accentColor = fg,
                                    iconContainerColor = bg,
                                    modifier = Modifier.weight(1f),
                                    onClick = clickHandler
                                )
                            }
                        }
                    }
                }
            }
        }

        // Workspace Join Requests Status Visualizer (Pending, Accepted, Rejected color-coded chips)
        item {
            JoinRequestsStatusVisualizerCard(
                joinRequests = bundle.joinRequests,
                title = "Join Requests Status",
                onOpenWaitingList = onGoToJoinRequests,
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .testTag("admin_dashboard_join_requests_visualizer")
            )
        }

        // Workspace Join Requests Activity Log (Submitted, Accepted, Rejected timestamps & admin attribution)
        item {
            JoinRequestsActivityLogCard(
                joinRequests = bundle.joinRequests,
                activityLogs = bundle.activityLogs,
                workspaceName = bundle.team.name,
                onOpenWaitingList = onGoToJoinRequests,
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .testTag("admin_dashboard_join_requests_activity_log")
            )
        }

        // Task Progress Bar Chart & Member Delivery Progress
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_progress_overview_section"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TaskStatusBarChartCard(
                    summary = statusBarSummary,
                    title = "Workspace Task Status Overview"
                )
                MemberDeliveryProgressCard(stats = memberPerf)
            }
        }

        // Pending Approvals Queue
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Pending Approvals (${pendingReviewTasks.size})",
                    subtitle = "Submitted work awaiting decision",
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
                        DashboardTaskCompactCard(
                            task = task,
                            taskAssignments = bundle.taskAssignments.filter {
                                it.taskId == task.id && it.parsedAssignmentStatus != AssignmentStatus.REMOVED
                            },
                            onClick = { onOpenTask(task.id) }
                        )
                    }
                }
            }
        }

        // Overdue & Upcoming Deadlines
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Deadlines & Overdue (${overdueTasks.size} overdue)",
                    actionLabel = "All Tasks",
                    onAction = onGoToTasks
                )
                if (upcomingDeadlines.isEmpty()) {
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No active deadlines right now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    upcomingDeadlines.forEach { task ->
                        DashboardTaskCompactCard(
                            task = task,
                            taskAssignments = bundle.taskAssignments.filter {
                                it.taskId == task.id && it.parsedAssignmentStatus != AssignmentStatus.REMOVED
                            },
                            onClick = { onOpenTask(task.id) }
                        )
                    }
                }
            }
        }

        // Latest Announcements
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Latest Announcements",
                    actionLabel = "Manage",
                    onAction = onGoToAnnouncements
                )
                if (bundle.announcements.isEmpty()) {
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No announcements published yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    bundle.announcements.take(2).forEach { ann ->
                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        ann.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    AnnouncementPriorityBadge(ann.parsedPriority)
                                }
                                Text(
                                    ann.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = SecondaryText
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
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
            items(bundle.activityLogs.take(6), key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${log.actorName} • ${log.targetTitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                log.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            IstTime.formatTimestamp(log.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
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
    currentUserId: String = "",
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
    val greeting = remember { istTimeGreeting() }

    val focusTasks = remember(myTasks) {
        myTasks.filter { task ->
            val st = task.parsedStatus
            st != TaskStatus.APPROVED && st != TaskStatus.CANCELLED && (
                IstTime.isDueToday(task) ||
                    IstTime.isDeadlineApproaching(task) ||
                    st == TaskStatus.REJECTED ||
                    IstTime.isTaskOverdue(task)
                )
        }.sortedBy { it.dueDate }
    }

    val myStatusBarSummary = remember(myTasks) {
        AnalyticsCalculator.computeTaskStatusBarData(myTasks)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("member_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Personalized Pastel Welcome Banner
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.8f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PastelHeroBrush)
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "$greeting,",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PrimaryBlack.copy(alpha = 0.72f),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = memberName,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = PrimaryBlack,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${IstTime.todayReadable()} • ${bundle.team.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryBlack.copy(alpha = 0.68f)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PillBadge(
                                    text = bundle.currentUserRole.label.uppercase(),
                                    containerColor = PureWhite.copy(alpha = 0.88f),
                                    contentColor = PrimaryBlack
                                )
                                WorkspaceTypeBadge(bundle.team.parsedWorkspaceType)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Official Approval Completion",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryBlack.copy(alpha = 0.75f)
                                )
                                Text(
                                    "$completionPct% ($approvedCount/$activeScope)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                            }
                            LinearProgressIndicator(
                                progress = { completionPct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                color = PrimaryBlack,
                                trackColor = PureWhite.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionHeader(title = "Quick Actions")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.EditCalendar,
                        label = "Daily Update",
                        iconBg = SoftPeach,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDailyUpdate
                    )
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        label = "My Tasks",
                        iconBg = SoftLavender,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToTasks
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.Notifications,
                        label = "Alerts (${bundle.unreadNotificationCount})",
                        iconBg = SoftPink,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToNotifications
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.Assessment,
                        label = "My Reports",
                        iconBg = SoftLimeContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToReports
                    )
                }
            }
        }

        // Personal KPIs
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Assigned",
                        value = myTasks.size.toString(),
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        accentColor = AccentBlue,
                        iconContainerColor = SoftBlueContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Approved",
                        value = approvedCount.toString(),
                        icon = Icons.Outlined.CheckCircle,
                        accentColor = LimeGreenText,
                        iconContainerColor = SoftLimeContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "In Progress",
                        value = inProgressCount.toString(),
                        icon = Icons.AutoMirrored.Outlined.TrendingUp,
                        accentColor = SoftLavenderText,
                        iconContainerColor = SoftLavender,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Pending Action",
                        value = pendingCount.toString(),
                        icon = Icons.Outlined.PendingActions,
                        accentColor = SoftOrangeText,
                        iconContainerColor = SoftOrangeContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Overdue",
                        value = overdueCount.toString(),
                        icon = Icons.Outlined.Schedule,
                        accentColor = SoftRedText,
                        iconContainerColor = SoftRedContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Today's Focus
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp),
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
                        val myAssignment = bundle.taskAssignments.firstOrNull {
                            it.taskId == task.id &&
                                (currentUserId.isBlank() || it.memberUid == currentUserId) &&
                                it.parsedAssignmentStatus != AssignmentStatus.REMOVED
                        }
                        val accessLocked = IstTime.isTaskAccessWindowLockedForMember(
                            task = task,
                            assignment = myAssignment,
                            isPrivileged = bundle.isAdmin
                        )
                        val effPriority = PointsCalculator.effectiveTaskPriority(task)
                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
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
                                        color = PrimaryBlack,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaskStatusBadge(task.parsedStatus)
                                    TaskPriorityBadge(effPriority)
                                    if (accessLocked) AccessWindowLockedBadge()
                                    if (IstTime.isTaskOverdue(task)) OverdueBadge()
                                    Text(
                                        text = "Due ${task.dueDate} ${task.dueTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                                if (!accessLocked && task.parsedStatus == TaskStatus.ASSIGNED) {
                                    OutlinedButton(
                                        onClick = { onStartTask(task) },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        modifier = Modifier.height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryBlack)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Start Task", style = MaterialTheme.typography.labelMedium, color = PrimaryBlack)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Personal Task Progress Bar Chart
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .testTag("member_dashboard_progress_section"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TaskStatusBarChartCard(
                    summary = myStatusBarSummary,
                    title = "My Task Status Overview"
                )
            }
        }

        // Recent Admin Feedback
        val feedbackTasks = myTasks.filter { !it.latestFeedback.isNullOrBlank() }.take(3)
        if (feedbackTasks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 820.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(title = "Recent Admin Feedback")
                    feedbackTasks.forEach { task ->
                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TaskStatusBadge(task.parsedStatus)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    task.latestFeedback.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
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
    iconBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = PrimaryBlack, modifier = Modifier.size(18.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlack,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardTaskCompactCard(
    task: TaskItem,
    taskAssignments: List<TaskAssignment> = emptyList(),
    onClick: () -> Unit
) {
    val seenSummary = remember(task.id, task.assigneeUids, taskAssignments) {
        if (task.assigneeUids.isNotEmpty()) {
            PointsCalculator.summarizeTaskSeen(task = task, storedAssignments = taskAssignments)
        } else null
    }
    Card(
        onClick = onClick,
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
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
                    color = PrimaryBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    TaskStatusBadge(task.parsedStatus)
                    if (seenSummary != null) {
                        TaskSeenSummaryBadge(
                            summary = seenSummary,
                            modifier = Modifier.testTag("task_compact_seen_summary_${task.id}")
                        )
                    }
                    if (IstTime.isTaskOverdue(task)) OverdueBadge()
                    Text(
                        text = "Due ${task.dueDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OverlappingAvatarGroup(names = task.assigneeNames, maxVisible = 3, avatarSize = 26.dp)
            }
        }
    }
}
