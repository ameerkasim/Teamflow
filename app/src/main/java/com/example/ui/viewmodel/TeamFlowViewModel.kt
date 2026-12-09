package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UiState
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.local.WorkspacePreferences
import com.example.data.model.AccountStatus
import com.example.data.model.ActivityLog
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.ApprovalHistory
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateApprovalStatus
import com.example.data.model.DailyUpdateRevision
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.PointTransaction
import com.example.data.model.ReportType
import com.example.data.model.ScheduleStatus
import com.example.data.model.ScheduleTargetMode
import com.example.data.model.ScheduledTaskItem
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
import com.example.data.model.WorkPreviewItem
import com.example.data.model.JoinRequestStatus
import com.example.data.model.WorkspaceJoinRequest
import com.example.data.model.WorkspaceSharedFile
import com.example.data.model.WorkspaceType
import com.example.data.repository.GeneratedInvitationResult
import com.example.data.repository.ResolvedInvitePreview
import com.example.data.repository.TaskRepository
import com.example.data.repository.TeamRepository
import com.example.data.repository.recoverSharedFilesPermissionDenied
import com.example.util.AnalyticsCalculator
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.MemberPerformanceSnapshot
import com.example.util.PreparedAttachment
import com.example.util.TeamAnalyticsSnapshot
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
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
    val isOwner: Boolean = false,
    val currentUserRole: MemberRole = if (isAdmin) MemberRole.ADMIN else MemberRole.MEMBER,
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
    val pointAdjustments: List<PointAdjustment> = emptyList(),
    val joinRequests: List<WorkspaceJoinRequest> = emptyList(),
    val scheduledTasks: List<ScheduledTaskItem> = emptyList(),
    val sharedFiles: List<WorkspaceSharedFile> = emptyList()
) {
    val analytics: TeamAnalyticsSnapshot
        get() = AnalyticsCalculator.computeTeamAnalytics(members, tasks)

    val memberPerformance: List<MemberPerformanceSnapshot>
        get() = AnalyticsCalculator.computeMemberPerformance(members, tasks, dailyUpdates, approvalHistory)

    val unreadNotificationCount: Int
        get() = notifications.count { !it.read }

    val pendingJoinRequestsCount: Int
        get() = joinRequests.count { it.parsedStatus == JoinRequestStatus.PENDING }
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
    private val workspacePreferences: WorkspacePreferences,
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

    private val _latestGeneratedInvite = MutableStateFlow<GeneratedInvitationResult?>(null)
    val latestGeneratedInvite: StateFlow<GeneratedInvitationResult?> = _latestGeneratedInvite.asStateFlow()

    private val _pendingInvitePreview = MutableStateFlow<UiState<ResolvedInvitePreview>?>(null)
    val pendingInvitePreview: StateFlow<UiState<ResolvedInvitePreview>?> = _pendingInvitePreview.asStateFlow()

    // Cache of taskId -> submissions for Admin Submission Review queue
    private val _submittedTasksQueue = MutableStateFlow<Map<String, List<TaskSubmission>>>(emptyMap())
    val submittedTasksQueue: StateFlow<Map<String, List<TaskSubmission>>> = _submittedTasksQueue.asStateFlow()

    private val _workPreviewsState = MutableStateFlow<UiState<List<WorkPreviewItem>>>(UiState.Loading)
    val workPreviewsState: StateFlow<UiState<List<WorkPreviewItem>>> = _workPreviewsState.asStateFlow()

    private val _isInitializingWorkspace = MutableStateFlow(true)

    fun syncProfileOnSignIn(user: FirebaseUser) {
        syncProfileAndWorkspaceOnSignIn(user = user, autoCreatePersonalWorkspace = true)
    }

    fun syncProfileAndWorkspaceOnSignIn(
        user: FirebaseUser,
        autoCreatePersonalWorkspace: Boolean = true
    ) {
        viewModelScope.launch {
            _isInitializingWorkspace.value = true
            try {
                val res = teamRepository.ensureUserProfileAndPersonalWorkspace(
                    user = user,
                    autoCreatePersonalWorkspace = autoCreatePersonalWorkspace
                )
                res.onSuccess { ensuredTeamId ->
                    if (!ensuredTeamId.isNullOrBlank() && _selectedTeamId.value == null) {
                        val existingTeams = (teamsState.value as? UiState.Success)?.data.orEmpty()
                        val profileTeamId = (userProfileState.value as? UiState.Success)?.data?.activeTeamId
                        val cachedId = cachedActiveTeamIdFlow.firstOrNull()
                        if (existingTeams.isEmpty() || (profileTeamId.isNullOrBlank() && cachedId.isNullOrBlank())) {
                            persistSelectedTeamInternal(ensuredTeamId)
                        }
                    }
                }
            } finally {
                _isInitializingWorkspace.value = false
            }
        }
    }

    private val seenAttemptedKeys = mutableSetOf<String>()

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

    private val cachedActiveTeamIdFlow = workspacePreferences.observeActiveTeamId(currentUserId)

    val activeTeam: StateFlow<Team?> = combine(
        teamsState,
        userProfileState,
        cachedActiveTeamIdFlow,
        _selectedTeamId
    ) { teamsUi, profileUi, cachedId, manualId ->
        val teams = (teamsUi as? UiState.Success)?.data ?: emptyList()
        val profileTeamId = (profileUi as? UiState.Success)?.data?.activeTeamId
        val targetId = manualId ?: cachedId ?: profileTeamId
        teams.firstOrNull { it.id == targetId }
            ?: teams.firstOrNull { it.id == profileTeamId }
            ?: teams.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val appDownloadUrlState: StateFlow<String> = activeTeam
        .flatMapLatest { team ->
            if (team == null) {
                flowOf(InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL)
            } else {
                workspacePreferences.observeAppDownloadUrl(team.id)
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL
        )

    fun saveAppDownloadUrl(teamId: String, url: String) {
        viewModelScope.launch {
            workspacePreferences.saveAppDownloadUrl(teamId, url)
        }
    }

    val workspaceState: StateFlow<UiState<WorkspaceDataBundle?>> = activeTeam
        .flatMapLatest { team ->
            if (team == null) {
                combine(teamsState, _isInitializingWorkspace) { teamsUi, initializing ->
                    when {
                        teamsUi is UiState.Error -> UiState.Error(teamsUi.message)
                        teamsUi is UiState.Loading || initializing -> UiState.Loading
                        else -> UiState.Success(null)
                    }
                }
            } else {
                val isPrivileged = team.isPrivileged(currentUserId)
                val isOwner = team.isOwner(currentUserId)
                val userRole = team.roleFor(currentUserId)
                val workspaceAdminUid = team.adminUid

                val baseFlow = combine(
                    teamRepository.observeTeamMembers(team.id, currentUserId),
                    teamRepository.observeInvitations(team.id, workspaceAdminUid, isPrivileged, currentUserId, currentUserEmail),
                    taskRepository.observeTasks(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observeDailyUpdates(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    teamRepository.observeAnnouncements(team.id, workspaceAdminUid, isPrivileged, currentUserId)
                ) { members, invites, tasks, updates, announcements ->
                    PartialWorkspaceFive(members, invites, tasks, updates, announcements)
                }

                val secondaryFlow = combine(
                    teamRepository.observeNotifications(team.id, currentUserId),
                    teamRepository.observeActivityLogs(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observeApprovalHistory(team.id, workspaceAdminUid, isPrivileged, currentUserId)
                ) { notifications, logs, approvals ->
                    Triple(notifications, logs, approvals)
                }

                val tertiaryFlow = combine(
                    taskRepository.observeTeamTaskAssignments(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    teamRepository.observeReports(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observePointTransactions(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observePointAdjustments(team.id, workspaceAdminUid, isPrivileged, currentUserId),
                    teamRepository.observeJoinRequests(team.id, isPrivileged)
                ) { assignments, reports, pointTransactions, pointAdjustments, joinRequests ->
                    PartialWorkspaceEnhancements(
                        assignments = assignments,
                        reports = reports,
                        pointTransactions = pointTransactions,
                        pointAdjustments = pointAdjustments,
                        joinRequests = joinRequests
                    )
                }

                val scheduledTasksFlow = if (isPrivileged) {
                    taskRepository.observeScheduledTasks(team.id)
                } else {
                    flowOf(emptyList())
                }
                val sharedFilesFlow = teamRepository.observeSharedFiles(team.id, currentUserId)
                    .recoverSharedFilesPermissionDenied { err ->
                        Log.w(TAG, "Shared files unavailable due to permissions; continuing with empty list", err)
                    }

                combine(baseFlow, secondaryFlow, tertiaryFlow, scheduledTasksFlow, sharedFilesFlow) { part, sec, enh, scheduledTasks, sharedFiles ->
                    UiState.Success(
                        WorkspaceDataBundle(
                            team = team,
                            isAdmin = isPrivileged,
                            isOwner = isOwner,
                            currentUserRole = userRole,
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
                            pointAdjustments = enh.pointAdjustments,
                            joinRequests = enh.joinRequests,
                            scheduledTasks = scheduledTasks,
                            sharedFiles = sharedFiles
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
                val isPrivileged = team.isPrivileged(currentUserId)
                val workspaceAdminUid = team.adminUid
                combine(
                    taskRepository.observeTask(team.id, taskId, currentUserId),
                    taskRepository.observeSubmissions(team.id, taskId, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observeComments(team.id, taskId, workspaceAdminUid, isPrivileged, currentUserId),
                    taskRepository.observeAttachments(team.id, taskId, workspaceAdminUid, isPrivileged, currentUserId)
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
                    workspaceAdminUid = team.adminUid,
                    isPrivileged = team.isPrivileged(currentUserId),
                    currentUid = currentUserId
                ).catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing daily update revisions", root)
                    emit(emptyList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            teamsState.collect { ui ->
                when (ui) {
                    is UiState.Success -> {
                        val teams = ui.data
                        if (teams.isEmpty()) {
                            _workPreviewsState.value = UiState.Success(emptyList())
                        } else {
                            refreshWorkPreviews(teams)
                        }
                    }
                    is UiState.Error -> _workPreviewsState.value = UiState.Error(ui.message)
                    is UiState.Loading -> Unit
                }
            }
        }
    }

    fun refreshWorkPreviews(teamsOverride: List<Team>? = null) {
        val teams = teamsOverride ?: (teamsState.value as? UiState.Success)?.data ?: emptyList()
        if (teams.isEmpty()) {
            _workPreviewsState.value = UiState.Success(emptyList())
            return
        }
        viewModelScope.launch {
            if (_workPreviewsState.value !is UiState.Success) {
                _workPreviewsState.value = UiState.Loading
            }
            taskRepository.fetchWorkspaceWorkPreviews(teams, currentUserId)
                .onSuccess { items -> _workPreviewsState.value = UiState.Success(items) }
                .onFailure { err ->
                    val root = unwrapFirestoreError(err)
                    _workPreviewsState.value = UiState.Error(root.localizedMessage ?: "Failed to load work previews")
                }
        }
    }

    private fun resolveCachedTeam(teamId: String): Team? {
        val current = activeTeam.value
        if (current?.id == teamId) return current
        val allTeams = (teamsState.value as? UiState.Success)?.data.orEmpty()
        return allTeams.firstOrNull { it.id == teamId }
    }

    private suspend fun persistSelectedTeamInternal(teamId: String) {
        if (teamId.isBlank()) return
        _selectedTeamId.value = teamId
        workspacePreferences.saveActiveTeamId(currentUserId, teamId)
        teamRepository.persistActiveTeamId(currentUserId, teamId)
    }

    fun selectTeam(teamId: String) {
        _selectedTeamId.value = teamId
        viewModelScope.launch {
            persistSelectedTeamInternal(teamId)
        }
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

    fun clearLatestGeneratedInvite() {
        _latestGeneratedInvite.value = null
    }

    fun clearPendingInvitePreview() {
        _pendingInvitePreview.value = null
    }

    fun loadInvitationByToken(rawInput: String) {
        val token = InviteTokenHelper.extractTokenFromInput(rawInput)
        if (token.isNullOrBlank()) {
            _pendingInvitePreview.value = UiState.Error("Invalid invitation link or token.")
            return
        }
        viewModelScope.launch {
            _pendingInvitePreview.value = UiState.Loading
            teamRepository.lookupInvitationByToken(token, currentUserId, currentUserEmail)
                .onSuccess { preview ->
                    _pendingInvitePreview.value = UiState.Success(preview)
                }
                .onFailure { err ->
                    val unwrapped = unwrapFirestoreError(err)
                    val friendlyMsg = if (unwrapped is FirebaseFirestoreException &&
                        unwrapped.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ) {
                        "Unable to verify this workspace invitation right now. Please sign in or ask a workspace admin for a fresh shareable link."
                    } else {
                        err.localizedMessage ?: "Invitation link could not be loaded."
                    }
                    _pendingInvitePreview.value = UiState.Error(friendlyMsg)
                }
        }
    }

    fun acceptInvitationByToken(rawInput: String, onJoined: (String) -> Unit = {}) {
        val token = InviteTokenHelper.extractTokenFromInput(rawInput)
        if (token.isNullOrBlank()) {
            showFeedback("Invalid invitation token.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = teamRepository.acceptInvitationByToken(
                rawToken = token,
                userName = currentActorName(),
                userEmail = currentUserEmail,
                photoUrl = currentUserPhotoUrl
            )
            _isBusy.value = false
            result.onSuccess { joinedTeamId ->
                persistSelectedTeamInternal(joinedTeamId)
                _pendingInvitePreview.value = null
                _feedback.value = BannerFeedback("Joined workspace successfully")
                onJoined(joinedTeamId)
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to accept invitation", isError = true)
            }
        }
    }

    fun declineInvitationByToken(rawInput: String, onDeclined: () -> Unit = {}) {
        val token = InviteTokenHelper.extractTokenFromInput(rawInput)
        if (token.isNullOrBlank()) {
            showFeedback("Invalid invitation token.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = teamRepository.declineInvitationByToken(token, currentUserEmail)
            _isBusy.value = false
            result.onSuccess {
                _pendingInvitePreview.value = null
                _feedback.value = BannerFeedback("Invitation declined")
                onDeclined()
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to decline invitation", isError = true)
            }
        }
    }

    fun submitJoinRequest(rawInput: String, teamId: String, teamName: String) {
        val token = InviteTokenHelper.extractTokenFromInput(rawInput) ?: ""
        val tokenHash = if (token.isNotBlank()) InviteTokenHelper.hashToken(token) else ""
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.submitJoinRequest(
                tokenHash = tokenHash,
                teamId = teamId,
                teamName = teamName,
                applicantUid = currentUserId,
                applicantName = currentActorName(),
                applicantEmail = currentUserEmail,
                applicantPhotoUrl = currentUserPhotoUrl
            )
            _isBusy.value = false
            res.onSuccess {
                _feedback.value = BannerFeedback("Request to join $teamName submitted! Awaiting Admin approval.")
                if (token.isNotBlank()) {
                    loadInvitationByToken(token)
                }
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to submit join request", isError = true)
            }
        }
    }

    fun approveJoinRequest(team: Team, request: WorkspaceJoinRequest) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.approveJoinRequest(
                team = team,
                request = request,
                adminUid = currentUserId,
                adminName = currentActorName()
            )
            _isBusy.value = false
            res.onSuccess {
                _feedback.value = BannerFeedback("${request.applicantName} was accepted into ${team.name}")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to accept request", isError = true)
            }
        }
    }

    fun rejectJoinRequest(team: Team, request: WorkspaceJoinRequest, note: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.rejectJoinRequest(
                team = team,
                request = request,
                adminUid = currentUserId,
                adminName = currentActorName(),
                reviewNote = note
            )
            _isBusy.value = false
            res.onSuccess {
                _feedback.value = BannerFeedback("Declined join request for ${request.applicantName}")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to decline request", isError = true)
            }
        }
    }

    fun generateShareableWorkspaceInvite(team: Team, expiresInDays: Long = 30L) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.generateShareableWorkspaceInviteLink(
                team = team,
                expiresInDays = expiresInDays,
                actorName = currentActorName()
            )
            _isBusy.value = false
            res.onSuccess { generated ->
                _latestGeneratedInvite.value = generated
                _feedback.value = BannerFeedback("Workspace invitation link generated successfully")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to generate link", isError = true)
            }
        }
    }

    fun revokeShareableWorkspaceInvite(team: Team, tokenHash: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.revokeShareableWorkspaceInviteLink(
                team = team,
                tokenHash = tokenHash,
                actorName = currentActorName()
            )
            _isBusy.value = false
            res.onSuccess {
                if (_latestGeneratedInvite.value?.invitation?.tokenHash == tokenHash) {
                    _latestGeneratedInvite.value = null
                }
                _feedback.value = BannerFeedback("Workspace invitation link revoked")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to revoke link", isError = true)
            }
        }
    }

    fun refreshSubmittedQueue(team: Team, tasks: List<TaskItem>) {
        val isPrivileged = team.isPrivileged(currentUserId)
        val submitted = tasks.filter { it.parsedStatus == TaskStatus.SUBMITTED && !it.archived }
        if (submitted.isEmpty()) {
            _submittedTasksQueue.value = emptyMap()
            return
        }
        viewModelScope.launch {
            val map = mutableMapOf<String, List<TaskSubmission>>()
            for (task in submitted) {
                map[task.id] = taskRepository.fetchSubmissionsForTask(
                    teamId = team.id,
                    taskId = task.id,
                    workspaceAdminUid = team.adminUid,
                    isPrivileged = isPrivileged,
                    currentUid = currentUserId
                )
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
        val isPrivileged = team.isPrivileged(currentUserId)
        viewModelScope.launch {
            val subs = taskRepository.fetchSubmissionsForTask(
                teamId = team.id,
                taskId = taskId,
                workspaceAdminUid = team.adminUid,
                isPrivileged = isPrivileged,
                currentUid = currentUserId
            )
            val atts = runCatching {
                taskRepository.observeAttachments(
                    teamId = team.id,
                    taskId = taskId,
                    workspaceAdminUid = team.adminUid,
                    isPrivileged = isPrivileged,
                    currentUid = currentUserId
                ).firstOrNull().orEmpty()
            }.getOrDefault(emptyList())
            _taskEvidenceSubmissions.value = _taskEvidenceSubmissions.value + (taskId to subs)
            _taskEvidenceAttachments.value = _taskEvidenceAttachments.value + (taskId to atts)
        }
    }

    private fun currentActorName(): String {
        val profileName = (userProfileState.value as? UiState.Success)?.data?.displayName
        return TeamRepository.resolveEffectiveDisplayName(
            profileDisplayName = profileName,
            authDisplayName = currentUserDisplayName,
            email = currentUserEmail
        )
    }

    private inline fun <T> runMutation(
        successMessage: String? = null,
        noinline onResult: ((Result<T>) -> Unit)? = null,
        crossinline block: suspend () -> Result<T>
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
            onResult?.invoke(result)
        }
    }

    fun createWorkspace(
        name: String,
        description: String?,
        weeklyTargetHours: Long,
        workspaceType: WorkspaceType = WorkspaceType.CLASS
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.createWorkspace(
                name = name,
                description = description,
                weeklyTargetHours = weeklyTargetHours,
                creatorName = currentActorName(),
                creatorEmail = currentUserEmail,
                creatorPhotoUrl = currentUserPhotoUrl,
                workspaceType = workspaceType
            )
            _isBusy.value = false
            res.onSuccess { id ->
                persistSelectedTeamInternal(id)
                _feedback.value = BannerFeedback("Workspace \"$name\" created")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to create workspace", isError = true)
            }
        }
    }

    fun uploadSharedFile(team: Team, attachment: PreparedAttachment, description: String? = null) {
        runMutation("Uploaded ${attachment.fileName} to Shared Files") {
            teamRepository.uploadSharedFile(
                team = team,
                prepared = attachment,
                description = description,
                uploaderName = currentActorName()
            )
        }
    }

    fun deleteSharedFile(team: Team, file: WorkspaceSharedFile) {
        runMutation("Removed ${file.fileName}") {
            teamRepository.deleteSharedFile(
                team = team,
                file = file,
                actorName = currentActorName()
            )
        }
    }

    fun acceptInvitation(team: Team) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.acceptTeamInvitation(
                team = team,
                userName = currentActorName(),
                userEmail = currentUserEmail,
                photoUrl = currentUserPhotoUrl
            )
            _isBusy.value = false
            res.onSuccess {
                persistSelectedTeamInternal(team.id)
                _feedback.value = BannerFeedback("Joined ${team.name}")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to join workspace", isError = true)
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

    fun generateInvitation(
        team: Team,
        email: String,
        invitedName: String,
        role: MemberRole = MemberRole.MEMBER,
        expiresInDays: Long = InviteTokenHelper.DEFAULT_EXPIRY_DAYS
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.generateInvitation(
                team = team,
                email = email,
                invitedName = invitedName,
                role = role,
                expiresInDays = expiresInDays,
                invitedByName = currentActorName()
            )
            _isBusy.value = false
            res.onSuccess { generated ->
                _latestGeneratedInvite.value = generated
                _feedback.value = BannerFeedback("Invitation link generated for ${generated.invitation.email}")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to generate invitation", isError = true)
            }
        }
    }

    fun refreshInvitation(
        team: Team,
        invitation: TeamInvitation,
        expiresInDays: Long = InviteTokenHelper.DEFAULT_EXPIRY_DAYS
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.refreshInvitation(
                team = team,
                invitation = invitation,
                expiresInDays = expiresInDays,
                actorName = currentActorName()
            )
            _isBusy.value = false
            res.onSuccess { generated ->
                _latestGeneratedInvite.value = generated
                _feedback.value = BannerFeedback("Invitation link refreshed for ${invitation.email}")
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to refresh invitation", isError = true)
            }
        }
    }

    fun revokeInvitation(team: Team, invitation: TeamInvitation) {
        runMutation("Invitation revoked") {
            teamRepository.revokeInvitation(team, invitation, currentActorName())
        }
    }

    fun deleteInvitationRecord(team: Team, invitation: TeamInvitation) {
        runMutation("Invitation deleted") {
            teamRepository.deleteInvitationRecord(team, invitation, currentActorName())
        }
    }

    fun clearInvitationHistory(team: Team, invitations: List<TeamInvitation>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.clearInvitationHistory(team, invitations, currentActorName())
            _isBusy.value = false
            res.onSuccess { removedCount ->
                val msg = if (removedCount == 0) {
                    "No expired or completed invitations to clear."
                } else {
                    "Cleared $removedCount historical invitation record(s)"
                }
                _feedback.value = BannerFeedback(msg)
            }.onFailure { err ->
                _feedback.value = BannerFeedback(err.localizedMessage ?: "Failed to clear invitation history", isError = true)
            }
        }
    }

    fun updateMemberRole(team: Team, member: TeamMember, newRole: MemberRole) {
        runMutation("${member.displayName} updated to ${newRole.label}") {
            teamRepository.updateMemberRole(team, member, newRole, currentActorName())
        }
    }

    fun transferOwnership(team: Team, targetMember: TeamMember) {
        runMutation("Ownership transferred to ${targetMember.displayName}") {
            teamRepository.transferOwnership(team, targetMember, currentActorName())
        }
    }

    fun setMemberStatus(team: Team, memberUid: String, status: AccountStatus) {
        runMutation("Member marked ${status.label}") {
            teamRepository.updateMemberAccountStatus(team, memberUid, status, currentActorName())
        }
    }

    fun permanentlyDeleteMember(team: Team, member: TeamMember) {
        runMutation("Successfully Removed Member") {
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
        team: Team,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean,
        workspaceType: WorkspaceType = team.parsedWorkspaceType
    ) {
        runMutation("Workspace settings updated") {
            teamRepository.updateTeamSettings(
                team = team,
                name = name,
                description = description,
                timezone = timezone,
                weeklyTargetHours = weeklyTargetHours,
                allowSelfRevision = allowSelfRevision,
                actorName = currentActorName(),
                workspaceType = workspaceType
            )
        }
    }

    fun deleteWorkspace(team: Team) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = teamRepository.deleteWorkspace(team = team, actorName = currentActorName())
            res.onSuccess { nextTeamId ->
                workspacePreferences.saveAppDownloadUrl(team.id, null)
                taskRepository.clearCachedTasksForTeam(team.id)
                workspacePreferences.saveActiveTeamId(currentUserId, nextTeamId)
                _selectedTeamId.value = nextTeamId
                _selectedTaskId.value = null
                _selectedDailyUpdateId.value = null
                _submittedTasksQueue.value = emptyMap()
                _isBusy.value = false
                _feedback.value = BannerFeedback("Workspace \"${team.name}\" deleted")
            }.onFailure { err ->
                _isBusy.value = false
                _feedback.value = BannerFeedback(
                    err.localizedMessage ?: "Failed to delete workspace",
                    isError = true
                )
            }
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
        estimatedHours: Double,
        maxPointsOverride: Double? = null,
        pendingDescriptionImageUris: List<Uri> = emptyList(),
        pendingReferenceFiles: List<PreparedAttachment> = emptyList(),
        startTime: String = IstTime.nowTime(),
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        runMutation("Task created successfully!", onResult = onResult) {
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
                createdByName = currentActorName(),
                maxPointsOverride = maxPointsOverride,
                pendingDescriptionImageUris = pendingDescriptionImageUris,
                pendingReferenceFiles = pendingReferenceFiles,
                startTime = startTime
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
        estimatedHours: Double,
        maxPointsOverride: Double? = null,
        existingDescriptionImageUrls: List<String> = task.descriptionImageUrls,
        pendingDescriptionImageUris: List<Uri> = emptyList(),
        pendingReferenceFiles: List<PreparedAttachment> = emptyList(),
        startTime: String = task.startTime ?: IstTime.nowTime(),
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        runMutation("Task updated", onResult = onResult) {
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
                actorName = currentActorName(),
                team = resolveCachedTeam(task.teamId),
                maxPointsOverride = maxPointsOverride,
                existingDescriptionImageUrls = existingDescriptionImageUrls,
                pendingDescriptionImageUris = pendingDescriptionImageUris,
                pendingReferenceFiles = pendingReferenceFiles,
                startTime = startTime
            )
        }
    }

    fun attachDescriptionImage(task: TaskItem, imageUri: Uri) {
        runMutation("Photo attached to task description") {
            taskRepository.addDescriptionImage(
                task = task,
                imageUri = imageUri,
                actorName = currentActorName(),
                team = resolveCachedTeam(task.teamId)
            )
        }
    }

    fun removeDescriptionImage(task: TaskItem, imageUrl: String) {
        runMutation("Photo removed from task description") {
            taskRepository.removeDescriptionImage(
                task = task,
                imageUrl = imageUrl,
                actorName = currentActorName(),
                team = resolveCachedTeam(task.teamId)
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

    fun markTaskSeenIfAssignee(task: TaskItem, isAdmin: Boolean) {
        val uid = currentUserId
        if (isAdmin || uid.isBlank() || uid !in task.assigneeUids) return
        val key = "${task.teamId}:${task.id}:$uid"
        if (!seenAttemptedKeys.add(key)) return
        viewModelScope.launch {
            taskRepository.markTaskSeen(task).onFailure {
                seenAttemptedKeys.remove(key)
            }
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
        attachment: PreparedAttachment? = null,
        attachments: List<PreparedAttachment> = emptyList(),
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        runMutation("Work submitted for admin review", onResult = onResult) {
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
                val allAttachments = (listOfNotNull(attachment) + attachments)
                    .distinctBy { it.fileName to it.sizeBytes }
                for (att in allAttachments) {
                    taskRepository.addAttachment(
                        task = task,
                        uploaderName = currentActorName(),
                        fileName = att.fileName,
                        mimeType = att.mimeType,
                        sizeBytes = att.sizeBytes,
                        previewBase64 = att.previewBase64,
                        submissionId = subId,
                        localFile = att.localFile,
                        isReferenceDoc = false
                    )
                }
                activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                    loadTaskEvidence(team, task.id)
                }
                refreshWorkPreviews()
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
        adjustmentReason: String? = null,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        runMutation("Submission marked ${decision.label}", onResult = onResult) {
            taskRepository.reviewSubmission(
                task = task,
                submission = submission,
                decision = decision,
                feedback = feedback,
                reviewerName = currentActorName(),
                manualAdjustedPoints = manualAdjustedPoints,
                adjustmentReason = adjustmentReason,
                team = resolveCachedTeam(task.teamId)
            ).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                        loadTaskEvidence(team, task.id)
                    }
                    refreshWorkPreviews()
                }
            }
        }
    }

    fun saveSubmissionObtainedMarks(
        task: TaskItem,
        submission: TaskSubmission,
        obtainedMarks: Double,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        runMutation("Marks saved (pending approval)", onResult = onResult) {
            taskRepository.saveSubmissionObtainedMarks(
                task = task,
                submission = submission,
                obtainedMarks = obtainedMarks,
                actorName = currentActorName(),
                team = resolveCachedTeam(task.teamId)
            ).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                        loadTaskEvidence(team, task.id)
                    }
                    refreshWorkPreviews()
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

    fun adjustLeaderboardMemberPoints(
        team: Team,
        member: TeamMember,
        deltaPoints: Double,
        reason: String
    ) {
        val sign = if (deltaPoints >= 0.0) "+" else ""
        runMutation("Leaderboard points ($sign$deltaPoints) updated for ${member.displayName}") {
            taskRepository.adjustLeaderboardMemberPoints(
                team = team,
                member = member,
                deltaPoints = deltaPoints,
                reason = reason,
                actorName = currentActorName()
            )
        }
    }

    fun archiveTask(task: TaskItem, archived: Boolean) {
        runMutation(if (archived) "Task archived" else "Task restored") {
            taskRepository.archiveTask(task, archived, currentActorName(), resolveCachedTeam(task.teamId))
        }
    }

    fun cancelTask(task: TaskItem, reason: String) {
        runMutation("Task cancelled") {
            taskRepository.cancelTask(task, reason, currentActorName(), resolveCachedTeam(task.teamId))
        }
    }

    fun deleteTask(task: TaskItem) {
        runMutation("Task deleted") {
            taskRepository.deleteTask(task, currentActorName(), resolveCachedTeam(task.teamId))
        }
    }

    fun createScheduledTask(
        scheduledTask: ScheduledTaskItem,
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        runMutation(
            "Task scheduled for ${scheduledTask.scheduledPublishDate} ${scheduledTask.scheduledPublishTime} IST",
            onResult = onResult
        ) {
            taskRepository.createScheduledTask(scheduledTask)
        }
    }

    fun rescheduleTask(
        teamId: String,
        scheduleId: String,
        newDate: String,
        newTime: String,
        newMillis: Long
    ) {
        runMutation("Task rescheduled to $newDate $newTime IST") {
            taskRepository.rescheduleTask(teamId, scheduleId, newDate, newTime, newMillis)
        }
    }

    fun cancelScheduledTask(teamId: String, scheduleId: String, taskTitle: String? = null) {
        runMutation("Scheduled task cancelled") {
            taskRepository.cancelScheduledTask(teamId, scheduleId, taskTitle)
        }
    }

    fun deleteScheduledTask(teamId: String, scheduleId: String) {
        runMutation("Scheduled task deleted") {
            taskRepository.deleteScheduledTask(teamId, scheduleId)
        }
    }

    fun publishScheduledTaskNow(teamId: String, scheduleId: String) {
        runMutation("Scheduled task published & assigned") {
            taskRepository.publishScheduledTaskNow(teamId, scheduleId)
        }
    }

    fun checkDueScheduledTaskReminders(teamId: String, scheduledTasks: List<ScheduledTaskItem>) {
        if (teamId.isBlank() || scheduledTasks.isEmpty()) return
        viewModelScope.launch {
            taskRepository.checkAndSendAdminRemindersForDueScheduledTasks(teamId, scheduledTasks)
        }
    }

    fun addComment(task: TaskItem, isAdmin: Boolean, body: String) {
        val role = resolveCachedTeam(task.teamId)?.roleFor(currentUserId)
            ?: if (isAdmin) MemberRole.ADMIN else MemberRole.MEMBER
        runMutation(null) {
            taskRepository.addComment(
                task = task,
                authorName = currentActorName(),
                authorRole = role,
                body = body
            )
        }
    }

    fun uploadTaskAttachment(
        task: TaskItem,
        attachment: PreparedAttachment,
        isReferenceDoc: Boolean = false
    ) {
        runMutation("Attached ${attachment.fileName}") {
            taskRepository.addAttachment(
                task = task,
                uploaderName = currentActorName(),
                fileName = attachment.fileName,
                mimeType = attachment.mimeType,
                sizeBytes = attachment.sizeBytes,
                previewBase64 = attachment.previewBase64,
                localFile = attachment.localFile,
                isReferenceDoc = isReferenceDoc
            ).also { res ->
                res.onSuccess {
                    activeTeam.value?.takeIf { it.id == task.teamId }?.let { team ->
                        loadTaskEvidence(team, task.id)
                    }
                }
            }
        }
    }

    fun uploadVoiceMemo(task: TaskItem, audioUri: Uri, fileName: String = "voice_memo_${System.currentTimeMillis()}.3gp") {
        runMutation("Voice memo uploaded successfully") {
            taskRepository.uploadVoiceMemoAttachment(
                task = task,
                localAudioUri = audioUri,
                uploaderName = currentActorName(),
                fileName = fileName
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
        attachmentName: String? = null,
        attachment: PreparedAttachment? = null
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
                attachmentName = attachmentName,
                attachment = attachment
            )
        }
    }

    fun reviewDailyUpdate(
        team: Team,
        update: DailyUpdate,
        decision: DailyUpdateApprovalStatus,
        feedback: String
    ) {
        val label = if (decision == DailyUpdateApprovalStatus.APPROVED) "approved" else "marked for revision"
        runMutation("Daily update $label") {
            taskRepository.reviewDailyUpdate(
                team = team,
                update = update,
                decision = decision,
                feedback = feedback,
                reviewerName = currentActorName()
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
        val pointAdjustments: List<PointAdjustment>,
        val joinRequests: List<WorkspaceJoinRequest> = emptyList()
    )

    private companion object {
        const val TAG = "TeamFlowVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
