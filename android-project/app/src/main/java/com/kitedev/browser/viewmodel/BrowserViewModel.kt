package com.kitedev.browser.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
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
import com.kitedev.browser.model.AutomationSnippet
import com.kitedev.browser.model.BrowserTab
import com.kitedev.browser.model.ConsoleEntry
import com.kitedev.browser.model.ConsoleLevel
import com.kitedev.browser.model.DevToolsSection
import com.kitedev.browser.model.NetworkEntry
import com.kitedev.browser.model.StorageEntry
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BrowserViewModel : ViewModel() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViews = mutableMapOf<String, WebView>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val tabs = mutableStateListOf<BrowserTab>()
    var activeTabId by mutableStateOf("")
        private set

    var urlInput by mutableStateOf("https://example.com")
    var isDevToolsOpen by mutableStateOf(false)
    var activeDevToolsSection by mutableStateOf(DevToolsSection.CONSOLE)
    var devToolsWidthDp by mutableFloatStateOf(300f)

    var showTabSheet by mutableStateOf(false)
    var showAutomationDialog by mutableStateOf(false)

    val consoleLogs = mutableStateMapOf<String, MutableList<ConsoleEntry>>()
    val networkLogs = mutableStateMapOf<String, MutableList<NetworkEntry>>()
    val domSnapshots = mutableStateMapOf<String, String>()
    val storageSnapshots = mutableStateMapOf<String, List<StorageEntry>>()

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
                    onConsole = { id, level, msg ->
                        appendConsole(id, parseConsoleLevel(level), msg)
                    },
                    onNetwork = { id, method, url, status, duration, type ->
                        appendNetwork(id, NetworkEntry(method = method, url = url, status = status, durationMs = duration, type = type))
                    },
                    onDomSnapshot = { id, jsonTree ->
                        mainHandler.post { domSnapshots[id] = formatDomTree(jsonTree) }
                    },
                    onStorageSnapshot = { id, jsonStorage ->
                        mainHandler.post { storageSnapshots[id] = parseStorageEntries(jsonStorage) }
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
                    if (tabId == activeTabId) {
                        urlInput = currentUrl
                    }
                    view?.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(DevToolsBridge.INJECT_HOOK_SCRIPT, null)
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
                    if (isDevToolsOpen && tabId == activeTabId) {
                        refreshDevToolsSnapshots()
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (request != null && request.isForMainFrame) {
                        appendNetwork(
                            tabId,
                            NetworkEntry(
                                method = request.method ?: "GET",
                                url = request.url.toString(),
                                status = "DOC",
                                durationMs = 0L,
                                type = "document"
                            )
                        )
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
        domSnapshots.remove(tabId)
        storageSnapshots.remove(tabId)

        if (activeTabId == tabId) {
            val nextIdx = (idx - 1).coerceAtLeast(0)
            selectTab(tabs[nextIdx].id)
        }
    }

    fun toggleDevTools() {
        isDevToolsOpen = !isDevToolsOpen
        if (isDevToolsOpen) {
            refreshDevToolsSnapshots()
        }
    }

    fun closeDevTools() {
        isDevToolsOpen = false
    }

    fun resizeDevToolsBy(deltaDp: Float, maxWidthDp: Float) {
        // Dragging the left handle leftward increases right-panel width
        val next = (devToolsWidthDp - deltaDp).coerceIn(220f, maxWidthDp.coerceAtLeast(260f))
        devToolsWidthDp = next
    }

    fun refreshDevToolsSnapshots() {
        val wv = webViews[activeTabId] ?: return
        wv.evaluateJavascript(DevToolsBridge.INSPECT_DOM_SCRIPT, null)
        wv.evaluateJavascript(DevToolsBridge.INSPECT_STORAGE_SCRIPT, null)
    }

    fun clearConsole() {
        consoleLogs[activeTabId] = mutableListOf()
    }

    fun clearNetwork() {
        networkLogs[activeTabId] = mutableListOf()
    }

    fun evaluateConsoleCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        appendConsole(activeTabId, ConsoleLevel.INFO, "> $trimmed")
        val wv = webViews[activeTabId] ?: return
        val wrapped = """
            (function() {
              try {
                var __res = eval(${JSONObject.quote(trimmed)});
                return typeof __res === 'object' ? JSON.stringify(__res) : String(__res);
              } catch (e) {
                return 'Error: ' + e.message;
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(wrapped) { rawResult ->
            val cleaned = cleanJsResult(rawResult)
            val level = if (cleaned.startsWith("Error:")) ConsoleLevel.ERROR else ConsoleLevel.RESULT
            appendConsole(activeTabId, level, cleaned)
        }
    }

    fun runAutomationScript(script: String) {
        val wv = webViews[activeTabId] ?: return
        isRunningAutomation = true
        automationOutput = "Running script..."
        val wrapped = """
            (function() {
              try {
                var __fn = new Function(${JSONObject.quote(script)});
                var __out = __fn();
                return JSON.stringify({ ok: true, value: __out === undefined ? 'undefined (completed)' : __out });
              } catch (e) {
                return JSON.stringify({ ok: false, error: e.message || String(e) });
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(wrapped) { raw ->
            isRunningAutomation = false
            val decoded = cleanJsResult(raw)
            try {
                val obj = JSONObject(decoded)
                if (obj.optBoolean("ok", false)) {
                    val valueStr = obj.opt("value")?.toString() ?: "completed"
                    automationOutput = "Success: $valueStr"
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
            list.add(ConsoleEntry(level = level, message = message, timestamp = timeFormat.format(Date())))
            if (list.size > 250) list.removeAt(0)
            consoleLogs[tabId] = list
        }
    }

    private fun appendNetwork(tabId: String, entry: NetworkEntry) {
        mainHandler.post {
            val list = networkLogs[tabId]?.toMutableList() ?: mutableListOf()
            list.add(0, entry)
            if (list.size > 200) list.removeAt(list.lastIndex)
            networkLogs[tabId] = list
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

    private fun formatDomTree(jsonStr: String): String {
        return try {
            val root = JSONObject(jsonStr)
            buildString { appendDomNode(root, 0, this) }
        } catch (_: Exception) {
            "Unable to inspect DOM"
        }
    }

    private fun appendDomNode(node: JSONObject, indent: Int, sb: StringBuilder) {
        val pad = "  ".repeat(indent)
        val tag = node.optString("tag", "node")
        val id = node.optString("id", "").takeIf { it.isNotEmpty() }?.let { "#$it" } ?: ""
        val cls = node.optString("cls", "").trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString(".") { ".$it" }
        val text = node.optString("text", "")
        sb.append("$pad<$tag$id$cls>")
        if (text.isNotEmpty()) sb.append(" \"$text\"")
        sb.append("\n")
        val children = node.optJSONArray("children") ?: return
        for (i in 0 until children.length()) {
            appendDomNode(children.getJSONObject(i), indent + 1, sb)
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

    override fun onCleared() {
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        super.onCleared()
    }

    companion object {
        val DEFAULT_PRESETS = listOf(
            AutomationSnippet(
                id = "links",
                name = "Extract All Links",
                description = "Collects all anchor URLs and labels on the current page",
                code = """
                    const links = Array.from(document.querySelectorAll('a')).map(a => ({
                      text: a.innerText.trim().slice(0, 40),
                      href: a.href
                    }));
                    console.log('Extracted links:', links.length);
                    return links.slice(0, 15);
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
