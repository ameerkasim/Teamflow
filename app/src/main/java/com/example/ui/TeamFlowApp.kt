package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.auth.signOut
import com.example.data.firebase.UiState
import com.example.data.local.WorkspacePreferences
import com.example.data.model.TaskStatus
import com.example.data.repository.GeneratedInvitationResult
import com.example.data.repository.TaskRepository
import com.example.data.repository.TeamRepository
import com.example.ui.components.DailyUpdateDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.OfflineBanner
import com.example.ui.components.TaskEditorDialog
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
import com.example.ui.screens.WorkspaceOnboardingScreen
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.PureWhite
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
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    TASKS("Tasks", Icons.AutoMirrored.Rounded.Assignment),
    TASK_CATEGORY("Task Category", Icons.Rounded.Category),
    APPROVALS("Approvals", Icons.AutoMirrored.Rounded.FactCheck),
    LEADERBOARD("Leaderboard", Icons.Rounded.EmojiEvents),
    UPDATES("Daily Updates", Icons.Rounded.EditCalendar),
    TEAM("Team", Icons.Rounded.Group),
    REPORTS("Reports", Icons.Rounded.Assessment),
    ANNOUNCEMENTS("Announcements", Icons.Rounded.Campaign),
    NOTIFICATIONS("Notifications", Icons.Rounded.Notifications),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

enum class MemberNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Dashboard),
    TASKS("Tasks", Icons.AutoMirrored.Rounded.Assignment),
    UPDATES("Updates", Icons.Rounded.EditCalendar),
    ALERTS("Alerts", Icons.Rounded.Notifications),
    PROFILE("Profile", Icons.Rounded.Person)
}

