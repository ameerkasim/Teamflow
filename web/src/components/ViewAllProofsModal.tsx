import React, { useEffect, useMemo, useState } from 'react';
import {
  Archive,
  Download,
  ExternalLink,
  Eye,
  FileAudio,
  FileSpreadsheet,
  FileText,
  FileVideo,
  FolderOpen,
  Image as ImageIcon,
  Loader2,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import {
  timestampToMillis,
  type TaskAttachment,
  type TaskSubmission,
} from '../types/models';
import { formatBytes } from '../utils/attachments';
import { formatMillisIst, formatTimestamp } from '../utils/istTime';

export const PROOF_GRID_PAGE_SIZE = 24;

export function filterAndPaginateProofs(
  attachments: TaskAttachment[],
  query: string,
  limit: number = Number.MAX_SAFE_INTEGER
): TaskAttachment[] {
  const seen = new Set<string>();
  const proofs: TaskAttachment[] = [];
  for (const att of attachments) {
    if (att.isReferenceDoc) continue;
    const key = att.id || `${att.fileName}_${att.uploaderUid}`;
    if (seen.has(key)) continue;
    seen.add(key);
    proofs.push(att);
  }

  const normalizedQuery = query.trim().toLowerCase();
  const filtered = normalizedQuery
    ? proofs.filter((att) =>
        (att.uploaderName || '').toLowerCase().includes(normalizedQuery)
      )
    : proofs;

  if (limit > 0 && filtered.length > limit) {
    return filtered.slice(0, limit);
  }
  return filtered;
}

function isImageAttachment(att: TaskAttachment): boolean {
  const mime = (att.mimeType || '').toLowerCase();
  const name = (att.fileName || '').toLowerCase();
  return (
    mime.startsWith('image/') ||
    /\.(png|jpe?g|webp|gif|bmp)$/i.test(name)
  );
}

function getFileTypeMeta(att: TaskAttachment): {
  badge: string;
  bgClass: string;
  textClass: string;
  kind: 'pdf' | 'sheet' | 'audio' | 'video' | 'archive' | 'doc';
} {
  const name = (att.fileName || '').toLowerCase();
  const mime = (att.mimeType || '').toLowerCase();
  const ext = name.includes('.') ? name.split('.').pop()?.toUpperCase() || 'FILE' : 'FILE';

  if (mime.includes('pdf') || name.endsWith('.pdf')) {
    return { badge: 'PDF', bgClass: 'bg-[#FEE2E2]', textClass: 'text-[#B91C1C]', kind: 'pdf' };
  }
  if (mime.includes('spreadsheet') || mime.includes('excel') || /\.(xls|xlsx|csv)$/i.test(name)) {
    return { badge: ext, bgClass: 'bg-[#ECF7D4]', textClass: 'text-[#3F6212]', kind: 'sheet' };
  }
  if (mime.startsWith('audio/') || name.startsWith('voice_memo_') || /\.(mp3|wav|m4a|3gp|ogg)$/i.test(name)) {
    return { badge: 'AUDIO', bgClass: 'bg-[#E6D9F5]', textClass: 'text-[#5B21B6]', kind: 'audio' };
  }
  if (mime.startsWith('video/') || /\.(mp4|mov|webm|mkv)$/i.test(name)) {
    return { badge: ext, bgClass: 'bg-[#FEF3C7]', textClass: 'text-[#B45309]', kind: 'video' };
  }
  if (mime.includes('zip') || /\.(zip|rar|7z)$/i.test(name)) {
    return { badge: ext, bgClass: 'bg-[#F3E8FF]', textClass: 'text-[#6B21A8]', kind: 'archive' };
  }
  return { badge: ext.slice(0, 6), bgClass: 'bg-[#E8F1FD]', textClass: 'text-[#1D4ED8]', kind: 'doc' };
}

interface ViewAllProofsModalProps {
  open: boolean;
  taskTitle: string;
  attachments: TaskAttachment[];
  submissions: TaskSubmission[];
  isLoading?: boolean;
  error?: string | null;
  currentUid: string;
  isPrivileged: boolean;
  onClose: () => void;
  onPreviewAttachment: (attachment: TaskAttachment) => void;
  onDeleteAttachment?: (attachmentId: string) => void;
}

export const ViewAllProofsModal: React.FC<ViewAllProofsModalProps> = ({
  open,
  taskTitle,
  attachments,
  submissions,
  isLoading = false,
  error = null,
  currentUid,
  isPrivileged,
  onClose,
  onPreviewAttachment,
  onDeleteAttachment,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [visibleLimit, setVisibleLimit] = useState(PROOF_GRID_PAGE_SIZE);
  const [failedThumbIds, setFailedThumbIds] = useState<Record<string, boolean>>({});

  useEffect(() => {
    if (!open) return;
    setSearchQuery('');
    setVisibleLimit(PROOF_GRID_PAGE_SIZE);
    setFailedThumbIds({});
  }, [open]);

  useEffect(() => {
    setVisibleLimit(PROOF_GRID_PAGE_SIZE);
  }, [searchQuery]);

  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, onClose]);

  const submissionTimestampMap = useMemo(() => {
    const map = new Map<string, number>();
    for (const sub of submissions) {
      const ms = sub.submittedAtMillis > 0 ? sub.submittedAtMillis : timestampToMillis(sub.createdAt);
      if (sub.id && ms > 0) {
        map.set(sub.id, ms);
      }
    }
    return map;
  }, [submissions]);

  const totalUniqueProofs = useMemo(
    () => filterAndPaginateProofs(attachments, '', Number.MAX_SAFE_INTEGER),
    [attachments]
  );

  const allMatchingProofs = useMemo(
    () => filterAndPaginateProofs(attachments, searchQuery, Number.MAX_SAFE_INTEGER),
    [attachments, searchQuery]
  );

  const visibleProofs = useMemo(
    () => filterAndPaginateProofs(attachments, searchQuery, visibleLimit),
    [attachments, searchQuery, visibleLimit]
  );

  if (!open) return null;

  const hasMore = allMatchingProofs.length > visibleProofs.length;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 backdrop-blur-xs p-3 sm:p-6"
      role="dialog"
      aria-modal="true"
      aria-label="All uploaded task proofs"
      data-testid="view-all-proofs-modal"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="w-full max-w-6xl max-h-[90vh] flex flex-col rounded-3xl bg-white border border-[#EBE7E5] shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="px-5 sm:px-6 py-4 border-b border-[#EBE7E5] bg-[#F7F4F3] flex items-center justify-between gap-3 shrink-0">
          <div className="min-w-0">
            <h2 className="text-base sm:text-lg font-extrabold text-[#171717] truncate">
              All Uploaded Proofs ({allMatchingProofs.length}
              {searchQuery.trim() ? ` of ${totalUniqueProofs.length}` : ''})
            </h2>
            <p className="text-xs text-[#777777] truncate">
              {taskTitle} • Showing {visibleProofs.length} of {allMatchingProofs.length} matching files
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close all proofs modal"
            data-testid="close-view-all-proofs-button"
            className="h-10 w-10 rounded-full hover:bg-[#EBE7E5] flex items-center justify-center text-[#525252] shrink-0"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Search & Summary Bar */}
        <div className="px-5 sm:px-6 py-3.5 border-b border-[#EBE7E5] bg-white flex flex-col sm:flex-row sm:items-center gap-3 shrink-0">
          <div className="relative flex-1">
            <Search className="h-4 w-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search by member name..."
              aria-label="Search proofs by member name"
              data-testid="view-all-proofs-search"
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] pl-10 pr-9 py-2.5 text-sm text-[#171717] focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                aria-label="Clear search"
                className="absolute right-2.5 top-1/2 -translate-y-1/2 h-6 w-6 rounded-full hover:bg-[#EBE7E5] flex items-center justify-center text-[#777777]"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>
          <span className="text-xs font-semibold text-[#525252] whitespace-nowrap">
            {visibleProofs.length} shown • Page size {PROOF_GRID_PAGE_SIZE}
          </span>
        </div>

        {/* Grid Body */}
        <div className="flex-1 overflow-y-auto p-5 sm:p-6 bg-[#FAF8F7]">
          {isLoading ? (
            <div className="h-64 flex flex-col items-center justify-center gap-3 text-sm text-[#525252]">
              <Loader2 className="h-6 w-6 animate-spin text-[#3478E8]" />
              Loading uploaded proofs...
            </div>
          ) : error ? (
            <div className="rounded-2xl bg-[#FEE2E2] border border-red-200 p-6 text-center text-sm text-[#B91C1C]">
              {error}
            </div>
          ) : totalUniqueProofs.length === 0 ? (
            <div className="h-64 flex flex-col items-center justify-center text-center gap-2 rounded-3xl bg-white border border-[#EBE7E5] p-8">
              <FolderOpen className="h-10 w-10 text-[#9CA3AF]" />
              <p className="text-sm font-bold text-[#171717]">No proof attachments uploaded yet</p>
              <p className="text-xs text-[#777777] max-w-sm">
                Assigned members can attach screenshots, PDFs, documents, or voice memos from Task Details.
              </p>
            </div>
          ) : visibleProofs.length === 0 ? (
            <div className="h-64 flex flex-col items-center justify-center text-center gap-3 rounded-3xl bg-white border border-[#EBE7E5] p-8">
              <Search className="h-9 w-9 text-[#9CA3AF]" />
              <div>
                <p className="text-sm font-bold text-[#171717]">
                  No proofs match &ldquo;{searchQuery.trim()}&rdquo;
                </p>
                <p className="text-xs text-[#777777] mt-1">
                  Try searching with a different team member name.
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                className="rounded-xl bg-[#171717] text-white px-4 py-2 text-xs font-semibold"
              >
                Clear Search
              </button>
            </div>
          ) : (
            <div className="space-y-5">
              <div
                className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4"
                data-testid="view-all-proofs-grid"
              >
                {visibleProofs.map((att) => {
                  const isImg = isImageAttachment(att);
                  const thumbSrc = att.previewBase64
                    ? `data:${att.mimeType || 'image/jpeg'};base64,${att.previewBase64}`
                    : att.downloadUrl || '';
                  const showThumb = isImg && Boolean(thumbSrc) && !failedThumbIds[att.id];
                  const fileMeta = getFileTypeMeta(att);
                  const subMs = att.submissionId ? submissionTimestampMap.get(att.submissionId) : undefined;
                  const timestampLabel = subMs
                    ? formatMillisIst(subMs)
                    : att.createdAt
                      ? formatTimestamp(att.createdAt)
                      : 'Recently uploaded';
                  const downloadHref =
                    att.downloadUrl ||
                    (att.previewBase64 ? `data:${att.mimeType};base64,${att.previewBase64}` : '');
                  const canDelete = Boolean(onDeleteAttachment && (isPrivileged || att.uploaderUid === currentUid));

                  return (
                    <article
                      key={att.id}
                      data-testid={`proof-grid-card-${att.id}`}
                      className="rounded-2xl bg-white border border-[#EBE7E5] overflow-hidden shadow-xs flex flex-col justify-between hover:border-[#3478E8]/50 transition"
                    >
                      {/* Thumbnail or File Type Badge */}
                      <button
                        type="button"
                        onClick={() => onPreviewAttachment(att)}
                        className="relative h-36 w-full bg-[#F7F4F3] flex items-center justify-center overflow-hidden group text-left"
                        title={`Preview ${att.fileName}`}
                      >
                        {showThumb ? (
                          <img
                            src={thumbSrc}
                            alt={att.fileName}
                            loading="lazy"
                            onError={() =>
                              setFailedThumbIds((prev) => ({ ...prev, [att.id]: true }))
                            }
                            className="h-full w-full object-cover group-hover:scale-105 transition duration-200"
                          />
                        ) : (
                          <div className="flex flex-col items-center gap-2 px-3">
                            <span
                              className={`h-12 w-12 rounded-2xl ${fileMeta.bgClass} ${fileMeta.textClass} flex items-center justify-center`}
                            >
                              {isImg ? (
                                <ImageIcon className="h-6 w-6" />
                              ) : fileMeta.kind === 'sheet' ? (
                                <FileSpreadsheet className="h-6 w-6" />
                              ) : fileMeta.kind === 'audio' ? (
                                <FileAudio className="h-6 w-6" />
                              ) : fileMeta.kind === 'video' ? (
                                <FileVideo className="h-6 w-6" />
                              ) : fileMeta.kind === 'archive' ? (
                                <Archive className="h-6 w-6" />
                              ) : (
                                <FileText className="h-6 w-6" />
                              )}
                            </span>
                            <span
                              className={`rounded-full px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wider ${fileMeta.bgClass} ${fileMeta.textClass}`}
                            >
                              {fileMeta.badge}
                            </span>
                          </div>
                        )}
                      </button>

                      {/* Metadata */}
                      <div className="p-3.5 space-y-2.5 flex-1 flex flex-col justify-between">
                        <div className="space-y-1 min-w-0">
                          <p
                            className="text-xs font-bold text-[#171717] truncate"
                            title={att.fileName}
                          >
                            {att.fileName}
                          </p>
                          <p className="text-[11px] font-semibold text-[#3478E8] truncate">
                            {att.uploaderName || 'Team Member'}
                          </p>
                          <p className="text-[11px] text-[#777777] truncate">
                            {timestampLabel}
                            {att.sizeBytes > 0 ? ` • ${formatBytes(att.sizeBytes)}` : ''}
                          </p>
                        </div>

                        {/* Actions */}
                        <div className="flex items-center gap-1.5 pt-1 border-t border-[#F1EEEC]">
                          <button
                            type="button"
                            onClick={() => onPreviewAttachment(att)}
                            className="flex-1 inline-flex items-center justify-center gap-1 rounded-xl bg-[#E8F1FD] hover:bg-blue-100 text-[#1D4ED8] px-2.5 py-1.5 text-[11px] font-bold"
                          >
                            <Eye className="h-3.5 w-3.5" /> Preview
                          </button>
                          {downloadHref && (
                            <a
                              href={downloadHref}
                              target="_blank"
                              rel="noopener noreferrer"
                              download={att.fileName}
                              className="inline-flex items-center justify-center gap-1 rounded-xl bg-[#171717] hover:bg-black text-white px-2.5 py-1.5 text-[11px] font-bold"
                              title="Open or download file"
                            >
                              {att.downloadUrl ? (
                                <ExternalLink className="h-3.5 w-3.5 text-[#C8DE75]" />
                              ) : (
                                <Download className="h-3.5 w-3.5 text-[#C8DE75]" />
                              )}
                              <span>Open</span>
                            </a>
                          )}
                          {canDelete && (
                            <button
                              type="button"
                              onClick={() => onDeleteAttachment?.(att.id)}
                              aria-label={`Delete ${att.fileName}`}
                              className="h-7 w-7 rounded-lg bg-[#FEE2E2]/70 hover:bg-[#FEE2E2] text-[#DC2626] flex items-center justify-center shrink-0"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>

              {hasMore && (
                <div className="flex justify-center pt-2">
                  <button
                    type="button"
                    onClick={() => setVisibleLimit((prev) => prev + PROOF_GRID_PAGE_SIZE)}
                    data-testid="view-all-proofs-load-more"
                    className="rounded-2xl bg-[#171717] hover:bg-black text-white px-5 py-2.5 text-xs font-bold shadow-xs"
                  >
                    Load More Proofs ({allMatchingProofs.length - visibleProofs.length} remaining)
                  </button>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
