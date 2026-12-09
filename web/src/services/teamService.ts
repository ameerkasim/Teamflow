import {
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  orderBy,
  query,
  reload,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type DocumentData,
  deleteObject,
  getDownloadURL,
  ref as storageRef,
  type Unsubscribe,
  type User,
  signInWithPopup,
  signInWithRedirect,
  signOut,
} from '../firebase/config-exports';
import { uploadBytes, uploadBytesResumable } from 'firebase/storage';
import {
  parseAccountStatus,
  parseMemberRole,
  parseWorkspaceType,
  teamRoleFor,
  effectiveOwnerUid,
  effectiveOwnerEmail,
  effectiveAdminUids,
  isTeamOwner,
  isTeamPrivileged,
  isInvitationActivePending,
  effectiveInvitationStatus,
  timestampToMillis,
  type AccountStatus,
  type ActivityLog,
  type Announcement,
  type AnnouncementPriority,
  type InviteLinkLookup,
  type MemberRole,
  type ReportType,
  type Team,
  type TeamInvitation,
  type TeamMember,
  type TeamNotification,
  type TeamReport,
  type UserProfile,
  type WorkspaceJoinRequest,
  type WorkspaceSharedFile,
  type WorkspaceType,
} from '../types/models';
import { validateProfilePhotoFile, validateTaskOrWorkspaceFile } from '../utils/attachments';
import {
  buildDeepLinkUrl,
  buildWebLinkUrl,
  computeExpiryMillis,
  generateRawToken,
  hashToken,
  maskEmail,
} from '../utils/inviteTokens';
import { formatMillisIst } from '../utils/istTime';
import {
  syncWebFcmTokenNotificationState,
  unregisterWebFcmToken,
} from './pushNotificationService';

export interface GeneratedInvitationResult {
  invitation: TeamInvitation;
  rawToken: string;
  deepLinkUrl: string;
  webLinkUrl: string;
}

export interface ResolvedInvitePreview {
  lookup: InviteLinkLookup;
  alreadyMember: boolean;
  emailMatches: boolean;
  isExpired: boolean;
  existingRequest: WorkspaceJoinRequest | null;
}

const GENERIC_PLACEHOLDER_NAMES = new Set([
  'issac ttm user',
  'issac ttm member',
  'teamflow user',
  'teamflow member',
  'member',
  'workspace owner',
  'workspace leader',
  'user',
]);

const EMAIL_REGEX = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

export function resolveAuthenticatedDisplayName(
  authDisplayName?: string | null,
  email?: string | null
): string {
  const cleanAuth = authDisplayName?.trim();
  if (cleanAuth) return cleanAuth.slice(0, 80);
  const emailPrefix = email?.split('@')[0]?.trim();
  if (emailPrefix) return emailPrefix.slice(0, 80);
  return 'Issac TTM Member';
}

export function isGenericOrPlaceholderName(
  name?: string | null,
  email?: string | null
): boolean {
  const clean = (name || '').trim();
  if (!clean) return true;
  if (GENERIC_PLACEHOLDER_NAMES.has(clean.toLowerCase())) return true;
  const emailPrefix = email?.split('@')[0]?.trim();
  return Boolean(emailPrefix && clean.toLowerCase() === emailPrefix.toLowerCase());
}

export function personalWorkspaceIdForUid(uid: string): string {
  const sanitized = uid.trim().replace(/[^a-zA-Z0-9_-]/g, '_');
  return `personal_${sanitized || 'user'}`.slice(0, 120);
}

export function buildPersonalWorkspaceName(
  displayName?: string | null,
  email?: string | null
): string {
  const resolved = resolveAuthenticatedDisplayName(displayName, email).trim();
  if (
    resolved.toLowerCase() === 'issac ttm member' ||
    resolved.toLowerCase() === 'teamflow member'
  ) {
    return 'Personal Workspace';
  }
  const suffix = resolved.toLowerCase().endsWith('s') ? "' Workspace" : "'s Workspace";
  const maxBaseLen = Math.max(1, 80 - suffix.length);
  const base = resolved.slice(0, maxBaseLen).trimEnd();
  return `${base}${suffix}`.slice(0, 80);
}

// Helpers to strip undefined/empty optional strings cleanly for strict firestore.rules
function optStr(val: string | null | undefined, maxLen: number): string | undefined {
  const t = val?.trim();
  return t ? t.slice(0, maxLen) : undefined;
}

function mapTeam(id: string, data: DocumentData): Team {
  return {
    id,
    name: String(data.name || ''),
    description: data.description ?? null,
    workspaceType: parseWorkspaceType(data.workspaceType),
    timezone: String(data.timezone || 'Asia/Kolkata'),
    adminUid: String(data.adminUid || ''),
    adminEmail: String(data.adminEmail || ''),
    ownerUid: data.ownerUid ?? null,
    ownerEmail: data.ownerEmail ?? null,
    adminUids: Array.isArray(data.adminUids) ? data.adminUids : [],
    pendingAdminEmails: Array.isArray(data.pendingAdminEmails) ? data.pendingAdminEmails : [],
    memberUids: Array.isArray(data.memberUids) ? data.memberUids : [],
    memberEmails: Array.isArray(data.memberEmails) ? data.memberEmails : [],
    weeklyTargetHours: Number(data.weeklyTargetHours ?? 40),
    allowSelfRevision: Boolean(data.allowSelfRevision ?? true),
    createdAt: data.createdAt ?? null,
    updatedAt: data.updatedAt ?? null,
  };
}

function mapMember(id: string, data: DocumentData): TeamMember {
  return {
    teamId: String(data.teamId || ''),
    uid: String(data.uid || id),
    adminUid: String(data.adminUid || ''),
    email: String(data.email || ''),
    displayName: String(data.displayName || ''),
    photoUrl: data.photoUrl ?? null,
    role: String(data.role || 'MEMBER'),
    accountStatus: String(data.accountStatus || 'ACTIVE'),
    jobTitle: data.jobTitle ?? null,
    bio: data.bio ?? null,
    skills: Array.isArray(data.skills) ? data.skills : [],
    achievements: Array.isArray(data.achievements) ? data.achievements : [],
    workSamples: Array.isArray(data.workSamples) ? data.workSamples : [],
    totalFinalizedPoints: Number(data.totalFinalizedPoints ?? 0),
    createdAt: data.createdAt ?? null,
    updatedAt: data.updatedAt ?? null,
  };
}

function mapJoinRequest(id: string, data: DocumentData): WorkspaceJoinRequest {
  const note = String(data.reviewNote ?? data.adminReviewNote ?? '');
  return {
    id,
    teamId: String(data.teamId || ''),
    teamName: String(data.teamName || ''),
    applicantUid: String(data.applicantUid || ''),
    applicantName: String(data.applicantName || ''),
    applicantEmail: String(data.applicantEmail || ''),
    applicantPhotoUrl: data.applicantPhotoUrl ?? null,
    tokenHash: String(data.tokenHash || ''),
    status: String(data.status || 'PENDING'),
    requestDate: String(data.requestDate || ''),
    reviewNote: data.reviewNote ?? null,
    adminReviewNote: note,
    reviewedByUid: data.reviewedByUid ?? null,
    reviewedByName: data.reviewedByName ?? null,
    requestedAtMillis: Number(data.requestedAtMillis ?? 0),
    reviewedAtMillis: data.reviewedAtMillis ?? null,
    createdAt: data.createdAt ?? null,
    updatedAt: data.updatedAt ?? null,
  };
}

function mapInviteLookup(tokenHash: string, data: DocumentData): InviteLinkLookup {
  return {
    tokenHash: String(data.tokenHash || tokenHash),
    teamId: String(data.teamId || ''),
    invitationId: String(data.invitationId || ''),
    teamName: String(data.teamName || ''),
    workspaceDescription: data.workspaceDescription ?? null,
    invitedEmail: String(data.invitedEmail || ''),
    invitedName: String(data.invitedName || ''),
    role: String(data.role || 'MEMBER'),
    status: String(data.status || 'PENDING'),
    expiresAtMillis: Number(data.expiresAtMillis ?? 0),
    adminUid: String(data.adminUid || ''),
    invitedByUid: String(data.invitedByUid || ''),
    invitedByName: String(data.invitedByName || ''),
    isShareable: Boolean(data.isShareable),
    acceptedByUid: data.acceptedByUid ?? null,
    acceptedAtMillis: data.acceptedAtMillis ?? null,
    createdAt: data.createdAt ?? null,
    updatedAt: data.updatedAt ?? null,
  };
}

function requireUserId(auth: { currentUser: User | null }): string {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('User must be signed in with Google before accessing Firestore.');
  return uid;
}

import { auth, db, googleProvider, storage } from '../firebase/config';

export async function signInWithGoogle(): Promise<User> {
  try {
    const result = await signInWithPopup(auth, googleProvider);
    return result.user;
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-environment') {
      await signInWithRedirect(auth, googleProvider);
      throw new Error('Redirecting to Google Sign-In...');
    }
    throw err;
  }
}

export async function signOutUser(): Promise<void> {
  const uid = auth.currentUser?.uid;
  try {
    await unregisterWebFcmToken(uid);
  } catch {
    // Best-effort token cleanup before Firebase sign-out
  }
  await signOut(auth);
}

export async function logActivityInternal(params: {
  teamId: string;
  adminUid: string;
  actorUid: string;
  actorName: string;
  actorRole: string;
  action: string;
  targetType: string;
  targetId: string;
  targetTitle: string;
  details: string;
}): Promise<void> {
  const ref = doc(collection(db, 'teams', params.teamId, 'activity_logs'));
  await setDoc(ref, {
    teamId: params.teamId,
    adminUid: params.adminUid,
    actorUid: params.actorUid,
    actorName: (params.actorName.trim() || 'User').slice(0, 80),
    actorRole: params.actorRole,
    action: params.action.slice(0, 60),
    targetType: params.targetType.slice(0, 40),
    targetId: params.targetId.slice(0, 128),
    targetTitle: (params.targetTitle.trim() || 'Workspace').slice(0, 140),
    details: params.details.slice(0, 500),
    createdAt: serverTimestamp(),
  });
}

