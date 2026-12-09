import jsQR from 'jsqr';
import { extractTokenFromInput } from './inviteTokens';

const ACCEPTED_IMAGE_MIME_TYPES = new Set([
  'image/jpeg',
  'image/jpg',
  'image/png',
  'image/webp',
]);

const ACCEPTED_EXTENSIONS = new Set(['jpg', 'jpeg', 'png', 'webp']);

const ACCEPTED_WEB_HOSTS = new Set([
  'teamflow.app',
  'gen-lang-client-0654512471.web.app',
  'gen-lang-client-0654512471.firebaseapp.com',
]);

export function validateQrImageFile(file: { name: string; type?: string; size: number }): void {
  const ext = (file.name.split('.').pop() || '').toLowerCase().trim();
  const mime = (file.type || '').toLowerCase().trim();

  if (file.size <= 0) {
    throw new Error('Selected QR code image is empty.');
  }
  if (file.size > 15 * 1024 * 1024) {
    throw new Error('Selected QR image exceeds 15 MB limit.');
  }
  const hasSupportedMime = mime.length > 0 && ACCEPTED_IMAGE_MIME_TYPES.has(mime);
  const hasSupportedExt = ext.length > 0 && ACCEPTED_EXTENSIONS.has(ext);
  if (!hasSupportedMime && !hasSupportedExt) {
    throw new Error('Unsupported image format. Please upload a JPG, JPEG, PNG, or WEBP QR code image.');
  }
}

export function isAcceptedTeamFlowQrText(rawText: string): boolean {
  const trimmed = rawText.trim();
  if (!trimmed) return false;
  if (trimmed.startsWith('teamflow://invite') || trimmed.startsWith('intent://invite')) {
    return extractTokenFromInput(trimmed) !== null;
  }
  try {
    const parsed = new URL(trimmed);
    const isHttp = parsed.protocol === 'https:' || parsed.protocol === 'http:';
    const hostAllowed =
      ACCEPTED_WEB_HOSTS.has(parsed.hostname.toLowerCase()) ||
      (typeof window !== 'undefined' &&
        window.location?.hostname &&
        parsed.hostname.toLowerCase() === window.location.hostname.toLowerCase());
    if (isHttp && hostAllowed && parsed.pathname.toLowerCase().startsWith('/invite')) {
      return extractTokenFromInput(trimmed) !== null;
    }
    return false;
  } catch {
    return false;
  }
}

export function extractInviteTokenFromQrPayload(rawQrText: string): string | null {
  if (!isAcceptedTeamFlowQrText(rawQrText)) return null;
  return extractTokenFromInput(rawQrText);
}

/**
 * Composites RGBA pixels onto an opaque white background and attempts jsQR decoding
 * with optional white quiet-zone padding so transparent PNG/WEBP QRs decode cleanly.
 */
export function flattenAndDecodeRgbaQr(
  rgba: Uint8ClampedArray,
  width: number,
  height: number,
  quietZonePx = 24
): string | null {
  if (width <= 0 || height <= 0 || rgba.length < width * height * 4) return null;

  const paddedW = width + quietZonePx * 2;
  const paddedH = height + quietZonePx * 2;
  const flattened = new Uint8ClampedArray(paddedW * paddedH * 4);
  flattened.fill(255); // opaque white quiet zone & background

  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const srcIdx = (y * width + x) * 4;
      const dstIdx = ((y + quietZonePx) * paddedW + (x + quietZonePx)) * 4;
      const alpha = rgba[srcIdx + 3] / 255;
      flattened[dstIdx] = Math.round(rgba[srcIdx] * alpha + 255 * (1 - alpha));
      flattened[dstIdx + 1] = Math.round(rgba[srcIdx + 1] * alpha + 255 * (1 - alpha));
      flattened[dstIdx + 2] = Math.round(rgba[srcIdx + 2] * alpha + 255 * (1 - alpha));
      flattened[dstIdx + 3] = 255;
    }
  }

  const decoded = jsQR(flattened, paddedW, paddedH, {
    inversionAttempts: 'attemptBoth',
  });
  if (decoded?.data?.trim()) {
    return decoded.data.trim();
  }

  // Fallback for dark-mode / inverted QRs lacking a matching dark outer margin:
  // invert RGB channels into dark-on-white so the white quiet zone stays contrasting.
  const invertedOnWhite = new Uint8ClampedArray(paddedW * paddedH * 4);
  invertedOnWhite.fill(255);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const srcIdx = (y * width + x) * 4;
      const dstIdx = ((y + quietZonePx) * paddedW + (x + quietZonePx)) * 4;
      const alpha = rgba[srcIdx + 3] / 255;
      const r = Math.round(rgba[srcIdx] * alpha);
      const g = Math.round(rgba[srcIdx + 1] * alpha);
      const b = Math.round(rgba[srcIdx + 2] * alpha);
      invertedOnWhite[dstIdx] = 255 - r;
      invertedOnWhite[dstIdx + 1] = 255 - g;
      invertedOnWhite[dstIdx + 2] = 255 - b;
      invertedOnWhite[dstIdx + 3] = 255;
    }
  }
  const decodedInverted = jsQR(invertedOnWhite, paddedW, paddedH, {
    inversionAttempts: 'dontInvert',
  });
  return decodedInverted?.data?.trim() || null;
}

