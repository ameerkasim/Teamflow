import React, { useEffect, useMemo, useState } from 'react';
import {
  Archive,
  ArrowLeft,
  Ban,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  Download,
  Edit3,
  Eye,
  FileText,
  Image as ImageIcon,
  LayoutGrid,
  MessageSquare,
  Paperclip,
  Play,
  Send,
  ShieldAlert,
  Sparkles,
  Trash2,
  Upload,
} from 'lucide-react';
import { FilePreviewModal } from '../components/FilePreviewModal';
import { ViewAllProofsModal } from '../components/ViewAllProofsModal';
import {
  parseTaskStatus,
  timestampToMillis,
  type MemberRole,
  type SubmissionReviewStatus,
  type TaskAssignment,
  type TaskAttachment,
  type TaskComment,
  type TaskItem,
  type TaskSubmission,
  type Team,
  type TeamMember,
} from '../types/models';
import {
  addComment,
  archiveTask,
  cancelTask,
  deleteAttachment,
  deleteTask,
  markTaskSeen,
  memberUpdateTaskStatus,
  removeDescriptionImage,
  reviewSubmission,
  saveSubmissionObtainedMarks,
  submitTaskWork,
  subscribeAttachments,
  subscribeComments,
  subscribeSubmissions,
  subscribeTask,
  updateTaskImages,
  uploadTaskFileAttachment,
} from '../services/taskService';
import {
  buildEffectiveAssignmentsForTask,
  effectiveAccessWindowExpiresAtMillis,
  effectiveMaxPoints,
  effectiveObtainedMarks,
  effectiveSeenAtMillis,
  effectiveSeenStatus,
  effectiveTaskPriority,
  effectiveTaskStartTime,
  formatObtainedOverTotal,
  formatPoints,
  isTaskAccessWindowLockedForMember,
  summarizeTaskSeen,
} from '../utils/analyticsAndPoints';
import { formatMillisIst, formatTimestamp, isTaskOverdue } from '../utils/istTime';
import {
  ACCEPT_ALL_SUPPORTED_FILES,
  formatBytes,
  MAX_DESCRIPTION_IMAGES,
} from '../utils/attachments';
import {
  MemberAvatarBadge,
  PillBadge,
  ReviewStatusBadge,
  RoleBadge,
  TaskPriorityBadge,
  TaskSeenStatusBadge,
  TaskSeenSummaryBadge,
  TaskStatusBadge,
} from '../components/Badges';
import { ReviewSubmissionModal, SubmitWorkModal } from '../components/TaskModals';
import { ConfirmModal } from '../components/WorkspaceModals';

interface TaskDetailPageProps {
  team: Team;
  taskId: string;
  uid: string;
  currentUserName: string;
  currentRole: MemberRole;
  isPrivileged: boolean;
  members: TeamMember[];
  storedAssignments: TaskAssignment[];
  onBack: () => void;
  onEditTask: (task: TaskItem) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const TaskDetailPage: React.FC<TaskDetailPageProps> = ({
  team,
  taskId,
  uid,
  currentUserName,
  currentRole,
  isPrivileged,
  members,
  storedAssignments,
  onBack,
  onEditTask,
  onShowToast,
}) => {
  const [task, setTask] = useState<TaskItem | null>(null);
  const [loaded, setLoaded] = useState(false);
  const [submissions, setSubmissions] = useState<TaskSubmission[]>([]);
  const [comments, setComments] = useState<TaskComment[]>([]);
  const [attachments, setAttachments] = useState<TaskAttachment[]>([]);

  const [commentBody, setCommentBody] = useState('');
  const [sendingComment, setSendingComment] = useState(false);
  const [uploadingProof, setUploadingProof] = useState(false);
  const [uploadingRefDoc, setUploadingRefDoc] = useState(false);
  const [uploadingPhoto, setUploadingPhoto] = useState(false);
  const [previewAttachment, setPreviewAttachment] = useState<TaskAttachment | null>(null);
  const [allProofsOpen, setAllProofsOpen] = useState(false);

  const [submitOpen, setSubmitOpen] = useState(false);
  const [reviewingSub, setReviewingSub] = useState<TaskSubmission | null>(null);
  const [blockerInput, setBlockerInput] = useState('');
  const [blockerOpen, setBlockerOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelOpen, setCancelOpen] = useState(false);
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);

