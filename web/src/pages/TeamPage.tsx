import React, { useMemo, useState } from 'react';
import {
  CheckCircle2,
  Crown,
  History,
  MailPlus,
  QrCode,
  RefreshCw,
  Shield,
  Trash2,
  UserCheck,
  UserMinus,
  Users,
  XCircle,
} from 'lucide-react';
import {
  effectiveMemberRole,
  isInvitationActivePending,
  isShareableInvitation,
  isTeamOwner,
  parseAccountStatus,
  parseJoinRequestStatus,
  timestampToMillis,
  type ActivityLog,
  type MemberRole,
  type Team,
  type TeamInvitation,
  type TeamMember,
  type WorkspaceJoinRequest,
} from '../types/models';
import {
  approveJoinRequest,
  clearInvitationHistory,
  deleteInvitationRecord,
  permanentlyDeleteTeamMember,
  refreshInvitation,
  rejectJoinRequest,
  revokeInvitation,
  transferOwnership,
  updateMemberAccountStatus,
  updateMemberRole,
} from '../services/teamService';
import { buildJoinRequestActivityEvents } from '../utils/joinRequestActivity';
import { extractYearFromSkills } from '../utils/analyticsAndPoints';
import { buildDeepLinkUrl, buildWebLinkUrl, extractTokenFromInput } from '../utils/inviteTokens';
import { formatMillisIst } from '../utils/istTime';
import {
  AccountStatusBadge,
  InvitationStatusBadge,
  JoinRequestStatusBadge,
  MemberAvatarBadge,
  PillBadge,
  RoleBadge,
} from '../components/Badges';
import { JoinRequestsActivityLog } from '../components/Charts';
import { ConfirmModal } from '../components/WorkspaceModals';
import { WorkspaceQrModal } from '../components/WorkspaceQrModal';

