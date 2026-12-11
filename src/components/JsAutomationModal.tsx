import React, { useState } from 'react';
import { Play, Plus, Save, Trash2, X } from 'lucide-react';
import { AutomationScript } from '../types/browser';

interface JsAutomationModalProps {
  isOpen: boolean;
  onClose: () => void;
  scripts: AutomationScript[];
  activeTabUrl: string;
  onSaveScript: (script: AutomationScript) => void;
  onDeleteScript: (id: string) => void;
  onRunScript: (code: string) => Promise<{ ok: boolean; output: string; durationMs: number }>;
}

export const JsAutomationModal: React.FC<JsAutomationModalProps> = ({
  isOpen,
  onClose,
  scripts,
  activeTabUrl,
  onSaveScript,
  onDeleteScript,
  onRunScript,
}) => {
  const [selectedId, setSelectedId] = useState<string>(scripts[0]?.id || 'custom');
  const [scriptName, setScriptName] = useState<string>(scripts[0]?.name || 'Custom Automation');
  const [code, setCode] = useState<string>(scripts[0]?.code || '');
  const [isRunning, setIsRunning] = useState(false);
  const [result, setResult] = useState<{ ok: boolean; output: string; durationMs: number } | null>(
    null
  );

  if (!isOpen) return null;

  const handleSelectScript = (script: AutomationScript) => {
    setSelectedId(script.id);
    setScriptName(script.name);
    setCode(script.code);
    setResult(null);
  };

  const handleNewBlank = () => {
    const newId = `user-${Date.now()}`;
    setSelectedId(newId);
    setScriptName('My Automation Script');
    setCode(`// Runs inside the active browser tab\nreturn document.title;`);
    setResult(null);
  };

  const handleSave = () => {
    const cleanName = scriptName.trim() || 'Untitled Script';
    const isBuiltIn = scripts.find((s) => s.id === selectedId)?.isBuiltIn;
    const targetId = isBuiltIn ? `user-${Date.now()}` : selectedId;
    const saved: AutomationScript = {
      id: targetId,
      name: isBuiltIn ? `${cleanName} (Copy)` : cleanName,
      description: 'Saved user automation script',
      code,
      isBuiltIn: false,
    };
    onSaveScript(saved);
    setSelectedId(saved.id);
    setScriptName(saved.name);
  };

  const handleRun = async () => {
    if (!code.trim() || isRunning) return;
    setIsRunning(true);
    try {
      const res = await onRunScript(code);
      setResult(res);
    } finally {
      setIsRunning(false);
    }
  };

  const selectedScript = scripts.find((s) => s.id === selectedId);

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="JavaScript Browser Automation"
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-black/60 backdrop-blur-xs"
      onClick={onClose}
    >
      <div
        className="w-full max-w-4xl max-h-[90vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#131A26] shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between gap-4 px-5 py-3.5 border-b border-slate-200 dark:border-slate-800">
          <div className="min-w-0">
            <h2 className="font-display font-semibold text-base text-slate-900 dark:text-slate-100">
              JavaScript Browser Automation
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 truncate font-mono">
              Target: {activeTabUrl}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close Dialog"
            className="h-9 w-9 flex items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100 shrink-0"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 min-h-0 flex flex-col md:flex-row">
          {/* Presets & Saved Scripts Sidebar */}
          <div className="w-full md:w-64 shrink-0 border-b md:border-b-0 md:border-r border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#0E141F] p-3 flex flex-col gap-2 overflow-y-auto max-h-44 md:max-h-none">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-slate-500 dark:text-slate-400">
                Scripts &amp; Presets
              </span>
              <button
                type="button"
                onClick={handleNewBlank}
                className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 dark:text-sky-400 hover:underline"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>New</span>
              </button>
            </div>

            <div className="flex md:flex-col gap-1.5 overflow-x-auto md:overflow-visible">
              {scripts.map((s) => {
                const active = s.id === selectedId;
                return (
                  <div
                    key={s.id}
                    onClick={() => handleSelectScript(s)}
                    className={`flex items-center justify-between gap-2 px-3 py-2 rounded-lg text-left cursor-pointer border transition-colors shrink-0 md:shrink ${
                      active
                        ? 'bg-blue-600/10 border-blue-500/40 text-blue-700 dark:text-sky-300'
                        : 'bg-white dark:bg-[#131A26] border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-200 hover:border-slate-300 dark:hover:border-slate-700'
                    }`}
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-medium truncate">{s.name}</div>
                      <div className="text-[11px] text-slate-400 truncate hidden md:block">
                        {s.isBuiltIn ? 'Preset' : 'Saved'}
                      </div>
                    </div>
                    {!s.isBuiltIn && (
                      <button
                        type="button"
                        aria-label={`Delete ${s.name}`}
                        onClick={(e) => {
                          e.stopPropagation();
                          onDeleteScript(s.id);
                        }}
                        className="p-1 text-slate-400 hover:text-red-500 shrink-0"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {/* Code Editor & Output */}
          <div className="flex-1 min-w-0 flex flex-col p-4 gap-3 overflow-y-auto">
            <div className="flex flex-wrap items-center gap-2">
              <input
                type="text"
                value={scriptName}
                onChange={(e) => setScriptName(e.target.value)}
                placeholder="Script Name"
                aria-label="Automation Script Name"
                className="flex-1 min-w-[180px] h-9 px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:border-blue-500"
              />
              <button
                type="button"
                onClick={handleSave}
                className="h-9 px-3 inline-flex items-center gap-1.5 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap"
              >
                <Save className="w-3.5 h-3.5" />
                <span>{selectedScript?.isBuiltIn ? 'Save Copy' : 'Save'}</span>
              </button>
            </div>

            <textarea
              value={code}
              onChange={(e) => setCode(e.target.value)}
              onKeyDown={(e) => {
                if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') {
                  e.preventDefault();
                  handleRun();
                }
              }}
              spellCheck={false}
              rows={11}
              aria-label="JavaScript Automation Code Editor"
              placeholder="// Write JavaScript to automate clicks, form fills, or DOM extraction..."
              className="w-full p-3.5 rounded-xl border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] font-mono text-xs leading-relaxed text-slate-900 dark:text-slate-100 focus:outline-none focus:border-blue-500 resize-y"
            />

            {result && (
              <div
                className={`rounded-xl border p-3 font-mono text-xs space-y-1 ${
                  result.ok
                    ? 'border-emerald-500/30 bg-emerald-500/5 text-emerald-700 dark:text-emerald-300'
                    : 'border-red-500/30 bg-red-500/5 text-red-700 dark:text-red-300'
                }`}
              >
                <div className="flex items-center justify-between text-[11px] font-sans opacity-80">
                  <span>{result.ok ? 'Execution Succeeded' : 'Execution Error'}</span>
                  <span className="font-mono tabular-nums">{result.durationMs}ms</span>
                </div>
                <pre className="whitespace-pre-wrap break-all max-h-36 overflow-y-auto">
                  {result.output}
                </pre>
              </div>
            )}

            <div className="flex items-center justify-between gap-3 pt-1">
              <span className="text-xs text-slate-400">
                Tip: Supports async/await and return values. Press Ctrl/Cmd+Enter to run.
              </span>
              <button
                type="button"
                onClick={handleRun}
                disabled={isRunning || !code.trim()}
                className="h-10 px-4 inline-flex items-center gap-2 rounded-lg bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer transition-colors"
              >
                <Play className="w-3.5 h-3.5" />
                <span>{isRunning ? 'Running...' : 'Run in Active Tab'}</span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
