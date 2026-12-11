package com.kitedev.browser

import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitedev.browser.ui.BrowserTopBar
import com.kitedev.browser.ui.DevToolsSidePanel
import com.kitedev.browser.ui.JsAutomationDialog
import com.kitedev.browser.ui.TabManagerSheet
import com.kitedev.browser.viewmodel.BrowserViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0B0F17),
                    surface = Color(0xFF131A26),
                    primary = Color(0xFF2563EB)
                )
            ) {
                KiteDevBrowserApp()
            }
        }
    }
}

@Composable
fun KiteDevBrowserApp(viewModel: BrowserViewModel = viewModel()) {
    val activeTab = viewModel.activeTab
    val activeTabId = viewModel.activeTabId

    BackHandler(enabled = activeTab?.canGoBack == true || viewModel.isDevToolsOpen) {
        if (!viewModel.goBack() && viewModel.isDevToolsOpen) {
            viewModel.closeDevTools()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F17))
            .safeDrawingPadding()
    ) {
        BrowserTopBar(
            urlInput = viewModel.urlInput,
            onUrlChange = { viewModel.urlInput = it },
            onUrlFocusChanged = { focused -> viewModel.isUrlBarFocused = focused },
            onNavigate = { viewModel.navigateToInput(viewModel.urlInput) },
            canGoBack = activeTab?.canGoBack == true,
            canGoForward = activeTab?.canGoForward == true,
            isLoading = activeTab?.isLoading == true,
            progress = activeTab?.progress ?: 0,
            tabCount = viewModel.tabs.size,
            isDevToolsOpen = viewModel.isDevToolsOpen,
            onBack = { viewModel.goBack() },
            onForward = { viewModel.goForward() },
            onReload = { viewModel.reload() },
            onOpenTabs = { viewModel.showTabSheet = true },
            onOpenAutomation = { viewModel.showAutomationDialog = true },
            onToggleDevTools = { viewModel.toggleDevTools() }
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
        ) {
            val maxPanelWidthDp = maxWidth.value * 0.90f

            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    key(activeTabId) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val wv = viewModel.getOrCreateWebView(ctx, activeTabId)
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                FrameLayout(ctx).apply {
                                    addView(
                                        wv,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }
                        )
                    }
                }

                if (viewModel.isDevToolsOpen) {
                    DevToolsSidePanel(
                        widthDp = viewModel.devToolsWidthDp,
                        maxWidthDp = maxPanelWidthDp,
                        activeSection = viewModel.activeDevToolsSection,
                        consoleLogs = viewModel.consoleLogs[activeTabId].orEmpty(),
                        networkLogs = viewModel.networkLogs[activeTabId].orEmpty(),
                        networkFilter = viewModel.networkFilter,
                        selectedNetworkId = viewModel.selectedNetworkId,
                        domTree = viewModel.domTrees[activeTabId],
                        inspectedElement = viewModel.inspectedElements[activeTabId],
                        isPickerActive = viewModel.isPickerActive[activeTabId] ?: false,
                        sources = viewModel.sourcesByTab[activeTabId].orEmpty(),
                        selectedSourceTitle = viewModel.selectedSourceTitle,
                        selectedSourceContent = viewModel.selectedSourceContent,
                        isLoadingSource = viewModel.isLoadingSource,
                        storageItems = viewModel.storageSnapshots[activeTabId].orEmpty(),
                        appInfo = viewModel.appInfoByTab[activeTabId] ?: com.kitedev.browser.model.AppEnvironmentInfo(),
                        appSubTab = viewModel.appSubTab,
                        onResizeDrag = { deltaDp -> viewModel.resizeDevToolsBy(deltaDp, maxPanelWidthDp) },
                        onSelectSection = { section ->
                            viewModel.activeDevToolsSection = section
                            viewModel.refreshDevToolsSnapshots()
                        },
                        onRefreshSnapshots = { viewModel.refreshDevToolsSnapshots() },
                        onTogglePicker = { viewModel.togglePicker() },
                        onInspectDomPath = { path -> viewModel.inspectDomPath(path) },
                        onClearConsole = { viewModel.clearConsole() },
                        onEvalCommand = { cmd -> viewModel.evaluateConsoleCommand(cmd) },
                        onSelectSource = { asset -> viewModel.loadSourceAsset(asset) },
                        onBackFromSource = { viewModel.clearSourcePreview() },
                        onSelectNetworkFilter = { f -> viewModel.networkFilter = f },
                        onSelectNetworkEntry = { id -> viewModel.selectedNetworkId = id },
                        onClearNetwork = { viewModel.clearNetwork() },
                        onSelectAppSubTab = { st -> viewModel.appSubTab = st },
                        onSetStorageEntry = { sc, k, v -> viewModel.setStorageEntry(sc, k, v) },
                        onDeleteStorageEntry = { sc, k -> viewModel.deleteStorageEntry(sc, k) },
                        onClearAllCookies = { viewModel.clearAllCookies() },
                        onClose = { viewModel.closeDevTools() }
                    )
                }
            }
        }
    }

    if (viewModel.showTabSheet) {
        TabManagerSheet(
            tabs = viewModel.tabs,
            activeTabId = activeTabId,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onNewTab = { viewModel.createNewTab() },
            onDismiss = { viewModel.showTabSheet = false }
        )
    }

    if (viewModel.showAutomationDialog) {
        JsAutomationDialog(
            code = viewModel.automationCode,
            output = viewModel.automationOutput,
            isRunning = viewModel.isRunningAutomation,
            presets = viewModel.presets,
            onCodeChange = { viewModel.automationCode = it },
            onSelectPreset = { snippet -> viewModel.automationCode = snippet.code },
            onRunScript = { viewModel.runAutomationScript(viewModel.automationCode) },
            onDismiss = { viewModel.showAutomationDialog = false }
        )
    }
}
