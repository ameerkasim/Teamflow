package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.data.model.ReportFormat
import com.example.data.model.ReportType
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.ui.components.AttachmentPreviewDialog
import com.example.ui.components.ManualPointsAdjustmentDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.OverlappingAvatarGroup
import com.example.ui.components.PillBadge
import com.example.ui.components.PreviewableFile
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.ReviewSubmissionDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskSeenStatusBadge
import com.example.ui.components.TaskSeenSummaryBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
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
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftLimeContainer
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.OfficeReportGenerator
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
    onShowMessage: (String, Boolean) -> Unit,
    onSystemBackToDashboard: () -> Unit = {},
    onReviewSubmissionAsync: ((TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?, (Result<Unit>) -> Unit) -> Unit)? = null,
    onSaveSubmissionObtainedMarks: (TaskItem, TaskSubmission, Double, (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb -> cb(Result.success(Unit)) }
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
            onSystemBack = {
                selectedTaskId = null
                onSystemBackToDashboard()
            },
            onReviewSubmission = onReviewSubmission,
            onAdjustMemberPoints = onAdjustMemberPoints,
            onSaveTaskReport = onSaveTaskReport,
            onShowMessage = onShowMessage,
            onReviewSubmissionAsync = onReviewSubmissionAsync,
            onSaveSubmissionObtainedMarks = onSaveSubmissionObtainedMarks
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("task_category_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Task Category (${filteredSummaries.size})",
                    subtitle = "Task-wise assignments, independent submissions & points"
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tasks, categories or assigned members...", color = SecondaryText) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search", tint = SecondaryText) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PureWhite,
                        unfocusedContainerColor = PureWhite,
                        focusedBorderColor = PrimaryBlack,
                        unfocusedBorderColor = SoftBorder,
                        focusedTextColor = PrimaryBlack,
                        unfocusedTextColor = PrimaryBlack
                    ),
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
                    val allCatsSelected = selectedCategory == null
                    FilterChip(
                        selected = allCatsSelected,
                        onClick = { selectedCategory = null },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PureWhite,
                            labelColor = PrimaryBlack,
                            selectedContainerColor = PrimaryBlack,
                            selectedLabelColor = PureWhite
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = allCatsSelected,
                            borderColor = SoftBorder,
                            selectedBorderColor = PrimaryBlack
                        ),
                        label = { Text("All Categories") }
                    )
                    categories.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PureWhite,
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
                    val allStatusSelected = selectedStatus == null
                    FilterChip(
                        selected = allStatusSelected,
                        onClick = { selectedStatus = null },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PureWhite,
                            labelColor = PrimaryBlack,
                            selectedContainerColor = PrimaryBlack,
                            selectedLabelColor = PureWhite
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = allStatusSelected,
                            borderColor = SoftBorder,
                            selectedBorderColor = PrimaryBlack
                        ),
                        label = { Text("All Statuses") }
                    )
                    listOf(
                        TaskStatus.ASSIGNED,
                        TaskStatus.IN_PROGRESS,
                        TaskStatus.SUBMITTED,
                        TaskStatus.APPROVED,
                        TaskStatus.REJECTED
                    ).forEach { status ->
                        val selected = selectedStatus == status.name
                        FilterChip(
                            selected = selected,
                            onClick = { selectedStatus = if (selectedStatus == status.name) null else status.name },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PureWhite,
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
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        } else {
            items(filteredSummaries, key = { it.task.id }) { summary ->
                val task = summary.task
                Card(
                    onClick = { selectedTaskId = task.id },
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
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
                                color = PrimaryBlack,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            TaskStatusBadge(task.parsedStatus)
                        }

                        val seenSummary = remember(task.id, summary.assignments, bundle.members) {
                            PointsCalculator.summarizeTaskSeen(
                                task = task,
                                storedAssignments = summary.assignments,
                                members = bundle.members
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TaskStatusBadge(task.parsedStatus)
                            if (seenSummary.totalAssignees > 0) {
                                TaskSeenSummaryBadge(summary = seenSummary)
                            }
                            PillBadge(task.category, SoftBlueContainer, AccentBlue)
                            PillBadge(
                                text = "Max ${PointsCalculator.formatPoints(summary.maxAvailablePoints)}",
                                containerColor = SoftOrangeContainer,
                                contentColor = SoftOrangeText
                            )
                        }

                        Text(
                            text = "Assigned: ${IstTime.formatMillisIst(summary.assignedAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        Text(
                            text = "Deadline: ${IstTime.formatMillisIst(summary.deadlineAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Members: ${summary.totalAssignedMembers} • Sub: ${summary.submittedCount} • Pend: ${summary.pendingReviewCount} • Appr: ${summary.approvedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack,
                                modifier = Modifier.weight(1f)
                            )
                            if (summary.assignments.isNotEmpty()) {
                                OverlappingAvatarGroup(
                                    names = summary.assignments.map { it.memberName },
                                    maxVisible = 3,
                                    avatarSize = 24.dp
                                )
                            }
                        }

                        Text(
                            text = "Finalized Points Earned: ${PointsCalculator.formatPoints(summary.totalFinalizedPointsEarned)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SoftGreenText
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
    onShowMessage: (String, Boolean) -> Unit,
    onSystemBack: () -> Unit = onBack,
    onReviewSubmissionAsync: ((TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?, (Result<Unit>) -> Unit) -> Unit)? = null,
    onSaveSubmissionObtainedMarks: (TaskItem, TaskSubmission, Double, (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb -> cb(Result.success(Unit)) }
) {
    BackHandler { onSystemBack() }

    val context = LocalContext.current
    val task = summary.task
    var inspectingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var adjustingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var reviewingPair by remember { mutableStateOf<Pair<TaskAssignment, TaskSubmission>?>(null) }
    var reviewSubmitting by remember { mutableStateOf(false) }
    var reviewDialogError by remember { mutableStateOf<String?>(null) }
    var selectedReportFormat by rememberSaveable { mutableStateOf(ReportFormat.PDF) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("task_category_detail_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("task_category_detail_back")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Task Category", tint = PrimaryBlack)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                    Text("Category: ${task.category}", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                }
                TaskStatusBadge(task.parsedStatus)
            }
        }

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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!task.description.isNullOrBlank()) {
                        Text(task.description, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                    }
                    Text(
                        "Assigned: ${IstTime.formatMillisIst(summary.assignedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    Text(
                        "Deadline: ${IstTime.formatMillisIst(summary.deadlineAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    Text(
                        "Max Available: ${PointsCalculator.formatPoints(summary.maxAvailablePoints)} • Total Finalized Earned: ${PointsCalculator.formatPoints(summary.totalFinalizedPointsEarned)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = AccentPurple
                    )
                    Text(
                        "Assigned ${summary.totalAssignedMembers} • Submitted ${summary.submittedCount} • Pending Review ${summary.pendingReviewCount} • Approved ${summary.approvedCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SecondaryText
                    )

                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReportFormat.entries.forEach { fmt ->
                            val selected = selectedReportFormat == fmt
                            FilterChip(
                                selected = selected,
                                onClick = { selectedReportFormat = fmt },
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
                                modifier = Modifier.testTag("task_report_format_${fmt.extension}")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val result = when (selectedReportFormat) {
                                ReportFormat.PDF -> PdfReportGenerator.generateTaskSpecificReportUri(
                                    context = context,
                                    team = bundle.team,
                                    summary = summary,
                                    submissions = submissions,
                                    attachments = attachments,
                                    generatedByName = currentUserName
                                )
                                ReportFormat.DOCX -> OfficeReportGenerator.generateTaskDocxUri(
                                    context = context,
                                    team = bundle.team,
                                    summary = summary,
                                    submissions = submissions,
                                    attachments = attachments,
                                    generatedByName = currentUserName
                                )
                                ReportFormat.XLSX -> OfficeReportGenerator.generateTaskXlsxUri(
                                    context = context,
                                    team = bundle.team,
                                    summary = summary,
                                    submissions = submissions,
                                    attachments = attachments,
                                    generatedByName = currentUserName
                                )
                            }
                            result.onSuccess { uri ->
                                onSaveTaskReport(
                                    ReportType.TASK_SUMMARY,
                                    "Task Report: ${task.title}",
                                    "${task.startDate.ifBlank { IstTime.todayDate() }} to ${task.dueDate}",
                                    task.id,
                                    1L,
                                    summary.approvedCount.toLong(),
                                    summary.assignments.sumOf { it.loggedHours },
                                    uri.lastPathSegment ?: "task_report.${selectedReportFormat.extension}"
                                )
                                if (selectedReportFormat == ReportFormat.PDF) {
                                    PdfReportGenerator.openPdf(context, uri)
                                } else {
                                    OfficeReportGenerator.openReport(context, uri, selectedReportFormat)
                                }
                                onShowMessage("Task report (${selectedReportFormat.extension.uppercase()}) generated and saved.", false)
                            }.onFailure { err ->
                                onShowMessage(err.localizedMessage ?: "Failed to generate task report.", true)
                            }
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_task_report_button")
                    ) {
                        Icon(
                            imageVector = if (selectedReportFormat == ReportFormat.PDF) Icons.Outlined.PictureAsPdf else Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Download Task Report (${selectedReportFormat.extension.uppercase()})")
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Assigned Members (${summary.assignments.size})",
                subtitle = "Independent submission status, timestamps, proofs & points",
                modifier = Modifier.widthIn(max = 820.dp)
            )
        }

        if (summary.assignments.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Member Assignments",
                    subtitle = "Assign active team members to track individual progress and points.",
                    modifier = Modifier.widthIn(max = 820.dp)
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
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .testTag("task_assignment_member_card_${assignment.memberUid}")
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
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemberAvatarBadge(name = assignment.memberName, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(assignment.memberName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                    assignment.memberEmail?.let { email ->
                                        Text(email, style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                                    }
                                }
                            }
                            PillBadge(
                                text = assignment.approvalStatus.replace('_', ' '),
                                containerColor = when (assignment.approvalStatus) {
                                    SubmissionReviewStatus.APPROVED.name -> LimeGreen
                                    SubmissionReviewStatus.REJECTED.name -> SoftRedContainer
                                    SubmissionReviewStatus.PENDING.name -> SoftOrangeContainer
                                    else -> SoftBlueContainer
                                },
                                contentColor = when (assignment.approvalStatus) {
                                    SubmissionReviewStatus.APPROVED.name -> LimeGreenText
                                    SubmissionReviewStatus.REJECTED.name -> SoftRedText
                                    SubmissionReviewStatus.PENDING.name -> SoftOrangeText
                                    else -> AccentBlue
                                }
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TaskSeenStatusBadge(status = assignment.effectiveSeenStatus)
                            Text(
                                if (assignment.effectiveSeenAtMillis > 0L) {
                                    "Viewed ${IstTime.formatMillisIst(assignment.effectiveSeenAtMillis)}"
                                } else "Not viewed yet",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }

                        Text(
                            "Work: ${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • Submissions: ${assignment.parsedSubmissionStatus.label} (${assignment.submissionCount}) • Proofs: $memberProofCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        if (assignment.firstSubmittedAtMillis > 0L) {
                            Text(
                                "Submitted: ${IstTime.formatMillisIst(assignment.lastSubmittedAtMillis.takeIf { it > 0L } ?: assignment.firstSubmittedAtMillis)} • Time Taken: ${IstTime.formatDurationMillis(assignment.timeTakenMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentBlue
                            )
                        }
                        val obtainedMarks = PointsCalculator.effectiveObtainedMarks(assignment)
                        Text(
                            "Marks: ${PointsCalculator.formatObtainedOverTotal(obtainedMarks, summary.maxAvailablePoints)} • Auto: ${PointsCalculator.formatPoints(assignment.autoPoints)} • Final: ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { inspectingAssignment = assignment },
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Submission & Proofs")
                            }
                            if (latestPending != null) {
                                Button(
                                    onClick = { reviewingPair = assignment to latestPending },
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = LimeGreen, contentColor = LimeGreenText),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Review", fontWeight = FontWeight.Bold)
                                }
                            } else if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                                OutlinedButton(
                                    onClick = { adjustingAssignment = assignment },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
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
            maxPoints = summary.maxAvailablePoints,
            isSubmitting = reviewSubmitting,
            externalError = reviewDialogError,
            onSaveObtainedMarks = { marks ->
                reviewSubmitting = true
                reviewDialogError = null
                onSaveSubmissionObtainedMarks(task, sub, marks) { res ->
                    reviewSubmitting = false
                    res.onSuccess {
                        reviewDialogError = null
                        reviewingPair = null
                    }.onFailure { err ->
                        reviewDialogError = err.localizedMessage ?: "Failed to save obtained marks."
                    }
                }
            },
            onDismiss = {
                if (!reviewSubmitting) {
                    reviewDialogError = null
                    reviewingPair = null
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
                            reviewingPair = null
                        }.onFailure { err ->
                            reviewDialogError = err.localizedMessage ?: "Failed to review submission."
                        }
                    }
                } else {
                    onReviewSubmission(task, sub, decision, fb, manualPts, reason)
                    reviewingPair = null
                }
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
    var previewFile by remember { mutableStateOf<PreviewableFile?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("${assignment.memberName} • Submission Detail", fontWeight = FontWeight.Bold, color = PrimaryBlack)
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
                    color = SoftLavender.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Status: ${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • Approval: ${assignment.approvalStatus}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            if (assignment.firstSubmittedAtMillis > 0L) {
                                "Submitted: ${IstTime.formatMillisIst(assignment.firstSubmittedAtMillis)} • Time Taken: ${IstTime.formatDurationMillis(assignment.timeTakenMillis)}"
                            } else {
                                "Not submitted yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        val obtainedMarks = PointsCalculator.effectiveObtainedMarks(assignment)
                        val maxPts = PointsCalculator.effectiveMaxPoints(task)
                        Text(
                            "Marks: ${PointsCalculator.formatObtainedOverTotal(obtainedMarks, maxPts)} • Auto: ${PointsCalculator.formatPoints(assignment.autoPoints)} • Final: ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftLavenderText,
                            fontWeight = FontWeight.Bold
                        )
                        assignment.latestFeedback?.let { fb ->
                            Text("Latest Feedback: $fb", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                        }
                    }
                }

                Text("Responses & Revisions (${submissions.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                if (submissions.isEmpty()) {
                    Text(
                        assignment.latestSubmissionSummary ?: "No response message submitted yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                } else {
                    submissions.forEach { sub ->
                        Surface(
                            color = SoftBackground,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Rev #${sub.revisionNumber}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                    ReviewStatusBadge(sub.parsedReviewStatus)
                                }
                                Text(sub.workCompleted, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                                sub.explanation?.let { Text("Explanation: $it", style = MaterialTheme.typography.labelSmall, color = SecondaryText) }
                                Text(
                                    "Progress ${sub.progressPercent}% • ${sub.hoursSpent}h • ${IstTime.formatTimestamp(sub.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = SoftBorder)
                Text("Uploaded Proofs (${proofs.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                if (proofs.isEmpty()) {
                    Text("No proof files uploaded.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                } else {
                    proofs.forEach { att ->
                        val bitmap = remember(att.previewBase64) {
                            AttachmentHelper.decodeBase64Bitmap(att.previewBase64)
                        }
                        Surface(
                            color = SoftBackground,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(att.fileName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                Text(
                                    "${att.mimeType} • ${AttachmentHelper.formatSize(att.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                                bitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = att.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            previewFile = PreviewableFile(
                                                fileName = att.fileName,
                                                mimeType = att.mimeType,
                                                sizeBytes = att.sizeBytes,
                                                downloadUrl = att.downloadUrl,
                                                previewBase64 = att.previewBase64
                                            )
                                        },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Preview")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                                                .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to open proof", true) }
                                        },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            AttachmentHelper.openOrShareAttachment(context, att, shareOnly = true)
                                                .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to share proof", true) }
                                        },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }

                if (adjustments.isNotEmpty()) {
                    Text("Points Adjustments (${adjustments.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                    adjustments.take(4).forEach { adj ->
                        Text(
                            "${PointsCalculator.formatPoints(adj.previousPoints)} → ${PointsCalculator.formatPoints(adj.finalPoints)}: ${adj.reason} (${adj.adjustedByName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                    }
                } else if (assignment.approvalStatus != SubmissionReviewStatus.APPROVED.name) {
                    Text(
                        "Points can be manually adjusted after submission approval.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                    OutlinedButton(
                        onClick = onAdjustPoints,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack)
                    ) {
                        Text("Adjust Points")
                    }
                }
                if (latestPending != null) {
                    Button(
                        onClick = { onReviewSubmission(latestPending) },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LimeGreen, contentColor = LimeGreenText)
                    ) {
                        Text("Approve / Reject", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Close", color = SecondaryText) }
        }
    )

    previewFile?.let { file ->
        AttachmentPreviewDialog(
            file = file,
            onDismiss = { previewFile = null },
            onShowMessage = onShowMessage
        )
    }
}
