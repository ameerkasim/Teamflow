import { useCallback, useEffect, useRef, useState } from 'react';
import { Keyboard, X } from 'lucide-react';
import { useTeamFlowState } from './hooks/useTeamFlowState';
import { Layout, type NavSectionId } from './components/Layout';
import {
  AnnouncementModal,
  CreateWorkspaceModal,
  InviteMemberModal,
  JoinByTokenModal,
} from './components/WorkspaceModals';
import { DailyUpdateModal, TaskEditorModal } from './components/TaskModals';
import { WorkspaceQrModal } from './components/WorkspaceQrModal';
import { AuthAndOnboardingPage } from './pages/AuthAndOnboardingPage';
import { InvitationAcceptPage } from './pages/InvitationAcceptPage';
import { DashboardPage } from './pages/DashboardPage';
import { TasksPage } from './pages/TasksPage';
import { TaskDetailPage } from './pages/TaskDetailPage';
import { TaskCategoryPage } from './pages/TaskCategoryPage';
import { ApprovalsPage } from './pages/ApprovalsPage';
import { LeaderboardPage } from './pages/LeaderboardPage';
import { DailyUpdatesPage } from './pages/DailyUpdatesPage';
import { TeamPage } from './pages/TeamPage';
import { WorkspacePage } from './pages/WorkspacePage';
import { ReportsPage } from './pages/ReportsPage';
import { AnnouncementsPage } from './pages/AnnouncementsPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { MemberPortfolioPage, SettingsProfilePage } from './pages/SettingsAndPortfolioPage';
import { WorkPreviewPage } from './pages/WorkPreviewPage';
import {
  createWorkspace,
  generateInvitation,
  markNotificationRead,
  publishAnnouncement,
  signOutUser,
} from './services/teamService';
import {
  cancelScheduledTask,
  createScheduledTask,
  createTask,
  deleteScheduledTask,
  rescheduleTask,
  submitOrReviseDailyUpdate,
  triggerManualPublish,
  updateTaskByAdmin,
} from './services/taskService';
import { calculateMaxPoints } from './utils/analyticsAndPoints';
import { parseIstDateTimeToMillis } from './utils/istTime';
import { extractTokenFromInput } from './utils/inviteTokens';
import {
  KEYBOARD_SHORTCUT_GROUPS,
  isEditableTarget,
  resolveGoToSectionShortcut,
} from './utils/keyboardShortcuts';
import { type DailyUpdate, type TaskItem } from './types/models';
import { resolveWebNotificationSection } from './services/pushNotificationService';

function readInitialInviteToken(): string | null {
  if (typeof window === 'undefined') return null;
  const params = new URLSearchParams(window.location.search);
  const directToken = params.get('token');
  if (directToken && directToken.trim()) return directToken.trim();
  return extractTokenFromInput(window.location.href);
}

