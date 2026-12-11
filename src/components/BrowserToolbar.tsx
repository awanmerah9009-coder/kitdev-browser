import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Code2,
  FolderKanban,
  Layers,
  Moon,
  Play,
  Plus,
  RotateCw,
  Search,
  Smartphone,
  Sun,
  X,
} from 'lucide-react';
import { BrowserTab } from '../types/browser';

interface BrowserToolbarProps {
  tabs: BrowserTab[];
  activeTab: BrowserTab;
  urlInput: string;
  onUrlInputChange: (val: string) => void;
  onNavigate: (input: string) => void;
  onBack: () => void;
  onForward: () => void;
  onReload: () => void;
  onSelectTab: (tabId: string) => void;
  onCloseTab: (tabId: string) => void;
  onNewTab: () => void;
  onOpenTabSheet: () => void;
  isDevToolsOpen: boolean;
  onToggleDevTools: () => void;
  onOpenAutomation: () => void;
  onOpenAndroidExport: () => void;
  isDark: boolean;
  onToggleTheme: () => void;
}

export const BrowserToolbar: React.FC<BrowserToolbarProps> = ({
  tabs,
  activeTab,
  urlInput,
  onUrlInputChange,
  onNavigate,
  onBack,
  onForward,
  onReload,
  onSelectTab,
  onCloseTab,
  onNewTab,
  onOpenTabSheet,
  isDevToolsOpen,
  onToggleDevTools,
  onOpenAutomation,
  onOpenAndroidExport,
  isDark,
  onToggleTheme,
}) => {
  const [focused, setFocused] = useState(false);

  useEffect(() => {
    if (!focused) {
      onUrlInputChange(activeTab.url);
    }
  }, [activeTab.url, focused, onUrlInputChange]);

  const canGoBack = activeTab.historyIndex > 0;
  const canGoForward = activeTab.historyIndex < activeTab.history.length - 1;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    onNavigate(urlInput);
  };

  return (
    <header className="shrink-0 border-b border-slate-200 dark:border-slate-800/90 bg-white dark:bg-[#131A26] select-none">
      {/* Desktop & Tablet Tab Strip */}
      <div className="hidden md:flex items-center gap-1 px-3 pt-2 border-b border-slate-200/80 dark:border-slate-800/80 bg-slate-100/80 dark:bg-[#0E141F] overflow-x-auto">
        <span className="font-display font-bold text-xs tracking-tight text-slate-800 dark:text-slate-100 px-2 pb-2 whitespace-nowrap shrink-0">
          KiteDev
        </span>

        <div className="flex items-center gap-1 min-w-0 flex-1 overflow-x-auto">
          {tabs.map((tab) => {
            const isActive = tab.id === activeTab.id;
            return (
              <div
                key={tab.id}
                onClick={() => onSelectTab(tab.id)}
                role="tab"
                aria-selected={isActive}
                tabIndex={0}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    onSelectTab(tab.id);
                  }
                }}
                className={`group flex items-center gap-2 max-w-[200px] min-w-[120px] h-9 px-3 rounded-t-lg text-xs cursor-pointer transition-colors shrink-0 border-t border-x ${
                  isActive
                    ? 'bg-white dark:bg-[#131A26] text-slate-900 dark:text-slate-100 border-slate-200 dark:border-slate-800 font-medium'
                    : 'bg-transparent text-slate-600 dark:text-slate-400 border-transparent hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
                }`}
              >
                <span className="truncate flex-1">{tab.title || 'New Tab'}</span>
                <button
                  type="button"
                  aria-label={`Close ${tab.title}`}
                  onClick={(e) => {
                    e.stopPropagation();
                    onCloseTab(tab.id);
                  }}
                  className="p-0.5 rounded hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 shrink-0"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            );
          })}

          <button
            type="button"
            onClick={onNewTab}
            aria-label="New Tab"
            title="New Tab"
            className="h-8 w-8 flex items-center justify-center rounded-md text-slate-600 dark:text-slate-300 hover:bg-slate-200/80 dark:hover:bg-slate-800 shrink-0"
          >
            <Plus className="w-4 h-4" />
          </button>
        </div>

        <div className="flex items-center gap-2 pb-1.5 shrink-0">
          <button
            type="button"
            onClick={onOpenAndroidExport}
            className="inline-flex items-center gap-1.5 h-7 px-2.5 rounded-md text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-200/80 dark:hover:bg-slate-800 whitespace-nowrap shrink-0 transition-colors"
          >
            <Smartphone className="w-3.5 h-3.5 text-blue-500" />
            <span>Android Kotlin</span>
          </button>
          <button
            type="button"
            onClick={onToggleTheme}
            aria-label={isDark ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
            className="h-7 w-7 flex items-center justify-center rounded-md text-slate-600 dark:text-slate-300 hover:bg-slate-200/80 dark:hover:bg-slate-800 shrink-0"
          >
            {isDark ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
          </button>
        </div>
      </div>

      {/* Main Navigation & Action Bar */}
      <div className="flex items-center gap-1.5 sm:gap-2 px-2 sm:px-3 py-2">
        <div className="flex items-center gap-0.5 shrink-0">
          <button
            type="button"
            onClick={onBack}
            disabled={!canGoBack}
            aria-label="Back"
            title="Back"
            className="min-h-[40px] min-w-[38px] sm:min-w-[36px] flex items-center justify-center rounded-lg text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 disabled:pointer-events-none transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onForward}
            disabled={!canGoForward}
            aria-label="Forward"
            title="Forward"
            className="min-h-[40px] min-w-[38px] sm:min-w-[36px] flex items-center justify-center rounded-lg text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 disabled:pointer-events-none transition-colors"
          >
            <ArrowRight className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onReload}
            aria-label="Reload"
            title="Reload"
            className="min-h-[40px] min-w-[38px] sm:min-w-[36px] flex items-center justify-center rounded-lg text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
          >
            <RotateCw className={`w-4 h-4 ${activeTab.isLoading ? 'animate-spin text-blue-500' : ''}`} />
          </button>
        </div>

        {/* URL / Search Bar */}
        <form onSubmit={handleSubmit} className="flex-1 min-w-0">
          <div className="relative flex items-center h-10 rounded-xl border border-slate-300 dark:border-slate-700/80 bg-slate-50 dark:bg-[#0B0F17] focus-within:border-blue-500 dark:focus-within:border-blue-500 transition-colors">
            <Search className="w-4 h-4 text-slate-400 ml-3 shrink-0" />
            <input
              type="text"
              value={urlInput}
              onFocus={(e) => {
                setFocused(true);
                e.currentTarget.select();
              }}
              onBlur={() => setFocused(false)}
              onChange={(e) => onUrlInputChange(e.target.value)}
              placeholder="Search or enter URL (e.g. example.com or kitedev://store-qa)"
              aria-label="URL or Search Query"
              className="w-full h-full bg-transparent px-2.5 text-xs sm:text-sm font-mono text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none truncate"
            />
          </div>
        </form>

        {/* Mobile Tab Switcher & Android Source button */}
        <div className="flex items-center gap-1 sm:gap-1.5 shrink-0">
          <button
            type="button"
            onClick={onOpenTabSheet}
            aria-label={`Manage tabs (${tabs.length})`}
            title="Tabs"
            className="md:hidden min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-mono font-semibold tabular-nums text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <Layers className="w-4 h-4 mr-1" />
            {tabs.length}
          </button>

          <button
            type="button"
            onClick={onOpenAutomation}
            title="Run JavaScript Automation"
            className="min-h-[40px] px-2.5 sm:px-3.5 inline-flex items-center gap-1.5 rounded-lg bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer"
          >
            <Play className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">Run JS</span>
          </button>

          <button
            type="button"
            onClick={onToggleDevTools}
            aria-pressed={isDevToolsOpen}
            title="Toggle Right-Side DevTools"
            className={`min-h-[40px] px-2.5 sm:px-3.5 inline-flex items-center gap-1.5 rounded-lg border text-xs font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
              isDevToolsOpen
                ? 'bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-900 border-slate-900 dark:border-slate-100'
                : 'bg-white dark:bg-[#0B0F17] text-slate-700 dark:text-slate-200 border-slate-300 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            <Code2 className="w-4 h-4" />
            <span className="hidden sm:inline">DevTools</span>
          </button>

          <button
            type="button"
            onClick={onOpenAndroidExport}
            aria-label="View Kotlin Jetpack Compose Source"
            title="Android Kotlin Source"
            className="md:hidden min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200"
          >
            <FolderKanban className="w-4 h-4 text-blue-500" />
          </button>
        </div>
      </div>
    </header>
  );
};
