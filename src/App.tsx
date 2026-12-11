import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AndroidSourceModal } from './components/AndroidSourceModal';
import { BrowserToolbar } from './components/BrowserToolbar';
import { DevToolsPanel } from './components/DevToolsPanel';
import { JsAutomationModal } from './components/JsAutomationModal';
import { TabManagerModal } from './components/TabManagerModal';
import {
  buildInternalPageHtml,
  DEFAULT_AUTOMATION_SCRIPTS,
  isInternalPage,
} from './data/sandboxPages';
import {
  AutomationScript,
  BrowserTab,
  ConsoleEntry,
  ConsoleLevel,
  DevToolsSection,
  DomNode,
  NetworkEntry,
  PickedElementInfo,
  StorageEntry,
} from './types/browser';

const AUTOMATION_STORAGE_KEY = 'kitedev_automation_scripts_v1';
const THEME_STORAGE_KEY = 'kitedev_theme_v1';

function createTab(initialUrl = 'kitedev://home'): BrowserTab {
  const id = `tab-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
  const title =
    initialUrl === 'kitedev://home'
      ? 'Start Page'
      : initialUrl === 'kitedev://store-qa'
      ? 'Commerce QA Lab'
      : initialUrl === 'kitedev://dom-lab'
      ? 'DOM & Storage Lab'
      : initialUrl;
  return {
    id,
    title,
    url: initialUrl,
    history: [initialUrl],
    historyIndex: 0,
    reloadKey: 0,
    isLoading: false,
  };
}

function normalizeAddressInput(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return 'kitedev://home';
  if (
    trimmed.startsWith('kitedev://') ||
    trimmed.startsWith('http://') ||
    trimmed.startsWith('https://')
  ) {
    return trimmed;
  }
  if (trimmed.includes('.') && !trimmed.includes(' ')) {
    return `https://${trimmed}`;
  }
  return `https://lite.duckduckgo.com/lite/?q=${encodeURIComponent(trimmed)}`;
}

function nowTimeString(): string {
  return new Date().toLocaleTimeString([], { hour12: false });
}

