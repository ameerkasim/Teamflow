import type { Timestamp } from 'firebase/firestore';

export type MemberRole = 'OWNER' | 'ADMIN' | 'MEMBER';
export type WorkspaceType = 'COLLEGE' | 'CLASS';
export type ReportFormat = 'PDF' | 'DOCX' | 'XLSX';
export type AccountStatus = 'ACTIVE' | 'DEACTIVATED';
export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'REVOKED' | 'EXPIRED';
export type JoinRequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED';
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';
export type TaskStatus =
  | 'ASSIGNED'
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'BLOCKED'
  | 'CANCELLED';
export type SubmissionReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CHANGES_REQUESTED';
export type DailyUpdateApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type AssignmentStatus = 'ASSIGNED' | 'REMOVED';
export type AssignmentWorkStatus =
  | 'NOT_STARTED'
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'BLOCKED';
export type AssignmentSubmissionStatus = 'NOT_SUBMITTED' | 'SUBMITTED' | 'RESUBMITTED';
export type AssignmentProofStatus = 'NONE' | 'UPLOADED';
export type AnnouncementPriority = 'NORMAL' | 'IMPORTANT' | 'URGENT';
export type ReportType =
  | 'DAILY_TEAM'
  | 'WEEKLY_TEAM'
  | 'INDIVIDUAL_MEMBER'
  | 'MONTHLY_TEAM'
  | 'CUSTOM_RANGE'
  | 'TASK_SUMMARY'
  | 'TEAM_PERFORMANCE';

export const MEMBER_ROLE_LABELS: Record<MemberRole, string> = {
  OWNER: 'Owner',
  ADMIN: 'Admin',
  MEMBER: 'Member',
};

export const WORKSPACE_TYPE_LABELS: Record<WorkspaceType, string> = {
  COLLEGE: 'College Workspace',
  CLASS: 'Class Workspace',
};

export const TASK_PRIORITY_LABELS: Record<TaskPriority, string> = {
  LOW: 'Low',
  MEDIUM: 'Medium',
  HIGH: 'High',
  URGENT: 'Urgent',
};

export const TASK_PRIORITY_WEIGHTS: Record<TaskPriority, number> = {
  LOW: 1,
  MEDIUM: 2,
  HIGH: 3,
  URGENT: 4,
};

export const TASK_STATUS_LABELS: Record<TaskStatus, string> = {
  ASSIGNED: 'Assigned',
  IN_PROGRESS: 'In Progress',
  SUBMITTED: 'Submitted',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  BLOCKED: 'Blocked',
  CANCELLED: 'Cancelled',
};

export const REVIEW_STATUS_LABELS: Record<SubmissionReviewStatus, string> = {
  PENDING: 'Pending Review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  CHANGES_REQUESTED: 'Changes Requested',
};

export const REPORT_TYPE_LABELS: Record<ReportType, string> = {
  DAILY_TEAM: 'Daily Team',
  WEEKLY_TEAM: 'Weekly Team',
  INDIVIDUAL_MEMBER: 'Individual Member',
  MONTHLY_TEAM: 'Monthly Team',
  CUSTOM_RANGE: 'Custom Range',
  TASK_SUMMARY: 'Task Report',
  TEAM_PERFORMANCE: 'Team Performance',
};

