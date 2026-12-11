package com.kitedev.browser.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.kitedev.browser.bridge.DevToolsBridge
import com.kitedev.browser.model.AppEnvironmentInfo
import com.kitedev.browser.model.ApplicationSubTab
import com.kitedev.browser.model.AutomationSnippet
import com.kitedev.browser.model.BrowserTab
import com.kitedev.browser.model.ConsoleEntry
import com.kitedev.browser.model.ConsoleLevel
import com.kitedev.browser.model.DevToolsSection
import com.kitedev.browser.model.DomNode
import com.kitedev.browser.model.InspectedElement
import com.kitedev.browser.model.NetworkEntry
import com.kitedev.browser.model.NetworkFilter
import com.kitedev.browser.model.SourceAsset
import com.kitedev.browser.model.StorageEntry
import com.kitedev.browser.model.WsMessage
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

class BrowserViewModel : ViewModel() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newCachedThreadPool()
    private val webViews = mutableMapOf<String, WebView>()
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private fun nowTime(): String = LocalTime.now().format(timeFormatter)

    val tabs = mutableStateListOf<BrowserTab>()
    var activeTabId by mutableStateOf("")
        private set

    var urlInput by mutableStateOf("https://example.com")
    var isUrlBarFocused by mutableStateOf(false)

    var isDevToolsOpen by mutableStateOf(false)
    var activeDevToolsSection by mutableStateOf(DevToolsSection.ELEMENTS)
    var devToolsWidthDp by mutableFloatStateOf(240f)

    var networkFilter by mutableStateOf(NetworkFilter.ALL)
    var selectedNetworkId by mutableStateOf<String?>(null)
    var appSubTab by mutableStateOf(ApplicationSubTab.LOCAL_STORAGE)

    var showTabSheet by mutableStateOf(false)
    var showAutomationDialog by mutableStateOf(false)

    val consoleLogs = mutableStateMapOf<String, MutableList<ConsoleEntry>>()
    val networkLogs = mutableStateMapOf<String, MutableList<NetworkEntry>>()
    val domTrees = mutableStateMapOf<String, DomNode?>()
    val inspectedElements = mutableStateMapOf<String, InspectedElement?>()
    val isPickerActive = mutableStateMapOf<String, Boolean>()
    val sourcesByTab = mutableStateMapOf<String, List<SourceAsset>>()
    var selectedSourceContent by mutableStateOf("")
    var selectedSourceTitle by mutableStateOf("")
    var isLoadingSource by mutableStateOf(false)

    val storageSnapshots = mutableStateMapOf<String, List<StorageEntry>>()
    val appInfoByTab = mutableStateMapOf<String, AppEnvironmentInfo>()

    var automationCode by mutableStateOf(DEFAULT_PRESETS.first().code)
    var automationOutput by mutableStateOf("")
    var isRunningAutomation by mutableStateOf(false)

    val presets: List<AutomationSnippet> = DEFAULT_PRESETS

    init {
        val initialTab = BrowserTab(title = "Example Domain", url = "https://example.com")
        tabs.add(initialTab)
        activeTabId = initialTab.id
        urlInput = initialTab.url
    }

    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(context: Context, tabId: String): WebView {
        webViews[tabId]?.let { return it }

        val tab = tabs.firstOrNull { it.id == tabId }
        val wv = WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                builtInZoomControls = true
                displayZoomControls = false
                loadWithOverviewMode = true
                useWideViewPort = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }

            addJavascriptInterface(
                DevToolsBridge(
                    tabId = tabId,
                    onUrlChanged = { id, newUrl, newTitle ->
                        mainHandler.post {
                            updateTab(id) {
                                it.copy(
                                    url = newUrl,
                                    title = newTitle.ifBlank { it.title },
                                    canGoBack = webViews[id]?.canGoBack() == true,
                                    canGoForward = webViews[id]?.canGoForward() == true
                                )
                            }
                            if (id == activeTabId && !isUrlBarFocused) {
                                urlInput = newUrl
                            }
                        }
                    },
                    onConsole = { id, level, msg ->
                        appendConsole(id, parseConsoleLevel(level), msg)
                    },
                    onNetworkEvent = { id, jsonEvent ->
                        handleNetworkBridgeEvent(id, jsonEvent)
                    },
                    onWsMessage = { id, requestKey, direction, data ->
                        appendWsFrame(id, requestKey, direction, data)
                    },
                    onDomSnapshot = { id, jsonTree ->
                        val parsed = parseDomNode(jsonTree)
                        mainHandler.post { domTrees[id] = parsed }
                    },
                    onElementInspected = { id, jsonEl ->
                        val parsed = parseInspectedElement(jsonEl)
                        mainHandler.post {
                            inspectedElements[id] = parsed
                            isPickerActive[id] = false
                            activeDevToolsSection = DevToolsSection.ELEMENTS
                            isDevToolsOpen = true
                        }
                    },
                    onSourcesSnapshot = { id, jsonSources ->
                        val parsed = parseSourcesList(jsonSources)
                        mainHandler.post { sourcesByTab[id] = parsed }
                    },
                    onStorageSnapshot = { id, jsonStorage ->
                        val parsed = parseStorageEntries(jsonStorage)
                        mainHandler.post { storageSnapshots[id] = parsed }
                    },
                    onAppInfoSnapshot = { id, jsonInfo ->
                        val parsed = parseAppInfo(jsonInfo)
                        mainHandler.post { appInfoByTab[id] = parsed }
                    }
                ),
                DevToolsBridge.BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val currentUrl = url ?: return
                    updateTab(tabId) {
                        it.copy(
                            url = currentUrl,
                            isLoading = true,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    if (tabId == activeTabId && !isUrlBarFocused) {
                        urlInput = currentUrl
                    }
                    view?.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    val updatedUrl = url ?: return
                    updateTab(tabId) {
                        it.copy(
                            url = updatedUrl,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    if (tabId == activeTabId && !isUrlBarFocused) {
                        urlInput = updatedUrl
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
                    if (isDevToolsOpen && tabId == activeTabId) {
                        view?.evaluateJavascript("window.__kitedevObserveDom && window.__kitedevObserveDom(true);", null)
                    }
                    updateTab(tabId) {
                        it.copy(
                            url = url ?: it.url,
                            title = view?.title?.takeIf { t -> t.isNotBlank() } ?: it.title,
                            isLoading = false,
                            progress = 100,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    if (tabId == activeTabId && !isUrlBarFocused && !url.isNullOrBlank()) {
                        urlInput = url
                    }
                    if (isDevToolsOpen && tabId == activeTabId) {
                        mainHandler.postDelayed({ refreshDevToolsSnapshots() }, 350)
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (request != null) {
                        val reqUrl = request.url.toString()
                        val resType = guessResourceType(reqUrl, request.isForMainFrame)
                        if (request.isForMainFrame || resType != "other") {
                            val headersMap = request.requestHeaders?.toMap() ?: emptyMap()
                            appendNetwork(
                                tabId,
                                NetworkEntry(
                                    method = request.method ?: "GET",
                                    url = reqUrl,
                                    status = if (request.isForMainFrame) "DOC" else "RES",
                                    durationMs = 0L,
                                    type = resType,
                                    requestHeaders = headersMap,
                                    timestamp = nowTime()
                                )
                            )
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    updateTab(tabId) { it.copy(progress = newProgress) }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    consoleMessage?.let {
                        val lvl = when (it.messageLevel()) {
                            ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                            ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                            ConsoleMessage.MessageLevel.TIP, ConsoleMessage.MessageLevel.LOG -> ConsoleLevel.LOG
                            else -> ConsoleLevel.INFO
                        }
                        appendConsole(tabId, lvl, it.message())
                    }
                    return true
                }
            }

            loadUrl(tab?.url ?: "https://example.com")
        }

        webViews[tabId] = wv
        return wv
    }

    fun navigateToInput(rawInput: String) {
        val target = normalizeUrlOrSearch(rawInput)
        urlInput = target
        selectedNetworkId = null
        inspectedElements[activeTabId] = null
        webViews[activeTabId]?.loadUrl(target)
    }

    fun goBack(): Boolean {
        val wv = webViews[activeTabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward() {
        val wv = webViews[activeTabId] ?: return
        if (wv.canGoForward()) wv.goForward()
    }

    fun reload() {
        val wv = webViews[activeTabId] ?: return
        if (activeTab?.isLoading == true) wv.stopLoading() else wv.reload()
    }

    fun createNewTab(initialUrl: String = "https://example.com") {
        val tab = BrowserTab(title = "New Tab", url = initialUrl)
        tabs.add(tab)
        selectTab(tab.id)
        showTabSheet = false
    }

    fun selectTab(tabId: String) {
        activeTabId = tabId
        urlInput = activeTab?.url ?: ""
        selectedNetworkId = null
        showTabSheet = false
        if (isDevToolsOpen) {
            refreshDevToolsSnapshots()
        }
    }

    fun closeTab(tabId: String) {
        if (tabs.size <= 1) {
            navigateToInput("https://example.com")
            return
        }
        val idx = tabs.indexOfFirst { it.id == tabId }
        tabs.removeAll { it.id == tabId }
        webViews.remove(tabId)?.destroy()
        consoleLogs.remove(tabId)
        networkLogs.remove(tabId)
        domTrees.remove(tabId)
        inspectedElements.remove(tabId)
        sourcesByTab.remove(tabId)
        storageSnapshots.remove(tabId)
        appInfoByTab.remove(tabId)

        if (activeTabId == tabId) {
            val nextIdx = (idx - 1).coerceAtLeast(0)
            selectTab(tabs[nextIdx].id)
        }
    }

    fun toggleDevTools() {
        isDevToolsOpen = !isDevToolsOpen
        val wv = webViews[activeTabId]
        wv?.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
        wv?.evaluateJavascript("window.__kitedevObserveDom && window.__kitedevObserveDom(${isDevToolsOpen});", null)
        if (isDevToolsOpen) {
            refreshDevToolsSnapshots()
        } else {
            isPickerActive[activeTabId] = false
            wv?.evaluateJavascript("window.__kitedevPicker = false;", null)
        }
    }

    fun closeDevTools() {
        isDevToolsOpen = false
        isPickerActive[activeTabId] = false
        val wv = webViews[activeTabId]
        wv?.evaluateJavascript("window.__kitedevPicker = false; window.__kitedevObserveDom && window.__kitedevObserveDom(false);", null)
    }

    fun resizeDevToolsBy(deltaDp: Float, maxWidthDp: Float) {
        val next = (devToolsWidthDp - deltaDp).coerceIn(180f, maxWidthDp.coerceAtLeast(220f))
        devToolsWidthDp = next
    }

    fun refreshDevToolsSnapshots() {
        val wv = webViews[activeTabId] ?: return
        wv.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
        wv.evaluateJavascript(
            """
            window.__kitedevObserveDom && window.__kitedevObserveDom(true);
            window.__kitedevPushDom && window.__kitedevPushDom();
            window.__kitedevPushSources && window.__kitedevPushSources();
            window.__kitedevPushStorageAndApp && window.__kitedevPushStorageAndApp();
            """.trimIndent(),
            null
        )
    }

    fun inspectDomPath(path: String) {
        val wv = webViews[activeTabId] ?: return
        wv.evaluateJavascript("window.__kitedevInspectPath && window.__kitedevInspectPath(${JSONObject.quote(path)});", null)
    }

    fun togglePicker() {
        val wv = webViews[activeTabId] ?: return
        val next = !(isPickerActive[activeTabId] ?: false)
        isPickerActive[activeTabId] = next
        wv.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
        wv.evaluateJavascript("window.__kitedevPicker = $next;", null)
    }

    fun loadSourceAsset(asset: SourceAsset) {
        selectedSourceTitle = asset.label
        if (asset.inlineContent.isNotEmpty()) {
            selectedSourceContent = asset.inlineContent
            isLoadingSource = false
            return
        }
        isLoadingSource = true
        selectedSourceContent = "Loading ${asset.url}..."
        ioExecutor.execute {
            val content = try {
                val conn = (URL(asset.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                conn.inputStream.bufferedReader().use { it.readText().take(40000) }
            } catch (e: Exception) {
                "Unable to fetch source (${e.message ?: "error"}).\nURL: ${asset.url}"
            }
            mainHandler.post {
                selectedSourceContent = content
                isLoadingSource = false
            }
        }
    }

    fun clearSourcePreview() {
        selectedSourceTitle = ""
        selectedSourceContent = ""
    }

    fun setStorageEntry(scope: String, key: String, value: String) {
        val wv = webViews[activeTabId] ?: return
        val qKey = JSONObject.quote(key)
        val qVal = JSONObject.quote(value)
        val js = when (scope) {
            "sessionStorage" -> "sessionStorage.setItem($qKey, $qVal);"
            "cookie" -> "document.cookie = $qKey + '=' + encodeURIComponent($qVal) + '; path=/';"
            else -> "localStorage.setItem($qKey, $qVal);"
        }
        wv.evaluateJavascript(js) { refreshDevToolsSnapshots() }
    }

    fun deleteStorageEntry(scope: String, key: String) {
        val wv = webViews[activeTabId] ?: return
        val qKey = JSONObject.quote(key)
        val js = when (scope) {
            "sessionStorage" -> "sessionStorage.removeItem($qKey);"
            "cookie" -> "document.cookie = $qKey + '=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';"
            else -> "localStorage.removeItem($qKey);"
        }
        wv.evaluateJavascript(js) { refreshDevToolsSnapshots() }
    }

    fun clearAllCookies() {
        CookieManager.getInstance().removeAllCookies {
            refreshDevToolsSnapshots()
        }
    }

    fun clearConsole() {
        consoleLogs[activeTabId] = mutableListOf()
    }

    fun clearNetwork() {
        networkLogs[activeTabId] = mutableListOf()
        selectedNetworkId = null
    }

    // CSP-SAFE Console REPL (NO eval() or new Function()!)
    fun evaluateConsoleCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        appendConsole(activeTabId, ConsoleLevel.INFO, "> $trimmed")
        val wv = webViews[activeTabId] ?: return

        val exprWrapped = """
            (function() {
              try {
                var __r = ($trimmed);
                var __s = (__r === undefined) ? 'undefined' : (typeof __r === 'object' ? JSON.stringify(__r, null, 2) : String(__r));
                return JSON.stringify({ ok: true, value: __s });
              } catch (e) {
                return JSON.stringify({ ok: false, error: e && e.message ? e.message : String(e) });
              }
            })();
        """.trimIndent()

        wv.evaluateJavascript(exprWrapped) { rawResult ->
            if (rawResult == null || rawResult == "null") {
                // Fallback for statements (e.g. `const a = 1; console.log(a);`) directly in Blink engine
                val stmtWrapped = """
                    (function() {
                      try {
                        $trimmed
                        return JSON.stringify({ ok: true, value: 'executed' });
                      } catch (e) {
                        return JSON.stringify({ ok: false, error: e && e.message ? e.message : String(e) });
                      }
                    })();
                """.trimIndent()
                wv.evaluateJavascript(stmtWrapped) { stmtRaw ->
                    reportConsoleEvalResult(stmtRaw)
                }
            } else {
                reportConsoleEvalResult(rawResult)
            }
        }
    }

    private fun reportConsoleEvalResult(rawResult: String?) {
        val decoded = cleanJsResult(rawResult)
        try {
            val obj = JSONObject(decoded)
            if (obj.optBoolean("ok", false)) {
                appendConsole(activeTabId, ConsoleLevel.RESULT, obj.optString("value", "undefined"))
            } else {
                appendConsole(activeTabId, ConsoleLevel.ERROR, obj.optString("error", "Error"))
            }
        } catch (_: Exception) {
            appendConsole(activeTabId, ConsoleLevel.RESULT, decoded)
        }
    }

    // CSP-SAFE JS Automation (executes directly in Blink WebView context via evaluateJavascript—NO eval/new Function!)
    fun runAutomationScript(script: String) {
        val wv = webViews[activeTabId] ?: return
        isRunningAutomation = true
        automationOutput = "Running script..."

        val directWrapped = """
            (function() {
              try {
                var __out = (function() {
                  $script
                })();
                if (__out && typeof __out.then === 'function') {
                  __out.then(function(resolved) {
                    if (window.${DevToolsBridge.BRIDGE_NAME}) {
                      var s = typeof resolved === 'object' ? JSON.stringify(resolved, null, 2) : String(resolved);
                      window.${DevToolsBridge.BRIDGE_NAME}.logConsole('RESULT', '[Async Automation] ' + s);
                    }
                  }).catch(function(err) {
                    if (window.${DevToolsBridge.BRIDGE_NAME}) {
                      window.${DevToolsBridge.BRIDGE_NAME}.logConsole('ERROR', '[Async Automation] ' + (err && err.message ? err.message : String(err)));
                    }
                  });
                  return JSON.stringify({ ok: true, value: 'Async Promise started (resolved output will appear in Console)' });
                }
                var __valStr = __out === undefined ? 'undefined (completed)' : (typeof __out === 'object' ? JSON.stringify(__out, null, 2) : String(__out));
                return JSON.stringify({ ok: true, value: __valStr });
              } catch (e) {
                return JSON.stringify({ ok: false, error: (e && e.message) ? e.message : String(e) });
              }
            })();
        """.trimIndent()

        wv.evaluateJavascript(directWrapped) { raw ->
            isRunningAutomation = false
            val decoded = cleanJsResult(raw)
            if (decoded == "undefined" || raw == null || raw == "null") {
                automationOutput = "Error: Syntax error in script (unable to parse)."
                appendConsole(activeTabId, ConsoleLevel.ERROR, "[Automation] Syntax error in script.")
                return@evaluateJavascript
            }
            try {
                val obj = JSONObject(decoded)
                if (obj.optBoolean("ok", false)) {
                    val valueStr = obj.optString("value", "completed")
                    automationOutput = valueStr
                    appendConsole(activeTabId, ConsoleLevel.RESULT, "[Automation] $valueStr")
                } else {
                    val errStr = obj.optString("error", "Unknown error")
                    automationOutput = "Error: $errStr"
                    appendConsole(activeTabId, ConsoleLevel.ERROR, "[Automation] $errStr")
                }
            } catch (_: Exception) {
                automationOutput = decoded
                appendConsole(activeTabId, ConsoleLevel.RESULT, "[Automation] $decoded")
            }
            if (isDevToolsOpen) refreshDevToolsSnapshots()
        }
    }

    private fun handleNetworkBridgeEvent(tabId: String, jsonEvent: String) {
        try {
            val obj = JSONObject(jsonEvent)
            val key = obj.optString("requestKey", "")
            val reqHeaders = jsonObjToMap(obj.optJSONObject("requestHeaders"))
            val resHeaders = jsonObjToMap(obj.optJSONObject("responseHeaders"))
            val entry = NetworkEntry(
                requestKey = key,
                method = obj.optString("method", "GET"),
                url = obj.optString("url", ""),
                status = obj.optString("status", ""),
                durationMs = obj.optLong("durationMs", 0L),
                type = obj.optString("type", "fetch"),
                sizeBytes = obj.optLong("sizeBytes", 0L),
                requestHeaders = reqHeaders,
                responseHeaders = resHeaders,
                requestPayload = obj.optString("requestPayload", ""),
                responsePreview = obj.optString("responsePreview", ""),
                timestamp = nowTime()
            )
            mainHandler.post {
                val list = networkLogs[tabId]?.toMutableList() ?: mutableListOf()
                val existingIdx = if (key.isNotEmpty()) list.indexOfFirst { it.requestKey == key } else -1
                if (existingIdx >= 0) {
                    val prev = list[existingIdx]
                    list[existingIdx] = entry.copy(
                        id = prev.id,
                        wsMessages = prev.wsMessages,
                        requestHeaders = if (entry.requestHeaders.isNotEmpty()) entry.requestHeaders else prev.requestHeaders
                    )
                } else {
                    list.add(0, entry)
                    if (list.size > 250) list.removeAt(list.lastIndex)
                }
                networkLogs[tabId] = list
            }
        } catch (_: Exception) {
        }
    }

    private fun appendWsFrame(tabId: String, requestKey: String, direction: String, data: String) {
        mainHandler.post {
            val list = networkLogs[tabId]?.toMutableList() ?: mutableListOf()
            val idx = list.indexOfFirst { it.requestKey == requestKey }
            if (idx >= 0) {
                val cur = list[idx]
                val msg = WsMessage(direction = direction, data = data, timestamp = nowTime())
                val nextMsgs = (cur.wsMessages + msg).takeLast(120)
                list[idx] = cur.copy(wsMessages = nextMsgs)
                networkLogs[tabId] = list
            }
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        mainHandler.post {
            val idx = tabs.indexOfFirst { it.id == tabId }
            if (idx >= 0) {
                tabs[idx] = transform(tabs[idx])
            }
        }
    }

    private fun appendConsole(tabId: String, level: ConsoleLevel, message: String) {
        mainHandler.post {
            val list = consoleLogs[tabId]?.toMutableList() ?: mutableListOf()
            list.add(ConsoleEntry(level = level, message = message, timestamp = nowTime()))
            if (list.size > 300) list.removeAt(0)
            consoleLogs[tabId] = list
        }
    }

    private fun appendNetwork(tabId: String, entry: NetworkEntry) {
        mainHandler.post {
            val list = networkLogs[tabId]?.toMutableList() ?: mutableListOf()
            list.add(0, entry)
            if (list.size > 250) list.removeAt(list.lastIndex)
            networkLogs[tabId] = list
        }
    }

    private fun guessResourceType(url: String, isMainFrame: Boolean): String {
        if (isMainFrame) return "document"
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> "script"
            path.endsWith(".css") -> "stylesheet"
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".webp") || path.endsWith(".svg") || path.endsWith(".gif") -> "img"
            else -> "other"
        }
    }

    private fun parseConsoleLevel(raw: String): ConsoleLevel = when (raw.uppercase()) {
        "WARN" -> ConsoleLevel.WARN
        "ERROR" -> ConsoleLevel.ERROR
        "INFO" -> ConsoleLevel.INFO
        "RESULT" -> ConsoleLevel.RESULT
        else -> ConsoleLevel.LOG
    }

    private fun normalizeUrlOrSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "https://example.com"
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.contains(".") && !trimmed.contains(" ")) return "https://$trimmed"
        return "https://duckduckgo.com/?q=" + android.net.Uri.encode(trimmed)
    }

    private fun cleanJsResult(raw: String?): String {
        if (raw == null || raw == "null") return "undefined"
        return try {
            JSONObject("{\"v\":$raw}").optString("v", raw)
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    private fun jsonObjToMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.optString(k, "")
        }
        return map
    }

    private fun parseDomNode(jsonStr: String): DomNode? {
        return try {
            parseDomObject(JSONObject(jsonStr))
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDomObject(obj: JSONObject): DomNode {
        val attrsArr = obj.optJSONArray("attrs")
        val attrs = mutableListOf<Pair<String, String>>()
        if (attrsArr != null) {
            for (i in 0 until attrsArr.length()) {
                val pair = attrsArr.optJSONArray(i) ?: continue
                attrs.add(pair.optString(0) to pair.optString(1))
            }
        }
        val childrenArr = obj.optJSONArray("children")
        val children = mutableListOf<DomNode>()
        if (childrenArr != null) {
            for (i in 0 until childrenArr.length()) {
                children.add(parseDomObject(childrenArr.getJSONObject(i)))
            }
        }
        return DomNode(
            path = obj.optString("path", "0"),
            tag = obj.optString("tag", "node"),
            id = obj.optString("id", ""),
            className = obj.optString("cls", ""),
            attributes = attrs,
            textPreview = obj.optString("text", ""),
            children = children
        )
    }

    private fun parseInspectedElement(jsonStr: String): InspectedElement? {
        return try {
            val obj = JSONObject(jsonStr)
            val attrsArr = obj.optJSONArray("attrs")
            val attrs = mutableListOf<Pair<String, String>>()
            if (attrsArr != null) {
                for (i in 0 until attrsArr.length()) {
                    val pair = attrsArr.optJSONArray(i) ?: continue
                    attrs.add(pair.optString(0) to pair.optString(1))
                }
            }
            InspectedElement(
                path = obj.optString("path", ""),
                tag = obj.optString("tag", ""),
                id = obj.optString("id", ""),
                className = obj.optString("cls", ""),
                attributes = attrs,
                outerHtml = obj.optString("outerHtml", ""),
                computedStyles = jsonObjToMap(obj.optJSONObject("styles"))
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSourcesList(jsonStr: String): List<SourceAsset> {
        return try {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SourceAsset(
                    kind = o.optString("kind"),
                    label = o.optString("label"),
                    url = o.optString("url"),
                    inlineContent = o.optString("inlineContent", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseStorageEntries(jsonStr: String): List<StorageEntry> {
        return try {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                StorageEntry(
                    scope = o.optString("scope"),
                    key = o.optString("key"),
                    value = o.optString("value")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseAppInfo(jsonStr: String): AppEnvironmentInfo {
        return try {
            val obj = JSONObject(jsonStr)
            val cachesArr = obj.optJSONArray("cacheNames")
            val caches = if (cachesArr != null) List(cachesArr.length()) { cachesArr.optString(it) } else emptyList()
            AppEnvironmentInfo(
                origin = obj.optString("origin"),
                userAgent = obj.optString("userAgent"),
                title = obj.optString("title"),
                serviceWorkers = obj.optInt("serviceWorkers", 0),
                cacheNames = caches
            )
        } catch (_: Exception) {
            AppEnvironmentInfo()
        }
    }

    override fun onCleared() {
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        ioExecutor.shutdownNow()
        super.onCleared()
    }

    companion object {
        val DEFAULT_PRESETS = listOf(
            AutomationSnippet(
                id = "title",
                name = "Get Page Info & Title",
                description = "Reads current title, URL, and heading count",
                code = """
                    return {
                      title: document.title,
                      url: location.href,
                      headings: document.querySelectorAll('h1,h2,h3').length,
                      links: document.querySelectorAll('a').length
                    };
                """.trimIndent()
            ),
            AutomationSnippet(
                id = "links",
                name = "Extract All Links",
                description = "Collects anchor URLs and labels on the current page",
                code = """
                    const links = Array.from(document.querySelectorAll('a')).map(a => ({
                      text: (a.innerText || '').trim().slice(0, 40),
                      href: a.href
                    }));
                    console.log('Extracted links:', links.length);
                    return links.slice(0, 20);
                """.trimIndent()
            ),
            AutomationSnippet(
                id = "highlight",
                name = "Highlight Buttons & Inputs",
                description = "Outlines interactive controls for QA testing",
                code = """
                    const els = document.querySelectorAll('button, input, a, select');
                    els.forEach(el => {
                      el.style.outline = '2px solid #3B82F6';
                      el.style.outlineOffset = '2px';
                    });
                    return 'Highlighted ' + els.length + ' interactive elements';
                """.trimIndent()
            ),
            AutomationSnippet(
                id = "autofill",
                name = "Auto-Fill Form Inputs",
                description = "Fills text & email inputs automatically",
                code = """
                    let count = 0;
                    document.querySelectorAll('input').forEach(input => {
                      if (input.type === 'email') { input.value = 'tester@kitedev.app'; count++; }
                      else if (input.type === 'text' || input.type === 'search') { input.value = 'Automated Entry'; count++; }
                      input.dispatchEvent(new Event('input', { bubbles: true }));
                    });
                    return 'Populated ' + count + ' input fields';
                """.trimIndent()
            ),
            AutomationSnippet(
                id = "scroll",
                name = "Scroll to Bottom",
                description = "Smoothly scrolls page to trigger lazy content",
                code = """
                    window.scrollTo({ top: document.body.scrollHeight, behavior: 'smooth' });
                    return 'Scrolled to height: ' + document.body.scrollHeight + 'px';
                """.trimIndent()
            )
        )
    }
}