export function decodeTeamFlowInviteFromRgba(
  rgba: Uint8ClampedArray,
  width: number,
  height: number
): string {
  const rawText = flattenAndDecodeRgbaQr(rgba, width, height);
  if (!rawText) {
    throw new Error(
      'No QR code was detected in the selected image. Try cropping closer to the QR code or uploading a clearer screenshot.'
    );
  }
  const token = extractInviteTokenFromQrPayload(rawText);
  if (!token) {
    throw new Error(
      'This QR code is not a valid ISSAC TEAM TASK MANAGEMENT workspace invitation link.'
    );
  }
  return token;
}

function loadFileToDrawable(file: File): Promise<{
  width: number;
  height: number;
  drawToContext: (
    ctx: CanvasRenderingContext2D,
    sx: number,
    sy: number,
    sw: number,
    sh: number,
    dx: number,
    dy: number,
    dw: number,
    dh: number
  ) => void;
  cleanup: () => void;
}> {
  if (typeof createImageBitmap === 'function') {
    return createImageBitmap(file).then((bitmap) => ({
      width: bitmap.width,
      height: bitmap.height,
      drawToContext: (ctx, sx, sy, sw, sh, dx, dy, dw, dh) =>
        ctx.drawImage(bitmap, sx, sy, sw, sh, dx, dy, dw, dh),
      cleanup: () => bitmap.close(),
    }));
  }

  return new Promise((resolve, reject) => {
    const objectUrl = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () =>
      resolve({
        width: img.naturalWidth || img.width,
        height: img.naturalHeight || img.height,
        drawToContext: (ctx, sx, sy, sw, sh, dx, dy, dw, dh) =>
          ctx.drawImage(img, sx, sy, sw, sh, dx, dy, dw, dh),
        cleanup: () => URL.revokeObjectURL(objectUrl),
      });
    img.onerror = () => {
      URL.revokeObjectURL(objectUrl);
      reject(new Error('Could not decode the selected image file.'));
    };
    img.src = objectUrl;
  });
}

export async function decodeTeamFlowInviteFromFile(file: File): Promise<string> {
  validateQrImageFile(file);

  const source = await loadFileToDrawable(file);
  try {
    const srcW = source.width;
    const srcH = source.height;
    if (srcW <= 0 || srcH <= 0) {
      throw new Error('Selected image is empty or unreadable.');
    }

    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    if (!ctx) {
      throw new Error('Browser canvas image decoding is unavailable.');
    }

    const cropSpecs: [number, number, number, number][] = [
      [0, 0, 1, 1],
      [0.1, 0.1, 0.8, 0.8],
      [0.2, 0.2, 0.6, 0.6],
      [0.05, 0.08, 0.9, 0.54],
      [0.05, 0.22, 0.9, 0.56],
      [0.05, 0.4, 0.9, 0.54],
    ];

    const MAX_DIM = 2200;
    const MIN_DIM = 360;
    const BORDER = 24;

    let detectedRaw: string | null = null;
    for (const [rx, ry, rw, rh] of cropSpecs) {
      const sx = Math.max(0, Math.round(srcW * rx));
      const sy = Math.max(0, Math.round(srcH * ry));
      const sw = Math.max(1, Math.min(srcW - sx, Math.round(srcW * rw)));
      const sh = Math.max(1, Math.min(srcH - sy, Math.round(srcH * rh)));
      if (sw < 32 || sh < 32) continue;

      const maxSide = Math.max(sw, sh);
      const minSide = Math.min(sw, sh);
      let scale = 1;
      if (maxSide > MAX_DIM) scale = MAX_DIM / maxSide;
      else if (minSide < MIN_DIM) scale = Math.min(4, MIN_DIM / minSide);

      const dw = Math.max(1, Math.round(sw * scale));
      const dh = Math.max(1, Math.round(sh * scale));

      canvas.width = dw + BORDER * 2;
      canvas.height = dh + BORDER * 2;
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.imageSmoothingEnabled = scale <= 1;
      source.drawToContext(ctx, sx, sy, sw, sh, BORDER, BORDER, dw, dh);

      const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height);
      const result = jsQR(imageData.data, canvas.width, canvas.height, {
        inversionAttempts: 'attemptBoth',
      });
      if (result?.data?.trim()) {
        detectedRaw = result.data.trim();
        break;
      }

      // Invert non-border crop region for dark-mode QRs without dark outer margin
      const data = imageData.data;
      for (let py = BORDER; py < BORDER + dh; py++) {
        for (let px = BORDER; px < BORDER + dw; px++) {
          const idx = (py * canvas.width + px) * 4;
          data[idx] = 255 - data[idx];
          data[idx + 1] = 255 - data[idx + 1];
          data[idx + 2] = 255 - data[idx + 2];
        }
      }
      const invertedResult = jsQR(data, canvas.width, canvas.height, {
        inversionAttempts: 'dontInvert',
      });
      if (invertedResult?.data?.trim()) {
        detectedRaw = invertedResult.data.trim();
        break;
      }
    }

    if (!detectedRaw) {
      throw new Error(
        'No QR code was detected in the selected image. Try cropping closer to the QR code or uploading a clearer screenshot.'
      );
    }

    const token = extractInviteTokenFromQrPayload(detectedRaw);
    if (!token) {
      throw new Error(
        'This QR code is not a valid ISSAC TEAM TASK MANAGEMENT workspace invitation link.'
      );
    }
    return token;
  } finally {
    source.cleanup();
  }
}
