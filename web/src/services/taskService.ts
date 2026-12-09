import {
  collection,
  deleteDoc,
  deleteField,
  deleteObject,
  doc,
  getDoc,
  getDocs,
  getDownloadURL,
  onSnapshot,
  orderBy,
  query,
  ref,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  uploadBytes,
  where,
  type DocumentData,
  type Unsubscribe,
} from '../firebase/config-exports';
import { auth, db, storage, functions } from '../firebase/config';
import { httpsCallable } from 'firebase/functions';
import {
  effectiveAdminUids,
  isTeamPrivileged,
  parseAccountStatus,
  parseMemberRole,
  parseTaskStatus,
  parseWorkspaceType,
  teamRoleFor,
  timestampToMillis,
  type ApprovalHistory,
  type DailyUpdate,
  type DailyUpdateApprovalStatus,
  type ScheduledTask,
  type ScheduleStatus,
  type ScheduleTargetMode,
  type DailyUpdateRevision,
  type MemberRole,
  type PointAdjustment,
  type PointTransaction,
  type SubmissionReviewStatus,
  type TaskAssignment,
  type TaskAttachment,
  type TaskComment,
  type TaskItem,
  type TaskPriority,
  type TaskStatus,
  type TaskSubmission,
  type Team,
  type TeamMember,
  type WorkPreviewItem,
} from '../types/models';
import {
  calculateAutoEarnedPoints,
  calculateMaxPoints,
  effectiveAssignedAtMillis,
  effectiveDeadlineAtMillis,
  effectiveMaxPoints,
  effectiveTaskStartTime,
  formatPoints,
  isTaskAccessWindowLockedForMember,
  round2,
} from '../utils/analyticsAndPoints';
import {
  compressImageFileForStorage,
  MAX_DESCRIPTION_IMAGES,
  validateTaskOrWorkspaceFile,
} from '../utils/attachments';
import { istTimeString, parseIstDateTimeToMillis } from '../utils/istTime';
import { buildManualPublishScheduleMetadata } from '../utils/scheduledTaskUtils';
import { createNotificationInternal, logActivityInternal } from './teamService';

export function parseEstimatedHours(raw: unknown, fallback = 2): number {
  if (raw === '' || raw === null || raw === undefined) return fallback;
  const num = Number(raw);
  if (!Number.isFinite(num)) return fallback;
  return round2(Math.max(0, Math.min(500, num)));
}

function optStr(val: string | null | undefined, maxLen: number): string | undefined {
  const t = val?.trim();
  return t ? t.slice(0, maxLen) : undefined;
}

function requireUserId(): string {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('User must be signed in with Google before accessing Firestore.');
  return uid;
}

async function resolveTeam(teamId: string, provided?: Team | null): Promise<Team> {
  if (provided && provided.id === teamId) return provided;
  const snap = await getDoc(doc(db, 'teams', teamId));
  if (!snap.exists()) throw new Error('Workspace not found.');
  const d = snap.data();
  return {
    id: snap.id,
    name: String(d.name || ''),
    description: d.description ?? null,
    workspaceType: parseWorkspaceType(d.workspaceType),
    timezone: String(d.timezone || 'Asia/Kolkata'),
    adminUid: String(d.adminUid || ''),
    adminEmail: String(d.adminEmail || ''),
    ownerUid: d.ownerUid ?? null,
    ownerEmail: d.ownerEmail ?? null,
    adminUids: Array.isArray(d.adminUids) ? d.adminUids : [],
    pendingAdminEmails: Array.isArray(d.pendingAdminEmails) ? d.pendingAdminEmails : [],
    memberUids: Array.isArray(d.memberUids) ? d.memberUids : [],
    memberEmails: Array.isArray(d.memberEmails) ? d.memberEmails : [],
    weeklyTargetHours: Number(d.weeklyTargetHours ?? 40),
    allowSelfRevision: Boolean(d.allowSelfRevision ?? true),
    createdAt: d.createdAt ?? null,
    updatedAt: d.updatedAt ?? null,
  };
}

async function ensureMemberUidsSynced(teamId: string, expectedUids: string[]): Promise<void> {
  if (!teamId || expectedUids.length === 0) return;
  try {
    const teamRef = doc(db, 'teams', teamId);
    const snap = await getDoc(teamRef);
    if (!snap.exists()) return;
    const data = snap.data();
    const existing: string[] = Array.isArray(data.memberUids) ? data.memberUids : [];
    const missing = expectedUids.filter((u) => u && !existing.includes(u));
    if (missing.length === 0) return;
    const merged = Array.from(new Set([...existing, ...missing])).slice(0, 250);
    await updateDoc(teamRef, {
      memberUids: merged,
      updatedAt: serverTimestamp(),
    });
  } catch (err) {
    console.warn('ensureMemberUidsSynced warning:', err);
  }
}

async function createNotificationSafely(
  params: Parameters<typeof createNotificationInternal>[0]
): Promise<void> {
  try {
    await createNotificationInternal(params);
  } catch (err) {
    console.warn('Non-fatal notification write skipped:', err);
  }
}

async function logActivitySafely(
  params: Parameters<typeof logActivityInternal>[0]
): Promise<void> {
  try {
    await logActivityInternal(params);
  } catch (err) {
    console.warn('Non-fatal activity log write skipped:', err);
  }
}

function mapTask(id: string, d: DocumentData): TaskItem {
  return {
    id,
    teamId: String(d.teamId || ''),
    adminUid: String(d.adminUid || ''),
    title: String(d.title || ''),
    description: d.description ?? null,
    descriptionImageUrls: Array.isArray(d.descriptionImageUrls) ? d.descriptionImageUrls : [],
    instructions: d.instructions ?? null,
    category: String(d.category || 'General'),
    tags: Array.isArray(d.tags) ? d.tags : [],
    priority: String(d.priority || 'MEDIUM'),
    manualPriority: d.manualPriority ? String(d.manualPriority) : String(d.priority || 'MEDIUM'),
    status: String(d.status || 'ASSIGNED'),
    assigneeUids: Array.isArray(d.assigneeUids) ? d.assigneeUids : [],
    assigneeNames: Array.isArray(d.assigneeNames) ? d.assigneeNames : [],
    createdByUid: String(d.createdByUid || ''),
    createdByName: String(d.createdByName || ''),
    startDate: String(d.startDate || ''),
    startTime: d.startTime ? String(d.startTime) : '09:00',
    dueDate: String(d.dueDate || ''),
    dueTime: String(d.dueTime || '18:00'),
    estimatedHours: parseEstimatedHours(d.estimatedHours, 2),
    loggedHours: Number(d.loggedHours ?? 0),
    progressPercent: Number(d.progressPercent ?? 0),
    assignedAtMillis: Number(d.assignedAtMillis ?? 0),
    deadlineAtMillis: Number(d.deadlineAtMillis ?? 0),
    accessWindowExpiresAtMillis: Number(d.accessWindowExpiresAtMillis ?? 0),
    maxPoints: Number(d.maxPoints ?? 0),
    blockerReason: d.blockerReason ?? null,
    cancellationReason: d.cancellationReason ?? null,
    latestFeedback: d.latestFeedback ?? null,
    latestSubmissionSummary: d.latestSubmissionSummary ?? null,
    archived: Boolean(d.archived),
    approvedAt: d.approvedAt ?? null,
    approvedByUid: d.approvedByUid ?? null,
    approvedByName: d.approvedByName ?? null,
    createdAt: d.createdAt ?? null,
    updatedAt: d.updatedAt ?? null,
  };
}

// --- Storage Upload ---

export async function uploadTaskDescriptionImage(
  teamId: string,
  taskId: string,
  file: File
): Promise<string> {
  const compressed = await compressImageFileForStorage(file);
  const fileName = `desc_${Date.now()}_${Math.random().toString(36).slice(2, 8)}.jpg`;
  const storageRef = ref(storage, `teams/${teamId}/tasks/${taskId}/description_images/${fileName}`);
  await uploadBytes(storageRef, compressed, { contentType: 'image/jpeg' });
  return await getDownloadURL(storageRef);
}

async function deleteImageByUrlBestEffort(imageUrl: string): Promise<void> {
  try {
    const r = ref(storage, imageUrl);
    await deleteObject(r);
  } catch {
    // Ignore storage deletion error
  }
}

// --- Real-Time Subscriptions ---

export function subscribeTasks(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (tasks: TaskItem[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'tasks');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));

  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => mapTask(d.id, d.data()))
        .sort(
          (a, b) =>
            (timestampToMillis(b.updatedAt) || timestampToMillis(b.createdAt)) -
            (timestampToMillis(a.updatedAt) || timestampToMillis(a.createdAt))
        );
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeTask(
  teamId: string,
  taskId: string,
  uid: string,
  onData: (task: TaskItem | null) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  if (!teamId || !taskId || !uid) {
    onData(null);
    return () => {};
  }
  return onSnapshot(
    doc(db, 'teams', teamId, 'tasks', taskId),
    (snap) => onData(snap.exists() ? mapTask(snap.id, snap.data()) : null),
    (err) => onError?.(err)
  );
}

export function subscribeTaskAssignments(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (assignments: TaskAssignment[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'task_assignments');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUid', '==', uid));

  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<TaskAssignment, 'id'>) })));
    },
    () => onData([])
  );
}

export function subscribeSubmissions(
  teamId: string,
  taskId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (subs: TaskSubmission[]) => void
): Unsubscribe {
  if (!teamId || !taskId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'tasks', taskId, 'submissions');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));

  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TaskSubmission, 'id'>) }))
        .sort((a, b) => b.revisionNumber - a.revisionNumber);
      onData(list);
    },
    () => onData([])
  );
}

export async function fetchSubmissionsForTask(
  teamId: string,
  taskId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string
): Promise<TaskSubmission[]> {
  if (!teamId || !taskId || !uid || !workspaceAdminUid) return [];
  const colRef = collection(db, 'teams', teamId, 'tasks', taskId, 'submissions');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));
  const snap = await getDocs(q);
  return snap.docs
    .map((d) => ({ id: d.id, ...(d.data() as Omit<TaskSubmission, 'id'>) }))
    .sort((a, b) => b.revisionNumber - a.revisionNumber);
}

export function subscribeComments(
  teamId: string,
  taskId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (comments: TaskComment[]) => void
): Unsubscribe {
  if (!teamId || !taskId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'tasks', taskId, 'comments');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TaskComment, 'id'>) }))
        .sort((a, b) => (timestampToMillis(a.createdAt) || Infinity) - (timestampToMillis(b.createdAt) || Infinity));
      onData(list);
    },
    () => onData([])
  );
}

export function subscribeAttachments(
  teamId: string,
  taskId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (attachments: TaskAttachment[]) => void
): Unsubscribe {
  if (!teamId || !taskId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'tasks', taskId, 'attachments');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<TaskAttachment, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    () => onData([])
  );
}

export async function fetchAttachmentsForTask(
  teamId: string,
  taskId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string
): Promise<TaskAttachment[]> {
  if (!teamId || !taskId || !uid || !workspaceAdminUid) return [];
  const colRef = collection(db, 'teams', teamId, 'tasks', taskId, 'attachments');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('assigneeUids', 'array-contains', uid));
  const snap = await getDocs(q);
  return snap.docs
    .map((d) => ({ id: d.id, ...(d.data() as Omit<TaskAttachment, 'id'>) }))
    .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
}

export function subscribeDailyUpdates(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (updates: DailyUpdate[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'daily_updates');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUid', '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<DailyUpdate, 'id'>) }))
        .sort((a, b) => b.date.localeCompare(a.date));
      onData(list);
    },
    () => onData([])
  );
}

export function subscribeDailyUpdateRevisions(
  teamId: string,
  updateId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (revisions: DailyUpdateRevision[]) => void
): Unsubscribe {
  if (!teamId || !updateId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'daily_updates', updateId, 'revisions');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUid', '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<DailyUpdateRevision, 'id'>) }))
        .sort((a, b) => b.revisionNumber - a.revisionNumber);
      onData(list);
    },
    () => onData([])
  );
}

export function subscribeApprovalHistory(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (items: ApprovalHistory[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'approval_history');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUid', '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<ApprovalHistory, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    () => onData([])
  );
}

export function subscribePointTransactions(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (items: PointTransaction[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'point_transactions');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUids', 'array-contains', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<PointTransaction, 'id'>) }))
        .sort((a, b) => b.awardedAtMillis - a.awardedAtMillis);
      onData(list);
    },
    () => onData([])
  );
}

export function subscribePointAdjustments(
  teamId: string,
  workspaceAdminUid: string,
  isPrivileged: boolean,
  uid: string,
  onData: (items: PointAdjustment[]) => void
): Unsubscribe {
  if (!teamId || !uid || !workspaceAdminUid) {
    onData([]);
    return () => {};
  }
  const colRef = collection(db, 'teams', teamId, 'point_adjustments');
  const q = isPrivileged
    ? query(colRef, where('adminUid', '==', workspaceAdminUid))
    : query(colRef, where('memberUid', '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<PointAdjustment, 'id'>) }))
        .sort((a, b) => timestampToMillis(b.createdAt) - timestampToMillis(a.createdAt));
      onData(list);
    },
    () => onData([])
  );
}

// --- Task Mutations ---

