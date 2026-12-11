package com.kitedev.browser.model

import java.util.UUID

enum class ConsoleLevel {
    LOG, INFO, WARN, ERROR, RESULT
}

enum class DevToolsSection(val label: String) {
    CONSOLE("Console"),
    ELEMENTS("Elements"),
    NETWORK("Network"),
    STORAGE("Storage")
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

data class NetworkEntry(
    val id: String = UUID.randomUUID().toString(),
    val method: String,
    val url: String,
    val status: String,
    val durationMs: Long,
    val type: String
)

data class StorageEntry(
    val scope: String,
    val key: String,
    val value: String
)

data class AutomationSnippet(
    val id: String,
    val name: String,
    val description: String,
    val code: String
)