export async function createNotificationInternal(params: {
  teamId: string;
  recipientUid: string;
  adminUid: string;
  type: string;
  title: string;
  message: string;
  targetType: string;
  targetId: string;
  actorName: string;
}): Promise<void> {
  const ref = doc(collection(db, 'teams', params.teamId, 'notifications'));
  await setDoc(ref, {
    teamId: params.teamId,
    recipientUid: params.recipientUid,
    adminUid: params.adminUid,
    type: params.type.slice(0, 50),
    title: params.title.slice(0, 120),
    message: params.message.slice(0, 500),
    targetType: params.targetType.slice(0, 40),
    targetId: params.targetId.slice(0, 128),
    read: false,
    actorName: (params.actorName.trim() || 'Issac TTM').slice(0, 80),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function ensureUserProfileAndPersonalWorkspace(
  user: User,
  autoCreatePersonalWorkspace = true
): Promise<string | null> {
  const uid = requireUserId(auth);
  if (uid !== user.uid) throw new Error('Authenticated user mismatch.');

  if (!user.displayName) {
    try {
      await reload(user);
    } catch {
      // Ignore reload failures
    }
  }

  const freshUser = auth.currentUser?.uid === uid ? auth.currentUser : user;
  const authDisplayName = freshUser.displayName?.trim() || null;
  const rawEmail = freshUser.email?.trim().toLowerCase() || null;
  const normalizedEmail = (rawEmail || 'user@teamflow.app').slice(0, 160);
  const resolvedName = resolveAuthenticatedDisplayName(authDisplayName, rawEmail);
  const authPhotoUrl = optStr(freshUser.photoURL, 500);

  const userRef = doc(db, 'users', uid);
  const userSnap = await getDoc(userRef);
  const existingProfile = userSnap.exists() ? (userSnap.data() as UserProfile) : null;

  if (!existingProfile) {
    const createPayload: Record<string, unknown> = {
      userId: uid,
      displayName: resolvedName,
      email: normalizedEmail,
      timezone: 'Asia/Kolkata',
      notificationsEnabled: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (authPhotoUrl) createPayload.photoUrl = authPhotoUrl;
    await setDoc(userRef, createPayload);
  } else {
    const updates: Record<string, unknown> = {};
    const currentName = (existingProfile.displayName || '').trim();
    if (
      !currentName ||
      (authDisplayName && isGenericOrPlaceholderName(currentName, existingProfile.email || rawEmail))
    ) {
      updates.displayName = resolvedName;
    }
    if (rawEmail && existingProfile.email?.toLowerCase() !== normalizedEmail) {
      updates.email = normalizedEmail;
    }
    if (!existingProfile.photoUrl && authPhotoUrl) {
      updates.photoUrl = authPhotoUrl;
    }
    if (Object.keys(updates).length > 0) {
      updates.updatedAt = serverTimestamp();
      await updateDoc(userRef, updates);
    }
  }

  if (!autoCreatePersonalWorkspace) {
    return existingProfile?.activeTeamId ?? null;
  }

  const existingTeamsSnap = await getDocs(
    query(collection(db, 'teams'), where('memberUids', 'array-contains', uid), limit(1))
  );
  const existingTeamDoc = existingTeamsSnap.docs[0];
  if (existingTeamDoc) {
    if (!existingProfile?.activeTeamId) {
      try {
        await updateDoc(userRef, {
          activeTeamId: existingTeamDoc.id,
          updatedAt: serverTimestamp(),
        });
      } catch {
        // Ignore
      }
    }
    return existingTeamDoc.id;
  }

  const effectiveUserName =
    existingProfile?.displayName?.trim() &&
    !isGenericOrPlaceholderName(existingProfile.displayName, rawEmail)
      ? existingProfile.displayName.trim()
      : resolvedName;

  const personalTeamId = personalWorkspaceIdForUid(uid);
  const personalWorkspaceName = buildPersonalWorkspaceName(effectiveUserName, rawEmail);
  const teamRef = doc(db, 'teams', personalTeamId);

  await setDoc(teamRef, {
    name: personalWorkspaceName,
    description: `Personal workspace for ${effectiveUserName}`.slice(0, 400),
    timezone: 'Asia/Kolkata',
    adminUid: uid,
    adminEmail: normalizedEmail,
    ownerUid: uid,
    ownerEmail: normalizedEmail,
    adminUids: [uid],
    memberUids: [uid],
    memberEmails: [normalizedEmail],
    weeklyTargetHours: 40,
    allowSelfRevision: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  const memberPayload: Record<string, unknown> = {
    teamId: personalTeamId,
    uid,
    adminUid: uid,
    email: normalizedEmail,
    displayName: effectiveUserName.slice(0, 80),
    role: 'OWNER',
    accountStatus: 'ACTIVE',
    jobTitle: 'Workspace Owner',
    totalFinalizedPoints: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const photo = optStr(existingProfile?.photoUrl || authPhotoUrl, 500);
  if (photo) memberPayload.photoUrl = photo;
  await setDoc(doc(db, 'teams', personalTeamId, 'members', uid), memberPayload);

  try {
    await logActivityInternal({
      teamId: personalTeamId,
      adminUid: uid,
      actorUid: uid,
      actorName: effectiveUserName,
      actorRole: 'OWNER',
      action: 'WORKSPACE_CREATED',
      targetType: 'TEAM',
      targetId: personalTeamId,
      targetTitle: personalWorkspaceName,
      details: `Initialized personal Issac TTM workspace ${personalWorkspaceName}`,
    });
  } catch {
    // Non-fatal
  }

  await updateDoc(userRef, {
    activeTeamId: personalTeamId,
    updatedAt: serverTimestamp(),
  });

  return personalTeamId;
}

export async function persistActiveTeamId(uid: string, teamId: string): Promise<void> {
  if (!uid || !teamId) return;
  const currentUid = requireUserId(auth);
  if (currentUid !== uid) throw new Error('Authenticated user mismatch.');
  await updateDoc(doc(db, 'users', uid), {
    activeTeamId: teamId,
    updatedAt: serverTimestamp(),
  });
}

export async function updateUserProfile(params: {
  uid: string;
  displayName: string;
  phone?: string;
  jobTitle?: string;
  bio?: string;
  skills: string[];
  notificationsEnabled: boolean;
  activeTeamId?: string | null;
}): Promise<void> {
  const currentUid = requireUserId(auth);
  if (currentUid !== params.uid) throw new Error("Cannot edit another user's profile.");
  const cleanName = params.displayName.trim();
  if (cleanName.length < 1 || cleanName.length > 80) {
    throw new Error('Name must be 1 to 80 characters.');
  }

  const updates: Record<string, unknown> = {
    displayName: cleanName,
    notificationsEnabled: params.notificationsEnabled,
    updatedAt: serverTimestamp(),
  };
  const phone = optStr(params.phone, 40);
  const jobTitle = optStr(params.jobTitle, 80);
  const bio = optStr(params.bio, 400);
  updates.phone = phone ?? deleteField();
  updates.jobTitle = jobTitle ?? deleteField();
  updates.bio = bio ?? deleteField();
  const cleanSkills = params.skills.map((s) => s.trim()).filter(Boolean).slice(0, 15);
  updates.skills = cleanSkills;
  if (params.activeTeamId) updates.activeTeamId = params.activeTeamId;

  await updateDoc(doc(db, 'users', params.uid), updates);

  if (params.activeTeamId) {
    try {
      const mRef = doc(db, 'teams', params.activeTeamId, 'members', params.uid);
      const mSnap = await getDoc(mRef);
      if (mSnap.exists() && mSnap.data().accountStatus === 'ACTIVE') {
        await updateDoc(mRef, {
          displayName: cleanName,
          jobTitle: jobTitle ?? deleteField(),
          skills: cleanSkills,
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // Non-fatal
    }
  }

  try {
    await syncWebFcmTokenNotificationState(params.uid, params.notificationsEnabled);
  } catch {
    // Non-fatal
  }
}

// --- Subscriptions ---

export function subscribeUserProfile(
  uid: string,
  onData: (profile: UserProfile | null) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!uid) {
    onData(null);
    return () => {};
  }
  return onSnapshot(
    doc(db, 'users', uid),
    (snap) => {
      if (!snap.exists()) {
        onData(null);
        return;
      }
      const d = snap.data();
      onData({
        userId: String(d.userId || uid),
        displayName: String(d.displayName || ''),
        email: String(d.email || ''),
        photoUrl: d.photoUrl ?? null,
        phone: d.phone ?? null,
        jobTitle: d.jobTitle ?? null,
        bio: d.bio ?? null,
        skills: Array.isArray(d.skills) ? d.skills : [],
        activeTeamId: d.activeTeamId ?? null,
        timezone: String(d.timezone || 'Asia/Kolkata'),
        notificationsEnabled: Boolean(d.notificationsEnabled ?? true),
        createdAt: d.createdAt ?? null,
        updatedAt: d.updatedAt ?? null,
      });
    },
    (err) => onError?.(err)
  );
}

export function subscribeUserTeams(
  uid: string,
  onData: (teams: Team[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!uid) {
    onData([]);
    return () => {};
  }
  const q = query(collection(db, 'teams'), where('memberUids', 'array-contains', uid));
  return onSnapshot(
    q,
    (snap) => {
      const teams = snap.docs
        .map((d) => mapTeam(d.id, d.data()))
        .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
      onData(teams);
    },
    (err) => onError?.(err)
  );
}

export function subscribePendingInviteTeams(
  email: string,
  uid: string,
  onData: (teams: Team[]) => void
): Unsubscribe {
  const normalized = email.trim().toLowerCase();
  if (!uid || !normalized) {
    onData([]);
    return () => {};
  }
  const q = query(collection(db, 'teams'), where('memberEmails', 'array-contains', normalized));
  return onSnapshot(
    q,
    async (snap) => {
      const candidates = snap.docs
        .map((d) => mapTeam(d.id, d.data()))
        .filter((t) => !t.memberUids.includes(uid));

      const verified: Team[] = [];
      for (const team of candidates) {
        try {
          const invSnap = await getDocs(
            query(collection(db, 'teams', team.id, 'invitations'), where('email', '==', normalized))
          );
          const invites = invSnap.docs.map((d) => d.data() as TeamInvitation);
          if (invites.length === 0 || invites.some((i) => isInvitationActivePending(i))) {
            verified.push(team);
          }
        } catch {
          verified.push(team);
        }
      }
      onData(verified);
    },
    () => {
      onData([]);
    }
  );
}

export function subscribeTeamMembers(
  teamId: string,
  uid: string,
  onData: (members: TeamMember[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !uid) {
    onData([]);
    return () => {};
  }
  return onSnapshot(
    collection(db, 'teams', teamId, 'members'),
    (snap) => {
      const weight = (r: MemberRole) => (r === 'OWNER' ? 0 : r === 'ADMIN' ? 1 : 2);
      const list = snap.docs
        .map((d) => mapMember(d.id, d.data()))
        .sort((a, b) => {
          const wr = weight(parseMemberRole(a.role)) - weight(parseMemberRole(b.role));
          return wr !== 0 ? wr : a.displayName.toLowerCase().localeCompare(b.displayName.toLowerCase());
        });
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeInvitations(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  email: string,
  onData: (invites: TeamInvitation[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid || (!isPrivileged && !email)) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'invitations');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('email', '==', email.trim().toLowerCase()));

  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TeamInvitation, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeJoinRequests(
  teamId: string,
  isPrivileged: boolean,
  onData: (requests: WorkspaceJoinRequest[]) => void
): Unsubscribe {
  if (!teamId || !isPrivileged) {
    onData([]);
    return () => {};
  }
  const q = query(
    collection(db, 'teams', teamId, 'join_requests'),
    orderBy('requestedAtMillis', 'desc')
  );
  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => mapJoinRequest(d.id, d.data())));
    },
    () => onData([])
  );
}

export function subscribeUserJoinRequest(
  teamId: string,
  userUid: string,
  onData: (req: WorkspaceJoinRequest | null) => void
): Unsubscribe {
  if (!teamId || !userUid) {
    onData(null);
    return () => {};
  }
  return onSnapshot(
    doc(db, 'teams', teamId, 'join_requests', `${teamId}_${userUid}`),
    (snap) => {
      onData(snap.exists() ? mapJoinRequest(snap.id, snap.data()) : null);
    },
    () => onData(null)
  );
}

export function subscribeAnnouncements(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (items: Announcement[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'announcements');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUids', 'array-contains', uid));

  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({
          id: d.id,
          ...(d.data() as Omit<Announcement, 'id'>),
          readByUids: Array.isArray(d.data().readByUids) ? d.data().readByUids : [],
          memberUids: Array.isArray(d.data().memberUids) ? d.data().memberUids : [],
        }))
        .sort((a, b) => {
          if (a.pinned !== b.pinned) return a.pinned ? -1 : 1;
          return timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt);
        });
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeNotifications(
  teamId: string,
  recipientUid: string,
  onData: (items: TeamNotification[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !recipientUid) {
    onData([]);
    return () => {};
  }
  const q = query(
    collection(db, 'teams', teamId, 'notifications'),
    where('recipientUid', '==', recipientUid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TeamNotification, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeActivityLogs(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (logs: ActivityLog[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'activity_logs');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('actorUid', '==', uid));

  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<ActivityLog, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    () => onData([])
  );
}

export function subscribeReports(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (reports: TeamReport[]) => void
): Unsubscribe {
  if (!teamId || !uid || !isPrivileged || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const q = query(
    collection(db, 'teams', teamId, 'reports'),
    where('adminUid', '==', workspaceAdminUid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TeamReport, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    () => onData([])
  );
}

// --- Workspace & Invite Mutations ---

export async function createWorkspace(params: {
  name: string;
  description?: string;
  workspaceType?: WorkspaceType;
  weeklyTargetHours: number;
  creatorName: string;
  creatorEmail: string;
  creatorPhotoUrl?: string | null;
}): Promise<string> {
  const uid = requireUserId(auth);
  const cleanName = params.name.trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new Error('Workspace name must be 2 to 80 characters.');
  }
  const normalizedEmail = (params.creatorEmail.trim().toLowerCase() || 'owner@teamflow.app').slice(0, 160);
  const teamRef = doc(collection(db, 'teams'));
  const teamId = teamRef.id;
  const targetHours = Math.max(1, Math.min(168, Math.round(params.weeklyTargetHours || 40)));
  const resolvedWorkspaceType: WorkspaceType = params.workspaceType === 'COLLEGE' ? 'COLLEGE' : 'CLASS';

  const teamPayload: Record<string, unknown> = {
    name: cleanName,
    workspaceType: resolvedWorkspaceType,
    timezone: 'Asia/Kolkata',
    adminUid: uid,
    adminEmail: normalizedEmail,
    ownerUid: uid,
    ownerEmail: normalizedEmail,
    adminUids: [uid],
    memberUids: [uid],
    memberEmails: [normalizedEmail],
    weeklyTargetHours: targetHours,
    allowSelfRevision: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const desc = optStr(params.description, 400);
  if (desc) teamPayload.description = desc;

  await setDoc(teamRef, teamPayload);

  const memberName = (params.creatorName.trim() || 'Workspace Owner').slice(0, 80);
  const memberPayload: Record<string, unknown> = {
    teamId,
    uid,
    adminUid: uid,
    email: normalizedEmail,
    displayName: memberName,
    role: 'OWNER',
    accountStatus: 'ACTIVE',
    jobTitle: 'Workspace Owner',
    totalFinalizedPoints: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const photo = optStr(params.creatorPhotoUrl, 500);
  if (photo) memberPayload.photoUrl = photo;
  await setDoc(doc(db, 'teams', teamId, 'members', uid), memberPayload);

  await logActivityInternal({
    teamId,
    adminUid: uid,
    actorUid: uid,
    actorName: memberName,
    actorRole: 'OWNER',
    action: 'WORKSPACE_CREATED',
    targetType: 'TEAM',
    targetId: teamId,
    targetTitle: cleanName,
    details: `Created Issac TTM workspace ${cleanName}`,
  });

  await updateDoc(doc(db, 'users', uid), {
    activeTeamId: teamId,
    updatedAt: serverTimestamp(),
  });

  return teamId;
}

export async function lookupInvitationByToken(
  rawToken: string,
  currentUid: string,
  currentEmail: string
): Promise<ResolvedInvitePreview> {
  const tokenHash = await hashToken(rawToken);
  if (!tokenHash) throw new Error('Invalid invitation link or token.');
  let snap;
  try {
    snap = await getDoc(doc(db, 'invite_links', tokenHash));
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (!currentUid && code === 'permission-denied') {
      throw new Error('Sign in with Google to verify and view this workspace invitation.');
    }
    throw err;
  }
  if (!snap.exists()) {
    throw new Error('Invitation link was not found or has been permanently removed.');
  }
  const lookup = mapInviteLookup(tokenHash, snap.data());

  let alreadyMember = false;
  if (currentUid && lookup.teamId) {
    try {
      const myTeamsSnap = await getDocs(
        query(collection(db, 'teams'), where('memberUids', 'array-contains', currentUid))
      );
      alreadyMember = myTeamsSnap.docs.some((d) => d.id === lookup.teamId);
    } catch {
      alreadyMember = false;
    }
  }

  const emailMatches =
    Boolean(lookup.isShareable) ||
    !lookup.invitedEmail ||
    !currentUid ||
    currentEmail.trim().toLowerCase() === lookup.invitedEmail.trim().toLowerCase();

  let existingRequest: WorkspaceJoinRequest | null = null;
  if (currentUid && lookup.teamId) {
    try {
      const reqSnap = await getDoc(
        doc(db, 'teams', lookup.teamId, 'join_requests', `${lookup.teamId}_${currentUid}`)
      );
      if (reqSnap.exists()) {
        existingRequest = mapJoinRequest(reqSnap.id, reqSnap.data());
      }
    } catch {
      existingRequest = null;
    }
  }

  return {
    lookup,
    alreadyMember,
    emailMatches,
    isExpired: lookup.expiresAtMillis > 0 && Date.now() > lookup.expiresAtMillis,
    existingRequest,
  };
}

export async function acceptInvitationByToken(params: {
  rawToken: string;
  userName: string;
  userEmail: string;
  photoUrl?: string | null;
}): Promise<string> {
  const uid = requireUserId(auth);
  const cleanEmail = params.userEmail.trim().toLowerCase();
  const tokenHash = await hashToken(params.rawToken);
  if (!tokenHash) throw new Error('Invalid invitation link or token.');

  const linkRef = doc(db, 'invite_links', tokenHash);
  const linkSnap = await getDoc(linkRef);
  if (!linkSnap.exists()) throw new Error('Invitation link was not found or has been removed.');
  const lookup = mapInviteLookup(tokenHash, linkSnap.data());

  const effStatus = effectiveInvitationStatus(lookup.status, lookup.expiresAtMillis);
  if (effStatus === 'REVOKED') throw new Error('This invitation was revoked by a workspace admin.');
  if (effStatus === 'DECLINED') throw new Error('This invitation was already declined.');
  if (effStatus === 'EXPIRED') throw new Error('This invitation link has expired. Ask an admin to generate a fresh link.');
  if (effStatus === 'ACCEPTED') {
    if (lookup.acceptedByUid === uid) {
      await persistActiveTeamId(uid, lookup.teamId);
      return lookup.teamId;
    }
    throw new Error('This invitation has already been used.');
  }

  if (cleanEmail !== lookup.invitedEmail.trim().toLowerCase()) {
    throw new Error(
      `Sign in with ${maskEmail(lookup.invitedEmail)} to accept this invitation (currently ${cleanEmail}).`
    );
  }

  const teamSnap = await getDoc(doc(db, 'teams', lookup.teamId));
  if (!teamSnap.exists()) throw new Error('Target workspace no longer exists.');
  const team = mapTeam(teamSnap.id, teamSnap.data());
  if (team.memberUids.includes(uid)) throw new Error(`You are already a member of ${team.name}.`);

  const canPromoteAdmin =
    parseMemberRole(lookup.role) === 'ADMIN' &&
    team.pendingAdminEmails.some((e) => e.toLowerCase() === cleanEmail);
  const grantedRole: MemberRole = canPromoteAdmin ? 'ADMIN' : 'MEMBER';

  const nowMillis = Date.now();
  const teamUpdates: Record<string, unknown> = {
    memberUids: Array.from(new Set([...team.memberUids, uid])).slice(0, 250),
    updatedAt: serverTimestamp(),
  };
  if (canPromoteAdmin) {
    teamUpdates.adminUids = Array.from(new Set([...effectiveAdminUids(team), uid])).slice(0, 50);
    teamUpdates.pendingAdminEmails = team.pendingAdminEmails
      .filter((e) => e.toLowerCase() !== cleanEmail)
      .slice(0, 50);
  }
  await updateDoc(doc(db, 'teams', team.id), teamUpdates);

  const memberRef = doc(db, 'teams', team.id, 'members', uid);
  const memberSnap = await getDoc(memberRef);
  if (!memberSnap.exists()) {
    const memberPayload: Record<string, unknown> = {
      teamId: team.id,
      uid,
      adminUid: team.adminUid,
      email: cleanEmail,
      displayName: (params.userName.trim() || cleanEmail.split('@')[0] || 'Member').slice(0, 80),
      role: grantedRole,
      accountStatus: 'ACTIVE',
      jobTitle: grantedRole === 'ADMIN' ? 'Workspace Admin' : 'Team Member',
      totalFinalizedPoints: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    const photo = optStr(params.photoUrl, 500);
    if (photo) memberPayload.photoUrl = photo;
    await setDoc(memberRef, memberPayload);
  }

  await updateDoc(linkRef, {
    status: 'ACCEPTED',
    acceptedByUid: uid,
    acceptedAtMillis: nowMillis,
    updatedAt: serverTimestamp(),
  });

  try {
    const invRef = doc(db, 'teams', team.id, 'invitations', lookup.invitationId);
    const invSnap = await getDoc(invRef);
    if (invSnap.exists() && invSnap.data().status === 'PENDING') {
      await updateDoc(invRef, {
        status: 'ACCEPTED',
        acceptedByUid: uid,
        acceptedAtMillis: nowMillis,
        updatedAt: serverTimestamp(),
      });
    }
  } catch {
    // Best-effort
  }

  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName: params.userName || cleanEmail,
    actorRole: grantedRole,
    action: 'MEMBER_JOINED',
    targetType: 'TEAM',
    targetId: team.id,
    targetTitle: team.name,
    details: `${params.userName || cleanEmail} joined ${team.name} as ${grantedRole} via invitation link`,
  });

  await updateDoc(doc(db, 'users', uid), {
    activeTeamId: team.id,
    updatedAt: serverTimestamp(),
  });

  return team.id;
}

export async function declineInvitationByToken(
  rawToken: string,
  userEmail: string
): Promise<void> {
  const uid = requireUserId(auth);
  const cleanEmail = userEmail.trim().toLowerCase();
  const tokenHash = await hashToken(rawToken);
  if (!tokenHash) throw new Error('Invalid invitation link or token.');

  const linkRef = doc(db, 'invite_links', tokenHash);
  const linkSnap = await getDoc(linkRef);
  if (!linkSnap.exists()) throw new Error('Invitation link was not found.');
  const lookup = mapInviteLookup(tokenHash, linkSnap.data());

  if (cleanEmail !== lookup.invitedEmail.trim().toLowerCase()) {
    throw new Error(`Sign in with ${maskEmail(lookup.invitedEmail)} to decline this invitation.`);
  }
  if (lookup.status !== 'PENDING') {
    throw new Error(`This invitation is already ${lookup.status.toLowerCase()}.`);
  }

  const nowMillis = Date.now();
  await updateDoc(linkRef, {
    status: 'DECLINED',
    acceptedByUid: uid,
    acceptedAtMillis: nowMillis,
    updatedAt: serverTimestamp(),
  });

  try {
    const invRef = doc(db, 'teams', lookup.teamId, 'invitations', lookup.invitationId);
    const invSnap = await getDoc(invRef);
    if (invSnap.exists() && invSnap.data().status === 'PENDING') {
      await updateDoc(invRef, {
        status: 'DECLINED',
        acceptedByUid: uid,
        acceptedAtMillis: nowMillis,
        updatedAt: serverTimestamp(),
      });
    }
  } catch {
    // Best-effort
  }
}

export async function acceptTeamInvitation(params: {
  team: Team;
  userName: string;
  userEmail: string;
  photoUrl?: string | null;
}): Promise<void> {
  const uid = requireUserId(auth);
  const cleanEmail = params.userEmail.trim().toLowerCase();
  if (params.team.memberUids.includes(uid)) {
    throw new Error(`You are already a member of ${params.team.name}.`);
  }

  const invSnap = await getDocs(
    query(collection(db, 'teams', params.team.id, 'invitations'), where('email', '==', cleanEmail))
  );
  const inviteDocs = invSnap.docs.map((d) => ({
    ref: d.ref,
    data: { id: d.id, ...(d.data() as Omit<TeamInvitation, 'id'>) },
  }));
  const activeInvite = inviteDocs.find((i) => isInvitationActivePending(i.data));
  if (inviteDocs.length > 0 && !activeInvite) {
    throw new Error('This invitation has expired or was revoked.');
  }

  const canPromoteAdmin =
    parseMemberRole(activeInvite?.data.role) === 'ADMIN' &&
    params.team.pendingAdminEmails.some((e) => e.toLowerCase() === cleanEmail);
  const grantedRole: MemberRole = canPromoteAdmin ? 'ADMIN' : 'MEMBER';

  const teamUpdates: Record<string, unknown> = {
    memberUids: Array.from(new Set([...params.team.memberUids, uid])).slice(0, 250),
    updatedAt: serverTimestamp(),
  };
  if (canPromoteAdmin) {
    teamUpdates.adminUids = Array.from(new Set([...effectiveAdminUids(params.team), uid])).slice(0, 50);
    teamUpdates.pendingAdminEmails = params.team.pendingAdminEmails
      .filter((e) => e.toLowerCase() !== cleanEmail)
      .slice(0, 50);
  }
  await updateDoc(doc(db, 'teams', params.team.id), teamUpdates);

  const memberRef = doc(db, 'teams', params.team.id, 'members', uid);
  const memberSnap = await getDoc(memberRef);
  if (!memberSnap.exists()) {
    const memberPayload: Record<string, unknown> = {
      teamId: params.team.id,
      uid,
      adminUid: params.team.adminUid,
      email: cleanEmail,
      displayName: (params.userName.trim() || cleanEmail.split('@')[0] || 'Member').slice(0, 80),
      role: grantedRole,
      accountStatus: 'ACTIVE',
      jobTitle: grantedRole === 'ADMIN' ? 'Workspace Admin' : 'Team Member',
      totalFinalizedPoints: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    const photo = optStr(params.photoUrl, 500);
    if (photo) memberPayload.photoUrl = photo;
    await setDoc(memberRef, memberPayload);
  }

  const nowMillis = Date.now();
  for (const item of inviteDocs) {
    if (item.data.status === 'PENDING') {
      await updateDoc(item.ref, {
        status: 'ACCEPTED',
        acceptedByUid: uid,
        acceptedAtMillis: nowMillis,
        updatedAt: serverTimestamp(),
      });
      if (item.data.tokenHash) {
        try {
          const lRef = doc(db, 'invite_links', item.data.tokenHash);
          const lSnap = await getDoc(lRef);
          if (lSnap.exists() && lSnap.data().status === 'PENDING') {
            await updateDoc(lRef, {
              status: 'ACCEPTED',
              acceptedByUid: uid,
              acceptedAtMillis: nowMillis,
              updatedAt: serverTimestamp(),
            });
          }
        } catch {
          // Non-fatal
        }
      }
    }
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.userName || cleanEmail,
    actorRole: grantedRole,
    action: 'MEMBER_JOINED',
    targetType: 'TEAM',
    targetId: params.team.id,
    targetTitle: params.team.name,
    details: `${params.userName || cleanEmail} joined ${params.team.name} as ${grantedRole}`,
  });

  await updateDoc(doc(db, 'users', uid), {
    activeTeamId: params.team.id,
    updatedAt: serverTimestamp(),
  });
}

export async function generateInvitation(params: {
  team: Team;
  email: string;
  invitedName: string;
  role: MemberRole;
  expiresInDays: number;
  invitedByName: string;
}): Promise<GeneratedInvitationResult> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can invite members.');
  }
  const assignedRole: MemberRole = params.role === 'ADMIN' ? 'ADMIN' : 'MEMBER';
  if (assignedRole === 'ADMIN' && !isTeamOwner(params.team, uid)) {
    throw new Error('Only the Workspace Owner can invite Admins.');
  }

  const cleanEmail = params.email.trim().toLowerCase();
  const cleanName = params.invitedName.trim();
  if (!EMAIL_REGEX.test(cleanEmail) || cleanEmail.length < 5 || cleanEmail.length > 160) {
    throw new Error('Enter a valid Google email address.');
  }
  if (!cleanName || cleanName.length > 80) {
    throw new Error("Enter the invitee's name (1 to 80 characters).");
  }

  const membersSnap = await getDocs(collection(db, 'teams', params.team.id, 'members'));
  const existingMember = membersSnap.docs
    .map((d) => mapMember(d.id, d.data()))
    .find((m) => m.email.toLowerCase() === cleanEmail);
  if (existingMember) {
    if (parseAccountStatus(existingMember.accountStatus) === 'ACTIVE') {
      throw new Error(`${cleanEmail} is already an active member of ${params.team.name}.`);
    }
    throw new Error(`${cleanEmail} is deactivated in Team Directory. Reactivate their membership instead.`);
  }

  const existingInvSnap = await getDocs(
    query(collection(db, 'teams', params.team.id, 'invitations'), where('email', '==', cleanEmail))
  );
  const existingInvites = existingInvSnap.docs.map(
    (d) => ({ id: d.id, ...(d.data() as Omit<TeamInvitation, 'id'>) })
  );
  if (existingInvites.some((i) => isInvitationActivePending(i))) {
    throw new Error(`An active pending invitation already exists for ${cleanEmail}. Refresh or revoke it instead.`);
  }

  const updatedEmails = Array.from(new Set([...params.team.memberEmails, cleanEmail]));
  if (updatedEmails.length > 250) {
    throw new Error('Workspace member limit (250) reached.');
  }

  const teamUpdates: Record<string, unknown> = {
    memberEmails: updatedEmails,
    updatedAt: serverTimestamp(),
  };
  if (assignedRole === 'ADMIN') {
    teamUpdates.pendingAdminEmails = Array.from(
      new Set([...params.team.pendingAdminEmails, cleanEmail])
    ).slice(0, 50);
  }
  await updateDoc(doc(db, 'teams', params.team.id), teamUpdates);

  const rawToken = generateRawToken();
  const tokenHash = await hashToken(rawToken);
  const deepLinkUrl = buildDeepLinkUrl(rawToken);
  const webLinkUrl = buildWebLinkUrl(rawToken);
  const expiresAtMillis = computeExpiryMillis(params.expiresInDays);
  const actorName = (params.invitedByName.trim() || teamRoleFor(params.team, uid)).slice(0, 80);

  const invRef = doc(collection(db, 'teams', params.team.id, 'invitations'));
  const invPayload: Record<string, unknown> = {
    teamId: params.team.id,
    teamName: params.team.name.slice(0, 80),
    email: cleanEmail,
    invitedName: cleanName,
    role: assignedRole,
    status: 'PENDING',
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    tokenHash,
    inviteLink: deepLinkUrl.slice(0, 400),
    expiresAtMillis,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const wsDesc = optStr(params.team.description, 400);
  if (wsDesc) invPayload.workspaceDescription = wsDesc;
  await setDoc(invRef, invPayload);

  const lookupPayload: Record<string, unknown> = {
    tokenHash,
    teamId: params.team.id,
    invitationId: invRef.id,
    teamName: params.team.name.slice(0, 80),
    invitedEmail: cleanEmail,
    invitedName: cleanName,
    role: assignedRole,
    status: 'PENDING',
    expiresAtMillis,
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (wsDesc) lookupPayload.workspaceDescription = wsDesc;
  await setDoc(doc(db, 'invite_links', tokenHash), lookupPayload);

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'MEMBER_INVITED',
    targetType: 'INVITATION',
    targetId: invRef.id,
    targetTitle: cleanName,
    details: `Generated ${assignedRole} invitation link for ${cleanName} (${cleanEmail})`,
  });

  const invitation: TeamInvitation = {
    id: invRef.id,
    teamId: params.team.id,
    teamName: params.team.name,
    workspaceDescription: params.team.description,
    email: cleanEmail,
    invitedName: cleanName,
    role: assignedRole,
    status: 'PENDING',
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    tokenHash,
    inviteLink: deepLinkUrl,
    expiresAtMillis,
  };

  return { invitation, rawToken, deepLinkUrl, webLinkUrl };
}

export async function generateShareableWorkspaceInviteLink(params: {
  team: Team;
  expiresInDays?: number;
  actorName?: string;
}): Promise<GeneratedInvitationResult> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can generate workspace invitation links.');
  }

  const days = params.expiresInDays ?? 30;
  const shareableDocId = `shareable_${params.team.id}`;
  const shareableInvRef = doc(db, 'teams', params.team.id, 'invitations', shareableDocId);
  let existingSnap;
  try {
    existingSnap = await getDoc(shareableInvRef);
  } catch {
    existingSnap = null;
  }

  const oldTokenHash = existingSnap?.exists() ? String(existingSnap.data().tokenHash || '') : '';
  if (oldTokenHash) {
    try {
      await updateDoc(doc(db, 'invite_links', oldTokenHash), {
        status: 'REVOKED',
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore if already deleted
    }
  }

  const rawToken = generateRawToken();
  const tokenHash = await hashToken(rawToken);
  const deepLinkUrl = buildDeepLinkUrl(rawToken);
  const webLinkUrl = buildWebLinkUrl(rawToken);
  const expiresAtMillis = computeExpiryMillis(days);
  const actorName = (params.actorName?.trim() || teamRoleFor(params.team, uid)).slice(0, 80);
  const wsDesc = optStr(params.team.description, 400);

  const lookupPayload: Record<string, unknown> = {
    tokenHash,
    teamId: params.team.id,
    invitationId: shareableDocId,
    teamName: params.team.name.slice(0, 80),
    invitedName: 'Anyone with link',
    role: 'MEMBER',
    status: 'PENDING',
    expiresAtMillis,
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    isShareable: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (wsDesc) lookupPayload.workspaceDescription = wsDesc;
  await setDoc(doc(db, 'invite_links', tokenHash), lookupPayload);

  if (existingSnap && existingSnap.exists()) {
    await updateDoc(shareableInvRef, {
      status: 'PENDING',
      invitedName: 'Shareable Workspace Link',
      tokenHash,
      inviteLink: deepLinkUrl.slice(0, 400),
      expiresAtMillis,
      invitedByUid: uid,
      invitedByName: actorName,
      updatedAt: serverTimestamp(),
    });
  } else {
    const invPayload: Record<string, unknown> = {
      teamId: params.team.id,
      teamName: params.team.name.slice(0, 80),
      email: '',
      invitedName: 'Shareable Workspace Link',
      role: 'MEMBER',
      status: 'PENDING',
      adminUid: params.team.adminUid,
      invitedByUid: uid,
      invitedByName: actorName,
      tokenHash,
      inviteLink: deepLinkUrl.slice(0, 400),
      expiresAtMillis,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (wsDesc) invPayload.workspaceDescription = wsDesc;
    await setDoc(shareableInvRef, invPayload);
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'WORKSPACE_INVITE_LINK_GENERATED',
    targetType: 'WORKSPACE_LINK',
    targetId: tokenHash,
    targetTitle: params.team.name,
    details: `Generated shareable workspace invitation link (valid for ${days} days)`,
  });

  const invitation: TeamInvitation = {
    id: shareableDocId,
    teamId: params.team.id,
    teamName: params.team.name,
    workspaceDescription: params.team.description,
    email: '',
    invitedName: 'Shareable Workspace Link',
    role: 'MEMBER',
    status: 'PENDING',
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    tokenHash,
    inviteLink: deepLinkUrl,
    expiresAtMillis,
  };

  return { invitation, rawToken, deepLinkUrl, webLinkUrl };
}

export async function revokeShareableWorkspaceInviteLink(params: {
  team: Team;
  tokenHash: string;
  actorName?: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can revoke workspace invitation links.');
  }
  if (params.tokenHash) {
    await updateDoc(doc(db, 'invite_links', params.tokenHash), {
      status: 'REVOKED',
      updatedAt: serverTimestamp(),
    });
  }
  const shareableInvRef = doc(db, 'teams', params.team.id, 'invitations', `shareable_${params.team.id}`);
  try {
    const snap = await getDoc(shareableInvRef);
    if (snap.exists()) {
      await updateDoc(shareableInvRef, {
        status: 'REVOKED',
        updatedAt: serverTimestamp(),
      });
    }
  } catch {
    // Non-fatal
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName?.trim() || 'Admin',
    actorRole: teamRoleFor(params.team, uid),
    action: 'WORKSPACE_INVITE_LINK_REVOKED',
    targetType: 'WORKSPACE_LINK',
    targetId: params.tokenHash || params.team.id,
    targetTitle: params.team.name,
    details: 'Revoked shareable workspace invitation link',
  });
}

export async function submitJoinRequest(params: {
  tokenHash: string;
  teamId: string;
  teamName: string;
  applicantUid: string;
  applicantName: string;
  applicantEmail: string;
  applicantPhotoUrl?: string | null;
}): Promise<string> {
  const uid = requireUserId(auth);
  if (uid !== params.applicantUid) throw new Error('Unauthorized join request attempt.');
  const cleanEmail = params.applicantEmail.trim().toLowerCase();
  if (!cleanEmail) throw new Error('Valid email address required.');
  if (!params.tokenHash) throw new Error('Valid workspace invitation link is required.');

  const linkSnap = await getDoc(doc(db, 'invite_links', params.tokenHash));
  if (!linkSnap.exists()) throw new Error('Invitation link is invalid or has been removed.');
  const lookup = mapInviteLookup(params.tokenHash, linkSnap.data());
  if (lookup.teamId !== params.teamId) throw new Error('Invitation link does not match this workspace.');
  if (lookup.expiresAtMillis > 0 && Date.now() > lookup.expiresAtMillis) {
    throw new Error('This invitation link has expired. Ask a workspace admin for a fresh link.');
  }
  if (effectiveInvitationStatus(lookup.status, lookup.expiresAtMillis) !== 'PENDING') {
    throw new Error(`This invitation link is no longer active (${lookup.status}).`);
  }

  const resolvedTeamName = lookup.teamName || params.teamName;
  const myTeamsSnap = await getDocs(
    query(collection(db, 'teams'), where('memberUids', 'array-contains', uid))
  );
  if (myTeamsSnap.docs.some((d) => d.id === params.teamId)) {
    throw new Error(`You are already a member of ${resolvedTeamName}.`);
  }

  const reqDocId = `${params.teamId}_${params.applicantUid}`;
  const reqRef = doc(db, 'teams', params.teamId, 'join_requests', reqDocId);
  let existingSnap = null;
  try {
    existingSnap = await getDoc(reqRef);
  } catch {
    existingSnap = null;
  }

  const nowMillis = Date.now();
  const requestDateStr = formatMillisIst(nowMillis).slice(0, 60);
  const cleanName = (params.applicantName.trim() || 'Applicant').slice(0, 80);
  const photo = optStr(params.applicantPhotoUrl, 500);

  if (existingSnap && existingSnap.exists()) {
    const existing = mapJoinRequest(existingSnap.id, existingSnap.data());
    if (existing.status === 'PENDING') {
      throw new Error(`You already have a pending join request for ${resolvedTeamName}.`);
    }
    if (existing.status === 'ACCEPTED') {
      throw new Error(`Your join request for ${resolvedTeamName} has already been approved.`);
    }
    const resubmitUpdates: Record<string, unknown> = {
      status: 'PENDING',
      applicantName: cleanName,
      applicantEmail: cleanEmail.slice(0, 160),
      requestedAtMillis: nowMillis,
      requestDate: requestDateStr,
      tokenHash: params.tokenHash.slice(0, 128),
      updatedAt: serverTimestamp(),
    };
    if (photo) resubmitUpdates.applicantPhotoUrl = photo;
    await updateDoc(reqRef, resubmitUpdates);
  } else {
    const createPayload: Record<string, unknown> = {
      teamId: params.teamId,
      teamName: resolvedTeamName.slice(0, 80),
      applicantUid: params.applicantUid,
      applicantName: cleanName,
      applicantEmail: cleanEmail.slice(0, 160),
      status: 'PENDING',
      requestedAtMillis: nowMillis,
      requestDate: requestDateStr,
      tokenHash: params.tokenHash.slice(0, 128),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (photo) createPayload.applicantPhotoUrl = photo;
    await setDoc(reqRef, createPayload);
  }

  try {
    await createNotificationInternal({
      teamId: params.teamId,
      adminUid: lookup.adminUid,
      recipientUid: lookup.adminUid,
      type: 'JOIN_REQUEST_SUBMITTED',
      title: 'New Join Request',
      message: `${cleanName} (${cleanEmail}) requested to join ${resolvedTeamName}.`,
      targetType: 'JOIN_REQUEST',
      targetId: reqDocId,
      actorName: cleanName,
    });
  } catch {
    // Best-effort
  }

  return reqDocId;
}

export async function approveJoinRequest(params: {
  team: Team;
  request: WorkspaceJoinRequest;
  adminName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can approve join requests.');
  }
  if (params.request.status !== 'PENDING') {
    throw new Error('Only pending join requests can be approved.');
  }

  const cleanEmail = params.request.applicantEmail.trim().toLowerCase();
  const teamRef = doc(db, 'teams', params.team.id);

  await updateDoc(teamRef, {
    memberUids: Array.from(new Set([...params.team.memberUids, params.request.applicantUid])).slice(0, 250),
    memberEmails: Array.from(new Set([...params.team.memberEmails, cleanEmail])).slice(0, 250),
    updatedAt: serverTimestamp(),
  });

  const memberRef = doc(db, 'teams', params.team.id, 'members', params.request.applicantUid);
  const existingMemberSnap = await getDoc(memberRef);
  const photo = optStr(params.request.applicantPhotoUrl, 500);

  if (existingMemberSnap.exists()) {
    const memberUpdates: Record<string, unknown> = {
      displayName: (params.request.applicantName.trim() || 'Team Member').slice(0, 80),
      accountStatus: 'ACTIVE',
      updatedAt: serverTimestamp(),
    };
    if (photo) memberUpdates.photoUrl = photo;
    await updateDoc(memberRef, memberUpdates);
  } else {
    const newMemberPayload: Record<string, unknown> = {
      teamId: params.team.id,
      uid: params.request.applicantUid,
      adminUid: params.team.adminUid,
      email: cleanEmail,
      displayName: (params.request.applicantName.trim() || 'Team Member').slice(0, 80),
      role: 'MEMBER',
      accountStatus: 'ACTIVE',
      totalFinalizedPoints: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (photo) newMemberPayload.photoUrl = photo;
    await setDoc(memberRef, newMemberPayload);
  }

  await updateDoc(doc(db, 'teams', params.team.id, 'join_requests', params.request.id), {
    status: 'ACCEPTED',
    reviewedByUid: uid,
    reviewedByName: params.adminName.trim().slice(0, 80) || 'Admin',
    reviewedAtMillis: Date.now(),
    updatedAt: serverTimestamp(),
  });

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.adminName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'JOIN_REQUEST_APPROVED',
    targetType: 'MEMBER',
    targetId: params.request.applicantUid,
    targetTitle: params.request.applicantName,
    details: `Approved join request for ${params.request.applicantName} (${cleanEmail})`,
  });

  try {
    await createNotificationInternal({
      teamId: params.team.id,
      adminUid: params.team.adminUid,
      recipientUid: params.request.applicantUid,
      type: 'JOIN_REQUEST_APPROVED',
      title: `Welcome to ${params.team.name}!`,
      message: `Your request to join ${params.team.name} was approved by ${params.adminName}.`,
      targetType: 'TEAM',
      targetId: params.team.id,
      actorName: params.adminName,
    });
  } catch {
    // Non-fatal
  }
}

export async function rejectJoinRequest(params: {
  team: Team;
  request: WorkspaceJoinRequest;
  adminName: string;
  reviewNote?: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can reject join requests.');
  }
  if (params.request.status !== 'PENDING') {
    throw new Error('Only pending join requests can be rejected.');
  }

  const reqUpdates: Record<string, unknown> = {
    status: 'REJECTED',
    reviewedByUid: uid,
    reviewedByName: params.adminName.trim().slice(0, 80) || 'Admin',
    reviewedAtMillis: Date.now(),
    updatedAt: serverTimestamp(),
  };
  const note = optStr(params.reviewNote, 500);
  if (note) reqUpdates.reviewNote = note;

  await updateDoc(doc(db, 'teams', params.team.id, 'join_requests', params.request.id), reqUpdates);

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.adminName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'JOIN_REQUEST_REJECTED',
    targetType: 'JOIN_REQUEST',
    targetId: params.request.id,
    targetTitle: params.request.applicantName,
    details: `Declined join request for ${params.request.applicantName}`,
  });
}

export async function refreshInvitation(params: {
  team: Team;
  invitation: TeamInvitation;
  expiresInDays?: number;
  actorName: string;
}): Promise<GeneratedInvitationResult> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can refresh invitations.');
  }

  if (params.invitation.tokenHash) {
    try {
      await deleteDoc(doc(db, 'invite_links', params.invitation.tokenHash));
    } catch {
      // Non-fatal
    }
  }

  const cleanEmail = params.invitation.email.trim().toLowerCase();
  const teamUpdates: Record<string, unknown> = {
    memberEmails: Array.from(new Set([...params.team.memberEmails, cleanEmail])).slice(0, 250),
    updatedAt: serverTimestamp(),
  };
  if (parseMemberRole(params.invitation.role) === 'ADMIN' && isTeamOwner(params.team, uid)) {
    teamUpdates.pendingAdminEmails = Array.from(
      new Set([...params.team.pendingAdminEmails, cleanEmail])
    ).slice(0, 50);
  }
  await updateDoc(doc(db, 'teams', params.team.id), teamUpdates);

  const rawToken = generateRawToken();
  const tokenHash = await hashToken(rawToken);
  const deepLinkUrl = buildDeepLinkUrl(rawToken);
  const webLinkUrl = buildWebLinkUrl(rawToken);
  const expiresAtMillis = computeExpiryMillis(params.expiresInDays ?? 7);
  const actorName = (params.actorName.trim() || teamRoleFor(params.team, uid)).slice(0, 80);
  const role: MemberRole = parseMemberRole(params.invitation.role) === 'ADMIN' ? 'ADMIN' : 'MEMBER';

  await updateDoc(doc(db, 'teams', params.team.id, 'invitations', params.invitation.id), {
    status: 'PENDING',
    tokenHash,
    inviteLink: deepLinkUrl.slice(0, 400),
    expiresAtMillis,
    invitedByUid: uid,
    invitedByName: actorName,
    updatedAt: serverTimestamp(),
  });

  const lookupPayload: Record<string, unknown> = {
    tokenHash,
    teamId: params.team.id,
    invitationId: params.invitation.id,
    teamName: params.team.name.slice(0, 80),
    invitedEmail: cleanEmail,
    invitedName: params.invitation.invitedName,
    role,
    status: 'PENDING',
    expiresAtMillis,
    adminUid: params.team.adminUid,
    invitedByUid: uid,
    invitedByName: actorName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const wsDesc = optStr(params.team.description, 400);
  if (wsDesc) lookupPayload.workspaceDescription = wsDesc;
  await setDoc(doc(db, 'invite_links', tokenHash), lookupPayload);

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'INVITATION_REFRESHED',
    targetType: 'INVITATION',
    targetId: params.invitation.id,
    targetTitle: params.invitation.invitedName,
    details: `Refreshed invitation link & expiry for ${params.invitation.email}`,
  });

  return {
    invitation: {
      ...params.invitation,
      status: 'PENDING',
      tokenHash,
      inviteLink: deepLinkUrl,
      expiresAtMillis,
      invitedByUid: uid,
      invitedByName: actorName,
    },
    rawToken,
    deepLinkUrl,
    webLinkUrl,
  };
}

async function pruneUnjoinedEmailsFromTeamInternal(
  team: Team,
  candidateEmails: string[]
): Promise<void> {
  const candidates = new Set(
    candidateEmails.map((e) => e.trim().toLowerCase()).filter(Boolean)
  );
  if (candidates.size === 0) return;

  const teamRef = doc(db, 'teams', team.id);
  const teamSnap = await getDoc(teamRef);
  if (!teamSnap.exists()) return;

  const currentMemberEmails = (teamSnap.data().memberEmails as string[]) || [];
  const currentPendingAdmins = (teamSnap.data().pendingAdminEmails as string[]) || [];

  const membersSnap = await getDocs(collection(db, 'teams', team.id, 'members'));
  const activeMemberEmails = new Set(
    membersSnap.docs.map((d) => String(d.data().email || '').trim().toLowerCase())
  );

  const remInvSnap = await getDocs(collection(db, 'teams', team.id, 'invitations'));
  const remInvites = remInvSnap.docs.map((d) => d.data() as TeamInvitation);
  const activePendingEmails = new Set(
    remInvites.filter((i) => isInvitationActivePending(i)).map((i) => i.email.trim().toLowerCase())
  );
  const activePendingAdminEmails = new Set(
    remInvites
      .filter((i) => isInvitationActivePending(i) && parseMemberRole(i.role) === 'ADMIN')
      .map((i) => i.email.trim().toLowerCase())
  );

  const keepOwnerEmail = effectiveOwnerEmail(team).trim().toLowerCase();
  const keepAdminEmail = team.adminEmail.trim().toLowerCase();

  let filteredMemberEmails = currentMemberEmails.filter((email) => {
    const low = email.trim().toLowerCase();
    return (
      !candidates.has(low) ||
      activeMemberEmails.has(low) ||
      activePendingEmails.has(low) ||
      low === keepOwnerEmail ||
      low === keepAdminEmail
    );
  });
  if (filteredMemberEmails.length === 0) {
    filteredMemberEmails = [keepOwnerEmail || keepAdminEmail];
  }

  const filteredPendingAdmins = currentPendingAdmins.filter((email) => {
    const low = email.trim().toLowerCase();
    return !candidates.has(low) || activePendingAdminEmails.has(low);
  });

  const updates: Record<string, unknown> = {
    memberEmails: Array.from(new Set(filteredMemberEmails)).slice(0, 250),
    updatedAt: serverTimestamp(),
  };
  if (currentPendingAdmins.length !== filteredPendingAdmins.length) {
    updates.pendingAdminEmails = Array.from(new Set(filteredPendingAdmins)).slice(0, 50);
  }
  await updateDoc(teamRef, updates);
}

export async function revokeInvitation(
  team: Team,
  invitation: TeamInvitation,
  actorName: string
): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(team, uid)) {
    throw new Error('Only workspace Owner or Admin can revoke invitations.');
  }

  await updateDoc(doc(db, 'teams', team.id, 'invitations', invitation.id), {
    status: 'REVOKED',
    updatedAt: serverTimestamp(),
  });

  if (invitation.tokenHash) {
    try {
      const lRef = doc(db, 'invite_links', invitation.tokenHash);
      const lSnap = await getDoc(lRef);
      if (lSnap.exists()) {
        await updateDoc(lRef, { status: 'REVOKED', updatedAt: serverTimestamp() });
      }
    } catch {
      // Best-effort
    }
  }

  await pruneUnjoinedEmailsFromTeamInternal(team, [invitation.email]);
  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(team, uid),
    action: 'INVITATION_REVOKED',
    targetType: 'INVITATION',
    targetId: invitation.id,
    targetTitle: invitation.invitedName,
    details: `Revoked pending invitation for ${invitation.email || 'shareable link'}`,
  });
}

export async function deleteInvitationRecord(
  team: Team,
  invitation: TeamInvitation,
  actorName: string
): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(team, uid)) {
    throw new Error('Only workspace Owner or Admin can delete invitation records.');
  }

  await deleteDoc(doc(db, 'teams', team.id, 'invitations', invitation.id));
  if (invitation.tokenHash) {
    try {
      await deleteDoc(doc(db, 'invite_links', invitation.tokenHash));
    } catch {
      // Ignore
    }
  }

  await pruneUnjoinedEmailsFromTeamInternal(team, [invitation.email]);
  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(team, uid),
    action: 'INVITATION_DELETED',
    targetType: 'INVITATION',
    targetId: invitation.id,
    targetTitle: invitation.invitedName,
    details: `Deleted invitation record for ${invitation.email || invitation.invitedName}`,
  });
}

