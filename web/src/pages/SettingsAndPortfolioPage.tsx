import React, { useEffect, useState, useRef } from 'react';
import {
  ArrowLeft,
  Award,
  Briefcase,
  Camera,
  LogOut,
  Save,
  Settings,
  Smartphone,
  Sparkles,
  User as UserIcon,
} from 'lucide-react';
import {
  effectiveMemberRole,
  type DailyUpdate,
  type PointTransaction,
  type TaskItem,
  type Team,
  type TeamMember,
  type UserProfile,
} from '../types/models';
import {
  signOutUser,
  updateMemberPortfolio,
  updateUserProfile,
  uploadUserProfilePhoto,
} from '../services/teamService';
import { DEFAULT_APP_DOWNLOAD_URL } from '../utils/inviteTokens';
import { formatPoints } from '../utils/analyticsAndPoints';
import { AccountStatusBadge, MemberAvatarBadge, RoleBadge } from '../components/Badges';

interface SettingsProfilePageProps {
  uid: string;
  userProfile: UserProfile | null;
  currentUserName: string;
  currentUserEmail: string;
  currentUserPhoto?: string | null;
  activeTeam: Team | null;
  onViewPortfolio: (uid: string) => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const SettingsProfilePage: React.FC<SettingsProfilePageProps> = ({
  uid,
  userProfile,
  currentUserName,
  currentUserEmail,
  currentUserPhoto,
  activeTeam,
  onViewPortfolio,
  onShowToast,
}) => {
  const [displayName, setDisplayName] = useState(userProfile?.displayName || currentUserName);
  const [phone, setPhone] = useState(userProfile?.phone || '');
  const [jobTitle, setJobTitle] = useState(userProfile?.jobTitle || '');
  const [bio, setBio] = useState(userProfile?.bio || '');
  const [skillsText, setSkillsText] = useState((userProfile?.skills || []).join(', '));
  const [notificationsEnabled, setNotificationsEnabled] = useState(
    userProfile?.notificationsEnabled ?? true
  );
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setDisplayName(userProfile?.displayName || currentUserName);
    setPhone(userProfile?.phone || '');
    setJobTitle(userProfile?.jobTitle || '');
    setBio(userProfile?.bio || '');
    setSkillsText((userProfile?.skills || []).join(', '));
    setNotificationsEnabled(userProfile?.notificationsEnabled ?? true);
  }, [userProfile, currentUserName]);

  const [uploadingPhoto, setUploadingPhoto] = useState(false);
  const [uploadProgress, setUploadProgress] = useState(0);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingPhoto(true);
    setUploadProgress(0);
    try {
      await uploadUserProfilePhoto(uid, file, (pct) => setUploadProgress(pct));
      onShowToast('Profile photo updated successfully!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to upload photo.', 'error');
    } finally {
      setUploadingPhoto(false);
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await updateUserProfile({
        uid,
        displayName,
        phone,
        jobTitle,
        bio,
        skills: skillsText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        notificationsEnabled,
        activeTeamId: activeTeam?.id,
      });
      onShowToast('Profile settings saved!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to update profile.', 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6 max-w-3xl">
      <input
        type="file"
        ref={fileInputRef}
        onChange={handleFileChange}
        accept="image/jpeg,image/png,image/webp"
        className="hidden"
      />
      {/* Note: Workspace entry intentionally lives in the sidebar drawer, matching Android! */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-5 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-[#EBE7E5] pb-4">
          <div className="flex items-center gap-3.5">
            <div className="relative group">
              <MemberAvatarBadge name={currentUserName} photoUrl={currentUserPhoto} size="lg" />
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                disabled={uploadingPhoto}
                className="absolute -bottom-1 -right-1 rounded-full bg-[#3478E8] text-white p-1.5 shadow-md hover:bg-[#2563EB] transition-colors"
                title="Change Profile Photo"
              >
                <Camera className="h-3.5 w-3.5" />
              </button>
            </div>
            <div>
              <h2 className="text-lg font-extrabold text-[#171717]">{currentUserName}</h2>
              <p className="text-xs text-[#777777]">{currentUserEmail}</p>
              {uploadingPhoto && (
                <p className="text-xs font-bold text-[#3478E8] mt-0.5">Uploading photo... {uploadProgress}%</p>
              )}
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => onViewPortfolio(uid)}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#E6D9F5] text-[#5B21B6] px-4 py-2 text-xs font-bold"
            >
              <Briefcase className="h-3.5 w-3.5" /> My Portfolio
            </button>
            <button
              type="button"
              onClick={() => signOutUser()}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-bold"
            >
              <LogOut className="h-3.5 w-3.5" /> Sign Out
            </button>
          </div>
        </div>

        <form onSubmit={handleSave} className="space-y-4">
          <div className="flex items-center gap-2 text-sm font-bold text-[#171717]">
            <Settings className="h-4 w-4 text-[#3478E8]" /> Account &amp; Profile Preferences
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Display Name</label>
              <input
                type="text"
                required
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Job Title</label>
              <input
                type="text"
                value={jobTitle}
                onChange={(e) => setJobTitle(e.target.value)}
                placeholder="Product Engineer"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Phone (opt)</label>
              <input
                type="text"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="+91 98765 43210"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Skills (comma separated)
              </label>
              <input
                type="text"
                value={skillsText}
                onChange={(e) => setSkillsText(e.target.value)}
                placeholder="Kotlin, React, Firestore"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Bio</label>
            <textarea
              rows={3}
              value={bio}
              onChange={(e) => setBio(e.target.value)}
              placeholder="Short introduction for teammates..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
            />
          </div>

          <label className="flex items-center gap-2 text-xs font-semibold text-[#171717]">
            <input
              type="checkbox"
              checked={notificationsEnabled}
              onChange={(e) => setNotificationsEnabled(e.target.checked)}
              className="h-4 w-4 accent-[#3478E8]"
            />
            Enable workspace alerts &amp; notifications
          </label>

          <div className="flex items-center justify-between pt-2 border-t border-[#EBE7E5]">
            <a
              href={DEFAULT_APP_DOWNLOAD_URL}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#3478E8] hover:underline"
            >
              <Smartphone className="h-4 w-4" /> ISSAC TEAM TASK MANAGEMENT Android Releases
            </a>
            <button
              type="submit"
              disabled={saving}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-5 py-2.5 text-xs sm:text-sm font-semibold disabled:opacity-50"
            >
              <Save className="h-4 w-4 text-[#C8DE75]" />
              {saving ? 'Saving...' : 'Save Preferences'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

interface MemberPortfolioPageProps {
  team: Team;
  member: TeamMember;
  viewerUid: string;
  isPrivileged: boolean;
  tasks: TaskItem[];
  dailyUpdates: DailyUpdate[];
  pointTransactions: PointTransaction[];
  onBack: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const MemberPortfolioPage: React.FC<MemberPortfolioPageProps> = ({
  team,
  member,
  viewerUid,
  isPrivileged,
  tasks,
  dailyUpdates,
  pointTransactions,
  onBack,
  onShowToast,
}) => {
  const canEdit = viewerUid === member.uid || isPrivileged;
  const [editing, setEditing] = useState(false);
  const [displayName, setDisplayName] = useState(member.displayName);
  const [jobTitle, setJobTitle] = useState(member.jobTitle || '');
  const [bio, setBio] = useState(member.bio || '');
  const [skillsText, setSkillsText] = useState(member.skills.join(', '));
  const [achievementsText, setAchievementsText] = useState(member.achievements.join('\n'));
  const [workSamplesText, setWorkSamplesText] = useState(member.workSamples.join('\n'));
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setDisplayName(member.displayName);
    setJobTitle(member.jobTitle || '');
    setBio(member.bio || '');
    setSkillsText(member.skills.join(', '));
    setAchievementsText(member.achievements.join('\n'));
    setWorkSamplesText(member.workSamples.join('\n'));
  }, [member]);

  const memberTasks = tasks.filter((t) => !t.archived && t.assigneeUids.includes(member.uid));
  const approvedCount = memberTasks.filter((t) => t.status === 'APPROVED').length;
  const memberUpdates = dailyUpdates.filter((u) => u.memberUid === member.uid);
  const memberPts = pointTransactions
    .filter((t) => t.memberUid === member.uid)
    .reduce((acc, t) => acc + t.finalPoints, 0);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await updateMemberPortfolio({
        teamId: team.id,
        memberUid: member.uid,
        displayName,
        jobTitle,
        bio,
        skills: skillsText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        achievements: achievementsText
          .split('\n')
          .map((s) => s.trim())
          .filter(Boolean),
        workSamples: workSamplesText
          .split('\n')
          .map((s) => s.trim())
          .filter(Boolean),
      });
      setEditing(false);
      onShowToast('Member portfolio updated!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to save portfolio.', 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5 max-w-4xl">
      <button
        type="button"
        onClick={onBack}
        className="inline-flex items-center gap-2 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] px-4 py-2 text-xs font-semibold"
      >
        <ArrowLeft className="h-4 w-4" /> Back
      </button>

      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-5 shadow-xs">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-center gap-4">
            <MemberAvatarBadge name={member.displayName} photoUrl={member.photoUrl} size="xl" />
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-xl font-extrabold text-[#171717]">{member.displayName}</h2>
                <RoleBadge role={effectiveMemberRole(member, team)} />
                <AccountStatusBadge status={member.accountStatus} />
              </div>
              <p className="text-xs text-[#777777] mt-0.5">{member.email}</p>
              {member.jobTitle && (
                <p className="text-sm font-semibold text-[#525252] mt-1">{member.jobTitle}</p>
              )}
            </div>
          </div>

          {canEdit && (
            <button
              type="button"
              onClick={() => setEditing((v) => !v)}
              className="rounded-2xl bg-[#171717] text-white px-4 py-2 text-xs font-semibold"
            >
              {editing ? 'Cancel Editing' : 'Edit Portfolio'}
            </button>
          )}
        </div>

        {/* Metrics Strip */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <div className="rounded-2xl bg-[#ECF7D4] p-3.5">
            <p className="text-[11px] font-bold text-[#3F6212]">Points Earned</p>
            <p className="text-lg font-extrabold text-[#171717]">
              {formatPoints(Math.max(member.totalFinalizedPoints, memberPts))}
            </p>
          </div>
          <div className="rounded-2xl bg-[#E8F1FD] p-3.5">
            <p className="text-[11px] font-bold text-[#1D4ED8]">Assigned Tasks</p>
            <p className="text-lg font-extrabold text-[#171717]">{memberTasks.length}</p>
          </div>
          <div className="rounded-2xl bg-[#E6D9F5] p-3.5">
            <p className="text-[11px] font-bold text-[#5B21B6]">Approved</p>
            <p className="text-lg font-extrabold text-[#171717]">{approvedCount}</p>
          </div>
          <div className="rounded-2xl bg-[#F3D9D2] p-3.5">
            <p className="text-[11px] font-bold text-[#9A3412]">Daily Standups</p>
            <p className="text-lg font-extrabold text-[#171717]">{memberUpdates.length}</p>
          </div>
        </div>

        {editing ? (
          <form onSubmit={handleSave} className="space-y-4 border-t border-[#EBE7E5] pt-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Display Name</label>
                <input
                  type="text"
                  required
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Job Title</label>
                <input
                  type="text"
                  value={jobTitle}
                  onChange={(e) => setJobTitle(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
              </div>
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Bio</label>
              <textarea
                rows={3}
                value={bio}
                onChange={(e) => setBio(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Skills (comma separated)
              </label>
              <input
                type="text"
                value={skillsText}
                onChange={(e) => setSkillsText(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
              />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">
                  Achievements (one per line)
                </label>
                <textarea
                  rows={3}
                  value={achievementsText}
                  onChange={(e) => setAchievementsText(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">
                  Work Samples / Links (one per line)
                </label>
                <textarea
                  rows={3}
                  value={workSamplesText}
                  onChange={(e) => setWorkSamplesText(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
              </div>
            </div>
            <div className="flex justify-end">
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] text-white px-5 py-2.5 text-xs font-bold"
              >
                <Save className="h-3.5 w-3.5 text-[#C8DE75]" /> {saving ? 'Saving...' : 'Save Portfolio'}
              </button>
            </div>
          </form>
        ) : (
          <div className="space-y-4 border-t border-[#EBE7E5] pt-4">
            {member.bio && (
              <div>
                <h3 className="text-xs font-bold uppercase tracking-wider text-[#777777] mb-1">
                  About
                </h3>
                <p className="text-sm text-[#171717] whitespace-pre-wrap">{member.bio}</p>
              </div>
            )}

            <div>
              <h3 className="text-xs font-bold uppercase tracking-wider text-[#777777] mb-2 flex items-center gap-1.5">
                <Sparkles className="h-3.5 w-3.5 text-[#3478E8]" /> Skills
              </h3>
              {member.skills.length === 0 ? (
                <p className="text-xs text-[#777777]">No skills added yet.</p>
              ) : (
                <div className="flex flex-wrap gap-1.5">
                  {member.skills.map((s) => (
                    <span
                      key={s}
                      className="rounded-full bg-[#F7F4F3] border border-[#EBE7E5] px-3 py-1 text-xs font-semibold text-[#171717]"
                    >
                      {s}
                    </span>
                  ))}
                </div>
              )}
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <h3 className="text-xs font-bold uppercase tracking-wider text-[#777777] mb-2 flex items-center gap-1.5">
                  <Award className="h-3.5 w-3.5 text-[#D97706]" /> Achievements
                </h3>
                {member.achievements.length === 0 ? (
                  <p className="text-xs text-[#777777]">None listed yet.</p>
                ) : (
                  <ul className="space-y-1.5 text-xs text-[#171717]">
                    {member.achievements.map((a, idx) => (
                      <li key={idx} className="rounded-xl bg-[#F7F4F3] px-3 py-2">
                        {a}
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              <div>
                <h3 className="text-xs font-bold uppercase tracking-wider text-[#777777] mb-2 flex items-center gap-1.5">
                  <UserIcon className="h-3.5 w-3.5 text-[#5B21B6]" /> Work Samples
                </h3>
                {member.workSamples.length === 0 ? (
                  <p className="text-xs text-[#777777]">None listed yet.</p>
                ) : (
                  <ul className="space-y-1.5 text-xs text-[#3478E8]">
                    {member.workSamples.map((w, idx) => (
                      <li key={idx} className="rounded-xl bg-[#F7F4F3] px-3 py-2 break-all">
                        {w}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
