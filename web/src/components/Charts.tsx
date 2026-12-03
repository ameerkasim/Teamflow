import React from 'react';
import {
  type DailyProductivityBreakdown,
  type MemberPerformanceSnapshot,
  type TeamAnalyticsSnapshot,
  type ThirtyDayProductivitySummary,
} from '../utils/analyticsAndPoints';
import { parseJoinRequestStatus, type WorkspaceJoinRequest } from '../types/models';
import { type JoinRequestActivityEvent } from '../utils/joinRequestActivity';

export const ThirtyDayProductivityBarChart: React.FC<{
  summary: ThirtyDayProductivitySummary;
}> = ({ summary }) => {
  const maxVal = Math.max(
    1,
    ...summary.days.map((d) => Math.max(d.completedCount, d.pendingCount, d.completedCount + d.pendingCount))
  );

  return (
    <div className="rounded-3xl bg-[#27272A] text-white p-5 sm:p-6 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-zinc-400">
            Last 30 Days Productivity
          </p>
          <h3 className="text-base sm:text-lg font-bold text-white mt-0.5">
            Completed vs Pending Tasks
          </h3>
        </div>
        <div className="flex items-center gap-4 text-xs">
          <span className="inline-flex items-center gap-1.5 text-zinc-200 font-medium">
            <span className="h-2.5 w-2.5 rounded-sm bg-[#C8DE75]" />
            Completed ({summary.totalCompleted})
          </span>
          <span className="inline-flex items-center gap-1.5 text-zinc-300 font-medium">
            <span className="h-2.5 w-2.5 rounded-sm bg-[#52525B]" />
            Pending ({summary.totalPending})
          </span>
        </div>
      </div>

      <div className="h-36 flex items-end gap-1 pt-2">
        {summary.days.map((day) => {
          const compPct = Math.round((day.completedCount / maxVal) * 100);
          const pendPct = Math.round((day.pendingCount / maxVal) * 100);
          return (
            <div
              key={day.isoDate}
              className="flex-1 flex flex-col items-center justify-end h-full group relative"
              title={`${day.shortDateLabel}: ${day.completedCount} completed, ${day.pendingCount} pending`}
            >
              <div className="w-full flex flex-col items-center justify-end gap-0.5 h-full">
                {day.pendingCount > 0 && (
                  <div
                    className="w-full rounded-t-sm bg-[#52525B] transition-all group-hover:bg-zinc-400"
                    style={{ height: `${Math.max(8, pendPct)}%` }}
                  />
                )}
                {day.completedCount > 0 && (
                  <div
                    className="w-full rounded-t-sm bg-[#C8DE75] transition-all group-hover:bg-[#d8eb93]"
                    style={{ height: `${Math.max(8, compPct)}%` }}
                  />
                )}
                {day.completedCount === 0 && day.pendingCount === 0 && (
                  <div className="w-full h-1 rounded-full bg-zinc-700/60" />
                )}
              </div>
            </div>
          );
        })}
      </div>

      <div className="flex justify-between text-[11px] text-zinc-400 mt-2 border-t border-zinc-700/60 pt-2">
        <span>{summary.days[0]?.shortDateLabel || ''}</span>
        <span>{summary.days[Math.floor(summary.days.length / 2)]?.shortDateLabel || ''}</span>
        <span>{summary.days[summary.days.length - 1]?.shortDateLabel || 'Today'}</span>
      </div>
    </div>
  );
};

