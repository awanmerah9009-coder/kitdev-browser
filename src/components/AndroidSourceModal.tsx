import React, { useEffect, useState } from 'react';
import { Check, Copy, Download, FileCode2, X } from 'lucide-react';
import { AndroidSourceFile } from '../types/browser';

interface AndroidSourceModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export const AndroidSourceModal: React.FC<AndroidSourceModalProps> = ({ isOpen, onClose }) => {
  const [files, setFiles] = useState<AndroidSourceFile[]>([]);
  const [selectedPath, setSelectedPath] = useState<string>('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!isOpen || files.length > 0) return;
    setLoading(true);
    setError(null);
    fetch('/api/android-files')
      .then((res) => {
        if (!res.ok) throw new Error('Failed to load Android project files');
        return res.json();
      })
      .then((data: { files: AndroidSourceFile[] }) => {
        setFiles(data.files || []);
        const mainAct = data.files?.find((f) => f.path.endsWith('MainActivity.kt'));
        setSelectedPath(mainAct?.path || data.files?.[0]?.path || '');
      })
      .catch((err) => setError(err instanceof Error ? err.message : 'Unable to load files'))
      .finally(() => setLoading(false));
  }, [isOpen, files.length]);

  if (!isOpen) return null;

  const activeFile = files.find((f) => f.path === selectedPath) || null;

  const handleCopy = async () => {
    if (!activeFile) return;
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore clipboard errors
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Kotlin Jetpack Compose Android Source"
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-black/65 backdrop-blur-xs"
      onClick={onClose}
    >
      <div
        className="w-full max-w-5xl h-[86vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#131A26] shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3.5 border-b border-slate-200 dark:border-slate-800">
          <div>
            <h2 className="font-display font-semibold text-base text-slate-900 dark:text-slate-100">
              Native Android Project (Kotlin + Jetpack Compose + WebView)
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Open in Android Studio to compile your Android APK directly on device.
            </p>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <a
              href="/api/download-android-project"
              download="kitedev-browser-android.zip"
              className="h-9 px-3.5 inline-flex items-center gap-2 rounded-lg bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Download .ZIP</span>
            </a>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close Source Viewer"
              className="h-9 w-9 flex items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Body */}
        <div className="flex-1 min-h-0 flex flex-col md:flex-row">
          <div className="w-full md:w-72 shrink-0 border-b md:border-b-0 md:border-r border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#0E141F] p-2.5 overflow-y-auto max-h-44 md:max-h-none space-y-1">
            {loading && <div className="p-3 text-xs text-slate-400">Loading project files...</div>}
            {error && <div className="p-3 text-xs text-red-400">{error}</div>}
            {files.map((file) => {
              const shortName = file.path.split('/').pop() || file.path;
              const isSelected = file.path === selectedPath;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`w-full text-left px-2.5 py-2 rounded-lg text-xs transition-colors flex items-start gap-2 ${
                    isSelected
                      ? 'bg-blue-600/15 text-blue-700 dark:text-sky-300 font-medium'
                      : 'text-slate-700 dark:text-slate-300 hover:bg-slate-200/60 dark:hover:bg-slate-800/60'
                  }`}
                >
                  <FileCode2 className="w-3.5 h-3.5 mt-0.5 shrink-0 opacity-70" />
                  <div className="min-w-0">
                    <div className="truncate">{shortName}</div>
                    <div className="text-[10px] font-mono text-slate-400 truncate">{file.path}</div>
                  </div>
                </button>
              );
            })}
          </div>

          <div className="flex-1 min-w-0 flex flex-col bg-slate-50 dark:bg-[#0B0F17]">
            {activeFile && (
              <>
                <div className="flex items-center justify-between gap-2 px-4 py-2 border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#131A26]">
                  <span className="font-mono text-xs text-slate-600 dark:text-slate-300 truncate">
                    {activeFile.path}
                  </span>
                  <button
                    type="button"
                    onClick={handleCopy}
                    className="h-7 px-2.5 inline-flex items-center gap-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 shrink-0"
                  >
                    {copied ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5" />}
                    <span>{copied ? 'Copied' : 'Copy'}</span>
                  </button>
                </div>
                <pre className="flex-1 min-h-0 overflow-auto p-4 font-mono text-xs leading-relaxed text-slate-800 dark:text-slate-200 select-text">
                  {activeFile.content}
                </pre>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