export async function clearInvitationHistory(
  team: Team,
  invitations: TeamInvitation[],
  actorName: string
): Promise<number> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(team, uid)) {
    throw new Error('Only workspace Owner or Admin can clear invitation history.');
  }
  const toDelete = invitations.filter((i) => !isInvitationActivePending(i) && i.id);
  if (toDelete.length === 0) return 0;

  for (const inv of toDelete) {
    await deleteDoc(doc(db, 'teams', team.id, 'invitations', inv.id));
    if (inv.tokenHash) {
      try {
        await deleteDoc(doc(db, 'invite_links', inv.tokenHash));
      } catch {
        // Ignore
      }
    }
  }

  await pruneUnjoinedEmailsFromTeamInternal(
    team,
    toDelete.map((i) => i.email)
  );
  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(team, uid),
    action: 'INVITATION_HISTORY_CLEARED',
    targetType: 'INVITATION',
    targetId: team.id,
    targetTitle: team.name,
    details: `Cleared ${toDelete.length} historical invitation records`,
  });
  return toDelete.length;
}

// --- Member Management ---

export async function updateMemberRole(params: {
  team: Team;
  member: TeamMember;
  newRole: MemberRole;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamOwner(params.team, uid)) {
    throw new Error('Only the Workspace Owner can promote or demote roles.');
  }
  if (isTeamOwner(params.team, params.member.uid)) {
    throw new Error("Transfer ownership to change the Owner's role.");
  }
  if (params.newRole !== 'ADMIN' && params.newRole !== 'MEMBER') {
    throw new Error('Role must be Admin or Member.');
  }
  if (parseAccountStatus(params.member.accountStatus) !== 'ACTIVE') {
    throw new Error('Restore member to Active before changing role.');
  }

  const currentAdmins = effectiveAdminUids(params.team);
  const updatedAdmins =
    params.newRole === 'ADMIN'
      ? Array.from(new Set([...currentAdmins, params.member.uid])).slice(0, 50)
      : currentAdmins.filter((a) => a !== params.member.uid);

  await updateDoc(doc(db, 'teams', params.team.id), {
    adminUids: updatedAdmins.length > 0 ? updatedAdmins : [effectiveOwnerUid(params.team)],
    updatedAt: serverTimestamp(),
  });

  const memberUpdates: Record<string, unknown> = {
    role: params.newRole,
    updatedAt: serverTimestamp(),
  };
  if (params.newRole === 'ADMIN' && (!params.member.jobTitle || params.member.jobTitle === 'Team Member')) {
    memberUpdates.jobTitle = 'Workspace Admin';
  } else if (params.newRole === 'MEMBER' && params.member.jobTitle === 'Workspace Admin') {
    memberUpdates.jobTitle = 'Team Member';
  }
  await updateDoc(doc(db, 'teams', params.team.id, 'members', params.member.uid), memberUpdates);

  await createNotificationInternal({
    teamId: params.team.id,
    recipientUid: params.member.uid,
    adminUid: params.team.adminUid,
    type: 'ROLE_UPDATED',
    title: 'Workspace Role Updated',
    message: `You are now ${params.newRole} in ${params.team.name}.`,
    targetType: 'TEAM',
    targetId: params.team.id,
    actorName: params.actorName,
  });

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: 'OWNER',
    action: 'MEMBER_ROLE_UPDATED',
    targetType: 'MEMBER',
    targetId: params.member.uid,
    targetTitle: params.member.displayName,
    details: `Changed ${params.member.displayName}'s role to ${params.newRole}`,
  });
}