export async function createTask(params: {
  team: Team;
  title: string;
  description?: string;
  instructions?: string;
  category: string;
  tags: string[];
  priority: TaskPriority;
  assignees: TeamMember[];
  startDate: string;
  startTime?: string;
  dueDate: string;
  dueTime: string;
  estimatedHours: number;
  maxPointsOverride?: number | null;
  createdByName: string;
  pendingImageFiles?: File[];
  pendingReferenceFiles?: File[];
}): Promise<string> {
  const uid = requireUserId();
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can create tasks.');
  }
  const cleanTitle = params.title.trim();
  if (cleanTitle.length < 2 || cleanTitle.length > 120) {
    throw new Error('Task title must be 2 to 120 characters.');
  }

  const selectedAssignees = Array.from(
    new Map(
      params.assignees
        .filter((m) => parseMemberRole(m.role) === 'MEMBER' && parseAccountStatus(m.accountStatus) === 'ACTIVE')
        .map((m) => [m.uid, m])
    ).values()
  ).slice(0, 10);

  if (selectedAssignees.length === 0) {
    throw new Error('Select at least one active team member (Owner/Admins cannot be assigned).');
  }

  await ensureMemberUidsSynced(
    params.team.id,
    selectedAssignees.map((m) => m.uid)
  );

  const taskRef = doc(collection(db, 'teams', params.team.id, 'tasks'));
  const uploadedImageUrls: string[] = [];
  if (params.pendingImageFiles && params.pendingImageFiles.length > 0) {
    for (const f of params.pendingImageFiles.slice(0, MAX_DESCRIPTION_IMAGES)) {
      const url = await uploadTaskDescriptionImage(params.team.id, taskRef.id, f);
      uploadedImageUrls.push(url);
    }
  }

  const initialAssignedAt = Date.now();
  const cleanStartTime = (params.startTime || istTimeString(initialAssignedAt)).trim().slice(0, 12) || '09:00';
  const cleanDueTime = params.dueTime.trim() || '18:00';
  const deadlineMillis =
    parseIstDateTimeToMillis(params.dueDate, cleanDueTime) ?? initialAssignedAt + 86_400_000;
  const estHours = parseEstimatedHours(params.estimatedHours, 2);
  const accessWindowStartMillis =
    parseIstDateTimeToMillis(params.startDate, cleanStartTime) ?? initialAssignedAt;
  const accessWindowExpiresAtMillis =
    estHours > 0 ? Math.round(accessWindowStartMillis + estHours * 3_600_000) : 0;
  const manualMaxPoints =
    params.maxPointsOverride !== undefined &&
    params.maxPointsOverride !== null &&
    Number.isFinite(params.maxPointsOverride) &&
    params.maxPointsOverride > 0
      ? round2(Math.min(10000, params.maxPointsOverride))
      : null;
  const initialMaxPoints = manualMaxPoints ?? calculateMaxPoints(initialAssignedAt, deadlineMillis);

  const taskPayload: Record<string, unknown> = {
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    title: cleanTitle,
    category: (params.category.trim() || 'General').slice(0, 50),
    priority: params.priority,
    manualPriority: params.priority,
    status: 'ASSIGNED',
    assigneeUids: selectedAssignees.map((m) => m.uid),
    assigneeNames: selectedAssignees.map((m) => m.displayName),
    createdByUid: uid,
    createdByName: (params.createdByName.trim() || teamRoleFor(params.team, uid)).slice(0, 80),
    startDate: params.startDate.slice(0, 20),
    startTime: cleanStartTime,
    dueDate: params.dueDate.slice(0, 20),
    dueTime: cleanDueTime.slice(0, 12),
    estimatedHours: estHours,
    loggedHours: 0,
    progressPercent: 0,
    assignedAtMillis: initialAssignedAt,
    deadlineAtMillis: deadlineMillis,
    accessWindowExpiresAtMillis,
    maxPoints: initialMaxPoints,
    archived: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  const desc = optStr(params.description, 2000);
  const instr = optStr(params.instructions, 2000);
  const cleanTags = params.tags.map((t) => t.trim()).filter(Boolean).slice(0, 10);
  if (desc) taskPayload.description = desc;
  if (instr) taskPayload.instructions = instr;
  if (uploadedImageUrls.length > 0) taskPayload.descriptionImageUrls = uploadedImageUrls;
  if (cleanTags.length > 0) taskPayload.tags = cleanTags;

  await setDoc(taskRef, taskPayload);

  let serverAssignedAt = initialAssignedAt;
  try {
    const createdSnap = await getDoc(taskRef);
    const ts = createdSnap.data()?.createdAt;
    const ms = timestampToMillis(ts);
    if (ms > 0) serverAssignedAt = ms;
  } catch {
    // fallback to initialAssignedAt
  }
  const authoritativeMaxPoints =
    manualMaxPoints ?? calculateMaxPoints(serverAssignedAt, deadlineMillis);
  if (serverAssignedAt !== initialAssignedAt || authoritativeMaxPoints !== initialMaxPoints) {
    try {
      await updateDoc(taskRef, {
        assignedAtMillis: serverAssignedAt,
        maxPoints: authoritativeMaxPoints,
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Non-fatal
    }
  }

  for (const member of selectedAssignees) {
    const assignRef = doc(db, 'teams', params.team.id, 'task_assignments', `${taskRef.id}_${member.uid}`);
    const assignPayload: Record<string, unknown> = {
      teamId: params.team.id,
      taskId: taskRef.id,
      taskTitle: cleanTitle.slice(0, 140),
      adminUid: params.team.adminUid,
      memberUid: member.uid,
      memberName: member.displayName.slice(0, 80),
      assignmentStatus: 'ASSIGNED',
      workStatus: 'NOT_STARTED',
      progressPercent: 0,
      loggedHours: 0,
      submissionStatus: 'NOT_SUBMITTED',
      submissionCount: 0,
      assignedAtMillis: serverAssignedAt,
      deadlineAtMillis: deadlineMillis,
      maxPoints: authoritativeMaxPoints,
      autoPoints: 0,
      finalPoints: 0,
      approvalStatus: 'NOT_SUBMITTED',
      proofStatus: 'NONE',
      proofCount: 0,
      seen: false,
      seenAtMillis: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    const mEmail = optStr(member.email, 160);
    if (mEmail) assignPayload.memberEmail = mEmail;
    await setDoc(assignRef, assignPayload);

    if (member.uid !== uid) {
      await createNotificationSafely({
        teamId: params.team.id,
        recipientUid: member.uid,
        adminUid: params.team.adminUid,
        type: 'TASK_ASSIGNED',
        title: 'ISSAC TTM — New Task Assigned',
        message: `${cleanTitle} in ${params.team.name} • Priority: ${params.priority} • Due ${params.dueDate} at ${cleanDueTime} IST • Max ${formatPoints(authoritativeMaxPoints)}`,
        targetType: 'TASK',
        targetId: taskRef.id,
        actorName: params.createdByName,
      });
    }
  }

  if (params.pendingReferenceFiles && params.pendingReferenceFiles.length > 0) {
    const taskCtx = {
      adminUid: params.team.adminUid,
      assigneeUids: selectedAssignees.map((m) => m.uid),
      uploaderName: params.createdByName,
    };
    for (const refFile of params.pendingReferenceFiles.slice(0, 10)) {
      await uploadTaskFileAttachment(params.team.id, taskRef.id, refFile, true, undefined, taskCtx);
    }
  }

  await logActivitySafely({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.createdByName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'TASK_CREATED',
    targetType: 'TASK',
    targetId: taskRef.id,
    targetTitle: cleanTitle,
    details: `Assigned to ${selectedAssignees.map((m) => m.displayName).join(', ')} (Due ${params.dueDate})`,
  });

  return taskRef.id;
}

export async function updateTaskByAdmin(params: {
  task: TaskItem;
  title: string;
  description?: string;
  instructions?: string;
  category: string;
  tags: string[];
  priority: TaskPriority;
  assignees: TeamMember[];
  startDate: string;
  startTime?: string;
  dueDate: string;
  dueTime: string;
  estimatedHours: number;
  maxPointsOverride?: number | null;
  actorName: string;
  team?: Team | null;
  existingDescriptionImageUrls: string[];
  pendingImageFiles?: File[];
  pendingReferenceFiles?: File[];
}): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(params.task.teamId, params.team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can edit task settings.');
  }
  const cleanTitle = params.title.trim();
  if (cleanTitle.length < 2 || cleanTitle.length > 120) {
    throw new Error('Task title must be 2 to 120 characters.');
  }

  const selected = Array.from(
    new Map(
      params.assignees
        .filter((m) => parseMemberRole(m.role) === 'MEMBER' && parseAccountStatus(m.accountStatus) === 'ACTIVE')
        .map((m) => [m.uid, m])
    ).values()
  ).slice(0, 10);

  if (selected.length === 0) {
    throw new Error('Select at least one active team member.');
  }

  await ensureMemberUidsSynced(
    params.task.teamId,
    selected.map((m) => m.uid)
  );

  const cleanExisting = Array.from(
    new Set(params.existingDescriptionImageUrls.map((u) => u.trim()).filter(Boolean))
  ).slice(0, MAX_DESCRIPTION_IMAGES);
  const remainingSlots = Math.max(0, MAX_DESCRIPTION_IMAGES - cleanExisting.length);
  const newlyUploaded: string[] = [];
  if (params.pendingImageFiles && remainingSlots > 0) {
    for (const f of params.pendingImageFiles.slice(0, remainingSlots)) {
      newlyUploaded.push(await uploadTaskDescriptionImage(params.task.teamId, params.task.id, f));
    }
  }
  const finalImages = Array.from(new Set([...cleanExisting, ...newlyUploaded])).slice(
    0,
    MAX_DESCRIPTION_IMAGES
  );

  const assignedAt = effectiveAssignedAtMillis(params.task);
  const cleanStartTime = (params.startTime || effectiveTaskStartTime(params.task)).trim().slice(0, 12) || '09:00';
  const cleanDueTime = params.dueTime.trim() || '18:00';
  const newDeadline = parseIstDateTimeToMillis(params.dueDate, cleanDueTime) ?? assignedAt + 86_400_000;
  const estHours = parseEstimatedHours(params.estimatedHours, 2);
  const accessWindowStartMillis =
    parseIstDateTimeToMillis(params.startDate, cleanStartTime) ?? assignedAt;
  const accessWindowExpiresAtMillis =
    estHours > 0 ? Math.round(accessWindowStartMillis + estHours * 3_600_000) : 0;
  const manualMaxPoints =
    params.maxPointsOverride !== undefined &&
    params.maxPointsOverride !== null &&
    Number.isFinite(params.maxPointsOverride) &&
    params.maxPointsOverride > 0
      ? round2(Math.min(10000, params.maxPointsOverride))
      : null;
  const newMaxPoints = manualMaxPoints ?? calculateMaxPoints(assignedAt, newDeadline);

  const updates: Record<string, unknown> = {
    title: cleanTitle,
    descriptionImageUrls: finalImages,
    category: (params.category.trim() || 'General').slice(0, 50),
    tags: params.tags.map((t) => t.trim()).filter(Boolean).slice(0, 10),
    priority: params.priority,
    manualPriority: params.priority,
    assigneeUids: selected.map((m) => m.uid),
    assigneeNames: selected.map((m) => m.displayName),
    startDate: params.startDate.slice(0, 20),
    startTime: cleanStartTime,
    dueDate: params.dueDate.slice(0, 20),
    dueTime: cleanDueTime.slice(0, 12),
    estimatedHours: estHours,
    assignedAtMillis: assignedAt,
    deadlineAtMillis: newDeadline,
    accessWindowExpiresAtMillis,
    maxPoints: newMaxPoints,
    updatedAt: serverTimestamp(),
  };
  const desc = optStr(params.description, 2000);
  const instr = optStr(params.instructions, 2000);
  updates.description = desc ?? deleteField();
  updates.instructions = instr ?? deleteField();

  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), updates);

  const selectedUids = new Set(selected.map((m) => m.uid));
  for (const member of selected) {
    const aRef = doc(db, 'teams', params.task.teamId, 'task_assignments', `${params.task.id}_${member.uid}`);
    const snap = await getDoc(aRef);
    if (snap.exists()) {
      const wasRemoved = snap.data().assignmentStatus === 'REMOVED';
      const firstSubMs = Number(snap.data().firstSubmittedAtMillis ?? 0);
      const aUpdates: Record<string, unknown> = {
        taskTitle: cleanTitle.slice(0, 140),
        memberName: member.displayName.slice(0, 80),
        assignmentStatus: 'ASSIGNED',
        deadlineAtMillis: newDeadline,
        maxPoints: newMaxPoints,
        updatedAt: serverTimestamp(),
      };
      if (firstSubMs > 0) {
        aUpdates.autoPoints = calculateAutoEarnedPoints(assignedAt, newDeadline, firstSubMs);
      }
      await updateDoc(aRef, aUpdates);
      if (member.uid !== uid) {
        if (wasRemoved) {
          await createNotificationSafely({
            teamId: params.task.teamId,
            recipientUid: member.uid,
            adminUid: resolvedTeam.adminUid,
            type: 'TASK_ASSIGNED',
            title: 'ISSAC TTM — New Task Assigned',
            message: `${cleanTitle} in ${resolvedTeam.name} • Priority: ${params.priority} • Due ${params.dueDate} at ${cleanDueTime} IST`,
            targetType: 'TASK',
            targetId: params.task.id,
            actorName: params.actorName,
          });
        } else {
          try {
            await createNotificationInternal({
              teamId: params.task.teamId,
              recipientUid: member.uid,
              adminUid: resolvedTeam.adminUid,
              type: 'TASK_UPDATED',
              title: `Task Updated: ${cleanTitle}`,
              message: `Priority: ${params.priority} • Due ${params.dueDate} at ${cleanDueTime}`,
              targetType: 'TASK',
              targetId: params.task.id,
              actorName: params.actorName,
            });
          } catch {
            await createNotificationSafely({
              teamId: params.task.teamId,
              recipientUid: member.uid,
              adminUid: resolvedTeam.adminUid,
              type: 'FEEDBACK_ADDED',
              title: `Task Updated: ${cleanTitle}`,
              message: `Priority: ${params.priority} • Due ${params.dueDate} at ${cleanDueTime}`,
              targetType: 'TASK',
              targetId: params.task.id,
              actorName: params.actorName,
            });
          }
        }
      }
    } else {
      const assignPayload: Record<string, unknown> = {
        teamId: params.task.teamId,
        taskId: params.task.id,
        taskTitle: cleanTitle.slice(0, 140),
        adminUid: resolvedTeam.adminUid,
        memberUid: member.uid,
        memberName: member.displayName.slice(0, 80),
        assignmentStatus: 'ASSIGNED',
        workStatus: 'NOT_STARTED',
        progressPercent: 0,
        loggedHours: 0,
        submissionStatus: 'NOT_SUBMITTED',
        submissionCount: 0,
        assignedAtMillis: assignedAt,
        deadlineAtMillis: newDeadline,
        maxPoints: newMaxPoints,
        autoPoints: 0,
        finalPoints: 0,
        approvalStatus: 'NOT_SUBMITTED',
        proofStatus: 'NONE',
        proofCount: 0,
        seen: false,
        seenAtMillis: 0,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      const mEmail = optStr(member.email, 160);
      if (mEmail) assignPayload.memberEmail = mEmail;
      await setDoc(aRef, assignPayload);
      if (member.uid !== uid) {
        await createNotificationSafely({
          teamId: params.task.teamId,
          recipientUid: member.uid,
          adminUid: resolvedTeam.adminUid,
          type: 'TASK_ASSIGNED',
          title: 'ISSAC TTM — New Task Assigned',
          message: `${cleanTitle} in ${resolvedTeam.name} • Priority: ${params.priority} • Due ${params.dueDate} at ${cleanDueTime} IST`,
          targetType: 'TASK',
          targetId: params.task.id,
          actorName: params.actorName,
        });
      }
    }
  }

  for (const prevUid of params.task.assigneeUids) {
    if (!selectedUids.has(prevUid)) {
      const aRef = doc(db, 'teams', params.task.teamId, 'task_assignments', `${params.task.id}_${prevUid}`);
      const snap = await getDoc(aRef);
      if (snap.exists() && snap.data().approvalStatus !== 'APPROVED') {
        await updateDoc(aRef, {
          assignmentStatus: 'REMOVED',
          updatedAt: serverTimestamp(),
        });
      }
    }
  }

  if (params.pendingReferenceFiles && params.pendingReferenceFiles.length > 0) {
    const taskCtx = {
      adminUid: resolvedTeam.adminUid,
      assigneeUids: selected.map((m) => m.uid),
      uploaderName: params.actorName,
    };
    for (const refFile of params.pendingReferenceFiles.slice(0, 10)) {
      await uploadTaskFileAttachment(
        params.task.teamId,
        params.task.id,
        refFile,
        true,
        undefined,
        taskCtx
      );
    }
  }

  await logActivitySafely({
    teamId: params.task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'TASK_UPDATED',
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: cleanTitle,
    details: `Updated task details, deadline (${params.dueDate}), or assignees`,
  });
}

export async function updateTaskImages(params: {
  task: TaskItem;
  newImageFiles: File[];
  actorName: string;
  team?: Team | null;
}): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(params.task.teamId, params.team);
  const taskSt = parseTaskStatus(params.task.status);
  const allowed =
    isTeamPrivileged(resolvedTeam, uid) ||
    (params.task.assigneeUids.includes(uid) && taskSt !== 'APPROVED' && taskSt !== 'CANCELLED');
  if (!allowed) throw new Error('Not authorized to attach photos to this task.');

  const remaining = MAX_DESCRIPTION_IMAGES - params.task.descriptionImageUrls.length;
  if (remaining <= 0) throw new Error(`Maximum ${MAX_DESCRIPTION_IMAGES} photos allowed per task.`);

  const uploaded: string[] = [];
  for (const f of params.newImageFiles.slice(0, remaining)) {
    uploaded.push(await uploadTaskDescriptionImage(params.task.teamId, params.task.id, f));
  }
  const updatedUrls = Array.from(new Set([...params.task.descriptionImageUrls, ...uploaded])).slice(
    0,
    MAX_DESCRIPTION_IMAGES
  );
  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), {
    descriptionImageUrls: updatedUrls,
    updatedAt: serverTimestamp(),
  });

  await logActivityInternal({
    teamId: params.task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'TASK_IMAGE_ATTACHED',
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: params.task.title,
    details: `Attached description photo (${updatedUrls.length} total)`,
  });
}

