import React from 'react';
import {
  parseAccountStatus,
  parseAnnouncementPriority,
  parseInvitationStatus,
  parseJoinRequestStatus,
  parseMemberRole,
  parseSubmissionReviewStatus,
  parseTaskPriority,
  parseTaskStatus,
  TASK_PRIORITY_LABELS,
  TASK_STATUS_LABELS,
  REVIEW_STATUS_LABELS,
  MEMBER_ROLE_LABELS,
  type TeamMember,
} from '../types/models';

export interface PillBadgeProps {
  label: string;
  bgClass?: string;
  textClass?: string;
  dotColor?: string;
  className?: string;
}

export const PillBadge: React.FC<PillBadgeProps> = ({
  label,
  bgClass = 'bg-[#F0ECEA]',
  textClass = 'text-[#171717]',
  dotColor,
  className = '',
}) => (
  <span
    className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-[11px] font-semibold tracking-tight whitespace-nowrap ${bgClass} ${textClass} ${className}`}
  >
    {dotColor && <span className="h-1.5 w-1.5 rounded-full" style={{ backgroundColor: dotColor }} />}
    {label}
  </span>
);

export const TaskStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const s = parseTaskStatus(status);
  const styles: Record<typeof s, { bg: string; text: string; dot: string }> = {
    ASSIGNED: { bg: 'bg-[#E8F1FD]', text: 'text-[#1D4ED8]', dot: '#3478E8' },
    IN_PROGRESS: { bg: 'bg-[#F1DCE8]', text: 'text-[#7E22CE]', dot: '#A66BE8' },
    SUBMITTED: { bg: 'bg-[#FEF3C7]', text: 'text-[#B45309]', dot: '#D97706' },
    APPROVED: { bg: 'bg-[#ECF7D4]', text: 'text-[#3F6212]', dot: '#65A30D' },
    REJECTED: { bg: 'bg-[#FEE2E2]', text: 'text-[#B91C1C]', dot: '#DC2626' },
    BLOCKED: { bg: 'bg-[#FCE7F3]', text: 'text-[#9D174D]', dot: '#DB2777' },
    CANCELLED: { bg: 'bg-[#EBE7E5]', text: 'text-[#525252]', dot: '#737373' },
  };
  const st = styles[s];
  return <PillBadge label={TASK_STATUS_LABELS[s]} bgClass={st.bg} textClass={st.text} dotColor={st.dot} />;
};

export const TaskPriorityBadge: React.FC<{ priority: string }> = ({ priority }) => {
  const p = parseTaskPriority(priority);
  const styles: Record<typeof p, { bg: string; text: string }> = {
    LOW: { bg: 'bg-[#EBE7E5]', text: 'text-[#525252]' },
    MEDIUM: { bg: 'bg-[#E8F1FD]', text: 'text-[#1D4ED8]' },
    HIGH: { bg: 'bg-[#F3D9D2]', text: 'text-[#9A3412]' },
    URGENT: { bg: 'bg-[#FEE2E2]', text: 'text-[#B91C1C]' },
  };
  const st = styles[p];
  return <PillBadge label={TASK_PRIORITY_LABELS[p]} bgClass={st.bg} textClass={st.text} />;
};

export const ReviewStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const s = parseSubmissionReviewStatus(status);
  const styles: Record<typeof s, { bg: string; text: string }> = {
    PENDING: { bg: 'bg-[#FEF3C7]', text: 'text-[#B45309]' },
    APPROVED: { bg: 'bg-[#ECF7D4]', text: 'text-[#3F6212]' },
    REJECTED: { bg: 'bg-[#FEE2E2]', text: 'text-[#B91C1C]' },
    CHANGES_REQUESTED: { bg: 'bg-[#F3D9D2]', text: 'text-[#9A3412]' },
  };
  const st = styles[s];
  return <PillBadge label={REVIEW_STATUS_LABELS[s]} bgClass={st.bg} textClass={st.text} />;
};

export const RoleBadge: React.FC<{ role: string }> = ({ role }) => {
  const r = parseMemberRole(role);
  const styles: Record<typeof r, { bg: string; text: string }> = {
    OWNER: { bg: 'bg-[#171717]', text: 'text-white' },
    ADMIN: { bg: 'bg-[#E6D9F5]', text: 'text-[#5B21B6]' },
    MEMBER: { bg: 'bg-[#EBE7E5]', text: 'text-[#444444]' },
  };
  return <PillBadge label={MEMBER_ROLE_LABELS[r]} bgClass={styles[r].bg} textClass={styles[r].text} />;
};

export const AccountStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const s = parseAccountStatus(status);
  return s === 'ACTIVE' ? (
    <PillBadge label="Active" bgClass="bg-[#ECF7D4]" textClass="text-[#3F6212]" dotColor="#65A30D" />
  ) : (
    <PillBadge label="Deactivated" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" dotColor="#DC2626" />
  );
};

export const AnnouncementPriorityBadge: React.FC<{ priority: string }> = ({ priority }) => {
  const p = parseAnnouncementPriority(priority);
  if (p === 'URGENT') return <PillBadge label="Urgent" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" />;
  if (p === 'IMPORTANT') return <PillBadge label="Important" bgClass="bg-[#FEF3C7]" textClass="text-[#B45309]" />;
  return <PillBadge label="Normal" bgClass="bg-[#E8F1FD]" textClass="text-[#1D4ED8]" />;
};

export const InvitationStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const s = parseInvitationStatus(status);
  const styles: Record<typeof s, { bg: string; text: string }> = {
    PENDING: { bg: 'bg-[#FEF3C7]', text: 'text-[#B45309]' },
    ACCEPTED: { bg: 'bg-[#ECF7D4]', text: 'text-[#3F6212]' },
    DECLINED: { bg: 'bg-[#F3D9D2]', text: 'text-[#9A3412]' },
    REVOKED: { bg: 'bg-[#FEE2E2]', text: 'text-[#B91C1C]' },
    EXPIRED: { bg: 'bg-[#EBE7E5]', text: 'text-[#525252]' },
  };
  return <PillBadge label={s} bgClass={styles[s].bg} textClass={styles[s].text} />;
};

export const JoinRequestStatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const s = parseJoinRequestStatus(status);
  if (s === 'ACCEPTED') return <PillBadge label="Approved" bgClass="bg-[#ECF7D4]" textClass="text-[#3F6212]" />;
  if (s === 'REJECTED') return <PillBadge label="Declined" bgClass="bg-[#FEE2E2]" textClass="text-[#B91C1C]" />;
  return <PillBadge label="Pending Approval" bgClass="bg-[#FEF3C7]" textClass="text-[#B45309]" />;
};

const AVATAR_PALETTE = [
  'bg-[#3478E8] text-white',
  'bg-[#A66BE8] text-white',
  'bg-[#171717] text-white',
  'bg-[#0D9488] text-white',
  'bg-[#D97706] text-white',
  'bg-[#DB2777] text-white',
];

function avatarInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'TF';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
}

function colorIndexFor(seed: string): number {
  let hash = 0;
  for (let i = 0; i < seed.length; i += 1) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return Math.abs(hash) % AVATAR_PALETTE.length;
}

export const MemberAvatarBadge: React.FC<{
  name: string;
  photoUrl?: string | null;
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'xl';
  className?: string;
}> = ({ name, photoUrl, size = 'md', className = '' }) => {
  const sizeClass =
    size === 'xs'
      ? 'h-6 w-6 text-[10px]'
      : size === 'sm'
        ? 'h-8 w-8 text-xs'
        : size === 'md'
          ? 'h-9 w-9 text-xs'
          : size === 'lg'
            ? 'h-12 w-12 text-sm'
            : 'h-16 w-16 text-lg';

  if (photoUrl) {
    return (
      <img
        src={photoUrl}
        alt={name}
        referrerPolicy="no-referrer"
        className={`${sizeClass} rounded-full object-cover border border-white/80 shadow-xs shrink-0 ${className}`}
      />
    );
  }

  const palette = AVATAR_PALETTE[colorIndexFor(name || 'Issac TTM')];
  return (
    <div
      className={`${sizeClass} ${palette} rounded-full flex items-center justify-center font-bold tracking-tight border border-white/80 shadow-xs shrink-0 ${className}`}
      title={name}
    >
      {avatarInitials(name || 'Issac TTM')}
    </div>
  );
};

export const OverlappingAvatarGroup: React.FC<{
  names: string[];
  uids?: string[];
  members?: TeamMember[];
  maxVisible?: number;
}> = ({ names, uids = [], members = [], maxVisible = 3 }) => {
  const memberMap = new Map(members.map((m) => [m.uid, m]));
  const items = names.map((n, i) => {
    const m = uids[i] ? memberMap.get(uids[i]) : undefined;
    return { name: m?.displayName || n, photoUrl: m?.photoUrl };
  });
  const visible = items.slice(0, maxVisible);
  const extra = items.length - visible.length;

  return (
    <div className="flex items-center -space-x-2">
      {visible.map((item, idx) => (
        <MemberAvatarBadge
          key={`${item.name}-${idx}`}
          name={item.name}
          photoUrl={item.photoUrl}
          size="xs"
        />
      ))}
      {extra > 0 && (
        <span className="h-6 w-6 rounded-full bg-[#EBE7E5] text-[#171717] text-[10px] font-bold flex items-center justify-center border border-white">
          +{extra}
        </span>
      )}
    </div>
  );
};