  useEffect(() => {
    setLoaded(false);
    const unsub1 = subscribeTask(team.id, taskId, uid, (t) => {
      setTask(t);
      setLoaded(true);
      if (t && t.assigneeUids.includes(uid)) {
        const myA = storedAssignments.find((a) => a.taskId === t.id && a.memberUid === uid);
        if (!isTaskAccessWindowLockedForMember(t, myA, isPrivileged)) {
          void markTaskSeen(t).catch(() => {});
        }
      }
    });
    const unsub2 = subscribeSubmissions(team.id, taskId, team.adminUid, isPrivileged, uid, setSubmissions);
    const unsub3 = subscribeComments(team.id, taskId, team.adminUid, isPrivileged, uid, setComments);
    const unsub4 = subscribeAttachments(team.id, taskId, team.adminUid, isPrivileged, uid, setAttachments);
    return () => {
      unsub1();
      unsub2();
      unsub3();
      unsub4();
    };
  }, [team.id, team.adminUid, taskId, isPrivileged, uid]);

  const effectiveAssignments = useMemo(() => {
    if (!task) return [];
    return buildEffectiveAssignmentsForTask(task, storedAssignments, members, submissions, attachments);
  }, [task, storedAssignments, members, submissions, attachments]);

  if (!loaded) {
    return (
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-sm text-[#777777]">
        Loading task details...
      </div>
    );
  }

  if (!task) {
    return (
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-3">
        <p className="text-base font-bold text-[#171717]">Task not found or deleted.</p>
        <button
          type="button"
          onClick={onBack}
          className="rounded-2xl bg-[#171717] text-white px-5 py-2.5 text-sm font-semibold"
        >
          Back to Tasks
        </button>
      </div>
    );
  }

  const taskStatus = parseTaskStatus(task.status);
  const isAssignee = task.assigneeUids.includes(uid);
  const myStoredAssignment = storedAssignments.find((a) => a.taskId === task.id && a.memberUid === uid);
  const accessWindowLocked = isTaskAccessWindowLockedForMember(task, myStoredAssignment, isPrivileged);
  const accessWindowExpiresMs = effectiveAccessWindowExpiresAtMillis(task);
  const priorityInfo = effectiveTaskPriority(task);
  const myNextRevision =
    submissions.filter((s) => s.memberUid === uid).reduce((m, s) => Math.max(m, s.revisionNumber), 0) + 1;

  const handleStartProgress = async () => {
    try {
      await memberUpdateTaskStatus({
        task,
        newStatus: 'IN_PROGRESS',
        progressPercent: Math.max(task.progressPercent, 25),
        loggedHours: task.loggedHours,
        actorName: currentUserName,
      });
      onShowToast('Task marked In Progress.', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to update status.', 'error');
    }
  };

  const handleReportBlocker = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await memberUpdateTaskStatus({
        task,
        newStatus: 'BLOCKED',
        progressPercent: task.progressPercent,
        loggedHours: task.loggedHours,
        blockerReason: blockerInput,
        actorName: currentUserName,
      });
      setBlockerInput('');
      setBlockerOpen(false);
      onShowToast('Blocker reported to workspace admin.', 'info');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to report blocker.', 'error');
    }
  };

  const handleSubmitWork = async (payload: {
    revisionNumber: number;
    workCompleted: string;
    progressPercent: number;
    hoursSpent: number;
    explanation: string;
    challenges: string;
    blockers: string;
    nextAction: string;
    proofFiles: File[];
  }) => {
    await submitTaskWork({
      task,
      memberName: currentUserName,
      ...payload,
    });
    onShowToast(`Submitted Rev #${payload.revisionNumber} for review!`, 'success');
  };

  const handleReview = async (payload: {
    decision: SubmissionReviewStatus;
    feedback: string;
    manualAdjustedPoints: number | null;
    adjustmentReason: string;
  }) => {
    if (!reviewingSub) return;
    await reviewSubmission({
      task,
      submission: reviewingSub,
      decision: payload.decision,
      feedback: payload.feedback,
      reviewerName: currentUserName,
      manualAdjustedPoints: payload.manualAdjustedPoints,
      adjustmentReason: payload.adjustmentReason,
      team,
    });
    onShowToast(`Submission ${payload.decision.toLowerCase()}.`, 'success');
  };

  const handleSaveObtainedMarks = async (obtainedMarks: number) => {
    if (!reviewingSub) return;
    const saved = await saveSubmissionObtainedMarks({
      team,
      task,
      submission: reviewingSub,
      obtainedMarks,
      actorName: currentUserName,
    });
    setReviewingSub((prev) => (prev ? { ...prev, obtainedMarks: saved } : prev));
    onShowToast(
      `Saved obtained marks: ${formatObtainedOverTotal(saved, effectiveMaxPoints(task))} (Pending).`,
      'success'
    );
  };

