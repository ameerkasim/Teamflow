import React, { useEffect, useState } from 'react';
import {
  Activity,
  Building2,
  Check,
  CheckCircle2,
  Copy,
  History,
  KeyRound,
  Link2,
  Plus,
  QrCode,
  RefreshCw,
  Save,
  Shield,
  Sliders,
  Trash2,
  UserPlus,
  Users,
  XCircle,
} from 'lucide-react';
import {
  effectiveAdminUids,
  effectiveMemberRole,
  effectiveOwnerEmail,
  effectiveOwnerUid,
  isInvitationActivePending,
  parseJoinRequestStatus,
  timestampToMillis,
  type ActivityLog,
  type Team,
  type TeamInvitation,
  type TeamMember,
  type WorkspaceJoinRequest,
} from '../types/models';
import {
  approveJoinRequest,
  generateShareableWorkspaceInviteLink,
  rejectJoinRequest,
  revokeShareableWorkspaceInviteLink,
  updateTeamSettings,
} from '../services/teamService';
import { buildDeepLinkUrl, buildWebLinkUrl, extractTokenFromInput } from '../utils/inviteTokens';
import { formatMillisIst } from '../utils/istTime';
import {
  AccountStatusBadge,
  InvitationStatusBadge,
  JoinRequestStatusBadge,
  MemberAvatarBadge,
  RoleBadge,
} from '../components/Badges';
import { JoinRequestsStatusVisualizer } from '../components/Charts';
import { WorkspaceAuditLogsModal } from '../components/WorkspaceModals';
import { WorkspaceQrModal } from '../components/WorkspaceQrModal';

