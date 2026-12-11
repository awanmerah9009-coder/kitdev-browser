import React, { useEffect, useRef, useState } from 'react';
import {
  Ban,
  ChevronDown,
  ChevronRight,
  Crosshair,
  GripVertical,
  RefreshCw,
  Terminal,
  X,
} from 'lucide-react';
import {
  ConsoleEntry,
  ConsoleLevel,
  DevToolsSection,
  DomNode,
  NetworkEntry,
  PickedElementInfo,
  StorageEntry,
} from '../types/browser';

interface DevToolsPanelProps {
  widthPx: number;
  onWidthChange: (nextWidthPx: number) => void;
  minWidthPx: number;
  maxWidthPx: number;
  activeSection: DevToolsSection;
  onSelectSection: (section: DevToolsSection) => void;
  consoleLogs: ConsoleEntry[];
  networkLogs: NetworkEntry[];
  domTree: DomNode | null;
  storageItems: StorageEntry[];
  pickedElement: PickedElementInfo | null;
  pickerActive: boolean;
  onTogglePicker: () => void;
  onRefreshSnapshots: () => void;
  onClearConsole: () => void;
  onClearNetwork: () => void;
  onEvalCommand: (command: string) => void;
  onClose: () => void;
}

const DomTreeRow: React.FC<{ node: DomNode; depth: number }> = ({ node, depth }) => {
  const [expanded, setExpanded] = useState(depth < 2);
  const hasChildren = node.children && node.children.length > 0;

  return (
    <div className="font-mono text-[11px] leading-relaxed select-text">
      <div
        onClick={() => hasChildren && setExpanded((prev) => !prev)}
        style={{ paddingLeft: `${depth * 12}px` }}
        className={`flex items-start gap-1 py-0.5 px-1 rounded ${
          hasChildren ? 'cursor-pointer hover:bg-slate-200/70 dark:hover:bg-slate-800/70' : ''
        }`}
      >
        <span className="w-3.5 h-4 flex items-center justify-center shrink-0 text-slate-400">
          {hasChildren ? (
            expanded ? (
              <ChevronDown className="w-3 h-3" />
            ) : (
              <ChevronRight className="w-3 h-3" />
            )
          ) : null}
        </span>

        <span className="break-all">
          <span className="text-blue-600 dark:text-sky-400">&lt;{node.tag}</span>
          {node.id ? <span className="text-amber-600 dark:text-amber-300">#{node.id}</span> : null}
          {node.className ? (
            <span className="text-emerald-600 dark:text-emerald-400">
              .{node.className.split(/\s+/).slice(0, 2).join('.')}
            </span>
          ) : null}
          {node.attrs
            .filter((a) => a.name !== 'id' && a.name !== 'class')
            .slice(0, 2)
            .map((a) => (
              <span key={a.name} className="text-slate-500 dark:text-slate-400">
                {' '}
                {a.name}=&quot;{a.value}&quot;
              </span>
            ))}
          <span className="text-blue-600 dark:text-sky-400">&gt;</span>
          {node.text ? (
            <span className="text-slate-700 dark:text-slate-200"> {node.text}</span>
          ) : null}
        </span>
      </div>

      {expanded && hasChildren
        ? node.children.map((child, idx) => (
            <DomTreeRow key={`${child.tag}-${idx}`} node={child} depth={depth + 1} />
          ))
        : null}
    </div>
  );
};

export const DevToolsPanel: React.FC<DevToolsPanelProps> = ({
  widthPx,
  onWidthChange,
  minWidthPx,
  maxWidthPx,
  activeSection,
  onSelectSection,
  consoleLogs,
  networkLogs,
  domTree,
  storageItems,
  pickedElement,
  pickerActive,
  onTogglePicker,
  onRefreshSnapshots,
  onClearConsole,
  onClearNetwork,
  onEvalCommand,
  onClose,
}) => {
  const [isDragging, setIsDragging] = useState(false);
  const [replInput, setReplInput] = useState('');
  const [replHistory, setReplHistory] = useState<string[]>([]);
  const [historyCursor, setHistoryCursor] = useState<number>(-1);
  const [consoleFilter, setConsoleFilter] = useState('');
  const [levelFilter, setLevelFilter] = useState<'all' | ConsoleLevel>('all');
  const [selectedNetworkId, setSelectedNetworkId] = useState<string | null>(null);

  const dragStartRef = useRef<{ startX: number; startWidth: number } | null>(null);
  const consoleEndRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!isDragging) return;

    const handlePointerMove = (e: PointerEvent) => {
      if (!dragStartRef.current) return;
      const deltaX = dragStartRef.current.startX - e.clientX;
      const nextWidth = Math.min(
        Math.max(dragStartRef.current.startWidth + deltaX, minWidthPx),
        maxWidthPx
      );
      onWidthChange(Math.round(nextWidth));
    };

    const handlePointerUp = () => {
      setIsDragging(false);
      dragStartRef.current = null;
    };

    window.addEventListener('pointermove', handlePointerMove);
    window.addEventListener('pointerup', handlePointerUp);
    window.addEventListener('pointercancel', handlePointerUp);

    return () => {
      window.removeEventListener('pointermove', handlePointerMove);
      window.removeEventListener('pointerup', handlePointerUp);
      window.removeEventListener('pointercancel', handlePointerUp);
    };
  }, [isDragging, minWidthPx, maxWidthPx, onWidthChange]);

  useEffect(() => {
    if (activeSection === 'console') {
      consoleEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [consoleLogs.length, activeSection]);

  const handleReplSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = replInput.trim();
    if (!trimmed) return;
    onEvalCommand(trimmed);
    setReplHistory((prev) => [trimmed, ...prev.slice(0, 29)]);
    setHistoryCursor(-1);
    setReplInput('');
  };

  const handleReplKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowUp') {
      e.preventDefault();
      const nextIdx = Math.min(historyCursor + 1, replHistory.length - 1);
      if (replHistory[nextIdx] !== undefined) {
        setHistoryCursor(nextIdx);
        setReplInput(replHistory[nextIdx]);
      }
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      const nextIdx = historyCursor - 1;
      if (nextIdx < 0) {
        setHistoryCursor(-1);
        setReplInput('');
      } else if (replHistory[nextIdx] !== undefined) {
        setHistoryCursor(nextIdx);
        setReplInput(replHistory[nextIdx]);
      }
    }
  };

  const filteredConsole = consoleLogs.filter((entry) => {
    const matchesLevel = levelFilter === 'all' || entry.level === levelFilter;
    const matchesText =
      !consoleFilter.trim() ||
      entry.message.toLowerCase().includes(consoleFilter.trim().toLowerCase());
    return matchesLevel && matchesText;
  });

  const selectedNetwork = networkLogs.find((n) => n.id === selectedNetworkId) || null;

  const sections: Array<{ id: DevToolsSection; label: string; count?: number }> = [
    { id: 'console', label: 'Console', count: consoleLogs.length },
    { id: 'elements', label: 'Elements' },
    { id: 'network', label: 'Network', count: networkLogs.length },
    { id: 'storage', label: 'Storage', count: storageItems.length },
  ];

  return (
    <aside
      aria-label="Developer Tools Side Panel"
      style={{ width: `${widthPx}px` }}
      className="relative shrink-0 h-full flex bg-white dark:bg-[#0F1622] border-l border-slate-200 dark:border-slate-800 select-none"
    >
      {/* Drag Resize Handle (Left Edge) */}
      <div
        role="separator"
        aria-orientation="vertical"
        aria-label="Resize DevTools Panel"
        title="Drag left or right to resize (double-click to reset)"
        onPointerDown={(e) => {
          e.preventDefault();
          dragStartRef.current = { startX: e.clientX, startWidth: widthPx };
          setIsDragging(true);
        }}
        onDoubleClick={() => onWidthChange(380)}
        className={`w-3 h-full flex items-center justify-center cursor-col-resize touch-none transition-colors shrink-0 border-r border-slate-200 dark:border-slate-800 ${
          isDragging
            ? 'bg-blue-500/20 text-blue-500'
            : 'bg-slate-100 dark:bg-[#131A26] text-slate-400 hover:bg-blue-500/10 hover:text-blue-500'
        }`}
      >
        <GripVertical className="w-3.5 h-3.5" />
      </div>

      {/* Main DevTools Interior */}
      <div className="flex-1 min-w-0 flex flex-col h-full">
        {/* DevTools Header */}
        <div className="flex items-center justify-between gap-2 px-2.5 py-1.5 border-b border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#131A26]">
          <div className="flex items-center gap-1 overflow-x-auto min-w-0">
            {sections.map((sec) => {
              const active = activeSection === sec.id;
              return (
                <button
                  key={sec.id}
                  type="button"
                  onClick={() => onSelectSection(sec.id)}
                  className={`px-2.5 py-1.5 rounded-md text-xs font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                    active
                      ? 'bg-blue-600 text-white'
                      : 'text-slate-600 dark:text-slate-300 hover:bg-slate-200/70 dark:hover:bg-slate-800'
                  }`}
                >
                  {sec.label}
                  {typeof sec.count === 'number' && sec.count > 0 ? (
                    <span className="ml-1 opacity-75 font-mono tabular-nums">({sec.count})</span>
                  ) : null}
                </button>
              );
            })}
          </div>

          <div className="flex items-center gap-1 shrink-0">
            <span className="hidden sm:inline text-[11px] font-mono tabular-nums text-slate-400 pr-1">
              {widthPx}px
            </span>
            <button
              type="button"
              onClick={onRefreshSnapshots}
              title="Refresh DOM & Storage"
              aria-label="Refresh DevTools"
              className="h-7 w-7 flex items-center justify-center rounded text-slate-500 dark:text-slate-400 hover:bg-slate-200 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100"
            >
              <RefreshCw className="w-3.5 h-3.5" />
            </button>
            <button
              type="button"
              onClick={onClose}
              title="Close DevTools"
              aria-label="Close DevTools"
              className="h-7 w-7 flex items-center justify-center rounded text-slate-500 dark:text-slate-400 hover:bg-slate-200 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Section Body */}
        {activeSection === 'console' && (
          <div className="flex-1 min-h-0 flex flex-col">
            {/* Console Filter Toolbar */}
            <div className="flex items-center gap-1.5 px-2.5 py-1.5 border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F1622]">
              <button
                type="button"
                onClick={onClearConsole}
                title="Clear Console"
                aria-label="Clear Console"
                className="h-7 w-7 flex items-center justify-center rounded text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 shrink-0"
              >
                <Ban className="w-3.5 h-3.5" />
              </button>
              <input
                type="text"
                value={consoleFilter}
                onChange={(e) => setConsoleFilter(e.target.value)}
                placeholder="Filter logs..."
                className="flex-1 min-w-0 h-7 px-2 rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#0B0F17] text-xs font-mono text-slate-800 dark:text-slate-200 focus:outline-none focus:border-blue-500"
              />
              <select
                aria-label="Filter log level"
                value={levelFilter}
                onChange={(e) => setLevelFilter(e.target.value as 'all' | ConsoleLevel)}
                className="h-7 px-1.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#0B0F17] text-xs text-slate-700 dark:text-slate-200 focus:outline-none"
              >
                <option value="all">All</option>
                <option value="log">Log</option>
                <option value="info">Info</option>
                <option value="warn">Warn</option>
                <option value="error">Error</option>
                <option value="result">Result</option>
              </select>
            </div>

            {/* Log Rows */}
            <div className="flex-1 min-h-0 overflow-y-auto px-2.5 py-2 space-y-1 font-mono text-[11px] select-text">
              {filteredConsole.length === 0 ? (
                <div className="py-8 text-center text-xs font-sans text-slate-400">
                  No console messages yet. Run JS or interact with the page to see logs.
                </div>
              ) : (
                filteredConsole.map((entry) => {
                  const styleClass =
                    entry.level === 'error'
                      ? 'text-red-600 dark:text-red-400 bg-red-500/5 border-red-500/20'
                      : entry.level === 'warn'
                      ? 'text-amber-700 dark:text-amber-300 bg-amber-500/5 border-amber-500/20'
                      : entry.level === 'result'
                      ? 'text-emerald-700 dark:text-emerald-300 border-slate-200 dark:border-slate-800/80'
                      : entry.level === 'info'
                      ? 'text-blue-600 dark:text-sky-400 border-slate-200 dark:border-slate-800/80'
                      : 'text-slate-700 dark:text-slate-200 border-slate-200 dark:border-slate-800/80';

                  return (
                    <div
                      key={entry.id}
                      className={`px-2 py-1.5 rounded border ${styleClass} break-words`}
                    >
                      <span className="text-[10px] text-slate-400 tabular-nums mr-2">
                        {entry.timestamp}
                      </span>
                      <span className="whitespace-pre-wrap">{entry.message}</span>
                    </div>
                  );
                })
              )}
              <div ref={consoleEndRef} />
            </div>

            {/* Interactive Console REPL */}
            <form
              onSubmit={handleReplSubmit}
              className="flex items-center gap-2 px-2.5 py-2 border-t border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#0B0F17]"
            >
              <Terminal className="w-3.5 h-3.5 text-blue-500 shrink-0" />
              <input
                type="text"
                value={replInput}
                onChange={(e) => setReplInput(e.target.value)}
                onKeyDown={handleReplKeyDown}
                placeholder="Evaluate JS in active tab (e.g. document.title)"
                aria-label="JavaScript Console Input"
                className="flex-1 min-w-0 bg-transparent text-xs font-mono text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none"
              />
            </form>
          </div>
        )}

        {activeSection === 'elements' && (
          <div className="flex-1 min-h-0 flex flex-col">
            <div className="flex items-center justify-between gap-2 px-2.5 py-1.5 border-b border-slate-200 dark:border-slate-800">
              <button
                type="button"
                onClick={onTogglePicker}
                className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded text-xs font-medium transition-colors cursor-pointer ${
                  pickerActive
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700'
                }`}
              >
                <Crosshair className="w-3.5 h-3.5" />
                <span>{pickerActive ? 'Click an element in page...' : 'Pick Element'}</span>
              </button>
              <span className="text-[11px] text-slate-400">Live DOM Tree</span>
            </div>

            {pickedElement && (
              <div className="px-3 py-2 border-b border-slate-200 dark:border-slate-800 bg-blue-500/5 text-xs font-mono space-y-1">
                <div className="font-sans font-medium text-blue-600 dark:text-sky-400 text-[11px]">
                  Inspected Element: &lt;{pickedElement.tag}
                  {pickedElement.id ? `#${pickedElement.id}` : ''}&gt;
                </div>
                <div className="text-[11px] text-slate-600 dark:text-slate-300 break-all line-clamp-3">
                  {pickedElement.html}
                </div>
              </div>
            )}

            <div className="flex-1 min-h-0 overflow-auto p-2.5">
              {domTree ? (
                <DomTreeRow node={domTree} depth={0} />
              ) : (
                <div className="py-8 text-center text-xs text-slate-400">
                  No DOM snapshot captured yet. Click Refresh above.
                </div>
              )}
            </div>
          </div>
        )}

        {activeSection === 'network' && (
          <div className="flex-1 min-h-0 flex flex-col">
            <div className="flex items-center justify-between px-2.5 py-1.5 border-b border-slate-200 dark:border-slate-800">
              <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                {networkLogs.length} request{networkLogs.length === 1 ? '' : 's'}
              </span>
              <button
                type="button"
                onClick={onClearNetwork}
                className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-800 dark:hover:text-slate-200"
              >
                <Ban className="w-3 h-3" />
                <span>Clear</span>
              </button>
            </div>

            <div className="flex-1 min-h-0 overflow-y-auto divide-y divide-slate-200 dark:divide-slate-800/80">
              {networkLogs.length === 0 ? (
                <div className="py-8 px-4 text-center text-xs text-slate-400">
                  Network activity (fetch, XHR, page loads) will appear here.
                </div>
              ) : (
                networkLogs.map((req) => {
                  const isErr =
                    req.status === 'ERR' || Number(req.status) >= 400 || req.status === 0;
                  const isSelected = req.id === selectedNetworkId;
                  return (
                    <button
                      key={req.id}
                      type="button"
                      onClick={() => setSelectedNetworkId(isSelected ? null : req.id)}
                      className={`w-full text-left px-3 py-2 text-xs font-mono transition-colors ${
                        isSelected
                          ? 'bg-blue-500/10'
                          : 'hover:bg-slate-50 dark:hover:bg-slate-800/40'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span
                          className={`font-semibold tabular-nums ${
                            isErr
                              ? 'text-red-600 dark:text-red-400'
                              : 'text-emerald-600 dark:text-emerald-400'
                          }`}
                        >
                          {req.method} · {req.status}
                        </span>
                        <span className="text-[11px] text-slate-400 tabular-nums">
                          {req.type} · {req.durationMs}ms
                        </span>
                      </div>
                      <div className="text-[11px] text-slate-700 dark:text-slate-200 truncate mt-0.5">
                        {req.url}
                      </div>
                    </button>
                  );
                })
              )}
            </div>

            {selectedNetwork && (
              <div className="border-t border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#131A26] p-2.5 text-[11px] font-mono space-y-1">
                <div className="text-slate-500 dark:text-slate-400">Request Details</div>
                <div className="text-slate-800 dark:text-slate-100 break-all">{selectedNetwork.url}</div>
                <div className="text-slate-500 dark:text-slate-400 tabular-nums">
                  {selectedNetwork.method} · Status {selectedNetwork.status} · {selectedNetwork.durationMs}ms at {selectedNetwork.timestamp}
                </div>
              </div>
            )}
          </div>
        )}

        {activeSection === 'storage' && (
          <div className="flex-1 min-h-0 overflow-y-auto p-2.5 space-y-2">
            {storageItems.length === 0 ? (
              <div className="py-8 text-center text-xs text-slate-400">
                No localStorage, sessionStorage, or cookies detected for this page.
              </div>
            ) : (
              storageItems.map((item, idx) => (
                <div
                  key={`${item.scope}-${item.key}-${idx}`}
                  className="p-2.5 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#131A26] font-mono text-[11px] space-y-1"
                >
                  <div className="flex items-center justify-between gap-2 text-slate-500 dark:text-slate-400">
                    <span>{item.scope}</span>
                    <span className="text-blue-600 dark:text-sky-400 font-semibold truncate">
                      {item.key}
                    </span>
                  </div>
                  <div className="text-slate-800 dark:text-slate-200 break-all">{item.value}</div>
                </div>
              ))
            )}
          </div>
        )}
      </div>
    </aside>
  );
};
