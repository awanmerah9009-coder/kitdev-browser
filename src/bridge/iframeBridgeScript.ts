export function getIframeBridgeScript(tabId: string, pageUrl: string): string {
  const safeTabId = JSON.stringify(tabId);
  const safeUrl = JSON.stringify(pageUrl);

  return `
<script>
(function() {
  if (window.__kitedevBridgeReady) return;
  window.__kitedevBridgeReady = true;

  var TAB_ID = ${safeTabId};
  var PAGE_URL = ${safeUrl};
  var pickerEnabled = false;
  var highlightEl = null;

  function post(type, payload) {
    try {
      window.parent.postMessage({ source: 'kitedev-bridge', tabId: TAB_ID, type: type, payload: payload }, '*');
    } catch (_) {}
  }

  function formatArg(val) {
    try {
      if (typeof val === 'string') return val;
      if (val instanceof Error) return val.stack || val.message;
      if (val === undefined) return 'undefined';
      if (val === null) return 'null';
      return JSON.stringify(val);
    } catch (e) {
      return String(val);
    }
  }

  ['log', 'info', 'warn', 'error'].forEach(function(level) {
    var orig = console[level];
    console[level] = function() {
      var args = Array.prototype.slice.call(arguments);
      post('console', {
        level: level,
        message: args.map(formatArg).join(' '),
        timestamp: new Date().toLocaleTimeString([], { hour12: false })
      });
      if (orig) return orig.apply(console, args);
    };
  });

  window.addEventListener('error', function(e) {
    post('console', {
      level: 'error',
      message: (e.message || 'Runtime Error') + (e.lineno ? ' (line ' + e.lineno + ')' : ''),
      timestamp: new Date().toLocaleTimeString([], { hour12: false })
    });
  });

  window.addEventListener('unhandledrejection', function(e) {
    post('console', {
      level: 'error',
      message: 'Unhandled Promise Rejection: ' + formatArg(e.reason),
      timestamp: new Date().toLocaleTimeString([], { hour12: false })
    });
  });

  if (window.fetch) {
    var origFetch = window.fetch;
    window.fetch = function(input, init) {
      var start = performance.now();
      var url = typeof input === 'string' ? input : (input && input.url) || '';
      var method = ((init && init.method) || 'GET').toUpperCase();
      return origFetch.apply(this, arguments).then(function(res) {
        post('network', {
          method: method,
          url: url,
          status: res.status,
          durationMs: Math.round(performance.now() - start),
          type: 'fetch'
        });
        return res;
      }).catch(function(err) {
        post('network', {
          method: method,
          url: url,
          status: 'ERR',
          durationMs: Math.round(performance.now() - start),
          type: 'fetch'
        });
        throw err;
      });
    };
  }

  if (window.XMLHttpRequest) {
    var OrigXHR = window.XMLHttpRequest;
    var origOpen = OrigXHR.prototype.open;
    var origSend = OrigXHR.prototype.send;
    OrigXHR.prototype.open = function(method, url) {
      this.__kdMethod = (method || 'GET').toUpperCase();
      this.__kdUrl = url || '';
      return origOpen.apply(this, arguments);
    };
    OrigXHR.prototype.send = function() {
      var xhr = this;
      var start = performance.now();
      xhr.addEventListener('loadend', function() {
        post('network', {
          method: xhr.__kdMethod || 'GET',
          url: xhr.__kdUrl || '',
          status: xhr.status || 0,
          durationMs: Math.round(performance.now() - start),
          type: 'xhr'
        });
      });
      return origSend.apply(this, arguments);
    };
  }

  function serializeNode(el, depth) {
    if (!el || depth > 5) return null;
    var attrs = [];
    if (el.attributes) {
      for (var i = 0; i < el.attributes.length && i < 6; i++) {
        var a = el.attributes[i];
        attrs.push({ name: a.name, value: String(a.value).slice(0, 60) });
      }
    }
    var children = [];
    if (el.children) {
      for (var j = 0; j < el.children.length && j < 25; j++) {
        var child = serializeNode(el.children[j], depth + 1);
        if (child) children.push(child);
      }
    }
    var directText = '';
    if (el.childNodes && el.childNodes.length === 1 && el.childNodes[0].nodeType === 3) {
      directText = (el.childNodes[0].textContent || '').trim().slice(0, 80);
    }
    return {
      tag: el.tagName ? el.tagName.toLowerCase() : 'node',
      id: el.id || '',
      className: typeof el.className === 'string' ? el.className.trim() : '',
      text: directText,
      attrs: attrs,
      children: children
    };
  }

  function collectStorage() {
    var entries = [];
    try {
      for (var i = 0; i < window.localStorage.length; i++) {
        var lk = window.localStorage.key(i);
        if (lk !== null) entries.push({ scope: 'localStorage', key: lk, value: window.localStorage.getItem(lk) || '' });
      }
    } catch (_) {}
    try {
      for (var j = 0; j < window.sessionStorage.length; j++) {
        var sk = window.sessionStorage.key(j);
        if (sk !== null) entries.push({ scope: 'sessionStorage', key: sk, value: window.sessionStorage.getItem(sk) || '' });
      }
    } catch (_) {}
    try {
      if (document.cookie) {
        document.cookie.split(';').forEach(function(pair) {
          var idx = pair.indexOf('=');
          if (idx > 0) {
            entries.push({
              scope: 'cookie',
              key: pair.slice(0, idx).trim(),
              value: pair.slice(idx + 1).trim()
            });
          }
        });
      }
    } catch (_) {}
    return entries;
  }

  function sendSnapshots() {
    post('dom', { tree: serializeNode(document.documentElement, 0) });
    post('storage', { items: collectStorage() });
    post('meta', { title: document.title || PAGE_URL, url: PAGE_URL });
  }

  // Intercept link clicks to route navigation through parent tab history
  document.addEventListener('click', function(e) {
    if (pickerEnabled) {
      e.preventDefault();
      e.stopPropagation();
      var target = e.target;
      if (target && target.tagName) {
        pickerEnabled = false;
        if (highlightEl) highlightEl.style.outline = '';
        post('picked', {
          tag: target.tagName.toLowerCase(),
          id: target.id || '',
          className: typeof target.className === 'string' ? target.className : '',
          text: (target.textContent || '').trim().slice(0, 100),
          html: (target.outerHTML || '').slice(0, 300)
        });
      }
      return;
    }

    var anchor = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    if (anchor) {
      var href = anchor.getAttribute('href') || '';
      if (href && !href.startsWith('#') && !href.startsWith('javascript:')) {
        e.preventDefault();
        try {
          var resolved = new URL(href, PAGE_URL).toString();
          post('navigate', { url: resolved });
        } catch (_) {}
      }
    }
  }, true);

  document.addEventListener('mouseover', function(e) {
    if (!pickerEnabled) return;
    if (highlightEl && highlightEl !== e.target) {
      highlightEl.style.outline = '';
    }
    highlightEl = e.target;
    if (highlightEl && highlightEl.style) {
      highlightEl.style.outline = '2px dashed #3B82F6';
    }
  }, true);

  window.addEventListener('message', function(event) {
    var data = event.data;
    if (!data || data.source !== 'kitedev-host' || data.tabId !== TAB_ID) return;

    if (data.type === 'request-snapshot') {
      sendSnapshots();
    } else if (data.type === 'toggle-picker') {
      pickerEnabled = Boolean(data.enabled);
      if (!pickerEnabled && highlightEl) {
        highlightEl.style.outline = '';
        highlightEl = null;
      }
    } else if (data.type === 'eval' || data.type === 'automation') {
      var reqId = data.requestId;
      var code = data.code || '';
      var start = performance.now();
      try {
        var result;
        if (data.type === 'automation') {
          var asyncFn = new Function('return (async function() {\n' + code + '\n})();');
          result = asyncFn();
        } else {
          result = (0, eval)(code);
        }
        Promise.resolve(result).then(function(resolved) {
          var durationMs = Math.round(performance.now() - start);
          var formatted = formatArg(resolved);
          post('eval-result', {
            requestId: reqId,
            kind: data.type,
            ok: true,
            output: formatted,
            durationMs: durationMs
          });
          sendSnapshots();
        }).catch(function(err) {
          post('eval-result', {
            requestId: reqId,
            kind: data.type,
            ok: false,
            output: err && err.message ? err.message : String(err),
            durationMs: Math.round(performance.now() - start)
          });
        });
      } catch (err) {
        post('eval-result', {
          requestId: reqId,
          kind: data.type,
          ok: false,
          output: err && err.message ? err.message : String(err),
          durationMs: Math.round(performance.now() - start)
        });
      }
    }
  });

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', sendSnapshots);
  } else {
    setTimeout(sendSnapshots, 80);
  }
})();
</script>
`;
}
