package com.kitedev.browser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitedev.browser.model.AppEnvironmentInfo
import com.kitedev.browser.model.ApplicationSubTab
import com.kitedev.browser.model.ConsoleEntry
import com.kitedev.browser.model.ConsoleLevel
import com.kitedev.browser.model.DevToolsSection
import com.kitedev.browser.model.DomNode
import com.kitedev.browser.model.InspectedElement
import com.kitedev.browser.model.NetworkEntry
import com.kitedev.browser.model.NetworkFilter
import com.kitedev.browser.model.SourceAsset
import com.kitedev.browser.model.StorageEntry

private enum class NetworkDetailTab(val label: String) {
    HEADERS("Headers"),
    PAYLOAD("Payload"),
    RESPONSE("Response"),
    MESSAGES("Messages")
}

@Composable
fun DevToolsSidePanel(
    widthDp: Float,
    maxWidthDp: Float,
    activeSection: DevToolsSection,
    consoleLogs: List<ConsoleEntry>,
    networkLogs: List<NetworkEntry>,
    networkFilter: NetworkFilter,
    selectedNetworkId: String?,
    domTree: DomNode?,
    inspectedElement: InspectedElement?,
    isPickerActive: Boolean,
    sources: List<SourceAsset>,
    selectedSourceTitle: String,
    selectedSourceContent: String,
    isLoadingSource: Boolean,
    storageItems: List<StorageEntry>,
    appInfo: AppEnvironmentInfo,
    appSubTab: ApplicationSubTab,
    onResizeDrag: (deltaDp: Float) -> Unit,
    onSelectSection: (DevToolsSection) -> Unit,
    onRefreshSnapshots: () -> Unit,
    onTogglePicker: () -> Unit,
    onInspectDomPath: (String) -> Unit,
    onClearConsole: () -> Unit,
    onEvalCommand: (String) -> Unit,
    onSelectSource: (SourceAsset) -> Unit,
    onBackFromSource: () -> Unit,
    onSelectNetworkFilter: (NetworkFilter) -> Unit,
    onSelectNetworkEntry: (String?) -> Unit,
    onClearNetwork: () -> Unit,
    onSelectAppSubTab: (ApplicationSubTab) -> Unit,
    onSetStorageEntry: (scope: String, key: String, value: String) -> Unit,
    onDeleteStorageEntry: (scope: String, key: String) -> Unit,
    onClearAllCookies: () -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .width(widthDp.coerceIn(180f, maxWidthDp.coerceAtLeast(220f)).dp)
            .fillMaxHeight()
            .background(Color(0xFF141820))
    ) {
        // Left-edge sticky draggable splitter handle (14dp touch friendly)
        Box(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
                .background(Color(0xFF1E2430))
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaDp = with(density) { dragAmount.toDp().value }
                        onResizeDrag(deltaDp)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = DevIcons.DragHandle,
                contentDescription = "Resize DevTools",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(14.dp)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Title + Refresh + Reliable 40dp Close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1B202B))
                    .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "DevTools",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRefreshSnapshots, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close DevTools",
                            tint = Color(0xFFF8FAFC),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Chrome Desktop-style DevTools tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1B202B))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DevToolsSection.entries.forEach { section ->
                    val selected = section == activeSection
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (selected) Color(0xFF2563EB) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelectSection(section) }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = section.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFF94A3B8)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF262D3B))

            when (activeSection) {
                DevToolsSection.ELEMENTS -> ElementsTabContent(
                    domTree = domTree,
                    inspectedElement = inspectedElement,
                    isPickerActive = isPickerActive,
                    onTogglePicker = onTogglePicker,
                    onInspectPath = onInspectDomPath,
                    onRefresh = onRefreshSnapshots
                )

                DevToolsSection.CONSOLE -> ConsoleTabContent(
                    logs = consoleLogs,
                    onClear = onClearConsole,
                    onEval = onEvalCommand
                )

                DevToolsSection.SOURCES -> SourcesTabContent(
                    sources = sources,
                    selectedTitle = selectedSourceTitle,
                    selectedContent = selectedSourceContent,
                    isLoading = isLoadingSource,
                    onSelectSource = onSelectSource,
                    onBack = onBackFromSource
                )

                DevToolsSection.NETWORK -> NetworkTabContent(
                    entries = networkLogs,
                    filter = networkFilter,
                    selectedId = selectedNetworkId,
                    onSelectFilter = onSelectNetworkFilter,
                    onSelectEntry = onSelectNetworkEntry,
                    onClear = onClearNetwork
                )

                DevToolsSection.APPLICATION -> ApplicationTabContent(
                    subTab = appSubTab,
                    storageItems = storageItems,
                    appInfo = appInfo,
                    onSelectSubTab = onSelectAppSubTab,
                    onSetStorageEntry = onSetStorageEntry,
                    onDeleteStorageEntry = onDeleteStorageEntry,
                    onClearAllCookies = onClearAllCookies
                )
            }
        }
    }
}

