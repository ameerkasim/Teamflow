package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.firebase.FirebaseStorageHelper
import com.example.data.model.AccountStatus
import com.example.data.model.AnnouncementPriority
import com.example.data.model.DailyUpdate
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.ScheduleStatus
import com.example.data.model.ScheduleTargetMode
import com.example.data.model.ScheduledTaskItem
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSubmission
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.repository.GeneratedInvitationResult
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftRedText
import com.example.ui.theme.SuccessGreen
import com.example.util.AttachmentHelper
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.util.PreparedAttachment

internal data class TaskEditorValidationResult(
    val error: String? = null,
    val cleanTitle: String = "",
    val parsedHours: Double = 0.0,
    val cleanStartDate: String = "",
    val cleanDueDate: String = "",
    val cleanDueTime: String = "18:00",
    val cleanTags: List<String> = emptyList()
)

internal fun validateTaskEditorInput(
    title: String,
    selectedAssigneeCount: Int,
    startDate: String,
    dueDate: String,
    dueTime: String,
    estimatedHoursText: String,
    tagsText: String,
    requireAssignees: Boolean = true
): TaskEditorValidationResult {
    val cleanTitle = title.trim()
    val cleanStart = startDate.trim()
    val cleanDue = dueDate.trim()
    val cleanTime = dueTime.trim().ifBlank { "18:00" }
    val rawHoursText = estimatedHoursText.trim()
    val parsedHours = if (rawHoursText.isBlank()) 0.0 else rawHoursText.toDoubleOrNull()
    val cleanTags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }

    val error = when {
        cleanTitle.length !in 2..120 -> "Task title must be 2 to 120 characters."
        requireAssignees && selectedAssigneeCount <= 0 -> "Select at least one active team member."
        cleanStart.length !in 8..20 -> "Enter a valid start date (YYYY-MM-DD, 8-20 chars)."
        cleanDue.length !in 8..20 -> "Enter a valid due date (YYYY-MM-DD, 8-20 chars)."
        cleanTime.length !in 3..12 -> "Enter a valid due time (3-12 chars, e.g. 18:00)."
        parsedHours == null || parsedHours.isNaN() || parsedHours < 0.0 || parsedHours > 500.0 ->
            "Estimated hours must be between 0 and 500."
        cleanTags.size > 10 -> "Enter at most 10 tags."
        else -> null
    }
    return TaskEditorValidationResult(
        error = error,
        cleanTitle = cleanTitle,
        parsedHours = (parsedHours ?: 0.0).coerceIn(0.0, 500.0),
        cleanStartDate = cleanStart,
        cleanDueDate = cleanDue,
        cleanDueTime = cleanTime,
        cleanTags = cleanTags.take(10)
    )
}

