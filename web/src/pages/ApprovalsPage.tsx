import React, { useEffect, useMemo, useState } from 'react';
import { ClipboardCheck, ExternalLink, History, RefreshCw, Sparkles } from 'lucide-react';
import {
  timestampToMillis,
  type ApprovalHistory,
  type PointAdjustment,
  type SubmissionReviewStatus,
  type TaskItem,
  type TaskSubmission,
  type Team,
} from '../types/models';
import {
  fetchSubmissionsForTask,
  reviewSubmission,
  saveSubmissionObtainedMarks,
} from '../services/taskService';
import {
  effectiveMaxPoints,
  effectiveTaskPriority,
  formatObtainedOverTotal,
  formatPoints,
} from '../utils/analyticsAndPoints';
import { formatMillisIst, formatTimestamp } from '../utils/istTime';
import { ReviewStatusBadge, TaskPriorityBadge } from '../components/Badges';
import { ReviewSubmissionModal } from '../components/TaskModals';

interface ApprovalsPageProps {
  team: Team;
  uid: string;
  currentUserName: string;
  isPrivileged: boolean;
  tasks: TaskItem[];
  approvalHistory: ApprovalHistory[];
  pointAdjustments: PointAdjustment[];
  onSelectTask: (taskId: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

interface PendingQueueEntry {
  task: TaskItem;
  submission: TaskSubmission;
}

export const ApprovalsPage: React.FC<ApprovalsPageProps> = ({
  team,
  uid,
  currentUserName,
  isPrivileged,
  tasks,
  approvalHistory,
  pointAdjustments,
  onSelectTask,
  onShowToast,
}) => {
  const [tab, setTab] = useState<'QUEUE' | 'HISTORY'>('QUEUE');
  const [queue, setQueue] = useState<PendingQueueEntry[]>([]);
  const [loading, setLoading] = useState(false);
  const [activeReview, setActiveReview] = useState<PendingQueueEntry | null>(null);

  const submittedTasks = useMemo(
    () => tasks.filter((t) => !t.archived && t.status === 'SUBMITTED'),
    [tasks]
  );

  const submittedTasksKey = useMemo(
    () => submittedTasks.map((t) => `${t.id}:${t.updatedAt}`).join('|'),
    [submittedTasks]
  );

  const loadQueue = async (isCancelled?: () => boolean) => {
    setLoading(true);
    try {
      const perTaskEntries = await Promise.all(
        submittedTasks.map(async (task) => {
          const subs = await fetchSubmissionsForTask(
            team.id,
            task.id,
            team.adminUid,
            isPrivileged,
            uid
          );
          return subs
            .filter((s) => s.reviewStatus === 'PENDING')
            .map((submission) => ({ task, submission }));
        })
      );
      if (isCancelled && isCancelled()) return;
      setQueue(perTaskEntries.flat());
    } catch (err: unknown) {
      if (isCancelled && isCancelled()) return;
      onShowToast(err instanceof Error ? err.message : 'Failed to load approval queue.', 'error');
    } finally {
      if (!isCancelled || !isCancelled()) {
        setLoading(false);
      }
    }
  };

  useEffect(() => {
    let cancelled = false;
    void loadQueue(() => cancelled);
    return () => {
      cancelled = true;
    };
  }, [team.id, team.adminUid, isPrivileged, uid, submittedTasksKey]);

  const handleReviewDecision = async (payload: {
    decision: SubmissionReviewStatus;
    feedback: string;
    manualAdjustedPoints: number | null;
    adjustmentReason: string;
  }) => {
    if (!activeReview) return;
    await reviewSubmission({
      task: activeReview.task,
      submission: activeReview.submission,
      decision: payload.decision,
      feedback: payload.feedback,
      reviewerName: currentUserName,
      manualAdjustedPoints: payload.manualAdjustedPoints,
      adjustmentReason: payload.adjustmentReason,
      team,
    });
    onShowToast(`Submission ${payload.decision.toLowerCase()}.`, 'success');
    await loadQueue();
  };

  const handleSaveMarks = async (obtainedMarks: number) => {
    if (!activeReview) return;
    const saved = await saveSubmissionObtainedMarks({
      team,
      task: activeReview.task,
      submission: activeReview.submission,
      obtainedMarks,
      actorName: currentUserName,
    });
    setActiveReview((prev) =>
      prev ? { ...prev, submission: { ...prev.submission, obtainedMarks: saved } } : prev
    );
    onShowToast(
      `Saved obtained marks: ${formatObtainedOverTotal(saved, effectiveMaxPoints(activeReview.task))} (Pending).`,
      'success'
    );
    await loadQueue();
  };

  return (
    <div className="space-y-5">
      {/* Header Tabs */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#F1DCE8] text-[#86198F] flex items-center justify-center">
            <ClipboardCheck className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Approvals &amp; Review Audit</h2>
            <p className="text-xs text-[#777777]">
              Approve or request revisions on member submissions and award leaderboard points.
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setTab('QUEUE')}
            className={`rounded-2xl px-4 py-2 text-xs font-bold transition ${
              tab === 'QUEUE' ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
            }`}
          >
            Pending Queue ({queue.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('HISTORY')}
            className={`rounded-2xl px-4 py-2 text-xs font-bold transition ${
              tab === 'HISTORY' ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
            }`}
          >
            Audit History ({approvalHistory.length})
          </button>
          <button
            type="button"
            onClick={() => void loadQueue()}
            className="h-9 w-9 rounded-2xl border border-[#EBE7E5] flex items-center justify-center text-[#525252] hover:bg-[#F7F4F3]"
            title="Refresh queue"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {tab === 'QUEUE' ? (
        queue.length === 0 ? (
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-2">
            <p className="text-sm font-bold text-[#171717]">No pending submissions</p>
            <p className="text-xs text-[#777777]">
              All submitted tasks have been reviewed. Submitted items will appear here in real time.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            {queue.map(({ task, submission }) => {
              const ms =
                submission.submittedAtMillis > 0
                  ? submission.submittedAtMillis
                  : timestampToMillis(submission.createdAt);
              return (
                <div
                  key={submission.id}
                  className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-start justify-between gap-4 shadow-xs"
                >
                  <div className="space-y-2 flex-1 min-w-[260px]">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
                        {submission.memberName} • Rev #{submission.revisionNumber}
                      </span>
                      <ReviewStatusBadge status={submission.reviewStatus} />
                      {(() => {
                        const pr = effectiveTaskPriority(task);
                        return (
                          <TaskPriorityBadge
                            priority={pr.effectivePriority}
                            escalated={pr.escalated}
                            reason={pr.escalationReason}
                          />
                        );
                      })()}
                      <span className="inline-flex items-center gap-1 rounded-full bg-[#E6D9F5] text-[#5B21B6] px-2.5 py-0.5 text-[11px] font-bold">
                        <Sparkles className="h-3 w-3" /> Auto {formatPoints(submission.autoCalculatedPoints)}
                      </span>
                      {submission.obtainedMarks != null && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-[#ECF7D4] text-[#3F6212] px-2.5 py-0.5 text-[11px] font-bold">
                          Marks: {formatObtainedOverTotal(submission.obtainedMarks, effectiveMaxPoints(task))}
                        </span>
                      )}
                    </div>
                    <h3 className="text-base font-bold text-[#171717]">{task.title}</h3>
                    <p className="text-sm text-[#525252]">{submission.workCompleted}</p>
                    <p className="text-xs text-[#777777]">
                      Submitted {ms > 0 ? formatMillisIst(ms) : 'Recently'} • {submission.progressPercent}% •{' '}
                      {submission.hoursSpent}h spent
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => onSelectTask(task.id)}
                      className="inline-flex items-center gap-1 rounded-2xl border border-[#EBE7E5] px-3.5 py-2 text-xs font-semibold text-[#525252] hover:bg-[#F7F4F3]"
                    >
                      Details <ExternalLink className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setActiveReview({ task, submission })}
                      className="rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2 text-xs font-semibold"
                    >
                      Review &amp; Decide
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <History className="h-4 w-4 text-[#3478E8]" /> Review Decisions ({approvalHistory.length})
            </h3>
            {approvalHistory.length === 0 ? (
              <p className="text-xs text-[#777777] py-6 text-center">No review decisions recorded yet.</p>
            ) : (
              <div className="space-y-2.5 max-h-[540px] overflow-y-auto pr-1">
                {approvalHistory.map((h) => (
                  <div key={h.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 text-xs space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-bold text-[#171717]">{h.taskTitle}</span>
                      <ReviewStatusBadge status={h.decision} />
                    </div>
                    <p className="text-[#525252]">
                      Member: <strong>{h.memberName}</strong> • Reviewer: {h.reviewerName}
                    </p>
                    <p className="text-[#777777]">{h.feedback}</p>
                    <p className="text-[11px] text-[#777777]">{formatTimestamp(h.createdAt)}</p>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-[#A66BE8]" /> Manual Point Adjustments ({pointAdjustments.length})
            </h3>
            {pointAdjustments.length === 0 ? (
              <p className="text-xs text-[#777777] py-6 text-center">No manual point adjustments yet.</p>
            ) : (
              <div className="space-y-2.5 max-h-[540px] overflow-y-auto pr-1">
                {pointAdjustments.map((adj) => (
                  <div key={adj.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 text-xs space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-bold text-[#171717]">
                        {adj.memberName} • {adj.taskTitle}
                      </span>
                      <span className="font-extrabold text-[#5B21B6]">
                        {formatPoints(adj.previousPoints)} → {formatPoints(adj.finalPoints)}
                      </span>
                    </div>
                    <p className="text-[#525252]">Reason: {adj.reason}</p>
                    <p className="text-[11px] text-[#777777]">
                      By {adj.adjustedByName} • {formatTimestamp(adj.createdAt)}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {activeReview && (
        <ReviewSubmissionModal
          open={Boolean(activeReview)}
          team={team}
          task={activeReview.task}
          submission={activeReview.submission}
          onClose={() => setActiveReview(null)}
          onSaveObtainedMarks={handleSaveMarks}
          onReview={handleReviewDecision}
          onShowToast={onShowToast}
        />
      )}
    </div>
  );
};
