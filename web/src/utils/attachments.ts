export const MAX_ATTACHMENT_SIZE_BYTES = 10_485_760; // 10 MB
export const MAX_PREVIEW_BASE64_CHARS = 400_000; // Fits safely under 450,000 Firestore rule limit
export const MAX_DESCRIPTION_IMAGES = 6;

export const ALLOWED_TASK_FILE_EXTENSIONS = [
  'png',
  'jpg',
  'jpeg',
  'webp',
  'gif',
  'pdf',
  'doc',
  'docx',
  'ppt',
  'pptx',
  'xls',
  'xlsx',
  'txt',
  'csv',
  'zip',
  'rtf',
] as const;

export const ACCEPT_ALL_SUPPORTED_FILES =
  '.png,.jpg,.jpeg,.webp,.gif,.pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.txt,.csv,.zip,.rtf,image/*,application/pdf';

const EXTENSION_TO_MIME: Record<string, string> = {
  png: 'image/png',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  webp: 'image/webp',
  gif: 'image/gif',
  pdf: 'application/pdf',
  doc: 'application/msword',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  ppt: 'application/vnd.ms-powerpoint',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  xls: 'application/vnd.ms-excel',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  txt: 'text/plain',
  csv: 'text/csv',
  zip: 'application/zip',
  rtf: 'application/rtf',
};

export interface ProcessedAttachment {
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  previewBase64?: string;
}

export function getFileExtension(fileName: string): string {
  const clean = fileName.trim().toLowerCase();
  const lastDot = clean.lastIndexOf('.');
  if (lastDot < 0 || lastDot === clean.length - 1) return '';
  return clean.slice(lastDot + 1);
}

export function inferMimeType(fileName: string, rawMimeType?: string | null): string {
  const trimmed = (rawMimeType || '').trim().toLowerCase();
  if (trimmed && trimmed !== 'application/octet-stream') {
    return trimmed;
  }
  const ext = getFileExtension(fileName);
  return EXTENSION_TO_MIME[ext] || 'application/octet-stream';
}

export function validateTaskOrWorkspaceFile(file: {
  name: string;
  size: number;
  type?: string | null;
}): { fileName: string; mimeType: string; extension: string } {
  const fileName = (file.name || '').trim();
  if (!fileName) {
    throw new Error('Selected file has no name.');
  }
  const extension = getFileExtension(fileName);
  const allowedSet = new Set<string>(ALLOWED_TASK_FILE_EXTENSIONS);
  const rawType = (file.type || '').trim().toLowerCase();
  const isKnownMime = Object.values(EXTENSION_TO_MIME).includes(rawType);
  if (!allowedSet.has(extension) && !isKnownMime) {
    throw new Error(
      `Unsupported file format "${extension || fileName}". Supported formats: PNG, JPG, WEBP, GIF, PDF, DOC, DOCX, PPT, PPTX, XLS, XLSX, TXT, CSV, ZIP, RTF.`
    );
  }
  if (!Number.isFinite(file.size) || file.size <= 0) {
    throw new Error(`"${fileName}" appears to be empty.`);
  }
  if (file.size > MAX_ATTACHMENT_SIZE_BYTES) {
    throw new Error(`"${fileName}" exceeds the 10 MB limit (${formatBytes(file.size)}).`);
  }
  const mimeType = inferMimeType(fileName, file.type);
  return {
    fileName: fileName.slice(0, 200),
    mimeType: mimeType.slice(0, 120),
    extension,
  };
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
  const { fileName, mimeType } = validateTaskOrWorkspaceFile(file);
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
    fileName,
    mimeType,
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
    throw new Error('Only image files can be compressed for photo previews.');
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

export function triggerBlobDownload(filename: string, blob: Blob): void {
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

export async function processTaskFileAttachment(file: File): Promise<ProcessedAttachment> {
  return processAttachmentFile(file);
}
