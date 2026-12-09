import { deleteToken, getToken, onMessage } from 'firebase/messaging';
import {
  db,
  firebaseConfig,
  getMessagingIfSupported,
  WEB_APP_VERSION,
  WEB_PUSH_VAPID_KEY,
} from '../firebase/config';
import {
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
} from '../firebase/config-exports';
import type { TeamNotification } from '../types/models';

const SHOWN_NOTIFS_STORAGE_KEY = 'issac_ttm_shown_notifs_v1';
const CACHED_WEB_TOKEN_PREFIX = 'issac_ttm_web_fcm_token_';
const CACHED_SYNC_ERROR_PREFIX = 'issac_ttm_web_push_sync_error_';
const MAX_SHOWN_NOTIF_IDS = 120;

const memoryShownNotifIds = new Set<string>();

export interface PushDeepLinkTarget {
  teamId?: string;
  taskId?: string;
  type?: string;
  targetType?: string;
  notificationId?: string;
}

export interface WebPushDiagnostics {
  browserSupported: boolean;
  serviceWorkerSupported: boolean;
  permission: NotificationPermission | 'unsupported';
  hasAppId: boolean;
  hasVapidKey: boolean;
  tokenRegistered: boolean;
  syncError: string | null;
}

export interface EnableWebPushResult {
  permission: NotificationPermission | 'unsupported';
  tokenRegistered: boolean;
  rulesPendingDeploy: boolean;
  missingConfig: boolean;
  errorMessage?: string;
}

export function hashWebPushTokenSync(token: string): string {
  const clean = token.trim();
  let h1 = 0x811c9dc5;
  let h2 = 0x9e3779b9;
  for (let i = 0; i < clean.length; i += 1) {
    const ch = clean.charCodeAt(i);
    h1 ^= ch;
    h1 = Math.imul(h1, 0x01000193);
    h2 ^= ch + i;
    h2 = Math.imul(h2, 0x85ebca6b);
  }
  const partA = (h1 >>> 0).toString(16).padStart(8, '0');
  const partB = (h2 >>> 0).toString(16).padStart(8, '0');
  const lenHex = clean.length.toString(16).padStart(4, '0');
  return `web_${partA}${partB}${lenHex}`;
}

export async function hashWebPushToken(token: string): Promise<string> {
  const clean = token.trim();
  try {
    if (typeof crypto !== 'undefined' && crypto.subtle && typeof TextEncoder !== 'undefined') {
      const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(clean));
      const hex = Array.from(new Uint8Array(digest))
        .map((b) => b.toString(16).padStart(2, '0'))
        .join('');
      return `web_${hex.slice(0, 48)}`;
    }
  } catch {
    // Fallback to synchronous deterministic hash below
  }
  return hashWebPushTokenSync(clean);
}

export function buildWebFcmTokenDoc(params: {
  uid: string;
  token: string;
  notificationsEnabled: boolean;
  appVersion?: string;
}): {
  userId: string;
  token: string;
  platform: 'WEB';
  notificationsEnabled: boolean;
  appVersion: string;
} {
  return {
    userId: params.uid.trim().slice(0, 128),
    token: params.token.trim().slice(0, 512),
    platform: 'WEB',
    notificationsEnabled: Boolean(params.notificationsEnabled),
    appVersion: (params.appVersion || WEB_APP_VERSION).slice(0, 40),
  };
}

export function buildPushDeepLinkParams(target: PushDeepLinkTarget): string {
  const params = new URLSearchParams();
  if (target.teamId?.trim()) params.set('notifTeamId', target.teamId.trim());
  if (target.taskId?.trim()) params.set('notifTaskId', target.taskId.trim());
  if (target.type?.trim()) params.set('notifType', target.type.trim());
  if (target.targetType?.trim()) params.set('notifTargetType', target.targetType.trim());
  if (target.notificationId?.trim()) params.set('notifId', target.notificationId.trim());
  return params.toString();
}

