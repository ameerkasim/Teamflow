import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  CheckCircle2,
  Clock,
  ExternalLink,
  RefreshCw,
  ShieldAlert,
  Smartphone,
  UserPlus,
  XCircle,
} from 'lucide-react';
import { type User } from 'firebase/auth';
import {
  acceptInvitationByToken,
  declineInvitationByToken,
  lookupInvitationByToken,
  signInWithGoogle,
  submitJoinRequest,
  subscribeUserJoinRequest,
  type ResolvedInvitePreview,
} from '../services/teamService';
import { buildDeepLinkUrl, maskEmail } from '../utils/inviteTokens';
import { formatMillisIst } from '../utils/istTime';
import { JoinRequestStatusBadge, RoleBadge } from '../components/Badges';
import { parseJoinRequestStatus, type WorkspaceJoinRequest } from '../types/models';

interface InvitationAcceptPageProps {
  rawToken: string;
  authUser: User | null;
  currentUserName: string;
  currentUserEmail: string;
  onJoinSuccess: (teamId: string) => void;
  onDismiss: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const InvitationAcceptPage: React.FC<InvitationAcceptPageProps> = ({
  rawToken,
  authUser,
  currentUserName,
  currentUserEmail,
  onJoinSuccess,
  onDismiss,
  onShowToast,
}) => {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [preview, setPreview] = useState<ResolvedInvitePreview | null>(null);
  const [liveJoinRequest, setLiveJoinRequest] = useState<WorkspaceJoinRequest | null>(null);
  const [busyAction, setBusyAction] = useState(false);

  const loadPreview = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await lookupInvitationByToken(
        rawToken,
        authUser?.uid || '',
        currentUserEmail
      );
      setPreview(res);
      setLiveJoinRequest(res.existingRequest);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Unable to load workspace invitation.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadPreview();
  }, [rawToken, authUser?.uid, currentUserEmail]);

  useEffect(() => {
    if (!authUser?.uid || !preview?.lookup.teamId) return;
    return subscribeUserJoinRequest(preview.lookup.teamId, authUser.uid, (req) => {
      if (req) setLiveJoinRequest(req);
    });
  }, [authUser?.uid, preview?.lookup.teamId]);

  const handleSignIn = async () => {
    setBusyAction(true);
    try {
      await signInWithGoogle();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Sign-in failed.';
      if (!msg.includes('Redirecting')) onShowToast(msg, 'error');
    } finally {
      setBusyAction(false);
    }
  };

  const handleTargetedAccept = async () => {
    setBusyAction(true);
    try {
      const teamId = await acceptInvitationByToken({
        rawToken,
        userName: currentUserName,
        userEmail: currentUserEmail,
        photoUrl: authUser?.photoURL,
      });
      onShowToast('Welcome to the workspace!', 'success');
      onJoinSuccess(teamId);
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to accept invitation.', 'error');
    } finally {
      setBusyAction(false);
    }
  };

  const handleTargetedDecline = async () => {
    setBusyAction(true);
    try {
      await declineInvitationByToken(rawToken, currentUserEmail);
      onShowToast('Invitation declined.', 'info');
      onDismiss();
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to decline invitation.', 'error');
    } finally {
      setBusyAction(false);
    }
  };

  const handleSubmitJoinRequest = async () => {
    if (!authUser || !preview) return;
    setBusyAction(true);
    try {
      await submitJoinRequest({
        tokenHash: preview.lookup.tokenHash,
        teamId: preview.lookup.teamId,
        teamName: preview.lookup.teamName,
        applicantUid: authUser.uid,
        applicantName: currentUserName,
        applicantEmail: currentUserEmail,
        applicantPhotoUrl: authUser.photoURL,
      });
      onShowToast('Join request submitted for Admin approval!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to submit join request.', 'error');
    } finally {
      setBusyAction(false);
    }
  };

  const deepLink = buildDeepLinkUrl(rawToken);
  const lookup = preview?.lookup;
  const reqStatus = liveJoinRequest ? parseJoinRequestStatus(liveJoinRequest.status) : null;

  return (
    <div className="min-h-screen bg-[#F7F4F3] flex items-center justify-center p-4 sm:p-8">
      <div className="max-w-lg w-full rounded-3xl bg-white border border-[#EBE7E5] p-6 sm:p-8 space-y-5 shadow-xl">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <img
              src="/assets/issac-ttm-logo.png"
              alt="ISSAC TEAM TASK MANAGEMENT"
              className="h-10 w-10 rounded-2xl object-cover border border-[#EBE7E5]"
            />
            <div>
              <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
                Workspace Invitation
              </p>
              <h1 className="text-lg font-extrabold text-[#171717]">
                {lookup?.teamName || 'ISSAC TEAM TASK MANAGEMENT Workspace'}
              </h1>
            </div>
          </div>
          <button
            type="button"
            onClick={onDismiss}
            className="inline-flex items-center gap-1 rounded-2xl border border-[#EBE7E5] px-3 py-1.5 text-xs font-semibold text-[#525252] hover:bg-[#F7F4F3]"
          >
            <ArrowLeft className="h-3.5 w-3.5" /> Back
          </button>
        </div>

        {loading && (
          <div className="rounded-2xl bg-[#F7F4F3] p-6 text-center text-sm text-[#777777]">
            Verifying invitation link...
          </div>
        )}

        {!loading && error && (
          <div className="rounded-2xl bg-[#FEE2E2] border border-red-200 p-4 space-y-3">
            <div className="flex items-start gap-2.5 text-[#B91C1C]">
              <ShieldAlert className="h-5 w-5 shrink-0 mt-0.5" />
              <div>
                <p className="text-sm font-bold">Verification Required / Notice</p>
                <p className="text-xs mt-1">{error}</p>
              </div>
            </div>
            {!authUser ? (
              <button
                type="button"
                disabled={busyAction}
                onClick={handleSignIn}
                className="w-full rounded-2xl bg-[#171717] text-white py-2.5 text-sm font-semibold"
              >
                {busyAction ? 'Signing in...' : 'Sign in with Google to Continue'}
              </button>
            ) : (
              <button
                type="button"
                onClick={loadPreview}
                className="inline-flex items-center gap-1.5 rounded-xl bg-white px-3 py-1.5 text-xs font-semibold text-[#171717]"
              >
                <RefreshCw className="h-3.5 w-3.5" /> Retry
              </button>
            )}
          </div>
        )}

        {!loading && preview && lookup && (
          <div className="space-y-4">
            <div className="rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5] p-4 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-semibold text-[#777777]">
                  Invited by {lookup.invitedByName || 'Workspace Admin'}
                </span>
                <RoleBadge role={lookup.role} />
              </div>
              {lookup.workspaceDescription && (
                <p className="text-xs text-[#525252]">{lookup.workspaceDescription}</p>
              )}
              <div className="text-[11px] text-[#777777] flex flex-wrap gap-x-4 gap-y-1 pt-1">
                <span>
                  Type: {lookup.isShareable ? 'Shareable Join Request Link' : 'Targeted Email Invite'}
                </span>
                {lookup.invitedEmail && <span>For: {maskEmail(lookup.invitedEmail)}</span>}
                {lookup.expiresAtMillis > 0 && (
                  <span>Expires: {formatMillisIst(lookup.expiresAtMillis)}</span>
                )}
              </div>
            </div>

            {!authUser ? (
              <button
                type="button"
                disabled={busyAction}
                onClick={handleSignIn}
                className="w-full rounded-2xl bg-[#171717] hover:bg-black text-white py-3 text-sm font-semibold"
              >
                {busyAction ? 'Signing in...' : 'Sign in with Google to Join'}
              </button>
            ) : preview.alreadyMember ? (
              <div className="rounded-2xl bg-[#ECF7D4] border border-[#C8DE75] p-4 space-y-3">
                <div className="flex items-center gap-2 text-[#3F6212] font-bold text-sm">
                  <CheckCircle2 className="h-5 w-5" />
                  You are already a member of {lookup.teamName}
                </div>
                <button
                  type="button"
                  onClick={() => onJoinSuccess(lookup.teamId)}
                  className="w-full rounded-2xl bg-[#171717] text-white py-2.5 text-sm font-semibold"
                >
                  Open Workspace
                </button>
              </div>
            ) : preview.isExpired || lookup.status !== 'PENDING' ? (
              <div className="rounded-2xl bg-[#FEE2E2] p-4 text-xs font-semibold text-[#B91C1C]">
                This invitation link is {preview.isExpired ? 'expired' : lookup.status.toLowerCase()}. Ask
                a workspace Admin for a fresh invitation link.
              </div>
            ) : lookup.isShareable ? (
              <div className="space-y-3">
                {liveJoinRequest && (
                  <div className="rounded-2xl border border-[#EBE7E5] bg-white p-4 space-y-2">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-[#171717]">Your Join Request Status</span>
                      <JoinRequestStatusBadge status={liveJoinRequest.status} />
                    </div>
                    {reqStatus === 'PENDING' && (
                      <p className="text-xs text-[#777777] flex items-center gap-1.5">
                        <Clock className="h-3.5 w-3.5 text-[#D97706]" />
                        Waiting for Owner/Admin approval. This page updates automatically when
                        reviewed.
                      </p>
                    )}
                    {reqStatus === 'REJECTED' && (
                      <p className="text-xs text-[#B91C1C]">
                        Note: {liveJoinRequest.adminReviewNote || 'Your request was declined. You may submit a new request.'}
                      </p>
                    )}
                    {reqStatus === 'ACCEPTED' && (
                      <button
                        type="button"
                        onClick={() => onJoinSuccess(lookup.teamId)}
                        className="w-full rounded-2xl bg-[#65A30D] text-white py-2.5 text-sm font-semibold"
                      >
                        Request Approved — Enter Workspace
                      </button>
                    )}
                  </div>
                )}

                {(!liveJoinRequest || reqStatus === 'REJECTED') && (
                  <button
                    type="button"
                    disabled={busyAction}
                    onClick={handleSubmitJoinRequest}
                    className="w-full rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white py-3 text-sm font-semibold flex items-center justify-center gap-2 disabled:opacity-50"
                  >
                    <UserPlus className="h-4 w-4" />
                    {busyAction
                      ? 'Submitting Request...'
                      : reqStatus === 'REJECTED'
                        ? 'Re-submit Request to Join'
                        : 'Request to Join Workspace'}
                  </button>
                )}
              </div>
            ) : !preview.emailMatches ? (
              <div className="rounded-2xl bg-[#FEF3C7] text-[#B45309] p-4 text-xs font-semibold">
                This invitation was sent specifically to {maskEmail(lookup.invitedEmail)}. You are
                signed in as {currentUserEmail}.
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={busyAction}
                  onClick={handleTargetedDecline}
                  className="rounded-2xl border border-[#EBE7E5] bg-white hover:bg-[#FEE2E2]/40 text-[#B91C1C] py-3 text-sm font-semibold flex items-center justify-center gap-1.5"
                >
                  <XCircle className="h-4 w-4" /> Decline
                </button>
                <button
                  type="button"
                  disabled={busyAction}
                  onClick={handleTargetedAccept}
                  className="rounded-2xl bg-[#171717] hover:bg-black text-white py-3 text-sm font-semibold flex items-center justify-center gap-1.5 disabled:opacity-50"
                >
                  <CheckCircle2 className="h-4 w-4 text-[#C8DE75]" /> Accept &amp; Join
                </button>
              </div>
            )}
          </div>
        )}

        <div className="border-t border-[#EBE7E5] pt-4 flex flex-wrap items-center justify-between gap-2 text-xs text-[#777777]">
          <span>Signed in: {currentUserEmail || 'Not signed in'}</span>
          <a
            href={deepLink}
            className="inline-flex items-center gap-1 font-semibold text-[#3478E8] hover:underline"
          >
            <Smartphone className="h-3.5 w-3.5" /> Open in Android App <ExternalLink className="h-3 w-3" />
          </a>
        </div>
      </div>
    </div>
  );
};
