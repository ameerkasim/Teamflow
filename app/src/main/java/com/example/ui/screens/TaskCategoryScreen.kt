package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PointAdjustment
import com.example.data.model.ReportType
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.ui.components.ManualPointsAdjustmentDialog
import com.example.ui.components.PillBadge
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.ReviewSubmissionDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.PdfReportGenerator
import com.example.util.PointsCalculator
import com.example.util.TaskCategorySummary

@Composable
fun TaskCategoryScreen(
    bundle: WorkspaceDataBundle,
    currentUserName: String,
    taskEvidenceSubmissions: Map<String, List<TaskSubmission>>,
    taskEvidenceAttachments: Map<String, List<TaskAttachment>>,
    onLoadTaskEvidence: (String) -> Unit,
    onReviewSubmission: (TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?) -> Unit,
    onAdjustMemberPoints: (TaskItem, TaskAssignment, Double, String) -> Unit,
    onSaveTaskReport: (
        reportType: ReportType,
        title: String,
        dateRangeLabel: String,
        targetTaskId: String,
        taskCount: Long,
        approvedCount: Long,
        totalHours: Double,
        fileName: String
    ) -> Unit,
    onShowMessage: (String, Boolean) -> Unit
) {
    if (!bundle.isAdmin) {
        TeamFlowEmptyState(
            title = "Admin Access Required",
            subtitle = "Task-wise category tracking is available for workspace leaders.",
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var selectedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedStatus by rememberSaveable { mutableStateOf<String?>(null) }

    val summaries = remember(
        bundle.tasks,
        bundle.taskAssignments,
        bundle.members,
        bundle.pointTransactions,
        taskEvidenceSubmissions,
        taskEvidenceAttachments
    ) {
        val allSubs = taskEvidenceSubmissions.values.flatten()
        val allAtts = taskEvidenceAttachments.values.flatten()
        PointsCalculator.computeTaskCategorySummaries(
            tasks = bundle.tasks,
            storedAssignments = bundle.taskAssignments,
            submissions = allSubs,
            attachments = allAtts,
            members = bundle.members,
            pointTransactions = bundle.pointTransactions
        )
    }

    val categories = remember(summaries) {
        summaries.map { it.task.category.ifBlank { "General" } }.distinct().sorted()
    }

    val filteredSummaries = remember(summaries, searchQuery, selectedCategory, selectedStatus) {
        val q = searchQuery.trim()
        summaries
            .filter { selectedCategory == null || it.task.category.equals(selectedCategory, ignoreCase = true) }
            .filter { selectedStatus == null || it.task.status == selectedStatus }
            .filter { s ->
                q.isEmpty() ||
                    s.task.title.contains(q, ignoreCase = true) ||
                    s.task.category.contains(q, ignoreCase = true) ||
                    s.assignments.any { it.memberName.contains(q, ignoreCase = true) }
            }
            .sortedByDescending { it.assignedAtMillis }
    }

    val selectedSummary = selectedTaskId?.let { tid -> summaries.firstOrNull { it.task.id == tid } }

    if (selectedSummary != null) {
        LaunchedEffect(selectedSummary.task.id) {
            onLoadTaskEvidence(selectedSummary.task.id)
        }
        TaskCategoryDetailView(
            bundle = bundle,
            summary = selectedSummary,
            currentUserName = currentUserName,
            submissions = taskEvidenceSubmissions[selectedSummary.task.id].orEmpty(),
            attachments = taskEvidenceAttachments[selectedSummary.task.id].orEmpty(),
            onBack = { selectedTaskId = null },
            onReviewSubmission = onReviewSubmission,
            onAdjustMemberPoints = onAdjustMemberPoints,
            onSaveTaskReport = onSaveTaskReport,
            onShowMessage = onShowMessage
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("task_category_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Task Category (${filteredSummaries.size})",
                    subtitle = "Task-wise assignments, independent submissions & points"
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tasks, categories or assigned members...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_category_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All Categories") }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedStatus == null,
                        onClick = { selectedStatus = null },
                        label = { Text("All Statuses") }
                    )
                    listOf(
                        TaskStatus.ASSIGNED,
                        TaskStatus.IN_PROGRESS,
                        TaskStatus.SUBMITTED,
                        TaskStatus.APPROVED,
                        TaskStatus.REJECTED
                    ).forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status.name,
                            onClick = { selectedStatus = if (selectedStatus == status.name) null else status.name },
                            label = { Text(status.label) }
                        )
                    }
                }
            }
        }

        if (filteredSummaries.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Matching Tasks",
                    subtitle = "Create a task or adjust category/status filters to inspect member progress.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(filteredSummaries, key = { it.task.id }) { summary ->
                val task = summary.task
                Card(
                    onClick = { selectedTaskId = task.id },
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .testTag("task_category_card_${task.id}")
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
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            TaskPriorityBadge(task.parsedPriority)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TaskStatusBadge(task.parsedStatus)
                            PillBadge(task.category, InfoContainer, InfoBlue)
                            PillBadge(
                                text = "Max ${PointsCalculator.formatPoints(summary.maxAvailablePoints)}",
                                containerColor = PremiumGoldContainer,
                                contentColor = PremiumGoldDark
                            )
                        }

                        Text(
                            text = "Assigned: ${IstTime.formatMillisIst(summary.assignedAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Deadline: ${IstTime.formatMillisIst(summary.deadlineAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Members: ${summary.totalAssignedMembers} • Sub: ${summary.submittedCount} • Pend: ${summary.pendingReviewCount} • Appr: ${summary.approvedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ForestGreen
                            )
                        }

                        Text(
                            text = "Finalized Points Earned: ${PointsCalculator.formatPoints(summary.totalFinalizedPointsEarned)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCategoryDetailView(
    bundle: WorkspaceDataBundle,
    summary: TaskCategorySummary,
    currentUserName: String,
    submissions: List<TaskSubmission>,
    attachments: List<TaskAttachment>,
    onBack: () -> Unit,
    onReviewSubmission: (TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?) -> Unit,
    onAdjustMemberPoints: (TaskItem, TaskAssignment, Double, String) -> Unit,
    onSaveTaskReport: (
        reportType: ReportType,
        title: String,
        dateRangeLabel: String,
        targetTaskId: String,
        taskCount: Long,
        approvedCount: Long,
        totalHours: Double,
        fileName: String
    ) -> Unit,
    onShowMessage: (String, Boolean) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val task = summary.task
    var inspectingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var adjustingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var reviewingPair by remember { mutableStateOf<Pair<TaskAssignment, TaskSubmission>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("task_category_detail_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("task_category_detail_back")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Task Category")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${task.category} • ${task.parsedPriority.label} Priority", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TaskStatusBadge(task.parsedStatus)
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!task.description.isNullOrBlank()) {
                        Text(task.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "Assigned: ${IstTime.formatMillisIst(summary.assignedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Deadline: ${IstTime.formatMillisIst(summary.deadlineAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Max Available: ${PointsCalculator.formatPoints(summary.maxAvailablePoints)} • Total Finalized Earned: ${PointsCalculator.formatPoints(summary.totalFinalizedPointsEarned)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ForestGreen
                    )
                    Text(
                        "Assigned ${summary.totalAssignedMembers} • Submitted ${summary.submittedCount} • Pending Review ${summary.pendingReviewCount} • Approved ${summary.approvedCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            PdfReportGenerator.generateTaskSpecificReportUri(
                                context = context,
                                team = bundle.team,
                                summary = summary,
                                submissions = submissions,
                                attachments = attachments,
                                generatedByName = currentUserName
                            ).onSuccess { uri ->
                                onSaveTaskReport(
                                    ReportType.TASK_SUMMARY,
                                    "Task Report: ${task.title}",
                                    "${task.startDate.ifBlank { IstTime.todayDate() }} to ${task.dueDate}",
                                    task.id,
                                    1L,
                                    summary.approvedCount.toLong(),
                                    summary.assignments.sumOf { it.loggedHours },
                                    uri.lastPathSegment ?: "task_report.pdf"
                                )
                                PdfReportGenerator.openPdf(context, uri)
                                onShowMessage("Task report PDF generated and saved.", false)
                            }.onFailure { err ->
                                onShowMessage(err.localizedMessage ?: "Failed to generate task report PDF.", true)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_task_report_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download Task Report (A4 PDF)")
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Assigned Members (${summary.assignments.size})",
                subtitle = "Independent submission status, timestamps, proofs & points",
                modifier = Modifier.widthIn(max = 760.dp)
            )
        }

        if (summary.assignments.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Member Assignments",
                    subtitle = "Assign active team members to track individual progress and points.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(summary.assignments, key = { it.memberUid }) { assignment ->
                val memberSubs = submissions.filter { it.memberUid == assignment.memberUid }.sortedByDescending { it.revisionNumber }
                val latestPending = memberSubs.firstOrNull { it.parsedReviewStatus == SubmissionReviewStatus.PENDING }
                val memberProofCount = attachments.count { it.uploaderUid == assignment.memberUid }
                    .coerceAtLeast(assignment.proofCount.toInt())

                Card(
                    onClick = { inspectingAssignment = assignment },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .testTag("task_assignment_member_card_${assignment.memberUid}")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(assignment.memberName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                assignment.memberEmail?.let { email ->
                                    Text(email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            PillBadge(
                                text = assignment.approvalStatus.replace('_', ' '),
                                containerColor = when (assignment.approvalStatus) {
                                    SubmissionReviewStatus.APPROVED.name -> SuccessContainer
                                    SubmissionReviewStatus.REJECTED.name -> MaterialTheme.colorScheme.errorContainer
                                    SubmissionReviewStatus.PENDING.name -> WarningContainer
                                    else -> InfoContainer
                                },
                                contentColor = when (assignment.approvalStatus) {
                                    SubmissionReviewStatus.APPROVED.name -> SuccessGreen
                                    SubmissionReviewStatus.REJECTED.name -> DangerRed
                                    SubmissionReviewStatus.PENDING.name -> WarningAmber
                                    else -> InfoBlue
                                }
                            )
                        }

                        Text(
                            "Work: ${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • Submissions: ${assignment.parsedSubmissionStatus.label} (${assignment.submissionCount}) • Proofs: $memberProofCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (assignment.firstSubmittedAtMillis > 0L) {
                            Text(
                                "Submitted: ${IstTime.formatMillisIst(assignment.lastSubmittedAtMillis.takeIf { it > 0L } ?: assignment.firstSubmittedAtMillis)} • Time Taken: ${IstTime.formatDurationMillis(assignment.timeTakenMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestGreen
                            )
                        }
                        Text(
                            "Auto: ${PointsCalculator.formatPoints(assignment.autoPoints)} • Manual: ${assignment.manualAdjustedPoints?.let { PointsCalculator.formatPoints(it) } ?: "None"} • Final: ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { inspectingAssignment = assignment },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Submission & Proofs")
                            }
                            if (latestPending != null) {
                                Button(
                                    onClick = { reviewingPair = assignment to latestPending },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Review")
                                }
                            } else if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                                OutlinedButton(
                                    onClick = { adjustingAssignment = assignment },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Adjust Pts")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectingAssignment?.let { assignment ->
        val memberSubs = submissions.filter { it.memberUid == assignment.memberUid }.sortedByDescending { it.revisionNumber }
        val memberProofs = attachments.filter { it.uploaderUid == assignment.memberUid }
        val memberAdjustments = bundle.pointAdjustments.filter {
            it.taskId == task.id && it.memberUid == assignment.memberUid
        }
        MemberAssignmentDetailDialog(
            task = task,
            assignment = assignment,
            submissions = memberSubs,
            proofs = memberProofs,
            adjustments = memberAdjustments,
            onDismiss = { inspectingAssignment = null },
            onAdjustPoints = {
                inspectingAssignment = null
                adjustingAssignment = assignment
            },
            onReviewSubmission = { sub ->
                inspectingAssignment = null
                reviewingPair = assignment to sub
            },
            onShowMessage = onShowMessage
        )
    }

    adjustingAssignment?.let { assignment ->
        ManualPointsAdjustmentDialog(
            taskTitle = task.title,
            assignment = assignment,
            maxPoints = summary.maxAvailablePoints,
            existingAdjustments = bundle.pointAdjustments,
            onDismiss = { adjustingAssignment = null },
            onSave = { pts, reason ->
                onAdjustMemberPoints(task, assignment, pts, reason)
                adjustingAssignment = null
            }
        )
    }

    reviewingPair?.let { (assignment, sub) ->
        ReviewSubmissionDialog(
            taskTitle = "${task.title} (${assignment.memberName})",
            submission = sub,
            estimatedAutoPoints = assignment.autoPoints,
            onDismiss = { reviewingPair = null },
            onReview = { decision, fb, manualPts, reason ->
                onReviewSubmission(task, sub, decision, fb, manualPts, reason)
                reviewingPair = null
            }
        )
    }
}

@Composable
private fun MemberAssignmentDetailDialog(
    task: TaskItem,
    assignment: TaskAssignment,
    submissions: List<TaskSubmission>,
    proofs: List<TaskAttachment>,
    adjustments: List<PointAdjustment>,
    onDismiss: () -> Unit,
    onAdjustPoints: () -> Unit,
    onReviewSubmission: (TaskSubmission) -> Unit,
    onShowMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val latestPending = submissions.firstOrNull { it.parsedReviewStatus == SubmissionReviewStatus.PENDING }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${assignment.memberName} • Submission Detail", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = ForestGreenContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Status: ${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • Approval: ${assignment.approvalStatus}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (assignment.firstSubmittedAtMillis > 0L) {
                                "Submitted: ${IstTime.formatMillisIst(assignment.firstSubmittedAtMillis)} • Time Taken: ${IstTime.formatDurationMillis(assignment.timeTakenMillis)}"
                            } else {
                                "Not submitted yet"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Points — Auto: ${PointsCalculator.formatPoints(assignment.autoPoints)} • Manual: ${assignment.manualAdjustedPoints?.let { PointsCalculator.formatPoints(it) } ?: "None"} • Final: ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ForestGreen,
                            fontWeight = FontWeight.Bold
                        )
                        assignment.latestFeedback?.let { fb ->
                            Text("Latest Feedback: $fb", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Text("Responses & Revisions (${submissions.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (submissions.isEmpty()) {
                    Text(
                        assignment.latestSubmissionSummary ?: "No response message submitted yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    submissions.forEach { sub ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Rev #${sub.revisionNumber}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    ReviewStatusBadge(sub.parsedReviewStatus)
                                }
                                Text(sub.workCompleted, style = MaterialTheme.typography.bodySmall)
                                sub.explanation?.let { Text("Explanation: $it", style = MaterialTheme.typography.labelSmall) }
                                Text(
                                    "Progress ${sub.progressPercent}% • ${sub.hoursSpent}h • ${IstTime.formatTimestamp(sub.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Uploaded Proofs (${proofs.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (proofs.isEmpty()) {
                    Text("No proof files uploaded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    proofs.forEach { att ->
                        val bitmap = remember(att.previewBase64) {
                            AttachmentHelper.decodeBase64Bitmap(att.previewBase64)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(att.fileName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${att.mimeType} • ${AttachmentHelper.formatSize(att.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                bitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = att.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                                                .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to open proof", true) }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open / Save")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            AttachmentHelper.openOrShareAttachment(context, att, shareOnly = true)
                                                .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to share proof", true) }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }

                if (adjustments.isNotEmpty()) {
                    Text("Points Adjustments (${adjustments.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    adjustments.take(4).forEach { adj ->
                        Text(
                            "${PointsCalculator.formatPoints(adj.previousPoints)} → ${PointsCalculator.formatPoints(adj.finalPoints)}: ${adj.reason} (${adj.adjustedByName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (assignment.approvalStatus != SubmissionReviewStatus.APPROVED.name) {
                    Text(
                        "Points can be manually adjusted after submission approval.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                    OutlinedButton(onClick = onAdjustPoints) {
                        Text("Adjust Points")
                    }
                }
                if (latestPending != null) {
                    Button(onClick = { onReviewSubmission(latestPending) }) {
                        Text("Approve / Reject")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
