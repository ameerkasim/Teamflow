import React, { useEffect, useMemo, useState } from 'react';
import {
  Archive,
  Calendar,
  CalendarClock,
  Clock,
  Filter,
  Play,
  Plus,
  Search,
  Sparkles,
  Trash2,
  XCircle,
} from 'lucide-react';
import {
  SCHEDULE_STATUS_LABELS,
  SCHEDULE_TARGET_MODE_LABELS,
  TASK_STATUS_LABELS,
  parseTaskStatus,
  type ScheduleStatus,
  type ScheduledTask,
  type TaskAssignment,
  type TaskItem,
  type TaskStatus,
  type TeamMember,
} from '../types/models';
import {
  effectiveMaxPoints,
  effectiveSeenStatus,
  effectiveTaskPriority,
  formatPoints,
  isTaskAccessWindowLockedForMember,
  summarizeTaskSeen,
} from '../utils/analyticsAndPoints';
import { formatMillisIst, isTaskOverdue } from '../utils/istTime';
import {
  OverlappingAvatarGroup,
  PillBadge,
  TaskPriorityBadge,
  TaskSeenStatusBadge,
  TaskSeenSummaryBadge,
  TaskStatusBadge,
} from '../components/Badges';
import { RescheduleTaskModal } from '../components/TaskModals';

interface TasksPageProps {
  tasks: TaskItem[];
  scheduledTasks?: ScheduledTask[];
  storedAssignments?: TaskAssignment[];
  members: TeamMember[];
  uid: string;
  isPrivileged: boolean;
  initialTab?: 'ACTIVE' | 'SCHEDULED';
  onSelectTask: (taskId: string) => void;
  onOpenCreateTask: () => void;
  onRescheduleScheduled?: (
    scheduleId: string,
    newDate: string,
    newTime: string,
    newMillis: number
  ) => Promise<void>;
  onCancelScheduled?: (sched: ScheduledTask) => Promise<void>;
  onPublishScheduledNow?: (sched: ScheduledTask) => Promise<void>;
  onDeleteScheduled?: (sched: ScheduledTask) => Promise<void>;
}

const FILTER_OPTIONS: ('ALL' | TaskStatus)[] = [
  'ALL',
  'ASSIGNED',
  'IN_PROGRESS',
  'SUBMITTED',
  'APPROVED',
  'REJECTED',
  'BLOCKED',
  'CANCELLED',
];

const SCHEDULE_STATUS_STYLE: Record<ScheduleStatus, { bg: string; text: string; dot: string }> = {
  PENDING: { bg: 'bg-[#E8F1FD]', text: 'text-[#1D4ED8]', dot: '#3478E8' },
  PUBLISHING: { bg: 'bg-[#FEF3C7]', text: 'text-[#B45309]', dot: '#D97706' },
  PUBLISHED: { bg: 'bg-[#ECF7D4]', text: 'text-[#3F6212]', dot: '#65A30D' },
  CANCELLED: { bg: 'bg-[#EBE7E5]', text: 'text-[#525252]', dot: '#737373' },
  FAILED: { bg: 'bg-[#FEE2E2]', text: 'text-[#B91C1C]', dot: '#DC2626' },
};

function describeTargetAudience(sched: ScheduledTask): string {
  switch (sched.targetMode) {
    case 'ALL':
      return 'All Active Members';
    case 'DEPARTMENT':
      return `Dept: ${(sched.targetDepartments || []).join(', ') || 'None'}`;
    case 'ACADEMIC_YEAR':
      return `Year: ${(sched.targetAcademicYears || []).join(', ') || 'None'}`;
    case 'SECTION':
      return `Section: ${(sched.targetSections || []).join(', ') || 'None'}`;
    case 'INDIVIDUAL': {
      const count = sched.targetMemberUids?.length || 0;
      const preview = (sched.targetMemberNames || []).slice(0, 2).join(', ');
      return count > 0
        ? `${count} Student${count === 1 ? '' : 's'}${preview ? ` (${preview}${count > 2 ? '…' : ''})` : ''}`
        : 'Selected Students';
    }
    default:
      return SCHEDULE_TARGET_MODE_LABELS[sched.targetMode] || 'Targeted';
  }
}

