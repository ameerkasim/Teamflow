package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.auth.onGoogleSignInClicked
import com.example.data.auth.signOut
import com.example.data.firebase.UiState
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.local.WorkspacePreferences
import com.example.data.model.TaskStatus
import com.example.data.model.WorkPreviewItem
import com.example.data.repository.GeneratedInvitationResult
import com.example.data.repository.ResolvedInvitePreview
import com.example.data.repository.TaskRepository
import com.example.data.repository.TeamRepository
import com.example.notifications.FcmPayloadParser
import com.example.notifications.FcmTokenManager
import com.example.notifications.NotificationDestination
import com.example.notifications.NotificationNavigationTarget
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.ui.components.AppUpdateCoordinator
import com.example.ui.components.DailyUpdateDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.OfflineBanner
import com.example.ui.components.PeachPinkBrush
import com.example.ui.components.TaskEditorDialog
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnnouncementsScreen
import com.example.ui.screens.ApprovalsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DailyUpdatesScreen
import com.example.ui.screens.InvitationAcceptScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.MemberDashboardScreen
import com.example.ui.screens.MemberPortfolioScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TaskCategoryScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.TeamManagementScreen
import com.example.ui.screens.WorkPreviewScreen
import com.example.ui.screens.WorkspaceOnboardingScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.TeamFlowViewModel
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.LocalNotificationHelper
import com.example.util.NetworkMonitor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class AdminNavSection(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Outlined.Dashboard),
    TASKS("Tasks", Icons.AutoMirrored.Outlined.Assignment),
    TASK_CATEGORY("Task Category", Icons.Outlined.Category),
    APPROVALS("Approvals", Icons.AutoMirrored.Outlined.FactCheck),
    WORK_PREVIEW("Work Preview", Icons.Outlined.Preview),
    LEADERBOARD("Leaderboard", Icons.Outlined.EmojiEvents),
    UPDATES("Daily Updates", Icons.Outlined.EditCalendar),
    TEAM("Team", Icons.Outlined.Group),
    WORKSPACE("Workspace", Icons.Outlined.Apartment),
    REPORTS("Reports", Icons.Outlined.Assessment),
    ANNOUNCEMENTS("Announcements", Icons.Outlined.Campaign),
    NOTIFICATIONS("Notifications", Icons.Outlined.Notifications),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

enum class MemberNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Dashboard),
    TASKS("Tasks", Icons.AutoMirrored.Outlined.Assignment),
    WORK_PREVIEW("Preview", Icons.Outlined.Preview),
    UPDATES("Updates", Icons.Outlined.EditCalendar),
    ALERTS("Alerts", Icons.Outlined.Notifications),
    PROFILE("Profile", Icons.Outlined.Person)
}

@Composable
fun TeamFlowApp(
    pendingInviteToken: String? = null,
    onSetPendingInviteToken: (String) -> Unit = {},
    onConsumeInviteToken: () -> Unit = {},
    pendingNotificationTarget: NotificationNavigationTarget? = null,
    onConsumeNotificationTarget: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

    LaunchedEffect(Unit) {
        LocalNotificationHelper.ensureChannels(context)
        if (!autoSignInChecked) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true },
                scope = scope
            )
        }
    }

    AppUpdateCoordinator()

    if (!autoSignInChecked && currentUser == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                    contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("loading_brand_logo")
                )
                CircularProgressIndicator(color = PrimaryBlack)
                Text(
                    "Opening ISSAC TEAM TASK MANAGEMENT...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
                )
            }
        }
        return
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        if (!pendingInviteToken.isNullOrBlank()) {
            UnauthenticatedInviteFlow(
                pendingInviteToken = pendingInviteToken,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onClose = onConsumeInviteToken
            )
        } else {
            AuthScreen(
                hasPendingInvite = false,
                onAuthSuccess = { autoSignInChecked = true }
            )
        }
    } else {
        // Keyed by UID so switching Google accounts resets ViewModel state cleanly
        androidx.compose.runtime.key(signedInUser.uid) {
            AuthenticatedTeamFlowShell(
                user = signedInUser,
                pendingInviteToken = pendingInviteToken,
                onSetPendingInviteToken = onSetPendingInviteToken,
                onConsumeInviteToken = onConsumeInviteToken,
                pendingNotificationTarget = pendingNotificationTarget,
                onConsumeNotificationTarget = onConsumeNotificationTarget,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        context = context
                    )
                }
            )
        }
    }
}

@Composable
private fun UnauthenticatedInviteFlow(
    pendingInviteToken: String,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val teamRepository = remember(context) { TeamRepository(context.applicationContext) }
    var previewState by remember(pendingInviteToken) {
        mutableStateOf<UiState<ResolvedInvitePreview>>(UiState.Loading)
    }
    var retryNonce by remember { mutableIntStateOf(0) }
    var isSigningIn by remember { mutableStateOf(false) }

    LaunchedEffect(pendingInviteToken, retryNonce) {
        previewState = UiState.Loading
        teamRepository.lookupInvitationByToken(
            rawToken = pendingInviteToken,
            currentUid = "",
            currentEmail = ""
        ).onSuccess { preview ->
            previewState = UiState.Success(preview)
        }.onFailure { err ->
            val unwrapped = unwrapFirestoreError(err)
            val msg = if (unwrapped is FirebaseFirestoreException &&
                unwrapped.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                "Sign in with Google to verify and preview this workspace invitation."
            } else {
                err.localizedMessage ?: "Invitation link could not be loaded."
            }
            previewState = UiState.Error(msg)
        }
    }

    InvitationAcceptScreen(
        previewState = previewState,
        currentUserEmail = "",
        isBusy = isSigningIn,
        isAuthenticated = false,
        onSignInToJoin = {
            isSigningIn = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isSigningIn = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isSigningIn = false
                    previewState = UiState.Error(msg)
                },
                onAuthCancelled = {
                    isSigningIn = false
                },
                scope = scope
            )
        },
        onRetry = { retryNonce++ },
        onAccept = {},
        onDecline = {},
        onOpenWorkspace = {},
        onSwitchAccount = {},
        onClose = onClose
    )
}

