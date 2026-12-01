import React, { useEffect, useRef, useState } from 'react';
import { X, Download, ChevronLeft, ChevronRight, ZoomIn, ZoomOut, FileText, Loader2, AlertCircle, Maximize2, Minimize2 } from 'lucide-react';
import * as pdfjsLib from 'pdfjs-dist';

pdfjsLib.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url
).toString();

interface PdfPreviewModalProps {
  open: boolean;
  title: string;
  downloadUrl: string;
  sizeBytes?: number;
  onClose: () => void;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const PdfPreviewModal: React.FC<PdfPreviewModalProps> = ({
  open,
  title,
  downloadUrl,
  sizeBytes,
  onClose,
  onShowToast,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [pdfDoc, setPdfDoc] = useState<pdfjsLib.PDFDocumentProxy | null>(null);
  const [pageNum, setPageNum] = useState(1);
  const [numPages, setNumPages] = useState(0);
  const [scale, setScale] = useState(1.25);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    if (!open || !downloadUrl) return;
    let isMounted = true;
    setLoading(true);
    setError(null);
    setPageNum(1);

    async function loadPdf() {
      try {
        const loadingTask = pdfjsLib.getDocument({ url: downloadUrl });
        const doc = await loadingTask.promise;
        if (!isMounted) return;
        setPdfDoc(doc);
        setNumPages(doc.numPages);
        setLoading(false);
      } catch (err: unknown) {
        if (!isMounted) return;
        setError(err instanceof Error ? err.message : 'Failed to load PDF document.');
        setLoading(false);
      }
    }

    void loadPdf();
    return () => {
      isMounted = false;
    };
  }, [open, downloadUrl]);

  useEffect(() => {
    if (!pdfDoc || !canvasRef.current) return;
    let isMounted = true;

    async function renderPage() {
      try {
        const page = await pdfDoc!.getPage(pageNum);
        if (!isMounted || !canvasRef.current) return;
        const viewport = page.getViewport({ scale });
        const canvas = canvasRef.current;
        const context = canvas.getContext('2d');
        if (!context) return;

        canvas.height = viewport.height;
        canvas.width = viewport.width;

        const renderContext = {
          canvasContext: context,
          viewport,
          canvas,
        };
        await page.render(renderContext).promise;
      } catch (err: unknown) {
        if (isMounted) {
          setError(err instanceof Error ? err.message : 'Error rendering PDF page.');
        }
      }
    }

    void renderPage();
    return () => {
      isMounted = false;
    };
  }, [pdfDoc, pageNum, scale]);

  if (!open) return null;

  const handleDownload = async () => {
    setDownloading(true);
    try {
      const res = await fetch(downloadUrl);
      const blob = await res.blob();
      const blobUrl = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = title || 'document.pdf';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(blobUrl);
      onShowToast('PDF downloaded successfully!', 'success');
    } catch {
      onShowToast('Failed to download PDF.', 'error');
    } finally {
      setDownloading(false);
    }
  };

  const fitToWidth = () => {
    if (containerRef.current) {
      const containerWidth = containerRef.current.clientWidth - 48;
      const targetScale = Math.max(0.6, Math.min(2.5, containerWidth / 600));
      setScale(targetScale);
    } else {
      setScale(1.5);
    }
  };