export const TasksPage: React.FC<TasksPageProps> = ({
  tasks,
  scheduledTasks = [],
  storedAssignments = [],
  members,
  uid,
  isPrivileged,
  initialTab = 'ACTIVE',
  onSelectTask,
  onOpenCreateTask,
  onRescheduleScheduled,
  onCancelScheduled,
  onPublishScheduledNow,
  onDeleteScheduled,
}) => {
  const [activeTab, setActiveTab] = useState<'ACTIVE' | 'SCHEDULED'>(initialTab);
  useEffect(() => {
    setActiveTab(initialTab);
  }, [initialTab]);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | TaskStatus>('ALL');
  const [showArchived, setShowArchived] = useState(false);
  const [rescheduleTarget, setRescheduleTarget] = useState<ScheduledTask | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  const pendingScheduledCount = useMemo(
    () => scheduledTasks.filter((s) => s.status === 'PENDING' || s.status === 'PUBLISHING').length,
    [scheduledTasks]
  );

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return tasks.filter((t) => {
      if (!isPrivileged && !t.assigneeUids.includes(uid)) return false;
      if (!showArchived && t.archived) return false;
      if (showArchived && !t.archived) return false;
      if (statusFilter !== 'ALL' && parseTaskStatus(t.status) !== statusFilter) return false;
      if (q) {
        const match =
          t.title.toLowerCase().includes(q) ||
          t.category.toLowerCase().includes(q) ||
          t.assigneeNames.some((n) => n.toLowerCase().includes(q));
        if (!match) return false;
      }
      return true;
    });
  }, [tasks, isPrivileged, uid, showArchived, statusFilter, search]);

  const filteredScheduled = useMemo(() => {
    const q = search.trim().toLowerCase();
    return scheduledTasks.filter((s) => {
      if (!q) return true;
      return (
        s.title.toLowerCase().includes(q) ||
        s.category.toLowerCase().includes(q) ||
        describeTargetAudience(s).toLowerCase().includes(q)
      );
    });
  }, [scheduledTasks, search]);

  const effectiveTab = isPrivileged ? activeTab : 'ACTIVE';

  const runAction = async (id: string, fn?: () => Promise<void>) => {
    if (!fn) return;
    setBusyId(id);
    try {
      await fn();
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-5">
      {/* Controls Bar */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-4 sm:p-5 space-y-4 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="relative flex-1 min-w-[220px]">
            <Search className="h-4 w-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              data-global-search="true"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={
                effectiveTab === 'SCHEDULED'
                  ? 'Search scheduled tasks by title, category, or target audience...'
                  : 'Search tasks by title, category, or assignee...'
              }
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] pl-10 pr-10 py-2.5 text-sm text-[#171717] focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
            />
            <kbd className="hidden lg:inline-flex items-center justify-center absolute right-3 top-1/2 -translate-y-1/2 rounded-md border border-[#EBE7E5] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#777777] pointer-events-none">
              /
            </kbd>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {isPrivileged && (
              <div className="inline-flex rounded-2xl bg-[#F7F4F3] p-1 border border-[#EBE7E5]">
                <button
                  type="button"
                  onClick={() => setActiveTab('ACTIVE')}
                  className={`rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                    effectiveTab === 'ACTIVE'
                      ? 'bg-[#171717] text-white shadow-xs'
                      : 'text-[#525252] hover:text-[#171717]'
                  }`}
                >
                  Active Tasks
                </button>
                <button
                  type="button"
                  onClick={() => setActiveTab('SCHEDULED')}
                  className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                    effectiveTab === 'SCHEDULED'
                      ? 'bg-[#171717] text-[#C8DE75] shadow-xs'
                      : 'text-[#525252] hover:text-[#171717]'
                  }`}
                >
                  <CalendarClock className="h-3.5 w-3.5" />
                  Scheduled
                  {pendingScheduledCount > 0 && (
                    <span className="rounded-full bg-[#3478E8] text-white px-1.5 py-0.5 text-[10px] font-bold leading-none">
                      {pendingScheduledCount}
                    </span>
                  )}
                </button>
              </div>
            )}
            {isPrivileged && effectiveTab === 'ACTIVE' && (
              <button
                type="button"
                onClick={() => setShowArchived((v) => !v)}
                className={`inline-flex items-center gap-1.5 rounded-2xl border px-3.5 py-2.5 text-xs font-semibold transition ${
                  showArchived
                    ? 'bg-[#171717] text-white border-[#171717]'
                    : 'bg-white border-[#EBE7E5] text-[#525252] hover:bg-[#F7F4F3]'
                }`}
              >
                <Archive className="h-3.5 w-3.5" />
                {showArchived ? 'Viewing Archived' : 'Archived'}
              </button>
            )}
            {isPrivileged && (
              <button
                type="button"
                onClick={onOpenCreateTask}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold shadow-xs transition"
              >
                <Plus className="h-4 w-4 text-[#C8DE75]" /> New Task
              </button>
            )}
          </div>
        </div>

        {/* Status Chips (Active Tasks View) */}
        {effectiveTab === 'ACTIVE' && (
          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            <Filter className="h-3.5 w-3.5 text-[#777777] shrink-0" />
            {FILTER_OPTIONS.map((opt) => {
              const active = statusFilter === opt;
              return (
                <button
                  key={opt}
                  type="button"
                  onClick={() => setStatusFilter(opt)}
                  className={`rounded-full px-3 py-1 text-xs font-semibold whitespace-nowrap transition ${
                    active
                      ? 'bg-[#171717] text-white'
                      : 'bg-[#F7F4F3] text-[#525252] hover:bg-[#EBE7E5]'
                  }`}
                >
                  {opt === 'ALL' ? 'All Tasks' : TASK_STATUS_LABELS[opt]}
                </button>
              );
            })}
          </div>
        )}
      </div>

      {effectiveTab === 'SCHEDULED' ? (
        <div className="space-y-4">
          <div className="rounded-2xl bg-[#E8F1FD]/60 border border-[#3478E8]/20 px-4 py-3 flex flex-wrap items-center justify-between gap-2 text-xs text-[#1D4ED8]">
            <span className="font-semibold flex items-center gap-2">
              <CalendarClock className="h-4 w-4 shrink-0" />
              Scheduled tasks remain PENDING in Asia/Kolkata (IST) until an Admin reviews the due reminder and manually publishes them.
            </span>
            <span className="font-bold">{scheduledTasks.length} total</span>
          </div>

          {filteredScheduled.length === 0 ? (
            <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-2">
              <p className="text-sm font-bold text-[#171717]">No scheduled tasks yet</p>
              <p className="text-xs text-[#777777]">
                Click &ldquo;New Task&rdquo; and choose &ldquo;Schedule for Later (IST)&rdquo; to queue tasks for Admin review and manual publication.
              </p>
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
              {filteredScheduled.map((sched) => {
                const st = SCHEDULE_STATUS_STYLE[sched.status] || SCHEDULE_STATUS_STYLE.PENDING;
                const isBusy = busyId === sched.id;
                return (
                  <div
                    key={sched.id}
                    className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-col justify-between gap-4 shadow-xs"
                  >
                    <div className="space-y-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">
                          {sched.category}
                        </span>
                        <div className="flex items-center gap-1.5">
                          <PillBadge
                            label={SCHEDULE_STATUS_LABELS[sched.status] || sched.status}
                            bgClass={st.bg}
                            textClass={st.text}
                            dotColor={st.dot}
                          />
                        </div>
                      </div>

                      <h3 className="text-base font-bold text-[#171717] leading-snug line-clamp-2">
                        {sched.title}
                      </h3>

                      {sched.description && (
                        <p className="text-xs text-[#777777] line-clamp-2">{sched.description}</p>
                      )}

                      <div className="rounded-2xl bg-[#F7F4F3] p-3 space-y-1.5 text-xs">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-[#777777] font-medium">Publishes (IST):</span>
                          <span className="font-bold text-[#171717]">
                            {sched.scheduledPublishDate} {sched.scheduledPublishTime}
                          </span>
                        </div>
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-[#777777] font-medium">Target:</span>
                          <span className="font-semibold text-[#1D4ED8] truncate max-w-[180px]">
                            {describeTargetAudience(sched)}
                          </span>
                        </div>
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-[#777777] font-medium">Deadline:</span>
                          <span className="font-semibold text-[#525252]">
                            {sched.dueDurationHours
                              ? `${sched.dueDurationHours}h after publish`
                              : sched.dueDate
                                ? `${sched.dueDate} ${sched.dueTime || '18:00'} IST`
                                : '24h after publish'}
                          </span>
                        </div>
                      </div>

                      {sched.status === 'FAILED' && sched.failureReason && (
                        <div className="rounded-2xl bg-[#FEE2E2] px-3 py-2 text-[11px] font-semibold text-[#B91C1C]">
                          Failure: {sched.failureReason}
                        </div>
                      )}

                      {sched.status === 'PUBLISHED' && sched.publishedAtMillis && (
                        <p className="text-[11px] text-[#3F6212] font-semibold">
                          Published at {formatMillisIst(sched.publishedAtMillis)}
                        </p>
                      )}
                    </div>

                    <div className="pt-3 border-t border-[#EBE7E5] flex flex-wrap items-center justify-between gap-2">
                      {sched.status === 'PUBLISHED' && sched.publishedTaskId ? (
                        <button
                          type="button"
                          onClick={() => onSelectTask(sched.publishedTaskId!)}
                          className="rounded-xl bg-[#ECF7D4] hover:bg-[#dff0ba] text-[#3F6212] px-3 py-1.5 text-xs font-bold transition"
                        >
                          Open Published Task
                        </button>
                      ) : (
                        <div className="flex flex-wrap items-center gap-1.5">
                          {(sched.status === 'PENDING' || sched.status === 'FAILED') &&
                            onPublishScheduledNow && (
                              <button
                                type="button"
                                disabled={isBusy}
                                onClick={() =>
                                  void runAction(sched.id, () => onPublishScheduledNow(sched))
                                }
                                className="inline-flex items-center gap-1 rounded-xl bg-[#171717] hover:bg-black text-white px-2.5 py-1.5 text-xs font-semibold disabled:opacity-50"
                              >
                                <Play className="h-3 w-3 text-[#C8DE75]" />
                                {isBusy ? 'Working...' : 'Publish Now'}
                              </button>
                            )}
                          {(sched.status === 'PENDING' ||
                            sched.status === 'FAILED' ||
                            sched.status === 'CANCELLED') &&
                            onRescheduleScheduled && (
                              <button
                                type="button"
                                disabled={isBusy}
                                onClick={() => setRescheduleTarget(sched)}
                                className="inline-flex items-center gap-1 rounded-xl border border-[#EBE7E5] bg-white hover:bg-[#F7F4F3] text-[#171717] px-2.5 py-1.5 text-xs font-semibold disabled:opacity-50"
                              >
                                <Clock className="h-3 w-3" /> Reschedule
                              </button>
                            )}
                          {sched.status === 'PENDING' && onCancelScheduled && (
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => void runAction(sched.id, () => onCancelScheduled(sched))}
                              className="inline-flex items-center gap-1 rounded-xl bg-[#FEF3C7] hover:bg-[#fde68a] text-[#B45309] px-2.5 py-1.5 text-xs font-semibold disabled:opacity-50"
                            >
                              <XCircle className="h-3 w-3" /> Cancel
                            </button>
                          )}
                        </div>
                      )}

                      {sched.status !== 'PUBLISHING' && onDeleteScheduled && (
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={() => void runAction(sched.id, () => onDeleteScheduled(sched))}
                          aria-label={`Delete scheduled task ${sched.title}`}
                          className="inline-flex items-center justify-center h-8 w-8 rounded-xl text-[#B91C1C] hover:bg-[#FEE2E2] transition disabled:opacity-50 ml-auto"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      ) : filtered.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-2">
          <p className="text-sm font-bold text-[#171717]">No tasks match your current filters</p>
          <p className="text-xs text-[#777777]">
            {isPrivileged
              ? 'Create a new task or adjust the status/archive filter.'
              : 'No tasks are assigned to you under this filter.'}
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
          {filtered.map((task) => {
            const overdue = isTaskOverdue(task);
            const maxPts = effectiveMaxPoints(task);
            const seenSummary = isPrivileged
              ? summarizeTaskSeen(task, storedAssignments, members)
              : null;
            const myAssignment = !isPrivileged
              ? storedAssignments.find((a) => a.taskId === task.id && a.memberUid === uid)
              : undefined;
            const mySeenStatus = myAssignment ? effectiveSeenStatus(myAssignment) : 'NOT_SEEN';
            const priorityInfo = effectiveTaskPriority(task);
            const accessExpired = isTaskAccessWindowLockedForMember(task, myAssignment, isPrivileged);
            return (
              <button
                key={task.id}
                type="button"
                onClick={() => onSelectTask(task.id)}
                className="rounded-3xl bg-white hover:border-[#3478E8] border border-[#EBE7E5] p-5 text-left flex flex-col justify-between gap-4 shadow-xs transition"
              >
                <div className="space-y-2.5 w-full">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">
                      {task.category}
                    </span>
                    <div className="flex items-center gap-1.5 flex-wrap justify-end">
                      <TaskPriorityBadge
                        priority={priorityInfo.effectivePriority}
                        escalated={priorityInfo.escalated}
                        reason={priorityInfo.escalationReason}
                      />
                      {seenSummary ? (
                        <TaskSeenSummaryBadge summary={seenSummary} />
                      ) : (
                        <TaskSeenStatusBadge status={mySeenStatus} />
                      )}
                      {accessExpired && (
                        <PillBadge label="Access Expired" bgClass="bg-[#FEF3C7]" textClass="text-[#B45309]" />
                      )}
                      {overdue && (
                        <PillBadge label="Overdue" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" />
                      )}
                    </div>
                  </div>

                  <h3 className="text-base font-bold text-[#171717] leading-snug line-clamp-2">
                    {task.title}
                  </h3>

                  {task.description && (
                    <p className="text-xs text-[#777777] line-clamp-2">{task.description}</p>
                  )}

                  {/* Progress bar */}
                  <div className="space-y-1 pt-1">
                    <div className="flex justify-between text-[11px] font-semibold text-[#525252]">
                      <span>Progress</span>
                      <span>{task.progressPercent}%</span>
                    </div>
                    <div className="h-1.5 rounded-full bg-[#F0ECEA] overflow-hidden">
                      <div
                        className="h-full rounded-full bg-[#3478E8]"
                        style={{ width: `${Math.min(100, task.progressPercent)}%` }}
                      />
                    </div>
                  </div>
                </div>

                <div className="w-full pt-3 border-t border-[#EBE7E5] space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <OverlappingAvatarGroup
                      names={task.assigneeNames}
                      uids={task.assigneeUids}
                      members={members}
                    />
                    <TaskStatusBadge status={task.status} />
                  </div>

                  <div className="flex items-center justify-between text-[11px] text-[#777777]">
                    <span className="inline-flex items-center gap-1">
                      <Calendar className="h-3.5 w-3.5" />
                      Due {task.dueDate} {task.dueTime}
                    </span>
                    <span className="inline-flex items-center gap-1 font-semibold text-[#5B21B6]">
                      <Sparkles className="h-3 w-3" /> {formatPoints(maxPts)}
                    </span>
                  </div>
                  {task.loggedHours > 0 && (
                    <div className="flex items-center gap-1 text-[11px] text-[#777777]">
                      <Clock className="h-3 w-3" /> {task.loggedHours.toFixed(1)}h logged
                    </div>
                  )}
                </div>
              </button>
            );
          })}
        </div>
      )}

      {rescheduleTarget && onRescheduleScheduled && (
        <RescheduleTaskModal
          open={Boolean(rescheduleTarget)}
          taskTitle={rescheduleTarget.title}
          initialDate={rescheduleTarget.scheduledPublishDate}
          initialTime={rescheduleTarget.scheduledPublishTime}
          onClose={() => setRescheduleTarget(null)}
          onConfirm={async (newDate, newTime, newMillis) => {
            await onRescheduleScheduled(rescheduleTarget.id, newDate, newTime, newMillis);
          }}
        />
      )}
    </div>
  );
};