export function App() {
  const state = useTeamFlowState();
  const [inviteToken, setInviteToken] = useState<string | null>(readInitialInviteToken);
  const [activeSection, setActiveSection] = useState<NavSectionId>('dashboard');
  const [tasksInitialTab, setTasksInitialTab] = useState<'ACTIVE' | 'SCHEDULED'>('ACTIVE');
  const [selectedTaskId, setSelectedTaskId] = useState<string | null>(null);
  const [portfolioMemberUid, setPortfolioMemberUid] = useState<string | null>(null);

  // Shared modals
  const [createWsOpen, setCreateWsOpen] = useState(false);
  const [joinTokenOpen, setJoinTokenOpen] = useState(false);
  const [inviteMemberOpen, setInviteMemberOpen] = useState(false);
  const [announcementOpen, setAnnouncementOpen] = useState(false);
  const [taskEditorState, setTaskEditorState] = useState<{
    open: boolean;
    editing: TaskItem | null;
  }>({ open: false, editing: null });
  const [dailyModalState, setDailyModalState] = useState<{
    open: boolean;
    existing: DailyUpdate | null;
  }>({ open: false, existing: null });
  const [generatedQr, setGeneratedQr] = useState<{
    workspaceName: string;
    subtitle: string;
    webLink: string;
    deepLink: string;
    expiresAtMillis: number;
  } | null>(null);
  const [shortcutsHelpOpen, setShortcutsHelpOpen] = useState(false);
  const [pendingSearchFocus, setPendingSearchFocus] = useState(false);
  const [goChordPending, setGoChordPending] = useState(false);
  const goChordTimerRef = useRef<number | null>(null);

  // Reset detail selection when switching workspace
  useEffect(() => {
    setSelectedTaskId(null);
    setPortfolioMemberUid(null);
    setTasksInitialTab('ACTIVE');
  }, [state.activeTeam?.id]);

  // If member role drops admin privileges while viewing admin-only tab, return to dashboard
  useEffect(() => {
    if (
      !state.isPrivileged &&
      (activeSection === 'approvals' ||
        activeSection === 'team' ||
        activeSection === 'task_category')
    ) {
      setActiveSection('dashboard');
    }
  }, [state.isPrivileged, activeSection]);

  // Route incoming push notification deep links (?notifTeamId=... or SW click message)
  useEffect(() => {
    const target = state.pendingPushRoute;
    if (!target || !state.authUser || !state.workspacesLoaded || state.teams.length === 0) {
      return;
    }

    if (target.teamId && state.activeTeam?.id !== target.teamId) {
      const targetTeam = state.teams.find((t) => t.id === target.teamId);
      if (targetTeam) {
        void state.selectWorkspace(targetTeam.id);
        return;
      }
    }

    const activeWs = state.activeTeam;
    if (activeWs && target.notificationId) {
      void markNotificationRead(activeWs.id, target.notificationId).catch(() => {});
    }

    const decision = resolveWebNotificationSection({
      targetType: target.targetType,
      type: target.type,
      taskId: target.taskId,
      isPrivileged: state.isPrivileged,
    });
    setPortfolioMemberUid(null);
    setSelectedTaskId(decision.taskId || null);
    if (decision.openScheduledTab) {
      setTasksInitialTab('SCHEDULED');
    }
    setActiveSection(decision.section);

    if (typeof window !== 'undefined') {
      const url = new URL(window.location.href);
      let changed = false;
      for (const paramKey of [
        'notifTeamId',
        'notifTaskId',
        'notifType',
        'notifTargetType',
        'notifId',
      ]) {
        if (url.searchParams.has(paramKey)) {
          url.searchParams.delete(paramKey);
          changed = true;
        }
      }
      if (changed) {
        window.history.replaceState({}, '', url.toString());
      }
    }

    state.consumePendingPushRoute();
  }, [
    state.pendingPushRoute,
    state.authUser,
    state.workspacesLoaded,
    state.teams,
    state.activeTeam,
    state.isPrivileged,
    state.selectWorkspace,
    state.consumePendingPushRoute,
  ]);

  const clearGoChord = useCallback(() => {
    if (goChordTimerRef.current !== null) {
      window.clearTimeout(goChordTimerRef.current);
      goChordTimerRef.current = null;
    }
    setGoChordPending(false);
  }, []);

  const focusGlobalSearchInput = useCallback((): boolean => {
    const input = document.querySelector<HTMLInputElement>('[data-global-search="true"]');
    if (!input) return false;
    input.focus();
    input.select();
    return true;
  }, []);

  // Focus Tasks search input after navigating via '/' from a screen without a search box
  useEffect(() => {
    if (!pendingSearchFocus || activeSection !== 'tasks' || selectedTaskId) return;
    const raf = window.requestAnimationFrame(() => {
      focusGlobalSearchInput();
      setPendingSearchFocus(false);
    });
    return () => window.cancelAnimationFrame(raf);
  }, [pendingSearchFocus, activeSection, selectedTaskId, focusGlobalSearchInput]);

  // Global desktop keyboard shortcuts
  useEffect(() => {
    const workspaceReady = Boolean(state.authReady && state.authUser && state.activeTeam && !inviteToken);
    if (!workspaceReady) return;

    const anyModalOpen =
      shortcutsHelpOpen ||
      Boolean(generatedQr) ||
      taskEditorState.open ||
      dailyModalState.open ||
      announcementOpen ||
      inviteMemberOpen ||
      createWsOpen ||
      joinTokenOpen;

    const handleKeyDown = (e: KeyboardEvent) => {
      // Handle Escape regardless of focus (close topmost modal, blur search, or exit detail view)
      if (e.key === 'Escape') {
        clearGoChord();
        if (shortcutsHelpOpen) {
          e.preventDefault();
          setShortcutsHelpOpen(false);
          return;
        }
        if (generatedQr) {
          e.preventDefault();
          setGeneratedQr(null);
          return;
        }
        if (taskEditorState.open) {
          e.preventDefault();
          setTaskEditorState({ open: false, editing: null });
          return;
        }
        if (dailyModalState.open) {
          e.preventDefault();
          setDailyModalState({ open: false, existing: null });
          return;
        }
        if (announcementOpen) {
          e.preventDefault();
          setAnnouncementOpen(false);
          return;
        }
        if (inviteMemberOpen) {
          e.preventDefault();
          setInviteMemberOpen(false);
          return;
        }
        if (createWsOpen) {
          e.preventDefault();
          setCreateWsOpen(false);
          return;
        }
        if (joinTokenOpen) {
          e.preventDefault();
          setJoinTokenOpen(false);
          return;
        }
        const activeEl = document.activeElement as HTMLElement | null;
        if (activeEl?.getAttribute('data-global-search') === 'true') {
          activeEl.blur();
          return;
        }
        if (selectedTaskId) {
          e.preventDefault();
          setSelectedTaskId(null);
          return;
        }
        if (portfolioMemberUid) {
          e.preventDefault();
          setPortfolioMemberUid(null);
          return;
        }
        return;
      }

      if (e.metaKey || e.ctrlKey || e.altKey) return;
      if (isEditableTarget(e.target)) return;

      // Toggle shortcuts help modal with '?'
      if (e.key === '?') {
        e.preventDefault();
        clearGoChord();
        setShortcutsHelpOpen((prev) => !prev);
        return;
      }

      if (anyModalOpen) return;

      const lower = e.key.toLowerCase();

      // Complete two-key "G + <key>" navigation chord
      if (goChordPending) {
        e.preventDefault();
        clearGoChord();
        const targetSection = resolveGoToSectionShortcut(lower, state.isPrivileged);
        if (targetSection) {
          setSelectedTaskId(null);
          setPortfolioMemberUid(null);
          setActiveSection(targetSection);
        }
        return;
      }

      // Start "G + <key>" navigation chord
      if (lower === 'g' && !e.shiftKey) {
        e.preventDefault();
        setGoChordPending(true);
        goChordTimerRef.current = window.setTimeout(() => {
          setGoChordPending(false);
          goChordTimerRef.current = null;
        }, 1200);
        return;
      }

      // '/' -> Focus active search input (or jump to Tasks and focus search)
      if (e.key === '/' && !e.shiftKey) {
        e.preventDefault();
        if (!focusGlobalSearchInput()) {
          setSelectedTaskId(null);
          setPortfolioMemberUid(null);
          setActiveSection('tasks');
          setPendingSearchFocus(true);
        }
        return;
      }

      // 'C' -> Create a new task
      if (lower === 'c' && !e.shiftKey) {
        e.preventDefault();
        if (state.isPrivileged) {
          setTaskEditorState({ open: true, editing: null });
        } else {
          state.showToast('Only workspace admins can create tasks.', 'info');
        }
        return;
      }

      // 'U' -> Open Daily Standup Update modal
      if (lower === 'u' && !e.shiftKey && state.activeTeam) {
        e.preventDefault();
        setDailyModalState({
          open: true,
          existing:
            state.myTodayUpdate && state.activeTeam.allowSelfRevision ? state.myTodayUpdate : null,
        });
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [
    state.authReady,
    state.authUser,
    state.activeTeam,
    state.isPrivileged,
    state.myTodayUpdate,
    state.showToast,
    inviteToken,
    shortcutsHelpOpen,
    generatedQr,
    taskEditorState.open,
    dailyModalState.open,
    announcementOpen,
    inviteMemberOpen,
    createWsOpen,
    joinTokenOpen,
    selectedTaskId,
    portfolioMemberUid,
    goChordPending,
    clearGoChord,
    focusGlobalSearchInput,
  ]);

  useEffect(() => () => clearGoChord(), [clearGoChord]);

  const clearInviteUrlParam = () => {
    setInviteToken(null);
    if (typeof window !== 'undefined') {
      const url = new URL(window.location.href);
      if (url.pathname === '/invite' || url.searchParams.has('token')) {
        url.pathname = '/';
        url.searchParams.delete('token');
        url.searchParams.delete('dl');
        window.history.replaceState({}, '', url.toString());
      }
    }
  };

  const renderToast = () =>
    state.toast && (
      <div className="fixed bottom-5 right-5 z-60 max-w-sm">
        <div
          className={`rounded-2xl px-4 py-3 shadow-lg border flex items-center justify-between gap-3 text-xs sm:text-sm font-semibold ${
            state.toast.tone === 'error'
              ? 'bg-[#FEE2E2] border-red-300 text-[#B91C1C]'
              : state.toast.tone === 'success'
                ? 'bg-[#171717] border-[#171717] text-[#C8DE75]'
                : 'bg-[#171717] border-[#171717] text-white'
          }`}
        >
          <span>{state.toast.text}</span>
          <button type="button" onClick={state.dismissToast} aria-label="Dismiss notification">
            <X className="h-4 w-4 opacity-80" />
          </button>
        </div>
      </div>
    );

  // Loading Firebase auth initialization
  if (!state.authReady) {
    return (
      <div className="min-h-screen bg-[#F7F4F3] flex flex-col items-center justify-center gap-3 p-6">
        <img
          src="/assets/issac-ttm-logo.png"
          alt="ISSAC TEAM TASK MANAGEMENT"
          className="h-14 w-14 rounded-3xl object-cover border border-[#EBE7E5] shadow-sm animate-pulse"
        />
        <p className="text-sm font-bold text-[#171717]">
          Connecting to ISSAC TEAM TASK MANAGEMENT Workspace...
        </p>
      </div>
    );
  }

  // Dedicated invite acceptance route (?token=... or /invite?token=...)
  if (inviteToken) {
    return (
      <>
        <InvitationAcceptPage
          rawToken={inviteToken}
          authUser={state.authUser}
          currentUserName={state.currentUserName}
          currentUserEmail={state.email}
          onJoinSuccess={(teamId) => {
            void state.selectWorkspace(teamId);
            clearInviteUrlParam();
            setActiveSection('workspace');
          }}
          onDismiss={clearInviteUrlParam}
          onShowToast={state.showToast}
        />
        {renderToast()}
      </>
    );
  }

  // Signed-out or Workspace Onboarding Gate
  if (!state.authUser || (state.workspacesLoaded && !state.activeTeam)) {
    return (
      <>
        <AuthAndOnboardingPage
          authUser={state.authUser}
          currentUserName={state.currentUserName}
          currentEmail={state.email}
          pendingInviteTeams={state.pendingInviteTeams}
          onOpenCreateWorkspace={() => setCreateWsOpen(true)}
          onOpenJoinByToken={() => setJoinTokenOpen(true)}
          onShowToast={state.showToast}
        />
        <CreateWorkspaceModal
          open={createWsOpen}
          onClose={() => setCreateWsOpen(false)}
          onCreate={async (payload) => {
            const newId = await createWorkspace({
              ...payload,
              creatorName: state.currentUserName,
              creatorEmail: state.email,
              creatorPhotoUrl: state.authUser?.photoURL,
            });
            await state.selectWorkspace(newId);
            state.showToast(`Created "${payload.name}" workspace!`, 'success');
          }}
        />
        <JoinByTokenModal
          open={joinTokenOpen}
          onClose={() => setJoinTokenOpen(false)}
          onResolveToken={(tok) => setInviteToken(tok)}
        />
        {renderToast()}
      </>
    );
  }

  // Loading active workspace after sign-in
  if (!state.activeTeam) {
    return (
      <div className="min-h-screen bg-[#F7F4F3] flex items-center justify-center p-6">
        <p className="text-sm font-semibold text-[#525252]">Loading your workspace...</p>
      </div>
    );
  }

  const activeTeam = state.activeTeam;
  const selectedPortfolioMember = portfolioMemberUid
    ? state.members.find((m) => m.uid === portfolioMemberUid) || null
    : null;

  const navigateTo = (section: NavSectionId) => {
    setSelectedTaskId(null);
    setPortfolioMemberUid(null);
    if (section === 'tasks') {
      setTasksInitialTab('ACTIVE');
    }
    setActiveSection(section);
  };

  const openScheduledTasks = () => {
    setSelectedTaskId(null);
    setPortfolioMemberUid(null);
    setTasksInitialTab('SCHEDULED');
    setActiveSection('tasks');
  };

  const openTaskDetail = (taskId: string) => {
    setPortfolioMemberUid(null);
    setSelectedTaskId(taskId);
    setActiveSection('tasks');
  };

  const openMemberPortfolio = (memberUid: string) => {
    setSelectedTaskId(null);
    setPortfolioMemberUid(memberUid);
    setActiveSection('portfolio');
  };

  const renderMainContent = () => {
    if (activeSection === 'portfolio' && selectedPortfolioMember) {
      return (
        <MemberPortfolioPage
          team={activeTeam}
          member={selectedPortfolioMember}
          viewerUid={state.uid}
          isPrivileged={state.isPrivileged}
          tasks={state.tasks}
          dailyUpdates={state.dailyUpdates}
          pointTransactions={state.pointTransactions}
          onBack={() => navigateTo(state.isPrivileged ? 'team' : 'settings')}
          onShowToast={state.showToast}
        />
      );
    }

    if (activeSection === 'tasks' && selectedTaskId) {
      return (
        <TaskDetailPage
          team={activeTeam}
          taskId={selectedTaskId}
          uid={state.uid}
          currentUserName={state.currentUserName}
          currentRole={state.currentRole}
          isPrivileged={state.isPrivileged}
          members={state.members}
          storedAssignments={state.taskAssignments}
          onBack={() => setSelectedTaskId(null)}
          onEditTask={(t) => setTaskEditorState({ open: true, editing: t })}
          onShowToast={state.showToast}
        />
      );
    }

    switch (activeSection) {
      case 'dashboard':
        return (
          <DashboardPage
            activeTeam={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isPrivileged={state.isPrivileged}
            members={state.members}
            tasks={state.tasks}
            scheduledTasks={state.scheduledTasks}
            dailyUpdates={state.dailyUpdates}
            myTodayUpdate={state.myTodayUpdate}
            announcements={state.announcements}
            approvalHistory={state.approvalHistory}
            pointTransactions={state.pointTransactions}
            pointAdjustments={state.pointAdjustments}
            joinRequests={state.joinRequests}
            onNavigate={navigateTo}
            onOpenScheduledTasks={openScheduledTasks}
            onSelectTask={openTaskDetail}
            onOpenCreateTask={() => setTaskEditorState({ open: true, editing: null })}
            onOpenDailyUpdate={() =>
              setDailyModalState({
                open: true,
                existing:
                  state.myTodayUpdate && activeTeam.allowSelfRevision ? state.myTodayUpdate : null,
              })
            }
            onOpenInviteMember={() => setInviteMemberOpen(true)}
          />
        );
      case 'tasks':
        return (
          <TasksPage
            tasks={state.tasks}
            scheduledTasks={state.scheduledTasks}
            storedAssignments={state.taskAssignments}
            members={state.members}
            uid={state.uid}
            isPrivileged={state.isPrivileged}
            initialTab={tasksInitialTab}
            onSelectTask={openTaskDetail}
            onOpenCreateTask={() => setTaskEditorState({ open: true, editing: null })}
            onRescheduleScheduled={async (scheduleId, newDate, newTime, newMillis) => {
              try {
                await rescheduleTask(activeTeam.id, scheduleId, newDate, newTime, newMillis);
                state.showToast('Schedule updated (IST)!', 'success');
              } catch (err: unknown) {
                state.showToast(
                  err instanceof Error ? err.message : 'Could not update schedule.',
                  'error'
                );
              }
            }}
            onCancelScheduled={async (sched) => {
              try {
                await cancelScheduledTask(
                  activeTeam.id,
                  sched.id,
                  sched.title,
                  state.currentUserName
                );
                state.showToast('Scheduled task cancelled.', 'info');
              } catch (err: unknown) {
                state.showToast(
                  err instanceof Error ? err.message : 'Could not cancel scheduled task.',
                  'error'
                );
              }
            }}
            onPublishScheduledNow={async (sched) => {
              const res = await triggerManualPublish(activeTeam.id, sched.id);
              if (res.success) {
                state.showToast('Scheduled task published & assigned!', 'success');
              } else {
                state.showToast(res.reason || 'Could not publish scheduled task.', 'error');
              }
            }}
            onDeleteScheduled={async (sched) => {
              try {
                await deleteScheduledTask(activeTeam.id, sched.id);
                state.showToast('Scheduled task removed.', 'info');
              } catch (err: unknown) {
                state.showToast(
                  err instanceof Error ? err.message : 'Could not remove scheduled task.',
                  'error'
                );
              }
            }}
          />
        );
      case 'task_category':
        return (
          <TaskCategoryPage
            team={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isPrivileged={state.isPrivileged}
            tasks={state.tasks}
            storedAssignments={state.taskAssignments}
            members={state.members}
            pointTransactions={state.pointTransactions}
            dailyUpdates={state.dailyUpdates}
            onSelectTask={openTaskDetail}
            onShowToast={state.showToast}
          />
        );
      case 'approvals':
        return (
          <ApprovalsPage
            team={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isPrivileged={state.isPrivileged}
            tasks={state.tasks}
            approvalHistory={state.approvalHistory}
            pointAdjustments={state.pointAdjustments}
            onSelectTask={openTaskDetail}
            onShowToast={state.showToast}
          />
        );
      case 'work_preview':
        return (
          <WorkPreviewPage
            team={activeTeam}
            uid={state.uid}
            isPrivileged={state.isPrivileged}
            tasks={state.tasks}
            members={state.members}
            onSelectTask={openTaskDetail}
            onShowToast={state.showToast}
          />
        );
      case 'leaderboard':
        return (
          <LeaderboardPage
            team={activeTeam}
            members={state.members}
            pointTransactions={state.pointTransactions}
            pointAdjustments={state.pointAdjustments}
            uid={state.uid}
            isPrivileged={state.isPrivileged}
            currentUserName={state.currentUserName}
            onShowToast={state.showToast}
          />
        );
      case 'daily_updates':
        return (
          <DailyUpdatesPage
            team={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isPrivileged={state.isPrivileged}
            dailyUpdates={state.dailyUpdates}
            myTodayUpdate={state.myTodayUpdate}
            members={state.members}
            onOpenLogModal={(existing) => setDailyModalState({ open: true, existing })}
            onShowToast={state.showToast}
          />
        );
      case 'team':
        return (
          <TeamPage
            team={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isOwner={state.isOwner}
            isPrivileged={state.isPrivileged}
            members={state.members}
            invitations={state.invitations}
            joinRequests={state.joinRequests}
            activityLogs={state.activityLogs}
            onOpenInviteModal={() => setInviteMemberOpen(true)}
            onViewPortfolio={openMemberPortfolio}
            onShowToast={state.showToast}
          />
        );
      case 'workspace':
        return (
          <WorkspacePage
            team={activeTeam}
            teams={state.teams}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isOwner={state.isOwner}
            isPrivileged={state.isPrivileged}
            members={state.members}
            tasks={state.tasks}
            announcements={state.announcements}
            sharedFiles={state.sharedFiles}
            invitations={state.invitations}
            joinRequests={state.joinRequests}
            activityLogs={state.activityLogs}
            activeShareableInvite={state.activeShareableInvite}
            onSwitchWorkspace={state.selectWorkspace}
            onOpenCreateWorkspace={() => setCreateWsOpen(true)}
            onOpenJoinByToken={() => setJoinTokenOpen(true)}
            onOpenInviteMember={() => setInviteMemberOpen(true)}
            onViewPortfolio={openMemberPortfolio}
            onWorkspaceDeleted={(nextTeamId) => {
              void state.selectWorkspace(nextTeamId || '');
              setSelectedTaskId(null);
              setActiveSection('dashboard');
            }}
            onShowToast={state.showToast}
          />
        );
      case 'reports':
        return (
          <ReportsPage
            team={activeTeam}
            uid={state.uid}
            currentUserName={state.currentUserName}
            isPrivileged={state.isPrivileged}
            members={state.members}
            tasks={state.tasks}
            dailyUpdates={state.dailyUpdates}
            approvalHistory={state.approvalHistory}
            reports={state.reports}
            onShowToast={state.showToast}
          />
        );
      case 'announcements':
        return (
          <AnnouncementsPage
            teamId={activeTeam.id}
            uid={state.uid}
            isPrivileged={state.isPrivileged}
            announcements={state.announcements}
            onOpenPublish={() => setAnnouncementOpen(true)}
            onShowToast={state.showToast}
          />
        );
      case 'notifications':
        return (
          <NotificationsPage
            teamId={activeTeam.id}
            isPrivileged={state.isPrivileged}
            notifications={state.notifications}
            onNavigate={navigateTo}
            onOpenScheduledTasks={openScheduledTasks}
            onSelectTask={openTaskDetail}
            onShowToast={state.showToast}
          />
        );
      case 'settings':
      default:
        return (
          <SettingsProfilePage
            uid={state.uid}
            userProfile={state.userProfile}
            currentUserName={state.currentUserName}
            currentUserEmail={state.email}
            currentUserPhoto={state.userProfile?.photoUrl || state.authUser?.photoURL}
            activeTeam={activeTeam}
            onViewPortfolio={openMemberPortfolio}
            onShowToast={state.showToast}
          />
        );
    }
  };

  return (
    <>
      <Layout
        activeSection={activeSection}
        onSelectSection={navigateTo}
        activeTeam={activeTeam}
        teams={state.teams}
        onSwitchWorkspace={state.selectWorkspace}
        onOpenCreateWorkspace={() => setCreateWsOpen(true)}
        onOpenJoinByToken={() => setJoinTokenOpen(true)}
        currentUserName={state.currentUserName}
        currentUserEmail={state.email}
        currentUserPhoto={state.userProfile?.photoUrl || state.authUser?.photoURL}
        currentRole={state.currentRole}
        isPrivileged={state.isPrivileged}
        isOnline={state.isOnline}
        pendingApprovalCount={state.pendingApprovalCount}
        unreadNotificationsCount={state.unreadNotificationsCount}
        unreadAnnouncementsCount={state.unreadAnnouncementsCount}
        pendingJoinRequestsCount={state.pendingJoinRequestsCount}
        onSignOut={() => signOutUser()}
        onOpenShortcuts={() => setShortcutsHelpOpen(true)}
      >
        {renderMainContent()}
      </Layout>

      {/* Shared Workspace & Task Modals */}
      {taskEditorState.open && (
        <TaskEditorModal
          open={taskEditorState.open}
          team={activeTeam}
          members={state.members}
          editingTask={taskEditorState.editing}
          onClose={() => setTaskEditorState({ open: false, editing: null })}
          onSave={async (payload) => {
            if (taskEditorState.editing) {
              await updateTaskByAdmin({
                task: taskEditorState.editing,
                ...payload,
                actorName: state.currentUserName,
                team: activeTeam,
              });
              state.showToast('Task updated!', 'success');
            } else if (
              payload.isScheduled &&
              payload.scheduledPublishDate &&
              payload.scheduledPublishTime &&
              payload.scheduledPublishAtMillis
            ) {
              const durationHrs = Math.max(1, Number(payload.dueDurationHours) || 24);
              const explicitDeadline = payload.dueDate
                ? parseIstDateTimeToMillis(payload.dueDate, payload.dueTime || '18:00')
                : null;
              const expectedDeadline =
                payload.dueDurationHours && payload.dueDurationHours > 0
                  ? payload.scheduledPublishAtMillis + durationHrs * 3_600_000
                  : (explicitDeadline ?? payload.scheduledPublishAtMillis + 24 * 3_600_000);
              const computedMaxPoints = Math.max(
                10,
                calculateMaxPoints(payload.scheduledPublishAtMillis, expectedDeadline) || 100
              );
              const finalScheduledMaxPoints =
                payload.maxPointsOverride !== undefined &&
                payload.maxPointsOverride !== null &&
                payload.maxPointsOverride > 0
                  ? payload.maxPointsOverride
                  : computedMaxPoints;
              await createScheduledTask(activeTeam.id, {
                title: payload.title,
                description: payload.description,
                instructions: payload.instructions,
                category: payload.category,
                tags: payload.tags,
                priority: payload.priority,
                targetMode: payload.targetMode || 'ALL',
                targetDepartments: payload.targetDepartments,
                targetAcademicYears: payload.targetAcademicYears,
                targetSections: payload.targetSections,
                targetMemberUids: payload.assignees.map((m) => m.uid),
                targetMemberNames: payload.assignees.map((m) => m.displayName),
                scheduledPublishAtMillis: payload.scheduledPublishAtMillis,
                scheduledPublishDate: payload.scheduledPublishDate,
                scheduledPublishTime: payload.scheduledPublishTime,
                timezone: 'Asia/Kolkata',
                estimatedHours: payload.estimatedHours,
                maxPoints: finalScheduledMaxPoints,
                dueDurationHours: durationHrs,
                dueDate: payload.dueDate,
                dueTime: payload.dueTime,
                adminUid: activeTeam.adminUid,
                createdByName: state.currentUserName,
              });
              state.showToast(
                `Task scheduled for ${payload.scheduledPublishDate} ${payload.scheduledPublishTime} IST!`,
                'success'
              );
            } else {
              await createTask({
                team: activeTeam,
                ...payload,
                createdByName: state.currentUserName,
              });
              state.showToast('Task created successfully!', 'success');
            }
          }}
        />
      )}

      {dailyModalState.open && (
        <DailyUpdateModal
          open={dailyModalState.open}
          existing={dailyModalState.existing}
          onClose={() => setDailyModalState({ open: false, existing: null })}
          onSubmit={async (payload) => {
            await submitOrReviseDailyUpdate({
              team: activeTeam,
              existingUpdate: dailyModalState.existing,
              memberName: state.currentUserName,
              ...payload,
            });
            state.showToast('Daily standup update saved!', 'success');
          }}
        />
      )}

      <AnnouncementModal
        open={announcementOpen}
        onClose={() => setAnnouncementOpen(false)}
        onPublish={async (payload) => {
          await publishAnnouncement({
            team: activeTeam,
            ...payload,
            authorName: state.currentUserName,
          });
          state.showToast('Announcement published to workspace!', 'success');
        }}
      />

      <InviteMemberModal
        open={inviteMemberOpen}
        isOwner={state.isOwner}
        onClose={() => setInviteMemberOpen(false)}
        onGenerate={async (payload) => {
          const res = await generateInvitation({
            team: activeTeam,
            ...payload,
            invitedByName: state.currentUserName,
          });
          setGeneratedQr({
            workspaceName: activeTeam.name,
            subtitle: `Targeted invite for ${payload.invitedName} (${payload.email})`,
            webLink: res.webLinkUrl,
            deepLink: res.deepLinkUrl,
            expiresAtMillis: res.invitation.expiresAtMillis,
          });
          state.showToast(`Invitation generated for ${payload.invitedName}!`, 'success');
        }}
      />

      <CreateWorkspaceModal
        open={createWsOpen}
        onClose={() => setCreateWsOpen(false)}
        onCreate={async (payload) => {
          const newId = await createWorkspace({
            ...payload,
            creatorName: state.currentUserName,
            creatorEmail: state.email,
            creatorPhotoUrl: state.authUser?.photoURL,
          });
          await state.selectWorkspace(newId);
          setActiveSection('workspace');
          state.showToast(`Created "${payload.name}" workspace!`, 'success');
        }}
      />

      <JoinByTokenModal
        open={joinTokenOpen}
        onClose={() => setJoinTokenOpen(false)}
        onResolveToken={(tok) => setInviteToken(tok)}
      />

      {generatedQr && (
        <WorkspaceQrModal
          open={Boolean(generatedQr)}
          workspaceName={generatedQr.workspaceName}
          subtitle={generatedQr.subtitle}
          webLink={generatedQr.webLink}
          deepLink={generatedQr.deepLink}
          expiresAtMillis={generatedQr.expiresAtMillis}
          onClose={() => setGeneratedQr(null)}
          onCopied={(msg) => state.showToast(msg, 'success')}
        />
      )}

      {shortcutsHelpOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
          onClick={() => setShortcutsHelpOpen(false)}
        >
          <div
            className="w-full max-w-lg rounded-3xl bg-white border border-[#EBE7E5] shadow-2xl overflow-hidden"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="px-6 py-4 border-b border-[#EBE7E5] flex items-center justify-between bg-[#F7F4F3]">
              <div className="flex items-center gap-2.5">
                <span className="h-9 w-9 rounded-2xl bg-[#171717] text-[#C8DE75] flex items-center justify-center">
                  <Keyboard className="h-4 w-4" />
                </span>
                <div>
                  <h3 className="text-base font-extrabold text-[#171717]">Keyboard Shortcuts</h3>
                  <p className="text-xs text-[#777777]">Desktop navigation &amp; quick actions</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setShortcutsHelpOpen(false)}
                className="h-8 w-8 rounded-full hover:bg-[#EBE7E5] flex items-center justify-center text-[#525252]"
                aria-label="Close keyboard shortcuts"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="p-6 space-y-5 max-h-[75vh] overflow-y-auto">
              {KEYBOARD_SHORTCUT_GROUPS.map((group) => {
                const visibleItems = group.items.filter(
                  (item) => !item.adminOnly || state.isPrivileged
                );
                if (visibleItems.length === 0) return null;
                return (
                  <div key={group.title} className="space-y-2.5">
                    <h4 className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">
                      {group.title}
                    </h4>
                    <div className="divide-y divide-[#F0ECEA] rounded-2xl border border-[#EBE7E5] bg-[#FAF8F7]">
                      {visibleItems.map((item) => (
                        <div
                          key={item.description}
                          className="flex items-center justify-between gap-4 px-4 py-2.5 text-sm"
                        >
                          <span className="font-medium text-[#171717]">{item.description}</span>
                          <span className="flex items-center gap-1 shrink-0">
                            {item.keys.map((k, idx) => (
                              <span key={`${item.description}-${k}`} className="inline-flex items-center gap-1">
                                {idx > 0 && (
                                  <span className="text-[10px] font-semibold text-[#777777]">then</span>
                                )}
                                <kbd className="min-w-6 h-6 px-2 rounded-lg border border-[#DCD6D2] bg-white shadow-2xs inline-flex items-center justify-center text-xs font-bold text-[#171717]">
                                  {k}
                                </kbd>
                              </span>
                            ))}
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {goChordPending && (
        <div className="fixed bottom-5 left-1/2 -translate-x-1/2 z-50 rounded-full bg-[#171717] text-white px-4 py-2 text-xs font-semibold shadow-lg flex items-center gap-2 border border-[#333333]">
          <kbd className="rounded bg-[#C8DE75] text-[#171717] px-1.5 py-0.5 text-[11px] font-extrabold">
            G
          </kbd>
          <span>Press D Dashboard · T Tasks · P Preview · W Workspace · R Reports · ? Help</span>
        </div>
      )}

      {renderToast()}
    </>
  );
}

export default App;