export async function removeDescriptionImage(params: {
  task: TaskItem;
  imageUrl: string;
  actorName: string;
  team?: Team | null;
}): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(params.task.teamId, params.team);
  const remaining = params.task.descriptionImageUrls.filter((u) => u !== params.imageUrl);
  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), {
    descriptionImageUrls: remaining,
    updatedAt: serverTimestamp(),
  });
  await deleteImageByUrlBestEffort(params.imageUrl);
  await logActivityInternal({
    teamId: params.task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'TASK_IMAGE_REMOVED',
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: params.task.title,
    details: `Removed description image (${remaining.length} remaining)`,
  });
}

export async function markTaskSeen(task: TaskItem): Promise<void> {
  const uid = requireUserId();
  if (!task.assigneeUids.includes(uid)) return;
  const assignRef = doc(db, 'teams', task.teamId, 'task_assignments', `${task.id}_${uid}`);
  const assignSnap = await getDoc(assignRef);
  const nowMillis = Date.now();
  const existingData = assignSnap.exists() ? (assignSnap.data() as TaskAssignment) : null;
  if (isTaskAccessWindowLockedForMember(task, existingData, false, nowMillis)) {
    return;
  }
  if (assignSnap.exists()) {
    const data = assignSnap.data();
    const alreadySeen = Boolean(data.seen);
    if (
      !alreadySeen &&
      Number(data.seenAtMillis ?? 0) <= 0 &&
      data.assignmentStatus !== 'REMOVED'
    ) {
      await updateDoc(assignRef, {
        seen: true,
        seenAt: serverTimestamp(),
        seenAtMillis: nowMillis,
        updatedAt: serverTimestamp(),
      });
    }
  } else {
    await setDoc(assignRef, {
      teamId: task.teamId,
      taskId: task.id,
      taskTitle: task.title.slice(0, 140),
      adminUid: task.adminUid,
      memberUid: uid,
      memberName: auth.currentUser?.displayName?.slice(0, 80) || 'Member',
      assignmentStatus: 'ASSIGNED',
      workStatus: 'NOT_STARTED',
      progressPercent: task.progressPercent || 0,
      loggedHours: task.loggedHours || 0,
      submissionStatus: 'NOT_SUBMITTED',
      submissionCount: 0,
      assignedAtMillis: task.assignedAtMillis || Date.now(),
      deadlineAtMillis: task.deadlineAtMillis || Date.now() + 86400000,
      maxPoints: task.maxPoints || 0,
      autoPoints: 0,
      finalPoints: 0,
      approvalStatus: 'NOT_SUBMITTED',
      proofStatus: 'NONE',
      proofCount: 0,
      seen: true,
      seenAt: serverTimestamp(),
      seenAtMillis: nowMillis,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}

export async function memberUpdateTaskStatus(params: {
  task: TaskItem;
  newStatus: TaskStatus;
  progressPercent: number;
  loggedHours: number;
  blockerReason?: string;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId();
  if (params.newStatus !== 'IN_PROGRESS' && params.newStatus !== 'BLOCKED') {
    throw new Error('Members can only set In Progress or Blocked here.');
  }
  const cleanBlocker = optStr(params.blockerReason, 500);
  if (params.newStatus === 'BLOCKED' && !cleanBlocker) {
    throw new Error('Please provide a blocker reason.');
  }

  const prog = Math.max(0, Math.min(100, Math.round(params.progressPercent)));
  const hrs = Math.max(0, Math.min(1000, params.loggedHours));

  const assignRef = doc(db, 'teams', params.task.teamId, 'task_assignments', `${params.task.id}_${uid}`);
  const assignSnap = await getDoc(assignRef);
  const existingData = assignSnap.exists() ? (assignSnap.data() as TaskAssignment) : null;
  if (isTaskAccessWindowLockedForMember(params.task, existingData, false, Date.now())) {
    throw new Error('Access Window Expired: The allowed start + estimated hours window closed before you opened this task.');
  }
  if (assignSnap.exists() && assignSnap.data().approvalStatus !== 'APPROVED') {
    const aUpdates: Record<string, unknown> = {
      workStatus: params.newStatus === 'BLOCKED' ? 'BLOCKED' : 'IN_PROGRESS',
      progressPercent: prog,
      loggedHours: hrs,
      updatedAt: serverTimestamp(),
    };
    if (cleanBlocker) aUpdates.blockerReason = cleanBlocker;
    await updateDoc(assignRef, aUpdates);
  }

  const taskUpdates: Record<string, unknown> = {
    status: params.newStatus,
    progressPercent: prog,
    loggedHours: hrs,
    updatedAt: serverTimestamp(),
  };
  if (cleanBlocker) taskUpdates.blockerReason = cleanBlocker;
  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), taskUpdates);

  if (params.newStatus === 'BLOCKED') {
    let adminRecipients = params.task.adminUid !== uid ? [params.task.adminUid] : [];
    try {
      const resolved = await resolveTeam(params.task.teamId);
      adminRecipients = effectiveAdminUids(resolved).filter((aUid) => aUid !== uid);
    } catch {
      // Fallback to primary task adminUid
    }
    for (const adminRecipientUid of adminRecipients) {
      try {
        await createNotificationInternal({
          teamId: params.task.teamId,
          recipientUid: adminRecipientUid,
          adminUid: params.task.adminUid,
          type: 'TASK_UPDATED',
          title: `Task Blocked: ${params.task.title}`,
          message: cleanBlocker?.slice(0, 200) || `Blocker reported by ${params.actorName}`,
          targetType: 'TASK',
          targetId: params.task.id,
          actorName: params.actorName,
        });
      } catch {
        // Non-fatal across co-admins
      }
    }
  }

  await logActivitySafely({
    teamId: params.task.teamId,
    adminUid: params.task.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: 'MEMBER',
    action: params.newStatus === 'BLOCKED' ? 'TASK_BLOCKED' : 'TASK_PROGRESS_UPDATED',
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: params.task.title,
    details: `Status -> ${params.newStatus}, Progress ${prog}%`,
  });
}

export async function archiveTask(
  task: TaskItem,
  archived: boolean,
  actorName: string,
  team?: Team | null
): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(task.teamId, team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can archive tasks.');
  }
  await updateDoc(doc(db, 'teams', task.teamId, 'tasks', task.id), {
    archived,
    updatedAt: serverTimestamp(),
  });
  await logActivitySafely({
    teamId: task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: archived ? 'TASK_ARCHIVED' : 'TASK_UNARCHIVED',
    targetType: 'TASK',
    targetId: task.id,
    targetTitle: task.title,
    details: archived ? 'Archived task' : 'Restored archived task',
  });
}

export async function cancelTask(
  task: TaskItem,
  reason: string,
  actorName: string,
  team?: Team | null
): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(task.teamId, team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can cancel tasks.');
  }
  const cleanReason = reason.trim();
  if (!cleanReason) throw new Error('Please enter a cancellation reason.');
  await updateDoc(doc(db, 'teams', task.teamId, 'tasks', task.id), {
    status: 'CANCELLED',
    cancellationReason: cleanReason.slice(0, 500),
    updatedAt: serverTimestamp(),
  });
  for (const assigneeUid of (task.assigneeUids || []).filter((id) => id && id !== uid)) {
    try {
      await createNotificationInternal({
        teamId: task.teamId,
        recipientUid: assigneeUid,
        adminUid: resolvedTeam.adminUid,
        type: 'TASK_CANCELLED',
        title: `Task Cancelled: ${task.title}`,
        message: `Reason: ${cleanReason.slice(0, 140)}`,
        targetType: 'TASK',
        targetId: task.id,
        actorName,
      });
    } catch {
      // Best-effort
    }
  }
  await logActivitySafely({
    teamId: task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'TASK_CANCELLED',
    targetType: 'TASK',
    targetId: task.id,
    targetTitle: task.title,
    details: `Cancelled: ${cleanReason.slice(0, 200)}`,
  });
}

export async function deleteTask(
  task: TaskItem,
  actorName: string,
  team?: Team | null
): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(task.teamId, team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can delete tasks.');
  }
  await deleteDoc(doc(db, 'teams', task.teamId, 'tasks', task.id));
  await logActivitySafely({
    teamId: task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'TASK_DELETED',
    targetType: 'TASK',
    targetId: task.id,
    targetTitle: task.title,
    details: `Deleted task ${task.title}`,
  });
}