@Composable
private fun ElementsTabContent(
    domTree: DomNode?,
    inspectedElement: InspectedElement?,
    isPickerActive: Boolean,
    onTogglePicker: () -> Unit,
    onInspectPath: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val expandedState = remember { mutableStateMapOf<String, Boolean>() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF181D27))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.clickable { onTogglePicker() },
                shape = RoundedCornerShape(6.dp),
                color = if (isPickerActive) Color(0xFF2563EB) else Color(0xFF232B3A)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = DevIcons.Crosshair,
                        contentDescription = "Inspect Element",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isPickerActive) "Tap page element..." else "Inspect",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = "Live DOM",
                color = Color(0xFF60A5FA),
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        HorizontalDivider(color = Color(0xFF262D3B))

        // Interactive DOM tree
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(6.dp)
        ) {
            if (domTree == null) {
                Text(
                    text = "Capturing live DOM...",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(8.dp)
                )
            } else {
                Column {
                    DomNodeItem(
                        node = domTree,
                        depth = 0,
                        selectedPath = inspectedElement?.path,
                        expandedState = expandedState,
                        onSelect = onInspectPath
                    )
                }
            }
        }

        // Bottom Computed Styles & Attributes Inspector when an element is selected
        if (inspectedElement != null) {
            HorizontalDivider(color = Color(0xFF262D3B))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .background(Color(0xFF10141C))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Selected: <${inspectedElement.tag}${if (inspectedElement.id.isNotEmpty()) "#${inspectedElement.id}" else ""}>",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                if (inspectedElement.computedStyles.isNotEmpty()) {
                    Text("Computed Styles", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    inspectedElement.computedStyles.forEach { (k, v) ->
                        Text(
                            text = "$k: $v;",
                            color = Color(0xFFCBD5E1),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Text("OuterHTML", color = Color(0xFF94A3B8), fontSize = 10.sp)
                Text(
                    text = inspectedElement.outerHtml,
                    color = Color(0xFFE2E8F0),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun DomNodeItem(
    node: DomNode,
    depth: Int,
    selectedPath: String?,
    expandedState: MutableMap<String, Boolean>,
    onSelect: (String) -> Unit
) {
    val hasChildren = node.children.isNotEmpty()
    val isExpanded = expandedState[node.path] ?: (depth < 4)
    val isSelected = selectedPath == node.path

    Row(
        modifier = Modifier
            .background(if (isSelected) Color(0xFF1D4ED8).copy(alpha = 0.25f) else Color.Transparent)
            .clickable { onSelect(node.path) }
            .padding(start = (depth * 10).dp, top = 2.dp, bottom = 2.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasChildren) {
            Icon(
                imageVector = if (isExpanded) DevIcons.ChevronDown else DevIcons.ChevronRight,
                contentDescription = "Expand",
                tint = Color(0xFF94A3B8),
                modifier = Modifier
                    .size(16.dp)
                    .clickable { expandedState[node.path] = !isExpanded }
            )
        } else {
            Spacer(modifier = Modifier.width(16.dp))
        }

        val idSuffix = if (node.id.isNotEmpty()) "#${node.id}" else ""
        val clsSuffix = node.className.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { ".$it" }
        val textSnippet = if (node.textPreview.isNotEmpty()) " \"${node.textPreview}\"" else ""

        Text(
            text = "<${node.tag}$idSuffix$clsSuffix>$textSnippet",
            color = if (isSelected) Color(0xFF93C5FD) else Color(0xFF7DD3FC),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp
        )
    }

    if (hasChildren && isExpanded) {
        node.children.forEach { child ->
            DomNodeItem(
                node = child,
                depth = depth + 1,
                selectedPath = selectedPath,
                expandedState = expandedState,
                onSelect = onSelect
            )
        }
    }
}

@Composable
private fun ConsoleTabContent(
    logs: List<ConsoleEntry>,
    onClear: () -> Unit,
    onEval: (String) -> Unit
) {
    var filterText by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf<ConsoleLevel?>(null) }
    var replInput by remember { mutableStateOf("") }

    val filtered = logs.filter { entry ->
        (levelFilter == null || entry.level == levelFilter) &&
            (filterText.isBlank() || entry.message.contains(filterText, ignoreCase = true))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF181D27))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onClear, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(0xFF0E121A), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                if (filterText.isEmpty()) {
                    Text("Filter console...", color = Color(0xFF64748B), fontSize = 11.sp)
                }
                BasicTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFF3B82F6)),
                    textStyle = TextStyle(color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val nextLevelLabel = levelFilter?.name ?: "ALL"
            Text(
                text = nextLevelLabel,
                color = Color(0xFF60A5FA),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable {
                        levelFilter = when (levelFilter) {
                            null -> ConsoleLevel.ERROR
                            ConsoleLevel.ERROR -> ConsoleLevel.WARN
                            ConsoleLevel.WARN -> ConsoleLevel.LOG
                            else -> null
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        HorizontalDivider(color = Color(0xFF262D3B))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(filtered, key = { it.id }) { entry ->
                val textColor = when (entry.level) {
                    ConsoleLevel.ERROR -> Color(0xFFF87171)
                    ConsoleLevel.WARN -> Color(0xFFFBBF24)
                    ConsoleLevel.RESULT -> Color(0xFF34D399)
                    ConsoleLevel.INFO -> Color(0xFF60A5FA)
                    ConsoleLevel.LOG -> Color(0xFFE2E8F0)
                }
                Text(
                    text = "[${entry.timestamp}] ${entry.message}",
                    color = textColor,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                HorizontalDivider(color = Color(0xFF1F2633))
            }
        }

        HorizontalDivider(color = Color(0xFF262D3B))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E121A))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "> ",
                color = Color(0xFF38BDF8),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
            BasicTextField(
                value = replInput,
                onValueChange = { replInput = it },
                singleLine = true,
                cursorBrush = SolidColor(Color(0xFF3B82F6)),
                textStyle = TextStyle(
                    color = Color(0xFFF8FAFC),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        onEval(replInput)
                        replInput = ""
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SourcesTabContent(
    sources: List<SourceAsset>,
    selectedTitle: String,
    selectedContent: String,
    isLoading: Boolean,
    onSelectSource: (SourceAsset) -> Unit,
    onBack: () -> Unit
) {
    if (selectedTitle.isNotEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF181D27))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "← Back",
                    color = Color(0xFF60A5FA),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onBack)
                )
                Text(
                    text = selectedTitle,
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            HorizontalDivider(color = Color(0xFF262D3B))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                Text(
                    text = if (isLoading) "Loading source..." else selectedContent,
                    color = Color(0xFFCBD5E1),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (sources.isEmpty()) {
            item {
                Text(
                    text = "Tap Refresh to list HTML, Scripts, and Stylesheets.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(8.dp)
                )
            }
        } else {
            items(sources) { asset ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B202B), RoundedCornerShape(6.dp))
                        .clickable { onSelectSource(asset) }
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${asset.kind} · ${asset.label}",
                        color = Color(0xFF60A5FA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = asset.url,
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkTabContent(
    entries: List<NetworkEntry>,
    filter: NetworkFilter,
    selectedId: String?,
    onSelectFilter: (NetworkFilter) -> Unit,
    onSelectEntry: (String?) -> Unit,
    onClear: () -> Unit
) {
    val filtered = entries.filter { e ->
        when (filter) {
            NetworkFilter.ALL -> true
            NetworkFilter.FETCH_XHR -> e.type == "fetch" || e.type == "xhr"
            NetworkFilter.WS -> e.type == "ws"
            NetworkFilter.DOC_RES -> e.type != "fetch" && e.type != "xhr" && e.type != "ws"
        }
    }

    val selectedEntry = entries.firstOrNull { it.id == selectedId }
    var detailTab by remember(selectedId) { mutableStateOf(NetworkDetailTab.HEADERS) }

    if (selectedEntry != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF181D27))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "← Requests",
                    color = Color(0xFF60A5FA),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onSelectEntry(null) }
                )
                Text(
                    text = "${selectedEntry.method} · ${selectedEntry.status}",
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Detail sub-tabs: Headers, Payload, Response, Messages (for WS)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1B202B))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NetworkDetailTab.entries.forEach { tab ->
                    val active = tab == detailTab
                    Box(
                        modifier = Modifier
                            .background(if (active) Color(0xFF2563EB) else Color.Transparent, RoundedCornerShape(4.dp))
                            .clickable { detailTab = tab }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (tab == NetworkDetailTab.MESSAGES && selectedEntry.wsMessages.isNotEmpty()) {
                                "${tab.label} (${selectedEntry.wsMessages.size})"
                            } else tab.label,
                            color = if (active) Color.White else Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF262D3B))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (detailTab) {
                    NetworkDetailTab.HEADERS -> {
                        Text("General", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("URL: ${selectedEntry.url}", color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Method: ${selectedEntry.method} | Status: ${selectedEntry.status} | Type: ${selectedEntry.type} | ${selectedEntry.durationMs}ms", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)

                        Text("Response Headers", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (selectedEntry.responseHeaders.isEmpty()) {
                            Text("(None captured)", color = Color(0xFF64748B), fontSize = 11.sp)
                        } else {
                            selectedEntry.responseHeaders.forEach { (k, v) ->
                                Text("$k: $v", color = Color(0xFFCBD5E1), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }

                        Text("Request Headers", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (selectedEntry.requestHeaders.isEmpty()) {
                            Text("(None captured)", color = Color(0xFF64748B), fontSize = 11.sp)
                        } else {
                            selectedEntry.requestHeaders.forEach { (k, v) ->
                                Text("$k: $v", color = Color(0xFFCBD5E1), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    NetworkDetailTab.PAYLOAD -> {
                        Text(
                            text = selectedEntry.requestPayload.ifBlank { "(No request body payload)" },
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    NetworkDetailTab.RESPONSE -> {
                        Text(
                            text = selectedEntry.responsePreview.ifBlank { "(No response body captured for this resource type)" },
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    NetworkDetailTab.MESSAGES -> {
                        if (selectedEntry.wsMessages.isEmpty()) {
                            Text("No WebSocket messages captured yet.", color = Color(0xFF64748B), fontSize = 11.sp)
                        } else {
                            selectedEntry.wsMessages.forEach { msg ->
                                val arrow = if (msg.direction == "OUT") "↑ SENT" else "↓ RECV"
                                val col = if (msg.direction == "OUT") Color(0xFF34D399) else Color(0xFF60A5FA)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF1B202B), RoundedCornerShape(6.dp))
                                        .padding(6.dp)
                                ) {
                                    Text("$arrow · ${msg.timestamp}", color = col, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    Text(msg.data, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF181D27))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
            }
            NetworkFilter.entries.forEach { f ->
                val active = f == filter
                Box(
                    modifier = Modifier
                        .background(if (active) Color(0xFF2563EB) else Color(0xFF232B3A), RoundedCornerShape(4.dp))
                        .clickable { onSelectFilter(f) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(f.label, color = Color.White, fontSize = 10.sp)
                }
            }
        }

        HorizontalDivider(color = Color(0xFF262D3B))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(filtered, key = { it.id }) { req ->
                val isErr = req.status.startsWith("4") || req.status.startsWith("5") || req.status == "ERR"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B202B), RoundedCornerShape(6.dp))
                        .clickable { onSelectEntry(req.id) }
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${req.method} · ${req.status}",
                            color = if (isErr) Color(0xFFF87171) else if (req.type == "ws") Color(0xFF38BDF8) else Color(0xFF34D399),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${req.type} · ${req.durationMs}ms",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = req.url,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ApplicationTabContent(
    subTab: ApplicationSubTab,
    storageItems: List<StorageEntry>,
    appInfo: AppEnvironmentInfo,
    onSelectSubTab: (ApplicationSubTab) -> Unit,
    onSetStorageEntry: (scope: String, key: String, value: String) -> Unit,
    onDeleteStorageEntry: (scope: String, key: String) -> Unit,
    onClearAllCookies: () -> Unit
) {
    var newKey by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF181D27))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ApplicationSubTab.entries.forEach { tab ->
                val active = tab == subTab
                Box(
                    modifier = Modifier
                        .background(if (active) Color(0xFF2563EB) else Color(0xFF232B3A), RoundedCornerShape(4.dp))
                        .clickable { onSelectSubTab(tab) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(tab.label, color = Color.White, fontSize = 10.sp)
                }
            }
        }

        HorizontalDivider(color = Color(0xFF262D3B))

        if (subTab == ApplicationSubTab.INFO) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoField("Origin", appInfo.origin)
                InfoField("Document Title", appInfo.title)
                InfoField("Service Workers", appInfo.serviceWorkers.toString())
                InfoField("Cache Storage", if (appInfo.cacheNames.isEmpty()) "(None)" else appInfo.cacheNames.joinToString(", "))
                InfoField("User-Agent", appInfo.userAgent)
            }
            return
        }

        val targetScope = when (subTab) {
            ApplicationSubTab.LOCAL_STORAGE -> "localStorage"
            ApplicationSubTab.SESSION_STORAGE -> "sessionStorage"
            ApplicationSubTab.COOKIES -> "cookie"
            ApplicationSubTab.INFO -> "localStorage"
        }

        val itemsForScope = storageItems.filter { it.scope == targetScope }

        // Add Key/Value mini bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF10141C))
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(0xFF1B202B), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                if (newKey.isEmpty()) Text("key", color = Color(0xFF64748B), fontSize = 10.sp)
                BasicTextField(
                    value = newKey,
                    onValueChange = { newKey = it },
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFF3B82F6)),
                    textStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(0xFF1B202B), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                if (newVal.isEmpty()) Text("value", color = Color(0xFF64748B), fontSize = 10.sp)
                BasicTextField(
                    value = newVal,
                    onValueChange = { newVal = it },
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFF3B82F6)),
                    textStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IconButton(
                onClick = {
                    if (newKey.isNotBlank()) {
                        onSetStorageEntry(targetScope, newKey.trim(), newVal)
                        newKey = ""
                        newVal = ""
                    }
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
            }
        }

        if (subTab == ApplicationSubTab.COOKIES) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onClearAllCookies,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Clear All Cookies", fontSize = 10.sp)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (itemsForScope.isEmpty()) {
                item {
                    Text(
                        text = "No entries in $targetScope.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            } else {
                items(itemsForScope) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1B202B), RoundedCornerShape(6.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.key, color = Color(0xFF60A5FA), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                            Text(entry.value, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = { onDeleteStorageEntry(entry.scope, entry.key) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoField(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1B202B), RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        Text(label, color = Color(0xFF60A5FA), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value.ifBlank { "-" }, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}
