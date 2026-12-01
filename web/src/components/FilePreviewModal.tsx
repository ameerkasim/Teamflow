import React, { useState } from 'react';
import { X, Download, ZoomIn, ZoomOut, RotateCcw, FileText, Image as ImageIcon, AlertCircle, Loader2 } from 'lucide-react';
import { type TaskAttachment } from '../types/models';
import { PdfPreviewModal } from './PdfPreviewModal';

interface FilePreviewModalProps {
  open: boolean;
  attachment: TaskAttachment | null;
  onClose: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const FilePreviewModal: React.FC<FilePreviewModalProps> = ({
  open,
  attachment,
  onClose,
  onShowToast,
}) => {
  const [scale, setScale] = useState(1);
  const [downloading, setDownloading] = useState(false);

  if (!open || !attachment) return null;

  const mime = (attachment.mimeType || '').toLowerCase();
  const name = attachment.fileName || 'attachment';
  const url = attachment.downloadUrl || (attachment.previewBase64 ? `data:${attachment.mimeType};base64,${attachment.previewBase64}` : '');
  const isPdf = mime.includes('pdf') || name.toLowerCase().endsWith('.pdf');
  const isImage = mime.startsWith('image/') || /\.(jpg|jpeg|png|webp|gif)$/i.test(name);

  // If PDF, delegate to PdfPreviewModal
  if (isPdf && attachment.downloadUrl) {
    return (
      <PdfPreviewModal
        open={open}
        title={name}
        downloadUrl={attachment.downloadUrl}
        sizeBytes={attachment.sizeBytes}
        onClose={onClose}
        onShowToast={onShowToast}
      />
    );
  }

  const handleDownload = async () => {
    if (!url) {
      onShowToast('Download URL is not available.', 'error');
      return;
    }
    setDownloading(true);
    try {
      const res = await fetch(url);
      const blob = await res.blob();
      const blobUrl = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = name;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(blobUrl);
      onShowToast('File downloaded successfully!', 'success');
    } catch {
      onShowToast('Failed to download file.', 'error');
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-xs p-3 sm:p-6">
      <div className="w-full max-w-4xl h-[85vh] flex flex-col rounded-3xl bg-white border border-[#EBE7E5] shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#EBE7E5] flex items-center justify-between bg-[#F7F4F3] shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <span className="h-10 w-10 rounded-2xl bg-[#3478E8] text-white flex items-center justify-center shrink-0">
              {isImage ? <ImageIcon className="h-5 w-5" /> : <FileText className="h-5 w-5" />}
            </span>
            <div className="min-w-0">
              <h3 className="text-base font-bold text-[#171717] truncate">{name}</h3>
              <p className="text-xs text-[#777777]">
                {attachment.sizeBytes ? `${(attachment.sizeBytes / 1024).toFixed(1)} KB • ` : ''}
                {attachment.uploaderName ? `Uploaded by ${attachment.uploaderName}` : 'Attachment'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={downloading || !url}
              onClick={handleDownload}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2 text-xs font-semibold shadow-xs disabled:opacity-50"
            >
              {downloading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4 text-[#C8DE75]" />}
              Download
            </button>
            <button
              type="button"
              onClick={onClose}
              className="h-9 w-9 rounded-full hover:bg-[#EBE7E5] flex items-center justify-center text-[#525252]"
              aria-label="Close preview"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        {/* Toolbar for Image Zoom */}
        {isImage && url && (
          <div className="px-6 py-2 bg-[#FAF8F7] border-b border-[#EBE7E5] flex items-center justify-end gap-2 text-xs shrink-0">
            <button
              type="button"
              onClick={() => setScale((s) => Math.max(0.5, s - 0.25))}
              className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3]"
              title="Zoom Out"
            >
              <ZoomOut className="h-4 w-4" />
            </button>
            <span className="font-mono font-semibold text-[#525252]">{Math.round(scale * 100)}%</span>
            <button
              type="button"
              onClick={() => setScale((s) => Math.min(3, s + 0.25))}
              className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3]"
              title="Zoom In"
            >
              <ZoomIn className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => setScale(1)}
              className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3]"
              title="Reset Zoom"
            >
              <RotateCcw className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Body content */}
        <div className="flex-1 bg-[#171717]/5 overflow-auto flex items-center justify-center p-6 relative">
          {isImage && url ? (
            <div className="overflow-auto max-h-full max-w-full flex items-center justify-center">
              <img
                src={url}
                alt={name}
                style={{ transform: `scale(${scale})`, transition: 'transform 0.2s ease' }}
                className="max-h-[65vh] object-contain rounded-xl shadow-lg bg-white"
              />
            </div>
          ) : (
            <div className="max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-8 text-center space-y-4 shadow-sm">
              <div className="h-14 w-14 rounded-2xl bg-[#FEF3C7] text-[#D97706] flex items-center justify-center mx-auto">
                <AlertCircle className="h-7 w-7" />
              </div>
              <div>
                <h4 className="text-base font-bold text-[#171717]">Preview Not Available</h4>
                <p className="text-xs text-[#777777] mt-1">
                  Direct inline preview is not supported for this file format ({name}). You can download it securely to inspect it locally.
                </p>
              </div>
              <button
                type="button"
                onClick={handleDownload}
                className="inline-flex items-center gap-2 rounded-2xl bg-[#3478E8] text-white px-5 py-2.5 text-xs font-bold hover:bg-[#2563EB]"
              >
                <Download className="h-4 w-4" /> Download File Now
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
