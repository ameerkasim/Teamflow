import {
  effectiveMemberRole,
  parseAccountStatus,
  parseSubmissionReviewStatus,
  parseTaskPriority,
  parseTaskStatus,
  timestampToMillis,
  type ApprovalHistory,
  type DailyUpdate,
  type PointAdjustment,
  type PointTransaction,
  type TaskAssignment,
  type TaskAttachment,
  type TaskItem,
  type TaskPriority,
  type TaskSubmission,
  type Team,
  type TeamMember,
} from '../types/models';
import {
  currentWeekStartMillis,
  isoToIstDayStartMillis,
  istDateString,
  isTaskOverdue,
  lastNDaysDates,
  monthStartMillis,
  parseIstDateTimeToMillis,
  shortDateLabel,
  shortDayLabel,
} from './istTime';

export interface DailyProductivityBreakdown {
  isoDate: string;
  dayLabel: string;
  assignedCount: number;
  inProgressCount: number;
  submittedCount: number;
  approvedCount: number;
  rejectedCount: number;
  dailyUpdatesCount: number;
  hoursLogged: number;
}

export interface ThirtyDayDailyProductivity {
  isoDate: string;
  shortDateLabel: string;
  completedCount: number;
  pendingCount: number;
}

export interface ThirtyDayProductivitySummary {
  days: ThirtyDayDailyProductivity[];
  totalCompleted: number;
  totalPending: number;
}

export interface MemberPerformanceSnapshot {
  memberUid: string;
  displayName: string;
  email: string;
  photoUrl?: string | null;
  role: string;
  accountStatus: string;
  assignedCount: number;
  submittedCount: number;
  approvedCount: number;
  rejectionCount: number;
  overdueCount: number;
  dailyUpdatesCount: number;
  totalHoursLogged: number;
  completionRatePercent: number;
  submissionRatePercent: number;
  onTimeRatePercent: number;
}

export interface TeamAnalyticsSnapshot {
  totalMembers: number;
  activeMembers: number;
  totalTasks: number;
  assignedCount: number;
  inProgressCount: number;
  submittedCount: number;
  approvedCount: number;
  rejectedCount: number;
  blockedCount: number;
  overdueCount: number;
  pendingApprovalCount: number;
  completionRatePercent: number;
}

export type LeaderboardPeriod = 'LIFETIME' | 'WEEKLY' | 'MONTHLY';

export const LEADERBOARD_PERIODS: { key: LeaderboardPeriod; label: string; subtitle: string }[] = [
  { key: 'LIFETIME', label: 'Lifetime', subtitle: 'All-time finalized points' },
  { key: 'WEEKLY', label: 'Weekly', subtitle: 'Current week (Mon–Sun IST)' },
  { key: 'MONTHLY', label: 'Monthly', subtitle: 'Current calendar month (IST)' },
];

export interface LeaderboardEntry {
  rank: number;
  memberUid: string;
  displayName: string;
  email: string;
  photoUrl?: string | null;
  totalPoints: number;
  autoPointsTotal: number;
  adjustmentDeltaTotal: number;
  approvedTasksCount: number;
}

export interface TaskCategorySummary {
  task: TaskItem;
  assignedAtMillis: number;
  deadlineAtMillis: number;
  maxAvailablePoints: number;
  totalAssignedMembers: number;
  submittedCount: number;
  pendingReviewCount: number;
  approvedCount: number;
  rejectedCount: number;
  totalFinalizedPointsEarned: number;
  assignments: TaskAssignment[];
}

export function round2(value: number): number {
  return Math.round(value * 100) / 100;
}

export function formatPoints(points: number): string {
  return `${round2(points).toFixed(2)} pts`;
}

export function formatMarkNumber(value: number): string {
  const r = round2(value);
  return Number.isInteger(r) ? String(r) : r.toFixed(2).replace(/\.?0+$/, '');
}

export function formatObtainedOverTotal(obtained: number | null | undefined, maxPoints: number): string {
  const totalStr = formatMarkNumber(Math.max(0, maxPoints));
  if (obtained === undefined || obtained === null || !Number.isFinite(obtained)) {
    return `Pending / ${totalStr} pts`;
  }
  return `${formatMarkNumber(Math.max(0, obtained))} / ${totalStr} pts`;
}

export function effectiveObtainedMarks(assignment: TaskAssignment): number | null {
  if (assignment.obtainedMarks !== undefined && assignment.obtainedMarks !== null) {
    return round2(assignment.obtainedMarks);
  }
  if (assignment.manualAdjustedPoints !== undefined && assignment.manualAdjustedPoints !== null) {
    return round2(assignment.manualAdjustedPoints);
  }
  if (assignment.approvalStatus === 'APPROVED') {
    return round2(assignment.finalPoints);
  }
  return null;
}

export function effectiveAssignedAtMillis(task: TaskItem): number {
  if (task.assignedAtMillis > 0) return task.assignedAtMillis;
  const createdMs = timestampToMillis(task.createdAt);
  if (createdMs > 0) return createdMs;
  const parsed = parseIstDateTimeToMillis(task.startDate, task.startTime || '09:00');
  return parsed ?? Date.now();
}

