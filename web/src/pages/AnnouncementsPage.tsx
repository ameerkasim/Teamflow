import React from 'react';
import { Check, Megaphone, Pin, Plus, Trash2 } from 'lucide-react';
import { type Announcement } from '../types/models';
import {
  deleteAnnouncement,
  markAnnouncementRead,
  toggleAnnouncementPin,
} from '../services/teamService';
import { formatTimestamp } from '../utils/istTime';
import { AnnouncementPriorityBadge } from '../components/Badges';

interface AnnouncementsPageProps {
  teamId: string;
  uid: string;
  isPrivileged: boolean;
  announcements: Announcement[];
  onOpenPublish: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const AnnouncementsPage: React.FC<AnnouncementsPageProps> = ({
  teamId,
  uid,
  isPrivileged,
  announcements,
  onOpenPublish,
  onShowToast,
}) => {
  return (
    <div className="space-y-5">
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#F3D9D2] text-[#9A3412] flex items-center justify-center">
            <Megaphone className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Workspace Announcements</h2>
            <p className="text-xs text-[#777777]">
              Official notices &amp; pinned broadcasts synced across Android and Web
            </p>
          </div>
        </div>

        {isPrivileged && (
          <button
            type="button"
            onClick={onOpenPublish}
            className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold"
          >
            <Plus className="h-4 w-4 text-[#C8DE75]" /> Publish Notice
          </button>
        )}
      </div>

      {announcements.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-xs text-[#777777]">
          No announcements published in this workspace yet.
        </div>
      ) : (
        <div className="space-y-3">
          {announcements.map((a) => {
            const isRead = a.readByUids.includes(uid);
            return (
              <div
                key={a.id}
                className={`rounded-3xl border p-5 space-y-3 shadow-xs transition ${
                  a.pinned ? 'bg-[#FFFBEB] border-amber-200' : 'bg-white border-[#EBE7E5]'
                }`}
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      {a.pinned && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-[#171717] text-[#C8DE75] px-2.5 py-0.5 text-[10px] font-bold">
                          <Pin className="h-3 w-3" /> Pinned
                        </span>
                      )}
                      <AnnouncementPriorityBadge priority={a.priority} />
                      {!isRead && (
                        <span className="rounded-full bg-[#E8F1FD] text-[#1D4ED8] px-2 py-0.5 text-[10px] font-bold">
                          Unread
                        </span>
                      )}
                    </div>
                    <h3 className="text-base font-bold text-[#171717]">{a.title}</h3>
                    <p className="text-[11px] text-[#777777]">
                      Posted by {a.authorName} • {formatTimestamp(a.createdAt)}
                      {a.expiresAtDate ? ` • Expires ${a.expiresAtDate}` : ''}
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    {!isRead && (
                      <button
                        type="button"
                        onClick={async () => {
                          try {
                            await markAnnouncementRead(teamId, a, uid);
                          } catch (err: unknown) {
                            onShowToast(
                              err instanceof Error ? err.message : 'Failed to mark announcement read.',
                              'error'
                            );
                          }
                        }}
                        className="inline-flex items-center gap-1 rounded-xl bg-[#ECF7D4] text-[#3F6212] px-3 py-1.5 text-xs font-semibold"
                      >
                        <Check className="h-3.5 w-3.5" /> Mark Read
                      </button>
                    )}
                    {isPrivileged && (
                      <>
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              await toggleAnnouncementPin(teamId, a.id, !a.pinned);
                              onShowToast(a.pinned ? 'Unpinned.' : 'Pinned to top.', 'info');
                            } catch (err: unknown) {
                              onShowToast(
                                err instanceof Error ? err.message : 'Failed to update pin state.',
                                'error'
                              );
                            }
                          }}
                          className="h-8 w-8 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] flex items-center justify-center text-[#525252]"
                          title={a.pinned ? 'Unpin' : 'Pin to top'}
                        >
                          <Pin className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              await deleteAnnouncement(teamId, a.id);
                              onShowToast('Announcement deleted.', 'info');
                            } catch (err: unknown) {
                              onShowToast(
                                err instanceof Error ? err.message : 'Failed to delete announcement.',
                                'error'
                              );
                            }
                          }}
                          className="h-8 w-8 rounded-xl bg-[#FEE2E2] text-[#B91C1C] flex items-center justify-center"
                          title="Delete announcement"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </>
                    )}
                  </div>
                </div>

                <p className="text-sm text-[#171717] whitespace-pre-wrap">{a.content}</p>
                {a.attachmentName && (
                  <p className="text-xs font-semibold text-[#3478E8]">
                    Attachment: {a.attachmentName}
                  </p>
                )}
                <p className="text-[11px] text-[#777777]">
                  Read by {a.readByUids.length} workspace members
                </p>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
