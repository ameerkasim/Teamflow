package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WorkHistory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateRevision
import com.example.data.model.TaskStatus
import com.example.data.model.TeamMember
import com.example.ui.components.DailyUpdateDialog
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerContainer
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime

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
    ) -> Unit
) {
    val today = remember { IstTime.todayDate() }
    val sevenDaysAgo = remember { IstTime.daysAgoDate(7) }
    var dateFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, TODAY, WEEK
    var selectedMemberUid by rememberSaveable { mutableStateOf<String?>(null) }
    var memberMenuOpen by remember { mutableStateOf(false) }

    var showEditorFor by remember { mutableStateOf<DailyUpdate?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var inspectingRevisionsFor by remember { mutableStateOf<DailyUpdate?>(null) }

    val myTodayUpdate = remember(bundle.dailyUpdates, currentUserId, today) {
        bundle.dailyUpdates.firstOrNull { it.memberUid == currentUserId && it.date == today }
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
            .testTag("daily_updates_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Daily Work Updates (IST)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (myTodayUpdate == null) {
                                    "You haven't logged today's update ($today) yet."
                                } else {
                                    "Today's update logged (${myTodayUpdate.hoursWorked}h • Rev #${myTodayUpdate.revisionCount})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (myTodayUpdate == null) {
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.testTag("open_daily_update_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log Today")
                            }
                        } else if (bundle.team.allowSelfRevision) {
                            OutlinedButton(
                                onClick = { showEditorFor = myTodayUpdate },
                                modifier = Modifier.testTag("revise_today_update_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Revise Today")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("ALL" to "All Dates", "TODAY" to "Today", "WEEK" to "Last 7 Days").forEach { (key, label) ->
                            FilterChip(
                                selected = dateFilter == key,
                                onClick = { dateFilter = key },
                                label = { Text(label) }
                            )
                        }
                        if (bundle.isAdmin) {
                            androidx.compose.foundation.layout.Box {
                                val memberLabel = bundle.members.firstOrNull { it.uid == selectedMemberUid }?.displayName ?: "All Members"
                                OutlinedButton(onClick = { memberMenuOpen = true }) {
                                    Text(memberLabel, maxLines = 1)
                                }
                                DropdownMenu(
                                    expanded = memberMenuOpen,
                                    onDismissRequest = { memberMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Members") },
                                        onClick = { selectedMemberUid = null; memberMenuOpen = false }
                                    )
                                    bundle.members.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m.displayName) },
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

        if (filteredUpdates.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Daily Updates Found",
                    subtitle = "Submit a daily standup update to track completed tasks, blockers, and hours worked.",
                    actionLabel = if (myTodayUpdate == null) "Submit Daily Update" else null,
                    onAction = if (myTodayUpdate == null) { { showCreateDialog = true } } else null,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(filteredUpdates, key = { it.id }) { update ->
                DailyUpdateCard(
                    update = update,
                    canRevise = update.memberUid == currentUserId && bundle.team.allowSelfRevision,
                    onRevise = { showEditorFor = update },
                    onViewHistory = {
                        inspectingRevisionsFor = update
                        onLoadRevisions(update.id)
                    },
                    modifier = Modifier.widthIn(max = 760.dp)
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
            }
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
            }
        )
    }

    inspectingRevisionsFor?.let { target ->
        AlertDialog(
            onDismissRequest = {
                inspectingRevisionsFor = null
                onLoadRevisions(null)
            },
            title = {
                Text("Revision History • ${target.date}", fontWeight = FontWeight.Bold)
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        revisions.forEach { rev ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                                border = BorderStroke(1.dp, BorderSlate),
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
                                            color = ForestGreen
                                        )
                                        Text(
                                            "${rev.hoursWorked}h • ${IstTime.formatTimestamp(rev.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(rev.completedToday, style = MaterialTheme.typography.bodySmall)
                                    rev.blockers?.takeIf { it.isNotBlank() }?.let {
                                        Text("Blockers: $it", style = MaterialTheme.typography.bodySmall, color = DangerRed)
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
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun DailyUpdateCard(
    update: DailyUpdate,
    canRevise: Boolean,
    onRevise: () -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSlate),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_update_card_${update.id}")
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MemberAvatarBadge(name = update.memberName, size = 36.dp)
                    Column {
                        Text(update.memberName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${update.date} • ${IstTime.formatTimestamp(update.updatedAt ?: update.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillBadge(
                        text = "${update.hoursWorked}h",
                        containerColor = ForestGreenContainer,
                        contentColor = ForestGreen
                    )
                    PillBadge(
                        text = "Rev #${update.revisionCount}",
                        containerColor = PremiumGoldContainer,
                        contentColor = PremiumGoldDark
                    )
                }
            }

            Text("Completed Today", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(update.completedToday, style = MaterialTheme.typography.bodyMedium)

            update.workInProgress?.takeIf { it.isNotBlank() }?.let {
                Text("In Progress: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            update.pendingTasks?.takeIf { it.isNotBlank() }?.let {
                Text("Pending: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            update.challenges?.takeIf { it.isNotBlank() }?.let {
                Text("Challenges: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            update.blockers?.takeIf { it.isNotBlank() }?.let {
                Surface(color = DangerContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Blockers: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            update.tomorrowPlan?.takeIf { it.isNotBlank() }?.let {
                Text("Tomorrow's Plan: $it", style = MaterialTheme.typography.bodySmall, color = ForestGreen)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewHistory,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Revision History")
                }
                if (canRevise) {
                    OutlinedButton(
                        onClick = onRevise,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit / Revise")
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
        TeamFlowEmptyState(
            title = "Portfolio Unavailable",
            subtitle = "Member profile record is still syncing.",
            modifier = Modifier.padding(16.dp)
        )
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
            .testTag("member_portfolio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Profile Header
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                Text(member.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    member.jobTitle?.takeIf { it.isNotBlank() } ?: member.parsedRole.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ForestGreen
                                )
                                Text(
                                    member.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (canEdit) {
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("edit_portfolio_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }
                    }

                    member.bio?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (member.skills.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            member.skills.forEach { skill ->
                                AssistChip(onClick = {}, label = { Text(skill) })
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
                    modifier = Modifier.widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "Performance Analytics", subtitle = "Derived from approved tasks & updates")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            title = "Approved Tasks",
                            value = "${perf.approvedCount}/${perf.assignedCount}",
                            subtitle = "${perf.submissionRatePercent}% submitted",
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = SuccessGreen,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "On-Time Delivery",
                            value = "${perf.onTimeRatePercent}%",
                            subtitle = "${perf.rejectionCount} rejections",
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            accentColor = InfoBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            title = "Daily Updates",
                            value = perf.dailyUpdatesCount.toString(),
                            subtitle = "Consistency logs",
                            icon = Icons.Rounded.EditCalendar,
                            accentColor = ForestGreen,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "Hours Logged",
                            value = "${"%.1f".format(perf.totalHoursLogged)}h",
                            subtitle = "${perf.overdueCount} overdue",
                            icon = Icons.Rounded.Schedule,
                            accentColor = WarningAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Achievements & Work Samples
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = ForestGreen)
                        Text("Achievements & Milestones", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (member.achievements.isEmpty()) {
                        Text(
                            "No achievements added yet. Tap Edit to highlight key deliverables.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        member.achievements.forEach { ach ->
                            Text("• $ach", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WorkHistory, contentDescription = null, tint = ForestGreen)
                        Text("Work Samples", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (member.workSamples.isEmpty()) {
                        Text(
                            "No work sample links or titles added yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        member.workSamples.forEach { sample ->
                            Text("• $sample", style = MaterialTheme.typography.bodyMedium, color = ForestGreen)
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
                modifier = Modifier.widthIn(max = 760.dp)
            )
        }
        if (approvedTasks.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Approved Tasks Yet",
                    subtitle = "Tasks approved by the workspace admin appear in your verified portfolio.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(approvedTasks, key = { it.id }) { task ->
                Card(
                    onClick = { onOpenTask(task.id) },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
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
                                task.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TaskPriorityBadge(task.parsedPriority)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TaskStatusBadge(task.parsedStatus)
                            Text(
                                "${task.loggedHours}h logged • Approved ${IstTime.formatTimestamp(task.approvedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    var jobTitle by rememberSaveable { mutableStateOf(member.jobTitle ?: "") }
    var bio by rememberSaveable { mutableStateOf(member.bio ?: "") }
    var skillsText by rememberSaveable { mutableStateOf(member.skills.joinToString(", ")) }
    var achievementsText by rememberSaveable { mutableStateOf(member.achievements.joinToString("\n")) }
    var samplesText by rememberSaveable { mutableStateOf(member.workSamples.joinToString("\n")) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Portfolio", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Display Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jobTitle,
                    onValueChange = { jobTitle = it },
                    label = { Text("Role / Job Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio & Focus Area") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = skillsText,
                    onValueChange = { skillsText = it },
                    label = { Text("Skills (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = achievementsText,
                    onValueChange = { achievementsText = it },
                    label = { Text("Achievements (one per line)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = samplesText,
                    onValueChange = { samplesText = it },
                    label = { Text("Work Samples / Links (one per line)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall) }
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
                            jobTitle.trim().ifBlank { null },
                            bio.trim().ifBlank { null },
                            skillsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            achievementsText.lines().map { it.trim() }.filter { it.isNotBlank() },
                            samplesText.lines().map { it.trim() }.filter { it.isNotBlank() }
                        )
                    }
                }
            ) {
                Text("Save Portfolio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