export function effectiveDeadlineAtMillis(task: TaskItem): number {
  if (task.deadlineAtMillis > 0) return task.deadlineAtMillis;
  const parsed = parseIstDateTimeToMillis(task.dueDate, task.dueTime || '18:00');
  if (parsed !== null) return parsed;
  return effectiveAssignedAtMillis(task) + 3_600_000 * 24;
}

export function effectiveTaskStartTime(task: Pick<TaskItem, 'startTime'>): string {
  const clean = (task.startTime || '').trim();
  return clean || '09:00';
}

export function effectiveAccessWindowExpiresAtMillis(task: TaskItem): number {
  const est = Number(task.estimatedHours ?? 0);
  if (!Number.isFinite(est) || est <= 0) return 0;
  if (task.accessWindowExpiresAtMillis && task.accessWindowExpiresAtMillis > 0) {
    return task.accessWindowExpiresAtMillis;
  }
  const startMillis =
    parseIstDateTimeToMillis(task.startDate, effectiveTaskStartTime(task)) ??
    effectiveAssignedAtMillis(task);
  return Math.round(startMillis + est * 3_600_000);
}

export function isTaskAccessWindowLockedForMember(
  task: TaskItem,
  assignment: Pick<TaskAssignment, 'approvalStatus' | 'submissionCount' | 'workStatus' | 'seen' | 'seenAtMillis'> | null | undefined,
  isPrivileged: boolean,
  nowMillis = Date.now()
): boolean {
  if (isPrivileged) return false;
  const status = parseTaskStatus(task.status);
  if (task.archived || status === 'APPROVED' || status === 'CANCELLED') return false;
  const expiresAt = effectiveAccessWindowExpiresAtMillis(task);
  if (expiresAt <= 0 || nowMillis <= expiresAt) return false;

  if (assignment) {
    if (
      assignment.approvalStatus === 'APPROVED' ||
      assignment.submissionCount > 0 ||
      assignment.workStatus === 'IN_PROGRESS' ||
      assignment.workStatus === 'SUBMITTED' ||
      assignment.workStatus === 'APPROVED'
    ) {
      return false;
    }
    const seenMs = Number(assignment.seenAtMillis ?? 0);
    if (assignment.seen && seenMs > 0 && seenMs <= expiresAt) {
      return false;
    }
  }
  return true;
}

const PRIORITY_RANK: Record<TaskPriority, number> = {
  LOW: 1,
  MEDIUM: 2,
  HIGH: 3,
  URGENT: 4,
};

function maxTaskPriority(a: TaskPriority, b: TaskPriority): TaskPriority {
  return PRIORITY_RANK[a] >= PRIORITY_RANK[b] ? a : b;
}

export interface EffectivePriorityResult {
  effectivePriority: TaskPriority;
  manualPriority: TaskPriority;
  escalated: boolean;
  escalationReason?: string;
}

export function effectiveTaskPriority(
  task: TaskItem,
  nowMillis = Date.now()
): EffectivePriorityResult {
  const manualPriority = parseTaskPriority(task.manualPriority || task.priority);
  const storedPriority = parseTaskPriority(task.priority);
  const basePriority = maxTaskPriority(manualPriority, storedPriority);
  const status = parseTaskStatus(task.status);
  if (task.archived || status === 'APPROVED' || status === 'CANCELLED') {
    return { effectivePriority: basePriority, manualPriority, escalated: false };
  }

  const assignedMs = effectiveAssignedAtMillis(task);
  const deadlineMs = effectiveDeadlineAtMillis(task);
  const todayIst = istDateString(nowMillis);
  const assignedDayIst = istDateString(assignedMs);
  const todayDayStart = isoToIstDayStartMillis(todayIst) ?? 0;
  const assignedDayStart = isoToIstDayStartMillis(assignedDayIst) ?? 0;
  const elapsedDaysIst = Math.max(0, Math.floor((todayDayStart - assignedDayStart) / 86_400_000));
  const hoursRemaining = (deadlineMs - nowMillis) / 3_600_000;
  const totalWindow = Math.max(1, deadlineMs - assignedMs);
  const progressRatio = Math.max(0, (nowMillis - assignedMs) / totalWindow);

  let computed: TaskPriority = basePriority;
  let reason: string | undefined;

  if (nowMillis > deadlineMs) {
    computed = 'URGENT';
    reason = 'Overdue deadline';
  } else if (task.dueDate === todayIst || (hoursRemaining > 0 && hoursRemaining <= 4)) {
    computed = maxTaskPriority(basePriority, 'URGENT');
    reason = task.dueDate === todayIst ? 'Due today (IST)' : 'Due within 4 hours';
  } else if (progressRatio >= 0.7 || (hoursRemaining > 0 && hoursRemaining <= 24)) {
    computed = maxTaskPriority(basePriority, 'HIGH');
    reason = 'Approaching deadline';
  } else if (elapsedDaysIst >= 1 || progressRatio >= 0.35) {
    computed = maxTaskPriority(basePriority, 'MEDIUM');
    reason = 'Aging active task';
  }

  const effectivePriority = maxTaskPriority(basePriority, computed);
  const escalated = PRIORITY_RANK[effectivePriority] > PRIORITY_RANK[manualPriority];
  return {
    effectivePriority,
    manualPriority,
    escalated,
    escalationReason: escalated ? reason : undefined,
  };
}

