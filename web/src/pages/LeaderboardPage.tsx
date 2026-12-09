import React, { useMemo, useState } from 'react';
import { Award, Medal, SlidersHorizontal, Sparkles, Trophy } from 'lucide-react';
import {
  type PointAdjustment,
  type PointTransaction,
  type Team,
  type TeamMember,
} from '../types/models';
import {
  LEADERBOARD_PERIODS,
  computeLeaderboard,
  effectivePointsForTransaction,
  formatPoints,
  type LeaderboardPeriod,
} from '../utils/analyticsAndPoints';
import { formatMillisIst, formatTimestamp } from '../utils/istTime';
import { adjustLeaderboardMemberPoints } from '../services/taskService';
import { MemberAvatarBadge } from '../components/Badges';
import { LeaderboardPointAdjustmentModal } from '../components/TaskModals';

interface LeaderboardPageProps {
  team: Team;
  members: TeamMember[];
  pointTransactions: PointTransaction[];
  pointAdjustments?: PointAdjustment[];
  uid: string;
  isPrivileged?: boolean;
  currentUserName?: string;
  onShowToast?: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const LeaderboardPage: React.FC<LeaderboardPageProps> = ({
  team,
  members,
  pointTransactions,
  pointAdjustments = [],
  uid,
  isPrivileged = false,
  currentUserName = 'Admin',
  onShowToast,
}) => {
  const [period, setPeriod] = useState<LeaderboardPeriod>('LIFETIME');
  const [adjustModalOpen, setAdjustModalOpen] = useState(false);
  const [adjustMemberUid, setAdjustMemberUid] = useState<string | null>(null);

  const entries = useMemo(
    () => computeLeaderboard(period, pointTransactions, members, team, Date.now(), pointAdjustments),
    [period, pointTransactions, members, team, pointAdjustments]
  );

  const manualLeaderboardAdjustments = useMemo(
    () => pointAdjustments.filter((adj) => adj.adjustmentType === 'LEADERBOARD_MANUAL'),
    [pointAdjustments]
  );

  const periodMeta = LEADERBOARD_PERIODS.find((p) => p.key === period)!;
  const top3 = entries.slice(0, 3);

  return (
    <div className="space-y-6">
      {/* Period Selector Header */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#FEF3C7] text-[#D97706] flex items-center justify-center">
            <Trophy className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Workspace Leaderboard</h2>
            <p className="text-xs text-[#777777]">
              {periodMeta.subtitle} • Only Active Members participate
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {isPrivileged && (
            <button
              type="button"
              onClick={() => {
                setAdjustMemberUid(entries[0]?.memberUid || null);
                setAdjustModalOpen(true);
              }}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2 text-xs font-bold shadow-xs"
            >
              <SlidersHorizontal className="h-3.5 w-3.5 text-[#C8DE75]" /> Adjustment
            </button>
          )}
          <div className="inline-flex rounded-2xl bg-[#F7F4F3] p-1 border border-[#EBE7E5]">
            {LEADERBOARD_PERIODS.map((p) => (
              <button
                key={p.key}
                type="button"
                onClick={() => setPeriod(p.key)}
                className={`rounded-xl px-4 py-1.5 text-xs font-bold transition ${
                  period === p.key ? 'bg-[#171717] text-white' : 'text-[#525252] hover:text-[#171717]'
                }`}
              >
                {p.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Top 3 Podium */}
      {top3.length > 0 && (
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          {top3.map((entry, idx) => {
            const bg =
              idx === 0
                ? 'bg-[#ECF7D4] border-[#C8DE75]'
                : idx === 1
                  ? 'bg-[#E6D9F5] border-purple-200'
                  : 'bg-[#F3D9D2] border-orange-200';
            return (
              <div key={entry.memberUid} className={`rounded-3xl border p-5 space-y-3 ${bg}`}>
                <div className="flex items-center justify-between">
                  <span className="inline-flex items-center gap-1 text-xs font-extrabold text-[#171717]">
                    {idx === 0 ? <Award className="h-4 w-4 text-[#65A30D]" /> : <Medal className="h-4 w-4" />}
                    Rank #{entry.rank}
                  </span>
                  {entry.memberUid === uid && (
                    <span className="rounded-full bg-[#171717] text-white px-2 py-0.5 text-[10px] font-bold">
                      You
                    </span>
                  )}
                </div>
                <div className="flex items-center gap-3">
                  <MemberAvatarBadge name={entry.displayName} photoUrl={entry.photoUrl} size="lg" />
                  <div className="min-w-0">
                    <p className="text-sm font-extrabold text-[#171717] truncate">
                      {entry.displayName}
                    </p>
                    <p className="text-xs text-[#525252]">{entry.approvedTasksCount} approved tasks</p>
                  </div>
                </div>
                <p className="text-2xl font-extrabold text-[#171717]">{formatPoints(entry.totalPoints)}</p>
              </div>
            );
          })}
        </div>
      )}

      {/* Full Rankings Table */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
        <h3 className="text-sm font-bold text-[#171717]">Member Standings ({entries.length})</h3>
        {entries.length === 0 ? (
          <p className="rounded-2xl bg-[#F7F4F3] p-6 text-center text-xs text-[#777777]">
            No active Member entries yet. Owners &amp; Admins are reviewers and do not compete on
            the leaderboard.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-[#EBE7E5] text-[11px] uppercase tracking-wider text-[#777777]">
                  <th className="pb-2.5 pr-3">Rank</th>
                  <th className="pb-2.5 pr-3">Member</th>
                  <th className="pb-2.5 pr-3">Approved Tasks</th>
                  <th className="pb-2.5 pr-3">Auto Earned</th>
                  <th className="pb-2.5 pr-3">Adjustments</th>
                  <th className="pb-2.5 text-right">Total Score</th>
                  {isPrivileged && <th className="pb-2.5 pl-3 text-right">Action</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-[#EBE7E5]">
                {entries.map((e) => (
                  <tr key={e.memberUid} className={e.memberUid === uid ? 'bg-[#E8F1FD]/40' : ''}>
                    <td className="py-3 pr-3 font-extrabold text-[#171717]">#{e.rank}</td>
                    <td className="py-3 pr-3">
                      <div className="flex items-center gap-2.5">
                        <MemberAvatarBadge name={e.displayName} photoUrl={e.photoUrl} size="sm" />
                        <div>
                          <p className="font-bold text-[#171717]">
                            {e.displayName} {e.memberUid === uid ? '(You)' : ''}
                          </p>
                          <p className="text-[11px] text-[#777777]">{e.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="py-3 pr-3 font-semibold text-[#525252]">{e.approvedTasksCount}</td>
                    <td className="py-3 pr-3 text-[#525252]">{formatPoints(e.autoPointsTotal)}</td>
                    <td className="py-3 pr-3 text-[#525252]">
                      {e.adjustmentDeltaTotal >= 0 ? '+' : ''}
                      {formatPoints(e.adjustmentDeltaTotal)}
                    </td>
                    <td className="py-3 text-right font-extrabold text-[#3F6212]">
                      {formatPoints(e.totalPoints)}
                    </td>
                    {isPrivileged && (
                      <td className="py-3 pl-3 text-right">
                        <button
                          type="button"
                          onClick={() => {
                            setAdjustMemberUid(e.memberUid);
                            setAdjustModalOpen(true);
                          }}
                          className="inline-flex items-center gap-1 rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] hover:bg-[#EBE7E5] px-2.5 py-1 text-[11px] font-semibold text-[#171717]"
                        >
                          <SlidersHorizontal className="h-3 w-3" /> Adjust
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Recent Point Transactions */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
        <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
          <Sparkles className="h-4 w-4 text-[#A66BE8]" /> Finalized Point Awards ({pointTransactions.length})
        </h3>
        {pointTransactions.length === 0 ? (
          <p className="text-xs text-[#777777] py-4 text-center">No finalized point awards yet.</p>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
            {pointTransactions.slice(0, 12).map((tx) => (
              <div key={tx.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-xs font-bold text-[#171717] truncate">
                    {tx.memberName} • {tx.taskTitle}
                  </p>
                  <p className="text-[11px] text-[#777777]">
                    {formatMillisIst(tx.awardedAtMillis)} • Auto {formatPoints(tx.autoPoints)}
                    {tx.adjustmentReason ? ` • Adjusted: ${tx.adjustmentReason}` : ''}
                  </p>
                </div>
                <span className="text-xs font-extrabold text-[#3F6212] whitespace-nowrap">
                  +{formatPoints(effectivePointsForTransaction(tx))}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Manual Leaderboard Adjustments Audit */}
      {manualLeaderboardAdjustments.length > 0 && (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
            <SlidersHorizontal className="h-4 w-4 text-[#3478E8]" /> Manual Leaderboard Adjustments (
            {manualLeaderboardAdjustments.length})
          </h3>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
            {manualLeaderboardAdjustments.slice(0, 12).map((adj) => {
              const delta = Number(adj.deltaPoints ?? adj.finalPoints - adj.previousPoints);
              return (
                <div key={adj.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-[#171717] truncate">
                      {adj.memberName} • {formatPoints(adj.previousPoints)} → {formatPoints(adj.finalPoints)}
                    </p>
                    <p className="text-[11px] text-[#525252] truncate">
                      {adj.reason} • By {adj.adjustedByName}
                    </p>
                    <p className="text-[10px] text-[#777777]">{formatTimestamp(adj.createdAt)}</p>
                  </div>
                  <span
                    className={`text-xs font-extrabold whitespace-nowrap ${
                      delta >= 0 ? 'text-[#3F6212]' : 'text-[#B91C1C]'
                    }`}
                  >
                    {delta >= 0 ? '+' : ''}
                    {formatPoints(delta)}
                  </span>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {isPrivileged && (
        <LeaderboardPointAdjustmentModal
          open={adjustModalOpen}
          members={members}
          entries={entries}
          initialMemberUid={adjustMemberUid}
          onClose={() => setAdjustModalOpen(false)}
          onAdjust={async ({ member, deltaPoints, reason }) => {
            await adjustLeaderboardMemberPoints({
              team,
              member,
              deltaPoints,
              reason,
              actorName: currentUserName,
            });
            onShowToast?.(
              `Adjusted ${member.displayName} (${deltaPoints >= 0 ? '+' : ''}${formatPoints(deltaPoints)}).`,
              'success'
            );
          }}
        />
      )}
    </div>
  );
};
