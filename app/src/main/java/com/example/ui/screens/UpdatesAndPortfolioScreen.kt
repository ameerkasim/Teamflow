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
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateApprovalStatus
import com.example.data.model.DailyUpdateRevision
import com.example.data.model.MemberRole
import com.example.data.model.TaskStatus
import com.example.data.model.TeamMember
import com.example.ui.components.AttachmentPreviewDialog
import com.example.ui.components.DailyUpdateApprovalBadge
import com.example.ui.components.DailyUpdateDialog
import com.example.ui.components.DailyUpdateReviewDialog
import com.example.ui.components.DailyUpdateTimelinessBadge
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.PreviewableFile
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.PreparedAttachment

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyUpdatesScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    revisions: List<DailyUpdateRevision>,
    onLoadRevisions: (String?) -> Unit,
    onSubmitOrRevise: (
        existing: DailyUpdate?,
        date: String,
        completedToday: String,
        workInProgress: String?,
        pendingTasks: String?,
        challenges: String?,
        blockers: String?,
        tomorrowPlan: String?,
        hoursWorked: Double,
        attachmentName: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onSubmitOrReviseWithAttachment: ((
        existing: DailyUpdate?,
        date: String,
        completedToday: String,
        workInProgress: String?,
        pendingTasks: String?,
        challenges: String?,
        blockers: String?,
        tomorrowPlan: String?,
        hoursWorked: Double,
        attachmentName: String?,
        attachment: PreparedAttachment?
    ) -> Unit)? = null,
    onReviewDailyUpdate: (DailyUpdate, DailyUpdateApprovalStatus, String) -> Unit = { _, _, _ -> },
    onShowMessage: (String, Boolean) -> Unit = { _, _ -> }
) {
    val today = remember { IstTime.todayDate() }
    val sevenDaysAgo = remember { IstTime.daysAgoDate(7) }
    var dateFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, TODAY, WEEK
    var selectedMemberUid by rememberSaveable { mutableStateOf<String?>(null) }
    var memberMenuOpen by remember { mutableStateOf(false) }

    var showEditorFor by remember { mutableStateOf<DailyUpdate?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var inspectingRevisionsFor by remember { mutableStateOf<DailyUpdate?>(null) }
    var reviewingUpdateFor by remember { mutableStateOf<DailyUpdate?>(null) }
    var previewFile by remember { mutableStateOf<PreviewableFile?>(null) }

    val myTodayUpdate = remember(bundle.dailyUpdates, currentUserId, today) {
        bundle.dailyUpdates.firstOrNull { it.memberUid == currentUserId && it.date == today }
    }

    val activeMembers = remember(bundle.members) {
        bundle.members.filter { it.parsedRole == MemberRole.MEMBER && it.parsedStatus == AccountStatus.ACTIVE }
    }
    val todayUpdates = remember(bundle.dailyUpdates, today) {
        bundle.dailyUpdates.filter { it.date == today }
    }
    val submittedMemberUidsToday = remember(todayUpdates) {
        todayUpdates.map { it.memberUid }.toSet()
    }
    val onTimeTodayCount = remember(todayUpdates) {
        todayUpdates.count { IstTime.computeDailyUpdateTimeliness(it) == IstTime.DailyUpdateTimeliness.SUBMITTED_ON_TIME }
    }
    val lateTodayCount = remember(todayUpdates) {
        todayUpdates.count { IstTime.computeDailyUpdateTimeliness(it) == IstTime.DailyUpdateTimeliness.SUBMITTED_LATE }
    }
    val notSubmittedMembersToday = remember(activeMembers, submittedMemberUidsToday) {
        activeMembers.filter { it.uid !in submittedMemberUidsToday }
    }

    val filteredUpdates = remember(bundle.dailyUpdates, dateFilter, selectedMemberUid, today, sevenDaysAgo) {
        bundle.dailyUpdates
            .filter { selectedMemberUid == null || it.memberUid == selectedMemberUid }
            .filter { upd ->
                when (dateFilter) {
                    "TODAY" -> upd.date == today
                    "WEEK" -> upd.date >= sevenDaysAgo
                    else -> true
                }
            }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("daily_updates_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PastelHeroBrush)
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Daily Work Updates (IST)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    if (myTodayUpdate == null) {
                                        "You haven't logged today's update ($today) yet."
                                    } else {
                                        "Today's update logged (${myTodayUpdate.hoursWorked}h • Rev #${myTodayUpdate.revisionCount})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryBlack.copy(alpha = 0.78f)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            if (myTodayUpdate == null) {
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryBlack,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier.testTag("open_daily_update_button")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Log Today")
                                }
                            } else if (bundle.team.allowSelfRevision) {
                                OutlinedButton(
                                    onClick = { showEditorFor = myTodayUpdate },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, PrimaryBlack.copy(alpha = 0.25f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = PrimaryBlack
                                    ),
                                    modifier = Modifier.testTag("revise_today_update_button")
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revise Today")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("ALL" to "All Dates", "TODAY" to "Today", "WEEK" to "Last 7 Days").forEach { (key, label) ->
                            FilterChip(
                                selected = dateFilter == key,
                                onClick = { dateFilter = key },
                                label = { Text(label, fontWeight = FontWeight.Medium) },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = SoftBackground,
                                    labelColor = SecondaryText,
                                    selectedContainerColor = PrimaryBlack,
                                    selectedLabelColor = PureWhite
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = dateFilter == key,
                                    borderColor = SoftBorder,
                                    selectedBorderColor = PrimaryBlack
                                )
                            )
                        }
                        if (bundle.isAdmin) {
                            Box {
                                val memberLabel = bundle.members.firstOrNull { it.uid == selectedMemberUid }?.displayName ?: "All Members"
                                OutlinedButton(
                                    onClick = { memberMenuOpen = true },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = SoftBackground,
                                        contentColor = PrimaryBlack
                                    )
                                ) {
                                    Text(memberLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(
                                    expanded = memberMenuOpen,
                                    onDismissRequest = { memberMenuOpen = false },
                                    containerColor = PureWhite
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Members", color = PrimaryBlack) },
                                        onClick = { selectedMemberUid = null; memberMenuOpen = false }
                                    )
                                    bundle.members.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m.displayName, color = PrimaryBlack) },
                                            onClick = { selectedMemberUid = m.uid; memberMenuOpen = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (bundle.isAdmin || activeMembers.isNotEmpty()) {
            item {
                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .testTag("daily_update_deadline_tracker_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Today's 4:00 PM IST Cutoff Tracker",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PillBadge("Submitted ${todayUpdates.size}", SoftBlueContainer, SoftBlueText)
                            PillBadge("On Time $onTimeTodayCount", SoftGreenContainer, SoftGreenText)
                            PillBadge("Late $lateTodayCount", SoftOrangeContainer, SoftOrangeText)
                            PillBadge("Missing ${notSubmittedMembersToday.size}", SoftRedContainer, SoftRedText)
                        }
                        if (bundle.isAdmin && notSubmittedMembersToday.isNotEmpty()) {
                            Text(
                                "Pending today: ${notSubmittedMembersToday.joinToString { it.displayName }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftRedText
                            )
                        }
                    }
                }
            }
        }

        if (filteredUpdates.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Daily Updates Found",
                    subtitle = "Submit a daily standup update to track completed tasks, blockers, and hours worked.",
                    actionLabel = if (myTodayUpdate == null) "Submit Daily Update" else null,
                    onAction = if (myTodayUpdate == null) { { showCreateDialog = true } } else null,
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        } else {
            items(filteredUpdates, key = { it.id }) { update ->
                DailyUpdateCard(
                    update = update,
                    isAdmin = bundle.isAdmin,
                    canRevise = update.memberUid == currentUserId && bundle.team.allowSelfRevision,
                    onRevise = { showEditorFor = update },
                    onReview = { reviewingUpdateFor = update },
                    onPreviewAttachment = {
                        previewFile = PreviewableFile(
                            fileName = update.attachmentName ?: "daily_update_attachment",
                            mimeType = update.attachmentMimeType ?: "application/octet-stream",
                            sizeBytes = update.attachmentSizeBytes ?: 0L,
                            downloadUrl = update.attachmentUrl
                        )
                    },
                    onViewHistory = {
                        inspectingRevisionsFor = update
                        onLoadRevisions(update.id)
                    },
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        }
    }

    if (showCreateDialog) {
        DailyUpdateDialog(
            existingUpdate = null,
            selectedDate = today,
            onDismiss = { showCreateDialog = false },
            onSave = { date, completed, wip, pending, challenges, blockers, tomorrow, hours, attach ->
                onSubmitOrRevise(null, date, completed, wip, pending, challenges, blockers, tomorrow, hours, attach)
                showCreateDialog = false
            },
            onSaveWithAttachment = if (onSubmitOrReviseWithAttachment != null) {
                { date, completed, wip, pending, challenges, blockers, tomorrow, hours, attachName, prep ->
                    onSubmitOrReviseWithAttachment(
                        null, date, completed, wip, pending, challenges, blockers, tomorrow, hours, attachName, prep
                    )
                    showCreateDialog = false
                }
            } else null
        )
    }

    showEditorFor?.let { existing ->
        DailyUpdateDialog(
            existingUpdate = existing,
            selectedDate = existing.date,
            onDismiss = { showEditorFor = null },
            onSave = { date, completed, wip, pending, challenges, blockers, tomorrow, hours, attach ->
                onSubmitOrRevise(existing, date, completed, wip, pending, challenges, blockers, tomorrow, hours, attach)
                showEditorFor = null
            },
            onSaveWithAttachment = if (onSubmitOrReviseWithAttachment != null) {
                { date, completed, wip, pending, challenges, blockers, tomorrow, hours, attachName, prep ->
                    onSubmitOrReviseWithAttachment(
                        existing, date, completed, wip, pending, challenges, blockers, tomorrow, hours, attachName, prep
                    )
                    showEditorFor = null
                }
            } else null
        )
    }

    reviewingUpdateFor?.let { target ->
        DailyUpdateReviewDialog(
            update = target,
            onDismiss = { reviewingUpdateFor = null },
            onConfirm = { decision, feedback ->
                onReviewDailyUpdate(target, decision, feedback)
                reviewingUpdateFor = null
            }
        )
    }

    previewFile?.let { file ->
        AttachmentPreviewDialog(
            file = file,
            onDismiss = { previewFile = null },
            onShowMessage = onShowMessage
        )
    }

    inspectingRevisionsFor?.let { target ->
        AlertDialog(
            onDismissRequest = {
                inspectingRevisionsFor = null
                onLoadRevisions(null)
            },
            containerColor = PureWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "Revision History • ${target.date}",
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (revisions.isEmpty()) {
                        Text(
                            "No historical revision snapshots available yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                    } else {
                        revisions.forEach { rev ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = SoftBackground),
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "Revision #${rev.revisionNumber}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = SoftLavenderText
                                        )
                                        Text(
                                            "${rev.hoursWorked}h • ${IstTime.formatTimestamp(rev.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryText
                                        )
                                    }
                                    Text(rev.completedToday, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                                    rev.blockers?.takeIf { it.isNotBlank() }?.let {
                                        Text("Blockers: $it", style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        inspectingRevisionsFor = null
                        onLoadRevisions(null)
                    },
                    shape = TeamFlowButtonShape
                ) {
                    Text("Close", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyUpdateCard(
    update: DailyUpdate,
    isAdmin: Boolean,
    canRevise: Boolean,
    onRevise: () -> Unit,
    onReview: () -> Unit,
    onPreviewAttachment: () -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeliness = remember(update) { IstTime.computeDailyUpdateTimeliness(update) }
    val approvalStatus = update.parsedApprovalStatus

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_update_card_${update.id}")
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MemberAvatarBadge(name = update.memberName, size = 38.dp)
                    Column {
                        Text(
                            update.memberName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            "${update.date} • ${IstTime.formatTimestamp(update.updatedAt ?: update.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillBadge(
                        text = "${update.hoursWorked}h",
                        containerColor = SoftLavender,
                        contentColor = SoftLavenderText
                    )
                    PillBadge(
                        text = "Rev #${update.revisionCount}",
                        containerColor = SoftPeach,
                        contentColor = PrimaryBlack
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DailyUpdateTimelinessBadge(timeliness)
                DailyUpdateApprovalBadge(approvalStatus)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Completed Today",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SecondaryText
                )
                Text(update.completedToday, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
            }

            update.workInProgress?.takeIf { it.isNotBlank() }?.let {
                Text("In Progress: $it", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
            }
            update.pendingTasks?.takeIf { it.isNotBlank() }?.let {
                Text("Pending: $it", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
            }
            update.challenges?.takeIf { it.isNotBlank() }?.let {
                Text("Challenges: $it", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
            }
            update.blockers?.takeIf { it.isNotBlank() }?.let {
                Surface(
                    color = SoftRedContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Blockers: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftRedText,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            update.tomorrowPlan?.takeIf { it.isNotBlank() }?.let {
                Text(
                    "Tomorrow's Plan: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftLavenderText,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!update.attachmentUrl.isNullOrBlank() || !update.attachmentName.isNullOrBlank()) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = SecondaryText)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    update.attachmentName ?: "Attached file",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                update.attachmentSizeBytes?.let { sz ->
                                    Text(AttachmentHelper.formatSize(sz), style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                                }
                            }
                        }
                        if (!update.attachmentUrl.isNullOrBlank()) {
                            TextButton(onClick = onPreviewAttachment) {
                                Text("Open / Preview", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (approvalStatus != DailyUpdateApprovalStatus.PENDING || !update.reviewFeedback.isNullOrBlank()) {
                val (bg, fg) = if (approvalStatus == DailyUpdateApprovalStatus.REJECTED) {
                    SoftRedContainer to SoftRedText
                } else {
                    SoftGreenContainer to SoftGreenText
                }
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "${approvalStatus.label}${update.reviewedByName?.let { " by $it" } ?: ""}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = fg
                        )
                        update.reviewFeedback?.takeIf { it.isNotBlank() }?.let { fb ->
                            Text(fb, style = MaterialTheme.typography.bodySmall, color = fg)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewHistory,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("History", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (canRevise) {
                    OutlinedButton(
                        onClick = onRevise,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, PrimaryBlack),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Revise", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (isAdmin) {
                    Button(
                        onClick = onReview,
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("review_daily_update_button_${update.id}")
                    ) {
                        Icon(Icons.Outlined.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Review", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberPortfolioScreen(
    bundle: WorkspaceDataBundle,
    member: TeamMember?,
    currentUserId: String,
    onOpenTask: (String) -> Unit,
    onSavePortfolio: (
        memberUid: String,
        displayName: String,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        achievements: List<String>,
        workSamples: List<String>
    ) -> Unit
) {
    if (member == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SoftBackground)
                .padding(16.dp)
        ) {
            TeamFlowEmptyState(
                title = "Portfolio Unavailable",
                subtitle = "Member profile record is still syncing."
            )
        }
        return
    }

    val canEdit = member.uid == currentUserId || bundle.isAdmin
    var showEditDialog by remember { mutableStateOf(false) }

    val perf = remember(bundle.memberPerformance, member.uid) {
        bundle.memberPerformance.firstOrNull { it.memberUid == member.uid }
    }
    val approvedTasks = remember(bundle.tasks, member.uid) {
        bundle.tasks.filter {
            !it.archived && it.parsedStatus == TaskStatus.APPROVED && member.uid in it.assigneeUids
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("member_portfolio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Profile Header
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PastelHeroBrush)
                            .padding(18.dp)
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
                                MemberAvatarBadge(name = member.displayName, photoUrl = member.photoUrl, size = 56.dp)
                                Column {
                                    Text(
                                        member.displayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack
                                    )
                                    Text(
                                        member.jobTitle?.takeIf { it.isNotBlank() } ?: member.parsedRole.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SoftLavenderText
                                    )
                                    Text(
                                        member.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PrimaryBlack.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (canEdit) {
                                OutlinedButton(
                                    onClick = { showEditDialog = true },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, PrimaryBlack.copy(alpha = 0.25f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = PrimaryBlack
                                    ),
                                    modifier = Modifier.testTag("edit_portfolio_button")
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit")
                                }
                            }
                        }
                    }

                    val memberYear = com.example.util.ProfileFieldHelper.extractYearFromSkills(member.skills)
                    val remainingTags = member.skills.filter {
                        it.isNotBlank() && !com.example.util.ProfileFieldHelper.isYearValue(it)
                    }
                    if (!member.bio.isNullOrBlank() || !member.jobTitle.isNullOrBlank() || member.skills.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            member.bio?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                            }

                            if (!member.jobTitle.isNullOrBlank() || memberYear.isNotBlank() || remainingTags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    member.jobTitle?.takeIf { it.isNotBlank() }?.let { dept ->
                                        PillBadge(
                                            text = "Department: $dept",
                                            containerColor = SoftBlueContainer,
                                            contentColor = SoftBlueText
                                        )
                                    }
                                    if (memberYear.isNotBlank()) {
                                        PillBadge(
                                            text = "Year: $memberYear",
                                            containerColor = SoftLavender,
                                            contentColor = SoftLavenderText
                                        )
                                    }
                                    remainingTags.forEach { tag ->
                                        PillBadge(
                                            text = tag,
                                            containerColor = SoftLavender,
                                            contentColor = SoftLavenderText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Performance Metrics
        if (perf != null) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 820.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "Performance Analytics", subtitle = "Derived from approved tasks & updates")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            title = "Approved Tasks",
                            value = "${perf.approvedCount}/${perf.assignedCount}",
                            subtitle = "${perf.submissionRatePercent}% submitted",
                            icon = Icons.Outlined.CheckCircle,
                            accentColor = SoftGreenText,
                            iconContainerColor = SoftGreenContainer,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "On-Time Delivery",
                            value = "${perf.onTimeRatePercent}%",
                            subtitle = "${perf.rejectionCount} rejections",
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            accentColor = AccentBlue,
                            iconContainerColor = SoftBlueContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            title = "Daily Updates",
                            value = perf.dailyUpdatesCount.toString(),
                            subtitle = "Consistency logs",
                            icon = Icons.Outlined.EditCalendar,
                            accentColor = AccentPurple,
                            iconContainerColor = SoftLavender,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "Hours Logged",
                            value = "${"%.1f".format(perf.totalHoursLogged)}h",
                            subtitle = "${perf.overdueCount} overdue",
                            icon = Icons.Outlined.Schedule,
                            accentColor = SoftOrangeText,
                            iconContainerColor = SoftOrangeContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Achievements & Work Samples
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SoftPeach),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = PrimaryBlack, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            "Achievements & Milestones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                    }
                    if (member.achievements.isEmpty()) {
                        Text(
                            "No achievements added yet. Tap Edit to highlight key deliverables.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                    } else {
                        member.achievements.forEach { ach ->
                            Text("• $ach", style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SoftLavender),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.WorkHistory, contentDescription = null, tint = SoftLavenderText, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            "Work Samples",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                    }
                    if (member.workSamples.isEmpty()) {
                        Text(
                            "No work sample links or titles added yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                    } else {
                        member.workSamples.forEach { sample ->
                            Text(
                                "• $sample",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AccentBlue,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Approved Work Showcase
        item {
            SectionHeader(
                title = "Approved Tasks (${approvedTasks.size})",
                subtitle = "Completed and verified deliverables",
                modifier = Modifier.widthIn(max = 820.dp)
            )
        }
        if (approvedTasks.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Approved Tasks Yet",
                    subtitle = "Tasks approved by the workspace admin appear in your verified portfolio.",
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        } else {
            items(approvedTasks, key = { it.id }) { task ->
                Card(
                    onClick = { onOpenTask(task.id) },
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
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
                                task.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TaskStatusBadge(task.parsedStatus)
                            Text(
                                "${task.loggedHours}h logged • Approved ${IstTime.formatTimestamp(task.approvedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        PortfolioEditorDialog(
            member = member,
            onDismiss = { showEditDialog = false },
            onSave = { name, jobTitle, bio, skills, achievements, samples ->
                onSavePortfolio(member.uid, name, jobTitle, bio, skills, achievements, samples)
                showEditDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortfolioEditorDialog(
    member: TeamMember,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        achievements: List<String>,
        workSamples: List<String>
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(member.displayName) }
    var department by rememberSaveable { mutableStateOf(member.jobTitle ?: "") }
    var bio by rememberSaveable { mutableStateOf(member.bio ?: "") }
    var selectedYear by rememberSaveable {
        mutableStateOf(com.example.util.ProfileFieldHelper.extractYearFromSkills(member.skills))
    }
    var deptMenuExpanded by remember { mutableStateOf(false) }
    var yearDropdownExpanded by remember { mutableStateOf(false) }
    var achievementsText by rememberSaveable { mutableStateOf(member.achievements.joinToString("\n")) }
    var samplesText by rememberSaveable { mutableStateOf(member.workSamples.joinToString("\n")) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlack,
        unfocusedBorderColor = SoftBorder,
        focusedContainerColor = SoftBackground,
        unfocusedContainerColor = SoftBackground,
        focusedLabelColor = PrimaryBlack
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Edit Portfolio", fontWeight = FontWeight.Bold, color = PrimaryBlack) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("Department") },
                        placeholder = { Text("e.g. CSE") },
                        trailingIcon = {
                            IconButton(onClick = { deptMenuExpanded = true }) {
                                Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Choose department")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = deptMenuExpanded,
                        onDismissRequest = { deptMenuExpanded = false }
                    ) {
                        com.example.util.ProfileFieldHelper.DEPARTMENT_OPTIONS.forEach { deptOption ->
                            DropdownMenuItem(
                                text = { Text(deptOption) },
                                onClick = {
                                    department = deptOption
                                    deptMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = yearDropdownExpanded,
                    onExpandedChange = { yearDropdownExpanded = !yearDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedYear.ifBlank { "Not specified" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Year") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearDropdownExpanded)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = yearDropdownExpanded,
                        onDismissRequest = { yearDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Not specified") },
                            onClick = {
                                selectedYear = ""
                                yearDropdownExpanded = false
                            }
                        )
                        com.example.util.ProfileFieldHelper.YEAR_OPTIONS.forEach { yearOption ->
                            DropdownMenuItem(
                                text = { Text(yearOption) },
                                onClick = {
                                    selectedYear = yearOption
                                    yearDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio & Focus Area") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = achievementsText,
                    onValueChange = { achievementsText = it },
                    label = { Text("Achievements (one per line)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = samplesText,
                    onValueChange = { samplesText = it },
                    label = { Text("Work Samples / Links (one per line)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, color = SoftRedText, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        errorMsg = "Display name is required."
                    } else {
                        onSave(
                            cleanName,
                            department.trim().ifBlank { null },
                            bio.trim().ifBlank { null },
                            com.example.util.ProfileFieldHelper.mergeYearIntoSkills(selectedYear, member.skills),
                            achievementsText.lines().map { it.trim() }.filter { it.isNotBlank() },
                            samplesText.lines().map { it.trim() }.filter { it.isNotBlank() }
                        )
                    }
                },
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite)
            ) {
                Text("Save Portfolio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