@Composable
fun TeamFlowApp(
    pendingInviteToken: String? = null,
    onSetPendingInviteToken: (String) -> Unit = {},
    onConsumeInviteToken: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

    LaunchedEffect(Unit) {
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
                CircularProgressIndicator(color = ForestGreen)
                Text("Opening TeamFlow...", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        AuthScreen(
            hasPendingInvite = !pendingInviteToken.isNullOrBlank(),
            onAuthSuccess = { autoSignInChecked = true }
        )
    } else {
        // Keyed by UID so switching Google accounts resets ViewModel state cleanly
        androidx.compose.runtime.key(signedInUser.uid) {
            AuthenticatedTeamFlowShell(
                user = signedInUser,
                pendingInviteToken = pendingInviteToken,
                onSetPendingInviteToken = onSetPendingInviteToken,
                onConsumeInviteToken = onConsumeInviteToken,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedTeamFlowShell(
    user: FirebaseUser,
    pendingInviteToken: String?,
    onSetPendingInviteToken: (String) -> Unit,
    onConsumeInviteToken: () -> Unit,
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

    LaunchedEffect(user.uid) {
        viewModel.syncProfileOnSignIn(user)
    }

    val isOnline by NetworkMonitor.observeIsOnline(context)
        .collectAsStateWithLifecycle(initialValue = true)
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val teamsState by viewModel.teamsState.collectAsStateWithLifecycle()
    val pendingInvites by viewModel.pendingInvitesState.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val taskDetailState by viewModel.taskDetailState.collectAsStateWithLifecycle()
    val revisionsState by viewModel.dailyUpdateRevisionsState.collectAsStateWithLifecycle()
    val submittedQueue by viewModel.submittedTasksQueue.collectAsStateWithLifecycle()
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
    val effectiveName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: user.displayName?.takeIf { it.isNotBlank() }
        ?: user.email?.substringBefore("@")
        ?: "Member"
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
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Column(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
                    OfflineBanner(isOnline = isOnline)
                    LoadingSkeletonList(count = 4)
                }
            }
        }

        is UiState.Error -> {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) }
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
                    taskEvidenceSubmissions = taskEvidenceSubmissions,
                    taskEvidenceAttachments = taskEvidenceAttachments,
                    snackbarHostState = snackbarHostState,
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
    taskEvidenceSubmissions: Map<String, List<com.example.data.model.TaskSubmission>>,
    taskEvidenceAttachments: Map<String, List<com.example.data.model.TaskAttachment>>,
    snackbarHostState: SnackbarHostState,
    onJoinByToken: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTaskId by rememberSaveable(bundle.team.id) { mutableStateOf<String?>(null) }
    var adminSection by rememberSaveable(bundle.team.id) { mutableStateOf(AdminNavSection.DASHBOARD) }
    var memberTab by rememberSaveable(bundle.team.id) { mutableStateOf(MemberNavTab.HOME) }
    var memberAlertsSubTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(0) } // 0 = Notifications, 1 = Announcements
    var memberProfileSubTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(0) } // 0 = Profile & Settings, 1 = Portfolio, 2 = My Reports
    var showMemberLeaderboard by rememberSaveable(bundle.team.id) { mutableStateOf(false) }

    var showCreateTaskDialog by remember { mutableStateOf(false) }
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
                    message = fresh.message
                )
            }
        }
    }

    val openTaskDetail: (String) -> Unit = { taskId ->
        selectedTaskId = taskId
        viewModel.selectTask(taskId)
    }

    if (selectedTaskId != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            OfflineBanner(isOnline = isOnline)
            TaskDetailScreen(
                detailState = taskDetailState,
                isAdmin = bundle.isAdmin,
                members = bundle.members,
                currentUserId = viewModel.currentUserId,
                taskAssignments = bundle.taskAssignments,
                pointAdjustments = bundle.pointAdjustments,
                onBack = {
                    selectedTaskId = null
                    viewModel.selectTask(null)
                },
                onEditTask = { task, title, desc, inst, cat, tags, prio, assignees, start, due, time, est ->
                    viewModel.updateTaskByAdmin(task, title, desc, inst, cat, tags, prio, assignees, start, due, time, est)
                },
                onMemberProgressUpdate = { task, status, pct, hrs, reason ->
                    viewModel.updateMemberTaskStatus(task, status, pct, hrs, reason)
                },
                onSubmitWork = { task, rev, work, pct, exp, chal, blk, next, hrs, att ->
                    viewModel.submitTaskWork(task, rev, work, pct, exp, chal, blk, next, hrs, att)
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
                onUploadAttachment = { task, att ->
                    viewModel.uploadTaskAttachment(task, att)
                },
                onDeleteAttachment = { teamId, taskId, attId ->
                    viewModel.deleteAttachment(teamId, taskId, attId)
                },
                onShowMessage = { msg, isErr ->
                    viewModel.showFeedback(msg, isErr)
                }
            )
        }
        return
    }

    if (bundle.isAdmin) {
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedScreen = maxWidth >= 840.dp

            val drawerContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Text(
                            text = "TeamFlow",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ForestGreen
                        )
                        Text(
                            text = "${bundle.team.name} (${bundle.currentUserRole.label})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

                    AdminNavSection.entries.forEach { section ->
                        val badgeCount = when (section) {
                            AdminNavSection.APPROVALS -> bundle.analytics.pendingApprovalCount
                            AdminNavSection.NOTIFICATIONS -> bundle.unreadNotificationCount
                            else -> 0
                        }
                        NavigationDrawerItem(
                            selected = adminSection == section,
                            onClick = {
                                adminSection = section
                                if (!isExpandedScreen) {
                                    scope.launch { drawerState.close() }
                                }
                            },
                            icon = { Icon(section.icon, contentDescription = null) },
                            label = { Text(section.label) },
                            badge = if (badgeCount > 0) {
                                {
                                    Badge { Text(badgeCount.toString()) }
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
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(snackbarData = data)
                        }
                    },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            navigationIcon = {
                                if (!isExpandedScreen) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("admin_drawer_menu_button")
                                    ) {
                                        Icon(Icons.Rounded.Menu, contentDescription = "Open navigation menu")
                                    }
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = adminSection.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = bundle.team.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                                Badge { Text(bundle.unreadNotificationCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        OfflineBanner(isOnline = isOnline)
                        when (adminSection) {
                            AdminNavSection.DASHBOARD -> AdminDashboardScreen(
                                bundle = bundle,
                                onCreateTaskClick = { showCreateTaskDialog = true },
                                onOpenTask = openTaskDetail,
                                onGoToApprovals = { adminSection = AdminNavSection.APPROVALS },
                                onGoToTasks = { adminSection = AdminNavSection.TASKS },
                                onGoToAnnouncements = { adminSection = AdminNavSection.ANNOUNCEMENTS }
                            )

                            AdminNavSection.TASKS -> TasksScreen(
                                bundle = bundle,
                                onCreateTaskClick = { showCreateTaskDialog = true },
                                onOpenTask = openTaskDetail,
                                onQuickStartTask = { task ->
                                    viewModel.updateMemberTaskStatus(task, TaskStatus.IN_PROGRESS, 25L, task.loggedHours)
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
                                }
                            )

                            AdminNavSection.APPROVALS -> ApprovalsScreen(
                                bundle = bundle,
                                submittedQueue = submittedQueue,
                                onRefreshQueue = { viewModel.refreshSubmittedQueue(bundle.team, bundle.tasks) },
                                onOpenTask = openTaskDetail,
                                onReviewSubmission = { task, sub, decision, fb, manualPts, reason ->
                                    viewModel.reviewSubmission(task, sub, decision, fb, manualPts, reason)
                                }
                            )

                            AdminNavSection.LEADERBOARD -> LeaderboardScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId
                            )

                            AdminNavSection.UPDATES -> DailyUpdatesScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                revisions = revisionsState,
                                onLoadRevisions = { viewModel.selectDailyUpdateForRevisions(it) },
                                onSubmitOrRevise = { existing, date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att ->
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
                                        attachmentName = att
                                    )
                                }
                            )

                            AdminNavSection.TEAM -> TeamManagementScreen(
                                bundle = bundle,
                                currentUserId = viewModel.currentUserId,
                                appDownloadUrl = appDownloadUrl,
                                latestGeneratedInvite = latestGeneratedInvite,
                                isBusy = isBusy,
                                onSaveAppDownloadUrl = { url ->
                                    viewModel.saveAppDownloadUrl(bundle.team.id, url)
                                },
                                onGenerateInvite = { name, email, role, days ->
                                    viewModel.generateInvitation(bundle.team, email, name, role, days)
                                },
                                onClearGeneratedInvite = { viewModel.clearLatestGeneratedInvite() },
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
                                    if (targetType == "ANNOUNCEMENT") {
                                        adminSection = AdminNavSection.ANNOUNCEMENTS
                                    } else {
                                        openTaskDetail(targetId)
                                    }
                                }
                            )

                            AdminNavSection.SETTINGS -> ProfileAndSettingsScreen(
                                profile = profile,
                                currentUserId = viewModel.currentUserId,
                                fallbackName = effectiveName,
                                fallbackEmail = effectiveEmail,
                                fallbackPhotoUrl = photoUrl,
                                teams = teams,
                                pendingInvites = pendingInvites,
                                bundle = bundle,
                                onSaveProfile = { name, phone, title, bio, skills, notif ->
                                    viewModel.updateUserProfile(name, phone, title, bio, skills, notif)
                                },
                                onSelectTeam = { viewModel.selectTeam(it) },
                                onAcceptInvite = { viewModel.acceptInvitation(it) },
                                onCreateWorkspace = { name, desc, hrs ->
                                    viewModel.createWorkspace(name, desc, hrs)
                                },
                                onUpdateTeamSettings = { teamObj, name, desc, tz, hrs, selfRev ->
                                    viewModel.updateTeamSettings(teamObj, name, desc, tz, hrs, selfRev)
                                },
                                onJoinByToken = onJoinByToken,
                                onOpenTeamManagement = { adminSection = AdminNavSection.TEAM },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }

            if (isExpandedScreen) {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(modifier = Modifier.width(260.dp)) {
                            drawerContent()
                        }
                    },
                    content = scaffoldBody
                )
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                            drawerContent()
                        }
                    },
                    content = scaffoldBody
                )
            }
        }
    } else {
        // Member Mobile-First Bottom Navigation Architecture
        if (showMemberLeaderboard) {
            BackHandler { showMemberLeaderboard = false }
        }
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(snackbarData = data)
                }
            },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        if (showMemberLeaderboard) {
                            IconButton(
                                onClick = { showMemberLeaderboard = false },
                                modifier = Modifier.testTag("member_leaderboard_back")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (showMemberLeaderboard) "Leaderboard" else memberTab.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = bundle.team.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showMemberLeaderboard = !showMemberLeaderboard },
                            modifier = Modifier.testTag("member_leaderboard_shortcut")
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = "Leaderboard")
                        }
                        IconButton(
                            onClick = {
                                showMemberLeaderboard = false
                                memberTab = MemberNavTab.ALERTS
                                memberAlertsSubTab = 1
                            },
                            modifier = Modifier.testTag("member_announcements_shortcut")
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = "Announcements")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    MemberNavTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = !showMemberLeaderboard && memberTab == tab,
                            onClick = {
                                showMemberLeaderboard = false
                                memberTab = tab
                            },
                            icon = {
                                if (tab == MemberNavTab.ALERTS && bundle.unreadNotificationCount > 0) {
                                    BadgedBox(
                                        badge = { Badge { Text(bundle.unreadNotificationCount.toString()) } }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("member_nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OfflineBanner(isOnline = isOnline)
                if (showMemberLeaderboard) {
                    LeaderboardScreen(
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId
                    )
                } else when (memberTab) {
                    MemberNavTab.HOME -> MemberDashboardScreen(
                        memberName = effectiveName,
                        bundle = bundle,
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

                    MemberNavTab.UPDATES -> DailyUpdatesScreen(
                        bundle = bundle,
                        currentUserId = viewModel.currentUserId,
                        revisions = revisionsState,
                        onLoadRevisions = { viewModel.selectDailyUpdateForRevisions(it) },
                        onSubmitOrRevise = { existing, date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att ->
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
                                attachmentName = att
                            )
                        }
                    )

                    MemberNavTab.ALERTS -> Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(selectedTabIndex = memberAlertsSubTab) {
                            Tab(
                                selected = memberAlertsSubTab == 0,
                                onClick = { memberAlertsSubTab = 0 },
                                text = { Text("Notifications (${bundle.unreadNotificationCount})") }
                            )
                            Tab(
                                selected = memberAlertsSubTab == 1,
                                onClick = { memberAlertsSubTab = 1 },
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
                                    if (targetType == "ANNOUNCEMENT") {
                                        memberAlertsSubTab = 1
                                    } else {
                                        openTaskDetail(targetId)
                                    }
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
                        TabRow(selectedTabIndex = memberProfileSubTab) {
                            Tab(
                                selected = memberProfileSubTab == 0,
                                onClick = { memberProfileSubTab = 0 },
                                text = { Text("Settings") }
                            )
                            Tab(
                                selected = memberProfileSubTab == 1,
                                onClick = { memberProfileSubTab = 1 },
                                text = { Text("Portfolio") }
                            )
                            Tab(
                                selected = memberProfileSubTab == 2,
                                onClick = { memberProfileSubTab = 2 },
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
                                teams = teams,
                                pendingInvites = pendingInvites,
                                bundle = bundle,
                                onSaveProfile = { name, phone, title, bio, skills, notif ->
                                    viewModel.updateUserProfile(name, phone, title, bio, skills, notif)
                                },
                                onSelectTeam = { viewModel.selectTeam(it) },
                                onAcceptInvite = { viewModel.acceptInvitation(it) },
                                onCreateWorkspace = { name, desc, hrs ->
                                    viewModel.createWorkspace(name, desc, hrs)
                                },
                                onUpdateTeamSettings = { _, _, _, _, _, _ -> },
                                onJoinByToken = onJoinByToken,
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
            onDismiss = { showCreateTaskDialog = false },
            onSave = { title, desc, inst, cat, tags, prio, assignees, start, due, time, est ->
                viewModel.createTask(bundle.team, title, desc, inst, cat, tags, prio, assignees, start, due, time, est)
                showCreateTaskDialog = false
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
            onSave = { date, completed, wip, pending, challenges, blockers, tomorrow, hrs, att ->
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
                    attachmentName = att
                )
                showQuickDailyUpdateDialog = false
            }
        )
    }
}