interface WorkspacePageProps {
  team: Team;
  teams: Team[];
  uid: string;
  currentUserName: string;
  isPrivileged: boolean;
  members: TeamMember[];
  invitations: TeamInvitation[];
  joinRequests: WorkspaceJoinRequest[];
  activityLogs: ActivityLog[];
  activeShareableInvite: TeamInvitation | null;
  onSwitchWorkspace: (teamId: string) => void;
  onOpenCreateWorkspace: () => void;
  onOpenJoinByToken: () => void;
  onOpenInviteMember: () => void;
  onViewPortfolio: (memberUid: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const WorkspacePage: React.FC<WorkspacePageProps> = ({
  team,
  teams,
  uid,
  currentUserName,
  isPrivileged,
  members,
  invitations,
  joinRequests,
  activityLogs,
  activeShareableInvite,
  onSwitchWorkspace,
  onOpenCreateWorkspace,
  onOpenJoinByToken,
  onOpenInviteMember,
  onViewPortfolio,
  onShowToast,
}) => {
  const [wsName, setWsName] = useState(team.name);
  const [wsDesc, setWsDesc] = useState(team.description || '');
  const [wsTimezone, setWsTimezone] = useState(team.timezone || 'Asia/Kolkata');
  const [wsTargetHours, setWsTargetHours] = useState(String(team.weeklyTargetHours || 40));
  const [allowRevision, setAllowRevision] = useState(team.allowSelfRevision);
  const [savingSettings, setSavingSettings] = useState(false);

  const [copiedId, setCopiedId] = useState(false);
  const [busyShareable, setBusyShareable] = useState(false);
  const [auditOpen, setAuditOpen] = useState(false);
  const [qrModalData, setQrModalData] = useState<{
    webLink: string;
    deepLink?: string;
    expiresAtMillis?: number;
  } | null>(null);

  useEffect(() => {
    setWsName(team.name);
    setWsDesc(team.description || '');
    setWsTimezone(team.timezone || 'Asia/Kolkata');
    setWsTargetHours(String(team.weeklyTargetHours || 40));
    setAllowRevision(team.allowSelfRevision);
  }, [team.id, team.name, team.description, team.timezone, team.weeklyTargetHours, team.allowSelfRevision]);

  const ownerUid = effectiveOwnerUid(team);
  const ownerEmail = effectiveOwnerEmail(team);
  const adminUids = effectiveAdminUids(team);
  const ownerMember = members.find((m) => m.uid === ownerUid);
  const adminMembers = members.filter((m) => adminUids.includes(m.uid) && m.uid !== ownerUid);
  const pendingJoinReqs = joinRequests.filter((r) => parseJoinRequestStatus(r.status) === 'PENDING');

  const copyWorkspaceId = async () => {
    try {
      await navigator.clipboard.writeText(team.id);
      setCopiedId(true);
      onShowToast('Workspace ID copied!', 'success');
      window.setTimeout(() => setCopiedId(false), 2000);
    } catch {
      onShowToast('Could not copy Workspace ID.', 'error');
    }
  };

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSettings(true);
    try {
      await updateTeamSettings({
        team,
        name: wsName,
        description: wsDesc,
        timezone: wsTimezone,
        weeklyTargetHours: Number(wsTargetHours) || 40,
        allowSelfRevision: allowRevision,
        actorName: currentUserName,
      });
      onShowToast('Workspace settings saved.', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to save workspace settings.', 'error');
    } finally {
      setSavingSettings(false);
    }
  };

  const handleGenerateShareableLink = async () => {
    setBusyShareable(true);
    try {
      const res = await generateShareableWorkspaceInviteLink({
        team,
        expiresInDays: 30,
        actorName: currentUserName,
      });
      setQrModalData({
        webLink: res.webLinkUrl,
        deepLink: res.deepLinkUrl,
        expiresAtMillis: res.invitation.expiresAtMillis,
      });
      onShowToast('Shareable workspace invite link & QR ready!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to generate link.', 'error');
    } finally {
      setBusyShareable(false);
    }
  };

  const handleOpenExistingShareableQr = () => {
    if (!activeShareableInvite?.inviteLink) return;
    const raw = extractTokenFromInput(activeShareableInvite.inviteLink);
    setQrModalData({
      webLink: raw ? buildWebLinkUrl(raw) : activeShareableInvite.inviteLink,
      deepLink: raw ? buildDeepLinkUrl(raw) : undefined,
      expiresAtMillis: activeShareableInvite.expiresAtMillis,
    });
  };

  const handleRevokeShareable = async () => {
    if (!activeShareableInvite) return;
    setBusyShareable(true);
    try {
      await revokeShareableWorkspaceInviteLink({
        team,
        tokenHash: activeShareableInvite.tokenHash,
        actorName: currentUserName,
      });
      onShowToast('Shareable workspace invite link revoked.', 'info');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Revoke failed.', 'error');
    } finally {
      setBusyShareable(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Workspace Hero Card */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 shadow-xs space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-start gap-4">
            <div className="h-12 w-12 rounded-2xl bg-[#171717] text-[#C8DE75] flex items-center justify-center shrink-0">
              <Building2 className="h-6 w-6" />
            </div>
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-xl font-extrabold text-[#171717]">{team.name}</h2>
                <RoleBadge role={uid === ownerUid ? 'OWNER' : isPrivileged ? 'ADMIN' : 'MEMBER'} />
              </div>
              <p className="text-xs sm:text-sm text-[#525252]">
                {team.description || 'Collaborative workspace synced in real time between Android & Web.'}
              </p>
              <div className="flex flex-wrap items-center gap-2 pt-1">
                <span className="text-[11px] font-mono bg-[#F7F4F3] border border-[#EBE7E5] rounded-xl px-2.5 py-1 text-[#525252]">
                  ID: {team.id}
                </span>
                <button
                  type="button"
                  onClick={copyWorkspaceId}
                  className="inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-2.5 py-1 text-[11px] font-semibold text-[#171717]"
                >
                  {copiedId ? <Check className="h-3 w-3 text-[#65A30D]" /> : <Copy className="h-3 w-3" />}
                  {copiedId ? 'Copied' : 'Copy ID'}
                </button>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setAuditOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-2xl border border-[#EBE7E5] bg-white hover:bg-[#F7F4F3] px-3.5 py-2 text-xs font-semibold"
            >
              <Activity className="h-3.5 w-3.5 text-[#3478E8]" /> Audit Logs ({activityLogs.length})
            </button>
            <button
              type="button"
              onClick={onOpenCreateWorkspace}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-3.5 py-2 text-xs font-semibold"
            >
              <Plus className="h-3.5 w-3.5 text-[#C8DE75]" /> New Workspace
            </button>
            <button
              type="button"
              onClick={onOpenJoinByToken}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#E6D9F5] text-[#5B21B6] px-3.5 py-2 text-xs font-semibold"
            >
              <KeyRound className="h-3.5 w-3.5" /> Join Another
            </button>
          </div>
        </div>

        {/* Owner / Admin / Stats Strip */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3 pt-2 border-t border-[#EBE7E5]">
          <div className="rounded-2xl bg-[#F7F4F3] p-3.5 flex items-center gap-3">
            <MemberAvatarBadge
              name={ownerMember?.displayName || ownerEmail}
              photoUrl={ownerMember?.photoUrl}
              size="md"
            />
            <div className="min-w-0">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">
                Workspace Owner
              </p>
              <p className="text-xs font-bold text-[#171717] truncate">
                {ownerMember?.displayName || ownerEmail}
              </p>
              <p className="text-[11px] text-[#777777] truncate">{ownerEmail}</p>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F4F3] p-3.5 flex items-center gap-3">
            <div className="h-9 w-9 rounded-2xl bg-[#E6D9F5] text-[#5B21B6] flex items-center justify-center shrink-0">
              <Shield className="h-4 w-4" />
            </div>
            <div className="min-w-0">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">
                Workspace Admins
              </p>
              <p className="text-xs font-bold text-[#171717] truncate">
                {adminMembers.length > 0
                  ? adminMembers.map((a) => a.displayName).join(', ')
                  : 'Owner managed'}
              </p>
              <p className="text-[11px] text-[#777777]">
                {team.timezone} • {team.weeklyTargetHours}h/week
              </p>
            </div>
          </div>

          <div className="rounded-2xl bg-[#F7F4F3] p-3.5">
            <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777] mb-1.5">
              Switch Workspace ({teams.length})
            </p>
            <select
              value={team.id}
              onChange={(e) => onSwitchWorkspace(e.target.value)}
              className="w-full rounded-xl border border-[#EBE7E5] bg-white px-3 py-1.5 text-xs font-semibold text-[#171717]"
            >
              {teams.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.name}
                </option>
              ))}
            </select>
          </div>
        </div>
      </div>

      {/* Shareable Workspace Link & QR + Settings */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        {/* Shareable Invitation Link & QR */}
        <div className="xl:col-span-6 rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <div className="h-9 w-9 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
                <QrCode className="h-4 w-4" />
              </div>
              <div>
                <h3 className="text-sm font-bold text-[#171717]">
                  Workspace Invitation Link &amp; QR Code
                </h3>
                <p className="text-xs text-[#777777]">
                  Shareable link triggers an approval request from new applicants
                </p>
              </div>
            </div>
            {isPrivileged && (
              <button
                type="button"
                onClick={onOpenInviteMember}
                className="inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-1.5 text-xs font-semibold"
              >
                <UserPlus className="h-3.5 w-3.5" /> Email Invite
              </button>
            )}
          </div>

          {activeShareableInvite ? (
            <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-4 space-y-3">
              <div className="flex items-center justify-between text-xs">
                <span className="font-bold text-[#3F6212] bg-[#ECF7D4] px-2.5 py-0.5 rounded-full">
                  Active Shareable Link
                </span>
                <span className="text-[#777777]">
                  Expires{' '}
                  {activeShareableInvite.expiresAtMillis > 0
                    ? formatMillisIst(activeShareableInvite.expiresAtMillis)
                    : 'Never'}
                </span>
              </div>
              <input
                type="text"
                readOnly
                value={(() => {
                  const raw = extractTokenFromInput(activeShareableInvite.inviteLink);
                  return raw ? buildWebLinkUrl(raw) : activeShareableInvite.inviteLink;
                })()}
                className="w-full rounded-xl border border-[#EBE7E5] bg-white px-3 py-2 text-xs font-mono text-[#171717]"
              />
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={handleOpenExistingShareableQr}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#171717] text-white px-3.5 py-2 text-xs font-semibold"
                >
                  <QrCode className="h-3.5 w-3.5 text-[#C8DE75]" /> Show / Download QR
                </button>
                {isPrivileged && (
                  <>
                    <button
                      type="button"
                      disabled={busyShareable}
                      onClick={handleGenerateShareableLink}
                      className="inline-flex items-center gap-1.5 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3.5 py-2 text-xs font-semibold"
                    >
                      <RefreshCw className="h-3.5 w-3.5" /> Rotate Link
                    </button>
                    <button
                      type="button"
                      disabled={busyShareable}
                      onClick={handleRevokeShareable}
                      className="inline-flex items-center gap-1.5 rounded-xl bg-[#FEE2E2] text-[#B91C1C] px-3.5 py-2 text-xs font-semibold"
                    >
                      <Trash2 className="h-3.5 w-3.5" /> Revoke
                    </button>
                  </>
                )}
              </div>
            </div>
          ) : (
            <div className="rounded-2xl bg-[#F7F4F3] p-5 text-center space-y-3">
              <p className="text-xs text-[#777777]">
                {isPrivileged
                  ? 'No active shareable workspace link yet. Generate one to display a downloadable QR code.'
                  : 'No active shareable invite link is currently published by admins.'}
              </p>
              {isPrivileged && (
                <button
                  type="button"
                  disabled={busyShareable}
                  onClick={handleGenerateShareableLink}
                  className="inline-flex items-center gap-1.5 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-4 py-2 text-xs font-bold disabled:opacity-50"
                >
                  <Link2 className="h-4 w-4" />
                  {busyShareable ? 'Generating...' : 'Generate Shareable Link & QR'}
                </button>
              )}
            </div>
          )}

          {/* Join Requests Summary & Quick Actions (Admin/Owner) */}
          {isPrivileged && (
            <div className="space-y-3 pt-2 border-t border-[#EBE7E5]">
              <JoinRequestsStatusVisualizer requests={joinRequests} />
              {pendingJoinReqs.length > 0 && (
                <div className="space-y-2">
                  <p className="text-xs font-bold text-[#171717]">
                    Pending Join Requests ({pendingJoinReqs.length})
                  </p>
                  {pendingJoinReqs.map((req) => (
                    <div
                      key={req.id}
                      className="rounded-2xl bg-[#F7F4F3] p-3 flex flex-wrap items-center justify-between gap-2"
                    >
                      <div className="min-w-0">
                        <p className="text-xs font-bold text-[#171717] truncate">
                          {req.applicantName}
                        </p>
                        <p className="text-[11px] text-[#777777] truncate">{req.applicantEmail}</p>
                      </div>
                      <div className="flex items-center gap-1.5">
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
                          className="inline-flex items-center gap-1 rounded-xl bg-[#65A30D] text-white px-3 py-1 text-[11px] font-bold"
                        >
                          <CheckCircle2 className="h-3 w-3" /> Accept
                        </button>
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              await rejectJoinRequest({ team, request: req, adminName: currentUserName });
                              onShowToast(`Rejected ${req.applicantName}.`, 'info');
                            } catch (err: unknown) {
                              onShowToast(
                                err instanceof Error ? err.message : 'Failed to reject request.',
                                'error'
                              );
                            }
                          }}
                          className="inline-flex items-center gap-1 rounded-xl bg-[#FEE2E2] text-[#B91C1C] px-3 py-1 text-[11px] font-bold"
                        >
                          <XCircle className="h-3 w-3" /> Reject
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Workspace Settings & Rules */}
        <div className="xl:col-span-6 rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
          <div className="flex items-center gap-2.5">
            <div className="h-9 w-9 rounded-2xl bg-[#F3D9D2] text-[#9A3412] flex items-center justify-center">
              <Sliders className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-sm font-bold text-[#171717]">Workspace Configuration</h3>
              <p className="text-xs text-[#777777]">
                {isPrivileged
                  ? 'Changes sync immediately with ISSAC TEAM TASK MANAGEMENT Android & Web'
                  : 'Read-only view — Owner/Admin manages workspace settings'}
              </p>
            </div>
          </div>

          <form onSubmit={handleSaveSettings} className="space-y-3.5">
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Workspace Name
              </label>
              <input
                type="text"
                disabled={!isPrivileged}
                value={wsName}
                onChange={(e) => setWsName(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2 text-sm disabled:opacity-70"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Description</label>
              <textarea
                rows={2}
                disabled={!isPrivileged}
                value={wsDesc}
                onChange={(e) => setWsDesc(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2 text-sm disabled:opacity-70"
              />
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Timezone</label>
                <input
                  type="text"
                  disabled={!isPrivileged}
                  value={wsTimezone}
                  onChange={(e) => setWsTimezone(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs disabled:opacity-70"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">
                  Weekly Target Hours
                </label>
                <input
                  type="number"
                  min={1}
                  max={168}
                  disabled={!isPrivileged}
                  value={wsTargetHours}
                  onChange={(e) => setWsTargetHours(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs disabled:opacity-70"
                />
              </div>
            </div>

            <label className="flex items-center gap-2 text-xs font-semibold text-[#171717] pt-1">
              <input
                type="checkbox"
                disabled={!isPrivileged}
                checked={allowRevision}
                onChange={(e) => setAllowRevision(e.target.checked)}
                className="h-4 w-4 accent-[#3478E8]"
              />
              Allow members to revise their daily standup updates
            </label>

            {isPrivileged && (
              <div className="flex justify-end pt-2">
                <button
                  type="submit"
                  disabled={savingSettings}
                  className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-5 py-2.5 text-xs font-bold disabled:opacity-50"
                >
                  <Save className="h-3.5 w-3.5 text-[#C8DE75]" />
                  {savingSettings ? 'Saving...' : 'Save Workspace Settings'}
                </button>
              </div>
            )}
          </form>
        </div>
      </div>

      {/* Members Overview & Invitation History */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
            <Users className="h-4 w-4 text-[#3478E8]" /> Current Members &amp; Roles ({members.length})
          </h3>
          <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
            {members.map((m) => (
              <button
                key={m.uid}
                type="button"
                onClick={() => onViewPortfolio(m.uid)}
                className="w-full rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5]/80 px-3.5 py-2.5 flex items-center justify-between gap-2 text-left transition"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <MemberAvatarBadge name={m.displayName} photoUrl={m.photoUrl} size="sm" />
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-[#171717] truncate">{m.displayName}</p>
                    <p className="text-[11px] text-[#777777] truncate">{m.email}</p>
                  </div>
                </div>
                <div className="flex items-center gap-1.5 shrink-0">
                  <RoleBadge role={effectiveMemberRole(m, team)} />
                  <AccountStatusBadge status={m.accountStatus} />
                </div>
              </button>
            ))}
          </div>
        </div>

        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
            <History className="h-4 w-4 text-[#A66BE8]" />
            Invitation &amp; Join History ({invitations.length + joinRequests.length})
          </h3>
          <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
            {joinRequests.slice(0, 10).map((req) => (
              <div
                key={`req-${req.id}`}
                className="rounded-2xl bg-[#F7F4F3] px-3.5 py-2.5 flex items-center justify-between gap-2 text-xs"
              >
                <div className="min-w-0">
                  <p className="font-bold text-[#171717] truncate">{req.applicantName}</p>
                  <p className="text-[11px] text-[#777777] truncate">
                    Join Request •{' '}
                    {req.requestedAtMillis > 0
                      ? formatMillisIst(req.requestedAtMillis)
                      : timestampToMillis(req.createdAt) > 0
                        ? formatMillisIst(timestampToMillis(req.createdAt))
                        : req.requestDate}
                  </p>
                </div>
                <JoinRequestStatusBadge status={req.status} />
              </div>
            ))}
            {invitations.slice(0, 10).map((inv) => (
              <div
                key={`inv-${inv.id}`}
                className="rounded-2xl bg-[#F7F4F3] px-3.5 py-2.5 flex items-center justify-between gap-2 text-xs"
              >
                <div className="min-w-0">
                  <p className="font-bold text-[#171717] truncate">
                    {inv.invitedName || inv.email || 'Shareable Link'}
                  </p>
                  <p className="text-[11px] text-[#777777] truncate">
                    {inv.email || 'Open workspace invite'} •{' '}
                    {isInvitationActivePending(inv) ? 'Active' : inv.status}
                  </p>
                </div>
                <InvitationStatusBadge status={inv.status} />
              </div>
            ))}
            {invitations.length === 0 && joinRequests.length === 0 && (
              <p className="text-xs text-[#777777] py-6 text-center">No invitation activity yet.</p>
            )}
          </div>
        </div>
      </div>

      <WorkspaceAuditLogsModal
        open={auditOpen}
        logs={activityLogs}
        onClose={() => setAuditOpen(false)}
      />

      {qrModalData && (
        <WorkspaceQrModal
          open={Boolean(qrModalData)}
          workspaceName={team.name}
          subtitle="Shareable Workspace Join Request Link"
          webLink={qrModalData.webLink}
          deepLink={qrModalData.deepLink}
          expiresAtMillis={qrModalData.expiresAtMillis}
          onClose={() => setQrModalData(null)}
          onCopied={(msg) => onShowToast(msg, 'success')}
        />
      )}
    </div>
  );
};
