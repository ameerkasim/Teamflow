import React, { useEffect, useMemo, useState } from 'react';
import {
  CalendarClock,
  CheckCircle2,
  Clock,
  Download,
  Edit3,
  Eye,
  History,
  Paperclip,
  Plus,
  Search,
  XCircle,
} from 'lucide-react';
import {
  parseAccountStatus,
  parseDailyUpdateApprovalStatus,
  parseMemberRole,
  type DailyUpdate,
  type DailyUpdateRevision,
  type TaskAttachment,
  type Team,
  type TeamMember,
} from '../types/models';
import { reviewDailyUpdate, subscribeDailyUpdateRevisions } from '../services/taskService';
import {
  computeDailyUpdateTimeliness,
  dailyUpdateSubmissionMillis,
  formatMillisIst,
  todayDate,
} from '../utils/istTime';
import { formatBytes } from '../utils/attachments';
import {
  DailyUpdateApprovalBadge,
  DailyUpdateTimelinessBadge,
  MemberAvatarBadge,
} from '../components/Badges';
import { RevisionHistoryModal } from '../components/TaskModals';
import { FilePreviewModal } from '../components/FilePreviewModal';

interface DailyUpdatesPageProps {
  team: Team;
  uid: string;
  currentUserName?: string;
  isPrivileged: boolean;
  dailyUpdates: DailyUpdate[];
  myTodayUpdate: DailyUpdate | null;
  members: TeamMember[];
  onOpenLogModal: (existing: DailyUpdate | null) => void;
  onShowToast?: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const DailyUpdatesPage: React.FC<DailyUpdatesPageProps> = ({
  team,
  uid,
  currentUserName = 'Admin',
  isPrivileged,
  dailyUpdates,
  myTodayUpdate,
  members,
  onOpenLogModal,
  onShowToast,
}) => {
  const [search, setSearch] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [historyTarget, setHistoryTarget] = useState<DailyUpdate | null>(null);
  const [revisions, setRevisions] = useState<DailyUpdateRevision[]>([]);
  const [previewAttachment, setPreviewAttachment] = useState<TaskAttachment | null>(null);
  const [reviewingUpdate, setReviewingUpdate] = useState<DailyUpdate | null>(null);
  const [reviewDecision, setReviewDecision] = useState<'APPROVED' | 'REJECTED'>('APPROVED');
  const [reviewFeedback, setReviewFeedback] = useState('');
  const [submittingReview, setSubmittingReview] = useState(false);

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

  const todayIst = todayDate();
  const todayTracker = useMemo(() => {
    const activeMembers = members.filter(
      (m) => parseMemberRole(m.role) === 'MEMBER' && parseAccountStatus(m.accountStatus) === 'ACTIVE'
    );
    const onTime: TeamMember[] = [];
    const late: TeamMember[] = [];
    const missing: TeamMember[] = [];
    for (const m of activeMembers) {
      const upd = dailyUpdates.find((u) => u.date === todayIst && u.memberUid === m.uid);
      if (!upd) {
        missing.push(m);
      } else {
        const tl = computeDailyUpdateTimeliness(upd.date, dailyUpdateSubmissionMillis(upd));
        if (tl === 'SUBMITTED_ON_TIME') onTime.push(m);
        else late.push(m);
      }
    }
    return { total: activeMembers.length, onTime, late, missing };
  }, [members, dailyUpdates, todayIst]);

  const canRevise = team.allowSelfRevision;

  const openAttachmentPreview = (u: DailyUpdate) => {
    if (!u.attachmentUrl) return;
    setPreviewAttachment({
      id: `du_${u.id}`,
      teamId: u.teamId,
      taskId: u.id,
      adminUid: u.adminUid,
      assigneeUids: [u.memberUid],
      uploaderUid: u.memberUid,
      uploaderName: u.memberName,
      fileName: u.attachmentName || 'daily-update-attachment',
      mimeType: u.attachmentMimeType || 'application/octet-stream',
      sizeBytes: u.attachmentSizeBytes || 0,
      isReferenceDoc: false,
      downloadUrl: u.attachmentUrl,
      storagePath: u.attachmentStoragePath || undefined,
    });
  };

  const openReviewModal = (u: DailyUpdate, decision: 'APPROVED' | 'REJECTED') => {
    setReviewingUpdate(u);
    setReviewDecision(decision);
    setReviewFeedback(u.reviewFeedback || '');
  };

  const handleConfirmReview = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reviewingUpdate) return;
    if (reviewDecision === 'REJECTED' && reviewFeedback.trim().length < 2) {
      onShowToast?.('Please enter a brief feedback reason when rejecting an update.', 'error');
      return;
    }
    setSubmittingReview(true);
    try {
      await reviewDailyUpdate({
        team,
        update: reviewingUpdate,
        decision: reviewDecision,
        feedback: reviewFeedback,
        reviewerName: currentUserName,
      });
      onShowToast?.(
        `Daily update from ${reviewingUpdate.memberName} ${reviewDecision.toLowerCase()}.`,
        'success'
      );
      setReviewingUpdate(null);
      setReviewFeedback('');
    } catch (err: unknown) {
      onShowToast?.(err instanceof Error ? err.message : 'Failed to review daily update.', 'error');
    } finally {
      setSubmittingReview(false);
    }
  };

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
              Today ({todayIst} IST) • Deadline 4:00 PM IST • Immutable revision &amp; approval audit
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

      {/* Admin 4:00 PM IST Submission Tracker */}
      {isPrivileged && todayTracker.total > 0 && (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-bold text-[#171717]">
              Today&apos;s 4:00 PM IST Submission Tracker ({todayIst})
            </h3>
            <span className="text-xs font-semibold text-[#525252]">
              {todayTracker.onTime.length + todayTracker.late.length} / {todayTracker.total} submitted
            </span>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
            <div className="rounded-2xl bg-[#ECF7D4]/60 border border-[#C8DE75] p-3.5 space-y-1.5">
              <p className="font-bold text-[#3F6212]">On Time ({todayTracker.onTime.length})</p>
              <p className="text-[#3F6212]/90">
                {todayTracker.onTime.length > 0
                  ? todayTracker.onTime.map((m) => m.displayName).join(', ')
                  : 'None yet'}
              </p>
            </div>
            <div className="rounded-2xl bg-[#FEF3C7]/70 border border-amber-200 p-3.5 space-y-1.5">
              <p className="font-bold text-[#B45309]">Late &gt; 4:00 PM ({todayTracker.late.length})</p>
              <p className="text-[#92400E]">
                {todayTracker.late.length > 0
                  ? todayTracker.late.map((m) => m.displayName).join(', ')
                  : 'None'}
              </p>
            </div>
            <div className="rounded-2xl bg-[#FEE2E2]/70 border border-red-200 p-3.5 space-y-1.5">
              <p className="font-bold text-[#B91C1C]">
                Not Submitted Today ({todayTracker.missing.length})
              </p>
              <p className="text-[#991B1B]">
                {todayTracker.missing.length > 0
                  ? todayTracker.missing.map((m) => m.displayName).join(', ')
                  : 'All active members submitted'}
              </p>
            </div>
          </div>
        </div>
      )}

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
            const subMs = dailyUpdateSubmissionMillis(u);
            const approvalSt = parseDailyUpdateApprovalStatus(u.approvalStatus);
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
                        {subMs > 0 ? ` • Submitted ${formatMillisIst(subMs)}` : ''}
                      </p>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <DailyUpdateTimelinessBadge date={u.date} submittedMillis={subMs} />
                    <DailyUpdateApprovalBadge status={approvalSt} />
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

                  {(u.attachmentName || u.attachmentUrl) && (
                    <div className="pt-1 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-white border border-[#EBE7E5] px-3 py-2 text-xs">
                      <div className="flex items-center gap-2 min-w-0">
                        <Paperclip className="h-3.5 w-3.5 text-[#3478E8] shrink-0" />
                        <span className="font-semibold text-[#171717] truncate">
                          {u.attachmentName || 'Attachment'}
                          {u.attachmentSizeBytes ? ` (${formatBytes(u.attachmentSizeBytes)})` : ''}
                        </span>
                      </div>
                      {u.attachmentUrl && (
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() => openAttachmentPreview(u)}
                            className="inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-2.5 py-1 text-xs font-bold hover:bg-blue-100"
                          >
                            <Eye className="h-3 w-3" /> Preview
                          </button>
                          <a
                            href={u.attachmentUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            download={u.attachmentName || 'daily-update-attachment'}
                            className="inline-flex items-center gap-1 rounded-xl bg-[#171717] text-white px-2.5 py-1 text-xs font-bold hover:bg-black"
                          >
                            <Download className="h-3 w-3 text-[#C8DE75]" /> Download
                          </a>
                        </div>
                      )}
                    </div>
                  )}

                  {(u.reviewFeedback || u.reviewedByName) && (
                    <div className="rounded-xl bg-white border border-[#EBE7E5] p-2.5 text-xs text-[#525252]">
                      <strong>Review ({u.reviewedByName || 'Admin'}):</strong>{' '}
                      {u.reviewFeedback || `Marked ${approvalSt.toLowerCase()}.`}
                    </div>
                  )}
                </div>

                {isPrivileged && (
                  <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
                    {approvalSt !== 'APPROVED' && (
                      <button
                        type="button"
                        onClick={() => openReviewModal(u, 'APPROVED')}
                        className="inline-flex items-center gap-1.5 rounded-xl bg-[#ECF7D4] hover:bg-[#dff0ba] text-[#3F6212] px-3.5 py-1.5 text-xs font-bold transition"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                      </button>
                    )}
                    {approvalSt !== 'REJECTED' && (
                      <button
                        type="button"
                        onClick={() => openReviewModal(u, 'REJECTED')}
                        className="inline-flex items-center gap-1.5 rounded-xl bg-[#FEE2E2] hover:bg-red-200 text-[#B91C1C] px-3.5 py-1.5 text-xs font-bold transition"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Reject
                      </button>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {reviewingUpdate && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
          <form
            onSubmit={handleConfirmReview}
            className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
          >
            <div>
              <h3 className="text-base font-bold text-[#171717]">
                {reviewDecision === 'APPROVED' ? 'Approve Daily Update' : 'Reject Daily Update'}
              </h3>
              <p className="text-xs text-[#777777]">
                {reviewingUpdate.memberName} • {reviewingUpdate.date} IST
              </p>
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Review Feedback {reviewDecision === 'REJECTED' ? '*' : '(optional)'}
              </label>
              <textarea
                rows={3}
                required={reviewDecision === 'REJECTED'}
                maxLength={500}
                value={reviewFeedback}
                onChange={(e) => setReviewFeedback(e.target.value)}
                placeholder={
                  reviewDecision === 'APPROVED'
                    ? 'Great progress today!'
                    : 'Specify missing standup details or corrections needed...'
                }
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] p-3 text-sm text-[#171717]"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                disabled={submittingReview}
                onClick={() => setReviewingUpdate(null)}
                className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-xs font-semibold text-[#525252]"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submittingReview}
                className={`rounded-2xl px-4 py-2 text-xs font-bold text-white disabled:opacity-50 ${
                  reviewDecision === 'APPROVED' ? 'bg-[#3F6212] hover:bg-[#365314]' : 'bg-[#B91C1C] hover:bg-[#991B1B]'
                }`}
              >
                {submittingReview
                  ? 'Saving...'
                  : reviewDecision === 'APPROVED'
                    ? 'Confirm Approval'
                    : 'Confirm Rejection'}
              </button>
            </div>
          </form>
        </div>
      )}

      <RevisionHistoryModal
        open={Boolean(historyTarget)}
        update={historyTarget}
        revisions={revisions}
        onClose={() => setHistoryTarget(null)}
      />

      <FilePreviewModal
        open={Boolean(previewAttachment)}
        attachment={previewAttachment}
        onClose={() => setPreviewAttachment(null)}
        onShowToast={(msg, tone) => onShowToast?.(msg, tone)}
      />
    </div>
  );
};
