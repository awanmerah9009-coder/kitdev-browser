package com.kitedev.browser.bridge

import android.webkit.JavascriptInterface

class DevToolsBridge(
    private val tabId: String,
    private val onUrlChanged: (tabId: String, url: String, title: String) -> Unit,
    private val onConsole: (tabId: String, level: String, message: String) -> Unit,
    private val onNetworkEvent: (tabId: String, jsonEvent: String) -> Unit,
    private val onWsMessage: (tabId: String, requestKey: String, direction: String, data: String) -> Unit,
    private val onDomSnapshot: (tabId: String, jsonTree: String) -> Unit,
    private val onElementInspected: (tabId: String, jsonElement: String) -> Unit,
    private val onSourcesSnapshot: (tabId: String, jsonSources: String) -> Unit,
    private val onStorageSnapshot: (tabId: String, jsonStorage: String) -> Unit,
    private val onAppInfoSnapshot: (tabId: String, jsonInfo: String) -> Unit
) {

    @JavascriptInterface
    fun notifyUrlChange(url: String, title: String) {
        onUrlChanged(tabId, url, title)
    }

    @JavascriptInterface
    fun logConsole(level: String, message: String) {
        onConsole(tabId, level, message)
    }

    @JavascriptInterface
    fun reportNetwork(jsonEvent: String) {
        onNetworkEvent(tabId, jsonEvent)
    }

    @JavascriptInterface
    fun reportWsMessage(requestKey: String, direction: String, data: String) {
        onWsMessage(tabId, requestKey, direction, data)
    }

    @JavascriptInterface
    fun reportDom(jsonTree: String) {
        onDomSnapshot(tabId, jsonTree)
    }

    @JavascriptInterface
    fun reportInspectedElement(jsonElement: String) {
        onElementInspected(tabId, jsonElement)
    }

    @JavascriptInterface
    fun reportSources(jsonSources: String) {
        onSourcesSnapshot(tabId, jsonSources)
    }

    @JavascriptInterface
    fun reportStorage(jsonStorage: String) {
        onStorageSnapshot(tabId, jsonStorage)
    }

    @JavascriptInterface
    fun reportAppInfo(jsonInfo: String) {
        onAppInfoSnapshot(tabId, jsonInfo)
    }

    companion object {
        const val BRIDGE_NAME = "KiteDevBridge"

        val INJECT_HOOK_SCRIPT: String = """
            (function() {
              if (window.__kitedevHooked) return;
              window.__kitedevHooked = true;
              var B = window.$BRIDGE_NAME;
              if (!B) return;

              function safeStr(val, maxLen) {
                var limit = maxLen || 4000;
                try {
                  if (val === undefined) return 'undefined';
                  if (val === null) return 'null';
                  if (typeof val === 'string') return val.slice(0, limit);
                  if (val instanceof Error) return (val.stack || val.message || String(val)).slice(0, limit);
                  return JSON.stringify(val, null, 2).slice(0, limit);
                } catch (e) {
                  return String(val).slice(0, limit);
                }
              }

              // 1. SPA History & URL change tracking (React Router, Next.js, Instagram, etc.)
              var lastReportedUrl = location.href;
              function emitUrl(reason) {
                var current = location.href;
                if (current !== lastReportedUrl || reason === 'init') {
                  lastReportedUrl = current;
                  try { B.notifyUrlChange(current, document.title || ''); } catch (_) {}
                }
              }

              var origPush = history.pushState;
              history.pushState = function() {
                var ret = origPush.apply(this, arguments);
                setTimeout(function() { emitUrl('pushState'); }, 15);
                return ret;
              };

              var origReplace = history.replaceState;
              history.replaceState = function() {
                var ret = origReplace.apply(this, arguments);
                setTimeout(function() { emitUrl('replaceState'); }, 15);
                return ret;
              };

              window.addEventListener('popstate', function() { emitUrl('popstate'); });
              window.addEventListener('hashchange', function() { emitUrl('hashchange'); });

              // Polling fallback for frameworks replacing URL subtly
              setInterval(function() {
                if (location.href !== lastReportedUrl) emitUrl('poll');
              }, 500);

              // 2. Console hooks
              ['log', 'info', 'warn', 'error'].forEach(function(fn) {
                var orig = console[fn];
                console[fn] = function() {
                  try {
                    var msg = Array.prototype.slice.call(arguments).map(function(a) { return safeStr(a, 2000); }).join(' ');
                    B.logConsole(fn.toUpperCase(), msg);
                  } catch (_) {}
                  if (orig) return orig.apply(console, arguments);
                };
              });

              window.addEventListener('error', function(e) {
                try {
                  B.logConsole('ERROR', (e.message || 'Script error') + (e.filename ? ' (' + e.filename + ':' + e.lineno + ')' : ''));
                } catch (_) {}
              });

              window.addEventListener('unhandledrejection', function(e) {
                try { B.logConsole('ERROR', 'Unhandled Promise: ' + safeStr(e.reason, 1000)); } catch (_) {}
              });

              // 3. Fetch hook (headers, payload, response headers, response preview)
              function headersToObj(h) {
                var out = {};
                if (!h) return out;
                try {
                  if (typeof h.forEach === 'function') {
                    h.forEach(function(v, k) { out[k] = String(v); });
                  } else if (Array.isArray(h)) {
                    h.forEach(function(pair) { if (pair && pair.length >= 2) out[pair[0]] = String(pair[1]); });
                  } else if (typeof h === 'object') {
                    Object.keys(h).forEach(function(k) { out[k] = String(h[k]); });
                  }
                } catch (_) {}
                return out;
              }

              if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function(input, init) {
                  var start = Date.now();
                  var url = typeof input === 'string' ? input : (input && input.url) || '';
                  var method = ((init && init.method) || (input && input.method) || 'GET').toUpperCase();
                  var reqHeaders = headersToObj((init && init.headers) || (input && input.headers));
                  var reqPayload = '';
                  try {
                    if (init && init.body !== undefined && init.body !== null) {
                      reqPayload = typeof init.body === 'string' ? init.body.slice(0, 6000) : '[Binary / FormData]';
                    }
                  } catch (_) {}

                  return origFetch.apply(this, arguments).then(function(res) {
                    var resHeaders = headersToObj(res.headers);
                    var duration = Date.now() - start;
                    try {
                      var cloned = res.clone();
                      cloned.text().then(function(bodyText) {
                        B.reportNetwork(JSON.stringify({
                          requestKey: 'f_' + start + '_' + Math.random().toString(36).slice(2, 6),
                          method: method,
                          url: url,
                          status: String(res.status),
                          durationMs: duration,
                          type: 'fetch',
                          sizeBytes: bodyText ? bodyText.length : 0,
                          requestHeaders: reqHeaders,
                          responseHeaders: resHeaders,
                          requestPayload: reqPayload,
                          responsePreview: (bodyText || '').slice(0, 8000)
                        }));
                      }).catch(function() {
                        B.reportNetwork(JSON.stringify({
                          requestKey: 'f_' + start,
                          method: method,
                          url: url,
                          status: String(res.status),
                          durationMs: duration,
                          type: 'fetch',
                          requestHeaders: reqHeaders,
                          responseHeaders: resHeaders,
                          requestPayload: reqPayload,
                          responsePreview: '[Opaque / Non-text response]'
                        }));
                      });
                    } catch (_) {}
                    return res;
                  }).catch(function(err) {
                    B.reportNetwork(JSON.stringify({
                      requestKey: 'f_err_' + start,
                      method: method,
                      url: url,
                      status: 'ERR',
                      durationMs: Date.now() - start,
                      type: 'fetch',
                      requestHeaders: reqHeaders,
                      requestPayload: reqPayload,
                      responsePreview: err && err.message ? err.message : 'Network error'
                    }));
                    throw err;
                  });
                };
              }

              // 4. XMLHttpRequest hook
              var OrigXHR = window.XMLHttpRequest;
              if (OrigXHR) {
                var origOpen = OrigXHR.prototype.open;
                var origSend = OrigXHR.prototype.send;
                var origSetHeader = OrigXHR.prototype.setRequestHeader;

                OrigXHR.prototype.open = function(method, url) {
                  this.__kdMethod = (method || 'GET').toUpperCase();
                  this.__kdUrl = url || '';
                  this.__kdReqHeaders = {};
                  return origOpen.apply(this, arguments);
                };

                OrigXHR.prototype.setRequestHeader = function(k, v) {
                  try {
                    if (!this.__kdReqHeaders) this.__kdReqHeaders = {};
                    this.__kdReqHeaders[k] = String(v);
                  } catch (_) {}
                  return origSetHeader.apply(this, arguments);
                };

                OrigXHR.prototype.send = function(body) {
                  var xhr = this;
                  var start = Date.now();
                  var payload = '';
                  try {
                    if (body !== undefined && body !== null) {
                      payload = typeof body === 'string' ? body.slice(0, 6000) : '[Binary / FormData]';
                    }
                  } catch (_) {}

                  xhr.addEventListener('loadend', function() {
                    try {
                      var rawResHeaders = xhr.getAllResponseHeaders ? xhr.getAllResponseHeaders() : '';
                      var resHeadersObj = {};
                      rawResHeaders.trim().split(/[\r\n]+/).forEach(function(line) {
                        var idx = line.indexOf(':');
                        if (idx > 0) resHeadersObj[line.slice(0, idx).trim()] = line.slice(idx + 1).trim();
                      });
                      var respText = '';
                      try {
                        if (!xhr.responseType || xhr.responseType === '' || xhr.responseType === 'text') {
                          respText = (xhr.responseText || '').slice(0, 8000);
                        } else {
                          respText = '[ResponseType: ' + xhr.responseType + ']';
                        }
                      } catch (_) {}

                      B.reportNetwork(JSON.stringify({
                        requestKey: 'x_' + start + '_' + Math.random().toString(36).slice(2, 6),
                        method: xhr.__kdMethod || 'GET',
                        url: xhr.__kdUrl || '',
                        status: String(xhr.status || 0),
                        durationMs: Date.now() - start,
                        type: 'xhr',
                        sizeBytes: respText.length,
                        requestHeaders: xhr.__kdReqHeaders || {},
                        responseHeaders: resHeadersObj,
                        requestPayload: payload,
                        responsePreview: respText
                      }));
                    } catch (_) {}
                  });
                  return origSend.apply(this, arguments);
                };
              }

              // 5. WebSocket hook (connections + sent/received frames)
              if (window.WebSocket) {
                var OrigWS = window.WebSocket;
                window.WebSocket = function(url, protocols) {
                  var ws = protocols !== undefined ? new OrigWS(url, protocols) : new OrigWS(url);
                  var wsKey = 'ws_' + Date.now() + '_' + Math.random().toString(36).slice(2, 6);
                  var wsStart = Date.now();
                  try {
                    B.reportNetwork(JSON.stringify({
                      requestKey: wsKey,
                      method: 'WS',
                      url: String(url),
                      status: 'CONNECTING',
                      durationMs: 0,
                      type: 'ws',
                      requestHeaders: { protocols: protocols ? String(protocols) : 'default' }
                    }));
                  } catch (_) {}

                  ws.addEventListener('open', function() {
                    try {
                      B.reportNetwork(JSON.stringify({
                        requestKey: wsKey,
                        method: 'WS',
                        url: String(url),
                        status: '101 OPEN',
                        durationMs: Date.now() - wsStart,
                        type: 'ws'
                      }));
                    } catch (_) {}
                  });

                  ws.addEventListener('message', function(ev) {
                    try {
                      var dataStr = typeof ev.data === 'string' ? ev.data.slice(0, 4000) : '[Binary Frame]';
                      B.reportWsMessage(wsKey, 'IN', dataStr);
                    } catch (_) {}
                  });

                  ws.addEventListener('close', function(ev) {
                    try {
                      B.reportNetwork(JSON.stringify({
                        requestKey: wsKey,
                        method: 'WS',
                        url: String(url),
                        status: 'CLOSED (' + ev.code + ')',
                        durationMs: Date.now() - wsStart,
                        type: 'ws'
                      }));
                    } catch (_) {}
                  });

                  var origWsSend = ws.send.bind(ws);
                  ws.send = function(data) {
                    try {
                      var outStr = typeof data === 'string' ? data.slice(0, 4000) : '[Binary Frame]';
                      B.reportWsMessage(wsKey, 'OUT', outStr);
                    } catch (_) {}
                    return origWsSend(data);
                  };

                  return ws;
                };
                window.WebSocket.prototype = OrigWS.prototype;
                window.WebSocket.CONNECTING = OrigWS.CONNECTING;
                window.WebSocket.OPEN = OrigWS.OPEN;
                window.WebSocket.CLOSING = OrigWS.CLOSING;
                window.WebSocket.CLOSED = OrigWS.CLOSED;
              }

              // 6. Live DOM serializer + MutationObserver (so React/SPA hydrated DOM updates live!)
              function serializeDom(el, path, depth) {
                if (!el || depth > 14) return null;
                var tag = el.tagName ? el.tagName.toLowerCase() : 'node';
                var attrs = [];
                if (el.attributes) {
                  for (var i = 0; i < el.attributes.length && i < 12; i++) {
                    var a = el.attributes[i];
                    attrs.push([a.name, String(a.value).slice(0, 140)]);
                  }
                }
                var textPreview = '';
                if (el.childNodes) {
                  for (var k = 0; k < el.childNodes.length; k++) {
                    if (el.childNodes[k].nodeType === 3) {
                      var t = (el.childNodes[k].textContent || '').trim();
                      if (t) { textPreview = t.slice(0, 120); break; }
                    }
                  }
                }
                var children = [];
                if (el.children && tag !== 'svg' && tag !== 'script' && tag !== 'style') {
                  var limit = Math.min(el.children.length, 45);
                  for (var c = 0; c < limit; c++) {
                    var childNode = serializeDom(el.children[c], path + '/' + c, depth + 1);
                    if (childNode) children.push(childNode);
                  }
                }
                return {
                  path: path,
                  tag: tag,
                  id: el.id || '',
                  cls: typeof el.className === 'string' ? el.className : '',
                  attrs: attrs,
                  text: textPreview,
                  children: children
                };
              }

              window.__kitedevPushDom = function() {
                try {
                  if (!document.documentElement) return;
                  var tree = serializeDom(document.documentElement, '0', 0);
                  B.reportDom(JSON.stringify(tree));
                } catch (_) {}
              };

              window.__kitedevInspectPath = function(pathStr) {
                try {
                  var parts = pathStr.split('/').slice(1);
                  var cur = document.documentElement;
                  for (var i = 0; i < parts.length; i++) {
                    var idx = parseInt(parts[i], 10);
                    if (!cur || !cur.children || !cur.children[idx]) { cur = null; break; }
                    cur = cur.children[idx];
                  }
                  if (!cur) return;
                  var cs = window.getComputedStyle(cur);
                  var attrs = [];
                  for (var j = 0; j < cur.attributes.length; j++) {
                    attrs.push([cur.attributes[j].name, String(cur.attributes[j].value)]);
                  }
                  B.reportInspectedElement(JSON.stringify({
                    path: pathStr,
                    tag: cur.tagName.toLowerCase(),
                    id: cur.id || '',
                    cls: typeof cur.className === 'string' ? cur.className : '',
                    attrs: attrs,
                    outerHtml: (cur.outerHTML || '').slice(0, 3000),
                    styles: {
                      display: cs.display,
                      position: cs.position,
                      width: cs.width,
                      height: cs.height,
                      color: cs.color,
                      backgroundColor: cs.backgroundColor,
                      fontSize: cs.fontSize,
                      padding: cs.padding,
                      margin: cs.margin
                    }
                  }));
                } catch (_) {}
              };

              // Element Picker mode
              window.__kitedevPicker = false;
              var kdHighlight = null;
              document.addEventListener('click', function(e) {
                if (!window.__kitedevPicker) return;
                e.preventDefault();
                e.stopPropagation();
                window.__kitedevPicker = false;
                if (kdHighlight) kdHighlight.style.outline = '';
                var el = e.target;
                if (!el || !el.tagName) return;
                // Compute path from documentElement
                var indices = [];
                var ptr = el;
                while (ptr && ptr !== document.documentElement && ptr.parentElement) {
                  var parent = ptr.parentElement;
                  var idx = Array.prototype.indexOf.call(parent.children, ptr);
                  indices.unshift(idx);
                  ptr = parent;
                }
                var pStr = '0' + (indices.length ? '/' + indices.join('/') : '');
                window.__kitedevInspectPath(pStr);
              }, true);

              document.addEventListener('mouseover', function(e) {
                if (!window.__kitedevPicker) return;
                if (kdHighlight && kdHighlight !== e.target) kdHighlight.style.outline = '';
                kdHighlight = e.target;
                if (kdHighlight && kdHighlight.style) kdHighlight.style.outline = '2px dashed #3B82F6';
              }, true);

              // MutationObserver for live DOM updates (debounced)
              var domTimer = null;
              window.__kitedevObserveDom = function(enabled) {
                window.__kitedevDomLive = Boolean(enabled);
                if (enabled) window.__kitedevPushDom();
              };

              try {
                var mo = new MutationObserver(function() {
                  if (!window.__kitedevDomLive) return;
                  if (domTimer) clearTimeout(domTimer);
                  domTimer = setTimeout(function() {
                    window.__kitedevPushDom();
                  }, 550);
                });
                if (document.documentElement) {
                  mo.observe(document.documentElement, { childList: true, subtree: true, attributes: true });
                }
              } catch (_) {}

              // 7. Sources & Application snapshot helpers
              window.__kitedevPushSources = function() {
                try {
                  var items = [];
                  items.push({
                    kind: 'HTML',
                    label: location.pathname || '/',
                    url: location.href,
                    inlineContent: (document.documentElement.outerHTML || '').slice(0, 20000)
                  });
                  Array.prototype.forEach.call(document.querySelectorAll('script'), function(s, idx) {
                    if (s.src) {
                      items.push({ kind: 'Script', label: s.src.split('/').pop().split('?')[0] || ('script-' + idx), url: s.src, inlineContent: '' });
                    } else if (s.textContent && s.textContent.trim()) {
                      items.push({ kind: 'Inline Script', label: 'inline-script-' + (idx + 1) + '.js', url: location.href, inlineContent: s.textContent.slice(0, 12000) });
                    }
                  });
                  Array.prototype.forEach.call(document.querySelectorAll('link[rel="stylesheet"]'), function(l, idx) {
                    if (l.href) {
                      items.push({ kind: 'Stylesheet', label: l.href.split('/').pop().split('?')[0] || ('style-' + idx + '.css'), url: l.href, inlineContent: '' });
                    }
                  });
                  B.reportSources(JSON.stringify(items));
                } catch (_) {}
              };

              window.__kitedevPushStorageAndApp = function() {
                try {
                  var entries = [];
                  try {
                    for (var i = 0; i < localStorage.length; i++) {
                      var lk = localStorage.key(i);
                      entries.push({ scope: 'localStorage', key: lk, value: localStorage.getItem(lk) || '' });
                    }
                  } catch (_) {}
                  try {
                    for (var j = 0; j < sessionStorage.length; j++) {
                      var sk = sessionStorage.key(j);
                      entries.push({ scope: 'sessionStorage', key: sk, value: sessionStorage.getItem(sk) || '' });
                    }
                  } catch (_) {}
                  if (document.cookie) {
                    document.cookie.split(';').forEach(function(pair) {
                      var idx = pair.indexOf('=');
                      if (idx > 0) {
                        entries.push({ scope: 'cookie', key: pair.slice(0, idx).trim(), value: pair.slice(idx + 1).trim() });
                      }
                    });
                  }
                  B.reportStorage(JSON.stringify(entries));

                  var info = {
                    origin: location.origin || '',
                    userAgent: navigator.userAgent || '',
                    title: document.title || '',
                    serviceWorkers: 0,
                    cacheNames: []
                  };
                  if (navigator.serviceWorker && navigator.serviceWorker.getRegistrations) {
                    navigator.serviceWorker.getRegistrations().then(function(regs) {
                      info.serviceWorkers = regs.length;
                      if (window.caches && caches.keys) {
                        return caches.keys().then(function(keys) {
                          info.cacheNames = keys;
                          B.reportAppInfo(JSON.stringify(info));
                        });
                      }
                      B.reportAppInfo(JSON.stringify(info));
                    }).catch(function() { B.reportAppInfo(JSON.stringify(info)); });
                  } else {
                    B.reportAppInfo(JSON.stringify(info));
                  }
                } catch (_) {}
              };
            })();
        """.trimIndent()
    }
}
