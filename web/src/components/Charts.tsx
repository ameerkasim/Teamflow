import React, { useMemo, useState } from 'react';
import { parseTaskStatus, type TaskItem } from '../types/models';
import {
  computeTaskStatusBarData,
  type MemberPerformanceSnapshot,
  type TaskStatusBarPoint,
} from '../utils/analyticsAndPoints';
import { type JoinRequestActivityEvent } from '../utils/joinRequestActivity';

export interface TaskProgressMetrics {
  totalActiveTasks: number;
  nonCancelledTasks: number;
  completedCount: number;
  pendingCount: number;
  inProgressCount: number;
  submittedCount: number;
  approvedCount: number;
  rejectedOrBlockedCount: number;
  overallCompletionPercent: number;
}

export function computeTaskProgressMetrics(
  tasks: TaskItem[],
  memberUid?: string | null
): TaskProgressMetrics {
  const scoped = tasks.filter((t) => {
    if (t.archived) return false;
    if (memberUid) return t.assigneeUids.includes(memberUid);
    return true;
  });

  const nonCancelled = scoped.filter((t) => parseTaskStatus(t.status) !== 'CANCELLED');
  const approvedCount = scoped.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length;
  const submittedCount = scoped.filter((t) => parseTaskStatus(t.status) === 'SUBMITTED').length;
  const inProgressCount = scoped.filter((t) => parseTaskStatus(t.status) === 'IN_PROGRESS').length;
  const pendingCount = scoped.filter((t) => parseTaskStatus(t.status) === 'ASSIGNED').length;
  const rejectedOrBlockedCount = scoped.filter((t) => {
    const s = parseTaskStatus(t.status);
    return s === 'REJECTED' || s === 'BLOCKED';
  }).length;

  const overallCompletionPercent =
    nonCancelled.length > 0 ? Math.round((approvedCount * 100) / nonCancelled.length) : 0;

  return {
    totalActiveTasks: scoped.length,
    nonCancelledTasks: nonCancelled.length,
    completedCount: approvedCount,
    pendingCount,
    inProgressCount,
    submittedCount,
    approvedCount,
    rejectedOrBlockedCount,
    overallCompletionPercent,
  };
}

function pctOf(count: number, total: number): number {
  if (total <= 0) return 0;
  return Math.min(100, Math.round((count * 100) / total));
}

const BAR_PALETTE: Record<
  TaskStatusBarPoint['stageKey'],
  { fill: string; stroke: string; badgeBg: string; badgeText: string }
> = {
  ASSIGNED: {
    fill: '#F59E0B',
    stroke: '#D97706',
    badgeBg: 'bg-[#FEF3C7]',
    badgeText: 'text-[#B45309]',
  },
  IN_PROGRESS: {
    fill: '#7C3AED',
    stroke: '#6D28D9',
    badgeBg: 'bg-[#EDE9FE]',
    badgeText: 'text-[#5B21B6]',
  },
  SUBMITTED: {
    fill: '#2563EB',
    stroke: '#1D4ED8',
    badgeBg: 'bg-[#DBEAFE]',
    badgeText: 'text-[#1E40AF]',
  },
  APPROVED: {
    fill: '#16A34A',
    stroke: '#15803D',
    badgeBg: 'bg-[#DCFCE7]',
    badgeText: 'text-[#15803D]',
  },
};

