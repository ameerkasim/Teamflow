package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.io.File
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.firebase.FirebaseStorageHelper
import com.example.data.firebase.UiState
import com.example.data.model.AssignmentStatus
import com.example.data.model.PointAdjustment
import com.example.data.model.ScheduleStatus
import com.example.data.model.ScheduleTargetMode
import com.example.data.model.ScheduledTaskItem
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSeenStatus
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.TeamMember
import com.example.ui.components.AttachmentPreviewDialog
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.ManualPointsAdjustmentDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.OverdueBadge
import com.example.ui.components.OverlappingAvatarGroup
import com.example.ui.components.PreviewableFile
import com.example.ui.components.ReasonInputDialog
import com.example.ui.components.RescheduleTaskDialog
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.ReviewSubmissionDialog
import com.example.ui.components.SectionHeader
import androidx.compose.material.icons.outlined.Lock
import com.example.ui.components.AccessWindowLockedBadge
import com.example.ui.components.SubmitWorkDialog
import com.example.ui.components.TaskEditorDialog
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskSeenStatusBadge
import com.example.ui.components.TaskSeenSummaryBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.ViewAllProofsDialog
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftLimeContainer
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.TaskDetailBundle
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.util.PreparedAttachment

internal fun TaskItem.matchesGlobalSearch(
    rawQuery: String,
    members: List<TeamMember> = emptyList()
): Boolean {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return true
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val assignedMembers = members.filter { it.uid in assigneeUids }
    val effPriority = PointsCalculator.effectiveTaskPriority(this).priority
    return tokens.all { token ->
        title.contains(token, ignoreCase = true) ||
            effPriority.label.contains(token, ignoreCase = true) ||
            effPriority.name.contains(token, ignoreCase = true) ||
            parsedPriority.label.contains(token, ignoreCase = true) ||
            priority.contains(token, ignoreCase = true) ||
            assigneeNames.any { name -> name.contains(token, ignoreCase = true) } ||
            assignedMembers.any { member ->
                member.displayName.contains(token, ignoreCase = true) ||
                    member.email.contains(token, ignoreCase = true)
            } ||
            category.contains(token, ignoreCase = true) ||
            tags.any { tag -> tag.contains(token, ignoreCase = true) }
    }
}

internal fun filterTasksForList(
    tasks: List<TaskItem>,
    members: List<TeamMember>,
    selectedStatusTab: String,
    searchQuery: String,
    selectedPriorityFilter: String? = null,
    selectedMemberFilter: String?,
    showArchived: Boolean,
    sortBy: String
): List<TaskItem> {
    return tasks
        .filter { it.archived == showArchived }
        .filter { selectedStatusTab == "ALL" || it.status == selectedStatusTab }
        .filter {
            selectedPriorityFilter == null ||
                PointsCalculator.effectiveTaskPriority(it).priority.name == selectedPriorityFilter ||
                it.priority == selectedPriorityFilter
        }
        .filter { selectedMemberFilter == null || selectedMemberFilter in it.assigneeUids }
        .filter { it.matchesGlobalSearch(searchQuery, members) }
        .let { list ->
            when (sortBy) {
                "PRIORITY" -> list.sortedByDescending { PointsCalculator.effectiveTaskPriority(it).priority.sortWeight }
                "UPDATED" -> list.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                else -> list.sortedBy { it.dueDate.ifBlank { "9999-99-99" } }
            }
        }
}

