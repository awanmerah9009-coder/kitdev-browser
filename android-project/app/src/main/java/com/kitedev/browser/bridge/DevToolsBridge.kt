package com.kitedev.browser.bridge

import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject

class DevToolsBridge(
    private val tabId: String,
    private val onConsole: (tabId: String, level: String, message: String) -> Unit,
    private val onNetwork: (tabId: String, method: String, url: String, status: String, durationMs: Long, type: String) -> Unit,
    private val onDomSnapshot: (tabId: String, jsonTree: String) -> Unit,
    private val onStorageSnapshot: (tabId: String, jsonStorage: String) -> Unit
) {

    @JavascriptInterface
    fun logConsole(level: String, message: String) {
        onConsole(tabId, level, message)
    }

    @JavascriptInterface
    fun logNetwork(method: String, url: String, status: String, durationMs: Long, type: String) {
        onNetwork(tabId, method, url, status, durationMs, type)
    }

    @JavascriptInterface
    fun reportDom(jsonTree: String) {
        onDomSnapshot(tabId, jsonTree)
    }

    @JavascriptInterface
    fun reportStorage(jsonStorage: String) {
        onStorageSnapshot(tabId, jsonStorage)
    }

    companion object {
        const val BRIDGE_NAME = "KiteDevBridge"

        val INJECT_HOOK_SCRIPT: String = """
            (function() {
              if (window.__kitedevHooked) return;
              window.__kitedevHooked = true;

              function safeString(val) {
                try {
                  if (typeof val === 'string') return val;
                  if (val instanceof Error) return val.stack || val.message;
                  return JSON.stringify(val);
                } catch (e) {
                  return String(val);
                }
              }

              ['log', 'info', 'warn', 'error'].forEach(function(fn) {
                var orig = console[fn];
                console[fn] = function() {
                  try {
                    var msg = Array.prototype.slice.call(arguments).map(safeString).join(' ');
                    if (window.$BRIDGE_NAME) {
                      window.$BRIDGE_NAME.logConsole(fn.toUpperCase(), msg);
                    }
                  } catch (_) {}
                  return orig.apply(console, arguments);
                };
              });

              window.addEventListener('error', function(e) {
                if (window.$BRIDGE_NAME) {
                  window.$BRIDGE_NAME.logConsole('ERROR', e.message + ' (' + (e.filename || '') + ':' + (e.lineno || 0) + ')');
                }
              });

              if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function(input, init) {
                  var start = Date.now();
                  var url = typeof input === 'string' ? input : (input && input.url) || '';
                  var method = (init && init.method) || 'GET';
                  return origFetch.apply(this, arguments).then(function(res) {
                    if (window.$BRIDGE_NAME) {
                      window.$BRIDGE_NAME.logNetwork(method.toUpperCase(), url, String(res.status), Date.now() - start, 'fetch');
                    }
                    return res;
                  }).catch(function(err) {
                    if (window.$BRIDGE_NAME) {
                      window.$BRIDGE_NAME.logNetwork(method.toUpperCase(), url, 'ERR', Date.now() - start, 'fetch');
                    }
                    throw err;
                  });
                };
              }

              var OrigXHR = window.XMLHttpRequest;
              if (OrigXHR) {
                var origOpen = OrigXHR.prototype.open;
                var origSend = OrigXHR.prototype.send;
                OrigXHR.prototype.open = function(method, url) {
                  this.__kdMethod = (method || 'GET').toUpperCase();
                  this.__kdUrl = url || '';
                  return origOpen.apply(this, arguments);
                };
                OrigXHR.prototype.send = function() {
                  var xhr = this;
                  var start = Date.now();
                  xhr.addEventListener('loadend', function() {
                    if (window.$BRIDGE_NAME) {
                      window.$BRIDGE_NAME.logNetwork(xhr.__kdMethod || 'GET', xhr.__kdUrl || '', String(xhr.status || 0), Date.now() - start, 'xhr');
                    }
                  });
                  return origSend.apply(this, arguments);
                };
              }
            })();
        """.trimIndent()

        val INSPECT_DOM_SCRIPT: String = """
            (function() {
              function serialize(el, depth) {
                if (!el || depth > 4) return null;
                var children = [];
                for (var i = 0; i < el.children.length && i < 20; i++) {
                  var childNode = serialize(el.children[i], depth + 1);
                  if (childNode) children.push(childNode);
                }
                return {
                  tag: el.tagName ? el.tagName.toLowerCase() : 'node',
                  id: el.id || '',
                  cls: typeof el.className === 'string' ? el.className : '',
                  text: (el.childNodes.length === 1 && el.childNodes[0].nodeType === 3)
                    ? el.textContent.trim().slice(0, 80) : '',
                  children: children
                };
              }
              var tree = serialize(document.documentElement, 0);
              if (window.$BRIDGE_NAME) {
                window.$BRIDGE_NAME.reportDom(JSON.stringify(tree));
              }
            })();
        """.trimIndent()

        val INSPECT_STORAGE_SCRIPT: String = """
            (function() {
              var items = [];
              try {
                for (var i = 0; i < localStorage.length; i++) {
                  var k = localStorage.key(i);
                  items.push({ scope: 'localStorage', key: k, value: localStorage.getItem(k) || '' });
                }
              } catch (_) {}
              try {
                for (var j = 0; j < sessionStorage.length; j++) {
                  var sk = sessionStorage.key(j);
                  items.push({ scope: 'sessionStorage', key: sk, value: sessionStorage.getItem(sk) || '' });
                }
              } catch (_) {}
              if (document.cookie) {
                document.cookie.split(';').forEach(function(pair) {
                  var parts = pair.trim().split('=');
                  if (parts[0]) {
                    items.push({ scope: 'cookie', key: parts[0], value: parts.slice(1).join('=') });
                  }
                });
              }
              if (window.$BRIDGE_NAME) {
                window.$BRIDGE_NAME.reportStorage(JSON.stringify(items));
              }
            })();
        """.trimIndent()
    }
}
