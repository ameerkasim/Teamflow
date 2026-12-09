import React from 'react';
import { Bell, CheckCheck, ExternalLink, Trash2 } from 'lucide-react';
import { type TeamNotification } from '../types/models';
import {
  deleteNotification,
  markAllNotificationsRead,
  markNotificationRead,
} from '../services/teamService';
import { resolveWebNotificationSection } from '../services/pushNotificationService';
import { formatTimestamp } from '../utils/istTime';
import { type NavSectionId } from '../components/Layout';

interface NotificationsPageProps {
  teamId: string;
  isPrivileged?: boolean;
  notifications: TeamNotification[];
  onNavigate: (section: NavSectionId) => void;
  onOpenScheduledTasks?: () => void;
  onSelectTask: (taskId: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const NotificationsPage: React.FC<NotificationsPageProps> = ({
  teamId,
  isPrivileged = true,
  notifications,
  onNavigate,
  onOpenScheduledTasks,
  onSelectTask,
  onShowToast,
}) => {
  const unreadCount = notifications.filter((n) => !n.read).length;

  const handleOpenTarget = async (n: TeamNotification) => {
    try {
      if (!n.read) {
        await markNotificationRead(teamId, n.id);
      }
      const route = resolveWebNotificationSection({
        targetType: n.targetType,
        type: n.type,
        taskId: n.targetId,
        isPrivileged,
      });
      if (route.openScheduledTab && onOpenScheduledTasks) {
        onOpenScheduledTasks();
      } else if (route.taskId) {
        onSelectTask(route.taskId);
      } else {
        onNavigate(route.section);
      }
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to open notification.', 'error');
    }
  };

  return (
    <div className="space-y-5">
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
            <Bell className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Notifications</h2>
            <p className="text-xs text-[#777777]">
              {unreadCount} unread • {notifications.length} total alerts
            </p>
          </div>
        </div>

        {unreadCount > 0 && (
          <button
            type="button"
            onClick={async () => {
              try {
                await markAllNotificationsRead(teamId, notifications);
                onShowToast('All notifications marked read.', 'success');
              } catch (err: unknown) {
                onShowToast(
                  err instanceof Error ? err.message : 'Failed to mark notifications read.',
                  'error'
                );
              }
            }}
            className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] text-white px-4 py-2 text-xs font-semibold"
          >
            <CheckCheck className="h-4 w-4 text-[#C8DE75]" /> Mark All Read
          </button>
        )}
      </div>

      {notifications.length === 0 ? (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-10 text-center text-xs text-[#777777]">
          You have no notifications right now.
        </div>
      ) : (
        <div className="space-y-2.5">
          {notifications.map((n) => (
            <div
              key={n.id}
              className={`rounded-3xl border p-4 flex flex-wrap items-center justify-between gap-3 transition ${
                n.read ? 'bg-white border-[#EBE7E5]' : 'bg-[#E8F1FD]/60 border-blue-200'
              }`}
            >
              <button
                type="button"
                onClick={() => handleOpenTarget(n)}
                className="flex-1 min-w-[240px] text-left space-y-1"
              >
                <div className="flex items-center gap-2">
                  {!n.read && <span className="h-2 w-2 rounded-full bg-[#3478E8]" />}
                  <span className="text-sm font-bold text-[#171717]">{n.title}</span>
                </div>
                <p className="text-xs text-[#525252]">{n.message}</p>
                <p className="text-[11px] text-[#777777]">
                  From {n.actorName} • {formatTimestamp(n.createdAt)}
                </p>
              </button>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => handleOpenTarget(n)}
                  className="inline-flex items-center gap-1 rounded-xl bg-white border border-[#EBE7E5] px-3 py-1.5 text-xs font-semibold text-[#171717]"
                >
                  Open <ExternalLink className="h-3 w-3" />
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    try {
                      await deleteNotification(teamId, n.id);
                      onShowToast('Notification removed.', 'info');
                    } catch (err: unknown) {
                      onShowToast(
                        err instanceof Error ? err.message : 'Failed to delete notification.',
                        'error'
                      );
                    }
                  }}
                  className="h-8 w-8 rounded-xl bg-white hover:bg-[#FEE2E2] text-[#DC2626] flex items-center justify-center"
                  title="Delete notification"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
