import React, { useEffect, useState, useRef } from 'react';
import {
  ArrowLeft,
  Award,
  BellRing,
  Briefcase,
  Camera,
  CheckCircle2,
  Info,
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
import {
  enableWebPushNotifications,
  getWebPushDiagnostics,
  type WebPushDiagnostics,
} from '../services/pushNotificationService';
import { WEB_APP_VERSION } from '../firebase/config';
import { DEFAULT_APP_DOWNLOAD_URL } from '../utils/inviteTokens';
import {
  ACADEMIC_YEAR_OPTIONS,
  DEPARTMENT_OPTIONS,
  extractYearFromSkills,
  formatPoints,
  mergeYearIntoSkills,
} from '../utils/analyticsAndPoints';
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
  const [department, setDepartment] = useState(userProfile?.jobTitle || '');
  const [bio, setBio] = useState(userProfile?.bio || '');
  const [selectedYear, setSelectedYear] = useState(extractYearFromSkills(userProfile?.skills));
  const [notificationsEnabled, setNotificationsEnabled] = useState(
    userProfile?.notificationsEnabled ?? true
  );
  const [saving, setSaving] = useState(false);
  const [enablingPush, setEnablingPush] = useState(false);
  const [pushDiag, setPushDiag] = useState<WebPushDiagnostics>(() => getWebPushDiagnostics(uid));

  useEffect(() => {
    setDisplayName(userProfile?.displayName || currentUserName);
    setPhone(userProfile?.phone || '');
    setDepartment(userProfile?.jobTitle || '');
    setBio(userProfile?.bio || '');
    setSelectedYear(extractYearFromSkills(userProfile?.skills));
    setNotificationsEnabled(userProfile?.notificationsEnabled ?? true);
    setPushDiag(getWebPushDiagnostics(uid));
  }, [userProfile, currentUserName, uid]);

  const handleEnableBrowserPush = async () => {
    setEnablingPush(true);
    try {
      const result = await enableWebPushNotifications(uid);
      setPushDiag(getWebPushDiagnostics(uid));
      if (result.tokenRegistered) {
        setNotificationsEnabled(true);
        onShowToast('Browser notifications and Web FCM push token active!', 'success');
      } else if (result.permission === 'granted' && result.missingConfig) {
        setNotificationsEnabled(true);
        onShowToast(
          'Browser alerts enabled. Add VITE_FIREBASE_APP_ID & VITE_FIREBASE_VAPID_KEY for closed-tab Web FCM.',
          'info'
        );
      } else if (result.permission === 'granted' && result.rulesPendingDeploy) {
        setNotificationsEnabled(true);
        onShowToast(
          'Browser alerts enabled; live Firestore rules deployment needed to store WEB FCM tokens.',
          'info'
        );
      } else if (result.errorMessage) {
        onShowToast(result.errorMessage, 'error');
      }
    } finally {
      setEnablingPush(false);
    }
  };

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
        jobTitle: department,
        bio,
        skills: mergeYearIntoSkills(selectedYear, userProfile?.skills),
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

  const displayEmail = userProfile?.email || currentUserEmail;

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
          <div className="flex items-center gap-3.5 min-w-0">
            <div className="relative group shrink-0">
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
            <div className="min-w-0">
              <h2 className="text-lg font-extrabold text-[#171717] truncate">{currentUserName}</h2>
              <p className="text-xs text-[#777777] truncate">{displayEmail}</p>
              {(department || selectedYear) && (
                <p className="text-[11px] font-semibold text-[#5B21B6] mt-0.5 truncate">
                  {[department, selectedYear].filter(Boolean).join(' • ')}
                </p>
              )}
              {uploadingPhoto && (
                <p className="text-xs font-bold text-[#3478E8] mt-0.5">Uploading photo... {uploadProgress}%</p>
              )}
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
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
              <label className="block text-xs font-semibold text-[#525252] mb-1">Full Name</label>
              <input
                type="text"
                required
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Email Address</label>
              <input
                type="email"
                readOnly
                value={displayEmail}
                aria-label="Email Address"
                data-testid="settings-email-field"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3]/70 px-4 py-2.5 text-sm text-[#525252] cursor-default"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Department</label>
              <input
                type="text"
                list="issac-department-options"
                value={department}
                onChange={(e) => setDepartment(e.target.value)}
                placeholder="e.g. CSE, ECE, AI&DS"
                data-testid="settings-department-input"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
              />
              <datalist id="issac-department-options">
                {DEPARTMENT_OPTIONS.map((dept) => (
                  <option key={dept} value={dept} />
                ))}
              </datalist>
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Year</label>
              <select
                value={selectedYear}
                onChange={(e) => setSelectedYear(e.target.value)}
                aria-label="Year"
                data-testid="settings-year-select"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm text-[#171717]"
              >
                <option value="">Not specified</option>
                {ACADEMIC_YEAR_OPTIONS.map((yr) => (
                  <option key={yr} value={yr}>
                    {yr}
                  </option>
                ))}
                {selectedYear && !ACADEMIC_YEAR_OPTIONS.includes(selectedYear) && (
                  <option value={selectedYear}>{selectedYear}</option>
                )}
              </select>
            </div>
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

          <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-4 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs font-bold text-[#171717]">
                <BellRing className="h-4 w-4 text-[#3478E8]" />
                Browser &amp; Background Push Notifications
              </div>
              <span className="rounded-full bg-white border border-[#EBE7E5] px-2.5 py-0.5 text-[11px] font-bold text-[#525252]">
                Web v{WEB_APP_VERSION}
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-2 text-[11px] font-semibold">
              <span
                className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 ${
                  pushDiag.permission === 'granted'
                    ? 'bg-[#ECF7D4] text-[#3F6212]'
                    : pushDiag.permission === 'denied'
                      ? 'bg-[#FEE2E2] text-[#B91C1C]'
                      : 'bg-white border border-[#EBE7E5] text-[#525252]'
                }`}
              >
                {pushDiag.permission === 'granted' && <CheckCircle2 className="h-3 w-3" />}
                Browser Permission:{' '}
                {pushDiag.permission === 'granted'
                  ? 'Granted'
                  : pushDiag.permission === 'denied'
                    ? 'Blocked'
                    : pushDiag.permission === 'default'
                      ? 'Prompt Needed'
                      : 'Unsupported'}
              </span>

              <span
                className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 ${
                  pushDiag.tokenRegistered
                    ? 'bg-[#E8F1FD] text-[#1D4ED8]'
                    : 'bg-white border border-[#EBE7E5] text-[#525252]'
                }`}
              >
                FCM Web Push:{' '}
                {pushDiag.tokenRegistered
                  ? 'Registered on this browser'
                  : !pushDiag.hasAppId || !pushDiag.hasVapidKey
                    ? 'VAPID / Web App ID Missing in .env'
                    : pushDiag.syncError
                      ? 'Firestore Rules Update Pending'
                      : 'Not Registered Yet'}
              </span>
            </div>

            <p className="text-[11px] text-[#525252] flex items-start gap-1.5 leading-relaxed">
              <Info className="h-3.5 w-3.5 text-[#3478E8] shrink-0 mt-0.5" />
              <span>
                Open or backgrounded tabs receive live Firestore browser alerts immediately once granted.
                Closed-browser OS push requires Web App ID/VAPID config plus deployed Cloud Functions (Blaze plan).
              </span>
            </p>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => void handleEnableBrowserPush()}
                disabled={enablingPush || !pushDiag.browserSupported}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-4 py-2 text-xs font-bold disabled:opacity-50"
              >
                <BellRing className="h-3.5 w-3.5" />
                {enablingPush
                  ? 'Configuring...'
                  : pushDiag.tokenRegistered
                    ? 'Refresh Browser Push Token'
                    : 'Enable Push Alerts'}
              </button>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-[#EBE7E5]">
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
  const [department, setDepartment] = useState(member.jobTitle || '');
  const [bio, setBio] = useState(member.bio || '');
  const [selectedYear, setSelectedYear] = useState(extractYearFromSkills(member.skills));
  const [achievementsText, setAchievementsText] = useState(member.achievements.join('\n'));
  const [workSamplesText, setWorkSamplesText] = useState(member.workSamples.join('\n'));
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setDisplayName(member.displayName);
    setDepartment(member.jobTitle || '');
    setBio(member.bio || '');
    setSelectedYear(extractYearFromSkills(member.skills));
    setAchievementsText(member.achievements.join('\n'));
    setWorkSamplesText(member.workSamples.join('\n'));
  }, [member]);

  const memberYear = extractYearFromSkills(member.skills);
  const legacyOtherSkills = member.skills.filter(
    (s) => s.trim().length > 0 && s.trim().toLowerCase() !== memberYear.toLowerCase()
  );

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
        jobTitle: department,
        bio,
        skills: mergeYearIntoSkills(selectedYear, member.skills),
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
          <div className="flex items-center gap-4 min-w-0">
            <MemberAvatarBadge name={member.displayName} photoUrl={member.photoUrl} size="xl" />
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-xl font-extrabold text-[#171717]">{member.displayName}</h2>
                <RoleBadge role={effectiveMemberRole(member, team)} />
                <AccountStatusBadge status={member.accountStatus} />
              </div>
              <p className="text-xs text-[#777777] mt-0.5 truncate">{member.email}</p>
              {(member.jobTitle || memberYear) && (
                <p className="text-sm font-semibold text-[#525252] mt-1">
                  {[
                    member.jobTitle ? `Department: ${member.jobTitle}` : '',
                    memberYear ? `Year: ${memberYear}` : '',
                  ]
                    .filter(Boolean)
                    .join(' • ')}
                </p>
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
                <label className="block text-xs font-semibold text-[#525252] mb-1">Full Name</label>
                <input
                  type="text"
                  required
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Department</label>
                <input
                  type="text"
                  list="issac-portfolio-department-options"
                  value={department}
                  onChange={(e) => setDepartment(e.target.value)}
                  placeholder="e.g. CSE, ECE, AI&DS"
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm"
                />
                <datalist id="issac-portfolio-department-options">
                  {DEPARTMENT_OPTIONS.map((dept) => (
                    <option key={dept} value={dept} />
                  ))}
                </datalist>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Year</label>
                <select
                  value={selectedYear}
                  onChange={(e) => setSelectedYear(e.target.value)}
                  aria-label="Year"
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2 text-sm text-[#171717]"
                >
                  <option value="">Not specified</option>
                  {ACADEMIC_YEAR_OPTIONS.map((yr) => (
                    <option key={yr} value={yr}>
                      {yr}
                    </option>
                  ))}
                  {selectedYear && !ACADEMIC_YEAR_OPTIONS.includes(selectedYear) && (
                    <option value={selectedYear}>{selectedYear}</option>
                  )}
                </select>
              </div>
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Email Address</label>
                <input
                  type="email"
                  readOnly
                  value={member.email}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3]/70 px-3.5 py-2 text-sm text-[#525252]"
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
                <Sparkles className="h-3.5 w-3.5 text-[#3478E8]" /> Department &amp; Year
              </h3>
              <div className="flex flex-wrap gap-1.5">
                {member.jobTitle && (
                  <span className="rounded-full bg-[#E8F1FD] border border-blue-200 px-3 py-1 text-xs font-semibold text-[#1D4ED8]">
                    Department: {member.jobTitle}
                  </span>
                )}
                {memberYear && (
                  <span className="rounded-full bg-[#E6D9F5] border border-purple-200 px-3 py-1 text-xs font-semibold text-[#5B21B6]">
                    Year: {memberYear}
                  </span>
                )}
                {!member.jobTitle && !memberYear && legacyOtherSkills.length === 0 && (
                  <p className="text-xs text-[#777777]">Department &amp; Year not specified yet.</p>
                )}
                {legacyOtherSkills.map((s) => (
                  <span
                    key={s}
                    className="rounded-full bg-[#F7F4F3] border border-[#EBE7E5] px-3 py-1 text-xs font-semibold text-[#171717]"
                  >
                    {s}
                  </span>
                ))}
              </div>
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