interface TeamPageProps {
  team: Team;
  uid: string;
  currentUserName: string;
  isOwner: boolean;
  isPrivileged: boolean;
  members: TeamMember[];
  invitations: TeamInvitation[];
  joinRequests: WorkspaceJoinRequest[];
  activityLogs: ActivityLog[];
  onOpenInviteModal: () => void;
  onViewPortfolio: (memberUid: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const TeamPage: React.FC<TeamPageProps> = ({
  team,
  uid,
  currentUserName,
  isOwner,
  isPrivileged,
  members,
  invitations,
  joinRequests,
  activityLogs,
  onOpenInviteModal,
  onViewPortfolio,
  onShowToast,
}) => {
  const [tab, setTab] = useState<'DIRECTORY' | 'REQUESTS' | 'INVITATIONS'>('DIRECTORY');
  const [confirmState, setConfirmState] = useState<{
    title: string;
    message: string;
    confirmLabel: string;
    danger?: boolean;
    action: () => Promise<void>;
  } | null>(null);
  const [qrState, setQrState] = useState<{
    title: string;
    webLink: string;
    deepLink?: string;
    expiresAtMillis?: number;
  } | null>(null);

  const pendingJoinReqs = useMemo(
    () => joinRequests.filter((r) => parseJoinRequestStatus(r.status) === 'PENDING'),
    [joinRequests]
  );

  const joinActivityEvents = useMemo(
    () => buildJoinRequestActivityEvents(joinRequests, activityLogs, team.name),
    [joinRequests, activityLogs, team.name]
  );

  const emailInvitations = useMemo(
    () => invitations.filter((i) => !isShareableInvitation(i)),
    [invitations]
  );

  const handleRoleToggle = (member: TeamMember, nextRole: MemberRole) => {
    setConfirmState({
      title: `Change Role to ${nextRole}?`,
      message: `Change ${member.displayName}'s role to ${nextRole} in ${team.name}?`,
      confirmLabel: 'Update Role',
      action: async () => {
        await updateMemberRole({ team, member, newRole: nextRole, actorName: currentUserName });
        onShowToast(`${member.displayName} is now ${nextRole}.`, 'success');
      },
    });
  };

  const handleTransferOwnership = (member: TeamMember) => {
    setConfirmState({
      title: 'Transfer Workspace Ownership?',
      message: `Transfer primary ownership of ${team.name} to ${member.displayName}? You will become an Admin.`,
      confirmLabel: 'Transfer Ownership',
      danger: true,
      action: async () => {
        await transferOwnership({ team, targetMember: member, actorName: currentUserName });
        onShowToast(`Ownership transferred to ${member.displayName}.`, 'info');
      },
    });
  };

  const handleStatusToggle = (member: TeamMember) => {
    const active = parseAccountStatus(member.accountStatus) === 'ACTIVE';
    setConfirmState({
      title: active ? 'Deactivate Member?' : 'Reactivate Member?',
      message: active
        ? `Deactivate ${member.displayName}? They will not receive new tasks or compete on the leaderboard.`
        : `Restore ${member.displayName} to Active membership?`,
      confirmLabel: active ? 'Deactivate' : 'Reactivate',
      danger: active,
      action: async () => {
        await updateMemberAccountStatus({
          team,
          memberUid: member.uid,
          newStatus: active ? 'DEACTIVATED' : 'ACTIVE',
          actorName: currentUserName,
        });
        onShowToast(
          active ? `${member.displayName} deactivated.` : `${member.displayName} reactivated.`,
          'info'
        );
      },
    });
  };

  const handleDeleteMember = (member: TeamMember) => {
    setConfirmState({
      title: 'Permanently Remove Member?',
      message: `Permanently delete ${member.displayName} (${member.email}) from ${team.name}?`,
      confirmLabel: 'Remove Member',
      danger: true,
      action: async () => {
        await permanentlyDeleteTeamMember({ team, member, actorName: currentUserName });
        onShowToast('Successfully Removed Member', 'success');
      },
    });
  };

  const handleRefreshInvite = async (inv: TeamInvitation) => {
    try {
      const res = await refreshInvitation({ team, invitation: inv, actorName: currentUserName });
      setQrState({
        title: `Refreshed Invite for ${inv.invitedName}`,
        webLink: res.webLinkUrl,
        deepLink: res.deepLinkUrl,
        expiresAtMillis: res.invitation.expiresAtMillis,
      });
      onShowToast(`Invitation refreshed for ${inv.invitedName}.`, 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Refresh failed.', 'error');
    }
  };

  return (
    <div className="space-y-5">
      {/* Header Controls */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-2xl bg-[#ECF7D4] text-[#3F6212] flex items-center justify-center">
            <Users className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#171717]">Team Management</h2>
            <p className="text-xs text-[#777777]">
              {members.length} members • {pendingJoinReqs.length} pending join requests
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setTab('DIRECTORY')}
            className={`rounded-2xl px-3.5 py-2 text-xs font-bold ${
              tab === 'DIRECTORY' ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
            }`}
          >
            Directory ({members.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('REQUESTS')}
            className={`rounded-2xl px-3.5 py-2 text-xs font-bold ${
              tab === 'REQUESTS' ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
            }`}
          >
            Join Requests ({pendingJoinReqs.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('INVITATIONS')}
            className={`rounded-2xl px-3.5 py-2 text-xs font-bold ${
              tab === 'INVITATIONS' ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
            }`}
          >
            Email Invites ({emailInvitations.length})
          </button>
          {isPrivileged && (
            <button
              type="button"
              onClick={onOpenInviteModal}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-4 py-2 text-xs font-bold"
            >
              <MailPlus className="h-3.5 w-3.5" /> Invite Member
            </button>
          )}
        </div>
      </div>

      {tab === 'DIRECTORY' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {members.map((m) => {
            const role = effectiveMemberRole(m, team);
            const active = parseAccountStatus(m.accountStatus) === 'ACTIVE';
            const targetIsOwner = isTeamOwner(team, m.uid) || role === 'OWNER';
            const canDelete = isPrivileged && !targetIsOwner && m.uid !== uid && (isOwner || role !== 'ADMIN');
            return (
              <div
                key={m.uid}
                className="rounded-3xl bg-white border border-[#EBE7E5] p-5 flex flex-col justify-between gap-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0">
                    <MemberAvatarBadge name={m.displayName} photoUrl={m.photoUrl} size="lg" />
                    <div className="min-w-0">
                      <p className="text-sm font-bold text-[#171717] truncate">
                        {m.displayName} {m.uid === uid ? '(You)' : ''}
                      </p>
                      <p className="text-xs text-[#777777] truncate">{m.email}</p>
                      {(m.jobTitle || extractYearFromSkills(m.skills)) && (
                        <p className="text-[11px] font-semibold text-[#525252] mt-0.5 truncate">
                          {[m.jobTitle ? `Dept: ${m.jobTitle}` : '', extractYearFromSkills(m.skills)]
                            .filter(Boolean)
                            .join(' • ')}
                        </p>
                      )}
                    </div>
                  </div>
                  <div className="flex flex-col items-end gap-1.5">
                    <RoleBadge role={role} />
                    <AccountStatusBadge status={m.accountStatus} />
                  </div>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-[#EBE7E5]">
                  <button
                    type="button"
                    onClick={() => onViewPortfolio(m.uid)}
                    className="rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-1.5 text-xs font-semibold text-[#171717]"
                  >
                    View Portfolio
                  </button>

                  {isPrivileged && !targetIsOwner && m.uid !== uid && (
                    <div className="flex flex-wrap items-center gap-1.5">
                      {isOwner && active && (
                        <button
                          type="button"
                          onClick={() =>
                            handleRoleToggle(m, role === 'ADMIN' ? 'MEMBER' : 'ADMIN')
                          }
                          className="inline-flex items-center gap-1 rounded-xl bg-[#E6D9F5] text-[#5B21B6] px-2.5 py-1.5 text-[11px] font-bold"
                        >
                          <Shield className="h-3 w-3" />
                          {role === 'ADMIN' ? 'Demote' : 'Make Admin'}
                        </button>
                      )}
                      {isOwner && active && (
                        <button
                          type="button"
                          onClick={() => handleTransferOwnership(m)}
                          className="inline-flex items-center gap-1 rounded-xl bg-[#FEF3C7] text-[#B45309] px-2.5 py-1.5 text-[11px] font-bold"
                        >
                          <Crown className="h-3 w-3" /> Make Owner
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => handleStatusToggle(m)}
                        className={`inline-flex items-center gap-1 rounded-xl px-2.5 py-1.5 text-[11px] font-bold ${
                          active ? 'bg-[#F3D9D2] text-[#9A3412]' : 'bg-[#ECF7D4] text-[#3F6212]'
                        }`}
                      >
                        {active ? (
                          <>
                            <UserMinus className="h-3 w-3" /> Pause
                          </>
                        ) : (
                          <>
                            <UserCheck className="h-3 w-3" /> Restore
                          </>
                        )}
                      </button>
                      {canDelete && (
                        <button
                          type="button"
                          onClick={() => handleDeleteMember(m)}
                          className="h-7 w-7 rounded-xl bg-[#FEE2E2] text-[#B91C1C] flex items-center justify-center"
                          title="Permanently Remove"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {tab === 'REQUESTS' && (
        <div className="space-y-5">
          <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-4 shadow-xs">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h3 className="text-sm font-bold text-[#171717]">Join Requests &amp; Waiting List</h3>
              <div className="flex flex-wrap items-center gap-2">
                <PillBadge
                  label={`Pending: ${joinRequests.filter((r) => parseJoinRequestStatus(r.status) === 'PENDING').length}`}
                  bgClass="bg-[#FEF3C7]"
                  textClass="text-[#B45309]"
                />
                <PillBadge
                  label={`Approved: ${joinRequests.filter((r) => parseJoinRequestStatus(r.status) === 'ACCEPTED').length}`}
                  bgClass="bg-[#ECF7D4]"
                  textClass="text-[#3F6212]"
                />
                <PillBadge
                  label={`Declined: ${joinRequests.filter((r) => parseJoinRequestStatus(r.status) === 'REJECTED').length}`}
                  bgClass="bg-[#FEE2E2]"
                  textClass="text-[#B91C1C]"
                />
              </div>
            </div>

            {joinRequests.length === 0 ? (
              <p className="text-xs text-[#777777] text-center py-6">
                No join requests received via shareable workspace links yet.
              </p>
            ) : (
              <div className="space-y-2.5">
                {joinRequests.map((req) => {
                  const st = parseJoinRequestStatus(req.status);
                  const ts =
                    req.requestedAtMillis > 0
                      ? req.requestedAtMillis
                      : timestampToMillis(req.createdAt);
                  return (
                    <div
                      key={req.id}
                      className="rounded-2xl bg-[#F7F4F3] p-4 flex flex-wrap items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3">
                        <MemberAvatarBadge
                          name={req.applicantName}
                          photoUrl={req.applicantPhotoUrl}
                          size="md"
                        />
                        <div>
                          <div className="flex items-center gap-2">
                            <span className="text-sm font-bold text-[#171717]">
                              {req.applicantName}
                            </span>
                            <JoinRequestStatusBadge status={req.status} />
                          </div>
                          <p className="text-xs text-[#777777]">
                            {req.applicantEmail} • {ts > 0 ? formatMillisIst(ts) : req.requestDate}
                          </p>
                        </div>
                      </div>

                      {isPrivileged && st === 'PENDING' && (
                        <div className="flex items-center gap-2">
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await approveJoinRequest({ team, request: req, adminName: currentUserName });
                                onShowToast(`Approved ${req.applicantName}!`, 'success');
                              } catch (err: unknown) {
                                onShowToast(
                                  err instanceof Error ? err.message : 'Failed to approve request.',
                                  'error'
                                );
                              }
                            }}
                            className="inline-flex items-center gap-1 rounded-xl bg-[#65A30D] hover:bg-[#4D7C0F] text-white px-3.5 py-1.5 text-xs font-bold"
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await rejectJoinRequest({ team, request: req, adminName: currentUserName });
                                onShowToast(`Declined ${req.applicantName}.`, 'info');
                              } catch (err: unknown) {
                                onShowToast(
                                  err instanceof Error ? err.message : 'Failed to decline request.',
                                  'error'
                                );
                              }
                            }}
                            className="inline-flex items-center gap-1 rounded-xl bg-[#FEE2E2] text-[#B91C1C] px-3.5 py-1.5 text-xs font-bold"
                          >
                            <XCircle className="h-3.5 w-3.5" /> Decline
                          </button>
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            )}

            <JoinRequestsActivityLog events={joinActivityEvents} />
          </div>
        </div>
      )}

      {tab === 'INVITATIONS' && (
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-4 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <History className="h-4 w-4 text-[#3478E8]" />
              Email Invitations History ({emailInvitations.length})
            </h3>
            {isPrivileged && emailInvitations.some((i) => !isInvitationActivePending(i)) && (
              <button
                type="button"
                onClick={async () => {
                  try {
                    const n = await clearInvitationHistory(team, emailInvitations, currentUserName);
                    onShowToast(`Cleared ${n} historical invitation records.`, 'info');
                  } catch (err: unknown) {
                    onShowToast(
                      err instanceof Error ? err.message : 'Failed to clear invitation history.',
                      'error'
                    );
                  }
                }}
                className="rounded-xl border border-[#EBE7E5] px-3 py-1.5 text-xs font-semibold text-[#525252] hover:bg-[#F7F4F3]"
              >
                Clear Completed History
              </button>
            )}
          </div>

          {emailInvitations.length === 0 ? (
            <p className="text-xs text-[#777777] text-center py-6">
              No email-targeted invitations generated yet.
            </p>
          ) : (
            <div className="space-y-2.5">
              {emailInvitations.map((inv) => {
                const pending = isInvitationActivePending(inv);
                return (
                  <div
                    key={inv.id}
                    className="rounded-2xl bg-[#F7F4F3] p-4 flex flex-wrap items-center justify-between gap-3"
                  >
                    <div className="space-y-1">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-bold text-[#171717]">{inv.invitedName}</span>
                        <RoleBadge role={inv.role} />
                        <InvitationStatusBadge status={inv.status} />
                      </div>
                      <p className="text-xs text-[#777777]">
                        {inv.email} • Invited by {inv.invitedByName} •{' '}
                        {inv.expiresAtMillis > 0
                          ? `Expires ${formatMillisIst(inv.expiresAtMillis)}`
                          : 'Active'}
                      </p>
                    </div>

                    {isPrivileged && (
                      <div className="flex flex-wrap items-center gap-2">
                        {pending && inv.inviteLink && (
                          <button
                            type="button"
                            onClick={() => {
                              const raw = extractTokenFromInput(inv.inviteLink) || '';
                              setQrState({
                                title: `Invite QR: ${inv.invitedName}`,
                                webLink: raw ? buildWebLinkUrl(raw) : inv.inviteLink,
                                deepLink: raw ? buildDeepLinkUrl(raw) : inv.inviteLink,
                                expiresAtMillis: inv.expiresAtMillis,
                              });
                            }}
                            className="inline-flex items-center gap-1 rounded-xl bg-white border border-[#EBE7E5] px-3 py-1.5 text-xs font-semibold"
                          >
                            <QrCode className="h-3.5 w-3.5" /> View QR
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => handleRefreshInvite(inv)}
                          className="inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold"
                        >
                          <RefreshCw className="h-3.5 w-3.5" /> Refresh
                        </button>
                        {pending && (
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await revokeInvitation(team, inv, currentUserName);
                                onShowToast('Invitation revoked.', 'info');
                              } catch (err: unknown) {
                                onShowToast(
                                  err instanceof Error ? err.message : 'Failed to revoke invitation.',
                                  'error'
                                );
                              }
                            }}
                            className="rounded-xl bg-[#FEF3C7] text-[#B45309] px-3 py-1.5 text-xs font-semibold"
                          >
                            Revoke
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              await deleteInvitationRecord(team, inv, currentUserName);
                              onShowToast('Invitation deleted.', 'info');
                            } catch (err: unknown) {
                              onShowToast(
                                err instanceof Error ? err.message : 'Failed to delete invitation.',
                                'error'
                              );
                            }
                          }}
                          className="h-8 w-8 rounded-xl bg-[#FEE2E2] text-[#B91C1C] flex items-center justify-center"
                          title="Delete record"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {confirmState && (
        <ConfirmModal
          open={Boolean(confirmState)}
          title={confirmState.title}
          message={confirmState.message}
          confirmLabel={confirmState.confirmLabel}
          danger={confirmState.danger}
          onClose={() => setConfirmState(null)}
          onConfirm={confirmState.action}
        />
      )}

      {qrState && (
        <WorkspaceQrModal
          open={Boolean(qrState)}
          workspaceName={team.name}
          subtitle={qrState.title}
          webLink={qrState.webLink}
          deepLink={qrState.deepLink}
          expiresAtMillis={qrState.expiresAtMillis}
          onClose={() => setQrState(null)}
          onCopied={(msg) => onShowToast(msg, 'success')}
        />
      )}
    </div>
  );
};
