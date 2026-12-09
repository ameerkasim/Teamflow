import React, { useRef, useState } from 'react';
import { X, Activity, KeyRound, MailPlus, Building2, Megaphone, ImageUp } from 'lucide-react';
import {
  WORKSPACE_TYPE_LABELS,
  type ActivityLog,
  type AnnouncementPriority,
  type MemberRole,
  type WorkspaceType,
} from '../types/models';
import { formatTimestamp } from '../utils/istTime';
import { extractTokenFromInput } from '../utils/inviteTokens';
import { decodeTeamFlowInviteFromFile } from '../utils/qrImageDecoder';

export const AnnouncementModal: React.FC<{
  open: boolean;
  onClose: () => void;
  onPublish: (payload: {
    title: string;
    content: string;
    priority: AnnouncementPriority;
    pinned: boolean;
    expiresAtDate: string;
    attachmentName: string;
  }) => Promise<void>;
}> = ({ open, onClose, onPublish }) => {
  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [priority, setPriority] = useState<AnnouncementPriority>('NORMAL');
  const [pinned, setPinned] = useState(false);
  const [expiresAtDate, setExpiresAtDate] = useState('');
  const [attachmentName, setAttachmentName] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (title.trim().length < 2 || content.trim().length < 2) {
      setError('Title and content must be at least 2 characters.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onPublish({
        title: title.trim(),
        content: content.trim(),
        priority,
        pinned,
        expiresAtDate,
        attachmentName: attachmentName.trim(),
      });
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to publish announcement.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-lg rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="h-9 w-9 rounded-2xl bg-[#F3D9D2] flex items-center justify-center text-[#171717]">
              <Megaphone className="h-4 w-4" />
            </div>
            <h3 className="text-lg font-bold text-[#171717]">Publish Announcement</h3>
          </div>
          <button type="button" onClick={onClose} className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center">
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Title *</label>
          <input
            type="text"
            required
            maxLength={120}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Release Window Notice"
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Message *</label>
          <textarea
            rows={4}
            required
            maxLength={3000}
            value={content}
            onChange={(e) => setContent(e.target.value)}
            placeholder="Details for all workspace members..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="grid grid-cols-3 gap-2">
          {(['NORMAL', 'IMPORTANT', 'URGENT'] as AnnouncementPriority[]).map((p) => (
            <button
              key={p}
              type="button"
              onClick={() => setPriority(p)}
              className={`rounded-2xl py-2 text-xs font-bold ${
                priority === p ? 'bg-[#171717] text-white' : 'bg-[#F7F4F3] text-[#525252]'
              }`}
            >
              {p}
            </button>
          ))}
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Expires On (opt)</label>
            <input
              type="date"
              value={expiresAtDate}
              onChange={(e) => setExpiresAtDate(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Attachment Label (opt)</label>
            <input
              type="text"
              maxLength={200}
              value={attachmentName}
              onChange={(e) => setAttachmentName(e.target.value)}
              placeholder="playbook-v2.pdf"
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
            />
          </div>
        </div>

        <label className="flex items-center gap-2 text-xs font-semibold text-[#171717] cursor-pointer">
          <input
            type="checkbox"
            checked={pinned}
            onChange={(e) => setPinned(e.target.checked)}
            className="h-4 w-4 accent-[#3478E8]"
          />
          Pin announcement to top
        </label>

        <div className="flex justify-end gap-3 pt-1">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2.5 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#171717] text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Publishing...' : 'Publish'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const InviteMemberModal: React.FC<{
  open: boolean;
  isOwner: boolean;
  onClose: () => void;
  onGenerate: (payload: {
    email: string;
    invitedName: string;
    role: MemberRole;
    expiresInDays: number;
  }) => Promise<void>;
}> = ({ open, isOwner, onClose, onGenerate }) => {
  const [email, setEmail] = useState('');
  const [invitedName, setInvitedName] = useState('');
  const [role, setRole] = useState<MemberRole>('MEMBER');
  const [expiresInDays, setExpiresInDays] = useState(7);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await onGenerate({
        email: email.trim(),
        invitedName: invitedName.trim(),
        role,
        expiresInDays,
      });
      setEmail('');
      setInvitedName('');
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to invite member.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="h-9 w-9 rounded-2xl bg-[#E8F1FD] flex items-center justify-center text-[#3478E8]">
              <MailPlus className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-base font-bold text-[#171717]">Invite Member by Email</h3>
              <p className="text-xs text-[#777777]">Generates a single-use invite link &amp; QR code</p>
            </div>
          </div>
          <button type="button" onClick={onClose} className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center">
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Google Email *</label>
          <input
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="teammate@gmail.com"
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>
        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Full Name *</label>
          <input
            type="text"
            required
            maxLength={80}
            value={invitedName}
            onChange={(e) => setInvitedName(e.target.value)}
            placeholder="Alex Morgan"
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Role</label>
            <select
              value={role}
              onChange={(e) => setRole(e.target.value as MemberRole)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            >
              <option value="MEMBER">Member</option>
              {isOwner && <option value="ADMIN">Admin</option>}
            </select>
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Link Expiry</label>
            <select
              value={expiresInDays}
              onChange={(e) => setExpiresInDays(Number(e.target.value))}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            >
              <option value={3}>3 Days</option>
              <option value={7}>7 Days</option>
              <option value={14}>14 Days</option>
              <option value={30}>30 Days</option>
            </select>
          </div>
        </div>

        <div className="flex justify-end gap-3 pt-1">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#3478E8] text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Generating...' : 'Generate Invite Link'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const CreateWorkspaceModal: React.FC<{
  open: boolean;
  onClose: () => void;
  onCreate: (payload: {
    name: string;
    description: string;
    workspaceType: WorkspaceType;
    weeklyTargetHours: number;
  }) => Promise<void>;
}> = ({ open, onClose, onCreate }) => {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [workspaceType, setWorkspaceType] = useState<WorkspaceType>('CLASS');
  const [weeklyTargetHours, setWeeklyTargetHours] = useState('40');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (name.trim().length < 2) {
      setError('Workspace name must be 2 to 80 characters.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onCreate({
        name: name.trim(),
        description: description.trim(),
        workspaceType,
        weeklyTargetHours: Number(weeklyTargetHours) || 40,
      });
      setName('');
      setDescription('');
      setWorkspaceType('CLASS');
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to create workspace.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="h-9 w-9 rounded-2xl bg-[#E6D9F5] flex items-center justify-center text-[#5B21B6]">
              <Building2 className="h-4 w-4" />
            </div>
            <h3 className="text-lg font-bold text-[#171717]">Create New Workspace</h3>
          </div>
          <button type="button" onClick={onClose} className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center">
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Workspace Name *</label>
          <input
            type="text"
            required
            maxLength={80}
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Product Engineering"
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>
        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1.5">Workspace Type</label>
          <div className="grid grid-cols-2 gap-2">
            {(['COLLEGE', 'CLASS'] as WorkspaceType[]).map((wt) => (
              <button
                key={wt}
                type="button"
                onClick={() => setWorkspaceType(wt)}
                className={`rounded-2xl py-2 px-3 text-xs font-bold border transition ${
                  workspaceType === wt
                    ? 'bg-[#171717] text-white border-[#171717]'
                    : 'bg-[#F7F4F3] text-[#525252] border-[#EBE7E5] hover:bg-[#EBE7E5]'
                }`}
              >
                {WORKSPACE_TYPE_LABELS[wt]}
              </button>
            ))}
          </div>
        </div>
        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Description</label>
          <textarea
            rows={2}
            maxLength={400}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Team goals, cadence, and responsibilities..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>
        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Weekly Target Hours</label>
          <input
            type="number"
            min="1"
            max="168"
            value={weeklyTargetHours}
            onChange={(e) => setWeeklyTargetHours(e.target.value)}
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="flex justify-end gap-3 pt-1">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2.5 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#171717] text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Creating...' : 'Create Workspace'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const JoinByTokenModal: React.FC<{
  open: boolean;
  onClose: () => void;
  onResolveToken: (token: string) => void;
}> = ({ open, onClose, onResolveToken }) => {
  const [input, setInput] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [decodingImage, setDecodingImage] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  if (!open) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const token = extractTokenFromInput(input);
    if (!token) {
      setError('Paste a valid invitation URL or token.');
      return;
    }
    setError(null);
    setInput('');
    onClose();
    onResolveToken(token);
  };

  const handleQrFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setDecodingImage(true);
    setError(null);
    try {
      const token = await decodeTeamFlowInviteFromFile(file);
      setInput('');
      onClose();
      onResolveToken(token);
    } catch (err: unknown) {
      setError(
        err instanceof Error
          ? err.message
          : 'The selected image does not contain a valid ISSAC TEAM TASK MANAGEMENT invitation QR code.'
      );
    } finally {
      setDecodingImage(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="h-9 w-9 rounded-2xl bg-[#E8F1FD] flex items-center justify-center text-[#3478E8]">
              <KeyRound className="h-4 w-4" />
            </div>
            <h3 className="text-base font-bold text-[#171717]">Join with Invite Link or QR</h3>
          </div>
          <button type="button" onClick={onClose} className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center">
            <X className="h-4 w-4" />
          </button>
        </div>

        <input
          ref={fileInputRef}
          type="file"
          accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
          onChange={handleQrFileSelected}
          className="hidden"
          data-testid="join-qr-file-input"
        />

        <button
          type="button"
          disabled={decodingImage}
          onClick={() => fileInputRef.current?.click()}
          className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] hover:bg-[#EFECE9] px-4 py-2.5 text-sm font-semibold text-[#171717] flex items-center justify-center gap-2 disabled:opacity-50"
          data-testid="join-upload-qr-button"
        >
          <ImageUp className="h-4 w-4 text-[#3478E8]" />
          {decodingImage ? 'Reading QR Code...' : 'Upload QR Screenshot (JPG, PNG, WEBP)'}
        </button>

        <div className="flex items-center gap-2 text-[11px] font-semibold text-[#9B9591] uppercase">
          <span className="h-px flex-1 bg-[#EBE7E5]" />
          <span>or paste link / token</span>
          <span className="h-px flex-1 bg-[#EBE7E5]" />
        </div>

        {error && (
          <div
            className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-3 py-2 text-xs font-semibold"
            data-testid="join-qr-error-banner"
          >
            {error}
          </div>
        )}

        <input
          type="text"
          value={input}
          onChange={(e) => {
            setInput(e.target.value);
            setError(null);
          }}
          placeholder="Paste https://.../invite?token=... or token string"
          className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
        />

        <div className="flex justify-end gap-3">
          <button
            type="button"
            onClick={onClose}
            disabled={decodingImage}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={decodingImage}
            className="rounded-2xl bg-[#3478E8] text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
          >
            Preview Invitation
          </button>
        </div>
      </form>
    </div>
  );
};

export const WorkspaceAuditLogsModal: React.FC<{
  open: boolean;
  logs: ActivityLog[];
  onClose: () => void;
}> = ({ open, logs, onClose }) => {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <div className="w-full max-w-2xl max-h-[85vh] flex flex-col rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Activity className="h-5 w-5 text-[#3478E8]" />
            <h3 className="text-lg font-bold text-[#171717]">Workspace Audit Logs ({logs.length})</h3>
          </div>
          <button type="button" onClick={onClose} className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto space-y-2.5 pr-1">
          {logs.length === 0 ? (
            <p className="text-sm text-[#777777] text-center py-8">No activity recorded yet.</p>
          ) : (
            logs.map((log) => (
              <div key={log.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 text-xs space-y-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-[#171717]">
                    {log.actorName} ({log.actorRole}) • {log.action}
                  </span>
                  <span className="text-[#777777] whitespace-nowrap">{formatTimestamp(log.createdAt)}</span>
                </div>
                <p className="font-semibold text-[#3478E8]">{log.targetTitle}</p>
                <p className="text-[#525252]">{log.details}</p>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};

export const ConfirmModal: React.FC<{
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  danger?: boolean;
  onClose: () => void;
  onConfirm: () => Promise<void> | void;
}> = ({ open, title, message, confirmLabel = 'Confirm', danger = false, onClose, onConfirm }) => {
  const [busy, setBusy] = useState(false);
  if (!open) return null;

  const run = async () => {
    setBusy(true);
    try {
      await onConfirm();
      onClose();
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <div className="w-full max-w-sm rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl">
        <h3 className="text-base font-bold text-[#171717]">{title}</h3>
        <p className="text-sm text-[#525252]">{message}</p>
        <div className="flex justify-end gap-2.5">
          <button
            type="button"
            disabled={busy}
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold text-[#525252] disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={run}
            className={`rounded-2xl px-4 py-2 text-sm font-semibold text-white disabled:opacity-50 ${
              danger ? 'bg-[#DC2626] hover:bg-red-700' : 'bg-[#171717] hover:bg-black'
            }`}
          >
            {busy ? 'Working...' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
};
