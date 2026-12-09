import React, { useEffect, useMemo, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  Download,
  ExternalLink,
  FolderKanban,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import {
  type DailyUpdate,
  type PointTransaction,
  type ReportFormat,
  type TaskAssignment,
  type TaskAttachment,
  type TaskItem,
  type TaskSubmission,
  type Team,
  type TeamMember,
} from '../types/models';
import {
  adjustTaskMemberPoints,
  fetchAttachmentsForTask,
  fetchSubmissionsForTask,
} from '../services/taskService';
import { saveGeneratedReport } from '../services/teamService';
import {
  computeTaskCategorySummaries,
  effectiveObtainedMarks,
  effectiveSeenAtMillis,
  effectiveSeenStatus,
  effectiveTaskPriority,
  formatObtainedOverTotal,
  formatPoints,
  summarizeTaskSeen,
} from '../utils/analyticsAndPoints';
import { formatDurationMillis, formatMillisIst } from '../utils/istTime';
import { generateAndDownloadReport } from '../utils/reportExport';
import {
  PillBadge,
  TaskPriorityBadge,
  TaskSeenStatusBadge,
  TaskSeenSummaryBadge,
  TaskStatusBadge,
} from '../components/Badges';
import { ManualPointsAdjustmentModal } from '../components/TaskModals';

interface TaskCategoryPageProps {
  team: Team;
  uid: string;
  currentUserName: string;
  isPrivileged: boolean;
  tasks: TaskItem[];
  storedAssignments: TaskAssignment[];
  members: TeamMember[];
  pointTransactions: PointTransaction[];
  dailyUpdates: DailyUpdate[];
  onSelectTask: (taskId: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const TaskCategoryPage: React.FC<TaskCategoryPageProps> = ({
  team,
  uid,
  currentUserName,
  isPrivileged,
  tasks,
  storedAssignments,
  members,
  pointTransactions,
  dailyUpdates,
  onSelectTask,
  onShowToast,
}) => {
  const [expandedTaskId, setExpandedTaskId] = useState<string | null>(null);
  const [taskSubsMap, setTaskSubsMap] = useState<Record<string, TaskSubmission[]>>({});
  const [taskAttsMap, setTaskAttsMap] = useState<Record<string, TaskAttachment[]>>({});
  const [loadingDetails, setLoadingDetails] = useState(false);
  const [adjustTarget, setAdjustTarget] = useState<{
    task: TaskItem;
    assignment: TaskAssignment;
  } | null>(null);

  useEffect(() => {
    if (!expandedTaskId) return;
    let active = true;
    setLoadingDetails(true);
    Promise.all([
      fetchSubmissionsForTask(team.id, expandedTaskId, team.adminUid, isPrivileged, uid),
      fetchAttachmentsForTask(team.id, expandedTaskId, team.adminUid, isPrivileged, uid),
    ])
      .then(([subs, atts]) => {
        if (!active) return;
        setTaskSubsMap((p) => ({ ...p, [expandedTaskId]: subs }));
        setTaskAttsMap((p) => ({ ...p, [expandedTaskId]: atts }));
      })
      .finally(() => {
        if (active) setLoadingDetails(false);
      });
    return () => {
      active = false;
    };
  }, [expandedTaskId, team.id, team.adminUid, isPrivileged, uid]);

  const allSubs = useMemo(() => Object.values(taskSubsMap).flat(), [taskSubsMap]);
  const allAtts = useMemo(() => Object.values(taskAttsMap).flat(), [taskAttsMap]);

  const summaries = useMemo(
    () =>
      computeTaskCategorySummaries(
        tasks,
        storedAssignments,
        allSubs,
        allAtts,
        members,
        pointTransactions
      ),
    [tasks, storedAssignments, allSubs, allAtts, members, pointTransactions]
  );

  const handleExportTaskReport = async (task: TaskItem, format: ReportFormat) => {
    try {
      const subs =
        taskSubsMap[task.id] ||
        (await fetchSubmissionsForTask(team.id, task.id, team.adminUid, isPrivileged, uid));
      const atts =
        taskAttsMap[task.id] ||
        (await fetchAttachmentsForTask(team.id, task.id, team.adminUid, isPrivileged, uid));

      const res = await generateAndDownloadReport(
        {
          team,
          reportType: 'TASK_SUMMARY',
          title: `Task Report: ${task.title}`,
          dateRangeLabel: `Due ${task.dueDate} ${task.dueTime} IST`,
          tasks,
          dailyUpdates,
          members,
          assignments: storedAssignments,
          submissions: subs,
          attachments: atts,
          targetTask: task,
          generatedByName: currentUserName,
        },
        format
      );

      if (isPrivileged) {
        await saveGeneratedReport({
          team,
          reportType: 'TASK_SUMMARY',
          title: `Task Report: ${task.title}`,
          dateRangeLabel: `Due ${task.dueDate}`,
          targetTaskId: task.id,
          taskCount: res.taskCount,
          approvedCount: res.approvedCount,
          dailyUpdatesCount: res.dailyUpdatesCount,
          totalHours: res.totalHours,
          fileName: res.fileName,
          generatedByName: currentUserName,
        });
      }
      onShowToast(`${format} downloaded: ${res.fileName}`, 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : `${format} export failed.`, 'error');
    }
  };

  return (
    <div className="space-y-5">
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-3 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
            <FolderKanban className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Task Category &amp; Tracking Matrix</h2>
            <p className="text-xs text-[#777777]">
              Inspect per-assignee submission progress, proofs, IST timings, auto vs manual points, and
              export task PDFs.
            </p>
          </div>
        </div>
        <span className="rounded-full bg-[#F7F4F3] px-3.5 py-1.5 text-xs font-bold text-[#171717]">
          {summaries.length} Active Tasks
        </span>
      </div>

      {summaries.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-sm text-[#777777]">
          No active tasks found in this workspace.
        </div>
      ) : (
        <div className="space-y-3">
          {summaries.map((sum) => {
            const expanded = expandedTaskId === sum.task.id;
            return (
              <div
                key={sum.task.id}
                className="rounded-3xl bg-white border border-[#EBE7E5] overflow-hidden shadow-xs"
              >
                <div className="p-5 flex flex-wrap items-center justify-between gap-4">
                  <button
                    type="button"
                    onClick={() => setExpandedTaskId(expanded ? null : sum.task.id)}
                    className="flex items-start gap-3 text-left flex-1 min-w-[240px]"
                  >
                    <div className="mt-0.5 text-[#777777]">
                      {expanded ? (
                        <ChevronDown className="h-5 w-5" />
                      ) : (
                        <ChevronRight className="h-5 w-5" />
                      )}
                    </div>
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm sm:text-base font-bold text-[#171717]">
                          {sum.task.title}
                        </span>
                        <TaskStatusBadge status={sum.task.status} />
                        {(() => {
                          const pr = effectiveTaskPriority(sum.task);
                          return (
                            <TaskPriorityBadge
                              priority={pr.effectivePriority}
                              escalated={pr.escalated}
                              reason={pr.escalationReason}
                            />
                          );
                        })()}
                        <TaskSeenSummaryBadge
                          summary={summarizeTaskSeen(
                            sum.task,
                            storedAssignments,
                            members,
                            allSubs,
                            allAtts
                          )}
                        />
                      </div>
                      <p className="text-xs text-[#777777]">
                        Assigned: {sum.totalAssignedMembers} • Submitted: {sum.submittedCount} • Pending:{' '}
                        {sum.pendingReviewCount} • Approved: {sum.approvedCount} • Rejected:{' '}
                        {sum.rejectedCount}
                      </p>
                    </div>
                  </button>

                  <div className="flex flex-wrap items-center gap-2">
                    <span className="inline-flex items-center gap-1 rounded-full bg-[#ECF7D4] text-[#3F6212] px-3 py-1 text-xs font-bold">
                      <Sparkles className="h-3.5 w-3.5" />
                      {formatPoints(sum.totalFinalizedPointsEarned)} / {formatPoints(sum.maxAvailablePoints)}
                    </span>
                    {(['PDF', 'DOCX', 'XLSX'] as ReportFormat[]).map((fmt) => (
                      <button
                        key={fmt}
                        type="button"
                        onClick={() => handleExportTaskReport(sum.task, fmt)}
                        className="inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-2.5 py-1.5 text-xs font-semibold text-[#171717]"
                      >
                        <Download className="h-3 w-3" /> {fmt}
                      </button>
                    ))}
                    <button
                      type="button"
                      onClick={() => onSelectTask(sum.task.id)}
                      className="inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold"
                    >
                      Open <ExternalLink className="h-3 w-3" />
                    </button>
                  </div>
                </div>

                {expanded && (
                  <div className="border-t border-[#EBE7E5] bg-[#FAF8F7] p-5 space-y-3">
                    {loadingDetails && (
                      <p className="text-xs text-[#777777]">Refreshing submissions &amp; proofs...</p>
                    )}
                    <div className="overflow-x-auto">
                      <table className="w-full text-left text-xs">
                        <thead>
                          <tr className="border-b border-[#EBE7E5] text-[11px] uppercase tracking-wider text-[#777777]">
                            <th className="pb-2 pr-3">Member</th>
                            <th className="pb-2 pr-3">Seen</th>
                            <th className="pb-2 pr-3">Work / Approval</th>
                            <th className="pb-2 pr-3">Submissions / Proofs</th>
                            <th className="pb-2 pr-3">First Submitted (IST)</th>
                            <th className="pb-2 pr-3">Marks (Obt/Total)</th>
                            <th className="pb-2 pr-3">Auto Pts</th>
                            <th className="pb-2 pr-3">Final Pts</th>
                            <th className="pb-2 text-right">Action</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-[#EBE7E5]">
                          {sum.assignments.map((a) => {
                            const seenSt = effectiveSeenStatus(a);
                            const seenMs = effectiveSeenAtMillis(a);
                            const marksVal = effectiveObtainedMarks(a);
                            return (
                              <tr key={a.memberUid} className="align-middle">
                                <td className="py-3 pr-3 font-bold text-[#171717]">{a.memberName}</td>
                                <td className="py-3 pr-3">
                                  <TaskSeenStatusBadge status={seenSt} />
                                  {seenMs > 0 && (
                                    <span className="block text-[10px] text-[#777777] mt-0.5">
                                      {formatMillisIst(seenMs)}
                                    </span>
                                  )}
                                </td>
                                <td className="py-3 pr-3 space-x-1.5">
                                  <PillBadge label={a.workStatus} />
                                  <PillBadge
                                    label={a.approvalStatus}
                                    bgClass={
                                      a.approvalStatus === 'APPROVED'
                                        ? 'bg-[#ECF7D4]'
                                        : a.approvalStatus === 'PENDING'
                                          ? 'bg-[#FEF3C7]'
                                          : 'bg-[#F0ECEA]'
                                    }
                                  />
                                </td>
                                <td className="py-3 pr-3 text-[#525252]">
                                  {a.submissionCount} subs ({a.submissionStatus}) • {a.proofCount} proofs
                                </td>
                                <td className="py-3 pr-3 text-[#525252]">
                                  {a.firstSubmittedAtMillis > 0 ? (
                                    <>
                                      {formatMillisIst(a.firstSubmittedAtMillis)}
                                      <span className="block text-[10px] text-[#777777]">
                                        Elapsed: {formatDurationMillis(a.timeTakenMillis)}
                                      </span>
                                    </>
                                  ) : (
                                    '—'
                                  )}
                                </td>
                                <td className="py-3 pr-3 font-bold text-[#5B21B6]">
                                  {formatObtainedOverTotal(marksVal, sum.maxAvailablePoints)}
                                </td>
                                <td className="py-3 pr-3 font-semibold text-[#525252]">
                                  {formatPoints(a.autoPoints)}
                                </td>
                                <td className="py-3 pr-3 font-extrabold text-[#171717]">
                                  {formatPoints(a.finalPoints)}
                                </td>
                                <td className="py-3 text-right">
                                  {isPrivileged && a.approvalStatus === 'APPROVED' && (
                                    <button
                                      type="button"
                                      onClick={() => setAdjustTarget({ task: sum.task, assignment: a })}
                                      className="inline-flex items-center gap-1 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#EBE7E5]/50 px-2.5 py-1 text-[11px] font-semibold"
                                    >
                                      <SlidersHorizontal className="h-3 w-3" /> Adjust Pts
                                    </button>
                                  )}
                                </td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {adjustTarget && (
        <ManualPointsAdjustmentModal
          open={Boolean(adjustTarget)}
          task={adjustTarget.task}
          assignment={adjustTarget.assignment}
          onClose={() => setAdjustTarget(null)}
          onAdjust={async (adjustedPoints, reason) => {
            await adjustTaskMemberPoints({
              team,
              task: adjustTarget.task,
              assignment: adjustTarget.assignment,
              adjustedPoints,
              reason,
              actorName: currentUserName,
            });
            onShowToast('Points adjusted & leaderboard synced.', 'success');
          }}
        />
      )}
    </div>
  );
};