export default function App() {
  const [isDark, setIsDark] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem(THEME_STORAGE_KEY);
      return saved ? saved === 'dark' : true;
    } catch {
      return true;
    }
  });

  const [tabs, setTabs] = useState<BrowserTab[]>(() => [createTab('kitedev://home')]);
  const [activeTabId, setActiveTabId] = useState<string>(() => '');
  const [urlInput, setUrlInput] = useState<string>('kitedev://home');

  const [isDevToolsOpen, setIsDevToolsOpen] = useState<boolean>(true);
  const [activeDevToolsSection, setActiveDevToolsSection] =
    useState<DevToolsSection>('console');
  const [devToolsWidthPx, setDevToolsWidthPx] = useState<number>(() =>
    typeof window !== 'undefined' && window.innerWidth < 768 ? 280 : 380
  );
  const [viewportWidthPx, setViewportWidthPx] = useState<number>(() =>
    typeof window !== 'undefined' ? window.innerWidth : 1280
  );

  const [showTabSheet, setShowTabSheet] = useState(false);
  const [showAutomationModal, setShowAutomationModal] = useState(false);
  const [showAndroidModal, setShowAndroidModal] = useState(false);

  const [consoleByTab, setConsoleByTab] = useState<Record<string, ConsoleEntry[]>>({});
  const [networkByTab, setNetworkByTab] = useState<Record<string, NetworkEntry[]>>({});
  const [domByTab, setDomByTab] = useState<Record<string, DomNode | null>>({});
  const [storageByTab, setStorageByTab] = useState<Record<string, StorageEntry[]>>({});
  const [pickedByTab, setPickedByTab] = useState<Record<string, PickedElementInfo | null>>({});
  const [pickerActive, setPickerActive] = useState<boolean>(false);

  const [userScripts, setUserScripts] = useState<AutomationScript[]>(() => {
    try {
      const raw = localStorage.getItem(AUTOMATION_STORAGE_KEY);
      if (raw) return JSON.parse(raw);
    } catch {
      // ignore storage errors
    }
    return [];
  });

  const iframeRefs = useRef<Record<string, HTMLIFrameElement | null>>({});
  const pendingEvalsRef = useRef<
    Record<
      string,
      {
        tabId: string;
        resolve: (res: { ok: boolean; output: string; durationMs: number }) => void;
      }
    >
  >({});

  const resolvedActiveTabId = activeTabId || tabs[0]?.id || '';
  const activeTab = useMemo(
    () => tabs.find((t) => t.id === resolvedActiveTabId) || tabs[0],
    [tabs, resolvedActiveTabId]
  );

  useEffect(() => {
    if (!activeTabId && tabs[0]) {
      setActiveTabId(tabs[0].id);
      setUrlInput(tabs[0].url);
    }
  }, [activeTabId, tabs]);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', isDark);
    try {
      localStorage.setItem(THEME_STORAGE_KEY, isDark ? 'dark' : 'light');
    } catch {
      // ignore
    }
  }, [isDark]);

  useEffect(() => {
    const onResize = () => setViewportWidthPx(window.innerWidth);
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);

  const appendConsole = useCallback((tabId: string, level: ConsoleLevel, message: string, timestamp?: string) => {
    setConsoleByTab((prev) => {
      const current = prev[tabId] || [];
      const next = [
        ...current.slice(-249),
        {
          id: `log-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
          level,
          message,
          timestamp: timestamp || nowTimeString(),
        },
      ];
      return { ...prev, [tabId]: next };
    });
  }, []);

  const appendNetwork = useCallback(
    (tabId: string, entry: Omit<NetworkEntry, 'id' | 'timestamp'>) => {
      setNetworkByTab((prev) => {
        const current = prev[tabId] || [];
        const next: NetworkEntry[] = [
          {
            ...entry,
            id: `net-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
            timestamp: nowTimeString(),
          },
          ...current.slice(0, 199),
        ];
        return { ...prev, [tabId]: next };
      });
    },
    []
  );

  const postToIframe = useCallback((tabId: string, message: Record<string, unknown>) => {
    const iframe = iframeRefs.current[tabId];
    if (!iframe || !iframe.contentWindow) return false;
    iframe.contentWindow.postMessage(
      { source: 'kitedev-host', tabId, ...message },
      '*'
    );
    return true;
  }, []);

  const navigateTab = useCallback(
    (tabId: string, rawInput: string) => {
      const targetUrl = normalizeAddressInput(rawInput);
      setUrlInput(targetUrl);
      setPickerActive(false);

      setTabs((prev) =>
        prev.map((t) => {
          if (t.id !== tabId) return t;
          const nextHistory = [...t.history.slice(0, t.historyIndex + 1), targetUrl];
          return {
            ...t,
            url: targetUrl,
            history: nextHistory,
            historyIndex: nextHistory.length - 1,
            isLoading: !isInternalPage(targetUrl),
          };
        })
      );

      appendNetwork(tabId, {
        method: 'GET',
        url: targetUrl,
        status: isInternalPage(targetUrl) ? 200 : 'LOADING',
        durationMs: 0,
        type: 'document',
      });
    },
    [appendNetwork]
  );

  // Listen to messages from sandboxed tab iframes
  useEffect(() => {
    const handleMessage = (event: MessageEvent) => {
      const data = event.data;
      if (!data || data.source !== 'kitedev-bridge' || typeof data.tabId !== 'string') {
        return;
      }
      const tabId = data.tabId;
      const expectedWindow = iframeRefs.current[tabId]?.contentWindow;
      if (!expectedWindow || event.source !== expectedWindow) {
        return;
      }

      switch (data.type) {
        case 'console': {
          const p = data.payload || {};
          appendConsole(tabId, p.level || 'log', String(p.message ?? ''), p.timestamp);
          break;
        }
        case 'network': {
          const p = data.payload || {};
          appendNetwork(tabId, {
            method: String(p.method || 'GET'),
            url: String(p.url || ''),
            status: p.status ?? 200,
            durationMs: Number(p.durationMs || 0),
            type: String(p.type || 'fetch'),
          });
          break;
        }
        case 'dom': {
          setDomByTab((prev) => ({ ...prev, [tabId]: data.payload?.tree || null }));
          break;
        }
        case 'storage': {
          setStorageByTab((prev) => ({ ...prev, [tabId]: data.payload?.items || [] }));
          break;
        }
        case 'meta': {
          const nextTitle = String(data.payload?.title || '').trim();
          if (nextTitle) {
            setTabs((prev) =>
              prev.map((t) => (t.id === tabId ? { ...t, title: nextTitle, isLoading: false } : t))
            );
          }
          break;
        }
        case 'navigate': {
          const nextUrl = String(data.payload?.url || '');
          if (nextUrl) {
            navigateTab(tabId, nextUrl);
          }
          break;
        }
        case 'picked': {
          setPickerActive(false);
          setPickedByTab((prev) => ({ ...prev, [tabId]: data.payload || null }));
          setActiveDevToolsSection('elements');
          setIsDevToolsOpen(true);
          break;
        }
        case 'eval-result': {
          const p = data.payload || {};
          const reqId = String(p.requestId || '');
          const pending = pendingEvalsRef.current[reqId];
          const ok = Boolean(p.ok);
          const output = String(p.output ?? 'undefined');
          const durationMs = Number(p.durationMs || 0);

          appendConsole(
            tabId,
            ok ? 'result' : 'error',
            p.kind === 'automation' ? `[Automation] ${output}` : output
          );

          if (pending) {
            delete pendingEvalsRef.current[reqId];
            pending.resolve({ ok, output, durationMs });
          }
          break;
        }
      }
    };

    window.addEventListener('message', handleMessage);
    return () => window.removeEventListener('message', handleMessage);
  }, [appendConsole, appendNetwork, navigateTab]);

  const handleBack = () => {
    if (!activeTab || activeTab.historyIndex <= 0) return;
    const targetIdx = activeTab.historyIndex - 1;
    const targetUrl = activeTab.history[targetIdx];
    setTabs((prev) =>
      prev.map((t) =>
        t.id === activeTab.id
          ? { ...t, historyIndex: targetIdx, url: targetUrl, isLoading: !isInternalPage(targetUrl) }
          : t
      )
    );
    setUrlInput(targetUrl);
  };

  const handleForward = () => {
    if (!activeTab || activeTab.historyIndex >= activeTab.history.length - 1) return;
    const targetIdx = activeTab.historyIndex + 1;
    const targetUrl = activeTab.history[targetIdx];
    setTabs((prev) =>
      prev.map((t) =>
        t.id === activeTab.id
          ? { ...t, historyIndex: targetIdx, url: targetUrl, isLoading: !isInternalPage(targetUrl) }
          : t
      )
    );
    setUrlInput(targetUrl);
  };

  const handleReload = () => {
    if (!activeTab) return;
    setTabs((prev) =>
      prev.map((t) =>
        t.id === activeTab.id
          ? { ...t, reloadKey: t.reloadKey + 1, isLoading: !isInternalPage(t.url) }
          : t
      )
    );
  };

  const handleNewTab = () => {
    const newTab = createTab('kitedev://home');
    setTabs((prev) => [...prev, newTab]);
    setActiveTabId(newTab.id);
    setUrlInput(newTab.url);
    setPickerActive(false);
  };

  const handleSelectTab = (tabId: string) => {
    const target = tabs.find((t) => t.id === tabId);
    if (!target) return;
    setActiveTabId(tabId);
    setUrlInput(target.url);
    setPickerActive(false);
    setTimeout(() => postToIframe(tabId, { type: 'request-snapshot' }), 50);
  };

  const handleCloseTab = (tabId: string) => {
    if (tabs.length <= 1) {
      navigateTab(tabId, 'kitedev://home');
      return;
    }
    const idx = tabs.findIndex((t) => t.id === tabId);
    const remaining = tabs.filter((t) => t.id !== tabId);
    setTabs(remaining);
    delete iframeRefs.current[tabId];

    if (resolvedActiveTabId === tabId) {
      const nextTab = remaining[Math.max(0, idx - 1)];
      if (nextTab) {
        setActiveTabId(nextTab.id);
        setUrlInput(nextTab.url);
      }
    }
  };

  const handleRefreshSnapshots = () => {
    if (!activeTab) return;
    postToIframe(activeTab.id, { type: 'request-snapshot' });
  };

  const handleTogglePicker = () => {
    if (!activeTab) return;
    const next = !pickerActive;
    setPickerActive(next);
    postToIframe(activeTab.id, { type: 'toggle-picker', enabled: next });
  };

  const executeInActiveTab = useCallback(
    (kind: 'eval' | 'automation', code: string) => {
      return new Promise<{ ok: boolean; output: string; durationMs: number }>((resolve) => {
        if (!activeTab) {
          resolve({ ok: false, output: 'No active tab', durationMs: 0 });
          return;
        }
        const requestId = `req-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
        pendingEvalsRef.current[requestId] = { tabId: activeTab.id, resolve };

        const sent = postToIframe(activeTab.id, {
          type: kind,
          requestId,
          code,
        });

        if (!sent) {
          delete pendingEvalsRef.current[requestId];
          resolve({ ok: false, output: 'Active page frame is not ready yet.', durationMs: 0 });
          return;
        }

        setTimeout(() => {
          if (pendingEvalsRef.current[requestId]) {
            delete pendingEvalsRef.current[requestId];
            resolve({ ok: false, output: 'Execution timed out (8s).', durationMs: 8000 });
          }
        }, 8000);
      });
    },
    [activeTab, postToIframe]
  );

  const handleEvalConsoleCommand = (cmd: string) => {
    if (!activeTab) return;
    appendConsole(activeTab.id, 'info', `> ${cmd}`);
    void executeInActiveTab('eval', cmd);
  };

  const handleSaveAutomationScript = (script: AutomationScript) => {
    setUserScripts((prev) => {
      const exists = prev.some((s) => s.id === script.id);
      const next = exists ? prev.map((s) => (s.id === script.id ? script : s)) : [script, ...prev];
      try {
        localStorage.setItem(AUTOMATION_STORAGE_KEY, JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
  };

  const handleDeleteAutomationScript = (id: string) => {
    setUserScripts((prev) => {
      const next = prev.filter((s) => s.id !== id);
      try {
        localStorage.setItem(AUTOMATION_STORAGE_KEY, JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
  };

  const allAutomationScripts = useMemo(
    () => [...userScripts, ...DEFAULT_AUTOMATION_SCRIPTS],
    [userScripts]
  );

  const maxDevToolsWidth = Math.max(280, Math.floor(viewportWidthPx * 0.78));
  const clampedDevToolsWidth = Math.min(Math.max(devToolsWidthPx, 240), maxDevToolsWidth);

  return (
    <div className="h-screen w-screen flex flex-col overflow-hidden bg-slate-50 dark:bg-[#0B0F17] text-slate-900 dark:text-slate-100">
      {activeTab && (
        <BrowserToolbar
          tabs={tabs}
          activeTab={activeTab}
          urlInput={urlInput}
          onUrlInputChange={setUrlInput}
          onNavigate={(input) => navigateTab(activeTab.id, input)}
          onBack={handleBack}
          onForward={handleForward}
          onReload={handleReload}
          onSelectTab={handleSelectTab}
          onCloseTab={handleCloseTab}
          onNewTab={handleNewTab}
          onOpenTabSheet={() => setShowTabSheet(true)}
          isDevToolsOpen={isDevToolsOpen}
          onToggleDevTools={() => {
            const next = !isDevToolsOpen;
            setIsDevToolsOpen(next);
            if (next) {
              setTimeout(() => postToIframe(activeTab.id, { type: 'request-snapshot' }), 60);
            }
          }}
          onOpenAutomation={() => setShowAutomationModal(true)}
          onOpenAndroidExport={() => setShowAndroidModal(true)}
          isDark={isDark}
          onToggleTheme={() => setIsDark((prev) => !prev)}
        />
      )}

      {/* Main Split Workspace: Browser Viewport + Sticky Resizable Right DevTools */}
      <main className="flex-1 min-h-0 flex relative overflow-hidden">
        <section
          aria-label="Browser Viewport"
          className="flex-1 min-w-0 h-full relative bg-white dark:bg-[#0B0F17]"
        >
          {tabs.map((tab) => {
            const isVisible = tab.id === activeTab?.id;
            const internal = isInternalPage(tab.url);
            const srcDocHtml = internal ? buildInternalPageHtml(tab.url, tab.id) : undefined;
            const proxySrc = !internal
              ? `/api/proxy?url=${encodeURIComponent(tab.url)}&tabId=${encodeURIComponent(tab.id)}&_r=${tab.reloadKey}`
              : undefined;

            return (
              <iframe
                key={`${tab.id}-${internal ? tab.url + '-' + tab.reloadKey : 'ext'}`}
                ref={(el) => {
                  iframeRefs.current[tab.id] = el;
                }}
                title={tab.title || 'Browser Tab'}
                src={proxySrc}
                srcDoc={srcDocHtml}
                sandbox={
                  internal
                    ? 'allow-scripts allow-forms allow-same-origin allow-modals'
                    : 'allow-scripts allow-forms allow-popups'
                }
                onLoad={() => {
                  setTabs((prev) =>
                    prev.map((t) => (t.id === tab.id ? { ...t, isLoading: false } : t))
                  );
                  postToIframe(tab.id, { type: 'request-snapshot' });
                }}
                className={`w-full h-full border-0 ${isVisible ? 'block' : 'hidden'}`}
              />
            );
          })}
        </section>

        {isDevToolsOpen && activeTab && (
          <DevToolsPanel
            widthPx={clampedDevToolsWidth}
            onWidthChange={setDevToolsWidthPx}
            minWidthPx={240}
            maxWidthPx={maxDevToolsWidth}
            activeSection={activeDevToolsSection}
            onSelectSection={(sec) => {
              setActiveDevToolsSection(sec);
              handleRefreshSnapshots();
            }}
            consoleLogs={consoleByTab[activeTab.id] || []}
            networkLogs={networkByTab[activeTab.id] || []}
            domTree={domByTab[activeTab.id] || null}
            storageItems={storageByTab[activeTab.id] || []}
            pickedElement={pickedByTab[activeTab.id] || null}
            pickerActive={pickerActive}
            onTogglePicker={handleTogglePicker}
            onRefreshSnapshots={handleRefreshSnapshots}
            onClearConsole={() =>
              setConsoleByTab((prev) => ({ ...prev, [activeTab.id]: [] }))
            }
            onClearNetwork={() =>
              setNetworkByTab((prev) => ({ ...prev, [activeTab.id]: [] }))
            }
            onEvalCommand={handleEvalConsoleCommand}
            onClose={() => {
              setPickerActive(false);
              postToIframe(activeTab.id, { type: 'toggle-picker', enabled: false });
              setIsDevToolsOpen(false);
            }}
          />
        )}
      </main>

      {activeTab && (
        <>
          <TabManagerModal
            isOpen={showTabSheet}
            onClose={() => setShowTabSheet(false)}
            tabs={tabs}
            activeTabId={activeTab.id}
            onSelectTab={handleSelectTab}
            onCloseTab={handleCloseTab}
            onNewTab={handleNewTab}
          />

          <JsAutomationModal
            isOpen={showAutomationModal}
            onClose={() => setShowAutomationModal(false)}
            scripts={allAutomationScripts}
            activeTabUrl={activeTab.url}
            onSaveScript={handleSaveAutomationScript}
            onDeleteScript={handleDeleteAutomationScript}
            onRunScript={(code) => executeInActiveTab('automation', code)}
          />
        </>
      )}

      <AndroidSourceModal
        isOpen={showAndroidModal}
        onClose={() => setShowAndroidModal(false)}
      />
    </div>
  );
}