export function parsePushDeepLinkFromSearch(search: string): PushDeepLinkTarget | null {
  if (!search) return null;
  const clean = search.startsWith('?') ? search.slice(1) : search;
  const params = new URLSearchParams(clean);
  const teamId = (params.get('notifTeamId') || params.get('teamId') || '').trim();
  const taskId = (params.get('notifTaskId') || params.get('taskId') || '').trim();
  const type = (params.get('notifType') || params.get('type') || '').trim();
  const targetType = (params.get('notifTargetType') || params.get('targetType') || '').trim();
  const notificationId = (params.get('notifId') || params.get('notificationId') || '').trim();

  if (!teamId && !taskId && !targetType && !type && !notificationId) {
    return null;
  }

  return {
    ...(teamId ? { teamId } : {}),
    ...(taskId ? { taskId } : {}),
    ...(type ? { type } : {}),
    ...(targetType ? { targetType } : {}),
    ...(notificationId ? { notificationId } : {}),
  };
}

export function parsePushDeepLinkPayload(
  raw: Record<string, unknown> | null | undefined
): PushDeepLinkTarget | null {
  if (!raw) return null;
  const readStr = (keys: string[]): string => {
    for (const key of keys) {
      const val = raw[key];
      if (typeof val === 'string' && val.trim().length > 0) {
        return val.trim();
      }
    }
    return '';
  };
  const teamId = readStr(['teamId', 'workspaceId', 'notifTeamId']);
  const taskId = readStr(['taskId', 'targetId', 'notifTaskId']);
  const type = readStr(['type', 'notificationType', 'notifType']);
  const targetType = readStr(['targetType', 'notifTargetType']);
  const notificationId = readStr(['notificationId', 'notifId']);

  if (!teamId && !taskId && !targetType && !type && !notificationId) {
    return null;
  }

  return {
    ...(teamId ? { teamId } : {}),
    ...(taskId ? { taskId } : {}),
    ...(type ? { type } : {}),
    ...(targetType ? { targetType } : {}),
    ...(notificationId ? { notificationId } : {}),
  };
}

export interface WebNotificationRouteDecision {
  section: 'tasks' | 'announcements' | 'team' | 'workspace' | 'daily_updates' | 'notifications';
  taskId?: string;
  openScheduledTab?: boolean;
}

export function resolveWebNotificationSection(params: {
  targetType?: string;
  type?: string;
  taskId?: string;
  isPrivileged?: boolean;
}): WebNotificationRouteDecision {
  const upperTargetType = (params.targetType || '').trim().toUpperCase();
  const upperType = (params.type || '').trim().toUpperCase();
  const cleanTaskId = (params.taskId || '').trim();
  const privileged = Boolean(params.isPrivileged);

  if (upperTargetType === 'SCHEDULED_TASK' || upperType === 'TASK_REMINDER') {
    if (privileged) {
      return { section: 'tasks', openScheduledTab: true };
    }
    if (cleanTaskId && upperType !== 'TASK_REMINDER') {
      return { section: 'tasks', taskId: cleanTaskId };
    }
    return { section: 'notifications' };
  }

  if (upperTargetType === 'ANNOUNCEMENT' || upperType.includes('ANNOUNCEMENT')) {
    return { section: 'announcements' };
  }

  if (upperTargetType === 'JOIN_REQUEST' || upperType === 'JOIN_REQUEST_SUBMITTED') {
    return { section: privileged ? 'team' : 'workspace' };
  }

  if (
    upperTargetType === 'TEAM' ||
    upperType === 'ROLE_UPDATED' ||
    upperType === 'OWNERSHIP_TRANSFERRED' ||
    upperType === 'JOIN_REQUEST_APPROVED' ||
    upperType === 'JOIN_REQUEST_REJECTED'
  ) {
    return { section: 'workspace' };
  }

  if (upperTargetType === 'DAILY_UPDATE') {
    return { section: 'daily_updates' };
  }

  if ((upperTargetType === 'TASK' || upperTargetType === '') && cleanTaskId) {
    return { section: 'tasks', taskId: cleanTaskId };
  }

  if (upperTargetType === 'TASK') {
    return { section: 'tasks' };
  }

  return { section: 'notifications' };
}

