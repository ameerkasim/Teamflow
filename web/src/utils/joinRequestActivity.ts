import {
  parseJoinRequestStatus,
  timestampToMillis,
  type ActivityLog,
  type WorkspaceJoinRequest,
} from '../types/models';
import { formatMillisIst } from './istTime';

export type JoinRequestActivityType = 'SUBMITTED' | 'ACCEPTED' | 'REJECTED';

export interface JoinRequestActivityEvent {
  id: string;
  type: JoinRequestActivityType;
  applicantName: string;
  applicantEmail: string;
  workspaceName: string;
  adminName?: string | null;
  note?: string | null;
  timestampMillis: number;
  formattedTimestamp: string;
}

export function buildJoinRequestActivityEvents(
  joinRequests: WorkspaceJoinRequest[],
  activityLogs: ActivityLog[],
  defaultWorkspaceName: string
): JoinRequestActivityEvent[] {
  const events: JoinRequestActivityEvent[] = [];
  const reviewedKeys = new Set<string>();

  joinRequests.forEach((req) => {
    const reqMs = req.requestedAtMillis > 0 ? req.requestedAtMillis : timestampToMillis(req.createdAt);
    const name = req.applicantName.trim() || req.applicantEmail || req.applicantUid;
    const wsName = req.teamName.trim() || defaultWorkspaceName;

    if (reqMs > 0) {
      events.push({
        id: `sub_${req.id}`,
        type: 'SUBMITTED',
        applicantName: name,
        applicantEmail: req.applicantEmail,
        workspaceName: wsName,
        adminName: null,
        note: null,
        timestampMillis: reqMs,
        formattedTimestamp: formatMillisIst(reqMs),
      });
    }

    const st = parseJoinRequestStatus(req.status);
    if (st === 'ACCEPTED' || st === 'REJECTED') {
      const revMs =
        req.reviewedAtMillis && req.reviewedAtMillis > 0
          ? req.reviewedAtMillis
          : timestampToMillis(req.updatedAt) || reqMs;
      const type: JoinRequestActivityType = st === 'ACCEPTED' ? 'ACCEPTED' : 'REJECTED';
      reviewedKeys.add(`${type}_${req.id}`);
      events.push({
        id: `rev_${req.id}`,
        type,
        applicantName: name,
        applicantEmail: req.applicantEmail,
        workspaceName: wsName,
        adminName: req.reviewedByName?.trim() || 'Admin',
        note: req.adminReviewNote?.trim() || null,
        timestampMillis: revMs,
        formattedTimestamp: revMs > 0 ? formatMillisIst(revMs) : '—',
      });
    }
  });

  activityLogs
    .filter((l) => l.targetType === 'JOIN_REQUEST')
    .forEach((log) => {
      const type: JoinRequestActivityType | null =
        log.action === 'JOIN_REQUEST_APPROVED'
          ? 'ACCEPTED'
          : log.action === 'JOIN_REQUEST_REJECTED'
            ? 'REJECTED'
            : null;
      if (!type) return;
      const key = `${type}_${log.targetId}`;
      if (reviewedKeys.has(key)) return;
      const ts = timestampToMillis(log.createdAt);
      events.push({
        id: `log_${log.id}`,
        type,
        applicantName: log.targetTitle.trim() || 'Applicant',
        applicantEmail: '',
        workspaceName: defaultWorkspaceName,
        adminName: log.actorName.trim() || 'Admin',
        note: log.details.trim() || null,
        timestampMillis: ts,
        formattedTimestamp: ts > 0 ? formatMillisIst(ts) : '—',
      });
    });

  return events.sort((a, b) => b.timestampMillis - a.timestampMillis);
}
