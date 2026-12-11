package com.kitedev.browser.model

import java.util.UUID

enum class ConsoleLevel {
    LOG, INFO, WARN, ERROR, RESULT
}

enum class DevToolsSection(val label: String) {
    ELEMENTS("Elements"),
    CONSOLE("Console"),
    SOURCES("Sources"),
    NETWORK("Network"),
    APPLICATION("Application")
}

enum class NetworkFilter(val label: String) {
    ALL("All"),
    FETCH_XHR("Fetch/XHR"),
    WS("WS"),
    DOC_RES("Doc/Res")
}

enum class ApplicationSubTab(val label: String) {
    LOCAL_STORAGE("Local"),
    SESSION_STORAGE("Session"),
    COOKIES("Cookies"),
    INFO("Manifest/Info")
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "https://example.com",
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0
)

data class ConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val level: ConsoleLevel,
    val message: String,
    val timestamp: String
)

data class WsMessage(
    val direction: String, // "OUT" or "IN"
    val data: String,
    val timestamp: String
)

data class NetworkEntry(
    val id: String = UUID.randomUUID().toString(),
    val requestKey: String = "",
    val method: String,
    val url: String,
    val status: String,
    val durationMs: Long,
    val type: String, // "fetch", "xhr", "ws", "document", "script", "stylesheet", "img", "other"
    val sizeBytes: Long = 0L,
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestPayload: String = "",
    val responsePreview: String = "",
    val wsMessages: List<WsMessage> = emptyList(),
    val timestamp: String = ""
)

data class DomNode(
    val path: String,
    val tag: String,
    val id: String,
    val className: String,
    val attributes: List<Pair<String, String>>,
    val textPreview: String,
    val outerHtmlPreview: String = "",
    val children: List<DomNode> = emptyList()
)

data class InspectedElement(
    val path: String,
    val tag: String,
    val id: String,
    val className: String,
    val attributes: List<Pair<String, String>>,
    val outerHtml: String,
    val computedStyles: Map<String, String>
)

data class SourceAsset(
    val kind: String, // "HTML", "Script", "Stylesheet", "Inline Script"
    val label: String,
    val url: String,
    val inlineContent: String = ""
)

data class StorageEntry(
    val scope: String, // "localStorage", "sessionStorage", "cookie"
    val key: String,
    val value: String
)

data class AppEnvironmentInfo(
    val origin: String = "",
    val userAgent: String = "",
    val title: String = "",
    val serviceWorkers: Int = 0,
    val cacheNames: List<String> = emptyList()
)

data class AutomationSnippet(
    val id: String,
    val name: String,
    val description: String,
    val code: String
)