export function calculateMaxPoints(assignedAtMillis: number, deadlineAtMillis: number): number {
  if (deadlineAtMillis <= assignedAtMillis) return 0;
  const totalHours = (deadlineAtMillis - assignedAtMillis) / 3_600_000;
  return round2(Math.max(0, totalHours / 2.0));
}

export function effectiveMaxPoints(task: TaskItem): number {
  if (task.maxPoints > 0) return round2(task.maxPoints);
  return calculateMaxPoints(effectiveAssignedAtMillis(task), effectiveDeadlineAtMillis(task));
}

export function calculateAutoEarnedPoints(
  assignedAtMillis: number,
  deadlineAtMillis: number,
  firstValidSubmissionAtMillis: number
): number {
  if (firstValidSubmissionAtMillis <= 0) return 0;
  if (deadlineAtMillis <= assignedAtMillis) return 0;
  if (firstValidSubmissionAtMillis >= deadlineAtMillis) return 0;
  const maxPts = calculateMaxPoints(assignedAtMillis, deadlineAtMillis);
  const effectiveSubmission = Math.max(assignedAtMillis, firstValidSubmissionAtMillis);
  const hoursTaken = (effectiveSubmission - assignedAtMillis) / 3_600_000;
  return round2(Math.max(0, maxPts - hoursTaken * 0.5));
}

export function effectivePointsForTransaction(tx: PointTransaction): number {
  return round2(Math.max(0, tx.finalPoints));
}

export function computeTeamAnalytics(
  members: TeamMember[],
  tasks: TaskItem[],
  nowMillis = Date.now()
): TeamAnalyticsSnapshot {
  const activeTasks = tasks.filter((t) => !t.archived);
  const totalMembers = members.length;
  const activeMembers = members.filter((m) => parseAccountStatus(m.accountStatus) === 'ACTIVE').length;
  const assignedCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'ASSIGNED').length;
  const inProgressCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'IN_PROGRESS').length;
  const submittedCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'SUBMITTED').length;
  const approvedCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length;
  const rejectedCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'REJECTED').length;
  const blockedCount = activeTasks.filter((t) => parseTaskStatus(t.status) === 'BLOCKED').length;
  const overdueCount = activeTasks.filter((t) => isTaskOverdue(t, nowMillis)).length;
  const nonCancelledCount = activeTasks.filter((t) => parseTaskStatus(t.status) !== 'CANCELLED').length;
  const completionRate =
    nonCancelledCount > 0 ? Math.round((approvedCount * 100) / nonCancelledCount) : 0;

  return {
    totalMembers,
    activeMembers,
    totalTasks: activeTasks.length,
    assignedCount,
    inProgressCount,
    submittedCount,
    approvedCount,
    rejectedCount,
    blockedCount,
    overdueCount,
    pendingApprovalCount: submittedCount,
    completionRatePercent: completionRate,
  };
}

export function computeMemberPerformance(
  members: TeamMember[],
  tasks: TaskItem[],
  dailyUpdates: DailyUpdate[],
  approvalHistory: ApprovalHistory[],
  nowMillis = Date.now()
): MemberPerformanceSnapshot[] {
  const activeTasks = tasks.filter((t) => !t.archived);
  return members.map((member) => {
    const memberTasks = activeTasks.filter((t) => t.assigneeUids.includes(member.uid));
    const assignedCount = memberTasks.length;
    const submittedCount = memberTasks.filter((t) => {
      const s = parseTaskStatus(t.status);
      return s === 'SUBMITTED' || s === 'APPROVED' || s === 'REJECTED';
    }).length;
    const approvedTasks = memberTasks.filter((t) => parseTaskStatus(t.status) === 'APPROVED');
    const approvedCount = approvedTasks.length;
    const rejectionCount = approvalHistory.filter(
      (h) => h.memberUid === member.uid && h.decision === 'REJECTED'
    ).length;
    const overdueCount = memberTasks.filter((t) => isTaskOverdue(t, nowMillis)).length;
    const memberUpdates = dailyUpdates.filter((u) => u.memberUid === member.uid);
    const taskHours = memberTasks.reduce((acc, t) => acc + (t.loggedHours || 0), 0);
    const updateHours = memberUpdates.reduce((acc, u) => acc + (u.hoursWorked || 0), 0);
    const totalHours = Math.max(taskHours, updateHours);

    const onTimeApproved = approvedTasks.filter((task) => {
      const deadline = parseIstDateTimeToMillis(task.dueDate, task.dueTime || '18:00');
      const approvedMillis = timestampToMillis(task.approvedAt);
      if (!approvedMillis || deadline === null) return true;
      return approvedMillis <= deadline;
    }).length;

    const nonCancelled = memberTasks.filter((t) => parseTaskStatus(t.status) !== 'CANCELLED').length;
    const completionRate = nonCancelled > 0 ? Math.round((approvedCount * 100) / nonCancelled) : 0;
    const submissionRate = nonCancelled > 0 ? Math.round((submittedCount * 100) / nonCancelled) : 0;
    const onTimeRate = approvedCount > 0 ? Math.round((onTimeApproved * 100) / approvedCount) : 100;

    return {
      memberUid: member.uid,
      displayName: member.displayName || member.email,
      email: member.email,
      photoUrl: member.photoUrl,
      role: member.role,
      accountStatus: member.accountStatus,
      assignedCount,
      submittedCount,
      approvedCount,
      rejectionCount,
      overdueCount,
      dailyUpdatesCount: memberUpdates.length,
      totalHoursLogged: totalHours,
      completionRatePercent: completionRate,
      submissionRatePercent: submissionRate,
      onTimeRatePercent: onTimeRate,
    };
  });
}

