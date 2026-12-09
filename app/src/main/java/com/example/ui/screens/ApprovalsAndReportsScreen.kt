package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ReportFormat
import com.example.data.model.ReportType
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.TeamReport
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.MemberDeliveryProgressCard
import com.example.ui.components.OverlappingAvatarGroup
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.ReviewSubmissionDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskProgressOverviewCard
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AnalyticsCalculator
import com.example.util.IstTime
import com.example.util.OfficeReportGenerator
import com.example.util.PdfReportGenerator
import com.example.util.PointsCalculator

@Composable
fun ApprovalsScreen(
    bundle: WorkspaceDataBundle,
    submittedQueue: Map<String, List<TaskSubmission>>,
    onRefreshQueue: () -> Unit,
    onOpenTask: (String) -> Unit,
    onReviewSubmission: (TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?) -> Unit,
    onReviewSubmissionAsync: ((TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?, (Result<Unit>) -> Unit) -> Unit)? = null,
    onSaveSubmissionObtainedMarks: (TaskItem, TaskSubmission, Double, (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb -> cb(Result.success(Unit)) }
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeReviewPair by remember { mutableStateOf<Pair<TaskItem, TaskSubmission>?>(null) }
    var reviewSubmitting by remember { mutableStateOf(false) }
    var reviewDialogError by remember { mutableStateOf<String?>(null) }

    val submittedTasks = remember(bundle.tasks) {
        bundle.tasks.filter { it.parsedStatus == TaskStatus.SUBMITTED && !it.archived }
    }

    LaunchedEffect(submittedTasks.size) {
        onRefreshQueue()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("approvals_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = PureWhite,
            contentColor = PrimaryBlack,
            indicator = { tabPositions ->
                tabPositions.getOrNull(selectedTab)?.let { pos ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(pos),
                        color = PrimaryBlack
                    )
                }
            },
            divider = { HorizontalDivider(color = SoftBorder) }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                selectedContentColor = PrimaryBlack,
                unselectedContentColor = SecondaryText,
                text = { Text("Pending (${submittedTasks.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                selectedContentColor = PrimaryBlack,
                unselectedContentColor = SecondaryText,
                text = { Text("Approval History (${bundle.approvalHistory.size})") }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (selectedTab == 0) {
                if (submittedTasks.isEmpty()) {
                    item {
                        TeamFlowEmptyState(
                            title = "No Pending Submissions",
                            subtitle = "All submitted member work has been reviewed.",
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                } else {
                    items(submittedTasks, key = { it.id }) { task ->
                        val submissions = submittedQueue[task.id].orEmpty()
                        val latestPending = submissions.firstOrNull {
                            it.parsedReviewStatus == SubmissionReviewStatus.PENDING
                        } ?: submissions.firstOrNull()

                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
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
                                        task.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TaskStatusBadge(task.parsedStatus)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (task.assigneeNames.isNotEmpty()) {
                                        OverlappingAvatarGroup(names = task.assigneeNames, maxVisible = 3, avatarSize = 24.dp)
                                    }
                                    Text(
                                        "Assignees: ${task.assigneeNames.joinToString()} • Due ${task.dueDate}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                                if (latestPending != null) {
                                    val taskTotalPts = PointsCalculator.effectiveMaxPoints(task)
                                    val subObtained = PointsCalculator.effectiveObtainedMarks(latestPending)
                                    Text(
                                        "Rev #${latestPending.revisionNumber} by ${latestPending.memberName} (${latestPending.progressPercent}%, ${latestPending.hoursSpent}h) • Marks: ${PointsCalculator.formatObtainedOverTotal(subObtained, taskTotalPts)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AccentBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        latestPending.workCompleted,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PrimaryBlack
                                    )
                                } else if (!task.latestSubmissionSummary.isNullOrBlank()) {
                                    Text(task.latestSubmissionSummary, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onOpenTask(task.id) },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Inspect Details")
                                    }
                                    if (latestPending != null) {
                                        Button(
                                            onClick = { activeReviewPair = task to latestPending },
                                            shape = TeamFlowButtonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = LimeGreen, contentColor = LimeGreenText),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Review", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (bundle.approvalHistory.isEmpty()) {
                    item {
                        TeamFlowEmptyState(
                            title = "No Approval History",
                            subtitle = "Approved and rejected submissions appear here in an immutable audit log.",
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                } else {
                    items(bundle.approvalHistory, key = { it.id }) { item ->
                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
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
                                        item.taskTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    ReviewStatusBadge(SubmissionReviewStatus.fromRaw(item.decision))
                                }
                                Text(
                                    "Member: ${item.memberName} • Reviewed by ${item.reviewerName} • ${IstTime.formatTimestamp(item.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                                Text(item.feedback, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                            }
                        }
                    }
                }
            }
        }
    }

    activeReviewPair?.let { (task, sub) ->
        val estAutoPts = remember(task.id, sub.id) {
            val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
            val deadlineAt = PointsCalculator.effectiveDeadlineAtMillis(task)
            val subMillis = if (sub.submittedAtMillis > 0L) sub.submittedAtMillis
            else sub.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            PointsCalculator.calculateAutoEarnedPoints(assignedAt, deadlineAt, subMillis)
        }
        val taskTotalPts = PointsCalculator.effectiveMaxPoints(task)
        ReviewSubmissionDialog(
            taskTitle = task.title,
            submission = sub,
            estimatedAutoPoints = estAutoPts,
            maxPoints = taskTotalPts,
            isSubmitting = reviewSubmitting,
            externalError = reviewDialogError,
            onSaveObtainedMarks = { marks ->
                reviewSubmitting = true
                reviewDialogError = null
                onSaveSubmissionObtainedMarks(task, sub, marks) { res ->
                    reviewSubmitting = false
                    res.onSuccess {
                        reviewDialogError = null
                        activeReviewPair = null
                    }.onFailure { err ->
                        reviewDialogError = err.localizedMessage ?: "Failed to save obtained marks."
                    }
                }
            },
            onDismiss = {
                if (!reviewSubmitting) {
                    reviewDialogError = null
                    activeReviewPair = null
                }
            },
            onReview = { decision, fb, manualPts, reason ->
                if (onReviewSubmissionAsync != null) {
                    reviewSubmitting = true
                    reviewDialogError = null
                    onReviewSubmissionAsync(task, sub, decision, fb, manualPts, reason) { res ->
                        reviewSubmitting = false
                        res.onSuccess {
                            reviewDialogError = null
                            activeReviewPair = null
                        }.onFailure { err ->
                            reviewDialogError = err.localizedMessage ?: "Failed to review submission."
                        }
                    }
                } else {
                    onReviewSubmission(task, sub, decision, fb, manualPts, reason)
                    activeReviewPair = null
                }
            }
        )
    }
}

@Composable
fun ReportsScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    currentUserName: String,
    onSaveGeneratedReport: (
        reportType: ReportType,
        title: String,
        dateRangeLabel: String,
        targetMemberUid: String?,
        targetMemberName: String?,
        targetTaskId: String?,
        taskCount: Long,
        approvedCount: Long,
        dailyUpdatesCount: Long,
        totalHours: Double,
        fileName: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteReport: (TeamReport) -> Unit = {}
) {
    val context = LocalContext.current
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    var selectedReportType by rememberSaveable { mutableStateOf(ReportType.WEEKLY_TEAM) }
    var selectedFormat by rememberSaveable { mutableStateOf(ReportFormat.PDF) }
    var selectedMemberUid by rememberSaveable { mutableStateOf<String?>(if (bundle.isAdmin) null else currentUserId) }
    var selectedStatusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var customStartDate by rememberSaveable { mutableStateOf(IstTime.daysAgoDate(30)) }
    var customEndDate by rememberSaveable { mutableStateOf(IstTime.todayDate()) }
    var pdfResultMessage by remember { mutableStateOf<String?>(null) }
    var lastGeneratedUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var lastGeneratedFormat by remember { mutableStateOf(ReportFormat.PDF) }
    var reportPendingDelete by remember { mutableStateOf<TeamReport?>(null) }
    var inspectingReport by remember { mutableStateOf<TeamReport?>(null) }

    var memberDropdownOpen by remember { mutableStateOf(false) }
    var statusDropdownOpen by remember { mutableStateOf(false) }

    val weekDates = remember(weekOffset) { IstTime.weekDatesMondayToSunday(weekOffset) }
    val weeklyBreakdowns = remember(weekDates, bundle.tasks, bundle.dailyUpdates) {
        AnalyticsCalculator.computeWeeklyBreakdowns(weekDates, bundle.tasks, bundle.dailyUpdates)
    }

    // Enforce member report isolation: members can only generate reports for their own data
    val effectiveMemberUid = if (bundle.isAdmin) selectedMemberUid else currentUserId

    val filteredTasks = remember(
        bundle.tasks,
        selectedReportType,
        effectiveMemberUid,
        selectedStatusFilter,
        customStartDate,
        customEndDate,
        weekDates
    ) {
        bundle.tasks
            .filter { !it.archived }
            .filter { effectiveMemberUid == null || effectiveMemberUid in it.assigneeUids }
            .filter { selectedStatusFilter == null || it.status == selectedStatusFilter }
            .filter { task ->
                when (selectedReportType) {
                    ReportType.DAILY_TEAM -> task.dueDate == IstTime.todayDate() || task.startDate == IstTime.todayDate()
                    ReportType.WEEKLY_TEAM -> task.dueDate in weekDates.first()..weekDates.last() ||
                        task.startDate in weekDates.first()..weekDates.last()
                    ReportType.MONTHLY_TEAM -> task.dueDate >= IstTime.daysAgoDate(30)
                    ReportType.CUSTOM_RANGE -> task.dueDate in customStartDate..customEndDate
                    else -> true
                }
            }
    }

    val filteredUpdates = remember(bundle.dailyUpdates, effectiveMemberUid, selectedReportType, weekDates, customStartDate, customEndDate) {
        bundle.dailyUpdates
            .filter { effectiveMemberUid == null || it.memberUid == effectiveMemberUid }
            .filter { upd ->
                when (selectedReportType) {
                    ReportType.DAILY_TEAM -> upd.date == IstTime.todayDate()
                    ReportType.WEEKLY_TEAM -> upd.date in weekDates.first()..weekDates.last()
                    ReportType.MONTHLY_TEAM -> upd.date >= IstTime.daysAgoDate(30)
                    ReportType.CUSTOM_RANGE -> upd.date in customStartDate..customEndDate
                    else -> true
                }
            }
    }

    val scopedPerformance = remember(bundle.memberPerformance, effectiveMemberUid) {
        if (effectiveMemberUid == null) bundle.memberPerformance
        else bundle.memberPerformance.filter { it.memberUid == effectiveMemberUid }
    }

    val scopedProgressMetrics = remember(filteredTasks, effectiveMemberUid) {
        AnalyticsCalculator.computeTaskProgressMetrics(filteredTasks, effectiveMemberUid)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("reports_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            TaskProgressOverviewCard(
                metrics = scopedProgressMetrics,
                title = "Report Scope Progress",
                modifier = Modifier.widthIn(max = 820.dp)
            )
        }

        item {
            MemberDeliveryProgressCard(
                stats = scopedPerformance,
                modifier = Modifier.widthIn(max = 820.dp)
            )
        }

        // Weekly Breakdown Summary (Mon-Sun)
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Weekly Activity Breakdown (Mon–Sun)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                            Text(
                                "${weekDates.first()} to ${weekDates.last()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                        Row {
                            IconButton(onClick = { weekOffset -= 1 }) {
                                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous week", tint = PrimaryBlack)
                            }
                            IconButton(onClick = { weekOffset += 1 }) {
                                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next week", tint = PrimaryBlack)
                            }
                        }
                    }

                    weeklyBreakdowns.forEach { day ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${day.dayLabel} (${day.isoDate})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
                            Text(
                                "Assigned ${day.assignedCount} • Sub ${day.submittedCount} • Appr ${day.approvedCount} • Updates ${day.dailyUpdatesCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            }
        }

        // Multi-Format Report Builder
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionHeader(
                        title = "Export Report (PDF, Word, Excel)",
                        subtitle = if (bundle.isAdmin) "Team & individual reports (Asia/Kolkata)" else "Personal performance export"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val availableTypes = if (bundle.isAdmin) {
                            ReportType.entries
                        } else {
                            listOf(
                                ReportType.INDIVIDUAL_MEMBER,
                                ReportType.WEEKLY_TEAM,
                                ReportType.DAILY_TEAM,
                                ReportType.CUSTOM_RANGE
                            )
                        }
                        availableTypes.forEach { type ->
                            val selected = selectedReportType == type
                            FilterChip(
                                selected = selected,
                                onClick = { selectedReportType = type },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = SoftBackground,
                                    labelColor = PrimaryBlack,
                                    selectedContainerColor = PrimaryBlack,
                                    selectedLabelColor = PureWhite
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = SoftBorder,
                                    selectedBorderColor = PrimaryBlack
                                ),
                                label = { Text(type.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bundle.isAdmin) {
                            Box(modifier = Modifier.weight(1f)) {
                                val label = bundle.members.firstOrNull { it.uid == selectedMemberUid }?.displayName ?: "All Members"
                                OutlinedButton(
                                    onClick = { memberDropdownOpen = true },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(label, maxLines = 1)
                                }
                                DropdownMenu(
                                    expanded = memberDropdownOpen,
                                    onDismissRequest = { memberDropdownOpen = false },
                                    modifier = Modifier.background(PureWhite)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Members") },
                                        onClick = { selectedMemberUid = null; memberDropdownOpen = false }
                                    )
                                    bundle.members.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m.displayName) },
                                            onClick = { selectedMemberUid = m.uid; memberDropdownOpen = false }
                                        )
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { statusDropdownOpen = true },
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(selectedStatusFilter ?: "All Statuses", maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = statusDropdownOpen,
                                onDismissRequest = { statusDropdownOpen = false },
                                modifier = Modifier.background(PureWhite)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Statuses") },
                                    onClick = { selectedStatusFilter = null; statusDropdownOpen = false }
                                )
                                TaskStatus.entries.forEach { st ->
                                    DropdownMenuItem(
                                        text = { Text(st.label) },
                                        onClick = { selectedStatusFilter = st.name; statusDropdownOpen = false }
                                    )
                                }
                            }
                        }
                    }

                    if (selectedReportType == ReportType.CUSTOM_RANGE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customStartDate,
                                onValueChange = { customStartDate = it },
                                label = { Text("From (YYYY-MM-DD)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SoftBackground,
                                    unfocusedContainerColor = SoftBackground,
                                    focusedBorderColor = PrimaryBlack,
                                    unfocusedBorderColor = SoftBorder
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customEndDate,
                                onValueChange = { customEndDate = it },
                                label = { Text("To (YYYY-MM-DD)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SoftBackground,
                                    unfocusedContainerColor = SoftBackground,
                                    focusedBorderColor = PrimaryBlack,
                                    unfocusedBorderColor = SoftBorder
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        "Report Format",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlack
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReportFormat.entries.forEach { fmt ->
                            val selected = selectedFormat == fmt
                            FilterChip(
                                selected = selected,
                                onClick = { selectedFormat = fmt },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = SoftBackground,
                                    labelColor = PrimaryBlack,
                                    selectedContainerColor = PrimaryBlack,
                                    selectedLabelColor = PureWhite
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = SoftBorder,
                                    selectedBorderColor = PrimaryBlack
                                ),
                                label = { Text(fmt.label) },
                                modifier = Modifier.testTag("report_format_${fmt.extension}")
                            )
                        }
                    }

                    Text(
                        "Preview Scope: ${filteredTasks.size} tasks • ${filteredUpdates.size} daily updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )

                    Button(
                        onClick = {
                            val rangeLabel = when (selectedReportType) {
                                ReportType.DAILY_TEAM -> IstTime.todayDate()
                                ReportType.WEEKLY_TEAM -> "${weekDates.first()} to ${weekDates.last()}"
                                ReportType.CUSTOM_RANGE -> "$customStartDate to $customEndDate"
                                else -> "All Dates (${IstTime.todayDate()})"
                            }
                            val result = when (selectedFormat) {
                                ReportFormat.PDF -> PdfReportGenerator.generateAndGetUri(
                                    context = context,
                                    team = bundle.team,
                                    reportType = selectedReportType,
                                    dateRangeLabel = rangeLabel,
                                    tasks = filteredTasks,
                                    dailyUpdates = filteredUpdates,
                                    memberPerformance = scopedPerformance,
                                    generatedByName = currentUserName
                                )
                                ReportFormat.DOCX -> OfficeReportGenerator.generateWorkspaceDocxUri(
                                    context = context,
                                    team = bundle.team,
                                    reportType = selectedReportType,
                                    dateRangeLabel = rangeLabel,
                                    tasks = filteredTasks,
                                    dailyUpdates = filteredUpdates,
                                    memberPerformance = scopedPerformance,
                                    generatedByName = currentUserName
                                )
                                ReportFormat.XLSX -> OfficeReportGenerator.generateWorkspaceXlsxUri(
                                    context = context,
                                    team = bundle.team,
                                    reportType = selectedReportType,
                                    dateRangeLabel = rangeLabel,
                                    tasks = filteredTasks,
                                    dailyUpdates = filteredUpdates,
                                    memberPerformance = scopedPerformance,
                                    generatedByName = currentUserName
                                )
                            }
                            result.onSuccess { uri ->
                                lastGeneratedUri = uri
                                lastGeneratedFormat = selectedFormat
                                pdfResultMessage = "${selectedFormat.label} ready (${filteredTasks.size} tasks included)."
                                if (bundle.isAdmin) {
                                    val targetMember = bundle.members.firstOrNull { it.uid == effectiveMemberUid }
                                    val approvedCount = filteredTasks.count { it.parsedStatus == TaskStatus.APPROVED }.toLong()
                                    val totalHours = maxOf(
                                        filteredTasks.sumOf { it.loggedHours },
                                        filteredUpdates.sumOf { it.hoursWorked }
                                    )
                                    val reportTitle = buildString {
                                        append(selectedReportType.label)
                                        if (targetMember != null) append(" • ${targetMember.displayName}")
                                    }
                                    onSaveGeneratedReport(
                                        selectedReportType,
                                        reportTitle,
                                        rangeLabel,
                                        targetMember?.uid,
                                        targetMember?.displayName,
                                        null,
                                        filteredTasks.size.toLong(),
                                        approvedCount,
                                        filteredUpdates.size.toLong(),
                                        totalHours,
                                        uri.lastPathSegment ?: "${selectedReportType.name.lowercase()}.${selectedFormat.extension}"
                                    )
                                }
                                if (selectedFormat == ReportFormat.PDF) {
                                    PdfReportGenerator.openPdf(context, uri)
                                } else {
                                    OfficeReportGenerator.openReport(context, uri, selectedFormat)
                                }
                            }.onFailure { err ->
                                pdfResultMessage = err.localizedMessage ?: "${selectedFormat.label} export failed"
                            }
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_pdf_button")
                    ) {
                        Icon(
                            imageVector = if (selectedFormat == ReportFormat.PDF) Icons.Outlined.PictureAsPdf else Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Generate & Open ${selectedFormat.extension.uppercase()}")
                    }

                    lastGeneratedUri?.let { uri ->
                        OutlinedButton(
                            onClick = {
                                if (lastGeneratedFormat == ReportFormat.PDF) {
                                    PdfReportGenerator.sharePdf(context, uri, selectedReportType.label)
                                } else {
                                    OfficeReportGenerator.shareReport(context, uri, lastGeneratedFormat, selectedReportType.label)
                                }
                            },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share ${lastGeneratedFormat.extension.uppercase()}")
                        }
                    }

                    pdfResultMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lastGeneratedUri != null) SoftGreenText else SoftRedText
                        )
                    }
                }
            }
        }

        if (bundle.isAdmin) {
            // Saved Reports History (Individual Admin-Only Report Deletion)
            item {
                SectionHeader(
                    title = "Saved Reports (${bundle.reports.size})",
                    subtitle = "Tap a saved snapshot to inspect metrics • Delete removes snapshot only",
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }

            if (bundle.reports.isEmpty()) {
                item {
                    TeamFlowEmptyState(
                        title = "No Saved Reports Yet",
                        subtitle = "Generated PDF, DOCX, and XLSX reports will appear here.",
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }
            } else {
                items(bundle.reports, key = { it.id }) { report ->
                    Card(
                        onClick = { inspectingReport = report },
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxWidth()
                            .testTag("report_card_${report.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = report.title.ifBlank { report.parsedReportType.label },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = "${report.parsedReportType.label} • ${report.dateRangeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                                Text(
                                    text = "${report.taskCount} tasks • ${report.approvedCount} approved • ${report.dailyUpdatesCount} updates • ${"%.1f".format(report.totalHours)}h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "By ${report.generatedByName} • ${IstTime.formatTimestamp(report.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                            IconButton(
                                onClick = { reportPendingDelete = report },
                                modifier = Modifier.testTag("delete_report_button_${report.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete report",
                                    tint = SoftRedText
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Generated personal A4 PDFs open and share directly on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        }
    }

    inspectingReport?.let { report ->
        val cachedReportFormat = remember(report.fileName) {
            OfficeReportGenerator.detectFormatFromFileName(report.fileName)
        }
        val cachedReportFile = remember(report.id, report.fileName) {
            val cleanName = report.fileName.substringAfterLast('/')
            if (cleanName.isBlank()) null
            else File(File(context.cacheDir, "reports"), cleanName).takeIf { it.exists() }
        }
        val cachedReportUri = remember(cachedReportFile) {
            cachedReportFile?.let { file ->
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
        }
        AlertDialog(
            onDismissRequest = { inspectingReport = null },
            containerColor = PureWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = report.title.ifBlank { report.parsedReportType.label },
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${report.parsedReportType.label} • ${report.dateRangeLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    report.targetMemberName?.let { memberName ->
                        Text(
                            text = "Target Member: $memberName",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryBlack
                        )
                    }
                    Surface(
                        color = SoftBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Tasks Included: ${report.taskCount}", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                            Text("Approved Tasks: ${report.approvedCount}", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                            Text("Daily Updates: ${report.dailyUpdatesCount}", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                            Text("Hours Logged: ${"%.1f".format(report.totalHours)}h", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                        }
                    }
                    Text(
                        text = "Generated by ${report.generatedByName} • ${IstTime.formatTimestamp(report.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                    if (cachedReportUri == null) {
                        Text(
                            text = "Snapshot metrics preserved. Cached ${cachedReportFormat.extension.uppercase()} file (${report.fileName.ifBlank { "report.${cachedReportFormat.extension}" }}) is not stored in local device cache.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cachedReportUri != null) {
                        OutlinedButton(
                            onClick = {
                                if (cachedReportFormat == ReportFormat.PDF) {
                                    PdfReportGenerator.sharePdf(context, cachedReportUri, report.title)
                                } else {
                                    OfficeReportGenerator.shareReport(context, cachedReportUri, cachedReportFormat, report.title)
                                }
                            },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack)
                        ) {
                            Text("Share ${cachedReportFormat.extension.uppercase()}")
                        }
                        Button(
                            onClick = {
                                if (cachedReportFormat == ReportFormat.PDF) {
                                    PdfReportGenerator.openPdf(context, cachedReportUri)
                                } else {
                                    OfficeReportGenerator.openReport(context, cachedReportUri, cachedReportFormat)
                                }
                            },
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite)
                        ) {
                            Text("Open ${cachedReportFormat.extension.uppercase()}")
                        }
                    }
                    TextButton(
                        onClick = {
                            inspectingReport = null
                            reportPendingDelete = report
                        },
                        shape = TeamFlowButtonShape
                    ) {
                        Text("Delete", color = SoftRedText)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingReport = null }, shape = TeamFlowButtonShape) { Text("Close", color = SecondaryText) }
            }
        )
    }

    reportPendingDelete?.let { report ->
        ConfirmationDialog(
            title = "Delete This Report?",
            message = "Are you sure you want to permanently delete this selected report? Other reports and their associated records will remain unchanged.",
            confirmLabel = "Delete Report",
            isDestructive = true,
            onConfirm = {
                onDeleteReport(report)
                reportPendingDelete = null
            },
            onDismiss = { reportPendingDelete = null }
        )
    }
}