export async function transferOwnership(params: {
  team: Team;
  targetMember: TeamMember;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamOwner(params.team, uid)) {
    throw new Error('Only the current Workspace Owner can transfer ownership.');
  }
  if (params.targetMember.uid === uid) {
    throw new Error('Select another active member to transfer ownership to.');
  }
  if (parseAccountStatus(params.targetMember.accountStatus) !== 'ACTIVE') {
    throw new Error('Ownership can only be transferred to an active member.');
  }

  const mergedAdmins = Array.from(
    new Set([...effectiveAdminUids(params.team), params.targetMember.uid, uid])
  ).slice(0, 50);

  await updateDoc(doc(db, 'teams', params.team.id), {
    ownerUid: params.targetMember.uid,
    ownerEmail: params.targetMember.email.trim().toLowerCase().slice(0, 160),
    adminUids: mergedAdmins,
    updatedAt: serverTimestamp(),
  });

  await updateDoc(doc(db, 'teams', params.team.id, 'members', params.targetMember.uid), {
    role: 'OWNER',
    jobTitle: 'Workspace Owner',
    updatedAt: serverTimestamp(),
  });
  await updateDoc(doc(db, 'teams', params.team.id, 'members', uid), {
    role: 'ADMIN',
    jobTitle: 'Workspace Admin',
    updatedAt: serverTimestamp(),
  });

  await createNotificationInternal({
    teamId: params.team.id,
    recipientUid: params.targetMember.uid,
    adminUid: params.team.adminUid,
    type: 'OWNERSHIP_TRANSFERRED',
    title: 'Workspace Ownership Transferred',
    message: `You are now the Owner of ${params.team.name}.`,
    targetType: 'TEAM',
    targetId: params.team.id,
    actorName: params.actorName,
  });

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: 'OWNER',
    action: 'OWNERSHIP_TRANSFERRED',
    targetType: 'TEAM',
    targetId: params.team.id,
    targetTitle: params.team.name,
    details: `Transferred ownership of ${params.team.name} to ${params.targetMember.displayName}`,
  });
}