export function computeWeeklyBreakdowns(
  weekDates: string[],
  tasks: TaskItem[],
  dailyUpdates: DailyUpdate[]
): DailyProductivityBreakdown[] {
  const activeTasks = tasks.filter((t) => !t.archived);
  return weekDates.map((iso) => {
    const dueOnDay = activeTasks.filter((t) => t.dueDate === iso);
    const updatesOnDay = dailyUpdates.filter((u) => u.date === iso);
    return {
      isoDate: iso,
      dayLabel: shortDayLabel(iso),
      assignedCount: dueOnDay.filter((t) => parseTaskStatus(t.status) === 'ASSIGNED').length,
      inProgressCount: dueOnDay.filter((t) => parseTaskStatus(t.status) === 'IN_PROGRESS').length,
      submittedCount: dueOnDay.filter((t) => parseTaskStatus(t.status) === 'SUBMITTED').length,
      approvedCount: dueOnDay.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length,
      rejectedCount: dueOnDay.filter((t) => parseTaskStatus(t.status) === 'REJECTED').length,
      dailyUpdatesCount: updatesOnDay.length,
      hoursLogged: updatesOnDay.reduce((acc, u) => acc + (u.hoursWorked || 0), 0),
    };
  });
}

export function computeLast30DaysProductivity(
  tasks: TaskItem[],
  daysCount = 30,
  nowMillis = Date.now()
): ThirtyDayProductivitySummary {
  const dates = lastNDaysDates(daysCount, nowMillis);
  const activeTasks = tasks.filter((t) => !t.archived && parseTaskStatus(t.status) !== 'CANCELLED');
  const completedStatuses = new Set(['APPROVED', 'SUBMITTED']);

  const days: ThirtyDayDailyProductivity[] = dates.map((iso) => {
    const completed = activeTasks.filter((t) => {
      if (!completedStatuses.has(parseTaskStatus(t.status))) return false;
      const activityMillis =
        timestampToMillis(t.approvedAt) ||
        timestampToMillis(t.updatedAt) ||
        timestampToMillis(t.createdAt);
      const bucketDate =
        activityMillis > 0 ? isoFromMillis(activityMillis) : t.dueDate || t.startDate;
      return bucketDate === iso;
    }).length;

    const pending = activeTasks.filter((t) => {
      if (completedStatuses.has(parseTaskStatus(t.status))) return false;
      const createdMillis = timestampToMillis(t.createdAt);
      const bucketDate = t.dueDate || t.startDate || (createdMillis > 0 ? isoFromMillis(createdMillis) : '');
      return bucketDate === iso;
    }).length;

    return {
      isoDate: iso,
      shortDateLabel: shortDateLabel(iso),
      completedCount: completed,
      pendingCount: pending,
    };
  });

  return {
    days,
    totalCompleted: days.reduce((s, d) => s + d.completedCount, 0),
    totalPending: days.reduce((s, d) => s + d.pendingCount, 0),
  };
}

