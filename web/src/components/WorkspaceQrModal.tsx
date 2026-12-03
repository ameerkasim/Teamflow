import React, { useEffect, useMemo, useState } from 'react';
import QRCode from 'qrcode';
import { Copy, Download, Link2, Share2, X, Check } from 'lucide-react';
import { formatMillisIst } from '../utils/istTime';
import {
  buildDeepLinkUrl,
  buildQrInvitePayload,
  buildWebLinkUrl,
  extractTokenFromInput,
} from '../utils/inviteTokens';

interface WorkspaceQrModalProps {
  open: boolean;
  workspaceName: string;
  webLink: string;
  deepLink?: string;
  expiresAtMillis?: number;
  subtitle?: string;
  onClose: () => void;
  onCopied?: (msg: string) => void;
}

export const WorkspaceQrModal: React.FC<WorkspaceQrModalProps> = ({
  open,
  workspaceName,
  webLink,
  deepLink,
  expiresAtMillis,
  subtitle,
  onClose,
  onCopied,
}) => {
  const [qrDataUrl, setQrDataUrl] = useState<string>('');
  const [copiedWeb, setCopiedWeb] = useState(false);

  const extractedToken = useMemo(
    () => extractTokenFromInput(deepLink) || extractTokenFromInput(webLink),
    [deepLink, webLink]
  );

  const qrPayload = useMemo(
    () =>
      (extractedToken ? buildDeepLinkUrl(extractedToken) : null) ||
      buildQrInvitePayload(deepLink || webLink) ||
      deepLink ||
      webLink,
    [extractedToken, deepLink, webLink]
  );

  const displayWebLink = useMemo(() => {
    if (webLink && /^https?:\/\//i.test(webLink)) return webLink;
    return extractedToken ? buildWebLinkUrl(extractedToken) : webLink;
  }, [webLink, extractedToken]);

  const effectiveDeepLink = useMemo(
    () => deepLink || (extractedToken ? buildDeepLinkUrl(extractedToken) : undefined),
    [deepLink, extractedToken]
  );

  useEffect(() => {
    if (!open || !qrPayload) {
      setQrDataUrl('');
      return;
    }
    let cancelled = false;
    QRCode.toDataURL(qrPayload, {
      width: 320,
      margin: 2,
      errorCorrectionLevel: 'M',
      color: {
        dark: '#171717',
        light: '#FFFFFF',
      },
    })
      .then((url) => {
        if (!cancelled) setQrDataUrl(url);
      })
      .catch(() => {
        if (!cancelled) setQrDataUrl('');
      });
    return () => {
      cancelled = true;
    };
  }, [open, qrPayload]);

  if (!open) return null;

  const copyText = async (val: string, msg: string) => {
    try {
      await navigator.clipboard.writeText(val);
      setCopiedWeb(true);
      onCopied?.(msg);
      window.setTimeout(() => setCopiedWeb(false), 2000);
    } catch {
      onCopied?.('Could not access clipboard. Select and copy manually.');
    }
  };

  const downloadQr = () => {
    if (!qrDataUrl) return;
    const a = document.createElement('a');
    a.href = qrDataUrl;
    const slug = workspaceName.toLowerCase().replace(/[^a-z0-9]+/g, '_') || 'workspace';
    a.download = `issac_ttm_${slug}_invite_qr.png`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    onCopied?.('QR code PNG downloaded.');
  };

  const handleShare = async () => {
    if (navigator.share) {
      try {
        await navigator.share({
          title: `Join ${workspaceName} on ISSAC TEAM TASK MANAGEMENT`,
          text: `You're invited to join the "${workspaceName}" workspace on ISSAC TEAM TASK MANAGEMENT:`,
          url: displayWebLink,
        });
        return;
      } catch {
        // Fallback to copy
      }
    }
    await copyText(displayWebLink, 'Invitation link copied to share!');
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <div className="w-full max-w-md rounded-3xl bg-white shadow-xl border border-[#EBE7E5] p-6 space-y-5">
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
              Workspace Invite QR
            </p>
            <h3 className="text-lg font-bold text-[#171717] mt-0.5">{workspaceName}</h3>
            {subtitle && <p className="text-xs text-[#777777] mt-0.5">{subtitle}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] hover:bg-[#EBE7E5] flex items-center justify-center text-[#171717]"
            aria-label="Close QR dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex flex-col items-center justify-center rounded-2xl bg-[#F7F4F3] p-5 border border-[#EBE7E5]">
          {qrDataUrl ? (
            <img
              src={qrDataUrl}
              alt={`QR Code for ${workspaceName}`}
              className="w-56 h-56 rounded-2xl bg-white p-2 shadow-xs border border-[#EBE7E5]"
            />
          ) : (
            <div className="w-56 h-56 rounded-2xl bg-white flex items-center justify-center text-xs text-[#777777]">
              Generating QR...
            </div>
          )}
          <p className="text-[11px] text-[#777777] mt-3 text-center">
            Scan with Android camera or ISSAC TEAM TASK MANAGEMENT App •{' '}
            {expiresAtMillis && expiresAtMillis > 0
              ? `Expires ${formatMillisIst(expiresAtMillis)}`
              : 'Shareable workspace link'}
          </p>
        </div>

        <div className="space-y-2">
          <label className="text-xs font-semibold text-[#525252] flex items-center gap-1.5">
            <Link2 className="h-3.5 w-3.5 text-[#3478E8]" />
            Shareable Invitation Link (Android &amp; Web)
          </label>
          <div className="flex items-center gap-2">
            <input
              type="text"
              readOnly
              value={displayWebLink}
              className="flex-1 rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717] font-mono select-all"
            />
            <button
              type="button"
              onClick={() => copyText(displayWebLink, 'Invitation link copied!')}
              className="inline-flex items-center gap-1.5 rounded-xl bg-[#171717] text-white px-3.5 py-2 text-xs font-semibold hover:bg-black transition"
            >
              {copiedWeb ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copiedWeb ? 'Copied' : 'Copy'}
            </button>
          </div>
          {effectiveDeepLink && (
            <button
              type="button"
              onClick={() => copyText(effectiveDeepLink, 'Android app deep link copied!')}
              className="text-[11px] text-[#3478E8] hover:underline font-medium"
            >
              Copy Android deep link (teamflow://)
            </button>
          )}
        </div>

        <div className="grid grid-cols-2 gap-3 pt-1">
          <button
            type="button"
            onClick={downloadQr}
            disabled={!qrDataUrl}
            className="inline-flex items-center justify-center gap-2 rounded-2xl border border-[#EBE7E5] bg-white hover:bg-[#F7F4F3] px-4 py-2.5 text-sm font-semibold text-[#171717] disabled:opacity-50"
          >
            <Download className="h-4 w-4" />
            Download QR
          </button>
          <button
            type="button"
            onClick={handleShare}
            className="inline-flex items-center justify-center gap-2 rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] px-4 py-2.5 text-sm font-semibold text-white"
          >
            <Share2 className="h-4 w-4" />
            Share Link
          </button>
        </div>
      </div>
    </div>
  );
};