export async function updateMemberAccountStatus(params: {
  team: Team;
  memberUid: string;
  newStatus: AccountStatus;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only Owner or Admin can update account status.');
  }
  if (isTeamOwner(params.team, params.memberUid)) {
    throw new Error('Workspace Owner cannot be deactivated.');
  }
  if (params.memberUid === uid) {
    throw new Error('You cannot deactivate your own account.');
  }

  const mRef = doc(db, 'teams', params.team.id, 'members', params.memberUid);
  await updateDoc(mRef, {
    accountStatus: params.newStatus,
    updatedAt: serverTimestamp(),
  });

  if (params.newStatus === 'ACTIVE') {
    const mSnap = await getDoc(mRef);
    const mEmail = String(mSnap.data()?.email || '').trim().toLowerCase();
    const teamRef = doc(db, 'teams', params.team.id);
    const tSnap = await getDoc(teamRef);
    if (tSnap.exists()) {
      const uids = Array.from(
        new Set([...((tSnap.data().memberUids as string[]) || []), params.memberUid])
      ).slice(0, 250);
      const emails = mEmail
        ? Array.from(new Set([...((tSnap.data().memberEmails as string[]) || []), mEmail])).slice(0, 250)
        : ((tSnap.data().memberEmails as string[]) || []).slice(0, 250);
      await updateDoc(teamRef, {
        memberUids: uids,
        memberEmails: emails,
        updatedAt: serverTimestamp(),
      });
    }
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: params.newStatus === 'DEACTIVATED' ? 'MEMBER_DEACTIVATED' : 'MEMBER_REACTIVATED',
    targetType: 'MEMBER',
    targetId: params.memberUid,
    targetTitle: params.memberUid,
    details: `Changed member status to ${params.newStatus}`,
  });
}

