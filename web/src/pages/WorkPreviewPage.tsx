import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  CalendarClock,
  Download,
  ExternalLink,
  Eye,
  FileText,
  Paperclip,
  RefreshCw,
  Search,
  Sparkles,
  X,
} from 'lucide-react';
import {
  WORKSPACE_TYPE_LABELS,
  timestampToMillis,
  type TaskAttachment,
  type TaskItem,
  type Team,
  type TeamMember,
  type WorkPreviewItem,
} from '../types/models';
import { fetchWorkspaceWorkPreviews, filterWorkPreviews } from '../services/taskService';
import { formatBytes } from '../utils/attachments';
import { formatMillisIst } from '../utils/istTime';
import {
  MemberAvatarBadge,
  PillBadge,
  ReviewStatusBadge,
  WorkspaceTypeBadge,
} from '../components/Badges';
import { FilePreviewModal } from '../components/FilePreviewModal';

interface WorkPreviewPageProps {
  team: Team;
  uid: string;
  isPrivileged: boolean;
  tasks: TaskItem[];
  members: TeamMember[];
  onSelectTask: (taskId: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const WorkPreviewPage: React.FC<WorkPreviewPageProps> = ({
  team,
  uid,
  isPrivileged,
  tasks,
  members,
  onSelectTask,
  onShowToast,
}) => {
  const [items, setItems] = useState<WorkPreviewItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedItemId, setSelectedItemId] = useState<string | null>(null);
  const [previewAttachment, setPreviewAttachment] = useState<TaskAttachment | null>(null);

  const loadWorkPreviews = useCallback(async () => {
    if (!team?.id || !uid) {
      setItems([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    try {
      const list = await fetchWorkspaceWorkPreviews(team, isPrivileged, uid, tasks);
      setItems(list);
    } catch (err: unknown) {
      onShowToast(
        err instanceof Error ? err.message : 'Could not load submitted work previews.',
        'error'
      );
      setItems([]);
    } finally {
      setLoading(false);
    }
  }, [team, isPrivileged, uid, tasks, onShowToast]);

  useEffect(() => {
    void loadWorkPreviews();
  }, [loadWorkPreviews]);

  useEffect(() => {
    setSelectedItemId(null);
  }, [team.id]);

  const memberPhotoMap = useMemo(() => {
    const map = new Map<string, string | null | undefined>();
    members.forEach((m) => map.set(m.uid, m.photoUrl));
    return map;
  }, [members]);

  const filteredItems = useMemo(
    () => filterWorkPreviews(items, searchQuery),
    [items, searchQuery]
  );

  const selectedItem = useMemo(
    () => items.find((i) => i.id === selectedItemId) || null,
    [items, selectedItemId]
  );

  if (selectedItem) {
    const subMs =
      selectedItem.submission.submittedAtMillis > 0
        ? selectedItem.submission.submittedAtMillis
        : timestampToMillis(selectedItem.submission.createdAt);
    const submitterPhoto = memberPhotoMap.get(selectedItem.submission.memberUid);

    return (
      <div className="space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <button
            type="button"
            onClick={() => setSelectedItemId(null)}
            className="inline-flex items-center gap-2 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] px-4 py-2.5 text-xs sm:text-sm font-semibold text-[#171717]"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Work Preview
          </button>
          <button
            type="button"
            onClick={() => onSelectTask(selectedItem.task.id)}
            className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold"
          >
            Open Task Details <ExternalLink className="h-3.5 w-3.5 text-[#C8DE75]" />
          </button>
        </div>

        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-5 shadow-xs">
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[#EBE7E5] pb-4">
            <div className="flex items-center gap-3.5 min-w-0">
              <MemberAvatarBadge
                name={selectedItem.submission.memberName}
                photoUrl={submitterPhoto}
                size="lg"
              />
              <div className="min-w-0 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-extrabold text-[#171717]">
                    {selectedItem.submission.memberName}
                  </h2>
                  <WorkspaceTypeBadge workspaceType={selectedItem.workspaceType} />
                  <ReviewStatusBadge status={selectedItem.submission.reviewStatus} />
                </div>
                <p className="text-xs text-[#777777]">
                  {selectedItem.teamName} ({WORKSPACE_TYPE_LABELS[selectedItem.workspaceType]}) •{' '}
                  {subMs > 0 ? formatMillisIst(subMs) : 'Submitted'}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2 text-xs">
              <PillBadge
                label={`Rev #${selectedItem.submission.revisionNumber}`}
                bgClass="bg-[#E8F1FD]"
                textClass="text-[#1D4ED8]"
              />
              <PillBadge
                label={`${selectedItem.submission.progressPercent}% Complete`}
                bgClass="bg-[#ECF7D4]"
                textClass="text-[#3F6212]"
              />
              <PillBadge
                label={`${selectedItem.submission.hoursSpent}h Spent`}
                bgClass="bg-[#F7F4F3]"
                textClass="text-[#525252]"
              />
            </div>
          </div>

          <div className="space-y-4">
            <div>
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#3478E8]">
                Task Title
              </p>
              <h3 className="text-base sm:text-lg font-bold text-[#171717] mt-0.5">
                {selectedItem.task.title}
              </h3>
              <p className="text-xs text-[#777777] mt-0.5">
                Category: {selectedItem.task.category} • Due {selectedItem.task.dueDate}{' '}
                {selectedItem.task.dueTime} IST
              </p>
            </div>

            <div className="rounded-2xl bg-[#F7F4F3] p-4 space-y-2">
              <p className="text-xs font-bold uppercase tracking-wider text-[#525252]">
                Work Completed Summary
              </p>
              <p className="text-sm text-[#171717] whitespace-pre-wrap">
                {selectedItem.submission.workCompleted}
              </p>
              {selectedItem.submission.explanation && (
                <div className="pt-2 border-t border-[#EBE7E5]">
                  <p className="text-xs font-semibold text-[#525252]">Detailed Notes</p>
                  <p className="text-xs sm:text-sm text-[#171717] whitespace-pre-wrap mt-0.5">
                    {selectedItem.submission.explanation}
                  </p>
                </div>
              )}
            </div>

            {(selectedItem.submission.challenges ||
              selectedItem.submission.blockers ||
              selectedItem.submission.nextAction) && (
              <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
                {selectedItem.submission.challenges && (
                  <div className="rounded-2xl bg-[#FAF8F7] border border-[#EBE7E5] p-3.5 text-xs space-y-1">
                    <p className="font-bold text-[#525252]">Challenges</p>
                    <p className="text-[#171717]">{selectedItem.submission.challenges}</p>
                  </div>
                )}
                {selectedItem.submission.blockers && (
                  <div className="rounded-2xl bg-[#FCE7F3]/50 border border-pink-200 p-3.5 text-xs space-y-1">
                    <p className="font-bold text-[#9D174D]">Blockers</p>
                    <p className="text-[#171717]">{selectedItem.submission.blockers}</p>
                  </div>
                )}
                {selectedItem.submission.nextAction && (
                  <div className="rounded-2xl bg-[#E8F1FD]/60 border border-blue-100 p-3.5 text-xs space-y-1">
                    <p className="font-bold text-[#1D4ED8]">Next Action</p>
                    <p className="text-[#171717]">{selectedItem.submission.nextAction}</p>
                  </div>
                )}
              </div>
            )}

            {selectedItem.submission.reviewFeedback && (
              <div className="rounded-2xl bg-[#FEF3C7]/60 border border-amber-200 p-4 text-xs text-[#92400E]">
                <span className="font-bold">
                  Reviewer Feedback ({selectedItem.submission.reviewedByName || 'Admin'}):
                </span>{' '}
                {selectedItem.submission.reviewFeedback}
              </div>
            )}
          </div>

          <div className="space-y-3 pt-2 border-t border-[#EBE7E5]">
            <h4 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <Paperclip className="h-4 w-4 text-[#3478E8]" />
              Uploaded Proof Files ({selectedItem.attachments.length})
            </h4>

            {selectedItem.attachments.length === 0 ? (
              <p className="rounded-2xl bg-[#F7F4F3] p-5 text-xs text-[#777777] text-center">
                No files were attached to this submission.
              </p>
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                {selectedItem.attachments.map((att) => {
                  const fileUrl =
                    att.downloadUrl ||
                    (att.previewBase64 ? `data:${att.mimeType};base64,${att.previewBase64}` : '');
                  return (
                    <div
                      key={att.id}
                      className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-3.5 flex items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <span className="h-9 w-9 rounded-xl bg-white text-[#3478E8] flex items-center justify-center shrink-0">
                          <FileText className="h-4 w-4" />
                        </span>
                        <div className="min-w-0">
                          <p className="text-xs font-bold text-[#171717] truncate">
                            {att.fileName}
                          </p>
                          <p className="text-[11px] text-[#777777]">
                            {formatBytes(att.sizeBytes)} • {att.mimeType || 'File'}
                          </p>
                        </div>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => setPreviewAttachment(att)}
                          className="inline-flex items-center gap-1 rounded-xl bg-white hover:bg-[#E8F1FD] text-[#3478E8] px-3 py-1.5 text-xs font-bold shadow-2xs"
                        >
                          <Eye className="h-3.5 w-3.5" /> Preview
                        </button>
                        {fileUrl && (
                          <a
                            href={fileUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            download={att.fileName}
                            className="inline-flex items-center gap-1 rounded-xl bg-[#171717] hover:bg-black text-white px-3 py-1.5 text-xs font-bold shadow-2xs"
                          >
                            <Download className="h-3.5 w-3.5 text-[#C8DE75]" /> Download
                          </a>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>

        <FilePreviewModal
          open={Boolean(previewAttachment)}
          attachment={previewAttachment}
          onClose={() => setPreviewAttachment(null)}
          onShowToast={onShowToast}
        />
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {/* Header & Search */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-4 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="h-10 w-10 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
              <Eye className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-[#171717]">Work Preview</h2>
              <p className="text-xs text-[#777777]">
                {isPrivileged
                  ? `Inspect member work submissions & proof files across ${team.name}`
                  : `Browse your submitted work & proof files in ${team.name}`}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <span className="rounded-full bg-[#F7F4F3] px-3.5 py-1.5 text-xs font-bold text-[#171717]">
              {filteredItems.length} Submission{filteredItems.length === 1 ? '' : 's'}
            </span>
            <button
              type="button"
              disabled={loading}
              onClick={() => void loadWorkPreviews()}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3.5 py-2 text-xs font-semibold text-[#171717] disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </div>

        <div className="relative">
          <Search className="h-4 w-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            data-global-search="true"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search by User Name, Team / Workspace Name, or Task Title..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] pl-10 pr-10 py-2.5 text-sm text-[#171717] focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => setSearchQuery('')}
              aria-label="Clear work preview search"
              className="absolute right-3 top-1/2 -translate-y-1/2 h-6 w-6 rounded-full bg-white flex items-center justify-center text-[#525252] hover:bg-[#EBE7E5]"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      </div>

      {/* Content States */}
      {loading ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-sm text-[#777777]">
          Loading submitted work &amp; proof attachments...
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-2 shadow-xs">
          <div className="h-12 w-12 rounded-2xl bg-[#F7F4F3] text-[#777777] flex items-center justify-center mx-auto">
            <Sparkles className="h-6 w-6" />
          </div>
          <h3 className="text-sm font-bold text-[#171717]">No work submissions yet</h3>
          <p className="text-xs text-[#777777]">
            Submitted work summaries and proof files from tasks in {team.name} will appear here once uploaded.
          </p>
        </div>
      ) : filteredItems.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center space-y-3 shadow-xs">
          <p className="text-sm font-bold text-[#171717]">
            No submissions match &ldquo;{searchQuery}&rdquo;
          </p>
          <p className="text-xs text-[#777777]">
            Try searching by a different user name, workspace name, or task title.
          </p>
          <button
            type="button"
            onClick={() => setSearchQuery('')}
            className="rounded-2xl bg-[#171717] text-white px-4 py-2 text-xs font-semibold"
          >
            Clear Search
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
          {filteredItems.map((item) => {
            const subMs =
              item.submission.submittedAtMillis > 0
                ? item.submission.submittedAtMillis
                : timestampToMillis(item.submission.createdAt);
            const photoUrl = memberPhotoMap.get(item.submission.memberUid);

            return (
              <div
                key={item.id}
                role="button"
                tabIndex={0}
                onClick={() => setSelectedItemId(item.id)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setSelectedItemId(item.id);
                  }
                }}
                className="rounded-3xl bg-white hover:border-[#3478E8] border border-[#EBE7E5] p-5 flex flex-col justify-between gap-4 shadow-xs transition cursor-pointer"
              >
                <div className="space-y-3">
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2.5 min-w-0">
                      <MemberAvatarBadge
                        name={item.submission.memberName}
                        photoUrl={photoUrl}
                        size="md"
                      />
                      <div className="min-w-0">
                        <p className="text-xs font-bold text-[#171717] truncate">
                          {item.submission.memberName}
                        </p>
                        <p className="text-[11px] text-[#777777] truncate">{item.teamName}</p>
                      </div>
                    </div>
                    <ReviewStatusBadge status={item.submission.reviewStatus} />
                  </div>

                  <div className="flex flex-wrap items-center gap-1.5">
                    <WorkspaceTypeBadge workspaceType={item.workspaceType} />
                    <PillBadge
                      label={`Rev #${item.submission.revisionNumber}`}
                      bgClass="bg-[#F7F4F3]"
                      textClass="text-[#525252]"
                    />
                  </div>

                  <div>
                    <h3 className="text-sm font-bold text-[#171717] line-clamp-1">
                      {item.task.title}
                    </h3>
                    <p className="text-xs text-[#525252] line-clamp-3 mt-1">
                      {item.submission.workCompleted}
                    </p>
                  </div>

                  {item.attachments.length > 0 && (
                    <div className="flex flex-wrap gap-1.5">
                      {item.attachments.slice(0, 3).map((att) => (
                        <button
                          key={att.id}
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setPreviewAttachment(att);
                          }}
                          className="inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#E8F1FD] text-[#1D4ED8] px-2.5 py-1 text-[11px] font-semibold max-w-[160px]"
                        >
                          <Paperclip className="h-3 w-3 shrink-0" />
                          <span className="truncate">{att.fileName}</span>
                        </button>
                      ))}
                      {item.attachments.length > 3 && (
                        <span className="rounded-xl bg-[#F7F4F3] px-2 py-1 text-[11px] font-semibold text-[#525252]">
                          +{item.attachments.length - 3} more
                        </span>
                      )}
                    </div>
                  )}
                </div>

                <div className="pt-3 border-t border-[#EBE7E5] flex items-center justify-between text-[11px] text-[#777777]">
                  <span className="inline-flex items-center gap-1">
                    <CalendarClock className="h-3.5 w-3.5" />
                    {subMs > 0 ? formatMillisIst(subMs) : 'Submitted'}
                  </span>
                  <span className="inline-flex items-center gap-1 font-bold text-[#3478E8]">
                    <Eye className="h-3.5 w-3.5" /> Inspect ({item.attachments.length})
                  </span>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <FilePreviewModal
        open={Boolean(previewAttachment)}
        attachment={previewAttachment}
        onClose={() => setPreviewAttachment(null)}
        onShowToast={onShowToast}
      />
    </div>
  );
};