function isoFromMillis(ms: number): string {
  const d = new Date(ms + (5 * 60 + 30) * 60_000);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

export function buildEffectiveAssignmentsForTask(
  task: TaskItem,
  storedAssignments: TaskAssignment[],
  members: TeamMember[],
  submissions: TaskSubmission[],
  attachments: TaskAttachment[]
): TaskAssignment[] {
  const taskStored = storedAssignments.filter(
    (a) => a.taskId === task.id && a.assignmentStatus !== 'REMOVED'
  );
  const byMember = new Map<string, TaskAssignment>();
  taskStored.forEach((a) => byMember.set(a.memberUid, a));

  const assignedMillis = effectiveAssignedAtMillis(task);
  const deadlineMillis = effectiveDeadlineAtMillis(task);
  const maxPts = effectiveMaxPoints(task);
  const membersMap = new Map(members.map((m) => [m.uid, m]));

  const uids = new Set<string>(task.assigneeUids);
  taskStored.forEach((a) => uids.add(a.memberUid));

  const result: TaskAssignment[] = [];
  uids.forEach((uid) => {
    const existing = byMember.get(uid);
    const member = membersMap.get(uid);
    const idx = task.assigneeUids.indexOf(uid);
    const fallbackName =
      member?.displayName?.trim() ||
      (idx >= 0 ? task.assigneeNames[idx] : undefined) ||
      existing?.memberName ||
      'Team Member';

    const memberSubs = submissions
      .filter((s) => s.taskId === task.id && s.memberUid === uid)
      .sort((a, b) => a.revisionNumber - b.revisionNumber);
    const firstSubMillis =
      memberSubs
        .map((s) => (s.submittedAtMillis > 0 ? s.submittedAtMillis : timestampToMillis(s.createdAt)))
        .filter((t) => t > 0)
        .sort((a, b) => a - b)[0] ||
      existing?.firstSubmittedAtMillis ||
      0;
    const latestSub = memberSubs[memberSubs.length - 1];
    const lastSubMillis =
      (latestSub
        ? latestSub.submittedAtMillis > 0
          ? latestSub.submittedAtMillis
          : timestampToMillis(latestSub.createdAt)
        : 0) ||
      existing?.lastSubmittedAtMillis ||
      firstSubMillis;

    const subCount = Math.max(memberSubs.length, existing?.submissionCount || 0);
    const memberProofCount = Math.max(
      attachments.filter((att) => att.taskId === task.id && att.uploaderUid === uid).length,
      existing?.proofCount || 0
    );

    const computedAuto =
      (existing?.autoPoints || 0) > 0
        ? existing!.autoPoints
        : firstSubMillis > 0
          ? calculateAutoEarnedPoints(assignedMillis, deadlineMillis, firstSubMillis)
          : 0;

    const approvalSt =
      existing?.approvalStatus && existing.approvalStatus !== 'NOT_SUBMITTED'
        ? existing.approvalStatus
        : latestSub
          ? parseSubmissionReviewStatus(latestSub.reviewStatus)
          : parseTaskStatus(task.status) === 'APPROVED' && uids.size === 1
            ? 'APPROVED'
            : parseTaskStatus(task.status) === 'REJECTED' && uids.size === 1
              ? 'REJECTED'
              : 'NOT_SUBMITTED';

    const workSt =
      existing?.workStatus && existing.workStatus !== 'NOT_STARTED'
        ? existing.workStatus
        : approvalSt === 'APPROVED'
          ? 'APPROVED'
          : approvalSt === 'REJECTED' || approvalSt === 'CHANGES_REQUESTED'
            ? 'REJECTED'
            : subCount > 0
              ? 'SUBMITTED'
              : uids.size === 1
                ? parseTaskStatus(task.status) === 'ASSIGNED'
                  ? 'NOT_STARTED'
                  : task.status
                : 'NOT_STARTED';

    const effectiveFinal =
      existing && existing.finalPoints > 0
        ? existing.finalPoints
        : approvalSt === 'APPROVED'
          ? existing?.manualAdjustedPoints ?? computedAuto
          : 0;

    const timeTaken =
      existing && existing.timeTakenMillis > 0
        ? existing.timeTakenMillis
        : firstSubMillis > assignedMillis
          ? firstSubMillis - assignedMillis
          : 0;

    result.push({
      id: existing?.id || `${task.id}_${uid}`,
      teamId: task.teamId,
      taskId: task.id,
      taskTitle: task.title,
      adminUid: task.adminUid,
      memberUid: uid,
      memberName: fallbackName,
      memberEmail: member?.email || existing?.memberEmail || null,
      assignmentStatus: 'ASSIGNED',
      workStatus: workSt,
      progressPercent: existing?.progressPercent ?? latestSub?.progressPercent ?? (uids.size === 1 ? task.progressPercent : 0),
      loggedHours: existing?.loggedHours ?? latestSub?.hoursSpent ?? (uids.size === 1 ? task.loggedHours : 0),
      submissionStatus:
        existing?.submissionStatus && existing.submissionStatus !== 'NOT_SUBMITTED'
          ? existing.submissionStatus
          : subCount > 1
            ? 'RESUBMITTED'
            : subCount === 1
              ? 'SUBMITTED'
              : 'NOT_SUBMITTED',
      submissionCount: subCount,
      latestSubmissionId: latestSub?.id || existing?.latestSubmissionId || null,
      latestSubmissionSummary: latestSub?.workCompleted || existing?.latestSubmissionSummary || null,
      blockerReason: existing?.blockerReason || null,
      assignedAtMillis: assignedMillis,
      deadlineAtMillis: deadlineMillis,
      firstSubmittedAt: existing?.firstSubmittedAt ?? null,
      firstSubmittedAtMillis: firstSubMillis,
      lastSubmittedAt: existing?.lastSubmittedAt ?? null,
      lastSubmittedAtMillis: lastSubMillis,
      timeTakenMillis: timeTaken,
      maxPoints: maxPts,
      autoPoints: round2(computedAuto),
      obtainedMarks: existing?.obtainedMarks ?? latestSub?.obtainedMarks ?? null,
      manualAdjustedPoints: existing?.manualAdjustedPoints ?? null,
      finalPoints: round2(effectiveFinal),
      adjustmentReason: existing?.adjustmentReason ?? null,
      adjustedByUid: existing?.adjustedByUid ?? null,
      adjustedByName: existing?.adjustedByName ?? null,
      adjustedAtMillis: existing?.adjustedAtMillis ?? null,
      approvalStatus: approvalSt,
      latestFeedback: existing?.latestFeedback ?? latestSub?.reviewFeedback ?? null,
      reviewedByUid: existing?.reviewedByUid ?? latestSub?.reviewedByUid ?? null,
      reviewedByName: existing?.reviewedByName ?? latestSub?.reviewedByName ?? null,
      reviewedAtMillis: existing?.reviewedAtMillis ?? null,
      proofStatus: memberProofCount > 0 ? 'UPLOADED' : 'NONE',
      proofCount: memberProofCount,
      seen: Boolean(existing?.seen),
      seenAt: existing?.seenAt ?? null,
      seenAtMillis: Number(existing?.seenAtMillis ?? 0),
      createdAt: existing?.createdAt ?? null,
      updatedAt: existing?.updatedAt ?? null,
    });
  });

  return result.sort((a, b) => a.memberName.toLowerCase().localeCompare(b.memberName.toLowerCase()));
}

export function effectiveSeenAtMillis(assignment: TaskAssignment): number {
  if (assignment.seenAtMillis > 0) return assignment.seenAtMillis;
  return timestampToMillis(assignment.seenAt);
}

export function hasSubmittedWork(assignment: TaskAssignment): boolean {
  return (
    assignment.submissionCount > 0 ||
    assignment.submissionStatus !== 'NOT_SUBMITTED' ||
    assignment.workStatus === 'SUBMITTED' ||
    assignment.workStatus === 'APPROVED' ||
    assignment.approvalStatus.toUpperCase() === 'PENDING' ||
    assignment.approvalStatus.toUpperCase() === 'APPROVED' ||
    assignment.approvalStatus.toUpperCase() === 'REJECTED' ||
    assignment.approvalStatus.toUpperCase() === 'CHANGES_REQUESTED'
  );
}

export function effectiveSeenStatus(assignment: TaskAssignment): 'NOT_SEEN' | 'SEEN' | 'SUBMITTED' {
  if (hasSubmittedWork(assignment)) return 'SUBMITTED';
  if (assignment.seen || effectiveSeenAtMillis(assignment) > 0) return 'SEEN';
  return 'NOT_SEEN';
}

export interface TaskSeenSummary {
  totalAssignees: number;
  seenCount: number;
  submittedCount: number;
  notSeenCount: number;
  viewedOrSubmittedCount: number;
  ownerBadgeText: string;
}

export function summarizeTaskSeen(
  task: TaskItem,
  storedAssignments: TaskAssignment[],
  members: TeamMember[] = [],
  submissions: TaskSubmission[] = [],
  attachments: TaskAttachment[] = []
): TaskSeenSummary {
  const effective = buildEffectiveAssignmentsForTask(
    task,
    storedAssignments,
    members,
    submissions,
    attachments
  );
  let seenCount = 0;
  let submittedCount = 0;
  let notSeenCount = 0;

  effective.forEach((a) => {
    const st = effectiveSeenStatus(a);
    if (st === 'SEEN') seenCount++;
    else if (st === 'SUBMITTED') submittedCount++;
    else notSeenCount++;
  });

  const viewedOrSubmittedCount = seenCount + submittedCount;
  const totalAssignees = effective.length;

  let ownerBadgeText = 'Not Seen (0/' + totalAssignees + ')';
  if (totalAssignees <= 0) {
    ownerBadgeText = 'No Assignees';
  } else if (submittedCount === totalAssignees) {
    ownerBadgeText = `Submitted (${submittedCount}/${totalAssignees})`;
  } else if (notSeenCount === 0 && submittedCount > 0) {
    ownerBadgeText = `Seen ${totalAssignees}/${totalAssignees} • ${submittedCount} Sub`;
  } else if (notSeenCount === 0) {
    ownerBadgeText = `All Seen (${totalAssignees}/${totalAssignees})`;
  } else if (viewedOrSubmittedCount === 0) {
    ownerBadgeText = `Not Seen (0/${totalAssignees})`;
  } else {
    ownerBadgeText = `Seen ${viewedOrSubmittedCount}/${totalAssignees}`;
  }

  return {
    totalAssignees,
    seenCount,
    submittedCount,
    notSeenCount,
    viewedOrSubmittedCount,
    ownerBadgeText,
  };
}

export function computeTaskCategorySummaries(
  tasks: TaskItem[],
  storedAssignments: TaskAssignment[],
  submissions: TaskSubmission[],
  attachments: TaskAttachment[],
  members: TeamMember[],
  pointTransactions: PointTransaction[]
): TaskCategorySummary[] {
  const txByTask = new Map<string, PointTransaction[]>();
  pointTransactions.forEach((tx) => {
    const arr = txByTask.get(tx.taskId) || [];
    arr.push(tx);
    txByTask.set(tx.taskId, arr);
  });

  return tasks
    .filter((t) => !t.archived)
    .map((task) => {
      const assigned = effectiveAssignedAtMillis(task);
      const deadline = effectiveDeadlineAtMillis(task);
      const maxPts = effectiveMaxPoints(task);
      const txList = txByTask.get(task.id) || [];
      const txByMember = new Map(txList.map((tx) => [tx.memberUid, tx]));

      const rawAssignments = buildEffectiveAssignmentsForTask(
        task,
        storedAssignments,
        members,
        submissions,
        attachments
      ).map((a) => {
        const tx = txByMember.get(a.memberUid);
        if (!tx) return a;
        return {
          ...a,
          autoPoints: Math.max(a.autoPoints, tx.autoPoints),
          manualAdjustedPoints: tx.manualAdjustedPoints ?? a.manualAdjustedPoints,
          finalPoints: effectivePointsForTransaction(tx),
          adjustmentReason: tx.adjustmentReason ?? a.adjustmentReason,
          approvalStatus: 'APPROVED',
          workStatus: 'APPROVED',
        };
      });

      const submittedCnt = rawAssignments.filter((a) => a.submissionCount > 0).length;
      const pendingCnt = rawAssignments.filter((a) => a.approvalStatus === 'PENDING').length;
      const approvedCnt = rawAssignments.filter((a) => a.approvalStatus === 'APPROVED').length;
      const rejectedCnt = rawAssignments.filter(
        (a) => a.approvalStatus === 'REJECTED' || a.approvalStatus === 'CHANGES_REQUESTED'
      ).length;
      const totalEarned = round2(
        txList.length > 0
          ? txList.reduce((acc, tx) => acc + effectivePointsForTransaction(tx), 0)
          : rawAssignments
              .filter((a) => a.approvalStatus === 'APPROVED')
              .reduce((acc, a) => acc + a.finalPoints, 0)
      );

      return {
        task,
        assignedAtMillis: assigned,
        deadlineAtMillis: deadline,
        maxAvailablePoints: maxPts,
        totalAssignedMembers: rawAssignments.length,
        submittedCount: submittedCnt,
        pendingReviewCount: pendingCnt,
        approvedCount: approvedCnt,
        rejectedCount: rejectedCnt,
        totalFinalizedPointsEarned: totalEarned,
        assignments: rawAssignments,
      };
    });
}

export function computeLeaderboard(
  period: LeaderboardPeriod,
  transactions: PointTransaction[],
  members: TeamMember[],
  team?: Team | null,
  nowMillis = Date.now(),
  pointAdjustments: PointAdjustment[] = []
): LeaderboardEntry[] {
  const startMillis =
    period === 'LIFETIME'
      ? 0
      : period === 'WEEKLY'
        ? currentWeekStartMillis(nowMillis)
        : monthStartMillis(nowMillis);

  const scopedTx = transactions.filter(
    (tx) => period === 'LIFETIME' || tx.awardedAtMillis >= startMillis
  );
  const scopedManualAdj = pointAdjustments.filter((adj) => {
    const isLeaderboardManual =
      adj.adjustmentType === 'LEADERBOARD_MANUAL' || adj.taskId === 'LEADERBOARD_MANUAL';
    if (!isLeaderboardManual) return false;
    if (period === 'LIFETIME') return true;
    const ms = timestampToMillis(adj.createdAt);
    return ms <= 0 || ms >= startMillis;
  });

  // Only ACTIVE members with MEMBER role are eligible (Owner/Admin and Deactivated excluded)
  const eligibleMembers = members.filter((m) => {
    if (parseAccountStatus(m.accountStatus) !== 'ACTIVE') return false;
    const role = team ? effectiveMemberRole(m, team) : m.role;
    return role === 'MEMBER';
  });

  const grouped = new Map<string, PointTransaction[]>();
  scopedTx.forEach((tx) => {
    const arr = grouped.get(tx.memberUid) || [];
    arr.push(tx);
    grouped.set(tx.memberUid, arr);
  });

  const manualAdjByMember = new Map<string, number>();
  scopedManualAdj.forEach((adj) => {
    const delta =
      typeof adj.deltaPoints === 'number' && Number.isFinite(adj.deltaPoints)
        ? adj.deltaPoints
        : Number(adj.adjustedPoints ?? 0) - Number(adj.previousPoints ?? 0);
    manualAdjByMember.set(adj.memberUid, round2((manualAdjByMember.get(adj.memberUid) || 0) + delta));
  });

  const rawEntries: LeaderboardEntry[] = eligibleMembers.map((member) => {
    const memberTxs = grouped.get(member.uid) || [];
    const txTotal = memberTxs.reduce((acc, tx) => acc + effectivePointsForTransaction(tx), 0);
    const autoTotal = round2(memberTxs.reduce((acc, tx) => acc + tx.autoPoints, 0));
    const txAdjDelta = memberTxs.reduce(
      (acc, tx) => acc + (effectivePointsForTransaction(tx) - tx.autoPoints),
      0
    );
    const manualDelta = manualAdjByMember.get(member.uid) || 0;
    const totalPts = round2(Math.max(0, txTotal + manualDelta));
    const adjDelta = round2(txAdjDelta + manualDelta);
    return {
      rank: 0,
      memberUid: member.uid,
      displayName: member.displayName || member.email,
      email: member.email,
      photoUrl: member.photoUrl,
      totalPoints: totalPts,
      autoPointsTotal: autoTotal,
      adjustmentDeltaTotal: adjDelta,
      approvedTasksCount: memberTxs.length,
    };
  });

  rawEntries.sort((a, b) => {
    if (b.totalPoints !== a.totalPoints) return b.totalPoints - a.totalPoints;
    if (b.approvedTasksCount !== a.approvedTasksCount) return b.approvedTasksCount - a.approvedTasksCount;
    return a.displayName.toLowerCase().localeCompare(b.displayName.toLowerCase());
  });

  return rawEntries.map((entry, idx) => ({ ...entry, rank: idx + 1 }));
}

export const DEPARTMENT_OPTIONS: readonly string[] = [
  'CSE',
  'ECE',
  'MECH',
  'CIVIL',
  'AI&DS',
  'IT',
  'EEE',
];

export const ACADEMIC_YEAR_OPTIONS: readonly string[] = [
  '1st Year',
  '2nd Year',
  '3rd Year',
  '4th Year',
  'Faculty / Staff',
  'Admin / Coordinator',
];

function isYearOptionValue(value: string): boolean {
  const norm = value.trim().toLowerCase();
  if (!norm) return false;
  if (ACADEMIC_YEAR_OPTIONS.some((opt) => opt.toLowerCase() === norm)) return true;
  return /^(1st|2nd|3rd|4th)\s*year$/.test(norm);
}

export function extractYearFromSkills(skills: readonly string[] | null | undefined): string {
  if (!skills || skills.length === 0) return '';
  for (const raw of skills) {
    const trimmed = raw.trim();
    if (!trimmed) continue;
    const matched = ACADEMIC_YEAR_OPTIONS.find((opt) => opt.toLowerCase() === trimmed.toLowerCase());
    if (matched) return matched;
    if (/^(1st|2nd|3rd|4th)\s*year$/i.test(trimmed)) return trimmed;
  }
  return '';
}

export function mergeYearIntoSkills(
  selectedYear: string,
  existingSkills: readonly string[] | null | undefined
): string[] {
  const cleanYear = selectedYear.trim();
  const preserved = (existingSkills || [])
    .map((s) => s.trim())
    .filter((s) => s.length > 0 && !isYearOptionValue(s));
  const combined = cleanYear ? [cleanYear, ...preserved] : preserved;
  return Array.from(new Set(combined)).slice(0, 15);
}

export interface TaskStatusBarPoint {
  stageKey: 'ASSIGNED' | 'IN_PROGRESS' | 'SUBMITTED' | 'APPROVED';
  label: string;
  count: number;
  percentOfActive: number;
  loggedHours: number;
  estimatedHours: number;
}

export interface TaskStatusBarSummary {
  bars: TaskStatusBarPoint[];
  totalActiveTasks: number;
  overallCompletionPercent: number;
  maxCount: number;
}

export function computeTaskStatusBarData(
  tasks: TaskItem[],
  memberUid?: string | null
): TaskStatusBarSummary {
  const scoped = tasks.filter((t) => {
    if (t.archived) return false;
    if (parseTaskStatus(t.status) === 'CANCELLED') return false;
    if (memberUid) return t.assigneeUids.includes(memberUid);
    return true;
  });

  const stages: { stageKey: TaskStatusBarPoint['stageKey']; label: string }[] = [
    { stageKey: 'ASSIGNED', label: 'Assigned' },
    { stageKey: 'IN_PROGRESS', label: 'In Progress' },
    { stageKey: 'SUBMITTED', label: 'Submitted' },
    { stageKey: 'APPROVED', label: 'Approved' },
  ];

  const total = scoped.length;
  const bars: TaskStatusBarPoint[] = stages.map((stage) => {
    const group = scoped.filter((t) => parseTaskStatus(t.status) === stage.stageKey);
    const count = group.length;
    const percentOfActive = total > 0 ? Math.min(100, Math.round((count * 100) / total)) : 0;
    return {
      stageKey: stage.stageKey,
      label: stage.label,
      count,
      percentOfActive,
      loggedHours: round2(group.reduce((acc, t) => acc + (t.loggedHours || 0), 0)),
      estimatedHours: round2(group.reduce((acc, t) => acc + (t.estimatedHours || 0), 0)),
    };
  });

  const approvedCount = scoped.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length;
  const overallCompletionPercent = total > 0 ? Math.round((approvedCount * 100) / total) : 0;
  const maxCount = bars.reduce((maxVal, b) => Math.max(maxVal, b.count), 0);

  return {
    bars,
    totalActiveTasks: total,
    overallCompletionPercent,
    maxCount,
  };
}