@Composable
fun TasksScreen(
    bundle: WorkspaceDataBundle,
    initialShowScheduledTab: Boolean = false,
    onCreateTaskClick: () -> Unit,
    onOpenTask: (String) -> Unit,
    onQuickStartTask: (TaskItem) -> Unit,
    onRescheduleScheduled: (ScheduledTaskItem, String, String, Long) -> Unit = { _, _, _, _ -> },
    onCancelScheduled: (ScheduledTaskItem) -> Unit = {},
    onPublishScheduledNow: (ScheduledTaskItem) -> Unit = {},
    onDeleteScheduled: (ScheduledTaskItem) -> Unit = {}
) {
    var showScheduledTab by rememberSaveable { mutableStateOf(initialShowScheduledTab) }
    LaunchedEffect(initialShowScheduledTab) {
        showScheduledTab = initialShowScheduledTab
    }
    var rescheduleTarget by remember { mutableStateOf<ScheduledTaskItem?>(null) }
    var selectedStatusTab by rememberSaveable { mutableStateOf("ALL") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedMemberFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("DUE_DATE") }

    var memberMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val statusTabs = listOf(
        "ALL" to "All",
        TaskStatus.ASSIGNED.name to "Assigned",
        TaskStatus.IN_PROGRESS.name to "In Progress",
        TaskStatus.SUBMITTED.name to "Submitted",
        TaskStatus.APPROVED.name to "Approved",
        TaskStatus.REJECTED.name to "Rejected",
        TaskStatus.BLOCKED.name to "Blocked"
    )

    val filteredTasks = remember(
        bundle.tasks,
        bundle.members,
        selectedStatusTab,
        searchQuery,
        selectedMemberFilter,
        showArchived,
        sortBy
    ) {
        filterTasksForList(
            tasks = bundle.tasks,
            members = bundle.members,
            selectedStatusTab = selectedStatusTab,
            searchQuery = searchQuery,
            selectedPriorityFilter = null,
            selectedMemberFilter = selectedMemberFilter,
            showArchived = showArchived,
            sortBy = sortBy
        )
    }

    val filteredScheduledTasks = remember(bundle.scheduledTasks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) bundle.scheduledTasks
        else bundle.scheduledTasks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true) ||
                it.targetMode.label.contains(q, ignoreCase = true)
        }
    }

    val pendingScheduledCount = remember(bundle.scheduledTasks) {
        bundle.scheduledTasks.count {
            it.status == ScheduleStatus.PENDING || it.status == ScheduleStatus.PUBLISHING
        }
    }

    val effectiveScheduledMode = bundle.isAdmin && showScheduledTab

    val hasActiveFilters = searchQuery.isNotBlank() ||
        selectedStatusTab != "ALL" ||
        selectedMemberFilter != null ||
        showArchived

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        // Pinned Global Search Bar Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SoftBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = if (effectiveScheduledMode) "Scheduled Tasks" else if (bundle.isAdmin) "Team Tasks" else "My Tasks",
                    subtitle = if (effectiveScheduledMode) {
                        "${filteredScheduledTasks.size} scheduled • IST Manual Publish"
                    } else {
                        "${filteredTasks.size} shown • IST Deadlines"
                    },
                    actionLabel = if (!effectiveScheduledMode && hasActiveFilters) "Clear Filters" else null,
                    onAction = if (!effectiveScheduledMode && hasActiveFilters) {
                        {
                            searchQuery = ""
                            selectedStatusTab = "ALL"
                            selectedMemberFilter = null
                            showArchived = false
                        }
                    } else null
                )

                if (bundle.isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showScheduledTab,
                            onClick = { showScheduledTab = false },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PureWhite,
                                labelColor = PrimaryBlack,
                                selectedContainerColor = PrimaryBlack,
                                selectedLabelColor = PureWhite
                            ),
                            label = { Text("Active Tasks") },
                            modifier = Modifier.testTag("tasks_active_tab")
                        )
                        FilterChip(
                            selected = showScheduledTab,
                            onClick = { showScheduledTab = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PureWhite,
                                labelColor = PrimaryBlack,
                                selectedContainerColor = PrimaryBlack,
                                selectedLabelColor = PureWhite
                            ),
                            label = {
                                Text(
                                    if (pendingScheduledCount > 0) "Scheduled ($pendingScheduledCount)" else "Scheduled"
                                )
                            },
                            modifier = Modifier.testTag("tasks_scheduled_tab")
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search by title, assignee, or category...",
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Search tasks",
                            tint = SecondaryText
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("tasks_search_clear_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = PrimaryBlack
                                )
                            }
                        }
                    },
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
                        .testTag("tasks_search_input")
                )
            }
        }
        HorizontalDivider(color = SoftBorder)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tasks_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (effectiveScheduledMode) {
                    if (filteredScheduledTasks.isEmpty()) {
                        item {
                            TeamFlowEmptyState(
                                title = "No Scheduled Tasks",
                                subtitle = "Tap + and switch Publication Mode to \"Schedule (IST)\" to queue tasks for Admin review and manual publication.",
                                actionLabel = "Schedule Task",
                                onAction = onCreateTaskClick,
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    } else {
                        items(filteredScheduledTasks, key = { it.id }) { sched ->
                            ScheduledTaskListCard(
                                scheduledTask = sched,
                                onOpenPublishedTask = { onOpenTask(sched.publishedTaskId) },
                                onPublishNow = { onPublishScheduledNow(sched) },
                                onReschedule = { rescheduleTarget = sched },
                                onCancel = { onCancelScheduled(sched) },
                                onDelete = { onDeleteScheduled(sched) },
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    }
                } else {
                    item {
                        Column(
                            modifier = Modifier.widthIn(max = 820.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                        // Status Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            statusTabs.forEach { (key, label) ->
                                val selected = selectedStatusTab == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedStatusTab = key },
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
                                    label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) }
                                )
                            }
                        }

                        // Filter & Sort Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (bundle.isAdmin && bundle.members.isNotEmpty()) {
                                Box {
                                    val memberLabel = bundle.members.firstOrNull { it.uid == selectedMemberFilter }?.displayName
                                    OutlinedButton(
                                        onClick = { memberMenuExpanded = true },
                                        shape = TeamFlowButtonShape,
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                        border = BorderStroke(1.dp, SoftBorder)
                                    ) {
                                        Text(memberLabel?.let { "Member: $it" } ?: "Member: All")
                                    }
                                    DropdownMenu(
                                        expanded = memberMenuExpanded,
                                        onDismissRequest = { memberMenuExpanded = false },
                                        modifier = Modifier.background(PureWhite)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("All Members") },
                                            onClick = { selectedMemberFilter = null; memberMenuExpanded = false }
                                        )
                                        bundle.members.forEach { m ->
                                            DropdownMenuItem(
                                                text = { Text(m.displayName) },
                                                onClick = { selectedMemberFilter = m.uid; memberMenuExpanded = false }
                                            )
                                        }
                                    }
                                }
                            }

                            Box {
                                OutlinedButton(
                                    onClick = { sortMenuExpanded = true },
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                    border = BorderStroke(1.dp, SoftBorder)
                                ) {
                                    Text(
                                        if (sortBy == "UPDATED") "Sort: Updated" else "Sort: Due Date"
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false },
                                    modifier = Modifier.background(PureWhite)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Due Date") },
                                        onClick = { sortBy = "DUE_DATE"; sortMenuExpanded = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Recently Updated") },
                                        onClick = { sortBy = "UPDATED"; sortMenuExpanded = false }
                                    )
                                }
                            }

                            if (bundle.isAdmin) {
                                FilterChip(
                                    selected = showArchived,
                                    onClick = { showArchived = !showArchived },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PureWhite,
                                        labelColor = PrimaryBlack,
                                        selectedContainerColor = PrimaryBlack,
                                        selectedLabelColor = PureWhite
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = showArchived,
                                        borderColor = SoftBorder,
                                        selectedBorderColor = PrimaryBlack
                                    ),
                                    label = { Text("Archived") }
                                )
                            }
                        }
                    }
                }

                    if (filteredTasks.isEmpty()) {
                        item {
                            TeamFlowEmptyState(
                                title = "No Matching Tasks",
                                subtitle = when {
                                    searchQuery.isNotBlank() ->
                                        "No tasks match \"${searchQuery.trim()}\" by title, assignee, or category."
                                    bundle.isAdmin ->
                                        "Create and assign tasks to your team members to track progress."
                                    else ->
                                        "No tasks match the current tab or search filters."
                                },
                                actionLabel = when {
                                    hasActiveFilters -> "Clear Search & Filters"
                                    bundle.isAdmin -> "Assign Task"
                                    else -> null
                                },
                                onAction = when {
                                    hasActiveFilters -> {
                                        {
                                            searchQuery = ""
                                            selectedStatusTab = "ALL"
                                            selectedMemberFilter = null
                                            showArchived = false
                                        }
                                    }
                                    bundle.isAdmin -> onCreateTaskClick
                                    else -> null
                                },
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    } else {
                        items(filteredTasks, key = { it.id }) { task ->
                            val assignmentsForTask = bundle.taskAssignments.filter {
                                it.taskId == task.id && it.parsedAssignmentStatus != AssignmentStatus.REMOVED
                            }
                            TaskListCard(
                                task = task,
                                isAdmin = bundle.isAdmin,
                                taskAssignments = assignmentsForTask,
                                onOpen = { onOpenTask(task.id) },
                                onQuickStart = { onQuickStartTask(task) },
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    }
                }
            }

            if (bundle.isAdmin) {
                FloatingActionButton(
                    onClick = onCreateTaskClick,
                    containerColor = PrimaryBlack,
                    contentColor = PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .testTag("create_task_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Assign New Task")
                }
            }
        }
    }

    rescheduleTarget?.let { target ->
        RescheduleTaskDialog(
            scheduledTask = target,
            onDismiss = { rescheduleTarget = null },
            onConfirm = { newDate, newTime, newMillis ->
                onRescheduleScheduled(target, newDate, newTime, newMillis)
                rescheduleTarget = null
            }
        )
    }
}

