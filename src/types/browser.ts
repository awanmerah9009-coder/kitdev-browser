export type ConsoleLevel = 'log' | 'info' | 'warn' | 'error' | 'result';

export type DevToolsSection = 'console' | 'elements' | 'network' | 'storage';

export interface BrowserTab {
  id: string;
  title: string;
  url: string;
  history: string[];
  historyIndex: number;
  reloadKey: number;
  isLoading: boolean;
}

export interface ConsoleEntry {
  id: string;
  level: ConsoleLevel;
  message: string;
  timestamp: string;
}

export interface NetworkEntry {
  id: string;
  method: string;
  url: string;
  status: string | number;
  durationMs: number;
  type: string;
  timestamp: string;
}

export interface DomNode {
  tag: string;
  id: string;
  className: string;
  text: string;
  attrs: Array<{ name: string; value: string }>;
  children: DomNode[];
}

export interface PickedElementInfo {
  tag: string;
  id: string;
  className: string;
  text: string;
  html: string;
}

export interface StorageEntry {
  scope: 'localStorage' | 'sessionStorage' | 'cookie';
  key: string;
  value: string;
}

export interface AutomationScript {
  id: string;
  name: string;
  description: string;
  code: string;
  isBuiltIn?: boolean;
}

export interface AndroidSourceFile {
  path: string;
  content: string;
}