  const handleProofUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    e.target.value = '';
    if (files.length === 0) return;
    setUploadingProof(true);
    try {
      const ctx = {
        adminUid: task.adminUid,
        assigneeUids: task.assigneeUids,
        uploaderName: currentUserName,
      };
      for (const file of files.slice(0, 10)) {
        await uploadTaskFileAttachment(team.id, task.id, file, false, undefined, ctx);
      }
      onShowToast(`Uploaded ${files.length} proof attachment(s).`, 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to upload proof.', 'error');
    } finally {
      setUploadingProof(false);
    }
  };

  const handleReferenceDocUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    e.target.value = '';
    if (files.length === 0) return;
    setUploadingRefDoc(true);
    try {
      const ctx = {
        adminUid: task.adminUid,
        assigneeUids: task.assigneeUids,
        uploaderName: currentUserName,
      };
      for (const file of files.slice(0, 10)) {
        await uploadTaskFileAttachment(team.id, task.id, file, true, undefined, ctx);
      }
      onShowToast(`Added ${files.length} reference document(s).`, 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to upload reference file.', 'error');
    } finally {
      setUploadingRefDoc(false);
    }
  };

  const handleDescPhotoUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []).filter((f) => f.type.startsWith('image/'));
    e.target.value = '';
    if (files.length === 0) return;
    setUploadingPhoto(true);
    try {
      await updateTaskImages({ task, newImageFiles: files, actorName: currentUserName, team });
      onShowToast('Reference photo attached.', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Photo upload failed.', 'error');
    } finally {
      setUploadingPhoto(false);
    }
  };

  const handleAddComment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!commentBody.trim()) return;
    setSendingComment(true);
    try {
      await addComment({
        task,
        authorName: currentUserName,
        authorRole: currentRole,
        body: commentBody,
      });
      setCommentBody('');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Comment failed.', 'error');
    } finally {
      setSendingComment(false);
    }
  };

  const handleArchiveToggle = async () => {
    try {
      await archiveTask(task, !task.archived, currentUserName, team);
      onShowToast(task.archived ? 'Task restored from archive.' : 'Task archived.', 'info');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Archive action failed.', 'error');
    }
  };

  const handleCancelSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await cancelTask(task, cancelReason, currentUserName, team);
      setCancelOpen(false);
      setCancelReason('');
      onShowToast('Task cancelled.', 'info');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Cancel action failed.', 'error');
    }
  };

  const handleDelete = async () => {
    try {
      await deleteTask(task, currentUserName, team);
      onShowToast('Task permanently deleted.', 'info');
      onBack();
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to delete task.', 'error');
    }
  };

  return (
    <div className="space-y-5">
      {/* Header Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-2 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] px-4 py-2 text-xs sm:text-sm font-semibold"
        >
          <ArrowLeft className="h-4 w-4" /> Back to Tasks
        </button>

        {isPrivileged && (
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => onEditTask(task)}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] px-3.5 py-2 text-xs font-semibold"
            >
              <Edit3 className="h-3.5 w-3.5" /> Edit
            </button>
            <button
              type="button"
              onClick={handleArchiveToggle}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] px-3.5 py-2 text-xs font-semibold"
            >
              <Archive className="h-3.5 w-3.5" /> {task.archived ? 'Unarchive' : 'Archive'}
            </button>
            {taskStatus !== 'CANCELLED' && taskStatus !== 'APPROVED' && (
              <button
                type="button"
                onClick={() => setCancelOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#FEF3C7] text-[#B45309] px-3.5 py-2 text-xs font-semibold"
              >
                <Ban className="h-3.5 w-3.5" /> Cancel Task
              </button>
            )}
            <button
              type="button"
              onClick={() => setConfirmDeleteOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-3.5 py-2 text-xs font-semibold"
            >
              <Trash2 className="h-3.5 w-3.5" /> Delete
            </button>
          </div>
        )}
      </div>

      {/* Main Layout */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        {/* Left Main Detail Column */}
        <div className="xl:col-span-8 space-y-5">
          {/* Task Spec Card */}
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
            <div className="flex flex-wrap items-center gap-2">
              <TaskStatusBadge status={task.status} />
              <TaskPriorityBadge
                priority={priorityInfo.effectivePriority}
                escalated={priorityInfo.escalated}
                reason={priorityInfo.escalationReason}
              />
              {isPrivileged ? (
                <TaskSeenSummaryBadge
                  summary={summarizeTaskSeen(task, storedAssignments, members, submissions, attachments)}
                />
              ) : isAssignee ? (
                <TaskSeenStatusBadge
                  status={
                    effectiveAssignments.find((a) => a.memberUid === uid)
                      ? effectiveSeenStatus(effectiveAssignments.find((a) => a.memberUid === uid)!)
                      : 'NOT_SEEN'
                  }
                />
              ) : null}
              {accessWindowLocked && (
                <PillBadge label="Access Window Expired" bgClass="bg-[#FEF3C7]" textClass="text-[#B45309]" />
              )}
              {isTaskOverdue(task) && (
                <PillBadge label="Overdue" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" />
              )}
              <PillBadge label={task.category} bgClass="bg-[#F7F4F3]" textClass="text-[#525252]" />
              <span className="inline-flex items-center gap-1 rounded-full bg-[#E6D9F5] text-[#5B21B6] px-2.5 py-0.5 text-[11px] font-bold">
                <Sparkles className="h-3 w-3" /> Max {formatPoints(effectiveMaxPoints(task))}
              </span>
            </div>

            <h1 className="text-xl sm:text-2xl font-extrabold text-[#171717]">{task.title}</h1>

            <div className="flex flex-wrap gap-x-6 gap-y-1.5 text-xs text-[#777777]">
              <span>Created by {task.createdByName}</span>
              <span>
                Start: {task.startDate || '—'} {effectiveTaskStartTime(task)} IST
              </span>
              <span>
                Due: <strong className="text-[#171717]">{task.dueDate} {task.dueTime} IST</strong>
              </span>
              <span>Est: {task.estimatedHours}h • Logged: {task.loggedHours.toFixed(1)}h</span>
            </div>

            {accessWindowLocked && (
              <div className="rounded-2xl bg-[#FEF3C7] border border-amber-300 p-4 text-xs text-[#92400E] space-y-1">
                <p className="font-bold text-[#B45309]">Access Window Expired</p>
                <p>
                  This task was not opened within its {task.estimatedHours}h access window starting{' '}
                  {task.startDate} {effectiveTaskStartTime(task)} IST
                  {accessWindowExpiresMs > 0 ? ` (expired ${formatMillisIst(accessWindowExpiresMs)})` : ''}.
                  Task actions are locked; contact your Admin or Owner to extend the window.
                </p>
              </div>
            )}

            {task.description && (
              <div className="rounded-2xl bg-[#F7F4F3] p-4 text-sm text-[#171717] whitespace-pre-wrap">
                {task.description}
              </div>
            )}

            {task.instructions && (
              <div className="rounded-2xl bg-[#E8F1FD]/60 border border-blue-100 p-4 space-y-1">
                <p className="text-xs font-bold uppercase tracking-wider text-[#1D4ED8]">
                  Instructions
                </p>
                <p className="text-sm text-[#171717] whitespace-pre-wrap">{task.instructions}</p>
              </div>
            )}

            {task.blockerReason && taskStatus === 'BLOCKED' && (
              <div className="rounded-2xl bg-[#FCE7F3] border border-pink-200 p-3.5 text-xs text-[#9D174D] flex items-start gap-2">
                <ShieldAlert className="h-4 w-4 shrink-0 mt-0.5" />
                <div>
                  <span className="font-bold">Reported Blocker:</span> {task.blockerReason}
                </div>
              </div>
            )}

            {task.latestFeedback && (
              <div className="rounded-2xl bg-[#FEF3C7]/60 border border-amber-200 p-3.5 text-xs text-[#92400E]">
                <span className="font-bold">Latest Review Feedback:</span> {task.latestFeedback}
              </div>
            )}

            {/* Description Reference Photos */}
            <div className="space-y-2 pt-1">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-[#525252] flex items-center gap-1.5">
                  <ImageIcon className="h-3.5 w-3.5 text-[#3478E8]" />
                  Reference Photos ({task.descriptionImageUrls.length}/{MAX_DESCRIPTION_IMAGES})
                </span>
                {(isPrivileged ||
                  (isAssignee && !accessWindowLocked && taskStatus !== 'APPROVED' && taskStatus !== 'CANCELLED')) &&
                  task.descriptionImageUrls.length < MAX_DESCRIPTION_IMAGES && (
                    <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-1.5 text-xs font-semibold">
                      <Upload className="h-3.5 w-3.5" />
                      {uploadingPhoto ? 'Uploading...' : 'Add Photo'}
                      <input
                        type="file"
                        accept="image/*"
                        multiple
                        onChange={handleDescPhotoUpload}
                        className="hidden"
                      />
                    </label>
                  )}
              </div>
              {task.descriptionImageUrls.length > 0 && (
                <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
                  {task.descriptionImageUrls.map((url) => (
                    <div
                      key={url}
                      className="relative group rounded-2xl overflow-hidden border border-[#EBE7E5] bg-[#F7F4F3]"
                    >
                      <a href={url} target="_blank" rel="noreferrer">
                        <img src={url} alt="Task reference" className="h-32 w-full object-cover" />
                      </a>
                      {isPrivileged && (
                        <button
                          type="button"
                          onClick={() =>
                            removeDescriptionImage({ task, imageUrl: url, actorName: currentUserName, team })
                          }
                          className="absolute top-2 right-2 h-7 w-7 rounded-full bg-black/70 text-white flex items-center justify-center opacity-0 group-hover:opacity-100 transition"
                          title="Remove photo"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Reference Documents Section */}
            <div className="space-y-2 pt-2 border-t border-[#EBE7E5]">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-[#525252] flex items-center gap-1.5">
                  <Paperclip className="h-3.5 w-3.5 text-[#3478E8]" />
                  Reference Documents ({attachments.filter((a) => Boolean(a.isReferenceDoc)).length})
                </span>
                {isPrivileged && (
                  <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-1.5 text-xs font-semibold">
                    <Upload className="h-3.5 w-3.5" />
                    {uploadingRefDoc ? 'Uploading...' : 'Add Reference File'}
                    <input
                      type="file"
                      accept={ACCEPT_ALL_SUPPORTED_FILES}
                      multiple
                      onChange={handleReferenceDocUpload}
                      className="hidden"
                    />
                  </label>
                )}
              </div>
              {attachments.filter((a) => Boolean(a.isReferenceDoc)).length === 0 ? (
                <p className="text-xs text-[#777777]">No reference files attached.</p>
              ) : (
                <div className="space-y-2">
                  {attachments
                    .filter((a) => Boolean(a.isReferenceDoc))
                    .map((att) => (
                      <div
                        key={att.id}
                        className="rounded-2xl bg-[#F7F4F3] p-3 flex items-center justify-between gap-2"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <FileText className="h-4 w-4 text-[#3478E8] shrink-0" />
                          <div className="min-w-0">
                            <p className="text-xs font-bold text-[#171717] truncate">{att.fileName}</p>
                            <p className="text-[11px] text-[#777777]">
                              {att.uploaderName} • {formatBytes(att.sizeBytes)}
                            </p>
                          </div>
                        </div>
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() => setPreviewAttachment(att)}
                            className="inline-flex items-center gap-1 rounded-xl bg-white px-2.5 py-1 text-xs font-bold text-[#3478E8]"
                          >
                            <Eye className="h-3.5 w-3.5" /> Preview
                          </button>
                          {att.downloadUrl && (
                            <a
                              href={att.downloadUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              download={att.fileName}
                              className="inline-flex items-center gap-1 rounded-xl bg-[#171717] text-white px-2.5 py-1 text-xs font-bold"
                            >
                              <Download className="h-3.5 w-3.5 text-[#C8DE75]" />
                            </a>
                          )}
                          {isPrivileged && (
                            <button
                              type="button"
                              onClick={() => deleteAttachment(team.id, task.id, att.id)}
                              className="h-7 w-7 rounded-lg bg-white text-[#DC2626] flex items-center justify-center hover:bg-red-50"
                              title="Delete reference file"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </div>
                    ))}
                </div>
              )}
            </div>

            {/* Member Action Controls */}
            {isAssignee && taskStatus !== 'CANCELLED' && taskStatus !== 'APPROVED' && (
              <div className="pt-3 border-t border-[#EBE7E5] flex flex-wrap items-center gap-2.5">
                {taskStatus === 'ASSIGNED' && (
                  <button
                    type="button"
                    disabled={accessWindowLocked}
                    onClick={handleStartProgress}
                    className="inline-flex items-center gap-1.5 rounded-2xl bg-[#E6D9F5] hover:bg-purple-200 text-[#5B21B6] px-4 py-2.5 text-xs sm:text-sm font-bold disabled:opacity-45 disabled:cursor-not-allowed"
                  >
                    <Play className="h-4 w-4" /> Mark In Progress
                  </button>
                )}
                <button
                  type="button"
                  disabled={accessWindowLocked}
                  onClick={() => setSubmitOpen(true)}
                  className="inline-flex items-center gap-1.5 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-5 py-2.5 text-xs sm:text-sm font-bold disabled:opacity-45 disabled:cursor-not-allowed"
                >
                  <CheckCircle2 className="h-4 w-4" /> Submit Work (Rev #{myNextRevision})
                </button>
                <button
                  type="button"
                  disabled={accessWindowLocked}
                  onClick={() => setBlockerOpen((v) => !v)}
                  className="inline-flex items-center gap-1.5 rounded-2xl border border-[#EBE7E5] text-[#9D174D] hover:bg-[#FCE7F3] px-4 py-2.5 text-xs sm:text-sm font-semibold disabled:opacity-45 disabled:cursor-not-allowed"
                >
                  <ShieldAlert className="h-4 w-4" /> Report Blocker
                </button>
              </div>
            )}

            {blockerOpen && (
              <form onSubmit={handleReportBlocker} className="rounded-2xl bg-[#FCE7F3]/50 p-3 flex gap-2">
                <input
                  type="text"
                  required
                  value={blockerInput}
                  onChange={(e) => setBlockerInput(e.target.value)}
                  placeholder="Describe what is blocking progress..."
                  className="flex-1 rounded-xl border border-pink-200 bg-white px-3 py-2 text-xs"
                />
                <button type="submit" className="rounded-xl bg-[#9D174D] text-white px-4 py-2 text-xs font-bold">
                  Send
                </button>
              </form>
            )}
          </div>

          {/* Submissions History & Review */}
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
            <h2 className="text-base font-bold text-[#171717] flex items-center gap-2">
              <ClipboardCheck className="h-4 w-4 text-[#3478E8]" />
              Work Submissions ({submissions.length})
            </h2>
            {submissions.length === 0 ? (
              <p className="rounded-2xl bg-[#F7F4F3] p-5 text-xs text-[#777777] text-center">
                No work submissions logged for this task yet.
              </p>
            ) : (
              <div className="space-y-3">
                {submissions.map((sub) => {
                  const subMs =
                    sub.submittedAtMillis > 0 ? sub.submittedAtMillis : timestampToMillis(sub.createdAt);
                  const maxPts = effectiveMaxPoints(task);
                  return (
                    <div key={sub.id} className="rounded-2xl bg-[#F7F4F3] p-4 space-y-2">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2 flex-wrap">
                          <span className="text-xs font-extrabold text-[#171717]">
                            Rev #{sub.revisionNumber} • {sub.memberName}
                          </span>
                          <ReviewStatusBadge status={sub.reviewStatus} />
                          {sub.obtainedMarks != null && (
                            <span className="rounded-full bg-[#E6D9F5] text-[#5B21B6] px-2.5 py-0.5 text-[11px] font-bold">
                              Marks: {formatObtainedOverTotal(sub.obtainedMarks, maxPts)}
                            </span>
                          )}
                        </div>
                        <span className="text-[11px] text-[#777777]">
                          {subMs > 0 ? formatMillisIst(subMs) : 'Just now'} • {sub.progressPercent}% •{' '}
                          {sub.hoursSpent}h
                        </span>
                      </div>
                      <p className="text-sm text-[#171717]">{sub.workCompleted}</p>
                      {sub.explanation && <p className="text-xs text-[#525252]">{sub.explanation}</p>}
                      {sub.reviewFeedback && (
                        <p className="text-xs rounded-xl bg-white p-2.5 text-[#525252] border border-[#EBE7E5]">
                          <strong>Reviewer ({sub.reviewedByName || 'Admin'}):</strong> {sub.reviewFeedback}
                        </p>
                      )}
                      {isPrivileged && sub.reviewStatus === 'PENDING' && (
                        <div className="pt-1 flex justify-end">
                          <button
                            type="button"
                            onClick={() => setReviewingSub(sub)}
                            className="rounded-xl bg-[#171717] hover:bg-black text-white px-4 py-1.5 text-xs font-semibold"
                          >
                            Grade / Approve / Reject
                          </button>
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Real-Time Comments */}
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
            <h2 className="text-base font-bold text-[#171717] flex items-center gap-2">
              <MessageSquare className="h-4 w-4 text-[#A66BE8]" />
              Discussion &amp; Comments ({comments.length})
            </h2>
            <div className="space-y-2.5 max-h-80 overflow-y-auto pr-1">
              {comments.length === 0 ? (
                <p className="text-xs text-[#777777] py-2">No comments yet. Start the discussion below.</p>
              ) : (
                comments.map((c) => (
                  <div key={c.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-bold text-[#171717]">{c.authorName}</span>
                        <RoleBadge role={c.authorRole} />
                      </div>
                      <span className="text-[11px] text-[#777777]">{formatTimestamp(c.createdAt)}</span>
                    </div>
                    <p className="text-xs sm:text-sm text-[#171717] whitespace-pre-wrap">{c.body}</p>
                  </div>
                ))
              )}
            </div>

            <form onSubmit={handleAddComment} className="flex gap-2">
              <input
                type="text"
                maxLength={1500}
                value={commentBody}
                onChange={(e) => setCommentBody(e.target.value)}
                placeholder="Write a comment or clarification..."
                className="flex-1 rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
              />
              <button
                type="submit"
                disabled={sendingComment || !commentBody.trim()}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] text-white px-4 py-2.5 text-xs font-semibold disabled:opacity-50"
              >
                <Send className="h-3.5 w-3.5" /> Post
              </button>
            </form>
          </div>
        </div>

        {/* Right Column: Assignees & Proof Attachments */}
        <div className="xl:col-span-4 space-y-5">
          {/* Assignees Status Breakdown */}
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
            <h3 className="text-sm font-bold text-[#171717]">
              Assigned Members ({effectiveAssignments.length})
            </h3>
            <div className="space-y-2.5">
              {effectiveAssignments.map((a) => {
                const mem = members.find((m) => m.uid === a.memberUid);
                const seenSt = effectiveSeenStatus(a);
                const seenMs = effectiveSeenAtMillis(a);
                const marksVal = effectiveObtainedMarks(a);
                const maxPts = effectiveMaxPoints(task);
                return (
                  <div key={a.memberUid} className="rounded-2xl bg-[#F7F4F3] p-3.5 space-y-1.5">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2 min-w-0">
                        <MemberAvatarBadge name={a.memberName} photoUrl={mem?.photoUrl} size="xs" />
                        <span className="text-xs font-bold text-[#171717] truncate">
                          {a.memberName}
                        </span>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <TaskSeenStatusBadge status={seenSt} />
                        <PillBadge
                          label={a.approvalStatus}
                          bgClass={
                            a.approvalStatus === 'APPROVED'
                              ? 'bg-[#ECF7D4]'
                              : a.approvalStatus === 'PENDING'
                                ? 'bg-[#FEF3C7]'
                                : 'bg-white'
                          }
                          textClass={
                            a.approvalStatus === 'APPROVED'
                              ? 'text-[#3F6212]'
                              : a.approvalStatus === 'PENDING'
                                ? 'text-[#B45309]'
                                : 'text-[#525252]'
                          }
                        />
                      </div>
                    </div>
                    <div className="flex items-center justify-between text-[11px] text-[#777777]">
                      <span>
                        {a.submissionCount} subs • {a.proofCount} proofs •{' '}
                        {seenMs > 0 ? `Seen ${formatMillisIst(seenMs)}` : seenSt === 'SUBMITTED' ? 'Submitted' : 'Not Seen yet'}
                      </span>
                      <span className="font-bold text-[#171717]">
                        Marks: {formatObtainedOverTotal(marksVal, maxPts)}
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Proof Attachments */}
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-sm font-bold text-[#171717] flex items-center gap-1.5">
                <Paperclip className="h-4 w-4 text-[#3478E8]" />
                Proofs &amp; Work Files ({attachments.filter((a) => !a.isReferenceDoc).length})
              </h3>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => setAllProofsOpen(true)}
                  data-testid="view-all-proofs-button"
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#171717] hover:bg-black text-white px-3 py-1.5 text-xs font-semibold shadow-xs"
                >
                  <LayoutGrid className="h-3.5 w-3.5 text-[#C8DE75]" />
                  View All Proofs
                </button>
                {(isPrivileged || (isAssignee && !accessWindowLocked)) && (
                  <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold hover:bg-blue-100">
                    <Upload className="h-3.5 w-3.5" />
                    {uploadingProof ? 'Uploading...' : 'Upload Proof'}
                    <input
                      type="file"
                      accept={ACCEPT_ALL_SUPPORTED_FILES}
                      multiple
                      onChange={handleProofUpload}
                      className="hidden"
                    />
                  </label>
                )}
              </div>
            </div>

            {attachments.filter((a) => !a.isReferenceDoc).length === 0 ? (
              <p className="rounded-2xl bg-[#F7F4F3] p-4 text-xs text-[#777777] text-center">
                No proof attachments uploaded yet (max 10 MB/file).
              </p>
            ) : (
              <div className="space-y-2.5">
                {attachments
                  .filter((a) => !a.isReferenceDoc)
                  .map((att) => (
                    <div key={att.id} className="rounded-2xl bg-[#F7F4F3] p-3 space-y-2">
                      {att.previewBase64 && (
                        <img
                          src={`data:${att.mimeType};base64,${att.previewBase64}`}
                          alt={att.fileName}
                          className="w-full max-h-40 object-cover rounded-xl border border-[#EBE7E5]"
                        />
                      )}
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2 min-w-0">
                          <FileText className="h-4 w-4 text-[#3478E8] shrink-0" />
                          <div className="min-w-0">
                            <p className="text-xs font-bold text-[#171717] truncate">{att.fileName}</p>
                            <p className="text-[11px] text-[#777777]">
                              {att.uploaderName} • {formatBytes(att.sizeBytes)}
                            </p>
                          </div>
                        </div>
                        <div className="flex items-center gap-1.5 flex-wrap justify-end">
                          <button
                            type="button"
                            onClick={() => setPreviewAttachment(att)}
                            className="inline-flex items-center gap-1 rounded-xl bg-white px-2.5 py-1 text-xs font-bold text-[#3478E8] shadow-xs hover:bg-[#E8F1FD]"
                            title="Preview file without downloading"
                          >
                            <Eye className="h-3.5 w-3.5" /> Preview
                          </button>
                          {att.downloadUrl ? (
                            <a
                              href={att.downloadUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              download={att.fileName}
                              className="inline-flex items-center gap-1 rounded-xl bg-[#171717] text-white px-2.5 py-1 text-xs font-bold shadow-xs hover:bg-black"
                              title="Download file"
                            >
                              <Download className="h-3.5 w-3.5 text-[#C8DE75]" /> Download
                            </a>
                          ) : att.previewBase64 ? (
                            <a
                              href={`data:${att.mimeType};base64,${att.previewBase64}`}
                              download={att.fileName}
                              className="inline-flex items-center gap-1 rounded-xl bg-[#171717] text-white px-2.5 py-1 text-xs font-bold shadow-xs hover:bg-black"
                              title="Download file"
                            >
                              <Download className="h-3.5 w-3.5 text-[#C8DE75]" /> Download
                            </a>
                          ) : null}
                          {(isPrivileged || att.uploaderUid === uid) && (
                            <button
                              type="button"
                              onClick={() => deleteAttachment(team.id, task.id, att.id)}
                              className="h-7 w-7 rounded-lg bg-white text-[#DC2626] flex items-center justify-center hover:bg-red-50"
                              title="Delete attachment"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </div>
                    </div>
                  ))}
              </div>
            )}
          </div>
        </div>
      </div>

      <ViewAllProofsModal
        open={allProofsOpen}
        taskTitle={task.title}
        attachments={attachments}
        submissions={submissions}
        isLoading={!loaded}
        currentUid={uid}
        isPrivileged={isPrivileged}
        onClose={() => setAllProofsOpen(false)}
        onPreviewAttachment={setPreviewAttachment}
        onDeleteAttachment={(attachmentId) => deleteAttachment(team.id, task.id, attachmentId)}
      />

      <FilePreviewModal
        open={Boolean(previewAttachment)}
        attachment={previewAttachment}
        onClose={() => setPreviewAttachment(null)}
        onShowToast={onShowToast}
      />

      {/* Cancel Task inline modal */}
      {cancelOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
          <form
            onSubmit={handleCancelSubmit}
            className="w-full max-w-md rounded-3xl bg-white p-6 space-y-4 shadow-xl"
          >
            <h3 className="text-base font-bold text-[#171717]">Cancel Task</h3>
            <textarea
              required
              rows={3}
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              placeholder="Reason for cancelling this task..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] p-3 text-sm"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setCancelOpen(false)}
                className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-xs font-semibold"
              >
                Keep Task
              </button>
              <button
                type="submit"
                className="rounded-2xl bg-[#D97706] text-white px-4 py-2 text-xs font-semibold"
              >
                Confirm Cancel
              </button>
            </div>
          </form>
        </div>
      )}

      <SubmitWorkModal
        open={submitOpen}
        task={task}
        nextRevisionNumber={myNextRevision}
        onClose={() => setSubmitOpen(false)}
        onSubmit={handleSubmitWork}
      />

      {reviewingSub && (
        <ReviewSubmissionModal
          open={Boolean(reviewingSub)}
          team={team}
          task={task}
          submission={reviewingSub}
          onClose={() => setReviewingSub(null)}
          onSaveObtainedMarks={handleSaveObtainedMarks}
          onReview={handleReview}
          onShowToast={onShowToast}
        />
      )}

      <ConfirmModal
        open={confirmDeleteOpen}
        title="Permanently Delete Task?"
        message={`Delete "${task.title}"? This action cannot be undone.`}
        confirmLabel="Delete Task"
        danger
        onClose={() => setConfirmDeleteOpen(false)}
        onConfirm={handleDelete}
      />

      {/* Keep Clock reference valid */}
      <span className="hidden">
        <Clock className="h-0 w-0" />
      </span>
    </div>
  );
};