export interface UserProfile {
  userId: string;
  displayName: string;
  email: string;
  photoUrl?: string | null;
  photoStoragePath?: string | null;
  photoMimeType?: string | null;
  photoSizeBytes?: number;
  photoUpdatedAtMillis?: number;
  phone?: string | null;
  jobTitle?: string | null;
  bio?: string | null;
  skills: string[];
  activeTeamId?: string | null;
  timezone: string;
  notificationsEnabled: boolean;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface AiCriterion {
  id: string;
  title: string;
  maxMarks: number;
}

export interface ReferenceDocRef {
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  storagePath: string;
  downloadUrl: string;
}

export interface AiEvaluationConfig {
  enabled: boolean;
  objective?: string;
  expectedOutcome?: string;
  instructions?: string;
  importantNotes?: string;
  maxScore?: number;
  requiredDeliverables?: string[];
  criteria?: AiCriterion[];
  referenceDocs?: ReferenceDocRef[];
  referenceDocUrls?: string[];
}

export interface AiCriterionScore {
  criterionId: string;
  title: string;
  awardedMarks: number;
  maxMarks: number;
  rationale: string;
}

export interface TaskAiEvaluation {
  id: string;
  teamId: string;
  taskId: string;
  submissionId: string;
  memberUid: string;
  memberName: string;
  assigneeUids: string[];
  status: 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED';
  overallScore: number;
  maxScore: number;
  criterionScores?: AiCriterionScore[];
  strengths?: string[];
  missingRequirements?: string[];
  improvementSuggestions?: string[];
  observedEvidence?: string[];
  assumptionsOrUncertainties?: string[];
  inspectedAttachments?: string[];
  skippedAttachments?: string[];
  summary: string;
  confidence?: 'HIGH' | 'MEDIUM' | 'LOW';
  model?: string;
  evaluatedAtMillis?: number;
  errorMessage?: string;
  adminDecision?: 'PENDING' | 'ACCEPTED' | 'OVERRIDDEN' | 'REJECTED';
  adminOverrideScore?: number | null;
  adminPublicComment?: string;
  releasedToMember: boolean;
  reviewedByUid?: string | null;
  reviewedByName?: string | null;
  reviewedAtMillis?: number | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface AdminAiReviewNote {
  id: string;
  teamId: string;
  taskId: string;
  evaluationId: string;
  authorUid: string;
  authorName: string;
  note: string;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface Team {
  id: string;
  name: string;
  description?: string | null;
  workspaceType?: WorkspaceType | string;
  timezone: string;
  adminUid: string;
  adminEmail: string;
  ownerUid?: string | null;
  ownerEmail?: string | null;
  adminUids: string[];
  pendingAdminEmails: string[];
  memberUids: string[];
  memberEmails: string[];
  weeklyTargetHours: number;
  allowSelfRevision: boolean;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface WorkspaceSharedFile {
  id: string;
  teamId: string;
  adminUid: string;
  uploaderUid: string;
  uploaderName: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  storagePath: string;
  downloadUrl: string;
  description?: string | null;
  workspaceType?: WorkspaceType | string | null;
  createdAt?: Timestamp | Date | null;
}

export interface WorkPreviewItem {
  id: string;
  teamId: string;
  teamName: string;
  workspaceType: WorkspaceType;
  task: TaskItem;
  submission: TaskSubmission;
  attachments: TaskAttachment[];
}

export interface TeamMember {
  teamId: string;
  uid: string;
  adminUid: string;
  email: string;
  displayName: string;
  photoUrl?: string | null;
  role: MemberRole | string;
  accountStatus: AccountStatus | string;
  jobTitle?: string | null;
  bio?: string | null;
  skills: string[];
  achievements: string[];
  workSamples: string[];
  totalFinalizedPoints: number;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface TeamInvitation {
  id: string;
  teamId: string;
  teamName: string;
  workspaceDescription?: string | null;
  email: string;
  invitedName: string;
  role: string;
  status: string;
  adminUid: string;
  invitedByUid: string;
  invitedByName: string;
  tokenHash: string;
  inviteLink: string;
  expiresAtMillis: number;
  acceptedByUid?: string | null;
  acceptedAtMillis?: number | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface InviteLinkLookup {
  tokenHash: string;
  teamId: string;
  invitationId: string;
  teamName: string;
  workspaceDescription?: string | null;
  invitedEmail: string;
  invitedName: string;
  role: string;
  status: string;
  expiresAtMillis: number;
  adminUid: string;
  invitedByUid: string;
  invitedByName: string;
  isShareable?: boolean;
  acceptedByUid?: string | null;
  acceptedAtMillis?: number | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface WorkspaceJoinRequest {
  id: string;
  teamId: string;
  teamName: string;
  applicantUid: string;
  applicantName: string;
  applicantEmail: string;
  applicantPhotoUrl?: string | null;
  tokenHash: string;
  status: string;
  requestDate: string;
  reviewNote?: string | null;
  adminReviewNote: string;
  reviewedByUid?: string | null;
  reviewedByName?: string | null;
  requestedAtMillis: number;
  reviewedAtMillis?: number | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface TaskItem {
  id: string;
  teamId: string;
  adminUid: string;
  title: string;
  description?: string | null;
  descriptionImageUrls: string[];
  instructions?: string | null;
  category: string;
  tags: string[];
  priority: TaskPriority | string;
  manualPriority?: TaskPriority | string | null;
  status: TaskStatus | string;
  assigneeUids: string[];
  assigneeNames: string[];
  createdByUid: string;
  createdByName: string;
  startDate: string;
  startTime?: string | null;
  dueDate: string;
  dueTime: string;
  estimatedHours: number;
  loggedHours: number;
  progressPercent: number;
  assignedAtMillis: number;
  deadlineAtMillis: number;
  accessWindowExpiresAtMillis?: number;
  maxPoints: number;
  aiEvaluationConfig?: AiEvaluationConfig | null;
  blockerReason?: string | null;
  cancellationReason?: string | null;
  latestFeedback?: string | null;
  latestSubmissionSummary?: string | null;
  archived: boolean;
  approvedAt?: Timestamp | Date | null;
  approvedByUid?: string | null;
  approvedByName?: string | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface TaskSubmission {
  id: string;
  teamId: string;
  taskId: string;
  adminUid: string;
  memberUid: string;
  memberName: string;
  assigneeUids: string[];
  revisionNumber: number;
  workCompleted: string;
  progressPercent: number;
  explanation?: string | null;
  challenges?: string | null;
  blockers?: string | null;
  nextAction?: string | null;
  hoursSpent: number;
  submittedAtMillis: number;
  autoCalculatedPoints: number;
  obtainedMarks?: number | null;
  aiEvaluationStatus?: 'NONE' | 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED' | string;
  aiEvaluationId?: string | null;
  reviewStatus: SubmissionReviewStatus | string;
  reviewFeedback?: string | null;
  reviewedByUid?: string | null;
  reviewedByName?: string | null;
  reviewedAt?: Timestamp | Date | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export type TaskSeenStatus = 'NOT_SEEN' | 'SEEN' | 'SUBMITTED';

export interface TaskAssignment {
  id: string;
  teamId: string;
  taskId: string;
  taskTitle: string;
  adminUid: string;
  memberUid: string;
  memberName: string;
  memberEmail?: string | null;
  assignmentStatus: AssignmentStatus | string;
  workStatus: AssignmentWorkStatus | string;
  progressPercent: number;
  loggedHours: number;
  submissionStatus: AssignmentSubmissionStatus | string;
  submissionCount: number;
  latestSubmissionId?: string | null;
  latestSubmissionSummary?: string | null;
  blockerReason?: string | null;
  assignedAtMillis: number;
  deadlineAtMillis: number;
  firstSubmittedAt?: Timestamp | Date | null;
  firstSubmittedAtMillis: number;
  lastSubmittedAt?: Timestamp | Date | null;
  lastSubmittedAtMillis: number;
  timeTakenMillis: number;
  maxPoints: number;
  autoPoints: number;
  obtainedMarks?: number | null;
  manualAdjustedPoints?: number | null;
  finalPoints: number;
  adjustmentReason?: string | null;
  adjustedByUid?: string | null;
  adjustedByName?: string | null;
  adjustedAtMillis?: number | null;
  approvalStatus: string;
  latestFeedback?: string | null;
  reviewedByUid?: string | null;
  reviewedByName?: string | null;
  reviewedAtMillis?: number | null;
  proofStatus: AssignmentProofStatus | string;
  proofCount: number;
  seen: boolean;
  seenAt?: Timestamp | Date | null;
  seenAtMillis: number;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface TaskComment {
  id: string;
  teamId: string;
  taskId: string;
  adminUid: string;
  assigneeUids: string[];
  authorUid: string;
  authorName: string;
  authorRole: string;
  body: string;
  attachmentName?: string | null;
  createdAt?: Timestamp | Date | null;
}

export interface TaskAttachment {
  id: string;
  teamId: string;
  taskId: string;
  adminUid: string;
  assigneeUids: string[];
  uploaderUid: string;
  uploaderName: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  previewBase64?: string | null;
  storagePath?: string | null;
  downloadUrl?: string | null;
  isReferenceDoc?: boolean;
  submissionId?: string | null;
  createdAt?: Timestamp | Date | null;
}

export interface DailyUpdate {
  id: string;
  teamId: string;
  adminUid: string;
  memberUid: string;
  memberName: string;
  date: string;
  completedToday: string;
  workInProgress?: string | null;
  pendingTasks?: string | null;
  challenges?: string | null;
  blockers?: string | null;
  tomorrowPlan?: string | null;
  hoursWorked: number;
  revisionCount: number;
  submittedAtMillis?: number;
  approvalStatus?: DailyUpdateApprovalStatus | string;
  reviewedByUid?: string | null;
  reviewedByName?: string | null;
  reviewedAtMillis?: number | null;
  reviewFeedback?: string | null;
  attachmentName?: string | null;
  attachmentUrl?: string | null;
  attachmentStoragePath?: string | null;
  attachmentMimeType?: string | null;
  attachmentSizeBytes?: number | null;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface DailyUpdateRevision {
  id: string;
  teamId: string;
  updateId: string;
  adminUid: string;
  memberUid: string;
  revisionNumber: number;
  completedToday: string;
  workInProgress?: string | null;
  pendingTasks?: string | null;
  challenges?: string | null;
  blockers?: string | null;
  tomorrowPlan?: string | null;
  hoursWorked: number;
  createdAt?: Timestamp | Date | null;
}

export interface Announcement {
  id: string;
  teamId: string;
  adminUid: string;
  title: string;
  content: string;
  authorUid: string;
  authorName: string;
  priority: AnnouncementPriority | string;
  pinned: boolean;
  expiresAtDate?: string | null;
  attachmentName?: string | null;
  readByUids: string[];
  memberUids: string[];
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface TeamNotification {
  id: string;
  teamId: string;
  recipientUid: string;
  adminUid: string;
  type: string;
  title: string;
  message: string;
  targetType: string;
  targetId: string;
  read: boolean;
  actorName: string;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface ActivityLog {
  id: string;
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
  createdAt?: Timestamp | Date | null;
}

export interface ApprovalHistory {
  id: string;
  teamId: string;
  taskId: string;
  taskTitle: string;
  submissionId: string;
  memberUid: string;
  memberName: string;
  adminUid: string;
  reviewerUid: string;
  reviewerName: string;
  decision: string;
  feedback: string;
  createdAt?: Timestamp | Date | null;
}

export interface TeamReport {
  id: string;
  teamId: string;
  adminUid: string;
  title: string;
  reportType: ReportType | string;
  dateRangeLabel: string;
  targetMemberUid?: string | null;
  targetMemberName?: string | null;
  targetTaskId?: string | null;
  taskCount: number;
  approvedCount: number;
  dailyUpdatesCount: number;
  totalHours: number;
  fileName: string;
  generatedByUid: string;
  generatedByName: string;
  createdAt?: Timestamp | Date | null;
}

export interface PointTransaction {
  id: string;
  teamId: string;
  taskId: string;
  taskTitle: string;
  adminUid: string;
  memberUid: string;
  memberName: string;
  memberUids: string[];
  autoPoints: number;
  manualAdjustedPoints?: number | null;
  finalPoints: number;
  adjustmentReason?: string | null;
  adjustedByUid?: string | null;
  adjustedByName?: string | null;
  assignedAtMillis: number;
  deadlineAtMillis: number;
  firstSubmittedAtMillis: number;
  awardedAtMillis: number;
  createdAt?: Timestamp | Date | null;
  updatedAt?: Timestamp | Date | null;
}

export interface PointAdjustment {
  id: string;
  teamId: string;
  taskId: string;
  taskTitle: string;
  adjustmentType?: 'TASK_OVERRIDE' | 'LEADERBOARD_MANUAL' | string;
  deltaPoints?: number;
  memberUid: string;
  memberName: string;
  adminUid: string;
  previousPoints: number;
  originalAutoPoints: number;
  adjustedPoints: number;
  finalPoints: number;
  reason: string;
  adjustedByUid: string;
  adjustedByName: string;
  createdAt?: Timestamp | Date | null;
}

// Helper functions mirroring Kotlin properties in TeamFlowModels.kt

export function effectiveOwnerUid(team: Team): string {
  return team.ownerUid && team.ownerUid.trim().length > 0 ? team.ownerUid : team.adminUid;
}

export function effectiveOwnerEmail(team: Team): string {
  return team.ownerEmail && team.ownerEmail.trim().length > 0 ? team.ownerEmail : team.adminEmail;
}

export function effectiveAdminUids(team: Team): string[] {
  const base = team.adminUids && team.adminUids.length > 0 ? team.adminUids : [team.adminUid];
  return Array.from(new Set(base.filter((x) => x.trim().length > 0)));
}

export function isTeamOwner(team: Team, uid: string): boolean {
  return uid.length > 0 && effectiveOwnerUid(team) === uid;
}

export function isTeamPrivileged(team: Team, uid: string): boolean {
  if (!uid) return false;
  return isTeamOwner(team, uid) || effectiveAdminUids(team).includes(uid);
}

export function teamRoleFor(team: Team, uid: string): MemberRole {
  if (isTeamOwner(team, uid)) return 'OWNER';
  if (effectiveAdminUids(team).includes(uid)) return 'ADMIN';
  return 'MEMBER';
}

export function parseMemberRole(raw?: string | null): MemberRole {
  switch ((raw || '').toUpperCase()) {
    case 'OWNER':
      return 'OWNER';
    case 'ADMIN':
      return 'ADMIN';
    default:
      return 'MEMBER';
  }
}

export function parseWorkspaceType(raw?: string | null): WorkspaceType {
  return (raw || '').toUpperCase() === 'COLLEGE' ? 'COLLEGE' : 'CLASS';
}

export function effectiveMemberRole(member: TeamMember, team: Team): MemberRole {
  if (effectiveOwnerUid(team) === member.uid) return 'OWNER';
  if (effectiveAdminUids(team).includes(member.uid)) return 'ADMIN';
  return parseMemberRole(member.role);
}

export function parseAccountStatus(raw?: string | null): AccountStatus {
  return (raw || '').toUpperCase() === 'DEACTIVATED' ? 'DEACTIVATED' : 'ACTIVE';
}

export function parseInvitationStatus(raw?: string | null): InvitationStatus {
  switch ((raw || '').toUpperCase()) {
    case 'ACCEPTED':
      return 'ACCEPTED';
    case 'DECLINED':
      return 'DECLINED';
    case 'REVOKED':
      return 'REVOKED';
    case 'EXPIRED':
      return 'EXPIRED';
    default:
      return 'PENDING';
  }
}

export function effectiveInvitationStatus(
  status: string,
  expiresAtMillis: number,
  nowMillis = Date.now()
): InvitationStatus {
  const parsed = parseInvitationStatus(status);
  if (parsed === 'PENDING' && expiresAtMillis > 0 && nowMillis > expiresAtMillis) {
    return 'EXPIRED';
  }
  return parsed;
}

export function isInvitationActivePending(
  invite: Pick<TeamInvitation, 'status' | 'expiresAtMillis'>,
  nowMillis = Date.now()
): boolean {
  return effectiveInvitationStatus(invite.status, invite.expiresAtMillis, nowMillis) === 'PENDING';
}

export function isShareableInvitation(invite: Pick<TeamInvitation, 'email'>): boolean {
  return !invite.email || invite.email.trim().length === 0;
}

export function parseJoinRequestStatus(raw?: string | null): JoinRequestStatus {
  switch ((raw || '').toUpperCase()) {
    case 'ACCEPTED':
      return 'ACCEPTED';
    case 'REJECTED':
      return 'REJECTED';
    default:
      return 'PENDING';
  }
}

export function parseTaskStatus(raw?: string | null): TaskStatus {
  switch ((raw || '').toUpperCase()) {
    case 'IN_PROGRESS':
      return 'IN_PROGRESS';
    case 'SUBMITTED':
      return 'SUBMITTED';
    case 'APPROVED':
      return 'APPROVED';
    case 'REJECTED':
      return 'REJECTED';
    case 'BLOCKED':
      return 'BLOCKED';
    case 'CANCELLED':
      return 'CANCELLED';
    default:
      return 'ASSIGNED';
  }
}

export function parseTaskPriority(raw?: string | null): TaskPriority {
  switch ((raw || '').toUpperCase()) {
    case 'LOW':
      return 'LOW';
    case 'HIGH':
      return 'HIGH';
    case 'URGENT':
      return 'URGENT';
    default:
      return 'MEDIUM';
  }
}

export function parseSubmissionReviewStatus(raw?: string | null): SubmissionReviewStatus {
  switch ((raw || '').toUpperCase()) {
    case 'APPROVED':
      return 'APPROVED';
    case 'REJECTED':
      return 'REJECTED';
    case 'CHANGES_REQUESTED':
      return 'CHANGES_REQUESTED';
    default:
      return 'PENDING';
  }
}

export function parseDailyUpdateApprovalStatus(raw?: string | null): DailyUpdateApprovalStatus {
  switch ((raw || '').toUpperCase()) {
    case 'APPROVED':
      return 'APPROVED';
    case 'REJECTED':
      return 'REJECTED';
    default:
      return 'PENDING';
  }
}

export function parseAnnouncementPriority(raw?: string | null): AnnouncementPriority {
  switch ((raw || '').toUpperCase()) {
    case 'IMPORTANT':
      return 'IMPORTANT';
    case 'URGENT':
      return 'URGENT';
    default:
      return 'NORMAL';
  }
}

export function parseReportType(raw?: string | null): ReportType {
  switch ((raw || '').toUpperCase()) {
    case 'DAILY_TEAM':
      return 'DAILY_TEAM';
    case 'WEEKLY_TEAM':
      return 'WEEKLY_TEAM';
    case 'INDIVIDUAL_MEMBER':
      return 'INDIVIDUAL_MEMBER';
    case 'MONTHLY_TEAM':
      return 'MONTHLY_TEAM';
    case 'CUSTOM_RANGE':
      return 'CUSTOM_RANGE';
    case 'TASK_SUMMARY':
      return 'TASK_SUMMARY';
    case 'TEAM_PERFORMANCE':
      return 'TEAM_PERFORMANCE';
    default:
      return 'WEEKLY_TEAM';
  }
}

export function timestampToMillis(ts?: Timestamp | Date | number | null): number {
  if (!ts) return 0;
  if (typeof ts === 'number') return ts;
  if (ts instanceof Date) return ts.getTime();
  if (typeof ts === 'object' && 'toMillis' in ts && typeof ts.toMillis === 'function') {
    return ts.toMillis();
  }
  return 0;
}

export type ScheduleStatus = 'PENDING' | 'PUBLISHING' | 'PUBLISHED' | 'CANCELLED' | 'FAILED';
export type ScheduleTargetMode = 'ALL' | 'DEPARTMENT' | 'ACADEMIC_YEAR' | 'SECTION' | 'INDIVIDUAL';

export const SCHEDULE_STATUS_LABELS: Record<ScheduleStatus, string> = {
  PENDING: 'Scheduled',
  PUBLISHING: 'Publishing...',
  PUBLISHED: 'Published',
  CANCELLED: 'Cancelled',
  FAILED: 'Failed',
};

export const SCHEDULE_TARGET_MODE_LABELS: Record<ScheduleTargetMode, string> = {
  ALL: 'Entire Workspace',
  DEPARTMENT: 'By Department',
  ACADEMIC_YEAR: 'By Academic Year',
  SECTION: 'By Section',
  INDIVIDUAL: 'Individual Students',
};

export interface ScheduledTask {
  id: string;
  teamId: string;
  adminUid: string;
  title: string;
  description: string;
  instructions: string;
  category: string;
  tags: string[];
  priority: TaskPriority;
  status: ScheduleStatus;
  createdByUid: string;
  createdByName: string;
  targetMode: ScheduleTargetMode;
  targetDepartments?: string[];
  targetAcademicYears?: string[];
  targetSections?: string[];
  targetMemberUids?: string[];
  targetMemberNames?: string[];
  scheduledPublishAtMillis: number;
  scheduledPublishDate: string;
  scheduledPublishTime: string;
  timezone: string;
  estimatedHours: number;
  maxPoints: number;
  dueDurationHours?: number;
  dueDate?: string;
  dueTime?: string;
  publishedTaskId?: string;
  publishedAtMillis?: number;
  failureReason?: string;
  aiEvaluationConfig?: AiEvaluationConfig;
  createdAt: Timestamp | null;
  updatedAt: Timestamp | null;
}
