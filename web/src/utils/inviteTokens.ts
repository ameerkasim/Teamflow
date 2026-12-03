export const DEFAULT_APP_DOWNLOAD_URL =
  'https://github.com/ameerkasim/Teamflow/releases/tag/v1.0';
export const DEFAULT_INVITE_EXPIRY_DAYS = 7;

export function computeExpiryMillis(days: number, nowMillis = Date.now()): number {
  const safeDays = Math.max(1, Math.min(365, Math.round(days || DEFAULT_INVITE_EXPIRY_DAYS)));
  return nowMillis + safeDays * 86_400_000;
}

export function generateRawToken(): string {
  const bytes = new Uint8Array(24);
  crypto.getRandomValues(bytes);
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export async function hashToken(rawToken: string): Promise<string> {
  const data = new TextEncoder().encode(rawToken.trim());
  const digest = await crypto.subtle.digest('SHA-256', data);
  const view = new Uint8Array(digest);
  let hex = '';
  for (let i = 0; i < view.length; i++) {
    hex += view[i].toString(16).padStart(2, '0');
  }
  return hex;
}

export function getWebBaseUrl(): string {
  if (typeof window !== 'undefined' && window.location?.origin) {
    return window.location.origin;
  }
  return 'https://gen-lang-client-0654512471.web.app';
}

export function buildDeepLinkUrl(rawToken: string): string {
  return `teamflow://invite?token=${encodeURIComponent(rawToken.trim())}`;
}

export function buildWebLinkUrl(
  rawToken: string,
  baseUrl = getWebBaseUrl(),
  downloadUrl = DEFAULT_APP_DOWNLOAD_URL
): string {
  const cleanBase = baseUrl.replace(/\/+$/, '');
  const trimmedDl = downloadUrl.trim();
  const base = `${cleanBase}/invite?token=${encodeURIComponent(rawToken.trim())}`;
  if (trimmedDl && trimmedDl !== DEFAULT_APP_DOWNLOAD_URL) {
    return `${base}&dl=${encodeURIComponent(trimmedDl)}`;
  }
  return base;
}

export function extractTokenFromInput(input?: string | null): string | null {
  const trimmed = (input || '').trim();
  if (!trimmed) return null;

  try {
    if (trimmed.includes('://')) {
      // Handle teamflow://invite?token=..., https://.../invite?token=..., and intent://invite?token=...#Intent...
      const normalized = trimmed.startsWith('teamflow://')
        ? trimmed.replace('teamflow://', 'https://teamflow.local/')
        : trimmed.startsWith('intent://')
          ? trimmed.replace('intent://', 'https://teamflow.local/')
          : trimmed;
      const parsed = new URL(normalized);
      const tokenParam = parsed.searchParams.get('token');
      if (tokenParam && tokenParam.trim()) return tokenParam.trim();
    }
  } catch {
    // Fallback regex
  }

  const tokenIdx = trimmed.indexOf('token=');
  if (tokenIdx >= 0) {
    const extracted = trimmed
      .slice(tokenIdx + 'token='.length)
      .split(/[&\s#]/)[0]
      .trim();
    if (extracted) {
      try {
        return decodeURIComponent(extracted);
      } catch {
        return extracted;
      }
    }
  }

  return /^[A-Za-z0-9\-_=]{16,128}$/.test(trimmed) ? trimmed : null;
}

/**
 * Generates an Android-compatible TeamFlow QR payload (`teamflow://invite?token=...`).
 * Both Android's QrCodeScannerHelper/InviteTokenHelper and Android camera deep-link intent filters
 * accept `teamflow://invite?token=...`, whereas custom Firebase Hosting `.web.app` URLs are rejected
 * by Android's InviteTokenHelper host allowlist.
 */
export function buildQrInvitePayload(input?: string | null): string | null {
  const token = extractTokenFromInput(input);
  if (!token) return null;
  return buildDeepLinkUrl(token);
}

export function maskEmail(email: string): string {
  const trimmed = email.trim();
  const atIdx = trimmed.indexOf('@');
  if (atIdx <= 1) return trimmed;
  const local = trimmed.slice(0, atIdx);
  const domain = trimmed.slice(atIdx + 1);
  const maskedLocal =
    local.length <= 2
      ? `${local[0]}*`
      : `${local[0]}${'*'.repeat(Math.max(1, Math.min(4, local.length - 2)))}${local[local.length - 1]}`;
  return `${maskedLocal}@${domain}`;
}