interface StorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

function resolveSafeStorage(customStorage?: StorageLike | null): StorageLike | null {
  if (customStorage) return customStorage;
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      return window.localStorage;
    }
  } catch {
    // Ignore restricted storage contexts
  }
  return null;
}

function readShownNotificationIds(storage?: StorageLike | null): string[] {
  const store = resolveSafeStorage(storage);
  if (!store) return Array.from(memoryShownNotifIds);
  try {
    const raw = store.getItem(SHOWN_NOTIFS_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((v): v is string => typeof v === 'string') : [];
  } catch {
    return [];
  }
}

export function wasNotificationDisplayed(
  notificationId: string,
  storage?: StorageLike | null
): boolean {
  const clean = notificationId.trim();
  if (!clean) return false;
  if (memoryShownNotifIds.has(clean)) return true;
  return readShownNotificationIds(storage).includes(clean);
}

export function markNotificationDisplayed(
  notificationId: string,
  storage?: StorageLike | null
): void {
  const clean = notificationId.trim();
  if (!clean) return;
  memoryShownNotifIds.add(clean);
  if (memoryShownNotifIds.size > MAX_SHOWN_NOTIF_IDS) {
    const oldest = memoryShownNotifIds.values().next().value;
    if (oldest) memoryShownNotifIds.delete(oldest);
  }
  const store = resolveSafeStorage(storage);
  if (!store) return;
  try {
    const existing = readShownNotificationIds(store).filter((id) => id !== clean);
    existing.push(clean);
    const trimmed =
      existing.length > MAX_SHOWN_NOTIF_IDS
        ? existing.slice(existing.length - MAX_SHOWN_NOTIF_IDS)
        : existing;
    store.setItem(SHOWN_NOTIFS_STORAGE_KEY, JSON.stringify(trimmed));
  } catch {
    // Ignore storage quota errors
  }
}

function getCachedTokenForUser(uid: string): string {
  const store = resolveSafeStorage();
  if (!store || !uid) return '';
  try {
    return store.getItem(`${CACHED_WEB_TOKEN_PREFIX}${uid}`) || '';
  } catch {
    return '';
  }
}

function setCachedTokenForUser(uid: string, token: string | null): void {
  const store = resolveSafeStorage();
  if (!store || !uid) return;
  try {
    if (!token) {
      store.removeItem(`${CACHED_WEB_TOKEN_PREFIX}${uid}`);
    } else {
      store.setItem(`${CACHED_WEB_TOKEN_PREFIX}${uid}`, token);
    }
  } catch {
    // Ignore storage failures
  }
}

function getCachedSyncError(uid: string): string | null {
  const store = resolveSafeStorage();
  if (!store || !uid) return null;
  try {
    return store.getItem(`${CACHED_SYNC_ERROR_PREFIX}${uid}`) || null;
  } catch {
    return null;
  }
}

function setCachedSyncError(uid: string, errorMessage: string | null): void {
  const store = resolveSafeStorage();
  if (!store || !uid) return;
  try {
    if (!errorMessage) {
      store.removeItem(`${CACHED_SYNC_ERROR_PREFIX}${uid}`);
    } else {
      store.setItem(`${CACHED_SYNC_ERROR_PREFIX}${uid}`, errorMessage);
    }
  } catch {
    // Ignore storage failures
  }
}

export function getWebPushDiagnostics(uid?: string): WebPushDiagnostics {
  const notificationSupported = typeof window !== 'undefined' && 'Notification' in window;
  const serviceWorkerSupported =
    typeof navigator !== 'undefined' && 'serviceWorker' in navigator;
  const permission: NotificationPermission | 'unsupported' = notificationSupported
    ? Notification.permission
    : 'unsupported';
  const hasAppId = Boolean(firebaseConfig.appId && String(firebaseConfig.appId).trim().length > 0);
  const hasVapidKey = Boolean(WEB_PUSH_VAPID_KEY);
  const cachedToken = uid ? getCachedTokenForUser(uid) : '';
  const syncError = uid ? getCachedSyncError(uid) : null;

  return {
    browserSupported: notificationSupported,
    serviceWorkerSupported,
    permission,
    hasAppId,
    hasVapidKey,
    tokenRegistered: Boolean(cachedToken) && !syncError,
    syncError,
  };
}

function buildServiceWorkerRegistrationUrl(): string {
  const params = new URLSearchParams();
  if (firebaseConfig.apiKey) params.set('apiKey', firebaseConfig.apiKey);
  if (firebaseConfig.authDomain) params.set('authDomain', firebaseConfig.authDomain);
  if (firebaseConfig.projectId) params.set('projectId', firebaseConfig.projectId);
  if (firebaseConfig.storageBucket) params.set('storageBucket', firebaseConfig.storageBucket);
  if (firebaseConfig.messagingSenderId) {
    params.set('messagingSenderId', firebaseConfig.messagingSenderId);
  }
  if (firebaseConfig.appId) params.set('appId', String(firebaseConfig.appId));
  return `/firebase-messaging-sw.js?${params.toString()}`;
}

export async function ensurePushServiceWorkerRegistration(): Promise<ServiceWorkerRegistration | null> {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return null;
  }
  try {
    const reg = await navigator.serviceWorker.register(buildServiceWorkerRegistrationUrl(), {
      scope: '/',
    });
    await navigator.serviceWorker.ready;
    return reg;
  } catch {
    return null;
  }
}