@Composable
private fun AuthenticatedTeamFlowShell(
    user: FirebaseUser,
    pendingInviteToken: String?,
    onSetPendingInviteToken: (String) -> Unit,
    onConsumeInviteToken: () -> Unit,
    pendingNotificationTarget: NotificationNavigationTarget?,
    onConsumeNotificationTarget: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: TeamFlowViewModel = viewModel(
        key = user.uid,
        factory = remember(user.uid) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val teamRepo = TeamRepository(appContext)
                    val taskRepo = TaskRepository(appContext)
                    val workspacePrefs = WorkspacePreferences(appContext)
                    return TeamFlowViewModel(
                        teamRepository = teamRepo,
                        taskRepository = taskRepo,
                        workspacePreferences = workspacePrefs,
                        currentUserId = user.uid,
                        currentUserEmail = user.email.orEmpty(),
                        currentUserDisplayName = user.displayName.orEmpty(),
                        currentUserPhotoUrl = user.photoUrl?.toString()
                    ) as T
                }
            }
        }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    var notificationPrompted by rememberSaveable(user.uid) { mutableStateOf(false) }

    val isOnline by NetworkMonitor.observeIsOnline(context)
        .collectAsStateWithLifecycle(initialValue = true)
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val teamsState by viewModel.teamsState.collectAsStateWithLifecycle()

    var hasEnsuredProfile by rememberSaveable(user.uid) { mutableStateOf(false) }
    var hasAutoWorkspaceChecked by rememberSaveable(user.uid) { mutableStateOf(false) }
    LaunchedEffect(user.uid, pendingInviteToken, teamsState) {
        val currentTeams = (teamsState as? UiState.Success)?.data
        val hasPendingToken = !pendingInviteToken.isNullOrBlank()
        if (!hasPendingToken) {
            if (!hasAutoWorkspaceChecked && (currentTeams == null || currentTeams.isEmpty())) {
                hasEnsuredProfile = true
                hasAutoWorkspaceChecked = true
                viewModel.syncProfileAndWorkspaceOnSignIn(
                    user = user,
                    autoCreatePersonalWorkspace = true
                )
            } else if (!currentTeams.isNullOrEmpty()) {
                hasEnsuredProfile = true
                hasAutoWorkspaceChecked = true
            }
        } else if (!hasEnsuredProfile) {
            hasEnsuredProfile = true
            viewModel.syncProfileAndWorkspaceOnSignIn(
                user = user,
                autoCreatePersonalWorkspace = false
            )
        }
    }
    val pendingInvites by viewModel.pendingInvitesState.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val taskDetailState by viewModel.taskDetailState.collectAsStateWithLifecycle()
    val revisionsState by viewModel.dailyUpdateRevisionsState.collectAsStateWithLifecycle()
    val submittedQueue by viewModel.submittedTasksQueue.collectAsStateWithLifecycle()
    val workPreviewsState by viewModel.workPreviewsState.collectAsStateWithLifecycle()
    val taskEvidenceSubmissions by viewModel.taskEvidenceSubmissions.collectAsStateWithLifecycle()
    val taskEvidenceAttachments by viewModel.taskEvidenceAttachments.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val latestGeneratedInvite by viewModel.latestGeneratedInvite.collectAsStateWithLifecycle()
    val pendingInvitePreview by viewModel.pendingInvitePreview.collectAsStateWithLifecycle()
    val appDownloadUrl by viewModel.appDownloadUrlState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(current.message)
        viewModel.clearFeedback()
    }

    LaunchedEffect(pendingInviteToken, user.uid) {
        if (!pendingInviteToken.isNullOrBlank()) {
            viewModel.loadInvitationByToken(pendingInviteToken)
        }
    }

    val profile = (userProfileState as? UiState.Success)?.data
    val teams = (teamsState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(user.uid, profile?.notificationsEnabled) {
        val enabled = profile?.notificationsEnabled ?: true
        val prefs = WorkspacePreferences(context)
        val alreadyPrompted = notificationPrompted || prefs.hasPromptedNotificationPermission(user.uid)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !alreadyPrompted &&
            enabled &&
            !LocalNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPrompted = true
            prefs.markNotificationPermissionPrompted(user.uid)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        FcmTokenManager.syncCurrentToken(context, enabled)
        if (profile != null) {
            FcmTokenManager.updateNotificationsPreference(context, user.uid, profile.notificationsEnabled)
        }
    }
    val effectiveName = TeamRepository.resolveEffectiveDisplayName(
        profileDisplayName = profile?.displayName,
        authDisplayName = user.displayName,
        email = profile?.email?.takeIf { it.isNotBlank() } ?: user.email
    )
    val effectiveEmail = profile?.email?.takeIf { it.isNotBlank() } ?: user.email.orEmpty()

    if (!pendingInviteToken.isNullOrBlank()) {
        InvitationAcceptScreen(
            previewState = pendingInvitePreview,
            currentUserEmail = effectiveEmail,
            isBusy = isBusy,
            onRetry = { viewModel.loadInvitationByToken(pendingInviteToken) },
            onAccept = {
                viewModel.acceptInvitationByToken(pendingInviteToken) {
                    onConsumeInviteToken()
                }
            },
            onDecline = {
                viewModel.declineInvitationByToken(pendingInviteToken) {
                    onConsumeInviteToken()
                }
            },
            onSubmitJoinRequest = { teamId, teamName ->
                viewModel.submitJoinRequest(pendingInviteToken, teamId, teamName)
            },
            onOpenWorkspace = { teamId ->
                viewModel.selectTeam(teamId)
                viewModel.clearPendingInvitePreview()
                onConsumeInviteToken()
            },
            onSwitchAccount = onSignOut,
            onClose = {
                viewModel.clearPendingInvitePreview()
                onConsumeInviteToken()
            }
        )
        return
    }

    when (val ws = workspaceState) {
        is UiState.Loading -> {
            Scaffold(
                containerColor = SoftBackground,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite,
                            shape = TeamFlowButtonShape
                        )
                    }
                }
            ) { innerPadding ->
                Column(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
                    OfflineBanner(isOnline = isOnline)
                    LoadingSkeletonList(count = 4)
                }
            }
        }

        is UiState.Error -> {
            Scaffold(
                containerColor = SoftBackground,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite,
                            shape = TeamFlowButtonShape
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier.padding(innerPadding).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OfflineBanner(isOnline = isOnline)
                    ErrorStateCard(message = ws.message)
                }
            }
        }

        is UiState.Success -> {
            val bundle = ws.data
            if (bundle == null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OfflineBanner(isOnline = isOnline)
                    WorkspaceOnboardingScreen(
                        userName = effectiveName,
                        userEmail = effectiveEmail,
                        pendingInvites = pendingInvites,
                        isBusy = isBusy,
                        onAcceptInvite = { viewModel.acceptInvitation(it) },
                        onJoinByToken = onSetPendingInviteToken,
                        onCreateWorkspace = { name, desc, hrs ->
                            viewModel.createWorkspace(name, desc, hrs)
                        },
                        onSignOut = onSignOut
                    )
                }
            } else {
                WorkspaceMainScaffold(
                    bundle = bundle,
                    viewModel = viewModel,
                    profile = profile,
                    effectiveName = effectiveName,
                    effectiveEmail = effectiveEmail,
                    photoUrl = profile?.photoUrl ?: user.photoUrl?.toString(),
                    teams = teams,
                    pendingInvites = pendingInvites,
                    isOnline = isOnline,
                    isBusy = isBusy,
                    latestGeneratedInvite = latestGeneratedInvite,
                    appDownloadUrl = appDownloadUrl,
                    taskDetailState = taskDetailState,
                    revisionsState = revisionsState,
                    submittedQueue = submittedQueue,
                    workPreviewsState = workPreviewsState,
                    taskEvidenceSubmissions = taskEvidenceSubmissions,
                    taskEvidenceAttachments = taskEvidenceAttachments,
                    snackbarHostState = snackbarHostState,
                    pendingNotificationTarget = pendingNotificationTarget,
                    onConsumeNotificationTarget = onConsumeNotificationTarget,
                    onJoinByToken = onSetPendingInviteToken,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspaceMainScaffold(
    bundle: WorkspaceDataBundle,
    viewModel: TeamFlowViewModel,
    profile: com.example.data.model.UserProfile?,
    effectiveName: String,
    effectiveEmail: String,
    photoUrl: String?,
    teams: List<com.example.data.model.Team>,
    pendingInvites: List<com.example.data.model.Team>,
    isOnline: Boolean,
    isBusy: Boolean,
    latestGeneratedInvite: GeneratedInvitationResult?,
    appDownloadUrl: String,
    taskDetailState: UiState<com.example.ui.viewmodel.TaskDetailBundle>,
    revisionsState: List<com.example.data.model.DailyUpdateRevision>,
    submittedQueue: Map<String, List<com.example.data.model.TaskSubmission>>,
    workPreviewsState: UiState<List<WorkPreviewItem>>,
    taskEvidenceSubmissions: Map<String, List<com.example.data.model.TaskSubmission>>,
    taskEvidenceAttachments: Map<String, List<com.example.data.model.TaskAttachment>>,
    snackbarHostState: SnackbarHostState,
    pendingNotificationTarget: NotificationNavigationTarget?,
    onConsumeNotificationTarget: () -> Unit,
    onJoinByToken: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTaskId by rememberSaveable(bundle.team.id) { mutableStateOf<String?>(null) }
    var adminSection by rememberSaveable(bundle.team.id) { mutableStateOf(AdminNavSection.DASHBOARD) }
    var tasksShowScheduledTab by rememberSaveable(bundle.team.id) { mutableStateOf(false) }
    var adminTeamTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(0) }
    var memberTab by rememberSaveable(bundle.team.id) { mutableStateOf(MemberNavTab.HOME) }
    var memberAlertsSubTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(0) } // 0 = Notifications, 1 = Announcements
    var memberProfileSubTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(0) } // 0 = Profile & Settings, 1 = Portfolio, 2 = My Reports
    var showMemberLeaderboard by rememberSaveable(bundle.team.id) { mutableStateOf(false) }
    var showMemberWorkspace by rememberSaveable(bundle.team.id) { mutableStateOf(false) }

    var showCreateTaskDialog by remember { mutableStateOf(false) }
    var createTaskSubmitting by remember { mutableStateOf(false) }
    var createTaskDialogError by remember { mutableStateOf<String?>(null) }
    var showQuickDailyUpdateDialog by remember { mutableStateOf(false) }

    // Track already-seen notification IDs so newly arrived unread alerts trigger local Android notifications once
    val seenNotifIds = remember(bundle.team.id) { mutableSetOf<String>() }
    var notifInitialized by remember(bundle.team.id) { mutableStateOf(false) }
    LaunchedEffect(bundle.notifications, profile?.notificationsEnabled) {
        val enabled = profile?.notificationsEnabled ?: true
        if (!notifInitialized) {
            seenNotifIds.addAll(bundle.notifications.map { it.id })
            notifInitialized = true
        } else if (enabled) {
            bundle.notifications.filter { !it.read && it.id !in seenNotifIds }.forEach { fresh ->
                seenNotifIds.add(fresh.id)
                LocalNotificationHelper.showSystemAlert(
                    context = context,
                    notificationId = fresh.id.hashCode(),
                    title = fresh.title,
                    message = fresh.message,
                    channelId = FcmPayloadParser.channelIdForType(fresh.type),
                    notificationDocId = fresh.id,
                    teamId = bundle.team.id,
                    taskId = fresh.targetId,
                    type = fresh.type,
                    targetType = fresh.targetType,
                    senderName = fresh.actorName
                )
            }
        }
    }

    val openTaskDetail: (String) -> Unit = { taskId ->
        selectedTaskId = taskId
        viewModel.selectTask(taskId)
    }

    val navigateFromNotification: (targetType: String?, type: String?, targetId: String?) -> Unit =
        { targetType, type, targetId ->
            val destination = FcmPayloadParser.resolveDestination(
                targetType = targetType,
                type = type,
                targetId = targetId,
                isAdmin = bundle.isAdmin
            )
            when (destination) {
                NotificationDestination.TASK_DETAIL -> {
                    if (!targetId.isNullOrBlank()) {
                        showMemberLeaderboard = false
                        showMemberWorkspace = false
                        openTaskDetail(targetId)
                    }
                }
                NotificationDestination.ANNOUNCEMENTS -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    showMemberLeaderboard = false
                    showMemberWorkspace = false
                    if (bundle.isAdmin) {
                        adminSection = AdminNavSection.ANNOUNCEMENTS
                    } else {
                        memberTab = MemberNavTab.ALERTS
                        memberAlertsSubTab = 1
                    }
                }
                NotificationDestination.SCHEDULED_TASKS -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    tasksShowScheduledTab = true
                    adminSection = AdminNavSection.TASKS
                }
                NotificationDestination.TEAM_JOIN_REQUESTS -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    adminTeamTab = 1
                    adminSection = AdminNavSection.TEAM
                }
                NotificationDestination.WORKSPACE -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    showMemberLeaderboard = false
                    if (bundle.isAdmin) {
                        adminSection = AdminNavSection.WORKSPACE
                    } else {
                        showMemberWorkspace = true
                    }
                }
                NotificationDestination.UPDATES -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    showMemberLeaderboard = false
                    showMemberWorkspace = false
                    if (bundle.isAdmin) {
                        adminSection = AdminNavSection.UPDATES
                    } else {
                        memberTab = MemberNavTab.UPDATES
                    }
                }
                NotificationDestination.LEADERBOARD -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    showMemberWorkspace = false
                    if (bundle.isAdmin) {
                        adminSection = AdminNavSection.LEADERBOARD
                    } else {
                        showMemberLeaderboard = true
                    }
                }
                NotificationDestination.ALERTS_LIST -> {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    showMemberLeaderboard = false
                    showMemberWorkspace = false
                    if (bundle.isAdmin) {
                        adminSection = AdminNavSection.NOTIFICATIONS
                    } else {
                        memberTab = MemberNavTab.ALERTS
                        memberAlertsSubTab = 0
                    }
                }
            }
        }

    LaunchedEffect(pendingNotificationTarget, bundle.team.id, teams) {
        val target = pendingNotificationTarget ?: return@LaunchedEffect
        if (target.teamId.isNotBlank() && target.teamId != bundle.team.id) {
            if (teams.any { it.id == target.teamId }) {
                viewModel.selectTeam(target.teamId)
                return@LaunchedEffect
            } else {
                viewModel.showFeedback("You no longer have access to that workspace.", isError = true)
                onConsumeNotificationTarget()
                return@LaunchedEffect
            }
        }
        if (target.notificationId.isNotBlank()) {
            viewModel.markNotificationRead(bundle.team.id, target.notificationId)
        }
        navigateFromNotification(target.targetType, target.type, target.taskId)
        onConsumeNotificationTarget()
    }

    if (selectedTaskId != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            OfflineBanner(isOnline = isOnline)
            TaskDetailScreen(
                detailState = taskDetailState,
                isAdmin = bundle.isAdmin,
                isBusy = isBusy,
                members = bundle.members,
                currentUserId = viewModel.currentUserId,
                taskAssignments = bundle.taskAssignments,
                pointAdjustments = bundle.pointAdjustments,
                onBack = {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                },
                onSystemBack = {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                    adminSection = AdminNavSection.DASHBOARD
                    showMemberWorkspace = false
                    showMemberLeaderboard = false
                    memberTab = MemberNavTab.HOME
                },
                onEditTask = { task, title, desc, inst, cat, tags, prio, assignees, start, due, time, est, existingImgs, pendingUris, pendingRefs ->
                    viewModel.updateTaskByAdmin(
                        task = task,
                        title = title,
                        description = desc,
                        instructions = inst,
                        category = cat,
                        tags = tags,
                        priority = prio,
                        assignees = assignees,
                        startDate = start,
                        dueDate = due,
                        dueTime = time,
                        estimatedHours = est,
                        existingDescriptionImageUrls = existingImgs,
                        pendingDescriptionImageUris = pendingUris,
                        pendingReferenceFiles = pendingRefs
                    )
                },
                onAttachDescriptionImage = { task, uri ->
                    viewModel.attachDescriptionImage(task, uri)
                },
                onRemoveDescriptionImage = { task, url ->
                    viewModel.removeDescriptionImage(task, url)
                },
                onMemberProgressUpdate = { task, status, pct, hrs, reason ->
                    viewModel.updateMemberTaskStatus(task, status, pct, hrs, reason)
                },
                onSubmitWork = { task, rev, work, pct, exp, chal, blk, next, hrs, atts ->
                    viewModel.submitTaskWork(task, rev, work, pct, exp, chal, blk, next, hrs, attachments = atts)
                },
                onReviewSubmission = { task, sub, decision, fb, manualPts, reason ->
                    viewModel.reviewSubmission(task, sub, decision, fb, manualPts, reason)
                },
                onAdjustMemberPoints = { task, assignment, pts, reason ->
                    viewModel.adjustTaskMemberPoints(bundle.team, task, assignment, pts, reason)
                },
                onArchiveTask = { task, archived ->
                    viewModel.archiveTask(task, archived)
                },
                onCancelTask = { task, reason ->
                    viewModel.cancelTask(task, reason)
                },
                onDeleteTask = { task ->
                    viewModel.deleteTask(task)
                },
                onAddComment = { task, body ->
                    viewModel.addComment(task, bundle.isAdmin, body)
                },
                onUploadAttachment = { task, att, isRefDoc ->
                    viewModel.uploadTaskAttachment(task, att, isReferenceDoc = isRefDoc)
                },
                onDeleteAttachment = { teamId, taskId, attId ->
                    viewModel.deleteAttachment(teamId, taskId, attId)
                },
                onUploadVoiceMemo = { task, uri ->
                    viewModel.uploadVoiceMemo(task, uri)
                },
                onMarkTaskSeen = { task ->
                    viewModel.markTaskSeenIfAssignee(task, bundle.isAdmin)
                },
                onShowMessage = { msg, isErr ->
                    viewModel.showFeedback(msg, isErr)
                },
                onEditTaskAsync = { task, title, desc, inst, cat, tags, prio, assignees, start, startTimeStr, due, time, est, maxPtsOverride, existingImgs, pendingUris, pendingRefs, onResult ->
                    viewModel.updateTaskByAdmin(
                        task = task,
                        title = title,
                        description = desc,
                        instructions = inst,
                        category = cat,
                        tags = tags,
                        priority = prio,
                        assignees = assignees,
                        startDate = start,
                        dueDate = due,
                        dueTime = time,
                        estimatedHours = est,
                        existingDescriptionImageUrls = existingImgs,
                        pendingDescriptionImageUris = pendingUris,
                        pendingReferenceFiles = pendingRefs,
                        maxPointsOverride = maxPtsOverride,
                        startTime = startTimeStr,
                        onResult = onResult
                    )
                },
                onSubmitWorkAsync = { task, rev, work, pct, exp, chal, blk, next, hrs, atts, onResult ->
                    viewModel.submitTaskWork(
                        task = task,
                        nextRevisionNumber = rev,
                        workCompleted = work,
                        progressPercent = pct,
                        explanation = exp,
                        challenges = chal,
                        blockers = blk,
                        nextAction = next,
                        hoursSpent = hrs,
                        attachments = atts,
                        onResult = { res -> onResult(res.map { }) }
                    )
                },
                onReviewSubmissionAsync = { task, sub, decision, fb, manualPts, reason, onResult ->
                    viewModel.reviewSubmission(
                        task = task,
                        submission = sub,
                        decision = decision,
                        feedback = fb,
                        manualAdjustedPoints = manualPts,
                        adjustmentReason = reason,
                        onResult = onResult
                    )
                },
                onSaveSubmissionObtainedMarks = { task, sub, marks, onResult ->
                    viewModel.saveSubmissionObtainedMarks(
                        task = task,
                        submission = sub,
                        obtainedMarks = marks,
                        onResult = onResult
                    )
                }
            )
        }
        return
    }

    if (bundle.isAdmin) {
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedScreen = maxWidth >= 840.dp
            AdminWorkspaceBackHandlers(
                currentSection = adminSection,
                isDrawerOpen = !isExpandedScreen && drawerState.isOpen,
                onCloseDrawer = { scope.launch { drawerState.close() } },
                onReturnToDashboard = { adminSection = AdminNavSection.DASHBOARD }
            )

            val drawerContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PureWhite)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                            contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("sidebar_brand_logo")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ISSAC TEAM TASK MANAGEMENT",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 17.sp,
                                    letterSpacing = (-0.1).sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("sidebar_brand_title")
                            )
                            Text(
                                text = effectiveName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("sidebar_user_name")
                            )
                            Text(
                                text = "${bundle.team.name} • ${bundle.currentUserRole.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("sidebar_workspace_name")
                            )
                        }
                    }
                    HorizontalDivider(
                        color = SoftBorder,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    AdminNavSection.entries.forEach { section ->
                        val isSelected = adminSection == section
                        val badgeCount = when (section) {
                            AdminNavSection.APPROVALS -> bundle.analytics.pendingApprovalCount
                            AdminNavSection.NOTIFICATIONS -> bundle.unreadNotificationCount
                            AdminNavSection.TEAM -> bundle.pendingJoinRequestsCount
                            AdminNavSection.WORKSPACE -> bundle.pendingJoinRequestsCount
                            else -> 0
                        }
                        NavigationDrawerItem(
                            selected = isSelected,
                            onClick = {
                                if (section == AdminNavSection.TASKS) {
                                    tasksShowScheduledTab = false
                                }
                                adminSection = section
                                if (!isExpandedScreen) {
                                    scope.launch { drawerState.close() }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = PrimaryBlack,
                                selectedIconColor = PureWhite,
                                selectedTextColor = PureWhite,
                                selectedBadgeColor = SoftPeach,
                                unselectedContainerColor = PureWhite,
                                unselectedIconColor = SecondaryText,
                                unselectedTextColor = PrimaryBlack,
                                unselectedBadgeColor = SoftRedText
                            ),
                            icon = { Icon(section.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            badge = if (badgeCount > 0) {
                                {
                                    Badge(
                                        containerColor = if (isSelected) SoftPeach else SoftRedContainer,
                                        contentColor = if (isSelected) PrimaryBlack else SoftRedText
                                    ) {
                                        Text(badgeCount.toString())
                                    }
                                }
                            } else null,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .testTag("admin_drawer_${section.name.lowercase()}")
                        )
                    }
                }
            }

            val scaffoldBody: @Composable () -> Unit = {
                Scaffold(
                    containerColor = SoftBackground,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = PrimaryBlack,
                                contentColor = PureWhite,
                                shape = TeamFlowButtonShape
                            )
                        }
                    },
                    topBar = {
                        Column(modifier = Modifier.background(PureWhite)) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = PureWhite,
                                    titleContentColor = PrimaryBlack,
                                    navigationIconContentColor = PrimaryBlack,
                                    actionIconContentColor = PrimaryBlack
                                ),
                                navigationIcon = {
                                    if (!isExpandedScreen) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("admin_drawer_menu_button")
                                        ) {
                                            Icon(Icons.Outlined.Menu, contentDescription = "Open navigation menu")
                                        }
                                    }
                                },
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                                            contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .testTag("admin_topbar_brand_logo")
                                        )
                                        Column(modifier = Modifier.weight(1f, fill = false)) {
                                            Text(
                                                text = adminSection.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryBlack,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = bundle.team.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SecondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(
                                        onClick = { adminSection = AdminNavSection.NOTIFICATIONS },
                                        modifier = Modifier.testTag("topbar_notifications_button")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (bundle.unreadNotificationCount > 0) {
                                                    Badge(
                                                        containerColor = SoftRedText,
                                                        contentColor = PureWhite
                                                    ) {
                                                        Text(bundle.unreadNotificationCount.toString())
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications")
                                        }
                                    }
                                    IconButton(
                                        onClick = { adminSection = AdminNavSection.SETTINGS },
                                        modifier = Modifier.testTag("topbar_profile_button")
                                    ) {
                                        MemberAvatarBadge(
                                            name = effectiveName,
                                            photoUrl = photoUrl,
                                            size = 32.dp
                                        )
                                    }
                                }
                            )
                            HorizontalDivider(color = SoftBorder)
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SoftBackground)
                            .padding(innerPadding)
                    ) {
                        OfflineBanner(isOnline = isOnline)
                        when (adminSection) {
                            AdminNavSection.DASHBOARD -> AdminDashboardScreen(
                                bundle = bundle,
                                userName = effectiveName,
                                onCreateTaskClick = { showCreateTaskDialog = true },
                                onOpenTask = openTaskDetail,
                                onGoToApprovals = { adminSection = AdminNavSection.APPROVALS },
                                onGoToTasks = {
                                    tasksShowScheduledTab = false
                                    adminSection = AdminNavSection.TASKS
                                },
                                onViewPendingScheduledTasks = {
                                    tasksShowScheduledTab = true
                                    adminSection = AdminNavSection.TASKS
                                },
                                onCheckDueScheduledReminders = {
                                    viewModel.checkDueScheduledTaskReminders(bundle.team.id, bundle.scheduledTasks)
                                },
                                onGoToAnnouncements = { adminSection = AdminNavSection.ANNOUNCEMENTS },
                                onGoToJoinRequests = {
                                    adminTeamTab = 1
                                    adminSection = AdminNavSection.TEAM
                                }
                            )

                            AdminNavSection.TASKS -> TasksScreen(
                                bundle = bundle,
                                initialShowScheduledTab = tasksShowScheduledTab,
                                onCreateTaskClick = { showCreateTaskDialog = true },
                                onOpenTask = openTaskDetail,
                                onQuickStartTask = { task ->
                                    viewModel.updateMemberTaskStatus(task, TaskStatus.IN_PROGRESS, 25L, task.loggedHours)
                                },
                                onRescheduleScheduled = { sched, newDate, newTime, newMillis ->
                                    viewModel.rescheduleTask(bundle.team.id, sched.id, newDate, newTime, newMillis)
                                },
                                onCancelScheduled = { sched ->
                                    viewModel.cancelScheduledTask(bundle.team.id, sched.id, sched.title)
                                },
                                onPublishScheduledNow = { sched ->
                                    viewModel.publishScheduledTaskNow(bundle.team.id, sched.id)
                                },
                                onDeleteScheduled = { sched ->
                                    viewModel.deleteScheduledTask(bundle.team.id, sched.id)
                                }
                            )

                            AdminNavSection.TASK_CATEGORY -> TaskCategoryScreen(
                                bundle = bundle,
                                currentUserName = effectiveName,
                                taskEvidenceSubmissions = taskEvidenceSubmissions,
                                taskEvidenceAttachments = taskEvidenceAttachments,
                                onLoadTaskEvidence = { taskId ->
                                    viewModel.loadTaskEvidence(bundle.team, taskId)
                                },
                                onReviewSubmission = { task, sub, decision, fb, manualPts, reason ->
                                    viewModel.reviewSubmission(task, sub, decision, fb, manualPts, reason)
                                },
                                onAdjustMemberPoints = { task, assignment, pts, reason ->
                                    viewModel.adjustTaskMemberPoints(bundle.team, task, assignment, pts, reason)
                                },
                                onSaveTaskReport = { rType, rTitle, range, taskId, tCount, apprCount, hrs, fileName ->
                                    viewModel.saveGeneratedReport(
                                        team = bundle.team,
                                        reportType = rType,
                                        title = rTitle,
                                        dateRangeLabel = range,
                                        targetMemberUid = null,
                                        targetMemberName = null,
                                        targetTaskId = taskId,
                                        taskCount = tCount,
                                        approvedCount = apprCount,
                                        dailyUpdatesCount = 0L,
                                        totalHours = hrs,
                                        fileName = fileName
                                    )
                                },
                                onShowMessage = { msg, isErr ->
                                    viewModel.showFeedback(msg, isErr)
                                },
                                onSystemBackToDashboard = {
                                    adminSection = AdminNavSection.DASHBOARD
                                },
                                onReviewSubmissionAsync = { task, sub, decision, fb, manualPts, reason, onResult ->
                                    viewModel.reviewSubmission(
                                        task = task,
                                        submission = sub,
                                        decision = decision,
                                        feedback = fb,
                                        manualAdjustedPoints = manualPts,
                                        adjustmentReason = reason,
                                        onResult = onResult
                                    )
                                },
                                onSaveSubmissionObtainedMarks = { task, sub, marks, onResult ->
                                    viewModel.saveSubmissionObtainedMarks(
                                        task = task,
                                        submission = sub,
                                        obtainedMarks = marks,
                                        onResult = onResult
                                    )
                                }
                            )

                            AdminNavSection.APPROVALS -> ApprovalsScreen(
                                bundle = bundle,
                                submittedQueue = submittedQueue,
                                onRefreshQueue = { viewModel.refreshSubmittedQueue(bundle.team, bundle.tasks) },
                                onOpenTask = openTaskDetail,
                                onReviewSubmission = { task, sub, decision, fb, manualPts, reason ->
                                    viewModel.reviewSubmission(task, sub, decision, fb, manualPts, reason)
                                },
                                onReviewSubmissionAsync = { task, sub, decision, fb, manualPts, reason, onResult ->
                                    viewModel.reviewSubmission(
                                        task = task,
                                        submission = sub,
                                        decision = decision,
                                        feedback = fb,
                                        manualAdjustedPoints = manualPts,
                                        adjustmentReason = reason,
                                        onResult = onResult
                                    )
                                },
                                onSaveSubmissionObtainedMarks = { task, sub, marks, onResult ->
                                    viewModel.saveSubmissionObtainedMarks(
                                        task = task,
                                        submission = sub,
                                        obtainedMarks = marks,
                                        onResult = onResult
                                    )
                                }
                            )

                            AdminNavSection.WORK_PREVIEW -> WorkPreviewScreen(
                                workPreviewsState = workPreviewsState,
                                onRefresh = { viewModel.refreshWorkPreviews() },
                                onOpenTask = { tid, taskId ->
                                    if (tid != bundle.team.id) viewModel.selectTeam(tid)
                                    openTaskDetail(taskId)
                                },
                                onShowMessage = { msg, err ->
                                    viewModel.showFeedback(msg, err)
                                }
                            )

                            AdminNavSection.LEADERBOARD -> LeaderboardScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                onAdjustLeaderboardPoints = { member, delta, reason ->
                                    viewModel.adjustLeaderboardMemberPoints(
                                        team = bundle.team,
                                        member = member,
                                        deltaPoints = delta,
                                        reason = reason
                                    )
                                }
                            )

                            AdminNavSection.UPDATES -> DailyUpdatesScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                revisions = revisionsState,
                                onLoadRevisions = { viewModel.selectDailyUpdateForRevisions(it) },
                                onSubmitOrReviseWithAttachment = { existing, date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att, prep ->
                                    viewModel.submitDailyUpdate(
                                        team = bundle.team,
                                        existingUpdate = existing,
                                        date = date,
                                        completedToday = completed,
                                        workInProgress = wip,
                                        pendingTasks = pending,
                                        challenges = challenges,
                                        blockers = blockers,
                                        tomorrowPlan = tomorrow,
                                        hoursWorked = hrs,
                                        attachmentName = att,
                                        attachment = prep
                                    )
                                },
                                onReviewDailyUpdate = { upd, decision, feedback ->
                                    viewModel.reviewDailyUpdate(bundle.team, upd, decision, feedback)
                                },
                                onShowMessage = { msg, err ->
                                    viewModel.showFeedback(msg, err)
                                }
                            )

                            AdminNavSection.TEAM -> TeamManagementScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                appDownloadUrl = appDownloadUrl,
                                latestGeneratedInvite = latestGeneratedInvite,
                                isBusy = isBusy,
                                selectedTabOverride = adminTeamTab,
                                onTabSelected = { adminTeamTab = it },
                                onSaveAppDownloadUrl = { url ->
                                    viewModel.saveAppDownloadUrl(bundle.team.id, url)
                                },
                                onGenerateInvite = { name, email, role, days ->
                                    viewModel.generateInvitation(bundle.team, email, name, role, days)
                                },
                                onClearGeneratedInvite = { viewModel.clearLatestGeneratedInvite() },
                                onGenerateShareableLink = { days ->
                                    viewModel.generateShareableWorkspaceInvite(bundle.team, days)
                                },
                                onRevokeShareableLink = { tokenHash ->
                                    viewModel.revokeShareableWorkspaceInvite(bundle.team, tokenHash)
                                },
                                onApproveJoinRequest = { req ->
                                    viewModel.approveJoinRequest(bundle.team, req)
                                },
                                onRejectJoinRequest = { req, note ->
                                    viewModel.rejectJoinRequest(bundle.team, req, note)
                                },
                                onResendInvitation = { inv ->
                                    viewModel.refreshInvitation(bundle.team, inv)
                                },
                                onRevokeInvitation = { inv ->
                                    viewModel.revokeInvitation(bundle.team, inv)
                                },
                                onDeleteInvitation = { inv ->
                                    viewModel.deleteInvitationRecord(bundle.team, inv)
                                },
                                onClearInvitationHistory = { invs ->
                                    viewModel.clearInvitationHistory(bundle.team, invs)
                                },
                                onToggleMemberStatus = { member, status ->
                                    viewModel.setMemberStatus(bundle.team, member.uid, status)
                                },
                                onPermanentlyDeleteMember = { member ->
                                    viewModel.permanentlyDeleteMember(bundle.team, member)
                                },
                                onUpdateMemberRole = { member, role ->
                                    viewModel.updateMemberRole(bundle.team, member, role)
                                },
                                onTransferOwnership = { member ->
                                    viewModel.transferOwnership(bundle.team, member)
                                },
                                onNotifyMessage = { msg ->
                                    viewModel.showFeedback(msg)
                                }
                            )

                            AdminNavSection.WORKSPACE -> WorkspaceScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                teams = teams,
                                pendingInvites = pendingInvites,
                                appDownloadUrl = appDownloadUrl,
                                latestGeneratedInvite = latestGeneratedInvite,
                                isBusy = isBusy,
                                onSelectTeam = { viewModel.selectTeam(it) },
                                onAcceptInvite = { viewModel.acceptInvitation(it) },
                                onCreateWorkspace = { name, desc, hrs, wsType ->
                                    viewModel.createWorkspace(name, desc, hrs, wsType)
                                },
                                onJoinByToken = onJoinByToken,
                                onUpdateTeamSettings = { teamObj, name, desc, tz, hrs, selfRev, wsType ->
                                    viewModel.updateTeamSettings(teamObj, name, desc, tz, hrs, selfRev, wsType)
                                },
                                onUploadSharedFile = { att, desc ->
                                    viewModel.uploadSharedFile(bundle.team, att, desc)
                                },
                                onDeleteSharedFile = { file ->
                                    viewModel.deleteSharedFile(bundle.team, file)
                                },
                                onSaveAppDownloadUrl = { url ->
                                    viewModel.saveAppDownloadUrl(bundle.team.id, url)
                                },
                                onGenerateInvite = { name, email, role, days ->
                                    viewModel.generateInvitation(bundle.team, email, name, role, days)
                                },
                                onClearGeneratedInvite = { viewModel.clearLatestGeneratedInvite() },
                                onGenerateShareableLink = { days ->
                                    viewModel.generateShareableWorkspaceInvite(bundle.team, days)
                                },
                                onRevokeShareableLink = { tokenHash ->
                                    viewModel.revokeShareableWorkspaceInvite(bundle.team, tokenHash)
                                },
                                onApproveJoinRequest = { req ->
                                    viewModel.approveJoinRequest(bundle.team, req)
                                },
                                onRejectJoinRequest = { req, note ->
                                    viewModel.rejectJoinRequest(bundle.team, req, note)
                                },
                                onResendInvitation = { inv ->
                                    viewModel.refreshInvitation(bundle.team, inv)
                                },
                                onRevokeInvitation = { inv ->
                                    viewModel.revokeInvitation(bundle.team, inv)
                                },
                                onDeleteInvitation = { inv ->
                                    viewModel.deleteInvitationRecord(bundle.team, inv)
                                },
                                onClearInvitationHistory = { invs ->
                                    viewModel.clearInvitationHistory(bundle.team, invs)
                                },
                                onToggleMemberStatus = { member, status ->
                                    viewModel.setMemberStatus(bundle.team, member.uid, status)
                                },
                                onPermanentlyDeleteMember = { member ->
                                    viewModel.permanentlyDeleteMember(bundle.team, member)
                                },
                                onUpdateMemberRole = { member, role ->
                                    viewModel.updateMemberRole(bundle.team, member, role)
                                },
                                onTransferOwnership = { member ->
                                    viewModel.transferOwnership(bundle.team, member)
                                },
                                onNotifyMessage = { msg ->
                                    viewModel.showFeedback(msg)
                                },
                                onDeleteWorkspace = { targetTeam ->
                                    viewModel.deleteWorkspace(targetTeam)
                                }
                            )

                            AdminNavSection.REPORTS -> ReportsScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                currentUserName = effectiveName,
                                onSaveGeneratedReport = { rType, rTitle, range, mUid, mName, tId, tCount, apprCount, updCount, hrs, fName ->
                                    viewModel.saveGeneratedReport(
                                        team = bundle.team,
                                        reportType = rType,
                                        title = rTitle,
                                        dateRangeLabel = range,
                                        targetMemberUid = mUid,
                                        targetMemberName = mName,
                                        targetTaskId = tId,
                                        taskCount = tCount,
                                        approvedCount = apprCount,
                                        dailyUpdatesCount = updCount,
                                        totalHours = hrs,
                                        fileName = fName
                                    )
                                },
                                onDeleteReport = { report ->
                                    viewModel.deleteReport(bundle.team, report)
                                }
                            )

                            AdminNavSection.ANNOUNCEMENTS -> AnnouncementsScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                onPublish = { title, content, priority, pinned, expires ->
                                    viewModel.publishAnnouncement(bundle.team, title, content, priority, pinned, expires)
                                },
                                onTogglePin = { ann -> viewModel.toggleAnnouncementPin(bundle.team.id, ann) },
                                onMarkRead = { ann -> viewModel.markAnnouncementRead(bundle.team.id, ann) },
                                onDelete = { id -> viewModel.deleteAnnouncement(bundle.team.id, id) }
                            )

                            AdminNavSection.NOTIFICATIONS -> NotificationsScreen(
                                bundle = bundle,
                                onMarkRead = { id -> viewModel.markNotificationRead(bundle.team.id, id) },
                                onMarkAllRead = { viewModel.markAllNotificationsRead(bundle.team.id, bundle.notifications) },
                                onDeleteNotification = { id -> viewModel.deleteNotification(bundle.team.id, id) },
                                onOpenTarget = { targetType, targetId ->
                                    navigateFromNotification(targetType, null, targetId)
                                }
                            )

                            AdminNavSection.SETTINGS -> ProfileAndSettingsScreen(
                                profile = profile,
                                currentUserId = viewModel.currentUserId,
                                fallbackName = effectiveName,
                                fallbackEmail = effectiveEmail,
                                fallbackPhotoUrl = photoUrl,
                                bundle = bundle,
                                onSaveProfile = { name, phone, title, bio, skills, notif ->
                                    viewModel.updateUserProfile(name, phone, title, bio, skills, notif)
                                },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }

            if (isExpandedScreen) {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            drawerContainerColor = PureWhite,
                            modifier = Modifier.width(264.dp)
                        ) {
                            drawerContent()
                        }
                    },
                    content = scaffoldBody
                )
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = PureWhite,
                            modifier = Modifier.width(284.dp)
                        ) {
                            drawerContent()
                        }
                    },
                    content = scaffoldBody
                )
            }
        }
    } else {
        // Member Mobile-First Bottom Navigation Architecture
        MemberWorkspaceBackHandlers(
            currentTab = memberTab,
            showMemberWorkspace = showMemberWorkspace,
            showMemberLeaderboard = showMemberLeaderboard,
            onReturnToHome = {
                showMemberWorkspace = false
                showMemberLeaderboard = false
                memberTab = MemberNavTab.HOME
            }
        )
        Scaffold(
            containerColor = SoftBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite,
                        shape = TeamFlowButtonShape
                    )
                }
            },
            topBar = {
                Column(modifier = Modifier.background(PureWhite)) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = PureWhite,
                            titleContentColor = PrimaryBlack,
                            navigationIconContentColor = PrimaryBlack,
                            actionIconContentColor = PrimaryBlack
                        ),
                        navigationIcon = {
                            if (showMemberWorkspace || showMemberLeaderboard) {
                                IconButton(
                                    onClick = {
                                        showMemberWorkspace = false
                                        showMemberLeaderboard = false
                                    },
                                    modifier = Modifier.testTag(
                                        if (showMemberWorkspace) "member_workspace_back" else "member_leaderboard_back"
                                    )
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                                    contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .testTag("member_topbar_brand_logo")
                                )
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = when {
                                            showMemberWorkspace -> "Workspace"
                                            showMemberLeaderboard -> "Leaderboard"
                                            else -> memberTab.label
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bundle.team.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    showMemberLeaderboard = false
                                    showMemberWorkspace = !showMemberWorkspace
                                },
                                modifier = Modifier.testTag("member_workspace_shortcut")
                            ) {
                                Icon(Icons.Outlined.Apartment, contentDescription = "Workspace")
                            }
                            IconButton(
                                onClick = {
                                    showMemberWorkspace = false
                                    showMemberLeaderboard = !showMemberLeaderboard
                                },
                                modifier = Modifier.testTag("member_leaderboard_shortcut")
                            ) {
                                Icon(Icons.Outlined.EmojiEvents, contentDescription = "Leaderboard")
                            }
                            IconButton(
                                onClick = {
                                    showMemberWorkspace = false
                                    showMemberLeaderboard = false
                                    memberTab = MemberNavTab.ALERTS
                                    memberAlertsSubTab = 1
                                },
                                modifier = Modifier.testTag("member_announcements_shortcut")
                            ) {
                                Icon(Icons.Outlined.Campaign, contentDescription = "Announcements")
                            }
                            IconButton(
                                onClick = {
                                    showMemberWorkspace = false
                                    showMemberLeaderboard = false
                                    memberTab = MemberNavTab.PROFILE
                                },
                                modifier = Modifier.testTag("member_profile_shortcut")
                            ) {
                                MemberAvatarBadge(
                                    name = effectiveName,
                                    photoUrl = photoUrl,
                                    size = 30.dp
                                )
                            }
                        }
                    )
                    HorizontalDivider(color = SoftBorder)
                }
            },
            bottomBar = {
                Column(modifier = Modifier.background(PureWhite)) {
                    HorizontalDivider(color = SoftBorder)
                    NavigationBar(containerColor = PureWhite) {
                        MemberNavTab.entries.forEach { tab ->
                            val isSelected = !showMemberLeaderboard && !showMemberWorkspace && memberTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    showMemberWorkspace = false
                                    showMemberLeaderboard = false
                                    memberTab = tab
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PrimaryBlack,
                                    selectedTextColor = PrimaryBlack,
                                    indicatorColor = SoftLavender,
                                    unselectedIconColor = SecondaryText,
                                    unselectedTextColor = SecondaryText
                                ),
                                icon = {
                                    if (tab == MemberNavTab.ALERTS && bundle.unreadNotificationCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = SoftRedText,
                                                    contentColor = PureWhite
                                                ) {
                                                    Text(bundle.unreadNotificationCount.toString())
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("member_nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SoftBackground)
                    .padding(innerPadding)
            ) {
                OfflineBanner(isOnline = isOnline)
                if (showMemberWorkspace) {
                    WorkspaceScreen(
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId,
                        teams = teams,
                        pendingInvites = pendingInvites,
                        appDownloadUrl = appDownloadUrl,
                        isBusy = isBusy,
                        onSelectTeam = { viewModel.selectTeam(it) },
                        onAcceptInvite = { viewModel.acceptInvitation(it) },
                        onCreateWorkspace = { name, desc, hrs, wsType ->
                            viewModel.createWorkspace(name, desc, hrs, wsType)
                        },
                        onJoinByToken = onJoinByToken,
                        onUploadSharedFile = { att, desc ->
                            viewModel.uploadSharedFile(bundle.team, att, desc)
                        },
                        onDeleteSharedFile = { file ->
                            viewModel.deleteSharedFile(bundle.team, file)
                        },
                        onNotifyMessage = { msg -> viewModel.showFeedback(msg) }
                    )
                } else if (showMemberLeaderboard) {
                    LeaderboardScreen(
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId
                    )
                } else when (memberTab) {
                    MemberNavTab.HOME -> MemberDashboardScreen(
                        memberName = effectiveName,
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId,
                        onOpenTask = openTaskDetail,
                        onStartTask = { task ->
                            viewModel.updateMemberTaskStatus(task, TaskStatus.IN_PROGRESS, 25L, task.loggedHours)
                        },
                        onGoToTasks = { memberTab = MemberNavTab.TASKS },
                        onOpenDailyUpdate = { showQuickDailyUpdateDialog = true },
                        onGoToNotifications = {
                            memberTab = MemberNavTab.ALERTS
                            memberAlertsSubTab = 0
                        },
                        onGoToReports = {
                            memberTab = MemberNavTab.PROFILE
                            memberProfileSubTab = 2
                        }
                    )

                    MemberNavTab.TASKS -> TasksScreen(
                        bundle = bundle,
                        onCreateTaskClick = {},
                        onOpenTask = openTaskDetail,
                        onQuickStartTask = { task ->
                            viewModel.updateMemberTaskStatus(task, TaskStatus.IN_PROGRESS, 25L, task.loggedHours)
                        }
                    )

                    MemberNavTab.WORK_PREVIEW -> WorkPreviewScreen(
                        workPreviewsState = workPreviewsState,
                        onRefresh = { viewModel.refreshWorkPreviews() },
                        onOpenTask = { tid, taskId ->
                            if (tid != bundle.team.id) viewModel.selectTeam(tid)
                            openTaskDetail(taskId)
                        },
                        onShowMessage = { msg, err ->
                            viewModel.showFeedback(msg, err)
                        }
                    )

                    MemberNavTab.UPDATES -> DailyUpdatesScreen(
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId,
                        revisions = revisionsState,
                        onLoadRevisions = { viewModel.selectDailyUpdateForRevisions(it) },
                        onSubmitOrReviseWithAttachment = { existing, date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att, prep ->
                            viewModel.submitDailyUpdate(
                                team = bundle.team,
                                existingUpdate = existing,
                                date = date,
                                completedToday = completed,
                                workInProgress = wip,
                                pendingTasks = pending,
                                challenges = challenges,
                                blockers = blockers,
                                tomorrowPlan = tomorrow,
                                hoursWorked = hrs,
                                attachmentName = att,
                                attachment = prep
                            )
                        },
                        onShowMessage = { msg, err ->
                            viewModel.showFeedback(msg, err)
                        }
                    )

                    MemberNavTab.ALERTS -> Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(
                            selectedTabIndex = memberAlertsSubTab,
                            containerColor = PureWhite,
                            contentColor = PrimaryBlack,
                            indicator = { tabPositions ->
                                tabPositions.getOrNull(memberAlertsSubTab)?.let { pos ->
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(pos),
                                        color = PrimaryBlack
                                    )
                                }
                            },
                            divider = { HorizontalDivider(color = SoftBorder) }
                        ) {
                            Tab(
                                selected = memberAlertsSubTab == 0,
                                onClick = { memberAlertsSubTab = 0 },
                                selectedContentColor = PrimaryBlack,
                                unselectedContentColor = SecondaryText,
                                text = { Text("Notifications (${bundle.unreadNotificationCount})") }
                            )
                            Tab(
                                selected = memberAlertsSubTab == 1,
                                onClick = { memberAlertsSubTab = 1 },
                                selectedContentColor = PrimaryBlack,
                                unselectedContentColor = SecondaryText,
                                text = { Text("Announcements (${bundle.announcements.size})") }
                            )
                        }
                        if (memberAlertsSubTab == 0) {
                            NotificationsScreen(
                                bundle = bundle,
                                onMarkRead = { id -> viewModel.markNotificationRead(bundle.team.id, id) },
                                onMarkAllRead = { viewModel.markAllNotificationsRead(bundle.team.id, bundle.notifications) },
                                onDeleteNotification = { id -> viewModel.deleteNotification(bundle.team.id, id) },
                                onOpenTarget = { targetType, targetId ->
                                    navigateFromNotification(targetType, null, targetId)
                                }
                            )
                        } else {
                            AnnouncementsScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                onPublish = { _, _, _, _, _ -> },
                                onTogglePin = {},
                                onMarkRead = { ann -> viewModel.markAnnouncementRead(bundle.team.id, ann) },
                                onDelete = {}
                            )
                        }
                    }

                    MemberNavTab.PROFILE -> Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(
                            selectedTabIndex = memberProfileSubTab,
                            containerColor = PureWhite,
                            contentColor = PrimaryBlack,
                            indicator = { tabPositions ->
                                tabPositions.getOrNull(memberProfileSubTab)?.let { pos ->
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(pos),
                                        color = PrimaryBlack
                                    )
                                }
                            },
                            divider = { HorizontalDivider(color = SoftBorder) }
                        ) {
                            Tab(
                                selected = memberProfileSubTab == 0,
                                onClick = { memberProfileSubTab = 0 },
                                selectedContentColor = PrimaryBlack,
                                unselectedContentColor = SecondaryText,
                                text = { Text("Settings") }
                            )
                            Tab(
                                selected = memberProfileSubTab == 1,
                                onClick = { memberProfileSubTab = 1 },
                                selectedContentColor = PrimaryBlack,
                                unselectedContentColor = SecondaryText,
                                text = { Text("Portfolio") }
                            )
                            Tab(
                                selected = memberProfileSubTab == 2,
                                onClick = { memberProfileSubTab = 2 },
                                selectedContentColor = PrimaryBlack,
                                unselectedContentColor = SecondaryText,
                                text = { Text("My Reports") }
                            )
                        }
                        when (memberProfileSubTab) {
                            0 -> ProfileAndSettingsScreen(
                                profile = profile,
                                currentUserId = viewModel.currentUserId,
                                fallbackName = effectiveName,
                                fallbackEmail = effectiveEmail,
                                fallbackPhotoUrl = photoUrl,
                                bundle = bundle,
                                onSaveProfile = { name, phone, title, bio, skills, notif ->
                                    viewModel.updateUserProfile(name, phone, title, bio, skills, notif)
                                },
                                onSignOut = onSignOut
                            )

                            1 -> {
                                val selfMember = bundle.members.firstOrNull { it.uid == viewModel.currentUserId }
                                MemberPortfolioScreen(
                                    bundle = bundle,
                                    member = selfMember,
                                    currentUserId = viewModel.currentUserId,
                                    onOpenTask = openTaskDetail,
                                    onSavePortfolio = { memberUid, name, title, bio, skills, ach, samples ->
                                        viewModel.updateMemberPortfolio(
                                            teamId = bundle.team.id,
                                            memberUid = memberUid,
                                            displayName = name,
                                            jobTitle = title,
                                            bio = bio,
                                            skills = skills,
                                            achievements = ach,
                                            workSamples = samples
                                        )
                                    }
                                )
                            }

                            else -> ReportsScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                currentUserName = effectiveName,
                                onSaveGeneratedReport = { rType, rTitle, range, mUid, mName, tId, tCount, apprCount, updCount, hrs, fName ->
                                    viewModel.saveGeneratedReport(
                                        team = bundle.team,
                                        reportType = rType,
                                        title = rTitle,
                                        dateRangeLabel = range,
                                        targetMemberUid = mUid,
                                        targetMemberName = mName,
                                        targetTaskId = tId,
                                        taskCount = tCount,
                                        approvedCount = apprCount,
                                        dailyUpdatesCount = updCount,
                                        totalHours = hrs,
                                        fileName = fName
                                    )
                                },
                                onDeleteReport = { report ->
                                    viewModel.deleteReport(bundle.team, report)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateTaskDialog && bundle.isAdmin) {
        TaskEditorDialog(
            initialTask = null,
            members = bundle.members,
            teamId = bundle.team.id,
            adminUid = bundle.team.adminUid,
            createdByName = effectiveName,
            isSubmitting = createTaskSubmitting,
            externalError = createTaskDialogError,
            onDismiss = {
                if (!createTaskSubmitting) {
                    createTaskDialogError = null
                    showCreateTaskDialog = false
                }
            },
            onSchedule = { scheduledTask ->
                createTaskSubmitting = true
                createTaskDialogError = null
                viewModel.createScheduledTask(scheduledTask) { res ->
                    createTaskSubmitting = false
                    res.onSuccess {
                        createTaskDialogError = null
                        showCreateTaskDialog = false
                    }.onFailure { err ->
                        createTaskDialogError = err.localizedMessage ?: "Failed to schedule task."
                    }
                }
            },
            onSaveWithStartTime = { title, desc, inst, cat, tags, prio, assignees, start, startTimeStr, due, time, est, _, pendingImgUris, pendingRefs, maxPtsOverride ->
                createTaskSubmitting = true
                createTaskDialogError = null
                viewModel.createTask(
                    team = bundle.team,
                    title = title,
                    description = desc,
                    instructions = inst,
                    category = cat,
                    tags = tags,
                    priority = prio,
                    assignees = assignees,
                    startDate = start,
                    dueDate = due,
                    dueTime = time,
                    estimatedHours = est,
                    pendingDescriptionImageUris = pendingImgUris,
                    pendingReferenceFiles = pendingRefs,
                    maxPointsOverride = maxPtsOverride,
                    startTime = startTimeStr
                ) { res ->
                    createTaskSubmitting = false
                    res.onSuccess {
                        createTaskDialogError = null
                        showCreateTaskDialog = false
                    }.onFailure { err ->
                        createTaskDialogError = err.localizedMessage ?: "Failed to create task."
                    }
                }
            }
        )
    }

    if (showQuickDailyUpdateDialog) {
        val today = IstTime.todayDate()
        val existingToday = bundle.dailyUpdates.firstOrNull {
            it.memberUid == viewModel.currentUserId && it.date == today
        }
        DailyUpdateDialog(
            existingUpdate = existingToday,
            selectedDate = today,
            onDismiss = { showQuickDailyUpdateDialog = false },
            onSaveWithAttachment = { date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att, prep ->
                viewModel.submitDailyUpdate(
                    team = bundle.team,
                    existingUpdate = existingToday,
                    date = date,
                    completedToday = completed,
                    workInProgress = wip,
                    pendingTasks = pending,
                    challenges = challenges,
                    blockers = blockers,
                    tomorrowPlan = tomorrow,
                    hoursWorked = hrs,
                    attachmentName = att,
                    attachment = prep
                )
                showQuickDailyUpdateDialog = false
            }
        )
    }
}

@Composable
internal fun AdminWorkspaceBackHandlers(
    currentSection: AdminNavSection,
    isDrawerOpen: Boolean,
    onCloseDrawer: () -> Unit,
    onReturnToDashboard: () -> Unit
) {
    BackHandler(enabled = currentSection != AdminNavSection.DASHBOARD) {
        onReturnToDashboard()
    }
    // Placed after section BackHandler so an open navigation drawer is always dismissed first.
    BackHandler(enabled = isDrawerOpen) {
        onCloseDrawer()
    }
}

@Composable
internal fun MemberWorkspaceBackHandlers(
    currentTab: MemberNavTab,
    showMemberWorkspace: Boolean,
    showMemberLeaderboard: Boolean,
    onReturnToHome: () -> Unit
) {
    BackHandler(
        enabled = showMemberWorkspace || showMemberLeaderboard || currentTab != MemberNavTab.HOME
    ) {
        onReturnToHome()
    }
}