export const WeeklyProductivityChart: React.FC<{
  breakdowns: DailyProductivityBreakdown[];
}> = ({ breakdowns }) => {
  const maxDayVal = Math.max(
    1,
    ...breakdowns.map((b) =>
      Math.max(b.approvedCount + b.submittedCount + b.assignedCount + b.inProgressCount, Math.ceil(b.hoursLogged))
    )
  );

  return (
    <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 shadow-xs">
      <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
        <div>
          <h3 className="text-base font-bold text-[#171717]">Weekly Productivity (Mon–Sun IST)</h3>
          <p className="text-xs text-[#777777]">Task completions &amp; logged hours by day</p>
        </div>
        <div className="flex items-center gap-3 text-xs font-medium text-[#525252]">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-sm bg-[#3478E8]" /> Approved
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-sm bg-[#C8DE75]" /> Hours
          </span>
        </div>
      </div>

      <div className="grid grid-cols-7 gap-2 items-end h-44 pt-2">
        {breakdowns.map((day) => {
          const approvedH = Math.round((day.approvedCount / maxDayVal) * 100);
          const hoursH = Math.round((day.hoursLogged / maxDayVal) * 100);
          return (
            <div
              key={day.isoDate}
              className="flex flex-col items-center justify-end h-full gap-1.5"
              title={`${day.dayLabel} (${day.isoDate}): ${day.approvedCount} approved, ${day.dailyUpdatesCount} daily updates, ${day.hoursLogged.toFixed(1)}h`}
            >
              <div className="flex items-end justify-center gap-1 w-full h-32">
                <div
                  className="w-3 sm:w-4 rounded-t-md bg-[#3478E8] transition-all"
                  style={{ height: `${day.approvedCount > 0 ? Math.max(10, approvedH) : 3}%` }}
                />
                <div
                  className="w-3 sm:w-4 rounded-t-md bg-[#C8DE75] transition-all"
                  style={{ height: `${day.hoursLogged > 0 ? Math.max(10, hoursH) : 3}%` }}
                />
              </div>
              <span className="text-[11px] font-semibold text-[#525252]">{day.dayLabel}</span>
              <span className="text-[10px] text-[#777777]">{day.hoursLogged.toFixed(1)}h</span>
            </div>
          );
        })}
      </div>
    </div>
  );
};

export const TaskStatusDistributionChart: React.FC<{
  analytics: TeamAnalyticsSnapshot;
}> = ({ analytics }) => {
  const total = Math.max(1, analytics.totalTasks);
  const rows = [
    { label: 'Approved', count: analytics.approvedCount, color: '#65A30D' },
    { label: 'Submitted', count: analytics.submittedCount, color: '#D97706' },
    { label: 'In Progress', count: analytics.inProgressCount, color: '#A66BE8' },
    { label: 'Assigned', count: analytics.assignedCount, color: '#3478E8' },
    { label: 'Blocked / Rejected', count: analytics.blockedCount + analytics.rejectedCount, color: '#DC2626' },
  ];

  return (
    <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 shadow-xs space-y-3">
      <div className="flex items-center justify-between">
        <div>
          <h3 className="text-base font-bold text-[#171717]">Task Status Breakdown</h3>
          <p className="text-xs text-[#777777]">{analytics.totalTasks} active workspace tasks</p>
        </div>
        <span className="rounded-full bg-[#ECF7D4] text-[#3F6212] text-xs font-bold px-3 py-1">
          {analytics.completionRatePercent}% Complete
        </span>
      </div>

      <div className="h-3 w-full rounded-full overflow-hidden flex bg-[#F0ECEA]">
        {rows.map((r) =>
          r.count > 0 ? (
            <div
              key={r.label}
              style={{ width: `${(r.count / total) * 100}%`, backgroundColor: r.color }}
              title={`${r.label}: ${r.count}`}
            />
          ) : null
        )}
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-5 gap-2 pt-1">
        {rows.map((r) => (
          <div key={r.label} className="rounded-xl bg-[#F7F4F3] border border-[#CFC6C1] px-3 py-2">
            <div className="flex items-center gap-1.5 text-[11px] text-[#777777] font-medium">
              <span className="h-2 w-2 rounded-full" style={{ backgroundColor: r.color }} />
              {r.label}
            </div>
            <p className="text-base font-bold text-[#171717] mt-0.5">{r.count}</p>
          </div>
        ))}
      </div>
    </div>
  );
};

export const MemberPerformanceChart: React.FC<{
  members: MemberPerformanceSnapshot[];
}> = ({ members }) => {
  if (members.length === 0) return null;
  return (
    <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 shadow-xs space-y-3">
      <div>
        <h3 className="text-base font-bold text-[#171717]">Member Delivery &amp; Reliability</h3>
        <p className="text-xs text-[#777777]">Completion rate, on-time score, and hours logged</p>
      </div>
      <div className="space-y-3">
        {members.map((m) => (
          <div key={m.memberUid} className="rounded-2xl bg-[#F7F4F3] p-3.5 space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-sm font-bold text-[#171717]">{m.displayName}</span>
              <div className="flex items-center gap-3 text-xs text-[#525252] font-medium">
                <span>{m.approvedCount}/{m.assignedCount} Tasks</span>
                <span>{m.onTimeRatePercent}% On-Time</span>
                <span>{m.totalHoursLogged.toFixed(1)}h</span>
              </div>
            </div>
            <div className="h-2 rounded-full bg-[#EBE7E5] overflow-hidden">
              <div
                className="h-full rounded-full bg-[#3478E8] transition-all"
                style={{ width: `${Math.min(100, m.completionRatePercent)}%` }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const JoinRequestsStatusVisualizer: React.FC<{
  requests: WorkspaceJoinRequest[];
}> = ({ requests }) => {
  const total = requests.length;
  const pending = requests.filter((r) => parseJoinRequestStatus(r.status) === 'PENDING').length;
  const approved = requests.filter((r) => parseJoinRequestStatus(r.status) === 'ACCEPTED').length;
  const rejected = requests.filter((r) => parseJoinRequestStatus(r.status) === 'REJECTED').length;

  return (
    <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-4 space-y-3">
      <div className="flex items-center justify-between">
        <span className="text-xs font-bold uppercase tracking-wider text-[#777777]">
          Join Requests Pipeline
        </span>
        <span className="text-xs font-semibold text-[#171717]">{total} total</span>
      </div>
      {total > 0 && (
        <div className="h-2.5 w-full rounded-full overflow-hidden flex bg-[#EBE7E5]">
          {approved > 0 && <div className="bg-[#65A30D]" style={{ width: `${(approved / total) * 100}%` }} />}
          {pending > 0 && <div className="bg-[#D97706]" style={{ width: `${(pending / total) * 100}%` }} />}
          {rejected > 0 && <div className="bg-[#DC2626]" style={{ width: `${(rejected / total) * 100}%` }} />}
        </div>
      )}
      <div className="grid grid-cols-3 gap-2 text-center">
        <div className="rounded-xl bg-white py-2">
          <p className="text-base font-bold text-[#B45309]">{pending}</p>
          <p className="text-[11px] text-[#777777]">Pending</p>
        </div>
        <div className="rounded-xl bg-white py-2">
          <p className="text-base font-bold text-[#3F6212]">{approved}</p>
          <p className="text-[11px] text-[#777777]">Approved</p>
        </div>
        <div className="rounded-xl bg-white py-2">
          <p className="text-base font-bold text-[#B91C1C]">{rejected}</p>
          <p className="text-[11px] text-[#777777]">Declined</p>
        </div>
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