function isPermissionDeniedError(err: unknown): boolean {
  const code = String((err as { code?: string })?.code || '').toLowerCase();
  const msg = String((err as { message?: string })?.message || '').toLowerCase();
  return code.includes('permission-denied') || msg.includes('missing or insufficient permissions');
}

export async function registerWebFcmToken(
  uid: string,
  notificationsEnabled = true
): Promise<EnableWebPushResult> {
  if (!uid) {
    return {
      permission: getWebPushDiagnostics().permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage: 'Sign in required before registering Web Push.',
    };
  }

  const diag = getWebPushDiagnostics(uid);
  if (!diag.browserSupported || !diag.serviceWorkerSupported) {
    return {
      permission: diag.permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage: 'This browser does not support Web Push / Service Workers.',
    };
  }

  if (diag.permission !== 'granted') {
    return {
      permission: diag.permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage:
        diag.permission === 'denied'
          ? 'Browser notifications are blocked in site settings.'
          : 'Notification permission has not been granted yet.',
    };
  }

  // Always keep SW ready so notification clicks & browser alerts work cleanly
  const swReg = await ensurePushServiceWorkerRegistration();

  if (!diag.hasAppId || !diag.hasVapidKey) {
    const missingReason =
      'VITE_FIREBASE_APP_ID and VITE_FIREBASE_VAPID_KEY must be configured in web/.env for Web Push tokens.';
    setCachedSyncError(uid, null);
    return {
      permission: diag.permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: true,
      errorMessage: missingReason,
    };
  }

  try {
    const messaging = await getMessagingIfSupported();
    if (!messaging || !swReg) {
      return {
        permission: diag.permission,
        tokenRegistered: false,
        rulesPendingDeploy: false,
        missingConfig: false,
        errorMessage: 'Firebase Cloud Messaging is unavailable in this browser context.',
      };
    }

    const token = await getToken(messaging, {
      vapidKey: WEB_PUSH_VAPID_KEY,
      serviceWorkerRegistration: swReg,
    });
    if (!token || token.trim().length < 10) {
      return {
        permission: diag.permission,
        tokenRegistered: false,
        rulesPendingDeploy: false,
        missingConfig: false,
        errorMessage: 'Browser returned an empty Web FCM registration token.',
      };
    }

    const tokenDocId = await hashWebPushToken(token);
    const ref = doc(db, 'users', uid, 'fcm_tokens', tokenDocId);
    const baseData = buildWebFcmTokenDoc({
      uid,
      token,
      notificationsEnabled,
      appVersion: WEB_APP_VERSION,
    });

    const existing = await getDoc(ref);
    if (existing.exists()) {
      await updateDoc(ref, {
        token: baseData.token,
        platform: baseData.platform,
        notificationsEnabled: baseData.notificationsEnabled,
        appVersion: baseData.appVersion,
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(ref, {
        ...baseData,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    setCachedTokenForUser(uid, token);
    setCachedSyncError(uid, null);
    return {
      permission: diag.permission,
      tokenRegistered: true,
      rulesPendingDeploy: false,
      missingConfig: false,
    };
  } catch (err: unknown) {
    setCachedTokenForUser(uid, null);
    if (isPermissionDeniedError(err)) {
      const msg =
        'Firestore rules on the live backend need deployment to accept WEB FCM tokens.';
      setCachedSyncError(uid, msg);
      return {
        permission: diag.permission,
        tokenRegistered: false,
        rulesPendingDeploy: true,
        missingConfig: false,
        errorMessage: msg,
      };
    }
    const errMsg = err instanceof Error ? err.message : 'Failed to register Web Push token.';
    setCachedSyncError(uid, errMsg);
    return {
      permission: diag.permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage: errMsg,
    };
  }
}

export async function enableWebPushNotifications(uid: string): Promise<EnableWebPushResult> {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return {
      permission: 'unsupported',
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage: 'Browser Notification API is unavailable in this environment.',
    };
  }

  let permission = Notification.permission;
  if (permission === 'default') {
    permission = await Notification.requestPermission();
  }
  if (permission !== 'granted') {
    return {
      permission,
      tokenRegistered: false,
      rulesPendingDeploy: false,
      missingConfig: false,
      errorMessage:
        permission === 'denied'
          ? 'Notifications blocked. Allow notifications for this site in your browser settings.'
          : 'Notification prompt was dismissed.',
    };
  }

  return registerWebFcmToken(uid, true);
}

export async function syncWebFcmTokenNotificationState(
  uid: string,
  enabled: boolean
): Promise<void> {
  if (!uid) return;
  const cachedToken = getCachedTokenForUser(uid);
  if (enabled) {
    if (typeof window !== 'undefined' && 'Notification' in window && Notification.permission === 'granted') {
      await registerWebFcmToken(uid, true);
    }
    return;
  }

  if (!cachedToken) return;
  try {
    const tokenDocId = await hashWebPushToken(cachedToken);
    const ref = doc(db, 'users', uid, 'fcm_tokens', tokenDocId);
    const snap = await getDoc(ref);
    if (snap.exists()) {
      await updateDoc(ref, {
        notificationsEnabled: false,
        updatedAt: serverTimestamp(),
      });
    }
  } catch {
    // Non-fatal: toggle preference on /users/{uid} already governs dispatch
  }
}

export async function unregisterWebFcmToken(uid: string | null | undefined): Promise<void> {
  if (!uid) return;
  const cachedToken = getCachedTokenForUser(uid);
  setCachedTokenForUser(uid, null);
  setCachedSyncError(uid, null);

  if (cachedToken) {
    try {
      const tokenDocId = await hashWebPushToken(cachedToken);
      await deleteDoc(doc(db, 'users', uid, 'fcm_tokens', tokenDocId));
    } catch {
      // Best-effort cleanup on sign-out
    }
  }

  try {
    const messaging = await getMessagingIfSupported();
    if (messaging) {
      await deleteToken(messaging);
    }
  } catch {
    // Best-effort token deletion
  }
}

export async function showBrowserNotificationIfEligible(
  notif: TeamNotification,
  onDeepLink?: (target: PushDeepLinkTarget) => void
): Promise<'OS_SHOWN' | 'FOREGROUND_ONLY' | 'SKIPPED'> {
  if (!notif.id || notif.read) return 'SKIPPED';
  if (wasNotificationDisplayed(notif.id)) return 'SKIPPED';

  markNotificationDisplayed(notif.id);

  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'FOREGROUND_ONLY';
  }

  const pageFocusedAndVisible =
    typeof document !== 'undefined' &&
    document.visibilityState === 'visible' &&
    document.hasFocus();

  if (pageFocusedAndVisible) {
    return 'FOREGROUND_ONLY';
  }

  if (Notification.permission !== 'granted') {
    return 'SKIPPED';
  }

  const target: PushDeepLinkTarget = {
    teamId: notif.teamId,
    taskId: notif.targetId,
    type: notif.type,
    targetType: notif.targetType,
    notificationId: notif.id,
  };
  const qs = buildPushDeepLinkParams(target);
  const url = qs ? `/?${qs}` : '/';
  const rawActor = (notif.actorName || '').trim();
  const rawMessage = (notif.message || 'You have a new workspace update.').trim();
  const formattedBody =
    rawActor &&
    !rawActor.toUpperCase().includes('ISSAC') &&
    !rawMessage.toLowerCase().startsWith(`from ${rawActor.toLowerCase()}:`)
      ? `From ${rawActor}: ${rawMessage}`
      : rawMessage;
  const options: NotificationOptions = {
    body: formattedBody,
    icon: '/assets/issac-ttm-logo-192.png',
    badge: '/assets/issac-ttm-favicon.png',
    tag: `teamflow_${notif.id}`,
    data: {
      url,
      teamId: notif.teamId,
      taskId: notif.targetId,
      type: notif.type,
      targetType: notif.targetType,
      notificationId: notif.id,
      actorName: rawActor,
    },
  };

  try {
    if ('serviceWorker' in navigator) {
      const reg = await navigator.serviceWorker.getRegistration('/');
      if (reg && 'showNotification' in reg) {
        await reg.showNotification(notif.title || 'ISSAC TEAM TASK MANAGEMENT', options);
        return 'OS_SHOWN';
      }
    }
    const browserNotif = new Notification(
      notif.title || 'ISSAC TEAM TASK MANAGEMENT',
      options
    );
    browserNotif.onclick = () => {
      try {
        window.focus();
      } catch {
        // Ignore
      }
      browserNotif.close();
      if (onDeepLink) onDeepLink(target);
    };
    return 'OS_SHOWN';
  } catch {
    return 'SKIPPED';
  }
}

export function subscribeWebForegroundMessages(
  onForegroundPayload: (payload: {
    title: string;
    body: string;
    actorName?: string;
    target: PushDeepLinkTarget | null;
  }) => void
): () => void {
  let cancelled = false;
  let unsubFn: (() => void) | null = null;

  void getMessagingIfSupported().then((messaging) => {
    if (cancelled || !messaging) return;
    unsubFn = onMessage(messaging, (payload) => {
      const data = (payload.data || {}) as Record<string, unknown>;
      const notifId = String(data.notificationId || '').trim();
      if (notifId) {
        if (wasNotificationDisplayed(notifId)) return;
        markNotificationDisplayed(notifId);
      }
      const title =
        payload.notification?.title ||
        (typeof data.title === 'string' ? data.title : 'ISSAC TEAM TASK MANAGEMENT');
      const rawBody =
        payload.notification?.body ||
        (typeof data.body === 'string' ? data.body : 'Workspace update received');
      const actorName = typeof data.actorName === 'string' ? data.actorName.trim() : '';
      const body =
        actorName &&
        !actorName.toUpperCase().includes('ISSAC') &&
        !rawBody.toLowerCase().startsWith(`from ${actorName.toLowerCase()}:`)
          ? `From ${actorName}: ${rawBody}`
          : rawBody;
      const target = parsePushDeepLinkPayload(data);
      onForegroundPayload({ title, body, actorName, target });
    });
  });

  return () => {
    cancelled = true;
    if (unsubFn) unsubFn();
  };
}
