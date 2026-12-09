import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import { auth } from '../firebase/config';
import {
  isTeamOwner,
  isTeamPrivileged,
  teamRoleFor,
  type ActivityLog,
  type Announcement,
  type ApprovalHistory,
  type DailyUpdate,
  type MemberRole,
  type PointAdjustment,
  type PointTransaction,
  type ScheduledTask,
  type TaskAssignment,
  type TaskItem,
  type Team,
  type TeamInvitation,
  type TeamMember,
  type TeamNotification,
  type TeamReport,
  type UserProfile,
  type WorkspaceJoinRequest,
  type WorkspaceSharedFile,
} from '../types/models';
import {
  ensureUserProfileAndPersonalWorkspace,
  persistActiveTeamId,
  resolveAuthenticatedDisplayName,
  subscribeActivityLogs,
  subscribeAnnouncements,
  subscribeInvitations,
  subscribeJoinRequests,
  subscribeNotifications,
  subscribePendingInviteTeams,
  subscribeReports,
  subscribeTeamMembers,
  subscribeUserProfile,
  subscribeUserTeams,
  subscribeWorkspaceSharedFiles,
} from '../services/teamService';
import {
  subscribeApprovalHistory,
  subscribeDailyUpdates,
  subscribePointAdjustments,
  subscribePointTransactions,
  subscribeToScheduledTasks,
  subscribeTaskAssignments,
  subscribeTasks,
} from '../services/taskService';
import { todayDate } from '../utils/istTime';
import { isShareableInvitation } from '../types/models';
import {
  ensurePushServiceWorkerRegistration,
  parsePushDeepLinkFromSearch,
  parsePushDeepLinkPayload,
  registerWebFcmToken,
  showBrowserNotificationIfEligible,
  subscribeWebForegroundMessages,
  type PushDeepLinkTarget,
} from '../services/pushNotificationService';

export interface ToastMessage {
  id: number;
  text: string;
  tone: 'info' | 'success' | 'error';
}