export async function submitTaskWork(params: {
  task: TaskItem;
  memberName: string;
  revisionNumber: number;
  workCompleted: string;
  progressPercent: number;
  explanation?: string;
  challenges?: string;
  blockers?: string;
  nextAction?: string;
  hoursSpent: number;
  proofFiles?: File[];
}): Promise<string> {
  const uid = requireUserId();
  const cleanWork = params.workCompleted.trim();
  if (!cleanWork || cleanWork.length > 2000) {
    throw new Error('Work completed summary is required.');
  }
  const filesToUpload = (params.proofFiles || []).slice(0, 10);
  filesToUpload.forEach((f) => validateTaskOrWorkspaceFile(f));

  const initialSubMillis = Date.now();
  const assignedAt = effectiveAssignedAtMillis(params.task);
  const deadlineAt = effectiveDeadlineAtMillis(params.task);

  const assignRef = doc(db, 'teams', params.task.teamId, 'task_assignments', `${params.task.id}_${uid}`);
  const assignSnap = await getDoc(assignRef);
  const existingData = assignSnap.exists() ? (assignSnap.data() as TaskAssignment) : null;
  if (isTaskAccessWindowLockedForMember(params.task, existingData, false, initialSubMillis)) {
    throw new Error('Access Window Expired: The allowed start + estimated hours window closed before you opened or started this task.');
  }
  const existingFirstSub = assignSnap.exists() ? Number(assignSnap.data().firstSubmittedAtMillis ?? 0) : 0;

  const tentativeFirstSub = existingFirstSub > 0 ? existingFirstSub : initialSubMillis;
  const tentativeAutoPts = calculateAutoEarnedPoints(assignedAt, deadlineAt, tentativeFirstSub);
  const prog = Math.max(0, Math.min(100, Math.round(params.progressPercent)));
  const hrs = Math.max(0, Math.min(500, params.hoursSpent));
  const rev = Math.max(1, Math.min(1000, Math.round(params.revisionNumber)));

  const subRef = doc(collection(db, 'teams', params.task.teamId, 'tasks', params.task.id, 'submissions'));
  const subPayload: Record<string, unknown> = {
    teamId: params.task.teamId,
    taskId: params.task.id,
    adminUid: params.task.adminUid,
    memberUid: uid,
    memberName: (params.memberName.trim() || 'Member').slice(0, 80),
    assigneeUids: params.task.assigneeUids.slice(0, 10),
    revisionNumber: rev,
    workCompleted: cleanWork,
    progressPercent: prog,
    hoursSpent: hrs,
    submittedAtMillis: initialSubMillis,
    autoCalculatedPoints: tentativeAutoPts,
    reviewStatus: 'PENDING',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  const exp = optStr(params.explanation, 2000);
  const ch = optStr(params.challenges, 1000);
  const bl = optStr(params.blockers, 1000);
  const na = optStr(params.nextAction, 1000);
  if (exp) subPayload.explanation = exp;
  if (ch) subPayload.challenges = ch;
  if (bl) subPayload.blockers = bl;
  if (na) subPayload.nextAction = na;

  await setDoc(subRef, subPayload);

  let serverSubMillis = initialSubMillis;
  try {
    const subSnap = await getDoc(subRef);
    const ms = timestampToMillis(subSnap.data()?.createdAt);
    if (ms > 0) serverSubMillis = ms;
  } catch {
    // fallback
  }

  const firstSubMillis = existingFirstSub > 0 ? existingFirstSub : serverSubMillis;
  const autoPoints = calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubMillis);

  const uploadedProofsCount = filesToUpload.length;
  if (uploadedProofsCount > 0) {
    const taskCtx = {
      adminUid: params.task.adminUid,
      assigneeUids: params.task.assigneeUids,
      uploaderName: params.memberName,
    };
    for (const pf of filesToUpload) {
      await uploadTaskFileAttachment(
        params.task.teamId,
        params.task.id,
        pf,
        false,
        subRef.id,
        taskCtx
      );
    }
  }

  if (assignSnap.exists() && assignSnap.data().approvalStatus !== 'APPROVED') {
    const prevCount = Number(assignSnap.data().submissionCount ?? 0);
    const prevHours = Number(assignSnap.data().loggedHours ?? 0);
    const prevProofs = Number(assignSnap.data().proofCount ?? 0);
    const nextProofs = prevProofs + uploadedProofsCount;
    const assignUpdates: Record<string, unknown> = {
      workStatus: 'SUBMITTED',
      progressPercent: prog,
      loggedHours: Math.max(0, Math.min(1000, prevHours + hrs)),
      submissionStatus: prevCount >= 1 ? 'RESUBMITTED' : 'SUBMITTED',
      submissionCount: Math.max(1, Math.min(1000, prevCount + 1)),
      latestSubmissionId: subRef.id,
      latestSubmissionSummary: cleanWork.slice(0, 1000),
      lastSubmittedAt: serverTimestamp(),
      lastSubmittedAtMillis: serverSubMillis,
      timeTakenMillis: Math.max(0, firstSubMillis - assignedAt),
      autoPoints,
      approvalStatus: 'PENDING',
      updatedAt: serverTimestamp(),
    };
    if (uploadedProofsCount > 0) {
      assignUpdates.proofStatus = 'UPLOADED';
      assignUpdates.proofCount = Math.min(500, nextProofs);
    }
    if (existingFirstSub <= 0) {
      assignUpdates.firstSubmittedAt = serverTimestamp();
      assignUpdates.firstSubmittedAtMillis = firstSubMillis;
    }
    await updateDoc(assignRef, assignUpdates);
  }

  const totalHours = Math.max(0, Math.min(1000, (params.task.loggedHours || 0) + hrs));
  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), {
    status: 'SUBMITTED',
    progressPercent: prog,
    loggedHours: totalHours,
    latestSubmissionSummary: cleanWork.slice(0, 1000),
    updatedAt: serverTimestamp(),
  });

  let adminRecipients = params.task.adminUid !== uid ? [params.task.adminUid] : [];
  try {
    const resolved = await resolveTeam(params.task.teamId);
    adminRecipients = effectiveAdminUids(resolved).filter((aUid) => aUid !== uid);
  } catch {
    // Fallback to primary task adminUid
  }
  for (const adminRecipientUid of adminRecipients) {
    try {
      await createNotificationInternal({
        teamId: params.task.teamId,
        recipientUid: adminRecipientUid,
        adminUid: params.task.adminUid,
        type: 'SUBMISSION_RECEIVED',
        title: `Submission Ready: ${params.task.title}`,
        message: `${params.memberName} submitted Rev #${rev} (${prog}%)`,
        targetType: 'TASK',
        targetId: params.task.id,
        actorName: params.memberName,
      });
    } catch {
      // Non-fatal across co-admins
    }
  }

  await logActivitySafely({
    teamId: params.task.teamId,
    adminUid: params.task.adminUid,
    actorUid: uid,
    actorName: params.memberName,
    actorRole: 'MEMBER',
    action: 'SUBMISSION_CREATED',
    targetType: 'SUBMISSION',
    targetId: subRef.id,
    targetTitle: params.task.title,
    details: `Submitted revision #${rev} (${prog}%, ${hrs}h)`,
  });

  return subRef.id;
}

async function computeMemberCurrentPointsInternal(
  teamId: string,
  adminUid: string,
  memberUid: string
): Promise<number> {
  const [txSnap, adjSnap] = await Promise.all([
    getDocs(query(collection(db, 'teams', teamId, 'point_transactions'), where('adminUid', '==', adminUid))),
    getDocs(query(collection(db, 'teams', teamId, 'point_adjustments'), where('adminUid', '==', adminUid))),
  ]);
  const txTotal = txSnap.docs
    .filter((d) => d.data().memberUid === memberUid)
    .reduce((acc, d) => acc + Number(d.data().finalPoints ?? 0), 0);
  const manualDeltaTotal = adjSnap.docs
    .filter((d) => {
      const data = d.data();
      return (
        data.memberUid === memberUid &&
        (data.adjustmentType === 'LEADERBOARD_MANUAL' || data.taskId === 'LEADERBOARD_MANUAL')
      );
    })
    .reduce((acc, d) => {
      const data = d.data();
      const delta =
        typeof data.deltaPoints === 'number' && Number.isFinite(data.deltaPoints)
          ? data.deltaPoints
          : Number(data.adjustedPoints ?? 0) - Number(data.previousPoints ?? 0);
      return acc + delta;
    }, 0);
  return round2(Math.max(0, txTotal + manualDeltaTotal));
}

async function recomputeMemberTotalPointsInternal(
  teamId: string,
  adminUid: string,
  memberUid: string
): Promise<void> {
  const total = await computeMemberCurrentPointsInternal(teamId, adminUid, memberUid);
  const mRef = doc(db, 'teams', teamId, 'members', memberUid);
  const mSnap = await getDoc(mRef);
  if (mSnap.exists()) {
    await updateDoc(mRef, {
      totalFinalizedPoints: total,
      updatedAt: serverTimestamp(),
    });
  }
}