export async function permanentlyDeleteTeamMember(params: {
  team: Team;
  member: TeamMember;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only an authorized workspace Owner or Admin can permanently delete a member.');
  }
  if (isTeamOwner(params.team, params.member.uid) || parseMemberRole(params.member.role) === 'OWNER') {
    throw new Error('Workspace Owner account cannot be permanently deleted.');
  }
  if (params.member.uid === uid) {
    throw new Error('You cannot permanently delete your own account.');
  }
  if (!isTeamOwner(params.team, uid) && parseMemberRole(params.member.role) === 'ADMIN') {
    throw new Error('Only the Workspace Owner can remove Admin accounts.');
  }

  await deleteDoc(doc(db, 'teams', params.team.id, 'members', params.member.uid));

  const teamRef = doc(db, 'teams', params.team.id);
  const teamSnap = await getDoc(teamRef);
  const normalizedEmail = params.member.email.trim().toLowerCase();
  if (teamSnap.exists()) {
    const tData = teamSnap.data();
    const uids = ((tData.memberUids as string[]) || []).filter((id) => id !== params.member.uid);
    const emails = ((tData.memberEmails as string[]) || []).filter(
      (e) => e.toLowerCase() !== normalizedEmail
    );
    const teamUpdates: Record<string, unknown> = {
      memberUids: uids.length > 0 ? uids : [effectiveOwnerUid(params.team)],
      memberEmails: emails.length > 0 ? emails : [effectiveOwnerEmail(params.team).toLowerCase()],
      updatedAt: serverTimestamp(),
    };
    if (isTeamOwner(params.team, uid)) {
      const admins = ((tData.adminUids as string[]) || []).filter((id) => id !== params.member.uid);
      if (admins.length > 0) teamUpdates.adminUids = admins;
      if (Array.isArray(tData.pendingAdminEmails)) {
        teamUpdates.pendingAdminEmails = (tData.pendingAdminEmails as string[]).filter(
          (e) => e.toLowerCase() !== normalizedEmail
        );
      }
    }
    await updateDoc(teamRef, teamUpdates);
  }

  if (normalizedEmail) {
    const invSnap = await getDocs(
      query(collection(db, 'teams', params.team.id, 'invitations'), where('email', '==', normalizedEmail))
    );
    for (const d of invSnap.docs) {
      const tHash = String(d.data().tokenHash || '');
      if (tHash) {
        try {
          await deleteDoc(doc(db, 'invite_links', tHash));
        } catch {
          // Ignore
        }
      }
      await deleteDoc(d.ref);
    }
  }

  const notifSnap = await getDocs(
    query(collection(db, 'teams', params.team.id, 'notifications'), where('recipientUid', '==', params.member.uid))
  );
  for (const d of notifSnap.docs) {
    await deleteDoc(d.ref);
  }

  const assignSnap = await getDocs(
    query(collection(db, 'teams', params.team.id, 'task_assignments'), where('memberUid', '==', params.member.uid))
  );
  for (const d of assignSnap.docs) {
    if (d.data().approvalStatus !== 'APPROVED') {
      await deleteDoc(d.ref);
    }
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'MEMBER_PERMANENTLY_DELETED',
    targetType: 'MEMBER',
    targetId: params.member.uid,
    targetTitle: params.member.displayName,
    details: `Permanently removed ${params.member.displayName} (${params.member.email}) from workspace`,
  });
}

