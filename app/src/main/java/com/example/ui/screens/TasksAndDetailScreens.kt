package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.firebase.UiState
import com.example.data.model.PointAdjustment
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.TeamMember
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.ManualPointsAdjustmentDialog
import com.example.ui.components.OverdueBadge
import com.example.ui.components.ReasonInputDialog
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.ReviewSubmissionDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubmitWorkDialog
import com.example.ui.components.TaskEditorDialog
import com.example.ui.components.TaskPriorityBadge
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerContainer
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.TaskDetailBundle
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.util.PreparedAttachment

@Composable
fun TasksScreen(
    bundle: WorkspaceDataBundle,
    onCreateTaskClick: () -> Unit,
    onOpenTask: (String) -> Unit,
    onQuickStartTask: (TaskItem) -> Unit
) {
    var selectedStatusTab by rememberSaveable { mutableStateOf("ALL") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPriorityFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedMemberFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("DUE_DATE") }

    var priorityMenuExpanded by remember { mutableStateOf(false) }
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
        selectedStatusTab,
        searchQuery,
        selectedPriorityFilter,
        selectedMemberFilter,
        showArchived,
        sortBy
    ) {
        bundle.tasks
            .filter { it.archived == showArchived }
            .filter { selectedStatusTab == "ALL" || it.status == selectedStatusTab }
            .filter { selectedPriorityFilter == null || it.priority == selectedPriorityFilter }
            .filter { selectedMemberFilter == null || selectedMemberFilter in it.assigneeUids }
            .filter {
                val q = searchQuery.trim()
                q.isEmpty() ||
                    it.title.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true) ||
                    it.assigneeNames.any { name -> name.contains(q, ignoreCase = true) }
            }
            .let { list ->
                when (sortBy) {
                    "PRIORITY" -> list.sortedByDescending { it.parsedPriority.sortWeight }
                    "UPDATED" -> list.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    else -> list.sortedBy { it.dueDate.ifBlank { "9999-99-99" } }
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tasks_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = if (bundle.isAdmin) "Team Tasks" else "My Tasks",
                        subtitle = "${filteredTasks.size} shown • IST Deadlines"
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search tasks, categories, assignees...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tasks_search_input")
                    )

                    // Status Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusTabs.forEach { (key, label) ->
                            FilterChip(
                                selected = selectedStatusTab == key,
                                onClick = { selectedStatusTab = key },
                                label = { Text(label) }
                            )
                        }
                    }

                    // Filter & Sort Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box {
                            OutlinedButton(onClick = { priorityMenuExpanded = true }) {
                                Text(selectedPriorityFilter?.let { "Priority: $it" } ?: "Priority: All")
                            }
                            DropdownMenu(
                                expanded = priorityMenuExpanded,
                                onDismissRequest = { priorityMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Priorities") },
                                    onClick = { selectedPriorityFilter = null; priorityMenuExpanded = false }
                                )
                                TaskPriority.entries.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.label) },
                                        onClick = { selectedPriorityFilter = p.name; priorityMenuExpanded = false }
                                    )
                                }
                            }
                        }

                        if (bundle.isAdmin && bundle.members.isNotEmpty()) {
                            Box {
                                val memberLabel = bundle.members.firstOrNull { it.uid == selectedMemberFilter }?.displayName
                                OutlinedButton(onClick = { memberMenuExpanded = true }) {
                                    Text(memberLabel?.let { "Member: $it" } ?: "Member: All")
                                }
                                DropdownMenu(
                                    expanded = memberMenuExpanded,
                                    onDismissRequest = { memberMenuExpanded = false }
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
                            OutlinedButton(onClick = { sortMenuExpanded = true }) {
                                Text(
                                    when (sortBy) {
                                        "PRIORITY" -> "Sort: Priority"
                                        "UPDATED" -> "Sort: Updated"
                                        else -> "Sort: Due Date"
                                    }
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Due Date") },
                                    onClick = { sortBy = "DUE_DATE"; sortMenuExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Priority") },
                                    onClick = { sortBy = "PRIORITY"; sortMenuExpanded = false }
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
                        subtitle = if (bundle.isAdmin) {
                            "Create and assign tasks to your team members to track progress."
                        } else {
                            "No tasks match the current tab or search filters."
                        },
                        actionLabel = if (bundle.isAdmin) "Assign Task" else null,
                        onAction = if (bundle.isAdmin) onCreateTaskClick else null,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    TaskListCard(
                        task = task,
                        isAdmin = bundle.isAdmin,
                        onOpen = { onOpenTask(task.id) },
                        onQuickStart = { onQuickStartTask(task) },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            }
        }

        if (bundle.isAdmin) {
            FloatingActionButton(
                onClick = onCreateTaskClick,
                containerColor = ForestGreen,
                contentColor = PureWhite,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("create_task_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Assign New Task")
            }
        }
    }
}

@Composable
private fun TaskListCard(
    task: TaskItem,
    isAdmin: Boolean,
    onOpen: () -> Unit,
    onQuickStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSlate),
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                TaskPriorityBadge(task.parsedPriority)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskStatusBadge(task.parsedStatus)
                if (IstTime.isTaskOverdue(task)) OverdueBadge()
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = task.category,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!task.description.isNullOrBlank()) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                color = ForestGreen,
                trackColor = BorderSlate
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Assignees: ${task.assigneeNames.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Due ${task.dueDate} at ${task.dueTime} IST • ${task.progressPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isAdmin && task.parsedStatus == TaskStatus.ASSIGNED) {
                    OutlinedButton(
                        onClick = onQuickStart,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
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
        estimatedHours: Double
    ) -> Unit,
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
        attachment: PreparedAttachment?
    ) -> Unit,
    onReviewSubmission: (TaskItem, TaskSubmission, SubmissionReviewStatus, String, Double?, String?) -> Unit,
    onAdjustMemberPoints: (TaskItem, TaskAssignment, Double, String) -> Unit = { _, _, _, _ -> },
    onArchiveTask: (TaskItem, Boolean) -> Unit,
    onCancelTask: (TaskItem, String) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onAddComment: (TaskItem, String) -> Unit,
    onUploadAttachment: (TaskItem, PreparedAttachment) -> Unit,
    onDeleteAttachment: (String, String, String) -> Unit,
    onShowMessage: (String, Boolean) -> Unit = { _, _ -> }
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reviewingSubmission by remember { mutableStateOf<TaskSubmission?>(null) }
    var adjustingAssignment by remember { mutableStateOf<TaskAssignment?>(null) }
    var commentDraft by rememberSaveable { mutableStateOf("") }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Task Details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("task_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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

                val imagePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        AttachmentHelper.prepareFromUri(context, uri)
                            .onSuccess { onUploadAttachment(task, it); attachmentError = null }
                            .onFailure { attachmentError = it.localizedMessage }
                    }
                }

                val docPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        AttachmentHelper.prepareFromUri(context, uri)
                            .onSuccess { onUploadAttachment(task, it); attachmentError = null }
                            .onFailure { attachmentError = it.localizedMessage }
                    }
                }

                var progressSlider by remember(task.id, task.progressPercent) {
                    mutableFloatStateOf(task.progressPercent.toFloat())
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header Specs Card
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
                                    Text(
                                        task.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TaskPriorityBadge(task.parsedPriority)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TaskStatusBadge(task.parsedStatus)
                                    if (IstTime.isTaskOverdue(task)) OverdueBadge()
                                }

                                if (!task.description.isNullOrBlank()) {
                                    Text(task.description, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (!task.instructions.isNullOrBlank()) {
                                    Surface(
                                        color = ForestGreenContainer.copy(alpha = 0.5f),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                "Instructions",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = ForestGreen
                                            )
                                            Text(task.instructions, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }

                                Text(
                                    "Assignees: ${task.assigneeNames.joinToString()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Timeline: ${task.startDate} → ${task.dueDate} at ${task.dueTime} IST • Est ${task.estimatedHours}h • Logged ${task.loggedHours}h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val effectiveMax = PointsCalculator.effectiveMaxPoints(task)
                                Text(
                                    "Max Available Points: ${PointsCalculator.formatPoints(effectiveMax)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreen
                                )

                                task.latestFeedback?.let { fb ->
                                    Surface(
                                        color = if (task.parsedStatus == TaskStatus.REJECTED) DangerContainer else ForestGreenContainer,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                "Admin Feedback",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(fb, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }

                                task.blockerReason?.let { blk ->
                                    if (task.parsedStatus == TaskStatus.BLOCKED) {
                                        Text(
                                            "Blocker Reason: $blk",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DangerRed
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Independent Per-Member Assignments & Points Breakdown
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
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, BorderSlate),
                                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionHeader(
                                        title = if (isAdmin) "Member Assignments & Points (${effectiveAssignments.size})" else "My Points & Assignment Status",
                                        subtitle = "Auto-points based on first valid submission time"
                                    )
                                    effectiveAssignments.forEach { assignment ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(assignment.memberName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        "${assignment.parsedWorkStatus.label} (${assignment.progressPercent}%) • ${assignment.approvalStatus}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        "Auto ${PointsCalculator.formatPoints(assignment.autoPoints)} • Final ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ForestGreen
                                                    )
                                                }
                                                if (isAdmin && assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                                                    OutlinedButton(onClick = { adjustingAssignment = assignment }) {
                                                        Text("Adjust Pts")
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
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isAdmin) {
                                    Text("Admin Actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showEditDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                        OutlinedButton(
                                            onClick = { onArchiveTask(task, !task.archived) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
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
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Cancel Task", color = DangerRed)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { showDeleteConfirm = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Delete", color = DangerRed)
                                        }
                                    }
                                } else if (task.parsedStatus != TaskStatus.APPROVED && task.parsedStatus != TaskStatus.CANCELLED) {
                                    Text("Member Progress Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Completion Progress: ${progressSlider.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Slider(
                                        value = progressSlider,
                                        onValueChange = { progressSlider = it },
                                        valueRange = 0f..100f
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
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Progress")
                                        }
                                        OutlinedButton(
                                            onClick = { showBlockDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Flag Blocked", color = DangerRed)
                                        }
                                    }
                                    Button(
                                        onClick = { showSubmitDialog = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("open_submit_work_button")
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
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

                    // Attachments Section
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
                                SectionHeader(title = "Attachments (${bundle.attachments.size})", subtitle = "Max 10 MB per file")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Photo/Video")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            docPicker.launch(
                                                arrayOf(
                                                    "application/pdf",
                                                    "application/msword",
                                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                    "video/mp4",
                                                    "text/*",
                                                    "image/*"
                                                )
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add File")
                                    }
                                }
                                attachmentError?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                                }
                                bundle.attachments.forEach { att ->
                                    val bitmap = remember(att.previewBase64) {
                                        AttachmentHelper.decodeBase64Bitmap(att.previewBase64)
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(att.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        "${att.uploaderName} • ${AttachmentHelper.formatSize(att.sizeBytes)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (isAdmin || att.uploaderUid == currentUserId) {
                                                    IconButton(onClick = { onDeleteAttachment(task.teamId, task.id, att.id) }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete attachment", tint = DangerRed)
                                                    }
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
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        AttachmentHelper.openOrShareAttachment(context, att, shareOnly = false)
                                                            .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to open file", true) }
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
                                                            .onFailure { err -> onShowMessage(err.localizedMessage ?: "Unable to share file", true) }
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
                        }
                    }

                    // Submissions Revision History
                    item {
                        SectionHeader(
                            title = "Submission Revisions (${bundle.submissions.size})",
                            subtitle = "Immutable revision history",
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                    if (bundle.submissions.isEmpty()) {
                        item {
                            Text(
                                "No submissions yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.widthIn(max = 760.dp)
                            )
                        }
                    } else {
                        items(bundle.submissions, key = { it.id }) { sub ->
                            Card(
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
                                            "Revision #${sub.revisionNumber} • ${sub.memberName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ReviewStatusBadge(sub.parsedReviewStatus)
                                    }
                                    Text(sub.workCompleted, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Progress ${sub.progressPercent}% • ${sub.hoursSpent}h • ${IstTime.formatTimestamp(sub.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    sub.reviewFeedback?.let { fb ->
                                        Text("Feedback: $fb", style = MaterialTheme.typography.bodySmall, color = ForestGreen)
                                    }
                                    if (isAdmin && sub.parsedReviewStatus == SubmissionReviewStatus.PENDING) {
                                        Button(
                                            onClick = { reviewingSubmission = sub },
                                            modifier = Modifier.testTag("review_sub_button_${sub.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Approve / Reject")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Comments Thread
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
                                SectionHeader(title = "Task Comments (${bundle.comments.size})")
                                bundle.comments.forEach { comment ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    "${comment.authorName} (${comment.authorRole})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    IstTime.formatTimestamp(comment.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(comment.body, style = MaterialTheme.typography.bodySmall)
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
                                        placeholder = { Text("Write an update or reply...") },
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
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send comment", tint = ForestGreen)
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
                        onDismiss = { showEditDialog = false },
                        onSave = { title, desc, inst, cat, tags, prio, assignees, start, due, time, est ->
                            onEditTask(task, title, desc, inst, cat, tags, prio, assignees, start, due, time, est)
                            showEditDialog = false
                        }
                    )
                }

                if (showSubmitDialog) {
                    val nextRev = (bundle.submissions.maxOfOrNull { it.revisionNumber } ?: 0L) + 1L
                    SubmitWorkDialog(
                        task = task,
                        nextRevisionNumber = nextRev,
                        onDismiss = { showSubmitDialog = false },
                        onSubmit = { work, pct, exp, chal, blk, next, hrs, att ->
                            onSubmitWork(task, nextRev, work, pct, exp, chal, blk, next, hrs, att)
                            showSubmitDialog = false
                        }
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
                    ReviewSubmissionDialog(
                        taskTitle = task.title,
                        submission = sub,
                        estimatedAutoPoints = estAutoPts,
                        onDismiss = { reviewingSubmission = null },
                        onReview = { decision, fb, manualPts, reason ->
                            onReviewSubmission(task, sub, decision, fb, manualPts, reason)
                            reviewingSubmission = null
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
            }
        }
    }
}
