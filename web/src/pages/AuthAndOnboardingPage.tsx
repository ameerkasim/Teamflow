import React, { useState } from 'react';
import {
  Building2,
  CheckCircle2,
  KeyRound,
  LogOut,
  Plus,
  ShieldCheck,
  Smartphone,
  Sparkles,
  Users,
} from 'lucide-react';
import { type User } from 'firebase/auth';
import { type Team } from '../types/models';
import { acceptTeamInvitation, signInWithGoogle, signOutUser } from '../services/teamService';
import { DEFAULT_APP_DOWNLOAD_URL } from '../utils/inviteTokens';

interface AuthAndOnboardingPageProps {
  authUser: User | null;
  currentUserName: string;
  currentEmail: string;
  pendingInviteTeams: Team[];
  onOpenCreateWorkspace: () => void;
  onOpenJoinByToken: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const AuthAndOnboardingPage: React.FC<AuthAndOnboardingPageProps> = ({
  authUser,
  currentUserName,
  currentEmail,
  pendingInviteTeams,
  onOpenCreateWorkspace,
  onOpenJoinByToken,
  onShowToast,
}) => {
  const [busy, setBusy] = useState(false);
  const [acceptingTeamId, setAcceptingTeamId] = useState<string | null>(null);

  const handleSignIn = async () => {
    setBusy(true);
    try {
      await signInWithGoogle();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Google Sign-In failed.';
      if (!msg.includes('Redirecting')) {
        onShowToast(msg, 'error');
      }
    } finally {
      setBusy(false);
    }
  };

  const handleAcceptInvite = async (team: Team) => {
    setAcceptingTeamId(team.id);
    try {
      await acceptTeamInvitation({
        team,
        userName: currentUserName,
        userEmail: currentEmail,
        photoUrl: authUser?.photoURL,
      });
      onShowToast(`Joined ${team.name}!`, 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to accept invitation.', 'error');
    } finally {
      setAcceptingTeamId(null);
    }
  };

  if (!authUser) {
    return (
      <div className="min-h-screen bg-[#F7F4F3] flex items-center justify-center p-4 sm:p-8">
        <div className="max-w-5xl w-full grid grid-cols-1 lg:grid-cols-12 rounded-3xl overflow-hidden bg-white border border-[#EBE7E5] shadow-xl">
          {/* Left Hero Column */}
          <div className="lg:col-span-6 relative bg-[#171717] text-white p-8 sm:p-10 flex flex-col justify-between min-h-[340px]">
            <img
              src="/assets/img_teamflow_hero.jpg"
              alt="ISSAC TEAM TASK MANAGEMENT Workspace"
              className="absolute inset-0 h-full w-full object-cover opacity-35"
            />
            <div className="relative z-10 flex items-center gap-3">
              <img
                src="/assets/issac-ttm-logo.png"
                alt="ISSAC TEAM TASK MANAGEMENT"
                className="h-11 w-11 shrink-0 rounded-2xl object-cover border border-white/20 shadow-md"
              />
              <div className="min-w-0">
                <h1 className="text-base sm:text-lg font-extrabold tracking-tight leading-snug">
                  ISSAC TEAM TASK MANAGEMENT
                </h1>
                <p className="text-xs text-zinc-300">Real-Time Team &amp; Task Workspace</p>
              </div>
            </div>

            <div className="relative z-10 space-y-4 my-8">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 backdrop-blur-md px-3 py-1 text-xs font-semibold text-[#C8DE75]">
                <Sparkles className="h-3.5 w-3.5" /> Synced Live with ISSAC TEAM TASK MANAGEMENT Android
              </span>
              <h2 className="text-2xl sm:text-3xl font-extrabold leading-tight">
                Manage tasks, reviews, standups, and points across laptop and mobile.
              </h2>
              <p className="text-sm text-zinc-300 leading-relaxed">
                Sign in with the same Google account you use on the ISSAC TEAM TASK MANAGEMENT
                Android app. All workspaces, tasks, approvals, points, and reports update in real
                time.
              </p>
            </div>

            <div className="relative z-10 grid grid-cols-3 gap-2 text-xs text-zinc-200">
              <div className="rounded-2xl bg-white/10 backdrop-blur-md p-3">
                <ShieldCheck className="h-4 w-4 text-[#C8DE75] mb-1" />
                <p className="font-bold">Same Account</p>
                <p className="text-[11px] text-zinc-300">Firebase Google Auth</p>
              </div>
              <div className="rounded-2xl bg-white/10 backdrop-blur-md p-3">
                <Users className="h-4 w-4 text-[#8AB4F8] mb-1" />
                <p className="font-bold">Role Access</p>
                <p className="text-[11px] text-zinc-300">Owner, Admin, Member</p>
              </div>
              <div className="rounded-2xl bg-white/10 backdrop-blur-md p-3">
                <Building2 className="h-4 w-4 text-[#F1DCE8] mb-1" />
                <p className="font-bold">Shared DB</p>
                <p className="text-[11px] text-zinc-300">Live Firestore sync</p>
              </div>
            </div>
          </div>

          {/* Right Sign-In Column */}
          <div className="lg:col-span-6 p-8 sm:p-12 flex flex-col justify-center space-y-6">
            <div>
              <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
                ISSAC TEAM TASK MANAGEMENT Web Portal
              </p>
              <h3 className="text-2xl font-extrabold text-[#171717] mt-1">
                Sign in to your workspace
              </h3>
              <p className="text-sm text-[#777777] mt-1.5">
                Use your Google account to open your existing ISSAC TEAM TASK MANAGEMENT workspace
                or create a new one.
              </p>
            </div>

            <button
              type="button"
              disabled={busy}
              onClick={handleSignIn}
              className="w-full rounded-2xl bg-[#171717] hover:bg-black text-white py-3.5 px-5 font-semibold text-sm flex items-center justify-center gap-3 shadow-sm transition disabled:opacity-60"
            >
              <svg className="h-5 w-5" viewBox="0 0 24 24" aria-hidden="true">
                <path
                  fill="#EA4335"
                  d="M12 10.2v3.9h5.5c-.2 1.3-1.5 3.9-5.5 3.9-3.3 0-6-2.7-6-6s2.7-6 6-6c1.9 0 3.1.8 3.8 1.5l2.6-2.5C16.7 3.5 14.6 2.5 12 2.5 6.8 2.5 2.5 6.8 2.5 12s4.3 9.5 9.5 9.5c5.5 0 9.1-3.9 9.1-9.3 0-.6-.1-1.1-.2-1.6H12z"
                />
                <path
                  fill="#34A853"
                  d="M3.6 7.5l3.2 2.3C7.7 7.6 9.7 6 12 6c1.9 0 3.1.8 3.8 1.5l2.6-2.5C16.7 3.5 14.6 2.5 12 2.5c-3.7 0-6.9 2.1-8.4 5z"
                />
                <path
                  fill="#FBBC05"
                  d="M12 21.5c2.6 0 4.8-.9 6.4-2.3l-3-2.5c-.8.6-1.9 1-3.4 1-2.6 0-4.8-1.7-5.6-4.1l-3.2 2.5c1.5 3.1 4.9 5.4 8.8 5.4z"
                />
                <path
                  fill="#4285F4"
                  d="M21.1 12.2c0-.7-.1-1.4-.2-2H12v3.9h5.1c-.3 1.2-1 2.2-2 2.9l3 2.5c1.8-1.7 3-4.2 3-7.3z"
                />
              </svg>
              {busy ? 'Signing in...' : 'Continue with Google'}
            </button>

            <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-4 space-y-2.5">
              <p className="text-xs font-bold text-[#171717]">Have an invite link?</p>
              <p className="text-xs text-[#777777]">
                Paste your invitation link or token directly, or open a{' '}
                <code className="text-[11px] bg-white px-1.5 py-0.5 rounded">/invite?token=...</code>{' '}
                link after signing in.
              </p>
              <button
                type="button"
                onClick={onOpenJoinByToken}
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#3478E8] hover:underline"
              >
                <KeyRound className="h-3.5 w-3.5" /> Paste Invite Link / Token
              </button>
            </div>

            <div className="pt-2 border-t border-[#EBE7E5] flex items-center justify-between text-xs text-[#777777]">
              <span>IST (UTC+05:30) Workspace Engine</span>
              <a
                href={DEFAULT_APP_DOWNLOAD_URL}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 font-semibold text-[#171717] hover:text-[#3478E8]"
              >
                <Smartphone className="h-3.5 w-3.5" /> Android APK
              </a>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // Signed in, waiting for or onboarding into a workspace
  return (
    <div className="min-h-screen bg-[#F7F4F3] p-4 sm:p-8 flex items-center justify-center">
      <div className="max-w-2xl w-full rounded-3xl bg-white border border-[#EBE7E5] p-6 sm:p-8 space-y-6 shadow-sm">
        <div className="flex items-center justify-between gap-4 border-b border-[#EBE7E5] pb-4">
          <div className="flex items-center gap-3">
            <img
              src="/assets/issac-ttm-logo.png"
              alt="ISSAC TEAM TASK MANAGEMENT"
              className="h-11 w-11 rounded-2xl object-cover border border-[#EBE7E5]"
            />
            <div>
              <h2 className="text-lg font-extrabold text-[#171717]">Welcome, {currentUserName}</h2>
              <p className="text-xs text-[#777777]">{currentEmail}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => signOutUser()}
            className="inline-flex items-center gap-1.5 rounded-2xl border border-[#EBE7E5] px-3.5 py-2 text-xs font-semibold text-[#525252] hover:text-[#DC2626]"
          >
            <LogOut className="h-3.5 w-3.5" /> Sign Out
          </button>
        </div>

        {pendingInviteTeams.length > 0 && (
          <div className="space-y-3">
            <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
              Pending Workspace Invitations ({pendingInviteTeams.length})
            </p>
            {pendingInviteTeams.map((team) => (
              <div
                key={team.id}
                className="rounded-2xl bg-[#E8F1FD] border border-blue-200 p-4 flex flex-wrap items-center justify-between gap-3"
              >
                <div>
                  <h3 className="text-sm font-bold text-[#171717]">{team.name}</h3>
                  <p className="text-xs text-[#525252]">
                    {team.description || `Invited by ${team.adminEmail}`}
                  </p>
                </div>
                <button
                  type="button"
                  disabled={acceptingTeamId === team.id}
                  onClick={() => handleAcceptInvite(team)}
                  className="inline-flex items-center gap-1.5 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-4 py-2 text-xs font-semibold disabled:opacity-50"
                >
                  <CheckCircle2 className="h-4 w-4" />
                  {acceptingTeamId === team.id ? 'Joining...' : 'Accept & Join'}
                </button>
              </div>
            ))}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <button
            type="button"
            onClick={onOpenCreateWorkspace}
            className="rounded-2xl bg-[#171717] hover:bg-black text-white p-5 text-left space-y-2 transition"
          >
            <div className="h-10 w-10 rounded-2xl bg-white/15 flex items-center justify-center">
              <Plus className="h-5 w-5 text-[#C8DE75]" />
            </div>
            <h3 className="text-base font-bold">Create New Workspace</h3>
            <p className="text-xs text-zinc-300">
              Start a workspace as Owner, invite teammates, and assign tracked tasks.
            </p>
          </button>

          <button
            type="button"
            onClick={onOpenJoinByToken}
            className="rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5]/80 border border-[#EBE7E5] p-5 text-left space-y-2 transition"
          >
            <div className="h-10 w-10 rounded-2xl bg-[#E6D9F5] flex items-center justify-center text-[#5B21B6]">
              <KeyRound className="h-5 w-5" />
            </div>
            <h3 className="text-base font-bold text-[#171717]">Join via Invite Link</h3>
            <p className="text-xs text-[#777777]">
              Paste a workspace invitation link or token to accept or request membership.
            </p>
          </button>
        </div>
      </div>
    </div>
  );
};