export function useTeamFlowState() {
  const [authUser, setAuthUser] = useState<User | null>(auth.currentUser);
  const [authReady, setAuthReady] = useState(false);
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [toast, setToast] = useState<ToastMessage | null>(null);
  const [pendingPushRoute, setPendingPushRoute] = useState<PushDeepLinkTarget | null>(() =>
    typeof window !== 'undefined' ? parsePushDeepLinkFromSearch(window.location.search) : null
  );
  const initialNotifsLoadedRef = useRef(false);
  const seenNotifIdsRef = useRef<Set<string>>(new Set());
  const syncedFcmUidRef = useRef<string>('');

  const [userProfile, setUserProfile] = useState<UserProfile | null>(null);
  const [teams, setTeams] = useState<Team[]>([]);
  const [pendingInviteTeams, setPendingInviteTeams] = useState<Team[]>([]);
  const [selectedTeamId, setSelectedTeamId] = useState<string>('');
  const [workspacesLoaded, setWorkspacesLoaded] = useState(false);

  const [members, setMembers] = useState<TeamMember[]>([]);
  const [invitations, setInvitations] = useState<TeamInvitation[]>([]);
  const [joinRequests, setJoinRequests] = useState<WorkspaceJoinRequest[]>([]);
  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [taskAssignments, setTaskAssignments] = useState<TaskAssignment[]>([]);
  const [dailyUpdates, setDailyUpdates] = useState<DailyUpdate[]>([]);
  const [announcements, setAnnouncements] = useState<Announcement[]>([]);
  const [notifications, setNotifications] = useState<TeamNotification[]>([]);
  const [approvalHistory, setApprovalHistory] = useState<ApprovalHistory[]>([]);
  const [activityLogs, setActivityLogs] = useState<ActivityLog[]>([]);
  const [reports, setReports] = useState<TeamReport[]>([]);
  const [pointTransactions, setPointTransactions] = useState<PointTransaction[]>([]);
  const [pointAdjustments, setPointAdjustments] = useState<PointAdjustment[]>([]);
  const [scheduledTasks, setScheduledTasks] = useState<ScheduledTask[]>([]);
  const [sharedFiles, setSharedFiles] = useState<WorkspaceSharedFile[]>([]);

  const showToast = useCallback((text: string, tone: ToastMessage['tone'] = 'info') => {
    setToast({ id: Date.now(), text, tone });
  }, []);

  const dismissToast = useCallback(() => setToast(null), []);
  const consumePendingPushRoute = useCallback(() => setPendingPushRoute(null), []);

  useEffect(() => {
    if (!toast) return;
    const t = window.setTimeout(() => setToast(null), 4200);
    return () => window.clearTimeout(t);
  }, [toast]);

  // Listen to notificationclick postMessage events forwarded by firebase-messaging-sw.js
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return;
    const onSwMessage = (event: MessageEvent) => {
      if (event.data?.type === 'ISSAC_TTM_NOTIFICATION_CLICK') {
        const parsed = parsePushDeepLinkPayload(
          (event.data?.payload || {}) as Record<string, unknown>
        );
        if (parsed) {
          setPendingPushRoute(parsed);
        }
      }
    };
    navigator.serviceWorker.addEventListener('message', onSwMessage);
    return () => navigator.serviceWorker.removeEventListener('message', onSwMessage);
  }, []);

  // Connectivity monitor
  useEffect(() => {
    const onUp = () => setIsOnline(true);
    const onDown = () => setIsOnline(false);
    window.addEventListener('online', onUp);
    window.addEventListener('offline', onDown);
    return () => {
      window.removeEventListener('online', onUp);
      window.removeEventListener('offline', onDown);
    };
  }, []);

  // Firebase Auth listener & automatic profile/personal workspace sync
  useEffect(() => {
    const unsub = onAuthStateChanged(auth, async (user) => {
      setAuthUser(user);
      setAuthReady(true);
      if (!user) {
        setUserProfile(null);
        setTeams([]);
        setPendingInviteTeams([]);
        setSelectedTeamId('');
        setWorkspacesLoaded(false);
        return;
      }
      try {
        await ensureUserProfileAndPersonalWorkspace(user, true);
      } catch (err) {
        console.error('ensureUserProfileAndPersonalWorkspace failed', err);
      }
    });
    return () => unsub();
  }, []);

  const uid = authUser?.uid || '';
  const email = (userProfile?.email || authUser?.email || '').trim().toLowerCase();

  // User profile & teams
  useEffect(() => {
    if (!uid) return;
    const unsubProfile = subscribeUserProfile(uid, (p) => {
      setUserProfile(p);
    });
    const unsubTeams = subscribeUserTeams(uid, (loadedTeams) => {
      setTeams(loadedTeams);
      setWorkspacesLoaded(true);
    });
    return () => {
      unsubProfile();
      unsubTeams();
    };
  }, [uid]);

  useEffect(() => {
    if (!uid || !email) {
      setPendingInviteTeams([]);
      return;
    }
    return subscribePendingInviteTeams(email, uid, setPendingInviteTeams);
  }, [uid, email]);

  // Keep Web FCM token synced & listen to foreground FCM messages when alerts are enabled
  const alertsEnabled = userProfile?.notificationsEnabled !== false;
  useEffect(() => {
    if (!uid) {
      syncedFcmUidRef.current = '';
      return;
    }
    void ensurePushServiceWorkerRegistration();
    if (alertsEnabled && typeof window !== 'undefined' && 'Notification' in window && Notification.permission === 'granted') {
      if (syncedFcmUidRef.current !== uid) {
        syncedFcmUidRef.current = uid;
        void registerWebFcmToken(uid, true);
      }
    }
    const unsubFg = subscribeWebForegroundMessages((payload) => {
      if (alertsEnabled) {
        showToast(`${payload.title}: ${payload.body}`, 'info');
      }
    });
    return () => unsubFg();
  }, [uid, alertsEnabled, showToast]);

  // Resolve active team
  const activeTeam = useMemo<Team | null>(() => {
    if (teams.length === 0) return null;
    const desired = selectedTeamId || userProfile?.activeTeamId || '';
    return teams.find((t) => t.id === desired) || teams[0];
  }, [teams, selectedTeamId, userProfile?.activeTeamId]);

  const selectWorkspace = useCallback(
    async (teamId: string) => {
      setSelectedTeamId(teamId);
      if (uid && teamId) {
        try {
          await persistActiveTeamId(uid, teamId);
        } catch {
          // Best-effort persistence
        }
      }
    },
    [uid]
  );

  const isOwner = Boolean(activeTeam && uid && isTeamOwner(activeTeam, uid));
  const isPrivileged = Boolean(activeTeam && uid && isTeamPrivileged(activeTeam, uid));
  const currentRole: MemberRole = activeTeam && uid ? teamRoleFor(activeTeam, uid) : 'MEMBER';
  const currentUserName = useMemo(() => {
    const profileName = userProfile?.displayName?.trim();
    if (profileName) return profileName;
    return resolveAuthenticatedDisplayName(authUser?.displayName, authUser?.email);
  }, [userProfile?.displayName, authUser?.displayName, authUser?.email]);

  // Subscribe to workspace-scoped collections
  useEffect(() => {
    if (!activeTeam || !uid) {
      setMembers([]);
      setInvitations([]);
      setJoinRequests([]);
      setTasks([]);
      setTaskAssignments([]);
      setDailyUpdates([]);
      setAnnouncements([]);
      setNotifications([]);
      setApprovalHistory([]);
      setActivityLogs([]);
      setReports([]);
      setPointTransactions([]);
      setPointAdjustments([]);
      setScheduledTasks([]);
      setSharedFiles([]);
      return;
    }

    const teamId = activeTeam.id;
    const adminUid = activeTeam.adminUid;
    initialNotifsLoadedRef.current = false;
    seenNotifIdsRef.current.clear();

    if (!isPrivileged) {
      setScheduledTasks([]);
    }

    const unsubs = [
      subscribeTeamMembers(teamId, uid, setMembers),
      subscribeInvitations(teamId, adminUid, isPrivileged, uid, email, setInvitations),
      subscribeJoinRequests(teamId, isPrivileged, setJoinRequests),
      subscribeTasks(teamId, adminUid, isPrivileged, uid, setTasks),
      subscribeTaskAssignments(teamId, adminUid, isPrivileged, uid, setTaskAssignments),
      subscribeDailyUpdates(teamId, adminUid, isPrivileged, uid, setDailyUpdates),
      subscribeAnnouncements(teamId, adminUid, isPrivileged, uid, setAnnouncements),
      subscribeNotifications(teamId, uid, (incoming) => {
        setNotifications(incoming);
        if (!initialNotifsLoadedRef.current) {
          initialNotifsLoadedRef.current = true;
          incoming.forEach((n) => seenNotifIdsRef.current.add(n.id));
          return;
        }
        for (const notif of incoming) {
          if (seenNotifIdsRef.current.has(notif.id)) continue;
          seenNotifIdsRef.current.add(notif.id);
          if (!notif.read && userProfile?.notificationsEnabled !== false) {
            void showBrowserNotificationIfEligible(notif, (target) => {
              setPendingPushRoute(target);
            }).then((outcome) => {
              if (outcome === 'FOREGROUND_ONLY') {
                showToast(`${notif.title} — ${notif.message}`, 'info');
              }
            });
          }
        }
      }),
      subscribeApprovalHistory(teamId, adminUid, isPrivileged, uid, setApprovalHistory),
      subscribeActivityLogs(teamId, adminUid, isPrivileged, uid, setActivityLogs),
      subscribeReports(teamId, adminUid, isPrivileged, uid, setReports),
      subscribePointTransactions(teamId, adminUid, isPrivileged, uid, setPointTransactions),
      subscribePointAdjustments(teamId, adminUid, isPrivileged, uid, setPointAdjustments),
      subscribeWorkspaceSharedFiles(teamId, uid, setSharedFiles),
      ...(isPrivileged ? [subscribeToScheduledTasks(teamId, setScheduledTasks)] : []),
    ];

    return () => {
      unsubs.forEach((u) => u());
    };
  }, [activeTeam?.id, activeTeam?.adminUid, isPrivileged, uid, email, userProfile?.notificationsEnabled, showToast]);

  const currentMember = useMemo(
    () => members.find((m) => m.uid === uid) || null,
    [members, uid]
  );

  // Derived badge counts
  const pendingApprovalCount = useMemo(
    () => tasks.filter((t) => !t.archived && t.status === 'SUBMITTED').length,
    [tasks]
  );
  const unreadNotificationsCount = useMemo(
    () => notifications.filter((n) => !n.read).length,
    [notifications]
  );
  const unreadAnnouncementsCount = useMemo(
    () => announcements.filter((a) => uid && !a.readByUids.includes(uid)).length,
    [announcements, uid]
  );
  const pendingJoinRequestsCount = useMemo(
    () => joinRequests.filter((r) => r.status === 'PENDING').length,
    [joinRequests]
  );
  const activeShareableInvite = useMemo(
    () =>
      invitations.find(
        (i) =>
          isShareableInvitation(i) &&
          i.status === 'PENDING' &&
          (i.expiresAtMillis <= 0 || Date.now() <= i.expiresAtMillis)
      ) || null,
    [invitations]
  );
  const todayStr = todayDate();
  const myTodayUpdate = useMemo(
    () => dailyUpdates.find((u) => u.memberUid === uid && u.date === todayStr) || null,
    [dailyUpdates, uid, todayStr]
  );

  return {
    authUser,
    authReady,
    uid,
    email,
    currentUserName,
    isOnline,
    toast,
    showToast,
    dismissToast,
    userProfile,
    teams,
    pendingInviteTeams,
    workspacesLoaded,
    activeTeam,
    selectWorkspace,
    isOwner,
    isPrivileged,
    currentRole,
    currentMember,
    members,
    invitations,
    joinRequests,
    tasks,
    taskAssignments,
    dailyUpdates,
    myTodayUpdate,
    announcements,
    notifications,
    approvalHistory,
    activityLogs,
    reports,
    pointTransactions,
    pointAdjustments,
    scheduledTasks,
    sharedFiles,
    pendingApprovalCount,
    unreadNotificationsCount,
    unreadAnnouncementsCount,
    pendingJoinRequestsCount,
    activeShareableInvite,
    pendingPushRoute,
    consumePendingPushRoute,
  };
}
