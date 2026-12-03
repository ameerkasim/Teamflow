import { createHash } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import QRCode from 'qrcode';
import {
  buildDeepLinkUrl,
  buildQrInvitePayload,
  buildWebLinkUrl,
  extractTokenFromInput,
  generateRawToken,
  hashToken,
} from '../utils/inviteTokens';

describe('Web <-> Android QR Invite Compatibility', () => {
  it('converts Web hosting URLs, Android web URLs, intent links, and raw tokens into Android-compatible teamflow:// QR payloads', () => {
    const webToken = generateRawToken();
    expect(webToken).toMatch(/^[A-Za-z0-9\-_]{32}$/);

    const webUrl = `https://gen-lang-client-0654512471.web.app/invite?token=${webToken}`;
    const androidWebUrl = `https://teamflow.app/invite?token=${webToken}&dl=https%3A%2F%2Fgithub.com%2Fameerkasim%2FTeamflow`;
    const intentUrl = `intent://invite?token=${webToken}#Intent;scheme=teamflow;package=com.aistudio.teamflow.kxmpzq;end`;
    const deepLink = buildDeepLinkUrl(webToken);

    expect(deepLink).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload(webUrl)).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload(androidWebUrl)).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload(intentUrl)).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload(deepLink)).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload(webToken)).toBe(`teamflow://invite?token=${webToken}`);
    expect(buildQrInvitePayload('')).toBeNull();
    expect(buildQrInvitePayload('short')).toBeNull();
    expect(buildQrInvitePayload('hello world!')).toBeNull();
    expect(buildQrInvitePayload('https://example.com/invite')).toBeNull();
  });

  it('handles Android 64-char hex tokens and preserves Web browser sharing URLs separately', () => {
    const androidHexToken = '0123456789abcdef'.repeat(4);
    const androidStoredLink = `https://teamflow.app/invite?token=${androidHexToken}`;

    expect(extractTokenFromInput(androidStoredLink)).toBe(androidHexToken);
    expect(buildQrInvitePayload(androidStoredLink)).toBe(
      `teamflow://invite?token=${androidHexToken}`
    );
    expect(
      buildWebLinkUrl(androidHexToken, 'https://gen-lang-client-0654512471.web.app')
    ).toBe(`https://gen-lang-client-0654512471.web.app/invite?token=${androidHexToken}`);
  });

  it('produces valid QR data URL and identical SHA-256 tokenHash for Firestore lookup', async () => {
    const fixedToken = 'aB3_dEf9-XyZ1234567890_AbCdEfGhI';
    const payload = buildQrInvitePayload(
      `https://gen-lang-client-0654512471.web.app/invite?token=${fixedToken}`
    );
    expect(payload).toBe(`teamflow://invite?token=${fixedToken}`);

    const dataUrl = await QRCode.toDataURL(payload!, { width: 320, margin: 2 });
    expect(dataUrl.startsWith('data:image/png;base64,')).toBe(true);

    const expectedSha256 = createHash('sha256').update(fixedToken, 'utf8').digest('hex');
    const hash = await hashToken(fixedToken);
    expect(hash).toMatch(/^[0-9a-f]{64}$/);
    expect(hash).toBe(expectedSha256);
  });
});
