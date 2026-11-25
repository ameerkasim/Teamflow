package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UiState
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.ActivityLog
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.ApprovalHistory
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateRevision
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.PointTransaction
import com.example.data.model.ReportType
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskComment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.data.model.TeamReport
import com.example.data.model.UserProfile
import com.example.data.repository.TaskRepository
import com.example.data.repository.TeamRepository
import com.example.util.AnalyticsCalculator
import com.example.util.IstTime
import com.example.util.MemberPerformanceSnapshot
import com.example.util.PreparedAttachment
import com.example.util.TeamAnalyticsSnapshot
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BannerFeedback(
    val message: String,
    val isError: Boolean = false
)

data class WorkspaceDataBundle(
    val team: Team,
    val isAdmin: Boolean,
    val members: List<TeamMember>,
    val invitations: List<TeamInvitation>,
    val tasks: List<TaskItem>,
    val dailyUpdates: List<DailyUpdate>,
    val announcements: List<Announcement>,
    val notifications: List<TeamNotification>,
    val activityLogs: List<ActivityLog>,
    val approvalHistory: List<ApprovalHistory>,
    val taskAssignments: List<TaskAssignment> = emptyList(),
    val reports: List<TeamReport> = emptyList(),
    val pointTransactions: List<PointTransaction> = emptyList(),
    val pointAdjustments: List<PointAdjustment> = emptyList()
) {
    val analytics: TeamAnalyticsSnapshot
        get() = AnalyticsCalculator.computeTeamAnalytics(members, tasks)

    val memberPerformance: List<MemberPerformanceSnapshot>
        get() = AnalyticsCalculator.computeMemberPerformance(members, tasks, dailyUpdates, approvalHistory)

    val unreadNotificationCount: Int
        get() = notifications.count { !it.read }
}

data class TaskDetailBundle(
    val task: TaskItem?,
    val submissions: List<TaskSubmission>,
    val comments: List<TaskComment>,
    val attachments: List<TaskAttachment>
)