  return (
    <div
      className={
        isFullscreen
          ? 'fixed inset-0 z-50 w-screen h-screen flex flex-col bg-black/70 backdrop-blur-xs'
          : 'fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-xs p-3 sm:p-6'
      }
    >
      <div
        className={
          isFullscreen
            ? 'w-full h-full flex flex-col bg-white shadow-2xl overflow-hidden'
            : 'w-full max-w-5xl h-[90vh] flex flex-col rounded-3xl bg-white border border-[#EBE7E5] shadow-2xl overflow-hidden'
        }
      >
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#EBE7E5] flex items-center justify-between bg-[#F7F4F3] shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <span className="h-10 w-10 rounded-2xl bg-[#171717] text-[#C8DE75] flex items-center justify-center shrink-0">
              <FileText className="h-5 w-5" />
            </span>
            <div className="min-w-0">
              <h3 className="text-base font-bold text-[#171717] truncate">{title}</h3>
              <p className="text-xs text-[#777777]">
                {sizeBytes ? `${(sizeBytes / 1024).toFixed(1)} KB • ` : ''}
                {numPages > 0 ? `${numPages} pages` : 'PDF Document'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={downloading}
              onClick={handleDownload}
              className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2 text-xs font-semibold shadow-xs disabled:opacity-50"
            >
              {downloading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4 text-[#C8DE75]" />}
              Download
            </button>
            <button
              type="button"
              onClick={() => setIsFullscreen(!isFullscreen)}
              className="h-9 w-9 rounded-full bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] flex items-center justify-center text-[#525252]"
              title={isFullscreen ? 'Exit Full Screen' : 'Full Screen'}
            >
              {isFullscreen ? <Minimize2 className="h-4 w-4" /> : <Maximize2 className="h-4 w-4" />}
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

        {/* Toolbar */}
        {!loading && !error && numPages > 0 && (
          <div className="px-6 py-2.5 bg-[#FAF8F7] border-b border-[#EBE7E5] flex flex-wrap items-center justify-between gap-3 text-xs shrink-0">
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={pageNum <= 1}
                onClick={() => setPageNum((p) => Math.max(1, p - 1))}
                className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] disabled:opacity-40"
                aria-label="Previous page"
              >
                <ChevronLeft className="h-4 w-4" />
              </button>
              <span className="font-semibold text-[#171717]">
                Page {pageNum} of {numPages}
              </span>
              <button
                type="button"
                disabled={pageNum >= numPages}
                onClick={() => setPageNum((p) => Math.min(numPages, p + 1))}
                className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3] disabled:opacity-40"
                aria-label="Next page"
              >
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={fitToWidth}
                className="px-2.5 py-1 rounded-xl bg-white border border-[#EBE7E5] font-medium hover:bg-[#F7F4F3]"
              >
                Fit Width
              </button>
              <button
                type="button"
                onClick={() => setScale((s) => Math.max(0.6, s - 0.25))}
                className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3]"
                title="Zoom Out"
              >
                <ZoomOut className="h-4 w-4" />
              </button>
              <span className="font-mono font-semibold text-[#525252]">{Math.round(scale * 100)}%</span>
              <button
                type="button"
                onClick={() => setScale((s) => Math.min(2.5, s + 0.25))}
                className="p-1.5 rounded-xl bg-white border border-[#EBE7E5] hover:bg-[#F7F4F3]"
                title="Zoom In"
              >
                <ZoomIn className="h-4 w-4" />
              </button>
            </div>
          </div>
        )}

        {/* Canvas Body */}
        <div ref={containerRef} className="flex-1 bg-[#EBE7E5]/50 overflow-auto flex items-center justify-center p-6 relative">
          {loading && (
            <div className="flex flex-col items-center gap-3 text-center">
              <Loader2 className="h-8 w-8 text-[#3478E8] animate-spin" />
              <p className="text-sm font-semibold text-[#525252]">Rendering PDF document...</p>
            </div>
          )}

          {error && (
            <div className="max-w-md rounded-2xl bg-[#FEE2E2] border border-red-200 p-6 text-center space-y-2">
              <AlertCircle className="h-8 w-8 text-[#B91C1C] mx-auto" />
              <p className="text-sm font-bold text-[#B91C1C]">Could not render PDF</p>
              <p className="text-xs text-[#525252]">{error}</p>
            </div>
          )}

          <div className="shadow-xl bg-white rounded-xl overflow-hidden max-w-full">
            <canvas ref={canvasRef} className="block mx-auto max-w-full" />
          </div>
        </div>
      </div>
    </div>
  );
};
