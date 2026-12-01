import React, { useMemo, useState } from 'react';
import { Archive, Calendar, Clock, Filter, Plus, Search, Sparkles } from 'lucide-react';
import {
  TASK_STATUS_LABELS,
  parseTaskStatus,
  type TaskItem,
  type TaskStatus,
  type TeamMember,
} from '../types/models';
import { effectiveMaxPoints, formatPoints } from '../utils/analyticsAndPoints';
import { isTaskOverdue } from '../utils/istTime';
import {
  OverlappingAvatarGroup,
  PillBadge,
  TaskPriorityBadge,
  TaskStatusBadge,
} from '../components/Badges';

interface TasksPageProps {
  tasks: TaskItem[];
  members: TeamMember[];
  uid: string;
  isPrivileged: boolean;
  onSelectTask: (taskId: string) => void;
  onOpenCreateTask: () => void;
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

export const TasksPage: React.FC<TasksPageProps> = ({
  tasks,
  members,
  uid,
  isPrivileged,
  onSelectTask,
  onOpenCreateTask,
}) => {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | TaskStatus>('ALL');
  const [showArchived, setShowArchived] = useState(false);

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
              placeholder="Search tasks by title, category, or assignee..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] pl-10 pr-10 py-2.5 text-sm text-[#171717] focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
            />
            <kbd className="hidden lg:inline-flex items-center justify-center absolute right-3 top-1/2 -translate-y-1/2 rounded-md border border-[#EBE7E5] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#777777] pointer-events-none">
              /
            </kbd>
          </div>

          <div className="flex items-center gap-2.5">
            {isPrivileged && (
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

        {/* Status Chips */}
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
      </div>

      {/* Task Cards Grid */}
      {filtered.length === 0 ? (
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
                    <div className="flex items-center gap-1.5">
                      {overdue && (
                        <PillBadge label="Overdue" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" />
                      )}
                      <TaskPriorityBadge priority={task.priority} />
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
    </div>
  );
};