@Composable
private fun ScheduledTaskListCard(
    scheduledTask: ScheduledTaskItem,
    onOpenPublishedTask: () -> Unit,
    onPublishNow: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetLabel = when (scheduledTask.targetMode) {
        ScheduleTargetMode.ALL -> "All Active Members"
        ScheduleTargetMode.DEPARTMENT -> "Dept: ${scheduledTask.targetDepartments.joinToString(", ")}"
        ScheduleTargetMode.ACADEMIC_YEAR -> "Year: ${scheduledTask.targetAcademicYears.joinToString(", ")}"
        ScheduleTargetMode.SECTION -> "Section: ${scheduledTask.targetSections.joinToString(", ")}"
        ScheduleTargetMode.INDIVIDUAL -> "${scheduledTask.targetMemberUids.size} Selected Student(s)"
    }

    val (statusBg, statusFg) = when (scheduledTask.status) {
        ScheduleStatus.PENDING -> SoftLavender to SoftLavenderText
        ScheduleStatus.PUBLISHING -> SoftPeach to PrimaryBlack
        ScheduleStatus.PUBLISHED -> SoftLimeContainer to LimeGreenText
        ScheduleStatus.CANCELLED -> SoftBackground to SecondaryText
        ScheduleStatus.FAILED -> SoftRedContainer to SoftRedText
    }

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("scheduled_task_card_${scheduledTask.id}")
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
                Text(
                    text = scheduledTask.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = scheduledTask.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = AccentBlue,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                color = SoftBackground,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Publish (IST): ${scheduledTask.scheduledPublishDate} ${scheduledTask.scheduledPublishTime}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = scheduledTask.dueDurationHours?.let { "Deadline: ${it.toInt()}h after publish" }
                            ?: "Due: ${scheduledTask.dueDate} ${scheduledTask.dueTime} IST",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            }

            if (scheduledTask.status == ScheduleStatus.FAILED && scheduledTask.failureReason.isNotBlank()) {
                Surface(
                    color = SoftRedContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = scheduledTask.failureReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftRedText,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (scheduledTask.status == ScheduleStatus.PUBLISHED && scheduledTask.publishedTaskId.isNotBlank()) {
                    Button(
                        onClick = onOpenPublishedTask,
                        shape = TeamFlowButtonShape
                    ) {
                        Text("Open Task")
                    }
                } else {
                    if (scheduledTask.status == ScheduleStatus.PENDING || scheduledTask.status == ScheduleStatus.FAILED) {
                        Button(
                            onClick = onPublishNow,
                            shape = TeamFlowButtonShape
                        ) {
                            Text("Publish Now")
                        }
                    }
                    if (scheduledTask.status == ScheduleStatus.PENDING ||
                        scheduledTask.status == ScheduleStatus.FAILED ||
                        scheduledTask.status == ScheduleStatus.CANCELLED
                    ) {
                        OutlinedButton(
                            onClick = onReschedule,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder)
                        ) {
                            Text("Reschedule")
                        }
                    }
                    if (scheduledTask.status == ScheduleStatus.PENDING) {
                        TextButton(onClick = onCancel) {
                            Text("Cancel", color = SoftRedText)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (scheduledTask.status != ScheduleStatus.PUBLISHING) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete scheduled task",
                            tint = SoftRedText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskListCard(
    task: TaskItem,
    isAdmin: Boolean,
    taskAssignments: List<TaskAssignment> = emptyList(),
    onOpen: () -> Unit,
    onQuickStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seenSummary = remember(task.id, task.assigneeUids, taskAssignments) {
        if (isAdmin && task.assigneeUids.isNotEmpty()) {
            PointsCalculator.summarizeTaskSeen(task = task, storedAssignments = taskAssignments)
        } else null
    }
    val memberSeenStatus = remember(task.id, isAdmin, taskAssignments) {
        if (!isAdmin) {
            taskAssignments.firstOrNull()?.effectiveSeenStatus ?: TaskSeenStatus.NOT_SEEN
        } else null
    }
    val effectivePriority = remember(task) {
        PointsCalculator.effectiveTaskPriority(task)
    }
    val accessLocked = remember(task, taskAssignments, isAdmin) {
        IstTime.isTaskAccessWindowLockedForMember(
            task = task,
            assignment = taskAssignments.firstOrNull(),
            isPrivileged = isAdmin
        )
    }

    Card(
        onClick = onOpen,
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_item_card_${task.id}")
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
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskStatusBadge(task.parsedStatus)
                TaskPriorityBadge(effectivePriority)
                if (accessLocked) AccessWindowLockedBadge()
                if (isAdmin && seenSummary != null) {
                    TaskSeenSummaryBadge(
                        summary = seenSummary,
                        modifier = Modifier.testTag("task_list_seen_summary_${task.id}")
                    )
                } else if (!isAdmin && memberSeenStatus != null) {
                    TaskSeenStatusBadge(
                        status = memberSeenStatus,
                        modifier = Modifier.testTag("task_list_seen_status_${task.id}")
                    )
                }
                if (IstTime.isTaskOverdue(task)) OverdueBadge()
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = task.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                val taskMaxPts = PointsCalculator.effectiveMaxPoints(task)
                if (taskMaxPts > 0.0) {
                    Surface(
                        color = SoftBlueContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Max ${PointsCalculator.formatPoints(taskMaxPts)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (!task.description.isNullOrBlank()) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LinearProgressIndicator(
                progress = { (task.progressPercent.coerceIn(0L, 100L)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (task.parsedStatus == TaskStatus.APPROVED) LimeGreen else AccentPurple,
                trackColor = SoftBackground
            )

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
                    if (task.assigneeNames.isNotEmpty()) {
                        OverlappingAvatarGroup(names = task.assigneeNames, maxVisible = 3, avatarSize = 26.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.assigneeNames.joinToString().ifBlank { "Unassigned" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Due ${task.dueDate} at ${task.dueTime} IST • ${task.progressPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                if (!isAdmin && !accessLocked && task.parsedStatus == TaskStatus.ASSIGNED) {
                    OutlinedButton(
                        onClick = onQuickStart,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    detailState: UiState<TaskDetailBundle>,
    isAdmin: Boolean,
    isBusy: Boolean = false,
    members: List<TeamMember>,
    currentUserId: String,
    taskAssignments: List<TaskAssignment> = emptyList(),
    pointAdjustments: List<PointAdjustment> = emptyList(),
    onBack: () -> Unit,
    onEditTask: (
        task: TaskItem,
        title: String,
        description: String?,
        instructions: String?,
        category: String,
        tags: List<String>,
        priority: TaskPriority,
        assignees: List<TeamMember>,
        startDate: String,
        dueDate: String,
        dueTime: String,
        estimatedHours: Double,
        existingDescriptionImageUrls: List<String>,
        pendingDescriptionImageUris: List<Uri>,
        pendingReferenceFiles: List<PreparedAttachment>
    ) -> Unit,
    onAttachDescriptionImage: (TaskItem, Uri) -> Unit = { _, _ -> },
    onRemoveDescriptionImage: (TaskItem, String) -> Unit = { _, _ -> },
    onMemberProgressUpdate: (TaskItem, TaskStatus, Long, Double, String?) -> Unit,
    onSubmitWork: (
        task: TaskItem,
        nextRev: Long,
        workCompleted: String,
        progress: Long,
        explanation: String?,
        challenges: String?,
        blockers: String?,
        nextAction: String?,
        hoursSpent: Double,
        attachments: List<PreparedAttachment>
    ) -> Unit,
    onReviewSubmission: (TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?) -> Unit,
    onAdjustMemberPoints: (TaskItem, TaskAssignment, Double, String) -> Unit = { _, _, _, _ -> },
    onArchiveTask: (TaskItem, Boolean) -> Unit,
    onCancelTask: (TaskItem, String) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onAddComment: (TaskItem, String) -> Unit,
    onUploadAttachment: (TaskItem, PreparedAttachment, isReferenceDoc: Boolean) -> Unit,
    onDeleteAttachment: (String, String, String) -> Unit,
    onUploadVoiceMemo: (TaskItem, Uri) -> Unit = { _, _ -> },
    onMarkTaskSeen: (TaskItem) -> Unit = {},
    onShowMessage: (String, Boolean) -> Unit = { _, _ -> },
    onSystemBack: () -> Unit = onBack,
    onEditTaskAsync: ((
        task: TaskItem,
        title: String,
        description: String?,
        instructions: String?,
        category: String,
        tags: List<String>,
        priority: TaskPriority,
        assignees: List<TeamMember>,
        startDate: String,
        startTime: String,
        dueDate: String,
        dueTime: String,
        estimatedHours: Double,
        maxPointsOverride: Double?,
        existingDescriptionImageUrls: List<String>,
        pendingDescriptionImageUris: List<Uri>,
        pendingReferenceFiles: List<PreparedAttachment>,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null,
    onSubmitWorkAsync: ((
        task: TaskItem,
        nextRev: Long,
        workCompleted: String,
        progress: Long,
        explanation: String?,
        challenges: String?,
        blockers: String?,
        nextAction: String?,
        hoursSpent: Double,
        attachments: List<PreparedAttachment>,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null,
    onReviewSubmissionAsync: ((
        task: TaskItem,
        submission: TaskSubmission,
        decision: SubmissionReviewStatus,
        feedback: String,
        manualAdjustedPoints: Double?,
        adjustmentReason: String?,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null,
    onSaveSubmissionObtainedMarks: (
        task: TaskItem,
        submission: TaskSubmission,
        obtainedMarks: Double,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit = { _, _, _, cb -> cb(Result.success(Unit)) }
) {
    BackHandler { onSystemBack() }

    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var editSubmitting by remember { mutableStateOf(false) }
    var editDialogError by remember { mutableStateOf<String?>(null) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var submitWorkSubmitting by remember { mutableStateOf(false) }
    var submitWorkDialogError by remember { mutableStateOf<String?>(null) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reviewingSubmission by remember { mutableStateOf<TaskSubmission?>(null) }
    var reviewSubmitting by remember { mutableStateOf(false) }
    var reviewDialogError by remember { mutableStateOf<String?>(null) }
    var adjustingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var commentDraft by rememberSaveable { mutableStateOf("") }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var referenceDocError by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var previewFile by remember { mutableStateOf<PreviewableFile?>(null) }
    var showAllProofsDialog by rememberSaveable { mutableStateOf(false) }

    var showVoiceMemoDialog by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var voiceTimerSeconds by remember { mutableIntStateOf(0) }
    var recordedAudioFile by remember { mutableStateOf<File?>(null) }
    var activeMediaRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var playingAttachmentId by remember { mutableStateOf<String?>(null) }
    var activeMediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeMediaPlayer?.stop() }
            runCatching { activeMediaPlayer?.release() }
            activeMediaPlayer = null
            playingAttachmentId = null
            runCatching { activeMediaRecorder?.stop() }
            runCatching { activeMediaRecorder?.release() }
            activeMediaRecorder = null
        }
    }

    val currentSuccessTask = (detailState as? UiState.Success)?.data?.task
    val latestTask by rememberUpdatedState(currentSuccessTask)

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        val targetTask = latestTask
        if (uris.isNotEmpty() && targetTask != null) {
            var firstErr: String? = null
            for (uri in uris) {
                AttachmentHelper.prepareFromUri(context, uri)
                    .onSuccess { onUploadAttachment(targetTask, it, false) }
                    .onFailure { if (firstErr == null) firstErr = it.localizedMessage }
            }
            attachmentError = firstErr
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val targetTask = latestTask
        if (uris.isNotEmpty() && targetTask != null) {
            var firstErr: String? = null
            for (uri in uris) {
                AttachmentHelper.prepareFromUri(context, uri)
                    .onSuccess { onUploadAttachment(targetTask, it, false) }
                    .onFailure { if (firstErr == null) firstErr = it.localizedMessage }
            }
            attachmentError = firstErr
        }
    }

    val refDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val targetTask = latestTask
        if (uris.isNotEmpty() && targetTask != null) {
            var firstErr: String? = null
            for (uri in uris) {
                AttachmentHelper.prepareFromUri(context, uri)
                    .onSuccess { onUploadAttachment(targetTask, it, true) }
                    .onFailure { if (firstErr == null) firstErr = it.localizedMessage }
            }
            referenceDocError = firstErr
        }
    }

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val takeDescriptionPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUriString?.let { Uri.parse(it) }
        pendingCameraUriString = null
        val targetTask = latestTask
        if (success && captured != null && targetTask != null) {
            cameraError = null
            onAttachDescriptionImage(targetTask, captured)
        }
    }
    val launchDescriptionCamera = {
        FirebaseStorageHelper.createCameraTempImageUri(context)
            .onSuccess { uri ->
                pendingCameraUriString = uri.toString()
                cameraError = null
                takeDescriptionPhotoLauncher.launch(uri)
            }
            .onFailure { err ->
                val msg = err.localizedMessage ?: "Unable to launch device camera."
                cameraError = msg
                onShowMessage(msg, true)
            }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchDescriptionCamera()
        } else {
            val msg = "Camera permission is required to attach photos to task descriptions."
            cameraError = msg
            onShowMessage(msg, true)
        }
    }

    val voicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showVoiceMemoDialog = true
        } else {
            onShowMessage("Microphone permission is required to record voice memos.", true)
        }
    }

    Scaffold(
        containerColor = SoftBackground,
        topBar = {
            Column(modifier = Modifier.background(PureWhite)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PureWhite,
                        titleContentColor = PrimaryBlack,
                        navigationIconContentColor = PrimaryBlack
                    ),
                    title = { Text("Task Details", fontWeight = FontWeight.Bold, color = PrimaryBlack) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("task_detail_back")) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
                HorizontalDivider(color = SoftBorder)
            }
        }
    ) { innerPadding ->
        when (detailState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
                    LoadingSkeletonList()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
                    ErrorStateCard(message = detailState.message)
                }
            }
            is UiState.Success -> {
                val bundle = detailState.data
                val task = bundle.task
                if (task == null) {
                    Box(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
                        TeamFlowEmptyState(
                            title = "Task Not Found",
                            subtitle = "This task may have been removed or reassigned.",
                            actionLabel = "Go Back",
                            onAction = onBack
                        )
                    }
                    return@Scaffold
                }

                var progressSlider by remember(task.id, task.progressPercent) {
                    mutableFloatStateOf(task.progressPercent.toFloat())
                }
                val myStoredAssignment = remember(taskAssignments, task.id, currentUserId) {
                    taskAssignments.firstOrNull {
                        it.taskId == task.id &&
                            it.memberUid == currentUserId &&
                            it.parsedAssignmentStatus != AssignmentStatus.REMOVED
                    }
                }
                val accessWindowLocked = remember(task, myStoredAssignment, isAdmin) {
                    IstTime.isTaskAccessWindowLockedForMember(
                        task = task,
                        assignment = myStoredAssignment,
                        isPrivileged = isAdmin
                    )
                }
                val effectivePriority = remember(task) {
                    PointsCalculator.effectiveTaskPriority(task)
                }
                val latestOnMarkTaskSeen by rememberUpdatedState(onMarkTaskSeen)
                LaunchedEffect(
                    task.id,
                    currentUserId,
                    isAdmin,
                    accessWindowLocked,
                    myStoredAssignment?.seen,
                    myStoredAssignment?.effectiveSeenAtMillis
                ) {
                    if (!isAdmin &&
                        !accessWindowLocked &&
                        currentUserId in task.assigneeUids &&
                        myStoredAssignment?.seen != true &&
                        (myStoredAssignment?.effectiveSeenAtMillis ?: 0L) <= 0L
                    ) {
                        latestOnMarkTaskSeen(task)
                    }
                }
                val detailSeenSummary = remember(
                    task.id,
                    taskAssignments,
                    members,
                    bundle.submissions,
                    bundle.attachments
                ) {
                    PointsCalculator.summarizeTaskSeen(
                        task = task,
                        storedAssignments = taskAssignments,
                        members = members,
                        submissions = bundle.submissions,
                        attachments = bundle.attachments
                    )
                }
                val canEditDescriptionImages = isAdmin || (
                    !accessWindowLocked &&
                        currentUserId in task.assigneeUids &&
                        task.parsedStatus != TaskStatus.APPROVED &&
                        task.parsedStatus != TaskStatus.CANCELLED
                    )
                val referenceDocs = remember(bundle.attachments) {
                    bundle.attachments.filter { it.isReferenceDoc }
                }
                val proofAttachments = remember(bundle.attachments) {
                    bundle.attachments.filter { !it.isReferenceDoc }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SoftBackground)
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header Specs Card
                    item {
                        Card(
                            shape = TeamFlowCardShape,
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SoftBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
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
                                    Text(
                                        task.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaskStatusBadge(task.parsedStatus)
                                    TaskPriorityBadge(effectivePriority)
                                    if (accessWindowLocked) AccessWindowLockedBadge()
                                    if (isAdmin && detailSeenSummary.totalAssignees > 0) {
                                        TaskSeenSummaryBadge(
                                            summary = detailSeenSummary,
                                            modifier = Modifier.testTag("task_detail_seen_summary_badge")
                                        )
                                    } else if (!isAdmin && currentUserId in task.assigneeUids) {
                                        val mySeenStatus = myStoredAssignment?.effectiveSeenStatus
                                            ?: TaskSeenStatus.SEEN
                                        TaskSeenStatusBadge(
                                            status = mySeenStatus,
                                            modifier = Modifier.testTag("task_detail_member_seen_badge")
                                        )
                                    }
                                    if (IstTime.isTaskOverdue(task)) OverdueBadge()
                                }

                                if (!task.description.isNullOrBlank()) {
                                    Text(task.description, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                                }
                                if (task.descriptionImageUrls.isNotEmpty() || canEditDescriptionImages) {
                                    Surface(
                                        color = SoftBackground,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, SoftBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("task_detail_description_photos_section")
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
                                                Text(
                                                    text = "Description Photos (${task.descriptionImageUrls.size}/${FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryBlack
                                                )
                                                if (canEditDescriptionImages &&
                                                    task.descriptionImageUrls.size < FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES
                                                ) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            if (FirebaseStorageHelper.hasCameraPermission(context)) {
                                                                launchDescriptionCamera()
                                                            } else {
                                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                            }
                                                        },
                                                        enabled = !isBusy,
                                                        shape = TeamFlowButtonShape,
                                                        border = BorderStroke(1.dp, SoftBorder),
                                                        colors = ButtonDefaults.outlinedButtonColors(
                                                            containerColor = PureWhite,
                                                            contentColor = PrimaryBlack
                                                        ),
                                                        modifier = Modifier.testTag("task_detail_camera_button")
                                                    ) {
                                                        if (isBusy) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(14.dp),
                                                                strokeWidth = 2.dp,
                                                                color = PrimaryBlack
                                                            )
                                                        } else {
                                                            Icon(
                                                                Icons.Outlined.PhotoCamera,
                                                                contentDescription = "Attach camera photo",
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Take Photo")
                                                    }
                                                }
                                            }
                                            cameraError?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                                            }
                                            if (task.descriptionImageUrls.isEmpty()) {
                                                Text(
                                                    text = "No description photos attached yet. Capture an image with the camera to attach visual context.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SecondaryText
                                                )
                                            } else {
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("task_detail_description_photos")
                                                ) {
                                                    itemsIndexed(task.descriptionImageUrls) { idx, imageUrl ->
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            border = BorderStroke(1.dp, SoftBorder),
                                                            color = PureWhite,
                                                            modifier = Modifier
                                                                .size(116.dp)
                                                                .clickable { previewImageUrl = imageUrl }
                                                                .testTag("task_description_image_$idx")
                                                        ) {
                                                            Box(modifier = Modifier.fillMaxSize()) {
                                                                AsyncImage(
                                                                    model = imageUrl,
                                                                    contentDescription = "Task description photo ${idx + 1}",
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                                if (canEditDescriptionImages) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .align(Alignment.TopEnd)
                                                                            .padding(5.dp)
                                                                            .size(24.dp)
                                                                            .clip(CircleShape)
                                                                            .background(PrimaryBlack.copy(alpha = 0.78f))
                                                                            .clickable {
                                                                                onRemoveDescriptionImage(task, imageUrl)
                                                                            },
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Icon(
                                                                            Icons.Outlined.Close,
                                                                            contentDescription = "Remove description photo",
                                                                            tint = PureWhite,
                                                                            modifier = Modifier.size(14.dp)
                                                                        )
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
                                if (!task.instructions.isNullOrBlank()) {
                                    Surface(
                                        color = SoftLavender.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                "Instructions",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = SoftLavenderText
                                            )
                                            Text(task.instructions, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (task.assigneeNames.isNotEmpty()) {
                                        OverlappingAvatarGroup(names = task.assigneeNames, maxVisible = 4, avatarSize = 26.dp)
                                    }
                                    Text(
                                        "Assignees: ${task.assigneeNames.joinToString()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryBlack
                                    )
                                }
                                Text(
                                    "Timeline: ${task.startDate} → ${task.dueDate} at ${task.dueTime} IST • Est ${task.estimatedHours}h • Logged ${task.loggedHours}h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                                val effectiveMax = PointsCalculator.effectiveMaxPoints(task)
                                Text(
                                    "Max Available Points: ${PointsCalculator.formatPoints(effectiveMax)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentPurple
                                )

                                task.latestFeedback?.let { fb ->
                                    Surface(
                                        color = if (task.parsedStatus == TaskStatus.REJECTED) SoftRedContainer else SoftLimeContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                "Admin Feedback",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (task.parsedStatus == TaskStatus.REJECTED) SoftRedText else LimeGreenText
                                            )
                                            Text(fb, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                                        }
                                    }
                                }

                                task.blockerReason?.let { blk ->
                                    if (task.parsedStatus == TaskStatus.BLOCKED) {
                                        Surface(
                                            color = SoftRedContainer,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                "Blocker Reason: $blk",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SoftRedText,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Independent Per-Member Assignments, Seen Receipt Tracking & Points Breakdown
                    val effectiveAssignments = PointsCalculator.buildEffectiveAssignmentsForTask(
                        task = task,
                        storedAssignments = taskAssignments,
                        members = members,
                        submissions = bundle.submissions,
                        attachments = bundle.attachments
                    ).let { list ->
                        if (isAdmin) list else list.filter { it.memberUid == currentUserId }
                    }
                    if (effectiveAssignments.isNotEmpty()) {
                        item {
                            Card(
                                shape = TeamFlowCardShape,
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(1.dp, SoftBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier
                                    .widthIn(max = 820.dp)
                                    .fillMaxWidth()
                                    .testTag("task_detail_member_seen_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionHeader(
                                        title = if (isAdmin) "Member Seen & Assignment Status (${effectiveAssignments.size})" else "My Seen, Points & Assignment Status",
                                        subtitle = if (isAdmin) {
                                            "Viewed: ${detailSeenSummary.viewedOrSubmittedCount}/${detailSeenSummary.totalAssignees} • Seen: ${detailSeenSummary.seenCount} • Submitted: ${detailSeenSummary.submittedCount} • Not Seen: ${detailSeenSummary.notSeenCount}"
                                        } else {
                                            "Auto-points based on first valid submission time"
                                        }
                                    )
                                    effectiveAssignments.forEach { assignment ->
                                        val seenStatus = assignment.effectiveSeenStatus
                                        val seenTimeMillis = assignment.effectiveSeenAtMillis
                                        val seenCaption = when {
                                            seenTimeMillis > 0L ->
                                                "Viewed ${IstTime.formatMillisIst(seenTimeMillis)}"
                                            seenStatus == TaskSeenStatus.SUBMITTED ->
                                                "Submitted (viewed time unavailable)"
                                            else -> "Not viewed yet"
                                        }
                                        Surface(
                                            color = SoftBackground,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, SoftBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("member_seen_row_${assignment.memberUid}")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    MemberAvatarBadge(name = assignment.memberName, size = 34.dp)
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            assignment.memberName,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = PrimaryBlack
                                                        )
                                                        Text(
                                                            "${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • ${assignment.approvalStatus}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = SecondaryText
                                                        )
                                                        Text(
                                                            seenCaption,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (seenTimeMillis > 0L) SoftBlueText else SecondaryText,
                                                            modifier = Modifier.testTag("member_seen_time_${assignment.memberUid}")
                                                        )
                                                    }
                                                    TaskSeenStatusBadge(
                                                        status = seenStatus,
                                                        modifier = Modifier.testTag("member_seen_badge_${assignment.memberUid}")
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val obtainedMarks = PointsCalculator.effectiveObtainedMarks(assignment)
                                                    val marksLabel = PointsCalculator.formatObtainedOverTotal(obtainedMarks, PointsCalculator.effectiveMaxPoints(task))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            "Marks: $marksLabel",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = PrimaryBlack
                                                        )
                                                        Text(
                                                            "Auto ${PointsCalculator.formatPoints(assignment.autoPoints)} • Final ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = AccentBlue
                                                        )
                                                    }
                                                    val latestPendingSub = bundle.submissions
                                                        .filter { it.memberUid == assignment.memberUid && it.parsedReviewStatus == SubmissionReviewStatus.PENDING }
                                                        .maxByOrNull { it.revisionNumber }
                                                    if (isAdmin && assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                                                        OutlinedButton(
                                                            onClick = { adjustingAssignment = assignment },
                                                            shape = TeamFlowButtonShape,
                                                            border = BorderStroke(1.dp, SoftBorder),
                                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack)
                                                        ) {
                                                            Text("Adjust Pts")
                                                        }
                                                    } else if (isAdmin && latestPendingSub != null) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                reviewDialogError = null
                                                                reviewingSubmission = latestPendingSub
                                                            },
                                                            shape = TeamFlowButtonShape,
                                                            border = BorderStroke(1.dp, SoftBorder),
                                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack)
                                                        ) {
                                                            Text("Grade / Marks")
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

                    // Action Controls Card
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
                                if (isAdmin) {
                                    Text("Admin Actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showEditDialog = true },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                        OutlinedButton(
                                            onClick = { onArchiveTask(task, !task.archived) },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (task.archived) "Restore" else "Archive")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (task.parsedStatus != TaskStatus.CANCELLED && task.parsedStatus != TaskStatus.APPROVED) {
                                            OutlinedButton(
                                                onClick = { showCancelDialog = true },
                                                shape = TeamFlowButtonShape,
                                                border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.4f)),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Cancel, contentDescription = null, tint = SoftRedText, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Cancel Task", color = SoftRedText)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { showDeleteConfirm = true },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.4f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = SoftRedText, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Delete", color = SoftRedText)
                                        }
                                    }
                                } else if (accessWindowLocked) {
                                    Surface(
                                        color = SoftRedContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("task_access_window_locked_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Outlined.Lock,
                                                contentDescription = "Access window expired",
                                                tint = SoftRedText
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    "Access Window Expired",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SoftRedText
                                                )
                                                Text(
                                                    "This task was not opened within the ${task.estimatedHours}h access window. Contact your Admin to reopen or extend the window.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SoftRedText
                                                )
                                            }
                                        }
                                    }
                                } else if (task.parsedStatus != TaskStatus.APPROVED && task.parsedStatus != TaskStatus.CANCELLED) {
                                    Text("Member Progress Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                    Text(
                                        "Completion Progress: ${progressSlider.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SecondaryText
                                    )
                                    Slider(
                                        value = progressSlider,
                                        onValueChange = { progressSlider = it },
                                        valueRange = 0f..100f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = PrimaryBlack,
                                            activeTrackColor = PrimaryBlack,
                                            inactiveTrackColor = SoftBorder
                                        )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onMemberProgressUpdate(
                                                    task,
                                                    TaskStatus.IN_PROGRESS,
                                                    progressSlider.toLong(),
                                                    task.loggedHours,
                                                    null
                                                )
                                            },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Progress")
                                        }
                                        OutlinedButton(
                                            onClick = { showBlockDialog = true },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.4f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Block, contentDescription = null, tint = SoftRedText, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Flag Blocked", color = SoftRedText)
                                        }
                                    }
                                    Button(
                                        onClick = { showSubmitDialog = true },
                                        shape = TeamFlowButtonShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("open_submit_work_button")
                                    ) {
                                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (task.parsedStatus == TaskStatus.REJECTED) "Resubmit Work"
                                            else "Submit Completed Work"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (referenceDocs.isNotEmpty() || isAdmin) {
                        item {
                            Card(
                                shape = TeamFlowCardShape,
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(1.dp, SoftBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier
                                    .widthIn(max = 820.dp)
                                    .fillMaxWidth()
                                    .testTag("task_detail_reference_docs_section")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionHeader(
                                        title = "Reference Documents (${referenceDocs.size})",
                                        subtitle = "Admin study materials & briefs • ${AttachmentHelper.SUPPORTED_FORMAT_LABEL}",
                                        actionLabel = if (isAdmin) "Add Files" else null,
                                        onAction = if (isAdmin) {
                                            { refDocPicker.launch(AttachmentHelper.SUPPORTED_OPEN_DOCUMENT_MIME_TYPES) }
                                        } else null
                                    )
                                    referenceDocError?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                                    }
                                    if (referenceDocs.isEmpty()) {
                                        Text(
                                            "No reference documents uploaded yet. Tap Add Files to attach briefs, slides, sheets, or PDFs.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    } else {
                                        referenceDocs.forEach { att ->
                                            Surface(
                                                color = SoftBackground,
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, SoftBorder),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Outlined.Description, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(8.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                att.fileName,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = PrimaryBlack,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                "${att.uploaderName} • ${AttachmentHelper.formatSize(att.sizeBytes)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = SecondaryText
                                                            )
                                                        }
                                                        if (isAdmin) {
                                                            IconButton(onClick = { onDeleteAttachment(task.teamId, task.id, att.id) }) {
                                                                Icon(Icons.Outlined.Delete, contentDescription = "Delete reference document", tint = SoftRedText)
                                                            }
                                                        }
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
                                                            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Preview", maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                                                                    .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to open file", true) }
                                                            },
                                                            shape = TeamFlowButtonShape,
                                                            border = BorderStroke(1.dp, SoftBorder),
                                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Open", maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                AttachmentHelper.openOrShareAttachment(context, att, shareOnly = true)
                                                                    .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to share file", true) }
                                                            },
                                                            shape = TeamFlowButtonShape,
                                                            border = BorderStroke(1.dp, SoftBorder),
                                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Share", maxLines = 1)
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

                    // Proof & Supporting Attachments Section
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
                                SectionHeader(
                                    title = "Proofs & Attachments (${proofAttachments.size})",
                                    subtitle = AttachmentHelper.SUPPORTED_FORMAT_LABEL
                                )
                                Button(
                                    onClick = { showAllProofsDialog = true },
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryBlack,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("view_all_proofs_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.GridView,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("View All Proofs (${proofAttachments.size})")
                                }
                                if (!accessWindowLocked) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                imagePicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                )
                                            },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Photos", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                docPicker.launch(AttachmentHelper.SUPPORTED_OPEN_DOCUMENT_MIME_TYPES)
                                            },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Files", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                                    showVoiceMemoDialog = true
                                                } else {
                                                    voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Voice", maxLines = 1)
                                        }
                                    }
                                } else {
                                    Text(
                                        "Proof uploads are locked because your task access window expired.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SoftRedText
                                    )
                                }
                                attachmentError?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                                }
                                proofAttachments.forEach { att ->
                                    val bitmap = remember(att.previewBase64) {
                                        AttachmentHelper.decodeBase64Bitmap(att.previewBase64)
                                    }
                                    val isVoiceMemo = att.fileName.startsWith("voice_memo_") || att.mimeType.contains("audio")
                                    Surface(
                                        color = SoftBackground,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, SoftBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                 modifier = Modifier.fillMaxWidth(),
                                                 horizontalArrangement = Arrangement.SpaceBetween,
                                                 verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(att.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
                                                    Text(
                                                        "${att.uploaderName} • ${if (isVoiceMemo) "Voice Memo" else AttachmentHelper.formatSize(att.sizeBytes)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SecondaryText
                                                    )
                                                }
                                                if (isAdmin || att.uploaderUid == currentUserId) {
                                                    IconButton(onClick = { onDeleteAttachment(task.teamId, task.id, att.id) }) {
                                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete attachment", tint = SoftRedText)
                                                    }
                                                }
                                            }
                                            if (isVoiceMemo) {
                                                val isPlaying = playingAttachmentId == att.id
                                                OutlinedButton(
                                                    onClick = {
                                                        if (isPlaying) {
                                                            runCatching { activeMediaPlayer?.stop() }
                                                            runCatching { activeMediaPlayer?.release() }
                                                            activeMediaPlayer = null
                                                            playingAttachmentId = null
                                                        } else {
                                                            val audioUrl = att.previewBase64?.takeIf {
                                                                it.startsWith("https://", ignoreCase = true) ||
                                                                    it.startsWith("http://", ignoreCase = true)
                                                            }
                                                            if (audioUrl != null) {
                                                                runCatching { activeMediaPlayer?.stop() }
                                                                runCatching { activeMediaPlayer?.release() }
                                                                activeMediaPlayer = null
                                                                playingAttachmentId = null
                                                                try {
                                                                    val player = android.media.MediaPlayer().apply {
                                                                        setAudioAttributes(
                                                                            android.media.AudioAttributes.Builder()
                                                                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                                                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                                                                .build()
                                                                        )
                                                                        setDataSource(audioUrl)
                                                                        setOnPreparedListener { mp ->
                                                                            if (activeMediaPlayer === mp) {
                                                                                runCatching { mp.start() }
                                                                            }
                                                                        }
                                                                        setOnCompletionListener { mp ->
                                                                            if (activeMediaPlayer === mp) {
                                                                                playingAttachmentId = null
                                                                                activeMediaPlayer = null
                                                                            }
                                                                            runCatching { mp.release() }
                                                                        }
                                                                        setOnErrorListener { mp, _, _ ->
                                                                            if (activeMediaPlayer === mp) {
                                                                                playingAttachmentId = null
                                                                                activeMediaPlayer = null
                                                                                onShowMessage("Unable to play voice memo.", true)
                                                                            }
                                                                            runCatching { mp.release() }
                                                                            true
                                                                        }
                                                                        prepareAsync()
                                                                    }
                                                                    activeMediaPlayer = player
                                                                    playingAttachmentId = att.id
                                                                } catch (e: Exception) {
                                                                    activeMediaPlayer = null
                                                                    playingAttachmentId = null
                                                                    onShowMessage("Unable to play voice memo: ${e.localizedMessage}", true)
                                                                }
                                                            } else {
                                                                onShowMessage("Voice memo file is being prepared.", false)
                                                            }
                                                        }
                                                    },
                                                    shape = TeamFlowButtonShape,
                                                    border = BorderStroke(1.dp, SoftBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (isPlaying) "Stop Voice Memo" else "Play Voice Memo")
                                                }
                                            }
                                            bitmap?.let { bmp ->
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = att.fileName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(160.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (!isVoiceMemo) {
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
                                                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Preview", maxLines = 1)
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                                                            .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to open file", true) }
                                                    },
                                                    shape = TeamFlowButtonShape,
                                                    border = BorderStroke(1.dp, SoftBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Open", maxLines = 1)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        AttachmentHelper.openOrShareAttachment(context, att, shareOnly = true)
                                                            .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to share file", true) }
                                                    },
                                                    shape = TeamFlowButtonShape,
                                                    border = BorderStroke(1.dp, SoftBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = PrimaryBlack),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Share", maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Submissions Revision History
                    item {
                        SectionHeader(
                            title = "Submission Revisions (${bundle.submissions.size})",
                            subtitle = "Immutable revision history",
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                    if (bundle.submissions.isEmpty()) {
                        item {
                            Text(
                                "No submissions yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    } else {
                        items(bundle.submissions, key = { it.id }) { sub ->
                            Card(
                                shape = TeamFlowCardShape,
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(1.dp, SoftBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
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
                                            "Revision #${sub.revisionNumber} • ${sub.memberName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlack
                                        )
                                        ReviewStatusBadge(sub.parsedReviewStatus)
                                    }
                                    Text(sub.workCompleted, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)
                                    Text(
                                        "Progress ${sub.progressPercent}% • ${sub.hoursSpent}h • ${IstTime.formatTimestamp(sub.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText
                                    )
                                    val matchingAssign = effectiveAssignments.firstOrNull { it.memberUid == sub.memberUid }
                                    val subObtained = PointsCalculator.effectiveObtainedMarks(sub, matchingAssign)
                                    val taskTotalPts = PointsCalculator.effectiveMaxPoints(task)
                                    if (subObtained != null || sub.parsedReviewStatus == SubmissionReviewStatus.APPROVED) {
                                        Text(
                                            "Marks: ${PointsCalculator.formatObtainedOverTotal(subObtained, taskTotalPts)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ForestGreen
                                        )
                                    }
                                    sub.reviewFeedback?.let { fb ->
                                        Text("Feedback: $fb", style = MaterialTheme.typography.bodySmall, color = AccentBlue)
                                    }
                                    if (isAdmin && sub.parsedReviewStatus == SubmissionReviewStatus.PENDING) {
                                        Button(
                                            onClick = {
                                                reviewDialogError = null
                                                reviewingSubmission = sub
                                            },
                                            shape = TeamFlowButtonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = LimeGreen, contentColor = LimeGreenText),
                                            modifier = Modifier.testTag("review_sub_button_${sub.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Grade / Approve / Reject", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Comments Thread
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
                                SectionHeader(title = "Task Comments (${bundle.comments.size})")
                                bundle.comments.forEach { comment ->
                                    Surface(
                                        color = SoftBackground,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, SoftBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            MemberAvatarBadge(name = comment.authorName, size = 30.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        "${comment.authorName} (${comment.authorRole})",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PrimaryBlack
                                                    )
                                                    Text(
                                                        IstTime.formatTimestamp(comment.createdAt),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SecondaryText
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(comment.body, style = MaterialTheme.typography.bodySmall, color = PrimaryBlack)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = commentDraft,
                                        onValueChange = { commentDraft = it },
                                        placeholder = { Text("Write an update or reply...", color = SecondaryText) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = SoftBackground,
                                            unfocusedContainerColor = SoftBackground,
                                            focusedBorderColor = PrimaryBlack,
                                            unfocusedBorderColor = SoftBorder
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (commentDraft.isNotBlank()) {
                                                onAddComment(task, commentDraft.trim())
                                                commentDraft = ""
                                            }
                                        },
                                        enabled = commentDraft.isNotBlank()
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.Send,
                                            contentDescription = "Send comment",
                                            tint = if (commentDraft.isNotBlank()) PrimaryBlack else SecondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Dialogs
                if (showEditDialog) {
                    TaskEditorDialog(
                        initialTask = task,
                        members = members,
                        isSubmitting = editSubmitting,
                        externalError = editDialogError,
                        onDismiss = {
                            if (!editSubmitting) {
                                editDialogError = null
                                showEditDialog = false
                            }
                        },
                        onSaveWithStartTime = { title, desc, inst, cat, tags, prio, assignees, start, startTimeStr, due, time, est, existingImgs, pendingImgUris, pendingRefs, maxPtsOverride ->
                            if (onEditTaskAsync != null) {
                                editSubmitting = true
                                editDialogError = null
                                onEditTaskAsync(
                                    task,
                                    title,
                                    desc,
                                    inst,
                                    cat,
                                    tags,
                                    prio,
                                    assignees,
                                    start,
                                    startTimeStr,
                                    due,
                                    time,
                                    est,
                                    maxPtsOverride,
                                    existingImgs,
                                    pendingImgUris,
                                    pendingRefs
                                ) { res ->
                                    editSubmitting = false
                                    res.onSuccess {
                                        editDialogError = null
                                        showEditDialog = false
                                    }.onFailure { err ->
                                        editDialogError = err.localizedMessage ?: "Failed to update task."
                                    }
                                }
                            } else {
                                onEditTask(
                                    task,
                                    title,
                                    desc,
                                    inst,
                                    cat,
                                    tags,
                                    prio,
                                    assignees,
                                    start,
                                    due,
                                    time,
                                    est,
                                    existingImgs,
                                    pendingImgUris,
                                    pendingRefs
                                )
                                showEditDialog = false
                            }
                        }
                    )
                }

                previewImageUrl?.let { fullUrl ->
                    val currentIndex = task.descriptionImageUrls.indexOf(fullUrl)
                    Dialog(
                        onDismissRequest = { previewImageUrl = null },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(PrimaryBlack.copy(alpha = 0.94f))
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (currentIndex >= 0) {
                                        "Description Photo ${currentIndex + 1} of ${task.descriptionImageUrls.size}"
                                    } else {
                                        "Description Photo"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canEditDescriptionImages) {
                                        IconButton(
                                            onClick = {
                                                onRemoveDescriptionImage(task, fullUrl)
                                                previewImageUrl = null
                                            }
                                        ) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = "Delete photo",
                                                tint = PureWhite
                                            )
                                        }
                                    }
                                    IconButton(onClick = { previewImageUrl = null }) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Close photo preview",
                                            tint = PureWhite
                                        )
                                    }
                                }
                            }
                            AsyncImage(
                                model = fullUrl,
                                contentDescription = "Full size task description photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 56.dp)
                                    .align(Alignment.Center)
                            )
                        }
                    }
                }

                if (showSubmitDialog) {
                    val nextRev = (bundle.submissions.maxOfOrNull { it.revisionNumber } ?: 0L) + 1L
                    SubmitWorkDialog(
                        task = task,
                        nextRevisionNumber = nextRev,
                        isSubmitting = submitWorkSubmitting,
                        externalError = submitWorkDialogError,
                        onDismiss = {
                            if (!submitWorkSubmitting) {
                                submitWorkDialogError = null
                                showSubmitDialog = false
                            }
                        },
                        onSubmit = { work, pct, exp, chal, blk, next, hrs, atts ->
                            if (onSubmitWorkAsync != null) {
                                submitWorkSubmitting = true
                                submitWorkDialogError = null
                                onSubmitWorkAsync(task, nextRev, work, pct, exp, chal, blk, next, hrs, atts) { res ->
                                    submitWorkSubmitting = false
                                    res.onSuccess {
                                        submitWorkDialogError = null
                                        showSubmitDialog = false
                                    }.onFailure { err ->
                                        submitWorkDialogError = err.localizedMessage ?: "Failed to submit work."
                                    }
                                }
                            } else {
                                onSubmitWork(task, nextRev, work, pct, exp, chal, blk, next, hrs, atts)
                                showSubmitDialog = false
                            }
                        }
                    )
                }

                if (showAllProofsDialog) {
                    ViewAllProofsDialog(
                        taskTitle = task.title,
                        attachments = bundle.attachments,
                        submissions = bundle.submissions,
                        currentUserId = currentUserId,
                        isAdmin = isAdmin,
                        onDismiss = { showAllProofsDialog = false },
                        onPreview = { target -> previewFile = target },
                        onDeleteAttachment = { attId -> onDeleteAttachment(task.teamId, task.id, attId) },
                        onShowMessage = onShowMessage
                    )
                }

                previewFile?.let { targetFile ->
                    AttachmentPreviewDialog(
                        file = targetFile,
                        onDismiss = { previewFile = null },
                        onShowMessage = onShowMessage
                    )
                }

                reviewingSubmission?.let { sub ->
                    val estAutoPts = remember(task.id, sub.id) {
                        val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
                        val deadlineAt = PointsCalculator.effectiveDeadlineAtMillis(task)
                        val subMillis = if (sub.submittedAtMillis > 0L) sub.submittedAtMillis
                        else sub.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        PointsCalculator.calculateAutoEarnedPoints(assignedAt, deadlineAt, subMillis)
                    }
                    val totalTaskPts = PointsCalculator.effectiveMaxPoints(task)
                    ReviewSubmissionDialog(
                        taskTitle = task.title,
                        submission = sub,
                        estimatedAutoPoints = estAutoPts,
                        maxPoints = totalTaskPts,
                        isSubmitting = reviewSubmitting,
                        externalError = reviewDialogError,
                        onSaveObtainedMarks = { marks ->
                            reviewSubmitting = true
                            reviewDialogError = null
                            onSaveSubmissionObtainedMarks(task, sub, marks) { res ->
                                reviewSubmitting = false
                                res.onSuccess {
                                    reviewDialogError = null
                                    reviewingSubmission = null
                                }.onFailure { err ->
                                    reviewDialogError = err.localizedMessage ?: "Failed to save obtained marks."
                                }
                            }
                        },
                        onDismiss = {
                            if (!reviewSubmitting) {
                                reviewDialogError = null
                                reviewingSubmission = null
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
                                        reviewingSubmission = null
                                    }.onFailure { err ->
                                        reviewDialogError = err.localizedMessage ?: "Failed to review submission."
                                    }
                                }
                            } else {
                                onReviewSubmission(task, sub, decision, fb, manualPts, reason)
                                reviewingSubmission = null
                            }
                        }
                    )
                }

                adjustingAssignment?.let { assignment ->
                    ManualPointsAdjustmentDialog(
                        taskTitle = task.title,
                        assignment = assignment,
                        maxPoints = PointsCalculator.effectiveMaxPoints(task),
                        existingAdjustments = pointAdjustments,
                        onDismiss = { adjustingAssignment = null },
                        onSave = { pts, reason ->
                            onAdjustMemberPoints(task, assignment, pts, reason)
                            adjustingAssignment = null
                        }
                    )
                }

                if (showBlockDialog) {
                    ReasonInputDialog(
                        title = "Flag Task as Blocked",
                        label = "Blocker Reason *",
                        confirmText = "Notify Admin",
                        onDismiss = { showBlockDialog = false },
                        onConfirm = { reason ->
                            onMemberProgressUpdate(task, TaskStatus.BLOCKED, task.progressPercent, task.loggedHours, reason)
                            showBlockDialog = false
                        }
                    )
                }

                if (showCancelDialog) {
                    ReasonInputDialog(
                        title = "Cancel Task",
                        label = "Cancellation Reason *",
                        confirmText = "Cancel Task",
                        onDismiss = { showCancelDialog = false },
                        onConfirm = { reason ->
                            onCancelTask(task, reason)
                            showCancelDialog = false
                        }
                    )
                }

                if (showDeleteConfirm) {
                    ConfirmationDialog(
                        title = "Delete Task?",
                        message = "Permanently delete \"${task.title}\"? Consider archiving instead to preserve history.",
                        confirmLabel = "Delete",
                        isDestructive = true,
                        onConfirm = {
                            onDeleteTask(task)
                            showDeleteConfirm = false
                            onBack()
                        },
                        onDismiss = { showDeleteConfirm = false }
                    )
                }

                if (showVoiceMemoDialog) {
                    val cancelAndDiscardVoice = {
                        if (isRecordingVoice) {
                            try {
                                activeMediaRecorder?.stop()
                            } catch (_: Exception) {
                            } finally {
                                runCatching { activeMediaRecorder?.release() }
                                activeMediaRecorder = null
                            }
                        }
                        runCatching { recordedAudioFile?.delete() }
                        recordedAudioFile = null
                        isRecordingVoice = false
                        voiceTimerSeconds = 0
                        showVoiceMemoDialog = false
                    }

                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = cancelAndDiscardVoice,
                        title = { Text("Record Voice Memo", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (isRecordingVoice) {
                                    androidx.compose.runtime.LaunchedEffect(Unit) {
                                        voiceTimerSeconds = 0
                                        while (isRecordingVoice) {
                                            kotlinx.coroutines.delay(1000L)
                                            voiceTimerSeconds++
                                        }
                                    }
                                    Text(
                                        "Recording... ${voiceTimerSeconds / 60}:${(voiceTimerSeconds % 60).toString().padStart(2, '0')}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SoftRedText
                                    )
                                    CircularProgressIndicator(color = SoftRedText)
                                } else {
                                    Text(
                                        if (recordedAudioFile != null) "Recording ready! Tap Upload to attach." else "Tap Start Recording to begin voice memo.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SecondaryText
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!isRecordingVoice) {
                                    Button(
                                        onClick = {
                                            runCatching { recordedAudioFile?.delete() }
                                            recordedAudioFile = null
                                            var tempFile: File? = null
                                            var recorder: android.media.MediaRecorder? = null
                                            try {
                                                tempFile = File.createTempFile("voice_memo_", ".3gp", context.cacheDir)
                                                recorder = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                                    android.media.MediaRecorder(context)
                                                } else {
                                                    @Suppress("DEPRECATION")
                                                    android.media.MediaRecorder()
                                                }.apply {
                                                    setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                                                    setOutputFormat(android.media.MediaRecorder.OutputFormat.THREE_GPP)
                                                    setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AMR_NB)
                                                    setOutputFile(tempFile.absolutePath)
                                                    prepare()
                                                    start()
                                                }
                                                activeMediaRecorder = recorder
                                                recordedAudioFile = tempFile
                                                isRecordingVoice = true
                                            } catch (e: Exception) {
                                                runCatching { recorder?.release() }
                                                runCatching { tempFile?.delete() }
                                                activeMediaRecorder = null
                                                recordedAudioFile = null
                                                isRecordingVoice = false
                                                onShowMessage("Failed to start recording: ${e.localizedMessage}", true)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack),
                                        shape = TeamFlowButtonShape
                                    ) {
                                        Text(if (recordedAudioFile != null) "Record Again" else "Start Recording")
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            var stopFailed = false
                                            try {
                                                activeMediaRecorder?.stop()
                                            } catch (_: Exception) {
                                                stopFailed = true
                                            } finally {
                                                runCatching { activeMediaRecorder?.release() }
                                                activeMediaRecorder = null
                                                isRecordingVoice = false
                                            }
                                            val fileSize = recordedAudioFile?.length() ?: 0L
                                            if (stopFailed || fileSize <= 0L) {
                                                runCatching { recordedAudioFile?.delete() }
                                                recordedAudioFile = null
                                                onShowMessage("Recording was too short. Please record for at least 1 second.", true)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SoftRedText),
                                        shape = TeamFlowButtonShape
                                    ) {
                                        Text("Stop Recording")
                                    }
                                }
                                if (recordedAudioFile != null && !isRecordingVoice) {
                                    Button(
                                        onClick = {
                                            recordedAudioFile?.let { file ->
                                                onUploadVoiceMemo(task, Uri.fromFile(file))
                                            }
                                            showVoiceMemoDialog = false
                                            recordedAudioFile = null
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack),
                                        shape = TeamFlowButtonShape
                                    ) {
                                        Text("Upload")
                                    }
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = cancelAndDiscardVoice) {
                                Text("Cancel")
                            }
                        },
                        shape = TeamFlowCardShape
                    )
                }
            }
        }
    }
}