private val SCHEDULE_DEPARTMENTS = listOf("CSE", "ECE", "MECH", "CIVIL", "AI&DS", "IT", "EEE")
private val SCHEDULE_YEARS = listOf("1st Year", "2nd Year", "3rd Year", "4th Year")
private val SCHEDULE_SECTIONS = listOf("Sec A", "Sec B", "Sec C")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorDialog(
    initialTask: TaskItem? = null,
    members: List<TeamMember>,
    teamId: String = "",
    adminUid: String = "",
    createdByName: String = "",
    onDismiss: () -> Unit,
    onSchedule: ((ScheduledTaskItem) -> Unit)? = null,
    onSave: (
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
        pendingDescriptionImageUris: List<Uri>
    ) -> Unit
) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(initialTask?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(initialTask?.description ?: "") }
    var instructions by rememberSaveable { mutableStateOf(initialTask?.instructions ?: "") }
    var category by rememberSaveable { mutableStateOf(initialTask?.category ?: "Engineering") }
    var tagsText by rememberSaveable { mutableStateOf(initialTask?.tags?.joinToString(", ") ?: "") }
    var priority by rememberSaveable { mutableStateOf(initialTask?.parsedPriority ?: TaskPriority.MEDIUM) }
    var startDate by rememberSaveable { mutableStateOf(initialTask?.startDate ?: IstTime.todayDate()) }
    var dueDate by rememberSaveable { mutableStateOf(initialTask?.dueDate ?: IstTime.daysFromNowDate(3)) }
    var dueTime by rememberSaveable { mutableStateOf(initialTask?.dueTime ?: "18:00") }
    var estimatedHoursText by rememberSaveable { mutableStateOf((initialTask?.estimatedHours ?: 4.0).toString()) }
    var existingImageUrls by rememberSaveable {
        mutableStateOf(initialTask?.descriptionImageUrls ?: emptyList())
    }
    var capturedPhotoUriStrings by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val capturedPhotoUris = remember(capturedPhotoUriStrings) { capturedPhotoUriStrings.map { Uri.parse(it) } }
    var pendingCaptureUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUriString?.let { Uri.parse(it) }
        pendingCaptureUriString = null
        if (success && uri != null) {
            if (existingImageUrls.size + capturedPhotoUriStrings.size < FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES) {
                capturedPhotoUriStrings = capturedPhotoUriStrings + uri.toString()
                cameraError = null
            }
        }
    }

    val launchCameraCapture = {
        FirebaseStorageHelper.createCameraTempImageUri(context)
            .onSuccess { uri ->
                pendingCaptureUriString = uri.toString()
                cameraError = null
                takePictureLauncher.launch(uri)
            }
            .onFailure { err ->
                cameraError = err.localizedMessage ?: "Unable to launch camera."
            }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            cameraError = "Camera permission is required to capture task photos."
        }
    }

    val activeMembers = remember(members) {
        members
            .filter { it.parsedRole == MemberRole.MEMBER && it.parsedStatus == AccountStatus.ACTIVE }
            .distinctBy { it.uid }
            .sortedBy { it.displayName.lowercase() }
    }
    var memberSearchQuery by rememberSaveable { mutableStateOf("") }
    val filteredActiveMembers = remember(activeMembers, memberSearchQuery) {
        val q = memberSearchQuery.trim()
        if (q.isEmpty()) activeMembers
        else activeMembers.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.email.contains(q, ignoreCase = true)
        }
    }
    var selectedUids by rememberSaveable {
        val activeUidSet = activeMembers.map { it.uid }.toSet()
        mutableStateOf(
            initialTask?.assigneeUids
                ?.filter { it in activeUidSet }
                ?.distinct()
                ?: emptyList()
        )
    }
    var isScheduled by rememberSaveable { mutableStateOf(false) }
    var publishDate by rememberSaveable { mutableStateOf(IstTime.todayDate()) }
    var publishTime by rememberSaveable { mutableStateOf("09:00") }
    var dueDurationHoursText by rememberSaveable { mutableStateOf("24") }
    var targetMode by rememberSaveable { mutableStateOf(ScheduleTargetMode.ALL) }
    var selectedDepartments by rememberSaveable { mutableStateOf(listOf("CSE")) }
    var selectedAcademicYears by rememberSaveable { mutableStateOf(listOf("3rd Year")) }
    var selectedSections by rememberSaveable { mutableStateOf(listOf("Sec A")) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = when {
                    initialTask != null -> "Edit Task"
                    isScheduled -> "Schedule Task (IST)"
                    else -> "Assign New Task"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialTask == null && onSchedule != null) {
                    Text("Publication Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isScheduled,
                            onClick = { isScheduled = false; validationError = null },
                            label = { Text("Assign Immediately") },
                            modifier = Modifier.testTag("task_mode_immediate_chip")
                        )
                        FilterChip(
                            selected = isScheduled,
                            onClick = { isScheduled = true; validationError = null },
                            label = { Text("Schedule (IST)") },
                            modifier = Modifier.testTag("task_mode_scheduled_chip")
                        )
                    }
                }
                if (isScheduled && initialTask == null && onSchedule != null) {
                    Surface(
                        color = SoftBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Queues task in Asia/Kolkata (IST) for manual Admin publication",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = publishDate,
                                    onValueChange = { publishDate = it; validationError = null },
                                    label = { Text("Publish Date") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("schedule_publish_date_input")
                                )
                                OutlinedTextField(
                                    value = publishTime,
                                    onValueChange = { publishTime = it; validationError = null },
                                    label = { Text("Time (HH:mm)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .testTag("schedule_publish_time_input")
                                )
                            }
                            OutlinedTextField(
                                value = dueDurationHoursText,
                                onValueChange = { dueDurationHoursText = it; validationError = null },
                                label = { Text("Deadline Window (hours after publish)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Target Audience", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ScheduleTargetMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = targetMode == mode,
                                        onClick = { targetMode = mode; validationError = null },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                            when (targetMode) {
                                ScheduleTargetMode.DEPARTMENT -> {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SCHEDULE_DEPARTMENTS.forEach { dept ->
                                            val active = dept in selectedDepartments
                                            FilterChip(
                                                selected = active,
                                                onClick = {
                                                    selectedDepartments = if (active) selectedDepartments - dept else selectedDepartments + dept
                                                },
                                                label = { Text(dept) }
                                            )
                                        }
                                    }
                                }
                                ScheduleTargetMode.ACADEMIC_YEAR -> {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SCHEDULE_YEARS.forEach { yr ->
                                            val active = yr in selectedAcademicYears
                                            FilterChip(
                                                selected = active,
                                                onClick = {
                                                    selectedAcademicYears = if (active) selectedAcademicYears - yr else selectedAcademicYears + yr
                                                },
                                                label = { Text(yr) }
                                            )
                                        }
                                    }
                                }
                                ScheduleTargetMode.SECTION -> {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SCHEDULE_SECTIONS.forEach { sec ->
                                            val active = sec in selectedSections
                                            FilterChip(
                                                selected = active,
                                                onClick = {
                                                    selectedSections = if (active) selectedSections - sec else selectedSections + sec
                                                },
                                                label = { Text(sec) }
                                            )
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Task Title *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                val totalDescImages = existingImageUrls.size + capturedPhotoUris.size
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Description Photos ($totalDescImages/${FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack
                            )
                            OutlinedButton(
                                onClick = {
                                    if (FirebaseStorageHelper.hasCameraPermission(context)) {
                                        launchCameraCapture()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                enabled = totalDescImages < FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = PureWhite,
                                    contentColor = PrimaryBlack
                                ),
                                modifier = Modifier.testTag("task_editor_camera_button")
                            ) {
                                Icon(
                                    Icons.Outlined.PhotoCamera,
                                    contentDescription = "Attach camera photo",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Camera")
                            }
                        }
                        cameraError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                        }
                        if (existingImageUrls.isNotEmpty() || capturedPhotoUris.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(existingImageUrls) { idx, url ->
                                    Box(modifier = Modifier.size(72.dp)) {
                                        AsyncImage(
                                            model = url,
                                            contentDescription = "Existing task photo ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(PrimaryBlack.copy(alpha = 0.78f))
                                                .clickable {
                                                    existingImageUrls = existingImageUrls.filterNot { it == url }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Remove photo",
                                                tint = PureWhite,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                                itemsIndexed(capturedPhotoUris) { idx, uri ->
                                    Box(modifier = Modifier.size(72.dp)) {
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = "Captured camera photo ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(PrimaryBlack.copy(alpha = 0.78f))
                                                .clickable {
                                                    capturedPhotoUriStrings = capturedPhotoUriStrings.filterIndexed { i, _ -> i != idx }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Remove captured photo",
                                                tint = PureWhite,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Capture photos with your camera to visually document task requirements.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Work Instructions / Acceptance Criteria") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = estimatedHoursText,
                        onValueChange = { estimatedHoursText = it },
                        label = { Text("Est. Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Text("Priority", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Start (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Due (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = dueTime,
                        onValueChange = { dueTime = it },
                        label = { Text("Due Time (IST)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = tagsText,
                        onValueChange = { tagsText = it },
                        label = { Text("Tags (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Assign Team Members (${selectedUids.size} selected)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (filteredActiveMembers.isNotEmpty()) {
                        val allFilteredSelected = filteredActiveMembers.all { it.uid in selectedUids }
                        TextButton(
                            onClick = {
                                val targetUids = filteredActiveMembers.map { it.uid }.toSet()
                                selectedUids = if (allFilteredSelected) {
                                    selectedUids.filterNot { it in targetUids }
                                } else {
                                    (selectedUids + targetUids).distinct()
                                }
                                validationError = null
                            },
                            modifier = Modifier.testTag("task_select_all_members_button")
                        ) {
                            Text(if (allFilteredSelected) "Clear All" else "All Members")
                        }
                    }
                }
                OutlinedTextField(
                    value = memberSearchQuery,
                    onValueChange = { memberSearchQuery = it },
                    placeholder = { Text("Search active team members...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_assignee_search_input")
                )
                if (activeMembers.isEmpty()) {
                    Text(
                        "No active team members available. Invite or restore a member before assigning tasks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed
                    )
                } else if (filteredActiveMembers.isEmpty()) {
                    Text(
                        "No active members match \"$memberSearchQuery\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredActiveMembers.forEach { member ->
                        val checked = member.uid in selectedUids
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedUids = if (isChecked) {
                                        (selectedUids + member.uid).distinct()
                                    } else {
                                        selectedUids - member.uid
                                    }
                                    validationError = null
                                },
                                modifier = Modifier.testTag("task_assignee_checkbox_${member.uid}")
                            )
                            Column {
                                Text(member.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${member.parsedRole.label} • ${member.email}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                validationError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val selectedMembers = activeMembers.filter { it.uid in selectedUids }.distinctBy { it.uid }
                    val needsExplicitAssignees = !isScheduled || targetMode == ScheduleTargetMode.INDIVIDUAL
                    val validation = validateTaskEditorInput(
                        title = title,
                        selectedAssigneeCount = selectedMembers.size,
                        startDate = if (isScheduled) publishDate else startDate,
                        dueDate = dueDate,
                        dueTime = dueTime,
                        estimatedHoursText = estimatedHoursText,
                        tagsText = tagsText,
                        requireAssignees = needsExplicitAssignees
                    )
                    if (validation.error != null) {
                        validationError = validation.error
                        return@Button
                    }

                    if (isScheduled && initialTask == null && onSchedule != null) {
                        val cleanPubDate = publishDate.trim()
                        val cleanPubTime = publishTime.trim().ifBlank { "09:00" }
                        val publishMillis = IstTime.parseIstDateTimeToMillis(cleanPubDate, cleanPubTime)
                        val durationHrs = dueDurationHoursText.trim().toDoubleOrNull() ?: 24.0
                        when {
                            !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(cleanPubDate) ->
                                validationError = "Enter a valid IST publish date (YYYY-MM-DD)."
                            !Regex("^\\d{2}:\\d{2}$").matches(cleanPubTime) ->
                                validationError = "Enter a valid IST publish time (HH:mm)."
                            publishMillis < System.currentTimeMillis() - 60_000L ->
                                validationError = "Publish time must be in the future (IST)."
                            durationHrs < 1.0 || durationHrs > 8760.0 ->
                                validationError = "Deadline window must be between 1 and 8760 hours."
                            targetMode == ScheduleTargetMode.DEPARTMENT && selectedDepartments.isEmpty() ->
                                validationError = "Select at least one department."
                            targetMode == ScheduleTargetMode.ACADEMIC_YEAR && selectedAcademicYears.isEmpty() ->
                                validationError = "Select at least one academic year."
                            targetMode == ScheduleTargetMode.SECTION && selectedSections.isEmpty() ->
                                validationError = "Select at least one section."
                            else -> {
                                val expectedDeadline = publishMillis + (durationHrs * 3_600_000.0).toLong()
                                val maxPts = PointsCalculator.calculateMaxPoints(publishMillis, expectedDeadline)
                                    .coerceAtLeast(10.0)
                                onSchedule(
                                    ScheduledTaskItem(
                                        teamId = teamId,
                                        adminUid = adminUid,
                                        title = validation.cleanTitle,
                                        description = description.trim(),
                                        instructions = instructions.trim(),
                                        category = category.trim().ifBlank { "General" }.take(50),
                                        tags = validation.cleanTags,
                                        priority = priority,
                                        status = ScheduleStatus.PENDING,
                                        createdByName = createdByName.ifBlank { "Admin" },
                                        targetMode = targetMode,
                                        targetDepartments = selectedDepartments,
                                        targetAcademicYears = selectedAcademicYears,
                                        targetSections = selectedSections,
                                        targetMemberUids = selectedMembers.map { it.uid },
                                        targetMemberNames = selectedMembers.map { it.displayName },
                                        scheduledPublishAtMillis = publishMillis,
                                        scheduledPublishDate = cleanPubDate,
                                        scheduledPublishTime = cleanPubTime,
                                        timezone = "Asia/Kolkata",
                                        estimatedHours = validation.parsedHours,
                                        maxPoints = maxPts,
                                        dueDurationHours = durationHrs,
                                        dueDate = validation.cleanDueDate,
                                        dueTime = validation.cleanDueTime
                                    )
                                )
                            }
                        }
                    } else {
                        onSave(
                            validation.cleanTitle,
                            description.ifBlank { null },
                            instructions.ifBlank { null },
                            category.trim().ifBlank { "General" }.take(50),
                            validation.cleanTags,
                            priority,
                            selectedMembers,
                            validation.cleanStartDate,
                            validation.cleanDueDate,
                            validation.cleanDueTime,
                            validation.parsedHours,
                            existingImageUrls,
                            capturedPhotoUris
                        )
                    }
                },
                shape = TeamFlowButtonShape,
                modifier = Modifier.testTag("save_task_button")
            ) {
                Text(
                    when {
                        initialTask != null -> "Save Changes"
                        isScheduled -> "Schedule Task"
                        else -> "Assign Task"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
fun SubmitWorkDialog(
    task: TaskItem,
    nextRevisionNumber: Long,
    onDismiss: () -> Unit,
    onSubmit: (
        workCompleted: String,
        progressPercent: Long,
        explanation: String?,
        challenges: String?,
        blockers: String?,
        nextAction: String?,
        hoursSpent: Double,
        attachment: PreparedAttachment?
    ) -> Unit
) {
    val context = LocalContext.current
    var workCompleted by rememberSaveable { mutableStateOf("") }
    var progress by rememberSaveable { mutableFloatStateOf(100f) }
    var explanation by rememberSaveable { mutableStateOf("") }
    var challenges by rememberSaveable { mutableStateOf("") }
    var blockers by rememberSaveable { mutableStateOf("") }
    var nextAction by rememberSaveable { mutableStateOf("") }
    var hoursText by rememberSaveable { mutableStateOf("2.0") }
    var attachment by remember { mutableStateOf<PreparedAttachment?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            AttachmentHelper.prepareFromUri(context, uri)
                .onSuccess { attachment = it; errorText = null }
                .onFailure { errorText = it.localizedMessage }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            AttachmentHelper.prepareFromUri(context, uri)
                .onSuccess { attachment = it; errorText = null }
                .onFailure { errorText = it.localizedMessage }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Submit Work • Rev #$nextRevisionNumber", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = workCompleted,
                    onValueChange = { workCompleted = it; errorText = null },
                    label = { Text("Work Completed *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("submission_work_input")
                )
                Text(
                    "Progress: ${progress.toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = progress,
                    onValueChange = { progress = it },
                    valueRange = 0f..100f
                )
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it },
                    label = { Text("Hours Spent") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text("Detailed Explanation") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = challenges,
                    onValueChange = { challenges = it },
                    label = { Text("Challenges Faced") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = blockers,
                    onValueChange = { blockers = it },
                    label = { Text("Blockers (if any)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nextAction,
                    onValueChange = { nextAction = it },
                    label = { Text("Next Action") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null)
                        Text(" Photo/Video", maxLines = 1)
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
                        Icon(Icons.Outlined.AttachFile, contentDescription = null)
                        Text(" Document", maxLines = 1)
                    }
                }

                attachment?.let {
                    Text(
                        "Attached: ${it.fileName} (${AttachmentHelper.formatSize(it.sizeBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanWork = workCompleted.trim()
                    if (cleanWork.isEmpty()) {
                        errorText = "Describe the work completed before submitting."
                    } else {
                        onSubmit(
                            cleanWork,
                            progress.toLong(),
                            explanation.ifBlank { null },
                            challenges.ifBlank { null },
                            blockers.ifBlank { null },
                            nextAction.ifBlank { null },
                            hoursText.toDoubleOrNull() ?: 0.0,
                            attachment
                        )
                    }
                },
                shape = TeamFlowButtonShape,
                modifier = Modifier.testTag("confirm_submit_work_button")
            ) {
                Text("Submit for Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
fun ReviewSubmissionDialog(
    taskTitle: String,
    submission: TaskSubmission,
    estimatedAutoPoints: Double? = null,
    onDismiss: () -> Unit,
    onReview: (
        decision: SubmissionReviewStatus,
        feedback: String,
        manualAdjustedPoints: Double?,
        adjustmentReason: String?
    ) -> Unit
) {
    var feedback by rememberSaveable { mutableStateOf("") }
    val autoPts = remember(submission.autoCalculatedPoints, estimatedAutoPoints) {
        if (submission.autoCalculatedPoints > 0.0) submission.autoCalculatedPoints
        else estimatedAutoPoints ?: 0.0
    }
    var overridePoints by rememberSaveable { mutableStateOf(false) }
    var adjustedPointsText by rememberSaveable { mutableStateOf(autoPts.toString()) }
    var adjustmentReason by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Review Rev #${submission.revisionNumber}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(taskTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Submitted by ${submission.memberName} • ${submission.progressPercent}% • ${submission.hoursSpent}h",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Provisional Auto-Earned Points: ${PointsCalculator.formatPoints(autoPts)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ForestGreen
                )
                Text("Work Completed:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(submission.workCompleted, style = MaterialTheme.typography.bodyMedium)
                submission.explanation?.let {
                    Text("Explanation: $it", style = MaterialTheme.typography.bodySmall)
                }
                submission.challenges?.let {
                    Text("Challenges: $it", style = MaterialTheme.typography.bodySmall)
                }
                submission.blockers?.let {
                    Text("Blockers: $it", style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }

                OutlinedTextField(
                    value = feedback,
                    onValueChange = { feedback = it; errorText = null },
                    label = { Text("Admin Review Feedback (required to reject)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_feedback_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Manual Points Override",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = overridePoints,
                        onCheckedChange = { overridePoints = it; errorText = null },
                        modifier = Modifier.testTag("review_override_points_switch")
                    )
                }

                if (overridePoints) {
                    OutlinedTextField(
                        value = adjustedPointsText,
                        onValueChange = { adjustedPointsText = it; errorText = null },
                        label = { Text("Final Points Awarded (>= 0) *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_manual_points_input")
                    )
                    OutlinedTextField(
                        value = adjustmentReason,
                        onValueChange = { adjustmentReason = it; errorText = null },
                        label = { Text("Adjustment Reason *") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_adjustment_reason_input")
                    )
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (feedback.isBlank()) {
                            errorText = "Feedback is required when rejecting or requesting changes."
                        } else {
                            onReview(SubmissionReviewStatus.REJECTED, feedback.trim(), null, null)
                        }
                    },
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, DangerRed)
                ) {
                    Text("Reject", color = DangerRed)
                }
                Button(
                    onClick = {
                        if (overridePoints) {
                            val parsedPts = adjustedPointsText.trim().toDoubleOrNull()
                            when {
                                parsedPts == null || parsedPts < 0.0 -> {
                                    errorText = "Adjusted points must be a non-negative number."
                                    return@Button
                                }
                                adjustmentReason.isBlank() -> {
                                    errorText = "Adjustment reason is required for manual override."
                                    return@Button
                                }
                                else -> onReview(
                                    SubmissionReviewStatus.APPROVED,
                                    feedback.trim().ifBlank { "Approved" },
                                    PointsCalculator.round2(parsedPts),
                                    adjustmentReason.trim()
                                )
                            }
                        } else {
                            onReview(
                                SubmissionReviewStatus.APPROVED,
                                feedback.trim().ifBlank { "Approved" },
                                null,
                                null
                            )
                        }
                    },
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.LimeGreen,
                        contentColor = com.example.ui.theme.LimeGreenText
                    ),
                    modifier = Modifier.testTag("approve_submission_button")
                ) {
                    Text("Approve", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Close") }
        }
    )
}

@Composable
fun ManualPointsAdjustmentDialog(
    taskTitle: String,
    assignment: TaskAssignment,
    maxPoints: Double,
    existingAdjustments: List<PointAdjustment>,
    onDismiss: () -> Unit,
    onSave: (adjustedPoints: Double, reason: String) -> Unit
) {
    var pointsText by rememberSaveable(assignment.id) {
        mutableStateOf(assignment.finalPoints.toString())
    }
    var reason by rememberSaveable(assignment.id) { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val relevantHistory = remember(existingAdjustments, assignment.taskId, assignment.memberUid) {
        existingAdjustments.filter {
            it.taskId == assignment.taskId && it.memberUid == assignment.memberUid
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Adjust Points • ${assignment.memberName}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(taskTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Max Task Points: ${PointsCalculator.formatPoints(maxPoints)} • Original Auto Points: ${PointsCalculator.formatPoints(assignment.autoPoints)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Current Final Points: ${PointsCalculator.formatPoints(assignment.finalPoints)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ForestGreen
                )
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = it; errorText = null },
                    label = { Text("New Final Points (>= 0) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_points_value_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; errorText = null },
                    label = { Text("Audit Reason (required) *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_points_reason_input")
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
                if (relevantHistory.isNotEmpty()) {
                    Text(
                        "Previous Adjustments (${relevantHistory.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    relevantHistory.take(5).forEach { adj ->
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    "${PointsCalculator.formatPoints(adj.previousPoints)} → ${PointsCalculator.formatPoints(adj.finalPoints)} by ${adj.adjustedByName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(adj.reason, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = pointsText.trim().toDoubleOrNull()
                    when {
                        parsed == null || parsed < 0.0 -> {
                            errorText = "Enter a valid number greater than or equal to 0."
                        }
                        reason.isBlank() -> {
                            errorText = "An audit reason is required."
                        }
                        else -> onSave(PointsCalculator.round2(parsed), reason.trim())
                    }
                },
                shape = TeamFlowButtonShape,
                modifier = Modifier.testTag("save_manual_points_button")
            ) {
                Text("Save Adjustment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
fun DailyUpdateDialog(
    existingUpdate: DailyUpdate? = null,
    selectedDate: String = IstTime.todayDate(),
    onDismiss: () -> Unit,
    onSave: (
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
    var date by rememberSaveable { mutableStateOf(existingUpdate?.date ?: selectedDate) }
    var completedToday by rememberSaveable { mutableStateOf(existingUpdate?.completedToday ?: "") }
    var wip by rememberSaveable { mutableStateOf(existingUpdate?.workInProgress ?: "") }
    var pending by rememberSaveable { mutableStateOf(existingUpdate?.pendingTasks ?: "") }
    var challenges by rememberSaveable { mutableStateOf(existingUpdate?.challenges ?: "") }
    var blockers by rememberSaveable { mutableStateOf(existingUpdate?.blockers ?: "") }
    var tomorrowPlan by rememberSaveable { mutableStateOf(existingUpdate?.tomorrowPlan ?: "") }
    var hoursText by rememberSaveable { mutableStateOf((existingUpdate?.hoursWorked ?: 7.5).toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                if (existingUpdate == null) "Submit Daily Update" else "Revise Daily Update",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { if (existingUpdate == null) date = it },
                        enabled = existingUpdate == null,
                        label = { Text("Date (IST)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it },
                        label = { Text("Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.7f)
                    )
                }
                OutlinedTextField(
                    value = completedToday,
                    onValueChange = { completedToday = it; errorText = null },
                    label = { Text("Completed Today *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_completed_input")
                )
                OutlinedTextField(
                    value = wip,
                    onValueChange = { wip = it },
                    label = { Text("Work in Progress") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pending,
                    onValueChange = { pending = it },
                    label = { Text("Pending Tasks") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = challenges,
                    onValueChange = { challenges = it },
                    label = { Text("Challenges") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = blockers,
                    onValueChange = { blockers = it },
                    label = { Text("Blockers") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tomorrowPlan,
                    onValueChange = { tomorrowPlan = it },
                    label = { Text("Tomorrow's Plan") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (completedToday.isBlank()) {
                        errorText = "Please describe what you completed today."
                    } else {
                        onSave(
                            date.trim(),
                            completedToday.trim(),
                            wip.ifBlank { null },
                            pending.ifBlank { null },
                            challenges.ifBlank { null },
                            blockers.ifBlank { null },
                            tomorrowPlan.ifBlank { null },
                            hoursText.toDoubleOrNull()?.coerceIn(0.0, 24.0) ?: 0.0,
                            existingUpdate?.attachmentName
                        )
                    }
                },
                shape = TeamFlowButtonShape,
                modifier = Modifier.testTag("save_daily_update_button")
            ) {
                Text(if (existingUpdate == null) "Submit Update" else "Save Revision")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InviteMemberDialog(
    workspaceName: String = "Workspace",
    @Suppress("UNUSED_PARAMETER") isOwner: Boolean = false,
    appDownloadUrl: String = InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
    generatedResult: GeneratedInvitationResult? = null,
    activeShareableInvitation: TeamInvitation? = null,
    isBusy: Boolean = false,
    onDismiss: () -> Unit,
    onSaveAppDownloadUrl: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onGenerateInvite: (name: String, email: String, role: MemberRole, expiresInDays: Long) -> Unit = { _, _, _, _ -> },
    onGenerateShareableLink: (expiresInDays: Long) -> Unit = {},
    onRevokeShareableLink: (tokenHash: String) -> Unit = {},
    onResetGenerated: () -> Unit = {}
) {
    val context = LocalContext.current
    var expiresInDays by rememberSaveable { mutableStateOf(30L) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val activeLinkUrl = remember(generatedResult, activeShareableInvitation, appDownloadUrl) {
        when {
            generatedResult != null -> InviteTokenHelper.buildWebLinkUrl(
                rawToken = generatedResult.rawToken,
                appDownloadUrl = appDownloadUrl
            )
            activeShareableInvitation != null && activeShareableInvitation.isActivePending() -> {
                val extracted = InviteTokenHelper.extractTokenFromInput(activeShareableInvitation.inviteLink)
                if (!extracted.isNullOrBlank()) {
                    InviteTokenHelper.buildWebLinkUrl(extracted, appDownloadUrl)
                } else {
                    activeShareableInvitation.inviteLink
                }
            }
            else -> null
        }
    }
    val activeTokenHash = generatedResult?.invitation?.tokenHash
        ?: activeShareableInvitation?.takeIf { it.isActivePending() }?.tokenHash
    val activeExpiresAtMillis = generatedResult?.invitation?.expiresAtMillis
        ?: activeShareableInvitation?.takeIf { it.isActivePending() }?.expiresAtMillis
        ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Link, contentDescription = null, tint = PrimaryBlack)
                Text(
                    text = if (activeLinkUrl == null) "Generate Invitation Link" else "Workspace Invitation Link",
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeLinkUrl == null) {
                    Text(
                        "Create a shareable invitation URL for $workspaceName. Anyone with this link can sign in and request to join — you will approve or decline every request in Join Requests.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )

                    Text("Link Expiration", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7L, 14L, 30L).forEach { days ->
                            FilterChip(
                                selected = expiresInDays == days,
                                onClick = { expiresInDays = days },
                                label = { Text("$days Days") }
                            )
                        }
                    }
                } else {
                    Surface(
                        color = SoftGreenContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftGreenText.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "$workspaceName • Admin Approval Required",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftGreenText
                                )
                            }
                            if (activeExpiresAtMillis > 0L) {
                                Text(
                                    text = "Expires: ${IstTime.formatMillisIst(activeExpiresAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftGreenText.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    Surface(
                        color = SoftBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Shareable Workspace URL",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Text(
                                text = activeLinkUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack,
                                modifier = Modifier.testTag("generated_invite_link_text")
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkspaceInviteQrCodeBox(
                            inviteUrl = activeLinkUrl,
                            size = 172.dp,
                            modifier = Modifier.testTag("dialog_invite_qr_code")
                        )
                        Text(
                            text = "Scan QR code to open invitation link",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("ISSAC TEAM TASK MANAGEMENT Workspace Invitation Link", activeLinkUrl)
                                )
                                copiedFeedback = true
                            },
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_invite_link_button")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedFeedback) "Copied" else "Copy Link")
                        }
                        OutlinedButton(
                            onClick = {
                                val shareText = "Join $workspaceName on ISSAC TEAM TASK MANAGEMENT! Open this link to request access:\n$activeLinkUrl"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Join $workspaceName on ISSAC TEAM TASK MANAGEMENT")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(
                                    Intent.createChooser(sendIntent, "Share Workspace Invitation Link")
                                )
                            },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_invite_link_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Link")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copiedFeedback = false
                                onGenerateShareableLink(expiresInDays)
                            },
                            enabled = !isBusy,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("regenerate_invite_link_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Regenerate")
                        }
                        if (!activeTokenHash.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    copiedFeedback = false
                                    onRevokeShareableLink(activeTokenHash)
                                    onResetGenerated()
                                },
                                enabled = !isBusy,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("revoke_invite_link_button")
                            ) {
                                Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Revoke")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeLinkUrl == null) {
                Button(
                    onClick = {
                        copiedFeedback = false
                        onSaveAppDownloadUrl(InviteTokenHelper.normalizeAppDownloadUrl(appDownloadUrl))
                        onGenerateShareableLink(expiresInDays)
                    },
                    enabled = !isBusy,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                    modifier = Modifier.testTag("generate_shareable_link_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PureWhite, strokeWidth = 2.dp)
                    } else {
                        Text("Generate Invitation Link")
                    }
                }
            } else {
                Button(
                    onClick = onDismiss,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite)
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (activeLinkUrl == null) {
                TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnouncementDialog(
    onDismiss: () -> Unit,
    onPublish: (
        title: String,
        content: String,
        priority: AnnouncementPriority,
        pinned: Boolean,
        expiresAtDate: String?
    ) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableStateOf(AnnouncementPriority.NORMAL) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var expiresAtDate by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Publish Announcement", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = { Text("Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; errorText = null },
                    label = { Text("Announcement Content *") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Priority", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnnouncementPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pin to top", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
                OutlinedTextField(
                    value = expiresAtDate,
                    onValueChange = { expiresAtDate = it },
                    label = { Text("Expiration Date (optional YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> errorText = "Enter a title."
                        content.trim().length < 2 -> errorText = "Enter announcement details."
                        else -> onPublish(
                            title.trim(),
                            content.trim(),
                            priority,
                            pinned,
                            expiresAtDate.trim().ifBlank { null }
                        )
                    }
                },
                shape = TeamFlowButtonShape
            ) {
                Text("Publish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
fun ReasonInputDialog(
    title: String,
    label: String,
    confirmText: String,
    isDestructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; errorText = null },
                    label = { Text(label) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.isBlank()) {
                        errorText = "Please enter a reason."
                    } else {
                        onConfirm(reason.trim())
                    }
                },
                shape = TeamFlowButtonShape,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = PureWhite)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
fun RescheduleTaskDialog(
    scheduledTask: ScheduledTaskItem,
    onDismiss: () -> Unit,
    onConfirm: (newDate: String, newTime: String, newMillis: Long) -> Unit
) {
    var date by rememberSaveable(scheduledTask.id) {
        mutableStateOf(scheduledTask.scheduledPublishDate.ifBlank { IstTime.todayDate() })
    }
    var time by rememberSaveable(scheduledTask.id) {
        mutableStateOf(scheduledTask.scheduledPublishTime.ifBlank { "09:00" })
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column {
                Text("Reschedule Task (IST)", fontWeight = FontWeight.Bold)
                Text(
                    scheduledTask.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it; errorText = null },
                    label = { Text("Publish Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it; errorText = null },
                    label = { Text("Publish Time (HH:mm IST)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanDate = date.trim()
                    val cleanTime = time.trim()
                    val millis = IstTime.parseIstDateTimeToMillis(cleanDate, cleanTime)
                    when {
                        !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(cleanDate) ->
                            errorText = "Use YYYY-MM-DD format."
                        !Regex("^\\d{2}:\\d{2}$").matches(cleanTime) ->
                            errorText = "Use HH:mm 24-hour IST format."
                        millis < System.currentTimeMillis() - 60_000L ->
                            errorText = "Pick a future date and time in IST."
                        else -> onConfirm(cleanDate, cleanTime, millis)
                    }
                },
                shape = TeamFlowButtonShape
            ) {
                Text("Save Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) { Text("Cancel") }
        }
    )
}

