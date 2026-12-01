import React, { useEffect, useMemo, useState } from 'react';
import { CalendarClock, Clock, Edit3, History, Plus, Search } from 'lucide-react';
import {
  type DailyUpdate,
  type DailyUpdateRevision,
  type Team,
  type TeamMember,
} from '../types/models';
import { subscribeDailyUpdateRevisions } from '../services/taskService';
import { todayDate } from '../utils/istTime';
import { MemberAvatarBadge } from '../components/Badges';
import { RevisionHistoryModal } from '../components/TaskModals';

interface DailyUpdatesPageProps {
  team: Team;
  uid: string;
  isPrivileged: boolean;
  dailyUpdates: DailyUpdate[];
  myTodayUpdate: DailyUpdate | null;
  members: TeamMember[];
  onOpenLogModal: (existing: DailyUpdate | null) => void;
}

export const DailyUpdatesPage: React.FC<DailyUpdatesPageProps> = ({
  team,
  uid,
  isPrivileged,
  dailyUpdates,
  myTodayUpdate,
  members,
  onOpenLogModal,
}) => {
  const [search, setSearch] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [historyTarget, setHistoryTarget] = useState<DailyUpdate | null>(null);
  const [revisions, setRevisions] = useState<DailyUpdateRevision[]>([]);

  useEffect(() => {
    if (!historyTarget) {
      setRevisions([]);
      return;
    }
    return subscribeDailyUpdateRevisions(
      team.id,
      historyTarget.id,
      team.adminUid,
      isPrivileged,
      uid,
      setRevisions
    );
  }, [team.id, team.adminUid, historyTarget?.id, isPrivileged, uid]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return dailyUpdates.filter((u) => {
      if (dateFilter && u.date !== dateFilter) return false;
      if (q) {
        return (
          u.memberName.toLowerCase().includes(q) ||
          u.completedToday.toLowerCase().includes(q) ||
          (u.workInProgress || '').toLowerCase().includes(q)
        );
      }
      return true;
    });
  }, [dailyUpdates, search, dateFilter]);

  const canRevise = team.allowSelfRevision;

  return (
    <div className="space-y-5">
      {/* Header & Standup CTA */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#E6D9F5] text-[#5B21B6] flex items-center justify-center">
            <CalendarClock className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Daily Standup Updates</h2>
            <p className="text-xs text-[#777777]">
              Today ({todayDate()} IST) • Every revision creates an immutable audit snapshot
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => onOpenLogModal(myTodayUpdate && canRevise ? myTodayUpdate : null)}
          disabled={Boolean(myTodayUpdate && !canRevise)}
          className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold disabled:opacity-50"
        >
          {myTodayUpdate ? (
            <>
              <Edit3 className="h-4 w-4 text-[#C8DE75]" />
              {canRevise ? "Revise Today's Update" : 'Self-Revision Disabled'}
            </>
          ) : (
            <>
              <Plus className="h-4 w-4 text-[#C8DE75]" /> Log Today&apos;s Update
            </>
          )}
        </button>
      </div>

      {/* Filters */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-4 flex flex-wrap items-center gap-3 shadow-xs">
        <div className="relative flex-1 min-w-[200px]">
          <Search className="h-4 w-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            data-global-search="true"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search updates by member or work..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] pl-10 pr-10 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
          />
          <kbd className="hidden lg:inline-flex items-center justify-center absolute right-3 top-1/2 -translate-y-1/2 rounded-md border border-[#EBE7E5] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#777777] pointer-events-none">
            /
          </kbd>
        </div>
        <input
          type="date"
          value={dateFilter}
          onChange={(e) => setDateFilter(e.target.value)}
          className="rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-xs font-semibold"
        />
        {dateFilter && (
          <button
            type="button"
            onClick={() => setDateFilter('')}
            className="text-xs font-semibold text-[#3478E8] hover:underline"
          >
            Clear date
          </button>
        )}
      </div>

      {/* List */}
      {filtered.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-xs text-[#777777]">
          No daily updates logged matching this filter.
        </div>
      ) : (
        <div className="space-y-3">
          {filtered.map((u) => {
            const mem = members.find((m) => m.uid === u.memberUid);
            return (
              <div
                key={u.id}
                className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <MemberAvatarBadge name={u.memberName} photoUrl={mem?.photoUrl} size="sm" />
                    <div>
                      <p className="text-sm font-bold text-[#171717]">{u.memberName}</p>
                      <p className="text-[11px] text-[#777777]">
                        {u.date} IST • Rev #{u.revisionCount}
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="inline-flex items-center gap-1 rounded-full bg-[#ECF7D4] text-[#3F6212] px-3 py-1 text-xs font-bold">
                      <Clock className="h-3.5 w-3.5" /> {u.hoursWorked.toFixed(1)}h
                    </span>
                    <button
                      type="button"
                      onClick={() => setHistoryTarget(u)}
                      className="inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-1.5 text-xs font-semibold"
                    >
                      <History className="h-3.5 w-3.5" /> Revisions
                    </button>
                  </div>
                </div>

                <div className="rounded-2xl bg-[#F7F4F3] p-4 space-y-2 text-xs sm:text-sm">
                  <p className="text-[#171717] font-medium whitespace-pre-wrap">{u.completedToday}</p>
                  {u.workInProgress && (
                    <p className="text-[#525252]">
                      <strong>In Progress:</strong> {u.workInProgress}
                    </p>
                  )}
                  {u.tomorrowPlan && (
                    <p className="text-[#525252]">
                      <strong>Tomorrow:</strong> {u.tomorrowPlan}
                    </p>
                  )}
                  {(u.blockers || u.challenges) && (
                    <p className="text-[#B91C1C]">
                      <strong>Blockers:</strong> {u.blockers || u.challenges}
                    </p>
                  )}
                  {u.attachmentName && (
                    <p className="text-[#3478E8] font-medium">Reference: {u.attachmentName}</p>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      <RevisionHistoryModal
        open={Boolean(historyTarget)}
        update={historyTarget}
        revisions={revisions}
        onClose={() => setHistoryTarget(null)}
      />
    </div>
  );
};