export const TaskStatusBarChart: React.FC<{
  tasks: TaskItem[];
  memberUid?: string | null;
  title?: string;
  subtitle?: string;
}> = ({
  tasks,
  memberUid = null,
  title = 'Task Status Overview',
  subtitle = 'Live task counts across Assigned, In Progress, Submitted, and Approved',
}) => {
  const summary = useMemo(
    () => computeTaskStatusBarData(tasks, memberUid),
    [tasks, memberUid]
  );
  const [selectedStage, setSelectedStage] = useState<TaskStatusBarPoint['stageKey'] | null>(null);

  const activeBar = useMemo(() => {
    if (selectedStage) {
      return summary.bars.find((b) => b.stageKey === selectedStage) || null;
    }
    return summary.bars.find((b) => b.count > 0) || summary.bars[0] || null;
  }, [selectedStage, summary.bars]);

  const svgWidth = 640;
  const svgHeight = 276;
  const padLeft = 44;
  const padRight = 24;
  const padTop = 30;
  const padBottom = 46;
  const plotWidth = svgWidth - padLeft - padRight;
  const plotHeight = svgHeight - padTop - padBottom;

  const yMax = Math.max(4, Math.ceil(Math.max(1, summary.maxCount) / 4) * 4);
  const yTicks = [0, yMax / 4, yMax / 2, (yMax * 3) / 4, yMax];
  const yForCount = (count: number) =>
    padTop + plotHeight * (1 - Math.max(0, Math.min(yMax, count)) / yMax);

  const slotWidth = summary.bars.length > 0 ? plotWidth / summary.bars.length : plotWidth;
  const barWidth = Math.min(64, Math.max(32, slotWidth * 0.44));

  return (
    <div
      className="rounded-3xl bg-white border border-[#EBE7E5] p-5 sm:p-6 shadow-xs space-y-4"
      data-testid="task-bar-chart"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-base font-bold text-[#171717]">{title}</h3>
          <p className="text-xs text-[#777777] mt-0.5">
            {subtitle} • {summary.totalActiveTasks} active task(s)
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span className="rounded-full bg-[#ECF7D4] text-[#3F6212] text-xs font-bold px-3 py-1">
            {summary.overallCompletionPercent}% Approved
          </span>
        </div>
      </div>

      {summary.totalActiveTasks === 0 ? (
        <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] px-4 py-10 text-center space-y-1">
          <p className="text-sm font-bold text-[#171717]">No active tasks to plot yet</p>
          <p className="text-xs text-[#777777]">
            Assign or start tasks to view live counts across Assigned, In Progress, Submitted, and Approved.
          </p>
        </div>
      ) : (
        <div className="space-y-3">
          <div className="rounded-2xl bg-[#F7F4F3]/70 border border-[#EBE7E5] p-3 sm:p-4">
            <svg
              viewBox={`0 0 ${svgWidth} ${svgHeight}`}
              className="w-full h-auto max-h-[296px] select-none overflow-visible"
              role="img"
              aria-label="Task status vertical bar chart"
            >
              {/* Horizontal Count Gridlines */}
              {yTicks.map((tick) => {
                const y = yForCount(tick);
                return (
                  <g key={tick}>
                    <line
                      x1={padLeft}
                      y1={y}
                      x2={svgWidth - padRight}
                      y2={y}
                      stroke="#E2DDD9"
                      strokeDasharray={tick === 0 ? undefined : '4 4'}
                      strokeWidth={1}
                    />
                    <text
                      x={padLeft - 8}
                      y={y + 4}
                      textAnchor="end"
                      fontSize="11"
                      fontWeight="600"
                      fill="#777777"
                    >
                      {tick}
                    </text>
                  </g>
                );
              })}

              {/* 4 Vertical Bars */}
              {summary.bars.map((bar, idx) => {
                const cx = padLeft + slotWidth * idx + slotWidth / 2;
                const isSelected = activeBar?.stageKey === bar.stageKey;
                const palette = BAR_PALETTE[bar.stageKey];
                const baseY = yForCount(0);
                const topY = bar.count > 0 ? yForCount(bar.count) : baseY - 3;
                const barHeight = Math.max(bar.count > 0 ? 8 : 3, baseY - topY);

                return (
                  <g
                    key={bar.stageKey}
                    className="cursor-pointer"
                    onMouseEnter={() => setSelectedStage(bar.stageKey)}
                    onClick={() => setSelectedStage(bar.stageKey)}
                    role="button"
                    tabIndex={0}
                    aria-label={`${bar.label}: ${bar.count} tasks`}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setSelectedStage(bar.stageKey);
                      }
                    }}
                  >
                    <rect
                      x={cx - slotWidth * 0.44}
                      y={padTop - 8}
                      width={slotWidth * 0.88}
                      height={plotHeight + 12}
                      rx={12}
                      fill={isSelected ? '#FFFFFF' : 'transparent'}
                      stroke={isSelected ? '#D6D0CC' : 'transparent'}
                      strokeWidth={1}
                    />

                    {/* Numeric Value Above Every Bar */}
                    <text
                      x={cx}
                      y={topY - 8}
                      textAnchor="middle"
                      fontSize="13"
                      fontWeight="700"
                      fill={bar.count > 0 ? '#171717' : '#777777'}
                      data-testid={`bar-count-${bar.stageKey.toLowerCase()}`}
                    >
                      {bar.count}
                    </text>

                    {/* Vertical Bar */}
                    <rect
                      x={cx - barWidth / 2}
                      y={baseY - barHeight}
                      width={barWidth}
                      height={barHeight}
                      rx={6}
                      fill={bar.count > 0 ? palette.fill : '#CFC9C4'}
                      stroke={bar.count > 0 ? palette.stroke : '#B8B0AA'}
                      strokeWidth={1.2}
                    />

                    {/* X-Axis Category Label */}
                    <text
                      x={cx}
                      y={svgHeight - 18}
                      textAnchor="middle"
                      fontSize="12"
                      fontWeight={isSelected ? '700' : '600'}
                      fill="#171717"
                    >
                      {bar.label}
                    </text>
                  </g>
                );
              })}
            </svg>
          </div>

          {/* Interactive Selected Stage Detail Strip */}
          {activeBar && (
            <div
              className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] px-4 py-3 flex flex-wrap items-center justify-between gap-3 text-xs"
              data-testid="bar-detail-bar"
            >
              <div className="flex items-center gap-2">
                <span
                  className="h-3 w-3 rounded-sm"
                  style={{ backgroundColor: BAR_PALETTE[activeBar.stageKey].fill }}
                />
                <span className="font-bold text-[#171717]">{activeBar.label}</span>
                <span className="text-[#777777]">
                  ({activeBar.count} {activeBar.count === 1 ? 'task' : 'tasks'})
                </span>
              </div>

              {activeBar.count === 0 ? (
                <span className="text-[#777777] font-medium">No active tasks in this stage</span>
              ) : (
                <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-[#525252] font-medium">
                  <span>
                    Share:{' '}
                    <strong className="text-[#171717]">{activeBar.percentOfActive}% of active</strong>
                  </span>
                  <span>
                    Hours:{' '}
                    <strong className="text-[#171717]">
                      {activeBar.loggedHours}h / {activeBar.estimatedHours}h
                    </strong>
                  </span>
                </div>
              )}
            </div>
          )}

          {/* Legend */}
          <div className="flex flex-wrap items-center gap-x-5 gap-y-1.5 text-[11px] text-[#777777]">
            {summary.bars.map((bar) => (
              <span key={bar.stageKey} className="inline-flex items-center gap-1.5">
                <span
                  className="h-2.5 w-2.5 rounded-xs"
                  style={{ backgroundColor: BAR_PALETTE[bar.stageKey].fill }}
                />
                {bar.label}: <strong className="text-[#171717]">{bar.count}</strong>
              </span>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};

export const TaskProgressOverview: React.FC<{
  tasks: TaskItem[];
  memberUid?: string | null;
  title?: string;
  subtitle?: string;
}> = ({
  tasks,
  memberUid = null,
  title = 'Task Progress Overview',
  subtitle = 'Live completion status across active assignments',
}) => {
  const m = computeTaskProgressMetrics(tasks, memberUid);
  const denom = Math.max(1, m.nonCancelledTasks);

  const rows = [
    {
      label: 'Overall Task Completion',
      count: m.completedCount,
      totalLabel: `${m.completedCount} / ${m.nonCancelledTasks}`,
      percent: m.overallCompletionPercent,
      barClass: 'bg-[#171717]',
      badgeClass: 'bg-[#ECF7D4] text-[#3F6212]',
    },
    {
      label: 'Completed Tasks',
      count: m.completedCount,
      totalLabel: String(m.completedCount),
      percent: pctOf(m.completedCount, denom),
      barClass: 'bg-[#65A30D]',
      badgeClass: 'bg-[#ECF7D4] text-[#3F6212]',
    },
    {
      label: 'Pending Tasks (Assigned)',
      count: m.pendingCount,
      totalLabel: String(m.pendingCount),
      percent: pctOf(m.pendingCount, denom),
      barClass: 'bg-[#3478E8]',
      badgeClass: 'bg-[#E8F1FD] text-[#1D4ED8]',
    },
    {
      label: 'In Progress Tasks',
      count: m.inProgressCount,
      totalLabel: String(m.inProgressCount),
      percent: pctOf(m.inProgressCount, denom),
      barClass: 'bg-[#A66BE8]',
      badgeClass: 'bg-[#F1DCE8] text-[#7E22CE]',
    },
    {
      label: 'Submitted Tasks (Awaiting Review)',
      count: m.submittedCount,
      totalLabel: String(m.submittedCount),
      percent: pctOf(m.submittedCount, denom),
      barClass: 'bg-[#D97706]',
      badgeClass: 'bg-[#FEF3C7] text-[#B45309]',
    },
    {
      label: 'Approved Tasks',
      count: m.approvedCount,
      totalLabel: String(m.approvedCount),
      percent: pctOf(m.approvedCount, denom),
      barClass: 'bg-[#16A34A]',
      badgeClass: 'bg-[#DCFCE7] text-[#166534]',
    },
  ];

  return (
    <div
      className="rounded-3xl bg-white border border-[#EBE7E5] p-5 sm:p-6 shadow-xs space-y-4"
      data-testid="task-progress-overview"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-base font-bold text-[#171717]">{title}</h3>
          <p className="text-xs text-[#777777]">
            {subtitle} • {m.nonCancelledTasks} active task(s)
          </p>
        </div>
        <span className="rounded-full bg-[#ECF7D4] text-[#3F6212] text-xs font-bold px-3 py-1">
          {m.overallCompletionPercent}% Overall Complete
        </span>
      </div>

      <div className="space-y-3">
        {rows.map((row) => (
          <div key={row.label} className="space-y-1.5">
            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="font-semibold text-[#171717]">{row.label}</span>
              <div className="flex items-center gap-2">
                <span className={`rounded-full px-2 py-0.5 text-[11px] font-bold ${row.badgeClass}`}>
                  {row.totalLabel}
                </span>
                <span className="w-10 text-right font-bold text-[#525252]">{row.percent}%</span>
              </div>
            </div>
            <div className="h-2.5 w-full rounded-full bg-[#F0ECEA] overflow-hidden">
              <div
                className={`h-full rounded-full ${row.barClass} transition-all duration-700 ease-out`}
                style={{ width: `${row.percent}%` }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const MemberDeliveryProgressList: React.FC<{
  members: MemberPerformanceSnapshot[];
}> = ({ members }) => {
  if (members.length === 0) return null;
  return (
    <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 shadow-xs space-y-3">
      <div>
        <h3 className="text-base font-bold text-[#171717]">Member Delivery Progress</h3>
        <p className="text-xs text-[#777777]">Completion rate, on-time delivery, and hours logged</p>
      </div>
      <div className="space-y-3">
        {members.map((m) => (
          <div key={m.memberUid} className="rounded-2xl bg-[#F7F4F3] p-3.5 space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-sm font-bold text-[#171717]">{m.displayName}</span>
              <div className="flex items-center gap-3 text-xs text-[#525252] font-medium">
                <span>
                  {m.approvedCount}/{m.assignedCount} Approved ({m.completionRatePercent}%)
                </span>
                <span>{m.onTimeRatePercent}% On-Time</span>
                <span>{m.totalHoursLogged.toFixed(1)}h</span>
              </div>
            </div>
            <div className="h-2 rounded-full bg-[#EBE7E5] overflow-hidden">
              <div
                className="h-full rounded-full bg-[#3478E8] transition-all duration-700 ease-out"
                style={{ width: `${Math.min(100, m.completionRatePercent)}%` }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const JoinRequestsActivityLog: React.FC<{
  events: JoinRequestActivityEvent[];
}> = ({ events }) => {
  if (events.length === 0) return null;
  return (
    <div className="space-y-2">
      <h4 className="text-xs font-bold uppercase tracking-wider text-[#777777]">
        Join Request Activity Log
      </h4>
      <div className="space-y-2 max-h-60 overflow-y-auto pr-1">
        {events.slice(0, 20).map((ev) => (
          <div
            key={ev.id}
            className="flex items-start justify-between gap-3 rounded-xl bg-[#F7F4F3] px-3 py-2.5 text-xs"
          >
            <div>
              <p className="font-semibold text-[#171717]">
                {ev.applicantName}{' '}
                <span className="font-normal text-[#777777]">
                  {ev.type === 'SUBMITTED'
                    ? 'requested to join'
                    : ev.type === 'ACCEPTED'
                      ? `approved by ${ev.adminName || 'Admin'}`
                      : `declined by ${ev.adminName || 'Admin'}`}
                </span>
              </p>
              {ev.note && <p className="text-[#777777] mt-0.5">{ev.note}</p>}
            </div>
            <span className="text-[11px] text-[#777777] whitespace-nowrap">{ev.formattedTimestamp}</span>
          </div>
        ))}
      </div>
    </div>
  );
};
