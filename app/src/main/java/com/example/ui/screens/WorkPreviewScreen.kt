package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAttachment
import com.example.data.model.WorkPreviewItem
import com.example.ui.components.AttachmentPreviewDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.PreviewableFile
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.WorkspaceTypeBadge
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.data.firebase.UiState
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.util.WorkPreviewFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkPreviewScreen(
    workPreviewsState: UiState<List<WorkPreviewItem>>,
    onRefresh: () -> Unit,
    onOpenTask: (teamId: String, taskId: String) -> Unit,
    onShowMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf<SubmissionReviewStatus?>(null) }
    var selectedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var previewFile by remember { mutableStateOf<PreviewableFile?>(null) }

    val allItems = (workPreviewsState as? UiState.Success)?.data.orEmpty()
    val selectedItem = remember(allItems, selectedItemId) {
        allItems.firstOrNull { it.id == selectedItemId }
    }

    if (selectedItem != null) {
        BackHandler { selectedItemId = null }
        WorkPreviewDetailView(
            item = selectedItem,
            onBack = { selectedItemId = null },
            onOpenTask = { onOpenTask(selectedItem.teamId, selectedItem.taskId) },
            onPreviewAttachment = { att ->
                previewFile = PreviewableFile(
                    fileName = att.fileName,
                    mimeType = att.mimeType,
                    sizeBytes = att.sizeBytes,
                    downloadUrl = att.downloadUrl,
                    previewBase64 = att.previewBase64
                )
            },
            onOpenAttachmentExternal = { att ->
                val res = AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                if (res.isFailure) {
                    onShowMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to open attachment", true)
                }
            },
            onShareAttachment = { att ->
                val res = AttachmentHelper.openOrShareAttachment(context, att, shareOnly = true)
                if (res.isFailure) {
                    onShowMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to share attachment", true)
                }
            }
        )
    } else {
        val searchFiltered = remember(allItems, searchQuery) {
            WorkPreviewFilter.filter(allItems, searchQuery)
        }
        val displayedItems = remember(searchFiltered, statusFilter) {
            if (statusFilter == null) searchFiltered
            else searchFiltered.filter { it.reviewStatus == statusFilter }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("work_preview_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(
                    shape = TeamFlowCardShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PastelHeroBrush)
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = PureWhite,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Preview,
                                        contentDescription = "Work Preview",
                                        tint = PrimaryBlack
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Work Preview",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = "Inspect submitted task work across College & Class workspaces.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryBlack.copy(alpha = 0.78f)
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("work_preview_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh work previews",
                                tint = PrimaryBlack
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search by user name, workspace, or task title…") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("work_preview_search_clear")
                                    ) {
                                        Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("work_preview_search_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("All (${searchFiltered.size})") },
                                modifier = Modifier.testTag("work_preview_filter_all")
                            )
                            SubmissionReviewStatus.entries.forEach { st ->
                                val count = searchFiltered.count { it.reviewStatus == st }
                                FilterChip(
                                    selected = statusFilter == st,
                                    onClick = { statusFilter = if (statusFilter == st) null else st },
                                    label = { Text("${st.label} ($count)") },
                                    modifier = Modifier.testTag("work_preview_filter_${st.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            when (workPreviewsState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
                        LoadingSkeletonList(count = 3)
                    }
                }
                is UiState.Error -> item {
                    Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
                        ErrorStateCard(
                            message = workPreviewsState.message,
                            onRetry = onRefresh
                        )
                    }
                }
                is UiState.Success -> {
                    when {
                        allItems.isEmpty() -> item {
                            Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
                                TeamFlowEmptyState(
                                    title = "No Work Submissions Yet",
                                    subtitle = "Once members submit work for tasks in your workspaces, submissions and proof files appear here.",
                                    actionLabel = "Refresh",
                                    onAction = onRefresh
                                )
                            }
                        }
                        displayedItems.isEmpty() -> item {
                            Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
                                TeamFlowEmptyState(
                                    title = "No Matching Submissions",
                                    subtitle = "No submitted tasks match your current search query or status filter.",
                                    actionLabel = "Clear Filters",
                                    onAction = {
                                        searchQuery = ""
                                        statusFilter = null
                                    }
                                )
                            }
                        }
                        else -> {
                            items(displayedItems, key = { it.id }) { item ->
                                WorkPreviewSummaryCard(
                                    item = item,
                                    onClick = { selectedItemId = item.id }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        AttachmentPreviewDialog(
            file = file,
            onDismiss = { previewFile = null },
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkPreviewSummaryCard(
    item: WorkPreviewItem,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxWidth()
            .testTag("work_preview_card_${item.id}")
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    MemberAvatarBadge(
                        name = item.memberName,
                        photoUrl = item.memberPhotoUrl,
                        size = 40.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = item.memberName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = IstTime.formatMillisIst(item.submittedAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                ReviewStatusBadge(item.reviewStatus)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WorkspaceTypeBadge(item.workspaceType)
                PillBadge(
                    text = item.teamName,
                    containerColor = SoftBackground,
                    contentColor = PrimaryBlack
                )
                PillBadge(
                    text = "Rev #${item.revisionNumber}",
                    containerColor = SoftLavender,
                    contentColor = SoftLavenderText
                )
                if (item.finalPoints > 0.0) {
                    PillBadge(
                        text = PointsCalculator.formatPoints(item.finalPoints),
                        containerColor = LimeGreen,
                        contentColor = LimeGreenText
                    )
                }
            }

            Text(
                text = item.taskTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = item.workCompleted,
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = null,
                        tint = SecondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${item.attachments.size} attachment${if (item.attachments.size == 1) "" else "s"} • ${item.progressPercent}% • ${"%.1f".format(item.hoursSpent)}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                }
                Text(
                    text = "Inspect →",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SoftLavenderText
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkPreviewDetailView(
    item: WorkPreviewItem,
    onBack: () -> Unit,
    onOpenTask: () -> Unit,
    onPreviewAttachment: (TaskAttachment) -> Unit,
    onOpenAttachmentExternal: (TaskAttachment) -> Unit,
    onShareAttachment: (TaskAttachment) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("work_preview_detail"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("work_preview_detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Back to Previews")
                }

                Button(
                    onClick = onOpenTask,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("work_preview_open_task_button")
                ) {
                    Text("Open Task")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            MemberAvatarBadge(
                                name = item.memberName,
                                photoUrl = item.memberPhotoUrl,
                                size = 48.dp
                            )
                            Column {
                                Text(
                                    text = item.memberName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = "Submitted: ${IstTime.formatMillisIst(item.submittedAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                        }
                        ReviewStatusBadge(item.reviewStatus)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkspaceTypeBadge(item.workspaceType)
                        PillBadge(item.teamName, SoftBackground, PrimaryBlack)
                        PillBadge("Revision #${item.revisionNumber}", SoftLavender, SoftLavenderText)
                        if (item.finalPoints > 0.0) {
                            PillBadge(
                                text = "Earned: ${PointsCalculator.formatPoints(item.finalPoints)}",
                                containerColor = LimeGreen,
                                contentColor = LimeGreenText
                            )
                        }
                    }

                    HorizontalDivider(color = SoftBorder)

                    Text(
                        text = item.taskTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Reported Progress: ${item.progressPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "${"%.1f".format(item.hoursSpent)}h logged",
                            style = MaterialTheme.typography.labelLarge,
                            color = SecondaryText
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (item.progressPercent.toFloat() / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = LimeGreenText,
                        trackColor = SoftBackground
                    )

                    DetailBlock(label = "Work Completed", value = item.workCompleted)
                    item.explanation?.takeIf { it.isNotBlank() }?.let {
                        DetailBlock(label = "Detailed Explanation", value = it)
                    }
                    item.challenges?.takeIf { it.isNotBlank() }?.let {
                        DetailBlock(label = "Challenges", value = it)
                    }
                    item.blockers?.takeIf { it.isNotBlank() }?.let {
                        DetailBlock(label = "Blockers", value = it)
                    }
                    item.nextAction?.takeIf { it.isNotBlank() }?.let {
                        DetailBlock(label = "Next Action", value = it)
                    }
                    item.reviewFeedback?.takeIf { it.isNotBlank() }?.let {
                        DetailBlock(label = "Reviewer Feedback", value = it)
                    }
                }
            }
        }

        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Submitted Files & Proofs (${item.attachments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )

                    if (item.attachments.isEmpty()) {
                        Text(
                            text = "No files attached to this submission.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                    } else {
                        item.attachments.forEach { att ->
                            Surface(
                                onClick = { onPreviewAttachment(att) },
                                color = SoftBackground,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("work_preview_attachment_${att.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Description,
                                                contentDescription = null,
                                                tint = SoftLavenderText
                                            )
                                            Column {
                                                Text(
                                                    text = att.fileName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = PrimaryBlack,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${att.mimeType} • ${AttachmentHelper.formatSize(att.sizeBytes)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SecondaryText
                                                )
                                            }
                                        }
                                        PillBadge("Preview", SoftLavender, SoftLavenderText)
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onPreviewAttachment(att) },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                        ) {
                                            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Preview")
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenAttachmentExternal(att) },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open")
                                        }
                                        OutlinedButton(
                                            onClick = { onShareAttachment(att) },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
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
                }
            }
        }
    }
}

@Composable
private fun DetailBlock(label: String, value: String) {
    Surface(
        color = SoftBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SoftBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SoftLavenderText
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = PrimaryBlack
            )
        }
    }
}
