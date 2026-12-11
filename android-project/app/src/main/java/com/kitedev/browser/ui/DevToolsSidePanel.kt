package com.kitedev.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitedev.browser.model.ConsoleEntry
import com.kitedev.browser.model.ConsoleLevel
import com.kitedev.browser.model.DevToolsSection
import com.kitedev.browser.model.NetworkEntry
import com.kitedev.browser.model.StorageEntry

@Composable
fun DevToolsSidePanel(
    widthDp: Float,
    maxWidthDp: Float,
    activeSection: DevToolsSection,
    consoleLogs: List<ConsoleEntry>,
    networkLogs: List<NetworkEntry>,
    domTree: String,
    storageItems: List<StorageEntry>,
    onResizeDrag: (deltaDp: Float) -> Unit,
    onSelectSection: (DevToolsSection) -> Unit,
    onRefreshSnapshots: () -> Unit,
    onClearConsole: () -> Unit,
    onClearNetwork: () -> Unit,
    onEvalCommand: (String) -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    var replInput by remember { mutableStateOf("") }

    Row(
        modifier = Modifier
            .width(widthDp.coerceIn(220f, maxWidthDp.coerceAtLeast(240f)).dp)
            .fillMaxHeight()
            .background(Color(0xFF0F1622))
    ) {
        // Left-edge sticky draggable splitter handle
        Box(
            modifier = Modifier
                .width(12.dp)
                .fillMaxHeight()
                .background(Color(0xFF182234))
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
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "Resize DevTools",
                tint = Color(0xFF64748B),
                modifier = Modifier.size(14.dp)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Header bar with section tabs and close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF131A26))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DevToolsSection.entries.forEach { section ->
                        val selected = section == activeSection
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (selected) Color(0xFF1D4ED8) else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onSelectSection(section) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = section.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.White else Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRefreshSnapshots, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (activeSection == DevToolsSection.CONSOLE || activeSection == DevToolsSection.NETWORK) {
                        IconButton(
                            onClick = {
                                if (activeSection == DevToolsSection.CONSOLE) onClearConsole() else onClearNetwork()
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Clear",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close DevTools",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF1E293B))

            when (activeSection) {
                DevToolsSection.CONSOLE -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(consoleLogs, key = { it.id }) { entry ->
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
                                HorizontalDivider(color = Color(0xFF1A2232))
                            }
                        }

                        HorizontalDivider(color = Color(0xFF1E293B))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0B0F17))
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
                                        onEvalCommand(replInput)
                                        replInput = ""
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                DevToolsSection.ELEMENTS -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = domTree.ifBlank { "Tap Refresh to capture DOM tree." },
                            color = Color(0xFFCBD5E1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                DevToolsSection.NETWORK -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(networkLogs, key = { it.id }) { req ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF131A26), RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${req.method} · ${req.status}",
                                        color = if (req.status.startsWith("4") || req.status.startsWith("5") || req.status == "ERR") {
                                            Color(0xFFF87171)
                                        } else {
                                            Color(0xFF34D399)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "${req.durationMs}ms",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = req.url,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                DevToolsSection.STORAGE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (storageItems.isEmpty()) {
                            item {
                                Text(
                                    text = "No localStorage, sessionStorage, or cookies found.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        } else {
                            items(storageItems) { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF131A26), RoundedCornerShape(6.dp))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "${item.scope} · ${item.key}",
                                        color = Color(0xFF60A5FA),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = item.value,
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