export async function updateMemberPortfolio(params: {
  teamId: string;
  memberUid: string;
  displayName: string;
  jobTitle?: string;
  bio?: string;
  skills: string[];
  achievements: string[];
  workSamples: string[];
}): Promise<void> {
  requireUserId(auth);
  const cleanName = params.displayName.trim();
  if (!cleanName || cleanName.length > 80) {
    throw new Error('Display name must be 1 to 80 characters.');
  }
  const updates: Record<string, unknown> = {
    displayName: cleanName,
    skills: params.skills.map((s) => s.trim()).filter(Boolean).slice(0, 15),
    achievements: params.achievements.map((s) => s.trim()).filter(Boolean).slice(0, 20),
    workSamples: params.workSamples.map((s) => s.trim()).filter(Boolean).slice(0, 15),
    updatedAt: serverTimestamp(),
  };
  const jobTitle = optStr(params.jobTitle, 80);
  const bio = optStr(params.bio, 500);
  if (jobTitle) updates.jobTitle = jobTitle;
  if (bio) updates.bio = bio;

  await updateDoc(doc(db, 'teams', params.teamId, 'members', params.memberUid), updates);
}

export async function updateTeamSettings(params: {
  team: Team;
  name: string;
  description?: string;
  workspaceType?: WorkspaceType;
  timezone: string;
  weeklyTargetHours: number;
  allowSelfRevision: boolean;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can edit workspace settings.');
  }
  const cleanName = params.name.trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new Error('Workspace name must be 2 to 80 characters.');
  }

  const targetHours = Math.max(1, Math.min(168, Math.round(params.weeklyTargetHours || 40)));
  const updates: Record<string, unknown> = {
    name: cleanName,
    timezone: (params.timezone.trim() || 'Asia/Kolkata').slice(0, 60),
    weeklyTargetHours: targetHours,
    allowSelfRevision: params.allowSelfRevision,
    updatedAt: serverTimestamp(),
  };
  if (params.workspaceType) {
    updates.workspaceType = params.workspaceType === 'COLLEGE' ? 'COLLEGE' : 'CLASS';
  }
  const desc = optStr(params.description, 400);
  if (desc) updates.description = desc;

  await updateDoc(doc(db, 'teams', params.team.id), updates);

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'SETTINGS_UPDATED',
    targetType: 'TEAM',
    targetId: params.team.id,
    targetTitle: cleanName,
    details: `Updated workspace settings (target ${targetHours}h/week, timezone ${params.timezone})`,
  });
}

export async function deleteWorkspace(params: {
  team: Team;
  actorName?: string;
}): Promise<string | null> {
  const uid = requireUserId(auth);
  if (!isTeamOwner(params.team, uid)) {
    throw new Error('Only the Workspace Owner can permanently delete this workspace.');
  }

  const teamRef = doc(db, 'teams', params.team.id);

  // 1. Delete shared_files + Storage objects before deleting the root team doc
  try {
    const sharedSnap = await getDocs(collection(db, 'teams', params.team.id, 'shared_files'));
    for (const d of sharedSnap.docs) {
      const storagePath = String(d.data().storagePath || '').trim();
      const downloadUrl = String(d.data().downloadUrl || '').trim();
      try {
        if (storagePath) {
          await deleteObject(storageRef(storage, storagePath));
        } else if (downloadUrl) {
          await deleteObject(storageRef(storage, downloadUrl));
        }
      } catch {
        // Best-effort Storage cleanup
      }
      try {
        await deleteDoc(d.ref);
      } catch {
        // Best-effort Firestore cleanup
      }
    }
  } catch {
    // Best-effort subcollection cleanup
  }

  // 2. Delete tasks, description images, and attachments + Storage objects
  try {
    const tasksSnap = await getDocs(collection(db, 'teams', params.team.id, 'tasks'));
    for (const taskDoc of tasksSnap.docs) {
      const descUrls = Array.isArray(taskDoc.data().descriptionImageUrls)
        ? (taskDoc.data().descriptionImageUrls as string[])
        : [];
      for (const url of descUrls) {
        if (!url) continue;
        try {
          await deleteObject(storageRef(storage, url));
        } catch {
          // Best-effort Storage cleanup
        }
      }
      try {
        const attachSnap = await getDocs(
          collection(db, 'teams', params.team.id, 'tasks', taskDoc.id, 'attachments')
        );
        for (const attDoc of attachSnap.docs) {
          const storagePath = String(attDoc.data().storagePath || '').trim();
          const downloadUrl = String(attDoc.data().downloadUrl || '').trim();
          try {
            if (storagePath) {
              await deleteObject(storageRef(storage, storagePath));
            } else if (downloadUrl) {
              await deleteObject(storageRef(storage, downloadUrl));
            }
          } catch {
            // Best-effort
          }
          try {
            await deleteDoc(attDoc.ref);
          } catch {
            // Best-effort
          }
        }
      } catch {
        // Best-effort
      }
      try {
        await deleteDoc(taskDoc.ref);
      } catch {
        // Best-effort
      }
    }
  } catch {
    // Best-effort
  }

  // 3. Delete invitations & invite_links lookup docs
  try {
    const invSnap = await getDocs(collection(db, 'teams', params.team.id, 'invitations'));
    for (const invDoc of invSnap.docs) {
      const tHash = String(invDoc.data().tokenHash || '').trim();
      if (tHash) {
        try {
          await deleteDoc(doc(db, 'invite_links', tHash));
        } catch {
          // Best-effort
        }
      }
      try {
        await deleteDoc(invDoc.ref);
      } catch {
        // Best-effort
      }
    }
  } catch {
    // Best-effort
  }

  // 4. Delete standard deletable subcollections
  for (const subName of ['join_requests', 'announcements', 'daily_updates', 'reports'] as const) {
    try {
      const subSnap = await getDocs(collection(db, 'teams', params.team.id, subName));
      for (const d of subSnap.docs) {
        try {
          await deleteDoc(d.ref);
        } catch {
          // Best-effort
        }
      }
    } catch {
      // Best-effort
    }
  }

  // 5. Delete notifications scoped to the current user (rules require recipientUid == uid)
  try {
    const notifSnap = await getDocs(
      query(collection(db, 'teams', params.team.id, 'notifications'), where('recipientUid', '==', uid))
    );
    for (const d of notifSnap.docs) {
      try {
        await deleteDoc(d.ref);
      } catch {
        // Best-effort
      }
    }
  } catch {
    // Best-effort
  }

  // 6. Delete non-approved task_assignments
  try {
    const assignSnap = await getDocs(collection(db, 'teams', params.team.id, 'task_assignments'));
    for (const d of assignSnap.docs) {
      if (d.data().approvalStatus !== 'APPROVED') {
        try {
          await deleteDoc(d.ref);
        } catch {
          // Best-effort
        }
      }
    }
  } catch {
    // Best-effort
  }

  // 7. Delete pending/cancelled/failed scheduled_tasks
  try {
    const schedSnap = await getDocs(collection(db, 'teams', params.team.id, 'scheduled_tasks'));
    for (const d of schedSnap.docs) {
      const status = String(d.data().status || '');
      if (status === 'PENDING' || status === 'CANCELLED' || status === 'FAILED') {
        try {
          await deleteDoc(d.ref);
        } catch {
          // Best-effort
        }
      }
    }
  } catch {
    // Best-effort
  }

  // 8. Delete non-owner member docs (rules forbid deleting the Owner member doc while team exists)
  try {
    const membersSnap = await getDocs(collection(db, 'teams', params.team.id, 'members'));
    for (const d of membersSnap.docs) {
      const role = String(d.data().role || '');
      if (d.id !== uid && role !== 'OWNER') {
        try {
          await deleteDoc(d.ref);
        } catch {
          // Best-effort
        }
      }
    }
  } catch {
    // Best-effort
  }

  // 9. Delete root team document (strictly Owner-only in firestore.rules)
  await deleteDoc(teamRef);

  // 10. Resolve next workspace and update users/{uid}.activeTeamId
  const remainingSnap = await getDocs(
    query(collection(db, 'teams'), where('memberUids', 'array-contains', uid))
  );
  const nextTeamDoc = remainingSnap.docs.find((d) => d.id !== params.team.id);
  const nextTeamId = nextTeamDoc ? nextTeamDoc.id : null;

  try {
    await updateDoc(doc(db, 'users', uid), {
      activeTeamId: nextTeamId || deleteField(),
      updatedAt: serverTimestamp(),
    });
  } catch {
    // Best-effort if user doc hasn't been created yet
  }

  return nextTeamId;
}