export async function reviewSubmission(params: {
  task: TaskItem;
  submission: TaskSubmission;
  decision: SubmissionReviewStatus;
  feedback: string;
  reviewerName: string;
  manualAdjustedPoints?: number | null;
  adjustmentReason?: string;
  team?: Team | null;
}): Promise<void> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(params.task.teamId, params.team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can approve or reject submissions.');
  }
  const cleanFeedback = params.feedback.trim();
  if (
    (params.decision === 'REJECTED' || params.decision === 'CHANGES_REQUESTED') &&
    !cleanFeedback
  ) {
    throw new Error('Rejection or revision request must include feedback.');
  }
  if (params.manualAdjustedPoints !== undefined && params.manualAdjustedPoints !== null) {
    if (params.manualAdjustedPoints < 0) throw new Error('Adjusted points cannot be negative.');
    if (!params.adjustmentReason?.trim()) {
      throw new Error('Provide a reason for manual points adjustment.');
    }
  }
  const effectiveFeedback = (cleanFeedback || `Approved by ${params.reviewerName}`).slice(0, 1000);

  const assignedAt = effectiveAssignedAtMillis(params.task);
  const deadlineAt = effectiveDeadlineAtMillis(params.task);
  const maxPoints = effectiveMaxPoints(params.task);
  const assignRef = doc(
    db,
    'teams',
    params.task.teamId,
    'task_assignments',
    `${params.task.id}_${params.submission.memberUid}`
  );
  const assignSnap = await getDoc(assignRef);
  const existingFirstSub = assignSnap.exists() ? Number(assignSnap.data().firstSubmittedAtMillis ?? 0) : 0;
  const fallbackSubTime =
    params.submission.submittedAtMillis > 0
      ? params.submission.submittedAtMillis
      : timestampToMillis(params.submission.createdAt) || Date.now();
  const firstSubMillis = existingFirstSub > 0 ? existingFirstSub : fallbackSubTime;
  const autoPoints = calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubMillis);
  const nowMillis = Date.now();

  const existingObtained =
    params.submission.obtainedMarks ??
    (assignSnap.exists() ? (assignSnap.data().obtainedMarks as number | null | undefined) : null);

  const hasManual = params.manualAdjustedPoints !== undefined && params.manualAdjustedPoints !== null;
  const finalPoints =
    params.decision === 'APPROVED'
      ? hasManual
        ? round2(Math.max(0, params.manualAdjustedPoints!))
        : existingObtained !== undefined && existingObtained !== null && Number.isFinite(existingObtained)
          ? round2(Math.max(0, existingObtained))
          : autoPoints
      : 0;

  const subUpdates: Record<string, unknown> = {
    autoCalculatedPoints: autoPoints,
    reviewStatus: params.decision,
    reviewFeedback: effectiveFeedback,
    reviewedByUid: uid,
    reviewedByName: params.reviewerName.trim().slice(0, 80) || 'Admin',
    reviewedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (params.decision === 'APPROVED') {
    subUpdates.obtainedMarks = finalPoints;
  }

  await updateDoc(
    doc(db, 'teams', params.task.teamId, 'tasks', params.task.id, 'submissions', params.submission.id),
    subUpdates
  );

  const workStatusForDecision =
    params.decision === 'APPROVED'
      ? 'APPROVED'
      : params.decision === 'REJECTED'
        ? 'REJECTED'
        : params.decision === 'CHANGES_REQUESTED'
          ? 'IN_PROGRESS'
          : 'SUBMITTED';

  if (assignSnap.exists()) {
    const aUpdates: Record<string, unknown> = {
      workStatus: workStatusForDecision,
      autoPoints,
      finalPoints,
      approvalStatus: params.decision,
      latestFeedback: effectiveFeedback,
      reviewedByUid: uid,
      reviewedByName: params.reviewerName.trim().slice(0, 80) || 'Admin',
      reviewedAtMillis: nowMillis,
      updatedAt: serverTimestamp(),
    };
    if (params.decision === 'APPROVED') {
      aUpdates.progressPercent = 100;
      aUpdates.obtainedMarks = finalPoints;
      if (hasManual) {
        aUpdates.manualAdjustedPoints = finalPoints;
        aUpdates.adjustmentReason = params.adjustmentReason!.trim().slice(0, 500);
        aUpdates.adjustedByUid = uid;
        aUpdates.adjustedByName = params.reviewerName.trim().slice(0, 80) || 'Admin';
        aUpdates.adjustedAtMillis = nowMillis;
      }
    }
    await updateDoc(assignRef, aUpdates);
  } else {
    const newAssign: Record<string, unknown> = {
      teamId: params.task.teamId,
      taskId: params.task.id,
      taskTitle: params.task.title.slice(0, 140),
      adminUid: resolvedTeam.adminUid,
      memberUid: params.submission.memberUid,
      memberName: params.submission.memberName.slice(0, 80),
      assignmentStatus: 'ASSIGNED',
      workStatus: workStatusForDecision,
      progressPercent: params.decision === 'APPROVED' ? 100 : params.submission.progressPercent,
      loggedHours: params.submission.hoursSpent,
      submissionStatus: params.submission.revisionNumber > 1 ? 'RESUBMITTED' : 'SUBMITTED',
      submissionCount: params.submission.revisionNumber,
      latestSubmissionId: params.submission.id,
      latestSubmissionSummary: params.submission.workCompleted.slice(0, 1000),
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      firstSubmittedAtMillis: firstSubMillis,
      lastSubmittedAtMillis: fallbackSubTime,
      timeTakenMillis: Math.max(0, firstSubMillis - assignedAt),
      maxPoints,
      autoPoints,
      finalPoints,
      approvalStatus: params.decision,
      proofStatus: 'NONE',
      proofCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (params.decision === 'APPROVED' && hasManual) {
      newAssign.manualAdjustedPoints = finalPoints;
    }
    await setDoc(assignRef, newAssign);
  }

  if (params.decision === 'APPROVED') {
    const teamMemberUids = Array.from(
      new Set([...resolvedTeam.memberUids, uid, params.submission.memberUid])
    ).slice(0, 250);

    const txRef = doc(
      db,
      'teams',
      params.task.teamId,
      'point_transactions',
      `${params.task.id}_${params.submission.memberUid}`
    );
    const existingTx = await getDoc(txRef);
    if (existingTx.exists()) {
      const txUpdates: Record<string, unknown> = {
        taskTitle: params.task.title.slice(0, 140),
        memberName: params.submission.memberName.slice(0, 80),
        memberUids: teamMemberUids,
        autoPoints,
        finalPoints,
        updatedAt: serverTimestamp(),
      };
      if (hasManual) {
        txUpdates.manualAdjustedPoints = finalPoints;
        txUpdates.adjustmentReason = params.adjustmentReason!.trim().slice(0, 500);
        txUpdates.adjustedByUid = uid;
        txUpdates.adjustedByName = params.reviewerName.trim().slice(0, 80) || 'Admin';
      }
      await updateDoc(txRef, txUpdates);
    } else {
      const txPayload: Record<string, unknown> = {
        teamId: params.task.teamId,
        taskId: params.task.id,
        taskTitle: params.task.title.slice(0, 140),
        adminUid: resolvedTeam.adminUid,
        memberUid: params.submission.memberUid,
        memberName: params.submission.memberName.slice(0, 80),
        memberUids: teamMemberUids,
        autoPoints,
        finalPoints,
        assignedAtMillis: assignedAt,
        deadlineAtMillis: deadlineAt,
        firstSubmittedAtMillis: firstSubMillis,
        awardedAtMillis: nowMillis,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (hasManual) {
        txPayload.manualAdjustedPoints = finalPoints;
        txPayload.adjustmentReason = params.adjustmentReason!.trim().slice(0, 500);
        txPayload.adjustedByUid = uid;
        txPayload.adjustedByName = params.reviewerName.trim().slice(0, 80) || 'Admin';
      }
      await setDoc(txRef, txPayload);
    }

    if (hasManual) {
      await setDoc(doc(collection(db, 'teams', params.task.teamId, 'point_adjustments')), {
        teamId: params.task.teamId,
        taskId: params.task.id,
        taskTitle: params.task.title.slice(0, 140),
        memberUid: params.submission.memberUid,
        memberName: params.submission.memberName.slice(0, 80),
        adminUid: resolvedTeam.adminUid,
        previousPoints: autoPoints,
        originalAutoPoints: autoPoints,
        adjustedPoints: finalPoints,
        finalPoints,
        reason: params.adjustmentReason!.trim().slice(0, 500),
        adjustedByUid: uid,
        adjustedByName: params.reviewerName.trim().slice(0, 80) || 'Admin',
        createdAt: serverTimestamp(),
      });
    }

    await recomputeMemberTotalPointsInternal(
      params.task.teamId,
      resolvedTeam.adminUid,
      params.submission.memberUid
    );
  }

  // Recompute task overall status across active assignees
  const allAssignSnap = await getDocs(
    query(
      collection(db, 'teams', params.task.teamId, 'task_assignments'),
      where('adminUid', '==', resolvedTeam.adminUid)
    )
  );
  const taskAssignDocs = allAssignSnap.docs.filter(
    (d) => d.data().taskId === params.task.id && d.data().assignmentStatus !== 'REMOVED'
  );

  let nextTaskStatus: TaskStatus = 'IN_PROGRESS';
  if (taskAssignDocs.length > 1) {
    const statuses = taskAssignDocs.map((d) => String(d.data().approvalStatus || 'NOT_SUBMITTED'));
    if (statuses.every((s) => s === 'APPROVED')) nextTaskStatus = 'APPROVED';
    else if (statuses.some((s) => s === 'PENDING')) nextTaskStatus = 'SUBMITTED';
    else if (params.decision === 'APPROVED') nextTaskStatus = 'IN_PROGRESS';
    else if (params.decision === 'REJECTED' || params.decision === 'CHANGES_REQUESTED') nextTaskStatus = 'REJECTED';
  } else {
    if (params.decision === 'APPROVED') nextTaskStatus = 'APPROVED';
    else if (params.decision === 'REJECTED' || params.decision === 'CHANGES_REQUESTED') nextTaskStatus = 'REJECTED';
    else nextTaskStatus = 'SUBMITTED';
  }

  const taskUpdates: Record<string, unknown> = {
    status: nextTaskStatus,
    latestFeedback: effectiveFeedback,
    updatedAt: serverTimestamp(),
  };
  if (nextTaskStatus === 'APPROVED') {
    taskUpdates.progressPercent = 100;
    taskUpdates.approvedAt = serverTimestamp();
    taskUpdates.approvedByUid = uid;
    taskUpdates.approvedByName = params.reviewerName.trim().slice(0, 80) || 'Admin';
  }
  await updateDoc(doc(db, 'teams', params.task.teamId, 'tasks', params.task.id), taskUpdates);

  await setDoc(doc(collection(db, 'teams', params.task.teamId, 'approval_history')), {
    teamId: params.task.teamId,
    taskId: params.task.id,
    taskTitle: params.task.title.slice(0, 120),
    submissionId: params.submission.id,
    memberUid: params.submission.memberUid,
    memberName: params.submission.memberName.slice(0, 80),
    adminUid: resolvedTeam.adminUid,
    reviewerUid: uid,
    reviewerName: params.reviewerName.trim().slice(0, 80) || 'Admin',
    decision: params.decision,
    feedback: effectiveFeedback,
    createdAt: serverTimestamp(),
  });

  const ptsMsg = params.decision === 'APPROVED' ? ` • +${formatPoints(finalPoints)}` : '';
  await createNotificationSafely({
    teamId: params.task.teamId,
    recipientUid: params.submission.memberUid,
    adminUid: resolvedTeam.adminUid,
    type:
      params.decision === 'APPROVED'
        ? 'SUBMISSION_APPROVED'
        : params.decision === 'REJECTED'
          ? 'SUBMISSION_REJECTED'
          : 'FEEDBACK_ADDED',
    title: `${params.decision}: ${params.task.title}${ptsMsg}`,
    message: effectiveFeedback.slice(0, 240),
    targetType: 'TASK',
    targetId: params.task.id,
    actorName: params.reviewerName,
  });

  await logActivitySafely({
    teamId: params.task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName: params.reviewerName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: `SUBMISSION_${params.decision}`,
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: params.task.title,
    details: `${params.decision} Rev #${params.submission.revisionNumber}${ptsMsg}: ${effectiveFeedback.slice(0, 150)}`,
  });
}

export async function saveSubmissionObtainedMarks(params: {
  team?: Team | null;
  task: TaskItem;
  submission: TaskSubmission;
  obtainedMarks: number;
  actorName: string;
}): Promise<number> {
  const uid = requireUserId();
  const resolvedTeam = await resolveTeam(params.task.teamId, params.team);
  if (!isTeamPrivileged(resolvedTeam, uid)) {
    throw new Error('Only workspace Owner or Admin can assign marks.');
  }
  const maxPts = Math.max(0, effectiveMaxPoints(params.task));
  if (!Number.isFinite(params.obtainedMarks) || params.obtainedMarks < 0) {
    throw new Error('Obtained marks cannot be negative.');
  }
  if (maxPts > 0 && params.obtainedMarks > maxPts) {
    throw new Error(`Obtained marks cannot exceed total task points (${formatPoints(maxPts)}).`);
  }
  if (params.obtainedMarks > 10000) {
    throw new Error('Obtained marks must be 10,000 or less.');
  }

  const rounded = round2(params.obtainedMarks);
  const subRef = doc(
    db,
    'teams',
    params.task.teamId,
    'tasks',
    params.task.id,
    'submissions',
    params.submission.id
  );
  await updateDoc(subRef, {
    obtainedMarks: rounded,
    updatedAt: serverTimestamp(),
  });

  const assignRef = doc(
    db,
    'teams',
    params.task.teamId,
    'task_assignments',
    `${params.task.id}_${params.submission.memberUid}`
  );
  const assignSnap = await getDoc(assignRef);
  if (assignSnap.exists()) {
    await updateDoc(assignRef, {
      obtainedMarks: rounded,
      updatedAt: serverTimestamp(),
    });
  }

  await createNotificationSafely({
    teamId: params.task.teamId,
    recipientUid: params.submission.memberUid,
    adminUid: resolvedTeam.adminUid,
    type: 'FEEDBACK_ADDED',
    title: `Marks Graded (Pending): ${params.task.title}`,
    message: `Obtained marks saved: ${rounded} / ${maxPts} pts (awaiting final approval).`,
    targetType: 'TASK',
    targetId: params.task.id,
    actorName: params.actorName,
  });

  await logActivitySafely({
    teamId: params.task.teamId,
    adminUid: resolvedTeam.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(resolvedTeam, uid),
    action: 'SUBMISSION_MARKS_SAVED',
    targetType: 'SUBMISSION',
    targetId: params.submission.id,
    targetTitle: params.task.title,
    details: `Saved obtained marks ${rounded} / ${maxPts} pts for ${params.submission.memberName} (status preserved)`,
  });

  return rounded;
}

export async function adjustTaskMemberPoints(params: {
  team: Team;
  task: TaskItem;
  assignment: TaskAssignment;
  adjustedPoints: number;
  reason: string;
  actorName: string;
}): Promise<void> {
  const uid = requireUserId();
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only authorized Owner or Admin can manually adjust points.');
  }
  if (params.assignment.approvalStatus !== 'APPROVED') {
    throw new Error('Only approved submissions can hold leaderboard points.');
  }
  const cleanReason = params.reason.trim();
  if (cleanReason.length < 2) throw new Error('Provide an adjustment reason (min 2 characters).');
  if (params.adjustedPoints < 0 || params.adjustedPoints > 10000) {
    throw new Error('Points must be between 0 and 10,000.');
  }

  const cleanFinal = round2(params.adjustedPoints);
  const nowMillis = Date.now();
  const assignRef = doc(
    db,
    'teams',
    params.team.id,
    'task_assignments',
    `${params.task.id}_${params.assignment.memberUid}`
  );
  const assignSnap = await getDoc(assignRef);

  const assignedAt =
    params.assignment.assignedAtMillis > 0
      ? params.assignment.assignedAtMillis
      : effectiveAssignedAtMillis(params.task);
  const deadlineAt =
    params.assignment.deadlineAtMillis > 0
      ? params.assignment.deadlineAtMillis
      : effectiveDeadlineAtMillis(params.task);
  const firstSubAt =
    params.assignment.firstSubmittedAtMillis > 0 ? params.assignment.firstSubmittedAtMillis : nowMillis;
  const autoPts =
    params.assignment.autoPoints > 0 || params.assignment.firstSubmittedAtMillis > 0
      ? round2(params.assignment.autoPoints)
      : calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubAt);
  const previousPts = round2(params.assignment.finalPoints);

  if (assignSnap.exists()) {
    await updateDoc(assignRef, {
      manualAdjustedPoints: cleanFinal,
      finalPoints: cleanFinal,
      adjustmentReason: cleanReason.slice(0, 500),
      adjustedByUid: uid,
      adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
      adjustedAtMillis: nowMillis,
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(assignRef, {
      teamId: params.team.id,
      taskId: params.task.id,
      taskTitle: params.task.title.slice(0, 140),
      adminUid: params.team.adminUid,
      memberUid: params.assignment.memberUid,
      memberName: params.assignment.memberName.slice(0, 80),
      assignmentStatus: 'ASSIGNED',
      workStatus: 'APPROVED',
      progressPercent: 100,
      loggedHours: params.assignment.loggedHours || 0,
      submissionStatus: 'SUBMITTED',
      submissionCount: Math.max(1, params.assignment.submissionCount || 1),
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      firstSubmittedAtMillis: firstSubAt,
      maxPoints: effectiveMaxPoints(params.task),
      autoPoints: autoPts,
      manualAdjustedPoints: cleanFinal,
      finalPoints: cleanFinal,
      adjustmentReason: cleanReason.slice(0, 500),
      adjustedByUid: uid,
      adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
      adjustedAtMillis: nowMillis,
      approvalStatus: 'APPROVED',
      proofStatus: params.assignment.proofStatus || 'NONE',
      proofCount: params.assignment.proofCount || 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  const txRef = doc(
    db,
    'teams',
    params.team.id,
    'point_transactions',
    `${params.task.id}_${params.assignment.memberUid}`
  );
  const existingTx = await getDoc(txRef);
  const activeMemberUids = Array.from(
    new Set([...params.team.memberUids, uid, params.assignment.memberUid])
  ).slice(0, 250);

  if (existingTx.exists()) {
    await updateDoc(txRef, {
      taskTitle: params.task.title.slice(0, 140),
      memberName: params.assignment.memberName.slice(0, 80),
      memberUids: activeMemberUids,
      autoPoints: autoPts,
      manualAdjustedPoints: cleanFinal,
      finalPoints: cleanFinal,
      adjustmentReason: cleanReason.slice(0, 500),
      adjustedByUid: uid,
      adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(txRef, {
      teamId: params.team.id,
      taskId: params.task.id,
      taskTitle: params.task.title.slice(0, 140),
      adminUid: params.team.adminUid,
      memberUid: params.assignment.memberUid,
      memberName: params.assignment.memberName.slice(0, 80),
      memberUids: activeMemberUids,
      autoPoints: autoPts,
      manualAdjustedPoints: cleanFinal,
      finalPoints: cleanFinal,
      adjustmentReason: cleanReason.slice(0, 500),
      adjustedByUid: uid,
      adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      firstSubmittedAtMillis: firstSubAt,
      awardedAtMillis: params.assignment.reviewedAtMillis || nowMillis,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  await setDoc(doc(collection(db, 'teams', params.team.id, 'point_adjustments')), {
    teamId: params.team.id,
    taskId: params.task.id,
    taskTitle: params.task.title.slice(0, 140),
    memberUid: params.assignment.memberUid,
    memberName: params.assignment.memberName.slice(0, 80),
    adminUid: params.team.adminUid,
    previousPoints: previousPts,
    originalAutoPoints: autoPts,
    adjustedPoints: cleanFinal,
    finalPoints: cleanFinal,
    reason: cleanReason.slice(0, 500),
    adjustedByUid: uid,
    adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
    createdAt: serverTimestamp(),
  });

  await recomputeMemberTotalPointsInternal(
    params.team.id,
    params.team.adminUid,
    params.assignment.memberUid
  );

  await createNotificationSafely({
    teamId: params.team.id,
    recipientUid: params.assignment.memberUid,
    adminUid: params.team.adminUid,
    type: 'POINTS_ADJUSTED',
    title: `Points Adjusted: ${params.task.title}`,
    message: `Points updated from ${formatPoints(previousPts)} to ${formatPoints(cleanFinal)}. Reason: ${cleanReason}`,
    targetType: 'TASK',
    targetId: params.task.id,
    actorName: params.actorName,
  });

  await logActivitySafely({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'POINTS_ADJUSTED',
    targetType: 'TASK',
    targetId: params.task.id,
    targetTitle: params.task.title,
    details: `${params.assignment.memberName}: ${formatPoints(previousPts)} -> ${formatPoints(cleanFinal)} (${cleanReason})`,
  });
}

export async function adjustLeaderboardMemberPoints(params: {
  team: Team;
  member: TeamMember;
  deltaPoints: number;
  reason: string;
  actorName: string;
}): Promise<{ previousTotal: number; newTotal: number }> {
  const uid = requireUserId();
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only authorized Owner or Admin can adjust leaderboard points.');
  }
  if (parseMemberRole(params.member.role) !== 'MEMBER') {
    throw new Error('Leaderboard adjustments apply only to regular workspace Members.');
  }
  const cleanDelta = round2(params.deltaPoints);
  if (!Number.isFinite(cleanDelta) || cleanDelta === 0 || cleanDelta < -10000 || cleanDelta > 10000) {
    throw new Error('Enter a non-zero adjustment between -10,000 and +10,000 points.');
  }
  const cleanReason = params.reason.trim();
  if (cleanReason.length < 2 || cleanReason.length > 500) {
    throw new Error('Provide an audit reason (2 to 500 characters).');
  }

  const prevTotal = await computeMemberCurrentPointsInternal(
    params.team.id,
    params.team.adminUid,
    params.member.uid
  );
  const nextTotal = round2(Math.max(0, prevTotal + cleanDelta));

  await setDoc(doc(collection(db, 'teams', params.team.id, 'point_adjustments')), {
    teamId: params.team.id,
    taskId: 'LEADERBOARD_MANUAL',
    taskTitle: 'Leaderboard Manual Adjustment',
    adjustmentType: 'LEADERBOARD_MANUAL',
    deltaPoints: cleanDelta,
    memberUid: params.member.uid,
    memberName: (params.member.displayName || params.member.email).slice(0, 80),
    adminUid: params.team.adminUid,
    previousPoints: prevTotal,
    originalAutoPoints: 0,
    adjustedPoints: nextTotal,
    finalPoints: nextTotal,
    reason: cleanReason,
    adjustedByUid: uid,
    adjustedByName: params.actorName.trim().slice(0, 80) || 'Admin',
    createdAt: serverTimestamp(),
  });

  await recomputeMemberTotalPointsInternal(
    params.team.id,
    params.team.adminUid,
    params.member.uid
  );

  const deltaLabel = `${cleanDelta > 0 ? '+' : ''}${formatPoints(cleanDelta)}`;
  await createNotificationSafely({
    teamId: params.team.id,
    recipientUid: params.member.uid,
    adminUid: params.team.adminUid,
    type: 'POINTS_ADJUSTED',
    title: 'Leaderboard Points Adjusted',
    message: `${deltaLabel} (${formatPoints(prevTotal)} → ${formatPoints(nextTotal)}). Reason: ${cleanReason}`,
    targetType: 'TEAM',
    targetId: params.team.id,
    actorName: params.actorName,
  });

  await logActivitySafely({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.actorName,
    actorRole: teamRoleFor(params.team, uid),
    action: 'LEADERBOARD_POINTS_ADJUSTED',
    targetType: 'MEMBER',
    targetId: params.member.uid,
    targetTitle: params.member.displayName || params.member.email,
    details: `${deltaLabel} (${formatPoints(prevTotal)} -> ${formatPoints(nextTotal)}): ${cleanReason}`,
  });

  return { previousTotal: prevTotal, newTotal: nextTotal };
}

// --- Comments & Attachments ---

export async function addComment(params: {
  task: TaskItem;
  authorName: string;
  authorRole: MemberRole;
  body: string;
  attachmentName?: string;
}): Promise<void> {
  const uid = requireUserId();
  const cleanBody = params.body.trim();
  if (!cleanBody || cleanBody.length > 1500) {
    throw new Error('Comment must be 1 to 1500 characters.');
  }
  const commentPayload: Record<string, unknown> = {
    teamId: params.task.teamId,
    taskId: params.task.id,
    adminUid: params.task.adminUid,
    assigneeUids: params.task.assigneeUids.slice(0, 10),
    authorUid: uid,
    authorName: (params.authorName.trim() || 'Member').slice(0, 80),
    authorRole: params.authorRole,
    body: cleanBody,
    createdAt: serverTimestamp(),
  };
  const att = optStr(params.attachmentName, 200);
  if (att) commentPayload.attachmentName = att;

  await setDoc(doc(collection(db, 'teams', params.task.teamId, 'tasks', params.task.id, 'comments')), commentPayload);

  const isPriv = params.authorRole === 'OWNER' || params.authorRole === 'ADMIN';
  let recipients: string[] = [];
  if (isPriv) {
    recipients = params.task.assigneeUids.filter((u) => u !== uid);
  } else {
    recipients = params.task.adminUid !== uid ? [params.task.adminUid] : [];
    try {
      const resolved = await resolveTeam(params.task.teamId);
      recipients = effectiveAdminUids(resolved).filter((aUid) => aUid !== uid);
    } catch {
      // Fallback to primary task adminUid
    }
  }

  for (const r of recipients) {
    try {
      await createNotificationInternal({
        teamId: params.task.teamId,
        recipientUid: r,
        adminUid: params.task.adminUid,
        type: 'FEEDBACK_ADDED',
        title: `New Comment on ${params.task.title}`,
        message: `${params.authorName}: ${cleanBody.slice(0, 140)}`,
        targetType: 'TASK',
        targetId: params.task.id,
        actorName: params.authorName,
      });
    } catch {
      // Non-fatal
    }
  }
}

export async function addAttachment(params: {
  task: TaskItem;
  uploaderName: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  previewBase64?: string;
  submissionId?: string;
}): Promise<void> {
  const uid = requireUserId();
  if (params.sizeBytes > 10_485_760) {
    throw new Error('Maximum file size is 10 MB.');
  }
  const payload: Record<string, unknown> = {
    teamId: params.task.teamId,
    taskId: params.task.id,
    adminUid: params.task.adminUid,
    assigneeUids: params.task.assigneeUids.slice(0, 10),
    uploaderUid: uid,
    uploaderName: (params.uploaderName.trim() || 'Member').slice(0, 80),
    fileName: params.fileName.slice(0, 200),
    mimeType: params.mimeType.slice(0, 120),
    sizeBytes: Math.max(0, Math.min(10_485_760, params.sizeBytes)),
    createdAt: serverTimestamp(),
  };
  if (params.previewBase64) payload.previewBase64 = params.previewBase64.slice(0, 450_000);
  if (params.submissionId) payload.submissionId = params.submissionId;

  await setDoc(doc(collection(db, 'teams', params.task.teamId, 'tasks', params.task.id, 'attachments')), payload);

  const assignRef = doc(db, 'teams', params.task.teamId, 'task_assignments', `${params.task.id}_${uid}`);
  try {
    const assignSnap = await getDoc(assignRef);
    if (assignSnap.exists() && assignSnap.data().approvalStatus !== 'APPROVED') {
      const nextCount = Math.max(1, Math.min(500, Number(assignSnap.data().proofCount ?? 0) + 1));
      await updateDoc(assignRef, {
        proofStatus: 'UPLOADED',
        proofCount: nextCount,
        updatedAt: serverTimestamp(),
      });
    }
  } catch {
    // Best-effort
  }
}

export async function deleteAttachment(
  teamId: string,
  taskId: string,
  attachmentId: string
): Promise<void> {
  const uid = requireUserId();
  const attRef = doc(db, 'teams', teamId, 'tasks', taskId, 'attachments', attachmentId);
  let uploaderUid = uid;
  let storagePath = '';
  try {
    const snap = await getDoc(attRef);
    if (snap.exists()) {
      uploaderUid = String(snap.data().uploaderUid || uid);
      storagePath = String(snap.data().storagePath || '');
    }
  } catch {
    // fallback
  }
  await deleteDoc(attRef);
  if (storagePath) {
    try {
      await deleteObject(ref(storage, storagePath));
    } catch {
      // Best-effort storage cleanup
    }
  }

  if (uploaderUid === uid) {
    try {
      const assignRef = doc(db, 'teams', teamId, 'task_assignments', `${taskId}_${uploaderUid}`);
      const assignSnap = await getDoc(assignRef);
      if (assignSnap.exists() && assignSnap.data().approvalStatus !== 'APPROVED') {
        const remaining = Math.max(0, Number(assignSnap.data().proofCount ?? 1) - 1);
        await updateDoc(assignRef, {
          proofStatus: remaining > 0 ? 'UPLOADED' : 'NONE',
          proofCount: remaining,
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // Best-effort
    }
  }
}

// --- Daily Updates ---

export async function submitOrReviseDailyUpdate(params: {
  team: Team;
  existingUpdate?: DailyUpdate | null;
  memberName: string;
  date: string;
  completedToday: string;
  workInProgress?: string;
  pendingTasks?: string;
  challenges?: string;
  blockers?: string;
  tomorrowPlan?: string;
  hoursWorked: number;
  attachmentName?: string;
  attachmentFile?: File | null;
}): Promise<void> {
  const uid = requireUserId();
  const cleanCompleted = params.completedToday.trim();
  if (!cleanCompleted || cleanCompleted.length > 2000) {
    throw new Error('Completed work today is required (max 2000 chars).');
  }

  const updateRef =
    params.existingUpdate && params.existingUpdate.id
      ? doc(db, 'teams', params.team.id, 'daily_updates', params.existingUpdate.id)
      : doc(collection(db, 'teams', params.team.id, 'daily_updates'));
  const nextRevision = (params.existingUpdate?.revisionCount ?? 0) + 1;
  const hrs = Math.max(0, Math.min(24, params.hoursWorked));
  const nowMillis = Date.now();

  let uploadedAttachmentMeta: {
    fileName: string;
    mimeType: string;
    sizeBytes: number;
    storagePath: string;
    downloadUrl: string;
  } | null = null;
  if (params.attachmentFile) {
    const validated = validateTaskOrWorkspaceFile(params.attachmentFile);
    const safeName = validated.fileName.replace(/[^a-zA-Z0-9._-]/g, '_');
    const storagePath = `teams/${params.team.id}/daily_updates/${updateRef.id}_${Date.now()}_${safeName}`;
    const fileRef = ref(storage, storagePath);
    await uploadBytes(fileRef, params.attachmentFile, { contentType: validated.mimeType });
    const downloadUrl = await getDownloadURL(fileRef);
    uploadedAttachmentMeta = {
      fileName: validated.fileName,
      mimeType: validated.mimeType,
      sizeBytes: Math.max(0, Math.min(10_485_760, params.attachmentFile.size)),
      storagePath,
      downloadUrl,
    };
  }

  const wip = optStr(params.workInProgress, 2000);
  const pend = optStr(params.pendingTasks, 2000);
  const chal = optStr(params.challenges, 1000);
  const block = optStr(params.blockers, 1000);
  const plan = optStr(params.tomorrowPlan, 1500);
  const att = uploadedAttachmentMeta
    ? uploadedAttachmentMeta.fileName.slice(0, 200)
    : optStr(params.attachmentName, 200);

  if (!params.existingUpdate) {
    const createPayload: Record<string, unknown> = {
      teamId: params.team.id,
      adminUid: params.team.adminUid,
      memberUid: uid,
      memberName: (params.memberName.trim() || 'Member').slice(0, 80),
      date: params.date.slice(0, 20),
      completedToday: cleanCompleted,
      hoursWorked: hrs,
      revisionCount: 1,
      submittedAtMillis: nowMillis,
      approvalStatus: 'PENDING',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (wip) createPayload.workInProgress = wip;
    if (pend) createPayload.pendingTasks = pend;
    if (chal) createPayload.challenges = chal;
    if (block) createPayload.blockers = block;
    if (plan) createPayload.tomorrowPlan = plan;
    if (att) createPayload.attachmentName = att;
    if (uploadedAttachmentMeta) {
      createPayload.attachmentUrl = uploadedAttachmentMeta.downloadUrl;
      createPayload.attachmentStoragePath = uploadedAttachmentMeta.storagePath;
      createPayload.attachmentMimeType = uploadedAttachmentMeta.mimeType;
      createPayload.attachmentSizeBytes = uploadedAttachmentMeta.sizeBytes;
    }
    await setDoc(updateRef, createPayload);
  } else {
    if (!params.team.allowSelfRevision) {
      throw new Error('Daily update self-revision is disabled by workspace admin.');
    }
    const updates: Record<string, unknown> = {
      completedToday: cleanCompleted,
      hoursWorked: hrs,
      revisionCount: nextRevision,
      submittedAtMillis: nowMillis,
      approvalStatus: 'PENDING',
      reviewedByUid: deleteField(),
      reviewedByName: deleteField(),
      reviewedAtMillis: deleteField(),
      reviewFeedback: deleteField(),
      updatedAt: serverTimestamp(),
    };
    if (wip) updates.workInProgress = wip;
    if (pend) updates.pendingTasks = pend;
    if (chal) updates.challenges = chal;
    if (block) updates.blockers = block;
    if (plan) updates.tomorrowPlan = plan;
    if (att) updates.attachmentName = att;
    if (uploadedAttachmentMeta) {
      updates.attachmentUrl = uploadedAttachmentMeta.downloadUrl;
      updates.attachmentStoragePath = uploadedAttachmentMeta.storagePath;
      updates.attachmentMimeType = uploadedAttachmentMeta.mimeType;
      updates.attachmentSizeBytes = uploadedAttachmentMeta.sizeBytes;
    }
    await updateDoc(updateRef, updates);
  }

  const revPayload: Record<string, unknown> = {
    teamId: params.team.id,
    updateId: updateRef.id,
    adminUid: params.team.adminUid,
    memberUid: uid,
    revisionNumber: nextRevision,
    completedToday: cleanCompleted,
    hoursWorked: hrs,
    createdAt: serverTimestamp(),
  };
  if (wip) revPayload.workInProgress = wip;
  if (pend) revPayload.pendingTasks = pend;
  if (chal) revPayload.challenges = chal;
  if (block) revPayload.blockers = block;
  if (plan) revPayload.tomorrowPlan = plan;

  await setDoc(doc(collection(db, 'teams', params.team.id, 'daily_updates', updateRef.id, 'revisions')), revPayload);

  await logActivitySafely({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.memberName,
    actorRole: teamRoleFor(params.team, uid),
    action: params.existingUpdate ? 'DAILY_UPDATE_REVISED' : 'DAILY_UPDATE_SUBMITTED',
    targetType: 'DAILY_UPDATE',
    targetId: updateRef.id,
    targetTitle: `Daily Update (${params.date})`,
    details: `Logged ${hrs}h (Revision #${nextRevision})${uploadedAttachmentMeta ? ` with ${uploadedAttachmentMeta.fileName}` : ''}`,
  });
}

export async function reviewDailyUpdate(params: {
  team: Team;
  update: DailyUpdate;
  decision: Extract<DailyUpdateApprovalStatus, 'APPROVED' | 'REJECTED'>;
  feedback?: string;
  reviewerName: string;
}): Promise<void> {
  const uid = requireUserId();
  if (!isTeamPrivileged(params.team, uid)) {
    throw new Error('Only workspace Owner or Admin can approve or reject daily updates.');
  }
  const cleanFeedback = (params.feedback || '').trim().slice(0, 1000);
  if (params.decision === 'REJECTED' && cleanFeedback.length < 2) {
    throw new Error('Please enter feedback explaining why this daily update was rejected.');
  }
  const effectiveFeedback =
    cleanFeedback ||
    (params.decision === 'APPROVED' ? `Approved by ${params.reviewerName}` : 'Rejected');
  const nowMillis = Date.now();
  await updateDoc(doc(db, 'teams', params.team.id, 'daily_updates', params.update.id), {
    approvalStatus: params.decision,
    reviewFeedback: effectiveFeedback,
    reviewedByUid: uid,
    reviewedByName: params.reviewerName.trim().slice(0, 80) || 'Admin',
    reviewedAtMillis: nowMillis,
    updatedAt: serverTimestamp(),
  });

  if (params.update.memberUid && params.update.memberUid !== uid) {
    await createNotificationSafely({
      teamId: params.team.id,
      recipientUid: params.update.memberUid,
      adminUid: params.team.adminUid,
      type: params.decision === 'APPROVED' ? 'DAILY_UPDATE_APPROVED' : 'DAILY_UPDATE_REJECTED',
      title: `Daily Update ${params.decision === 'APPROVED' ? 'Approved' : 'Rejected'} (${params.update.date})`,
      message: effectiveFeedback.slice(0, 240),
      targetType: 'DAILY_UPDATE',
      targetId: params.update.id,
      actorName: params.reviewerName,
    });
  }

  await logActivitySafely({
    teamId: params.team.id,
    adminUid: params.team.adminUid,
    actorUid: uid,
    actorName: params.reviewerName,
    actorRole: teamRoleFor(params.team, uid),
    action: `DAILY_UPDATE_${params.decision}`,
    targetType: 'DAILY_UPDATE',
    targetId: params.update.id,
    targetTitle: `${params.update.memberName} (${params.update.date})`,
    details: `${params.decision}: ${effectiveFeedback.slice(0, 180)}`,
  });
}

import type { TaskAiEvaluation, AdminAiReviewNote } from '../types/models';

export async function uploadTaskFileAttachment(
  teamId: string,
  taskId: string,
  file: File,
  isReferenceDoc = false,
  submissionId?: string,
  taskContext?: { adminUid?: string; assigneeUids?: string[]; uploaderName?: string }
): Promise<TaskAttachment> {
  const uid = requireUserId();
  const { fileName, mimeType } = validateTaskOrWorkspaceFile(file);

  let resolvedAdminUid = taskContext?.adminUid?.trim() || '';
  let resolvedAssignees = Array.isArray(taskContext?.assigneeUids)
    ? taskContext.assigneeUids.slice(0, 10)
    : [];
  if (!resolvedAdminUid || resolvedAssignees.length === 0) {
    const taskSnap = await getDoc(doc(db, 'teams', teamId, 'tasks', taskId));
    if (!taskSnap.exists()) {
      throw new Error('Parent task not found for attachment upload.');
    }
    const taskData = taskSnap.data();
    resolvedAdminUid = String(taskData.adminUid || resolvedAdminUid);
    resolvedAssignees = Array.isArray(taskData.assigneeUids)
      ? taskData.assigneeUids.slice(0, 10)
      : resolvedAssignees;
  }
  if (!resolvedAdminUid || resolvedAssignees.length === 0) {
    throw new Error('Task metadata is incomplete (missing admin or assignees).');
  }

  const safeName = fileName.replace(/[^a-zA-Z0-9._-]/g, '_');
  const folder = isReferenceDoc ? 'reference_docs' : 'attachments';
  const storagePath = `teams/${teamId}/tasks/${taskId}/${folder}/${Date.now()}_${safeName}`;
  const fileRef = ref(storage, storagePath);

  await uploadBytes(fileRef, file, { contentType: mimeType });
  const downloadUrl = await getDownloadURL(fileRef);

  const uploaderName =
    taskContext?.uploaderName?.trim().slice(0, 80) ||
    auth.currentUser?.displayName?.trim().slice(0, 80) ||
    'Member';

  const attachmentRef = doc(collection(db, 'teams', teamId, 'tasks', taskId, 'attachments'));
  const data = {
    teamId,
    taskId,
    adminUid: resolvedAdminUid,
    assigneeUids: resolvedAssignees,
    uploaderUid: uid,
    uploaderName,
    fileName,
    mimeType,
    sizeBytes: Math.max(0, Math.min(10_485_760, file.size)),
    storagePath,
    downloadUrl,
    isReferenceDoc,
    ...(submissionId ? { submissionId } : {}),
    createdAt: serverTimestamp(),
  };

  await setDoc(attachmentRef, data);
  return { id: attachmentRef.id, ...data } as unknown as TaskAttachment;
}

export async function fetchWorkspaceWorkPreviews(
  team: Team,
  isPrivileged: boolean,
  uid: string,
  tasks: TaskItem[]
): Promise<WorkPreviewItem[]> {
  const visibleTasks = tasks.filter(
    (t) => !t.archived && (isPrivileged || t.assigneeUids.includes(uid))
  );
  const wsType = parseWorkspaceType(team.workspaceType);

  const perTaskResults = await Promise.all(
    visibleTasks.map(async (task) => {
      try {
        const [subs, atts] = await Promise.all([
          fetchSubmissionsForTask(team.id, task.id, team.adminUid, isPrivileged, uid),
          fetchAttachmentsForTask(team.id, task.id, team.adminUid, isPrivileged, uid),
        ]);
        const scopedSubs = isPrivileged ? subs : subs.filter((s) => s.memberUid === uid);
        const proofAttachments = atts.filter((a) => !a.isReferenceDoc);
        return scopedSubs.map<WorkPreviewItem>((sub) => {
          const matchedAttachments = proofAttachments.filter((att) =>
            att.submissionId
              ? att.submissionId === sub.id
              : att.uploaderUid === sub.memberUid
          );
          return {
            id: `${task.id}_${sub.id}`,
            teamId: team.id,
            teamName: team.name,
            workspaceType: wsType,
            task,
            submission: sub,
            attachments: matchedAttachments,
          };
        });
      } catch {
        return [] as WorkPreviewItem[];
      }
    })
  );

  return perTaskResults
    .flat()
    .sort((a, b) => {
      const aMs =
        a.submission.submittedAtMillis > 0
          ? a.submission.submittedAtMillis
          : timestampToMillis(a.submission.createdAt);
      const bMs =
        b.submission.submittedAtMillis > 0
          ? b.submission.submittedAtMillis
          : timestampToMillis(b.submission.createdAt);
      return bMs - aMs;
    });
}

export function filterWorkPreviews(
  items: WorkPreviewItem[],
  searchQuery: string
): WorkPreviewItem[] {
  const q = searchQuery.trim().toLowerCase();
  if (!q) return items;
  return items.filter(
    (item) =>
      item.submission.memberName.toLowerCase().includes(q) ||
      item.teamName.toLowerCase().includes(q) ||
      item.task.title.toLowerCase().includes(q)
  );
}

export async function triggerAiEvaluation(teamId: string, taskId: string, submissionId: string): Promise<any> {
  requireUserId();
  try {
    const evaluateFn = httpsCallable(functions, 'evaluateTaskSubmission');
    const res = await evaluateFn({ teamId, taskId, submissionId });
    return res.data;
  } catch (err: any) {
    const code = String(err?.code || '');
    if (
      code.includes('not-found') ||
      code.includes('unavailable') ||
      code.includes('unimplemented')
    ) {
      throw new Error(
        'AI evaluation backend service is unavailable on this Firebase Spark Free deployment.'
      );
    }
    throw err;
  }
}

export function observeTaskAiEvaluations(
  teamId: string,
  taskId: string,
  callback: (evaluations: TaskAiEvaluation[]) => void
): Unsubscribe {
  const q = query(collection(db, 'teams', teamId, 'tasks', taskId, 'ai_evaluations'));
  return onSnapshot(q, (snap) => {
    const list = snap.docs.map((d) => ({ id: d.id, ...d.data() } as TaskAiEvaluation));
    callback(list);
  }, (err) => {
    console.warn('observeTaskAiEvaluations error:', err);
    callback([]);
  });
}

export function observeAdminAiReviewNotes(
  teamId: string,
  taskId: string,
  evaluationId: string,
  callback: (notes: AdminAiReviewNote[]) => void
): Unsubscribe {
  const q = query(collection(db, 'teams', teamId, 'tasks', taskId, 'ai_evaluations', evaluationId, 'admin_notes'), orderBy('createdAt', 'desc'));
  return onSnapshot(q, (snap) => {
    const list = snap.docs.map((d) => ({ id: d.id, ...d.data() } as AdminAiReviewNote));
    callback(list);
  }, (err) => {
    console.warn('observeAdminAiReviewNotes error:', err);
    callback([]);
  });
}

export async function saveAdminAiReview(
  teamId: string,
  taskId: string,
  evaluationId: string,
  payload: {
    adminDecision: 'ACCEPTED' | 'OVERRIDDEN' | 'REJECTED';
    adminOverrideScore?: number | null;
    adminPublicComment?: string;
    releasedToMember: boolean;
    reviewerName: string;
  }
): Promise<void> {
  const uid = requireUserId();
  const evalRef = doc(db, 'teams', teamId, 'tasks', taskId, 'ai_evaluations', evaluationId);
  await updateDoc(evalRef, {
    adminDecision: payload.adminDecision,
    adminOverrideScore: payload.adminOverrideScore ?? null,
    adminPublicComment: payload.adminPublicComment?.trim() || '',
    releasedToMember: payload.releasedToMember,
    reviewedByUid: uid,
    reviewedByName: payload.reviewerName,
    reviewedAtMillis: Date.now(),
    updatedAt: serverTimestamp(),
  });
}

export async function saveAdminPrivateAiNote(
  teamId: string,
  taskId: string,
  evaluationId: string,
  noteText: string,
  authorName: string
): Promise<void> {
  const uid = requireUserId();
  const noteRef = doc(collection(db, 'teams', teamId, 'tasks', taskId, 'ai_evaluations', evaluationId, 'admin_notes'));
  await setDoc(noteRef, {
    teamId,
    taskId,
    evaluationId,
    authorUid: uid,
    authorName,
    note: noteText.trim().slice(0, 3000),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// -------------------------------------------------------------
// AUTOMATED SCHEDULED TASK ASSIGNMENT SYSTEM
// -------------------------------------------------------------

export function subscribeToScheduledTasks(
  teamId: string,
  callback: (tasks: ScheduledTask[]) => void
): Unsubscribe {
  const q = query(
    collection(db, 'teams', teamId, 'scheduled_tasks'),
    orderBy('scheduledPublishAtMillis', 'asc')
  );

  return onSnapshot(
    q,
    (snap) => {
      const items: ScheduledTask[] = snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          id: docSnap.id,
          teamId,
          adminUid: d.adminUid || '',
          title: d.title || '',
          description: d.description || '',
          instructions: d.instructions || '',
          category: d.category || 'General',
          tags: Array.isArray(d.tags) ? d.tags : [],
          priority: d.priority || 'MEDIUM',
          status: (d.status || 'PENDING') as ScheduleStatus,
          createdByUid: d.createdByUid || '',
          createdByName: d.createdByName || '',
          targetMode: (d.targetMode || 'ALL') as ScheduleTargetMode,
          targetDepartments: d.targetDepartments || [],
          targetAcademicYears: d.targetAcademicYears || [],
          targetSections: d.targetSections || [],
          targetMemberUids: d.targetMemberUids || [],
          targetMemberNames: d.targetMemberNames || [],
          scheduledPublishAtMillis: d.scheduledPublishAtMillis || 0,
          scheduledPublishDate: d.scheduledPublishDate || '',
          scheduledPublishTime: d.scheduledPublishTime || '',
          timezone: d.timezone || 'Asia/Kolkata',
          estimatedHours: parseEstimatedHours(d.estimatedHours, 1),
          maxPoints: Number(d.maxPoints) || 100,
          dueDurationHours: d.dueDurationHours ? Number(d.dueDurationHours) : undefined,
          dueDate: d.dueDate || '',
          dueTime: d.dueTime || '',
          publishedTaskId: d.publishedTaskId || '',
          publishedAtMillis: d.publishedAtMillis ? Number(d.publishedAtMillis) : undefined,
          failureReason: d.failureReason || '',
          aiEvaluationConfig: d.aiEvaluationConfig,
          createdAt: d.createdAt || null,
          updatedAt: d.updatedAt || null,
        };
      });
      callback(items);
    },
    (err) => {
      console.warn('Failed to subscribe to scheduled tasks:', err);
      callback([]);
    }
  );
}

export async function createScheduledTask(
  teamId: string,
  payload: {
    title: string;
    description?: string;
    instructions?: string;
    category: string;
    tags?: string[];
    priority: TaskPriority;
    targetMode: ScheduleTargetMode;
    targetDepartments?: string[];
    targetAcademicYears?: string[];
    targetSections?: string[];
    targetMemberUids?: string[];
    targetMemberNames?: string[];
    scheduledPublishAtMillis: number;
    scheduledPublishDate: string;
    scheduledPublishTime: string;
    timezone?: string;
    estimatedHours: number;
    maxPoints: number;
    dueDurationHours?: number;
    dueDate?: string;
    dueTime?: string;
    aiEvaluationConfig?: any;
    adminUid: string;
    createdByName: string;
  }
): Promise<string> {
  const uid = requireUserId();
  const schedRef = doc(collection(db, 'teams', teamId, 'scheduled_tasks'));
  const scheduleId = schedRef.id;

  const data: Record<string, any> = {
    teamId,
    adminUid: payload.adminUid,
    title: payload.title.trim().slice(0, 120),
    description: payload.description?.trim().slice(0, 2000) || '',
    instructions: payload.instructions?.trim().slice(0, 2000) || '',
    category: payload.category.trim().slice(0, 50) || 'General',
    tags: Array.isArray(payload.tags) ? payload.tags.slice(0, 10) : [],
    priority: payload.priority,
    status: 'PENDING',
    createdByUid: uid,
    createdByName: (payload.createdByName.trim().slice(0, 80) || 'Admin'),
    targetMode: payload.targetMode,
    targetDepartments: payload.targetDepartments || [],
    targetAcademicYears: payload.targetAcademicYears || [],
    targetSections: payload.targetSections || [],
    targetMemberUids: payload.targetMemberUids || [],
    targetMemberNames: payload.targetMemberNames || [],
    scheduledPublishAtMillis: payload.scheduledPublishAtMillis,
    scheduledPublishDate: payload.scheduledPublishDate,
    scheduledPublishTime: payload.scheduledPublishTime,
    timezone: payload.timezone || 'Asia/Kolkata',
    estimatedHours: parseEstimatedHours(payload.estimatedHours, 1),
    maxPoints: Number(payload.maxPoints) || 100,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  if (payload.dueDurationHours) data.dueDurationHours = Number(payload.dueDurationHours);
  if (payload.dueDate) data.dueDate = payload.dueDate;
  if (payload.dueTime) data.dueTime = payload.dueTime;
  if (payload.aiEvaluationConfig) data.aiEvaluationConfig = payload.aiEvaluationConfig;

  await setDoc(schedRef, data);

  await logActivitySafely({
    teamId,
    adminUid: payload.adminUid,
    actorUid: uid,
    actorName: payload.createdByName.trim() || 'Admin',
    actorRole: 'ADMIN',
    action: 'TASK_SCHEDULED',
    targetType: 'SCHEDULED_TASK',
    targetId: scheduleId,
    targetTitle: payload.title,
    details: `Task "${payload.title}" scheduled for ${payload.scheduledPublishDate} ${payload.scheduledPublishTime} (${payload.targetMode})`,
  });

  return scheduleId;
}

export async function rescheduleTask(
  teamId: string,
  scheduleId: string,
  newDate: string,
  newTime: string,
  newMillis: number
): Promise<void> {
  const schedRef = doc(db, 'teams', teamId, 'scheduled_tasks', scheduleId);
  await updateDoc(schedRef, {
    scheduledPublishDate: newDate,
    scheduledPublishTime: newTime,
    scheduledPublishAtMillis: newMillis,
    status: 'PENDING',
    failureReason: '',
    updatedAt: serverTimestamp(),
  });
}

export async function cancelScheduledTask(
  teamId: string,
  scheduleId: string,
  taskTitle?: string,
  actorName?: string
): Promise<void> {
  const schedRef = doc(db, 'teams', teamId, 'scheduled_tasks', scheduleId);
  await updateDoc(schedRef, {
    status: 'CANCELLED',
    updatedAt: serverTimestamp(),
  });

  if (taskTitle && actorName) {
    const uid = requireUserId();
    const resolvedTeam = await resolveTeam(teamId);
    await logActivitySafely({
      teamId,
      adminUid: resolvedTeam.adminUid,
      actorUid: uid,
      actorName: actorName.trim() || 'Admin',
      actorRole: teamRoleFor(resolvedTeam, uid),
      action: 'TASK_SCHEDULE_CANCELLED',
      targetType: 'SCHEDULED_TASK',
      targetId: scheduleId,
      targetTitle: taskTitle,
      details: `Scheduled task "${taskTitle}" was cancelled by ${actorName}`,
    });
  }
}

export async function deleteScheduledTask(
  teamId: string,
  scheduleId: string
): Promise<void> {
  const schedRef = doc(db, 'teams', teamId, 'scheduled_tasks', scheduleId);
  await deleteDoc(schedRef);
}

export { buildManualPublishScheduleMetadata };

export async function triggerManualPublish(
  teamId: string,
  scheduleId: string
): Promise<{ success: boolean; taskId?: string; reason?: string }> {
  const uid = requireUserId();
  const schedRef = doc(db, 'teams', teamId, 'scheduled_tasks', scheduleId);
  const teamRef = doc(db, 'teams', teamId);

  const teamSnap = await getDoc(teamRef);
  if (!teamSnap.exists()) return { success: false, reason: 'Team not found' };
  const teamData = teamSnap.data();
  const adminUids = Array.isArray(teamData.adminUids) ? teamData.adminUids : [];
  const isOwner = teamData.ownerUid === uid || teamData.adminUid === uid;
  const isAdmin = isOwner || adminUids.includes(uid);
  if (!isAdmin) return { success: false, reason: 'Unauthorized: Only workspace admins can publish tasks.' };

  const membersSnap = await getDocs(collection(db, 'teams', teamId, 'members'));
  const allMembers = membersSnap.docs.map((d) => ({ uid: d.id, ...d.data() })) as any[];
  const activeMembers = allMembers.filter((m) => m.accountStatus === 'ACTIVE' && m.role === 'MEMBER');

  const schedSnap = await getDoc(schedRef);
  if (!schedSnap.exists()) return { success: false, reason: 'Scheduled task not found' };
  const sched = schedSnap.data() as any;
  if (sched.status === 'PUBLISHED') return { success: true, taskId: sched.publishedTaskId || '' };
  if (sched.status !== 'PENDING') return { success: false, reason: `Scheduled task status is ${sched.status}` };

  const targetMode = sched.targetMode || 'ALL';
  let targetMembers = activeMembers;
  if (targetMode === 'INDIVIDUAL') {
    const uids = new Set(((sched.targetMemberUids as string[]) || []));
    targetMembers = activeMembers.filter((m) => uids.has(m.uid));
  } else if (targetMode === 'DEPARTMENT') {
    const depts = new Set(((sched.targetDepartments as string[]) || []).map((d: string) => d.toUpperCase()));
    targetMembers = activeMembers.filter((m) => {
      const bioText = `${m.jobTitle || ''} ${m.bio || ''} ${(m.skills || []).join(' ')}`.toUpperCase();
      return Array.from(depts).some((d: any) => bioText.includes(d));
    });
  } else if (targetMode === 'ACADEMIC_YEAR') {
    const years = new Set(((sched.targetAcademicYears as string[]) || []).map((y: string) => y.toUpperCase()));
    targetMembers = activeMembers.filter((m) => {
      const bioText = `${m.jobTitle || ''} ${m.bio || ''} ${(m.skills || []).join(' ')}`.toUpperCase();
      return Array.from(years).some((y: any) => bioText.includes(y));
    });
  } else if (targetMode === 'SECTION') {
    const secs = new Set(((sched.targetSections as string[]) || []).map((s: string) => s.toUpperCase()));
    targetMembers = activeMembers.filter((m) => {
      const bioText = `${m.jobTitle || ''} ${m.bio || ''} ${(m.skills || []).join(' ')}`.toUpperCase();
      return Array.from(secs).some((s: any) => bioText.includes(s));
    });
  }

  if (targetMembers.length === 0) {
    const failMsg = 'No eligible active members found matching target criteria.';
    await updateDoc(schedRef, {
      status: 'FAILED',
      failureReason: failMsg,
      updatedAt: serverTimestamp(),
    });
    return { success: false, reason: failMsg };
  }

  const cappedMembers = targetMembers.slice(0, 100);
  const nowMillis = Date.now();
  const { deadlineMillis, startDate, dueDate, dueTime } = buildManualPublishScheduleMetadata(nowMillis, {
    dueDurationHours: sched.dueDurationHours ? Number(sched.dueDurationHours) : undefined,
    dueDate: sched.dueDate,
    dueTime: sched.dueTime,
  });

  const safeTitle = String(sched.title || 'Scheduled Task').trim().slice(0, 120) || 'Scheduled Task';
  const safeCreatorName = String(sched.createdByName || 'Admin').trim().slice(0, 80) || 'Admin';
  const taskRef = doc(collection(db, 'teams', teamId, 'tasks'));
  const taskId = taskRef.id;
  const assigneeUids = cappedMembers.map((m) => m.uid);
  const assigneeNames = cappedMembers.map((m) => String(m.displayName || 'Member').slice(0, 80));

  await ensureMemberUidsSynced(teamId, assigneeUids);

  try {
    let resolvedPublishedTaskId = taskId;
    await runTransaction(db, async (transaction) => {
      const freshSchedSnap = await transaction.get(schedRef);
      if (!freshSchedSnap.exists()) throw new Error('Scheduled task not found');
      const freshSched = freshSchedSnap.data();
      if (freshSched.status === 'PUBLISHED') {
        resolvedPublishedTaskId = String(freshSched.publishedTaskId || '');
        return;
      }
      if (freshSched.status !== 'PENDING') throw new Error(`Scheduled task status is ${freshSched.status}`);

      const schedEstHours = parseEstimatedHours(sched.estimatedHours, 1);
      const schedStartTime = istTimeString(nowMillis);
      const schedAccessWindowExpiresAt =
        schedEstHours > 0 ? Math.round(nowMillis + schedEstHours * 3_600_000) : 0;

      const taskPayload: Record<string, unknown> = {
        teamId,
        adminUid: sched.adminUid,
        title: safeTitle,
        description: String(sched.description || '').slice(0, 2000),
        instructions: String(sched.instructions || '').slice(0, 2000),
        category: String(sched.category || 'General').slice(0, 50),
        tags: Array.isArray(sched.tags) ? sched.tags.slice(0, 10) : [],
        priority: sched.priority || 'MEDIUM',
        manualPriority: sched.priority || 'MEDIUM',
        status: 'ASSIGNED',
        assigneeUids,
        assigneeNames,
        createdByUid: uid,
        createdByName: safeCreatorName,
        startDate,
        startTime: schedStartTime,
        dueDate: dueDate.slice(0, 20),
        dueTime: dueTime.slice(0, 12),
        estimatedHours: schedEstHours,
        loggedHours: 0,
        progressPercent: 0,
        maxPoints: Number(sched.maxPoints) || 100,
        archived: false,
        assignedAtMillis: nowMillis,
        deadlineAtMillis: deadlineMillis,
        accessWindowExpiresAtMillis: schedAccessWindowExpiresAt,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (sched.aiEvaluationConfig) {
        taskPayload.aiEvaluationConfig = sched.aiEvaluationConfig;
      }
      transaction.set(taskRef, taskPayload);

      for (const m of cappedMembers) {
        const assignmentRef = doc(db, 'teams', teamId, 'task_assignments', `${taskId}_${m.uid}`);
        const assignData: Record<string, unknown> = {
          teamId,
          taskId,
          taskTitle: safeTitle.slice(0, 140),
          adminUid: sched.adminUid,
          memberUid: m.uid,
          memberName: String(m.displayName || 'Member').slice(0, 80),
          assignmentStatus: 'ASSIGNED',
          workStatus: 'NOT_STARTED',
          progressPercent: 0,
          loggedHours: 0,
          submissionStatus: 'NOT_SUBMITTED',
          submissionCount: 0,
          assignedAtMillis: nowMillis,
          deadlineAtMillis: deadlineMillis,
          maxPoints: Number(sched.maxPoints) || 100,
          autoPoints: 0,
          finalPoints: 0,
          approvalStatus: 'NOT_SUBMITTED',
          proofStatus: 'NONE',
          proofCount: 0,
          seen: false,
          seenAtMillis: 0,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        };
        const mEmail = optStr(m.email, 160);
        if (mEmail) assignData.memberEmail = mEmail;
        transaction.set(assignmentRef, assignData);

        const notifRef = doc(collection(db, 'teams', teamId, 'notifications'));
        transaction.set(notifRef, {
          teamId,
          recipientUid: m.uid,
          adminUid: sched.adminUid,
          type: 'TASK_ASSIGNED',
          title: 'ISSAC TTM — New Task Assigned',
          message: `${safeTitle} in ${String(teamData.name || 'Workspace')} • Priority: ${sched.priority || 'MEDIUM'} • Due ${dueDate} ${dueTime} IST`.slice(0, 500),
          targetType: 'TASK',
          targetId: taskId,
          read: false,
          actorName: safeCreatorName,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }

      transaction.update(schedRef, {
        status: 'PUBLISHED',
        publishedTaskId: taskId,
        publishedAtMillis: nowMillis,
        updatedAt: serverTimestamp(),
      });
    });

    return { success: true, taskId: resolvedPublishedTaskId };
  } catch (err: any) {
    return { success: false, reason: err?.message || 'Transaction failed during publication.' };
  }
}

export async function checkAndSendAdminRemindersForDueScheduledTasks(
  teamId: string,
  adminUid: string,
  scheduledTasks: ScheduledTask[]
): Promise<void> {
  const now = Date.now();
  const dueTasks = scheduledTasks.filter(
    (t) => t.status === 'PENDING' && t.scheduledPublishAtMillis <= now
  );
  if (dueTasks.length === 0) return;

  for (const task of dueTasks) {
    const reminderRef = doc(db, 'teams', teamId, 'scheduled_tasks', task.id, 'reminded_admins', adminUid);
    const notifRef = doc(collection(db, 'teams', teamId, 'notifications'));
    try {
      await runTransaction(db, async (transaction) => {
        const reminderSnap = await transaction.get(reminderRef);
        if (reminderSnap.exists()) return;

        const schedRef = doc(db, 'teams', teamId, 'scheduled_tasks', task.id);
        const schedSnap = await transaction.get(schedRef);
        if (!schedSnap.exists()) return;
        const schedData = schedSnap.data() as any;
        if (schedData.status !== 'PENDING') return;

        transaction.set(reminderRef, {
          teamId,
          scheduleId: task.id,
          adminUid,
          createdAt: serverTimestamp(),
        });

        transaction.set(notifRef, {
          teamId,
          recipientUid: adminUid,
          adminUid: schedData.adminUid || adminUid,
          type: 'TASK_REMINDER',
          title: 'Scheduled Task Reminder',
          message: `Scheduled task "${schedData.title || task.title}" is due for manual publication.`,
          targetType: 'SCHEDULED_TASK',
          targetId: task.id,
          read: false,
          actorName: 'System',
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      });
    } catch (err) {
      console.warn('Failed to process admin reminder transaction:', err);
    }
  }
}


