export const MAX_ATTACHMENT_SIZE_BYTES = 10_485_760; // 10 MB
export const MAX_PREVIEW_BASE64_CHARS = 400_000; // Fits safely under 450,000 Firestore rule limit
export const MAX_DESCRIPTION_IMAGES = 6;

export interface ProcessedAttachment {
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  previewBase64?: string;
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  return `${mb.toFixed(2)} MB`;
}

export async function processAttachmentFile(file: File): Promise<ProcessedAttachment> {
  if (file.size > MAX_ATTACHMENT_SIZE_BYTES) {
    throw new Error(`"${file.name}" exceeds the 10 MB limit (${formatBytes(file.size)}).`);
  }

  const mimeType = file.type || 'application/octet-stream';
  let previewBase64: string | undefined;

  if (mimeType.startsWith('image/')) {
    previewBase64 = await compressImageToBase64(file, 960, 0.72);
    if (previewBase64 && previewBase64.length > MAX_PREVIEW_BASE64_CHARS) {
      previewBase64 = await compressImageToBase64(file, 640, 0.55);
    }
    if (previewBase64 && previewBase64.length > MAX_PREVIEW_BASE64_CHARS) {
      previewBase64 = undefined;
    }
  }

  return {
    fileName: file.name.slice(0, 200),
    mimeType: mimeType.slice(0, 120),
    sizeBytes: file.size,
    ...(previewBase64 ? { previewBase64 } : {}),
  };
}

function compressImageToBase64(
  file: File,
  maxDim: number,
  quality: number
): Promise<string | undefined> {
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === 'string' ? reader.result : '';
      if (!dataUrl) {
        resolve(undefined);
        return;
      }
      const img = new Image();
      img.onload = () => {
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height, 1));
        const targetW = Math.max(1, Math.round(img.width * scale));
        const targetH = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = targetW;
        canvas.height = targetH;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          resolve(undefined);
          return;
        }
        ctx.drawImage(img, 0, 0, targetW, targetH);
        const compressed = canvas.toDataURL('image/jpeg', quality);
        const commaIdx = compressed.indexOf(',');
        resolve(commaIdx >= 0 ? compressed.slice(commaIdx + 1) : compressed);
      };
      img.onerror = () => resolve(undefined);
      img.src = dataUrl;
    };
    reader.onerror = () => resolve(undefined);
    reader.readAsDataURL(file);
  });
}

export async function compressImageFileForStorage(file: File): Promise<Blob> {
  if (!file.type.startsWith('image/')) {
    throw new Error('Only image files can be attached to task descriptions.');
  }
  if (file.size <= 1_500_000) {
    return file;
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === 'string' ? reader.result : '';
      const img = new Image();
      img.onload = () => {
        const maxDim = 1600;
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height, 1));
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(img.width * scale));
        canvas.height = Math.max(1, Math.round(img.height * scale));
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          resolve(file);
          return;
        }
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        canvas.toBlob(
          (blob) => {
            if (blob) resolve(blob);
            else resolve(file);
          },
          'image/jpeg',
          0.84
        );
      };
      img.onerror = () => reject(new Error('Could not decode selected image.'));
      img.src = dataUrl;
    };
    reader.onerror = () => reject(new Error('Could not read selected image file.'));
    reader.readAsDataURL(file);
  });
}

export function triggerTextDownload(filename: string, content: string, mime = 'text/csv;charset=utf-8'): void {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function validateProfilePhotoFile(file: File): void {
  const maxBytes = 5 * 1024 * 1024; // 5 MB
  if (file.size > maxBytes) {
    throw new Error(`Profile photo exceeds 5 MB limit (${formatBytes(file.size)}).`);
  }
  const mime = (file.type || '').toLowerCase();
  const allowed = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
  if (!allowed.includes(mime)) {
    throw new Error('Profile photo must be a JPG, JPEG, PNG, or WebP image.');
  }
}

export async function processTaskFileAttachment(file: File): Promise<{
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  previewBase64?: string;
}> {
  if (file.size > MAX_ATTACHMENT_SIZE_BYTES) {
    throw new Error(`"${file.name}" exceeds the 10 MB limit (${formatBytes(file.size)}).`);
  }
  const mimeType = file.type || 'application/octet-stream';
  let previewBase64: string | undefined;

  if (mimeType.startsWith('image/')) {
    previewBase64 = await compressImageToBase64(file, 960, 0.72);
    if (previewBase64 && previewBase64.length > MAX_PREVIEW_BASE64_CHARS) {
      previewBase64 = undefined;
    }
  }

  return {
    fileName: file.name.slice(0, 200),
    mimeType: mimeType.slice(0, 120),
    sizeBytes: file.size,
    ...(previewBase64 ? { previewBase64 } : {}),
  };
}