// --- Announcements, Notifications, Reports ---

export async function publishAnnouncement(params: {
  team: Team;
  title: string;
  content: string;
  priority: AnnouncementPriority;
  pinned: boolean;
  expiresAtDate?: string;
  attachmentName?: string;
  authorName: string;
}): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only Owner or Admin can publish announcements.');
  }
  const cleanTitle = params.title.trim();
  const cleanContent = params.content.trim();
  if (cleanTitle.length < 2 || cleanTitle.length > 120) {
    throw new Error('Announcement title must be 2 to 120 characters.');
  }
  if (cleanContent.length < 2 || cleanContent.length > 3000) {
    throw new Error('Announcement content must be 2 to 3000 characters.');
  }

  const annRef = doc(collection(db, 'teams', params.team.id, 'announcements'));
  const payload: Record<string, unknown> = {
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    title: cleanTitle,
    content: cleanContent,
    authorUid: uid,
    authorName: (params.authorName.trim() || 'Admin').slice(0, 80),
    priority: params.priority,
    pinned: params.pinned,
    readByUids: [uid],
    memberUids: params.team.memberUids.slice(0, 250),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const exp = optStr(params.expiresAtDate, 20);
  const att = optStr(params.attachmentName, 200);
  if (exp) payload.expiresAtDate = exp;
  if (att) payload.attachmentName = att;

  await setDoc(annRef, payload);

  for (const memberUid of params.team.memberUids.filter((m) => m !== uid)) {
    try {
      await createNotificationInternal({
        teamId: params.team.id,
        recipientUid: memberUid,
        adminUid: params.team.adminUid,
        type: 'ANNOUNCEMENT',
        title: `Announcement: ${cleanTitle}`,
        message: cleanContent.slice(0, 160),
        targetType: 'ANNOUNCEMENT',
        targetId: annRef.id,
        actorName: params.authorName,
      });
    } catch {
      // Best-effort
    }
  }

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.authorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'ANNOUNCEMENT_PUBLISHED',
    targetType: 'ANNOUNCEMENT',
    targetId: annRef.id,
    targetTitle: cleanTitle,
    details: `Published ${params.priority} announcement`,
  });
}

export async function toggleAnnouncementPin(
  teamId: string,
  announcementId: string,
  pinned: boolean
): Promise<void> {
  requireUserId(auth);
  await updateDoc(doc(db, 'teams', teamId, 'announcements', announcementId), {
    pinned,
    updatedAt: serverTimestamp(),
  });
}

export async function markAnnouncementRead(
  teamId: string,
  announcement: Announcement,
  uid: string
): Promise<void> {
  const currentUid = requireUserId(auth);
  if (currentUid !== uid || announcement.readByUids.includes(uid)) return;
  await updateDoc(doc(db, 'teams', teamId, 'announcements', announcement.id), {
    readByUids: Array.from(new Set([...announcement.readByUids, uid])).slice(0, 250),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteAnnouncement(teamId: string, announcementId: string): Promise<void> {
  requireUserId(auth);
  await deleteDoc(doc(db, 'teams', teamId, 'announcements', announcementId));
}

export async function markNotificationRead(teamId: string, notificationId: string): Promise<void> {
  requireUserId(auth);
  await updateDoc(doc(db, 'teams', teamId, 'notifications', notificationId), {
    read: true,
    updatedAt: serverTimestamp(),
  });
}

export async function markAllNotificationsRead(
  teamId: string,
  notifications: TeamNotification[]
): Promise<void> {
  requireUserId(auth);
  const unread = notifications.filter((n) => !n.read && n.id);
  if (unread.length === 0) return;
  const batch = writeBatch(db);
  unread.forEach((n) => {
    batch.update(doc(db, 'teams', teamId, 'notifications', n.id), {
      read: true,
      updatedAt: serverTimestamp(),
    });
  });
  await batch.commit();
}

export async function deleteNotification(teamId: string, notificationId: string): Promise<void> {
  requireUserId(auth);
  await deleteDoc(doc(db, 'teams', teamId, 'notifications', notificationId));
}

export async function saveGeneratedReport(params: {
  team: Team;
  reportType: ReportType;
  title: string;
  dateRangeLabel: string;
  targetMemberUid?: string | null;
  targetMemberName?: string | null;
  targetTaskId?: string | null;
  taskCount: number;
  approvedCount: number;
  dailyUpdatesCount: number;
  totalHours: number;
  fileName: string;
  generatedByName: string;
}): Promise<string> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only authorized Owner or Admin can save workspace reports.');
  }
  const reportRef = doc(collection(db, 'teams', params.team.id, 'reports'));
  const payload: Record<string, unknown> = {
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    title: (params.title.trim() || params.reportType).slice(0, 160),
    reportType: params.reportType,
    dateRangeLabel: (params.dateRangeLabel.trim() || 'Workspace').slice(0, 100),
    taskCount: Math.max(0, Math.min(10000, Math.round(params.taskCount))),
    approvedCount: Math.max(0, Math.min(10000, Math.round(params.approvedCount))),
    dailyUpdatesCount: Math.max(0, Math.min(10000, Math.round(params.dailyUpdatesCount))),
    totalHours: Math.max(0, Math.min(100000, params.totalHours)),
    fileName: params.fileName.trim().slice(0, 200),
    generatedByUid: uid,
    generatedByName: (params.generatedByName.trim() || 'Admin').slice(0, 80),
    createdAt: serverTimestamp(),
  };
  const tmUid = optStr(params.targetMemberUid, 128);
  const tmName = optStr(params.targetMemberName, 80);
  const ttId = optStr(params.targetTaskId, 128);
  if (tmUid) payload.targetMemberUid = tmUid;
  if (tmName) payload.targetMemberName = tmName;
  if (ttId) payload.targetTaskId = ttId;

  await setDoc(reportRef, payload);
  return reportRef.id;
}

export async function deleteReport(
  team: Team,
  report: TeamReport,
  actorName: string
): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(team, uid)) {
    throw new Error('Only authorized workspace Owner or Admin can delete reports.');
  }
  await deleteDoc(doc(db, 'teams', team.id, 'reports', report.id));
  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(team, uid),
    action: 'REPORT_DELETED',
    targetType: 'REPORT',
    targetId: report.id,
    targetTitle: report.title,
    details: `Permanently deleted report '${report.title}' (${report.dateRangeLabel})`,
  });
}

export function subscribeWorkspaceSharedFiles(
  teamId: string,
  uid: string,
  onData: (files: WorkspaceSharedFile[]) => void
): Unsubscribe {
  if (!teamId || !uid) {
    onData([]);
    return () => {};
  }
  const q = query(
    collection(db, 'teams', teamId, 'shared_files'),
    orderBy('createdAt', 'desc')
  );
  return onSnapshot(
    q,
    (snap) => {
      onData(
        snap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<WorkspaceSharedFile, 'id'>),
        }))
      );
    },
    () => onData([])
  );
}

export async function uploadWorkspaceSharedFile(params: {
  team: Team;
  file: File;
  uploaderName: string;
  description?: string;
}): Promise<WorkspaceSharedFile> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can upload shared files.');
  }
  const { fileName, mimeType } = validateTaskOrWorkspaceFile(params.file);
  const safeName = fileName.replace(/[^a-zA-Z0-9._-]/g, '_');
  const storagePath = `teams/${params.team.id}/shared_files/${Date.now()}_${safeName}`;
  const fileStorageRef = storageRef(storage, storagePath);

  await uploadBytes(fileStorageRef, params.file, { contentType: mimeType });
  const downloadUrl = await getDownloadURL(fileStorageRef);

  const docRef = doc(collection(db, 'teams', params.team.id, 'shared_files'));
  const cleanDesc = optStr(params.description, 400);
  const wsType = parseWorkspaceType(params.team.workspaceType);
  const payload: Record<string, unknown> = {
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    uploaderUid: uid,
    uploaderName: (params.uploaderName.trim() || 'Admin').slice(0, 80),
    fileName,
    mimeType,
    sizeBytes: Math.max(1, Math.min(10_485_760, params.file.size)),
    storagePath,
    downloadUrl,
    workspaceType: wsType,
    createdAt: serverTimestamp(),
  };
  if (cleanDesc) payload.description = cleanDesc;

  await setDoc(docRef, payload);

  await logActivityInternal({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.uploaderName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'SHARED_FILE_UPLOADED',
    targetType: 'WORKSPACE',
    targetId: docRef.id,
    targetTitle: fileName,
    details: `Shared file "${fileName}" in ${wsType} workspace`,
  });

  return {
    id: docRef.id,
    ...(payload as Omit<WorkspaceSharedFile, 'id'>),
  };
}

export async function deleteWorkspaceSharedFile(
  team: Team,
  sharedFile: WorkspaceSharedFile,
  actorName: string
): Promise<void> {
  const uid = requireUserId(auth);
  if (!isTeamPrivileged(team, uid)) {
    throw new Error('Only workspace Owner or Admin can remove shared files.');
  }
  await deleteDoc(doc(db, 'teams', team.id, 'shared_files', sharedFile.id));
  if (sharedFile.storagePath) {
    try {
      await deleteObject(storageRef(storage, sharedFile.storagePath));
    } catch {
      // Ignore best-effort storage deletion error
    }
  }
  await logActivityInternal({
    teamId: team.id,
    adminUid: team.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(team, uid),
    action: 'SHARED_FILE_DELETED',
    targetType: 'WORKSPACE',
    targetId: sharedFile.id,
    targetTitle: sharedFile.fileName,
    details: `Removed shared file "${sharedFile.fileName}"`,
  });
}

export async function uploadUserProfilePhoto(
  userId: string,
  file: File,
  onProgress?: (pct: number) => void
): Promise<string> {
  validateProfilePhotoFile(file);
  const path = `users/${userId}/profile_photo/${Date.now()}_${file.name.replace(/[^a-zA-Z0-9._-]/g, '_')}`;
  const r = storageRef(storage, path);
  
  const uploadTask = uploadBytesResumable(r, file);
  await new Promise<void>((resolve, reject) => {
    uploadTask.on(
      'state_changed',
      (snapshot) => {
        const pct = Math.round((snapshot.bytesTransferred / snapshot.totalBytes) * 100);
        onProgress?.(pct);
      },
      (error) => reject(error),
      () => resolve()
    );
  });

  const downloadUrl = await getDownloadURL(r);
  const nowMillis = Date.now();

  const userRef = doc(db, 'users', userId);
  const userSnap = await getDoc(userRef);
  if (userSnap.exists()) {
    await updateDoc(userRef, {
      photoUrl: downloadUrl,
      photoStoragePath: path,
      photoMimeType: file.type,
      photoSizeBytes: file.size,
      photoUpdatedAtMillis: nowMillis,
      updatedAt: serverTimestamp(),
    });
  } else {
    // Initialize user profile if missing
    const email = auth.currentUser?.email || '';
    const name = auth.currentUser?.displayName || 'Issac TTM User';
    await setDoc(userRef, {
      userId,
      displayName: name,
      email,
      photoUrl: downloadUrl,
      photoStoragePath: path,
      photoMimeType: file.type,
      photoSizeBytes: file.size,
      photoUpdatedAtMillis: nowMillis,
      timezone: 'Asia/Kolkata',
      notificationsEnabled: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  // Sync photoUrl across all teams where user is a member
  const teamsSnap = await getDocs(query(collection(db, 'teams'), where('memberUids', 'array-contains', userId)));
  const batch = writeBatch(db);
  teamsSnap.docs.forEach((tDoc) => {
    const memberRef = doc(db, 'teams', tDoc.id, 'members', userId);
    batch.update(memberRef, {
      photoUrl: downloadUrl,
      updatedAt: serverTimestamp(),
    });
  });
  await batch.commit();

  return downloadUrl;
}