@OptIn(ExperimentalCoroutinesApi::class)
class TeamFlowViewModel(
    private val teamRepository: TeamRepository,
    private val taskRepository: TaskRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserDisplayName: String,
    val currentUserPhotoUrl: String?
) : ViewModel() {

    private val _selectedTeamId = MutableStateFlow<String?>(null)
    private val _selectedTaskId = MutableStateFlow<String?>(null)
    private val _selectedDailyUpdateId = MutableStateFlow<String?>(null)
    private val _feedback = MutableStateFlow<BannerFeedback?>(null)
    val feedback: StateFlow<BannerFeedback?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    // Cache of taskId -> submissions for Admin Submission Review queue
    private val _submittedTasksQueue = MutableStateFlow<Map<String, List<TaskSubmission>>>(emptyMap())
    val submittedTasksQueue: StateFlow<Map<String, List<TaskSubmission>>> = _submittedTasksQueue.asStateFlow()

    fun syncProfileOnSignIn(user: FirebaseUser) {
        viewModelScope.launch {
            teamRepository.ensureUserProfile(user)
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> = teamRepository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val teamsState: StateFlow<UiState<List<Team>>> = teamRepository.observeUserTeams(currentUserId)
        .map<List<Team>, UiState<List<Team>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing teams", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load workspaces"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val pendingInvitesState: StateFlow<List<Team>> = teamRepository.observePendingInviteTeams(
        email = currentUserEmail,
        uid = currentUserId
    ).catch { error ->
        val root = unwrapFirestoreError(error)
        Log.w(TAG, "Error observing pending invites", root)
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeTeam: StateFlow<Team?> = combine(
        teamsState,
        userProfileState,
        _selectedTeamId
    ) { teamsUi, profileUi, manualId ->
        val teams = (teamsUi as? UiState.Success)?.data ?: emptyList()
        val profileTeamId = (profileUi as? UiState.Success)?.data?.activeTeamId
        val targetId = manualId ?: profileTeamId
        teams.firstOrNull { it.id == targetId } ?: teams.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val workspaceState: StateFlow<UiState<WorkspaceDataBundle?>> = activeTeam
        .flatMapLatest { team ->
            if (team == null) {
                flowOf(UiState.Success(null))
            } else {
                val isAdmin = team.adminUid == currentUserId
                val baseFlow = combine(
                    teamRepository.observeTeamMembers(team.id, isAdmin, currentUserId),
                    teamRepository.observeInvitations(team.id, isAdmin, currentUserId, currentUserEmail),
                    taskRepository.observeTasks(team.id, isAdmin, currentUserId),
                    taskRepository.observeDailyUpdates(team.id, isAdmin, currentUserId),
                    teamRepository.observeAnnouncements(team.id, isAdmin, currentUserId)
                ) { members, invites, tasks, updates, announcements ->
                    PartialWorkspaceFive(members, invites, tasks, updates, announcements)
                }

                val secondaryFlow = combine(
                    teamRepository.observeNotifications(team.id, currentUserId),
                    teamRepository.observeActivityLogs(team.id, isAdmin, currentUserId),
                    taskRepository.observeApprovalHistory(team.id, isAdmin, currentUserId)
                ) { notifications, logs, approvals ->
                    Triple(notifications, logs, approvals)
                }

                val tertiaryFlow = combine(
                    taskRepository.observeTeamTaskAssignments(team.id, isAdmin, currentUserId),
                    teamRepository.observeReports(team.id, isAdmin, currentUserId),
                    taskRepository.observePointTransactions(team.id, isAdmin, currentUserId),
                    taskRepository.observePointAdjustments(team.id, isAdmin, currentUserId)
                ) { assignments, reports, pointTransactions, pointAdjustments ->
                    PartialWorkspaceEnhancements(
                        assignments = assignments,
                        reports = reports,
                        pointTransactions = pointTransactions,
                        pointAdjustments = pointAdjustments
                    )
                }

                combine(baseFlow, secondaryFlow, tertiaryFlow) { part, sec, enh ->
                    UiState.Success(
                        WorkspaceDataBundle(
                            team = team,
                            isAdmin = isAdmin,
                            members = part.members,
                            invitations = part.invites,
                            tasks = part.tasks,
                            dailyUpdates = part.updates,
                            announcements = part.announcements,
                            notifications = sec.first,
                            activityLogs = sec.second,
                            approvalHistory = sec.third,
                            taskAssignments = enh.assignments,
                            reports = enh.reports,
                            pointTransactions = enh.pointTransactions,
                            pointAdjustments = enh.pointAdjustments
                        )
                    ) as UiState<WorkspaceDataBundle?>
                }.catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing workspace data", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load workspace data"))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val taskDetailState: StateFlow<UiState<TaskDetailBundle>> = combine(
        activeTeam,
        _selectedTaskId
    ) { team, taskId -> team to taskId }
        .flatMapLatest { (team, taskId) ->
            if (team == null || taskId.isNullOrBlank()) {
                flowOf(UiState.Success(TaskDetailBundle(null, emptyList(), emptyList(), emptyList())))
            } else {
                val isAdmin = team.adminUid == currentUserId
                combine(
                    taskRepository.observeTask(team.id, taskId, currentUserId),
                    taskRepository.observeSubmissions(team.id, taskId, isAdmin, currentUserId),
                    taskRepository.observeComments(team.id, taskId, isAdmin, currentUserId),
                    taskRepository.observeAttachments(team.id, taskId, isAdmin, currentUserId)
                ) { task, submissions, comments, attachments ->
                    UiState.Success(TaskDetailBundle(task, submissions, comments, attachments)) as UiState<TaskDetailBundle>
                }.catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing task details", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load task details"))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val dailyUpdateRevisionsState: StateFlow<List<DailyUpdateRevision>> = combine(
        activeTeam,
        _selectedDailyUpdateId
    ) { team, updateId -> team to updateId }
        .flatMapLatest { (team, updateId) ->
            if (team == null || updateId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                taskRepository.observeDailyUpdateRevisions(
                    teamId = team.id,
                    updateId = updateId,
                    isAdmin = team.adminUid == currentUserId,
                    currentUid = currentUserId
                ).catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing daily update revisions", root)
                    emit(emptyList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun selectTeam(teamId: String) {
        _selectedTeamId.value = teamId
    }

    fun selectTask(taskId: String?) {
        _selectedTaskId.value = taskId
    }

    fun selectDailyUpdateForRevisions(updateId: String?) {
        _selectedDailyUpdateId.value = updateId
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        _feedback.value = BannerFeedback(message = message, isError = isError)
    }

    fun refreshSubmittedQueue(team: Team, tasks: List<TaskItem>) {
        val isAdmin = team.adminUid == currentUserId
        val submitted = tasks.filter { it.parsedStatus == TaskStatus.SUBMITTED && !it.archived }
        if (submitted.isEmpty()) {
            _submittedTasksQueue.value = emptyMap()
            return
        }
        viewModelScope.launch {
            val map = mutableMapOf<String, List<TaskSubmission>>()
            for (task in submitted) {
                map[task.id] = taskRepository.fetchSubmissionsForTask(team.id, task.id, isAdmin, currentUserId)
            }
            _submittedTasksQueue.value = map
        }
    }

    private val _taskEvidenceSubmissions = MutableStateFlow<Map<String, List<TaskSubmission>>>(emptyMap())
    val taskEvidenceSubmissions: StateFlow<Map<String, List<TaskSubmission>>> = _taskEvidenceSubmissions.asStateFlow()

    private val _taskEvidenceAttachments = MutableStateFlow<Map<String, List<TaskAttachment>>>(emptyMap())
    val taskEvidenceAttachments: StateFlow<Map<String, List<TaskAttachment>>> = _taskEvidenceAttachments.asStateFlow()

    fun loadTaskEvidence(team: Team, taskId: String) {
        if (taskId.isBlank()) return
        val isAdmin = team.adminUid == currentUserId
        viewModelScope.launch {
            val subs = taskRepository.fetchSubmissionsForTask(team.id, taskId, isAdmin, currentUserId)
            val atts = runCatching {
                taskRepository.observeAttachments(team.id, taskId, isAdmin, currentUserId).firstOrNull().orEmpty()
            }.getOrDefault(emptyList())
            _taskEvidenceSubmissions.value = _taskEvidenceSubmissions.value + (taskId to subs)
            _taskEvidenceAttachments.value = _taskEvidenceAttachments.value + (taskId to atts)
        }
    }

    private fun currentActorName(): String {
        val profileName = (userProfileState.value as? UiState.Success)?.data?.displayName
        return profileName?.takeIf { it.isNotBlank() }
            ?: currentUserDisplayName.takeIf { it.isNotBlank() }
            ?: currentUserEmail.substringBefore("@").ifBlank { "Member" }
    }

    private inline fun runMutation(
        successMessage: String? = null,
        crossinline block: suspend () -> Result<*>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.onSuccess {
                if (!successMessage.isNullOrBlank()) {
                    _feedback.value = BannerFeedback(successMessage, isError = false)
                }
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Operation failed", isError = true)
            }
        }
    }

    fun createWorkspace(name: String, description: String?, weeklyTargetHours: Long) {
        runMutation("Workspace \"$name\" created") {
            teamRepository.createWorkspace(
                name = name,
                description = description,
                weeklyTargetHours = weeklyTargetHours,
                creatorName = currentActorName(),
                creatorEmail = currentUserEmail,
                creatorPhotoUrl = currentUserPhotoUrl
            ).also { res ->
                res.onSuccess { id -> _selectedTeamId.value = id }
            }
        }
    }

    fun acceptInvitation(team: Team) {
        runMutation("Joined ${team.name}") {
            teamRepository.acceptTeamInvitation(
                team = team,
                userName = currentActorName(),
                userEmail = currentUserEmail,
                photoUrl = currentUserPhotoUrl
            ).also { res ->
                res.onSuccess { _selectedTeamId.value = team.id }
            }
        }
    }

    fun updateUserProfile(
        displayName: String,
        phone: String?,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        notificationsEnabled: Boolean
    ) {
        runMutation("Profile updated") {
            teamRepository.updateUserProfile(
                uid = currentUserId,
                displayName = displayName,
                phone = phone,
                jobTitle = jobTitle,
                bio = bio,
                skills = skills,
                notificationsEnabled = notificationsEnabled,
                activeTeamId = activeTeam.value?.id
            )
        }
    }

    fun updateMemberPortfolio(
        teamId: String,
        memberUid: String,
        displayName: String,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        achievements: List<String>,
        workSamples: List<String>
    ) {
        runMutation("Portfolio saved") {
            teamRepository.updateMemberPortfolio(
                teamId = teamId,
                memberUid = memberUid,
                displayName = displayName,
                jobTitle = jobTitle,
                bio = bio,
                skills = skills,
                achievements = achievements,
                workSamples = workSamples
            )
        }
    }

    fun inviteMember(team: Team, email: String, invitedName: String) {
        runMutation("Invitation sent to $email") {
            teamRepository.inviteMember(team, email, invitedName, currentActorName())
        }
    }

    fun resendInvitation(team: Team, invitation: TeamInvitation) {
        runMutation("Invitation refreshed for ${invitation.email}") {
            teamRepository.updateInvitationStatus(team.id, invitation.id, "PENDING")
        }
    }

    fun revokeInvitation(team: Team, invitation: TeamInvitation) {
        runMutation("Invitation revoked") {
            teamRepository.updateInvitationStatus(team.id, invitation.id, "REVOKED")
        }
    }

    fun setMemberStatus(team: Team, memberUid: String, status: AccountStatus) {
        runMutation("Member marked ${status.label}") {
            teamRepository.updateMemberAccountStatus(team, memberUid, status, currentActorName())
        }
    }

    fun permanentlyDeleteMember(team: Team, member: TeamMember) {
        runMutation("${member.displayName} permanently deleted from workspace") {
            teamRepository.permanentlyDeleteTeamMember(team, member, currentActorName())
        }
    }

    fun saveGeneratedReport(
        team: Team,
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
    ) {
        viewModelScope.launch {
            teamRepository.saveGeneratedReport(
                team = team,
                reportType = reportType,
                title = title,
                dateRangeLabel = dateRangeLabel,
                targetMemberUid = targetMemberUid,
                targetMemberName = targetMemberName,
                targetTaskId = targetTaskId,
                taskCount = taskCount,
                approvedCount = approvedCount,
                dailyUpdatesCount = dailyUpdatesCount,
                totalHours = totalHours,
                fileName = fileName,
                generatedByName = currentActorName()
            )
        }
    }

    fun deleteReport(team: Team, report: TeamReport) {
        runMutation("Report deleted") {
            teamRepository.deleteReport(team, report, currentActorName())
        }
    }

    fun updateTeamSettings(
        teamId: String,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean
    ) {
        runMutation("Workspace settings updated") {
            teamRepository.updateTeamSettings(
                teamId = teamId,
                name = name,
                description = description,
                timezone = timezone,
                weeklyTargetHours = weeklyTargetHours,
                allowSelfRevision = allowSelfRevision,
                actorName = currentActorName()
            )
        }
    }

    fun createTask(
        team: Team,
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
    ) {
        runMutation("Task \"$title\" assigned") {
            taskRepository.createTask(
                team = team,
                title = title,
                description = description,
                instructions = instructions,
                category = category,
                tags = tags,
                priority = priority,
                assignees = assignees,
                startDate = startDate,
                dueDate = dueDate,
                dueTime = dueTime,
                estimatedHours = estimatedHours,
                createdByName = currentActorName()
            )
        }
    }

    fun updateTaskByAdmin(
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
    ) {
        runMutation("Task updated") {
            taskRepository.updateTaskByAdmin(
                task = task,
                title = title,
                description = description,
                instructions = instructions,
                category = category,
                tags = tags,
                priority = priority,
                assignees = assignees,
                startDate = startDate,
                dueDate = dueDate,
                dueTime = dueTime,
                estimatedHours = estimatedHours,
                actorName = currentActorName()
            )
        }
    }

    fun updateMemberTaskStatus(
        task: TaskItem,
        newStatus: TaskStatus,
        progressPercent: Long,
        loggedHours: Double,
        blockerReason: String? = null
    ) {
        runMutation("Task marked ${newStatus.label}") {
            taskRepository.memberUpdateTaskStatus(
                task = task,
                newStatus = newStatus,
                progressPercent = progressPercent,
                loggedHours = loggedHours,
                blockerReason = blockerReason,
                actorName = currentActorName()
            )
        }
    }

    fun submitTaskWork(
        task: TaskItem,
        nextRevisionNumber: Long,
        workCompleted: String,
        progressPercent: Long,
        explanation: String?,
        challenges: String?,
        blockers: String?,
        nextAction: String?,
        hoursSpent: Double,
        attachment: PreparedAttachment? = null
    ) {
        runMutation("Work submitted for admin review") {
            val res = taskRepository.submitTaskWork(
                task = task,
                memberName = currentActorName(),
                revisionNumber = nextRevisionNumber,
                workCompleted = workCompleted,
                progressPercent = progressPercent,
                explanation = explanation,
                challenges = challenges,
                blockers = blockers,
                nextAction = nextAction,
                hoursSpent = hoursSpent
            )
            res.onSuccess { subId ->
                if (attachment != null) {
                    taskRepository.addAttachment(
                        task = task,
                        uploaderName = currentActorName(),
                        fileName = attachment.fileName,
                        mimeType = attachment.mimeType,
                        sizeBytes = attachment.sizeBytes,
                        previewBase64 = attachment.previewBase64,
                        submissionId = subId
                    )
                }
                activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                    loadTaskEvidence(team, task.id)
                }
            }
            res
        }
    }

    fun reviewSubmission(
        task: TaskItem,
        submission: TaskSubmission,
        decision: SubmissionReviewStatus,
        feedback: String,
        manualAdjustedPoints: Double? = null,
        adjustmentReason: String? = null
    ) {
        runMutation("Submission marked ${decision.label}") {
            taskRepository.reviewSubmission(
                task = task,
                submission = submission,
                decision = decision,
                feedback = feedback,
                reviewerName = currentActorName(),
                manualAdjustedPoints = manualAdjustedPoints,
                adjustmentReason = adjustmentReason
            ).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                        loadTaskEvidence(team, task.id)
                    }
                }
            }
        }
    }

    fun adjustTaskMemberPoints(
        team: Team,
        task: TaskItem,
        assignment: TaskAssignment,
        adjustedPoints: Double,
        reason: String
    ) {
        runMutation("Points updated for ${assignment.memberName}") {
            taskRepository.adjustTaskMemberPoints(
                team = team,
                task = task,
                assignment = assignment,
                adjustedPoints = adjustedPoints,
                reason = reason,
                actorName = currentActorName()
            )
        }
    }

    fun archiveTask(task: TaskItem, archived: Boolean) {
        runMutation(if (archived) "Task archived" else "Task restored") {
            taskRepository.archiveTask(task, archived, currentActorName())
        }
    }

    fun cancelTask(task: TaskItem, reason: String) {
        runMutation("Task cancelled") {
            taskRepository.cancelTask(task, reason, currentActorName())
        }
    }

    fun deleteTask(task: TaskItem) {
        runMutation("Task deleted") {
            taskRepository.deleteTask(task, currentActorName())
        }
    }

    fun addComment(task: TaskItem, isAdmin: Boolean, body: String) {
        runMutation(null) {
            taskRepository.addComment(
                task = task,
                authorName = currentActorName(),
                authorRole = if (isAdmin) MemberRole.ADMIN else MemberRole.MEMBER,
                body = body
            )
        }
    }

    fun uploadTaskAttachment(task: TaskItem, attachment: PreparedAttachment) {
        runMutation("Attached ${attachment.fileName}") {
            taskRepository.addAttachment(
                task = task,
                uploaderName = currentActorName(),
                fileName = attachment.fileName,
                mimeType = attachment.mimeType,
                sizeBytes = attachment.sizeBytes,
                previewBase64 = attachment.previewBase64
            ).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                        loadTaskEvidence(team, task.id)
                    }
                }
            }
        }
    }

    fun deleteAttachment(teamId: String, taskId: String, attachmentId: String) {
        runMutation("Attachment deleted") {
            taskRepository.deleteAttachment(teamId, taskId, attachmentId).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == teamId }?.let { team ->
                        loadTaskEvidence(team, taskId)
                    }
                }
            }
        }
    }

    fun submitDailyUpdate(
        team: Team,
        existingUpdate: DailyUpdate?,
        date: String = IstTime.todayDate(),
        completedToday: String,
        workInProgress: String?,
        pendingTasks: String?,
        challenges: String?,
        blockers: String?,
        tomorrowPlan: String?,
        hoursWorked: Double,
        attachmentName: String? = null
    ) {
        runMutation(if (existingUpdate == null) "Daily update submitted" else "Daily update revised") {
            taskRepository.submitOrReviseDailyUpdate(
                team = team,
                existingUpdate = existingUpdate,
                memberName = currentActorName(),
                date = date,
                completedToday = completedToday,
                workInProgress = workInProgress,
                pendingTasks = pendingTasks,
                challenges = challenges,
                blockers = blockers,
                tomorrowPlan = tomorrowPlan,
                hoursWorked = hoursWorked,
                attachmentName = attachmentName
            )
        }
    }

    fun publishAnnouncement(
        team: Team,
        title: String,
        content: String,
        priority: AnnouncementPriority,
        pinned: Boolean,
        expiresAtDate: String?,
        attachmentName: String? = null
    ) {
        runMutation("Announcement published") {
            teamRepository.publishAnnouncement(
                team = team,
                title = title,
                content = content,
                priority = priority,
                pinned = pinned,
                expiresAtDate = expiresAtDate,
                attachmentName = attachmentName,
                authorName = currentActorName()
            )
        }
    }

    fun toggleAnnouncementPin(teamId: String, announcement: Announcement) {
        runMutation(null) {
            teamRepository.toggleAnnouncementPin(teamId, announcement.id, !announcement.pinned)
        }
    }

    fun markAnnouncementRead(teamId: String, announcement: Announcement) {
        viewModelScope.launch {
            teamRepository.markAnnouncementRead(teamId, announcement, currentUserId)
        }
    }

    fun deleteAnnouncement(teamId: String, announcementId: String) {
        runMutation("Announcement removed") {
            teamRepository.deleteAnnouncement(teamId, announcementId)
        }
    }

    fun markNotificationRead(teamId: String, notificationId: String) {
        viewModelScope.launch {
            teamRepository.markNotificationRead(teamId, notificationId)
        }
    }

    fun markAllNotificationsRead(teamId: String, notifications: List<TeamNotification>) {
        runMutation("All notifications marked read") {
            teamRepository.markAllNotificationsRead(teamId, notifications)
        }
    }

    fun deleteNotification(teamId: String, notificationId: String) {
        viewModelScope.launch {
            teamRepository.deleteNotification(teamId, notificationId)
        }
    }

    private data class PartialWorkspaceFive(
        val members: List<TeamMember>,
        val invites: List<TeamInvitation>,
        val tasks: List<TaskItem>,
        val updates: List<DailyUpdate>,
        val announcements: List<Announcement>
    )

    private data class PartialWorkspaceEnhancements(
        val assignments: List<TaskAssignment>,
        val reports: List<TeamReport>,
        val pointTransactions: List<PointTransaction>,
        val pointAdjustments: List<PointAdjustment>
    )

    private companion object {
        const val TAG = "TeamFlowVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

