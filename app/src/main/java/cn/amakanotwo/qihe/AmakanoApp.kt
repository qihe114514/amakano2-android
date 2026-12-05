package cn.amakanotwo.qihe

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.scaffold.GlasmioOverscrollHost
import io.github.neoruaa.glasmio.scaffold.GlasmioScaffold
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AmakanoApp(state: AndroidState, controller: AndroidController, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val connectedAndIdle = state.connected && !state.busy

    GlasmioScaffold(
        modifier = modifier.fillMaxSize().clipToBounds(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        edgeBlur = true,
        topBar = {
            if (state.error.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Text(
                        state.error,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        bottomBar = { NavigationDock(state.page, controller::navigate) },
    ) { bars ->
        // Each tab owns the list and overscroll effect. Switching tabs discards any in-flight bounce.
        key(state.page) {
            GlasmioOverscrollHost(Modifier.padding(top = bars.calculateTopPadding()).clipToBounds()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().consumeWindowInsets(bars),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        top = 24.dp,
                        end = 20.dp,
                        bottom = bars.calculateBottomPadding() + 16.dp,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    item(key = "title") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = state.page.screenTitle,
                                modifier = Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            when (state.page) {
                                AppPage.PACKS -> TextButton(
                                    onClick = controller::refreshInstalled,
                                    enabled = connectedAndIdle,
                                ) { Text("刷新") }
                                AppPage.STATS -> TextButton(
                                    onClick = controller::refreshStats,
                                    enabled = connectedAndIdle,
                                ) { Text("刷新") }
                                else -> Unit
                            }
                        }
                    }
                    when (state.page) {
                        AppPage.HOME -> homeItems(state, controller)
                        AppPage.PACKS -> packItems(state, controller)
                        AppPage.SAVES -> saveItems(state, controller) {
                            clipboard.setText(AnnotatedString(controller.exportSaves()))
                            Toast.makeText(context, "存档数据已复制", Toast.LENGTH_SHORT).show()
                        }
                        AppPage.STATS -> statsItems(state.stats)
                        AppPage.SETTINGS -> settingsItems(state, controller) {
                            clipboard.setText(AnnotatedString(state.logLines.joinToString("\n")))
                            Toast.makeText(context, "运行日志已复制", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationDock(selectedPage: AppPage, onSelect: (AppPage) -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            shape = CircleShape,
            material = NavigationGlassMaterial.RegularMedium,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppPage.entries.forEach { page ->
                    val selected = page == selectedPage
                    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = .1f) else Color.Transparent)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(page) })
                            .heightIn(min = 54.dp)
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        AppIcon(page.icon, Modifier.size(22.dp), tint)
                        Text(
                            text = page.title,
                            color = tint,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.homeItems(state: AndroidState, controller: AndroidController) {
    transferItem(state, controller)
    item(key = "device") {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            material = NavigationGlassMaterial.RegularSmall,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (state.connected) state.deviceName.ifBlank { "手环已连接" } else "连接手环",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SecondaryText(
                            when {
                                state.busy || state.connected -> state.status
                                else -> "请先在小米运动健康中连接手环。"
                            },
                        )
                    }
                    if (state.connected) {
                        Text("已连接", color = successTextColor(), style = MaterialTheme.typography.labelMedium)
                    }
                }
                GlasmioButton(
                    onClick = { if (state.connected) controller.refreshInstalled() else controller.connect() },
                    enabled = !state.busy,
                    emphasis = GlassEmphasis.Prominent,
                ) { Text(if (state.connected) "刷新手环状态" else "开始连接") }
            }
        }
    }
    item(key = "library-summary") {
        Group("手环内容") {
            GlasmioListRow(
                title = "章节同步",
                subtitle = "已安装 ${state.installed.size} 章 · ${state.library.size} 条可用线路",
                leading = { AppIcon(R.drawable.ic_layers) },
                onClick = { controller.navigate(AppPage.PACKS) },
                showTopSeparator = false,
                showDisclosure = false,
            )
            GlasmioListRow(
                title = "阅读统计",
                subtitle = "查看手环上的阅读记录",
                leading = { AppIcon(R.drawable.ic_clock) },
                onClick = { controller.navigate(AppPage.STATS) },
                showDisclosure = false,
            )
        }
    }
}

private fun LazyListScope.packItems(state: AndroidState, controller: AndroidController) {
    transferItem(state, controller)
    item(key = "routes") {
        Group("个人线路") {
            state.library.forEachIndexed { index, pack ->
                val installed = state.installed.any { it.id == pack.id }
                GlasmioListRow(
                    titleContent = {
                        Text(pack.title, style = MaterialTheme.typography.titleMedium)
                    },
                    subtitleContent = {
                        SecondaryText("约 ${pack.minutes} 分钟 · ${formatBytes(pack.bytes)}")
                        SecondaryText("${pack.scenes} 场景 · ${pack.dialogues} 句对白")
                        if (installed) {
                            Text("已安装", color = successTextColor(), style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    showTopSeparator = index > 0,
                    trailing = {
                        TextButton(
                            onClick = { controller.sync(pack) },
                            enabled = state.connected && !state.busy,
                        ) { Text(if (installed) "重新同步" else "同步") }
                    },
                )
            }
        }
    }
}

private fun LazyListScope.saveItems(state: AndroidState, controller: AndroidController, onExport: () -> Unit) {
    item(key = "save-actions") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryText("可读取手环存档，或将 JSON 复制到剪贴板。")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = controller::refreshSaves, enabled = state.connected && !state.busy) {
                    Text("读取存档")
                }
                TextButton(onClick = onExport, enabled = state.saves.length() > 0 || state.autoSave != null) {
                    Text("导出存档")
                }
            }
        }
    }
    state.autoSave?.let { save ->
        item(key = "autosave") {
            Group("自动存档") { SaveRow(save, showSeparator = false) }
        }
    }
    if (state.saves.length() > 0) {
        item(key = "manual-saves") {
            Group("手动存档") {
                (0 until state.saves.length()).forEach { slot ->
                    val save = state.saves.optJSONObject(slot) ?: JSONObject()
                    SaveRow(save, showSeparator = slot > 0, label = "存档 ${slot + 1}")
                }
            }
        }
    }
    if (state.saves.length() == 0 && state.autoSave == null) {
        item(key = "empty-saves") {
            Group("还没有读取存档") {
                GlasmioListRow(
                    "在手环上打开游戏后读取",
                    subtitle = "手机端可查看和导出存档。",
                    showTopSeparator = false,
                )
            }
        }
    }
}

@Composable
private fun SaveRow(save: JSONObject, showSeparator: Boolean, label: String? = null) {
    GlasmioListRow(
        titleContent = { Text(save.optString("chapterTitle", save.optString("chapter", "未命名存档"))) },
        subtitleContent = {
            label?.let { SecondaryText(it) }
            SecondaryText(save.optString("sceneLabel", "场景 ${save.optInt("currentScene")}"))
            SecondaryText(formatTime(save.optLong("savedAt")))
        },
        showTopSeparator = showSeparator,
    )
}

private fun LazyListScope.statsItems(stats: JSONObject?) {
    if (stats == null) {
        item(key = "empty-stats") {
            Group("暂无记录") {
                GlasmioListRow("连接手环后读取统计", showTopSeparator = false)
            }
        }
        return
    }
    item(key = "stats-overview") {
        Group("阅读概览") {
            val values = listOf(
                "总阅读时长" to stats.optString("totalLabel", "—"),
                "今日阅读" to stats.optString("todayLabel", "—"),
                "阅读天数" to stats.optString("readingDaysLabel", "—"),
                "总阅读天数" to stats.optString("totalDaysLabel", "—"),
                "单日最长" to stats.optString("longestLabel", "—"),
            )
            values.forEachIndexed { index, (label, value) ->
                GlasmioListRow(label, detail = value, showTopSeparator = index > 0)
            }
        }
    }
    val recent = stats.optJSONArray("recent") ?: return
    val days = (0 until recent.length()).mapNotNull(recent::optJSONObject)
    if (days.isNotEmpty()) {
        item(key = "recent") {
            Group("最近 30 天") {
                days.forEachIndexed { index, day ->
                    GlasmioListRow(
                        day.optString("date"),
                        detail = day.optString("label", "—"),
                        showTopSeparator = index > 0,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.settingsItems(state: AndroidState, controller: AndroidController, onCopyLogs: () -> Unit) {
    val connectedAndIdle = state.connected && !state.busy
    item(key = "device-settings") {
        Group("手环") {
            GlasmioListRow("连接方式", detail = "小米互联", showTopSeparator = false)
            GlasmioListRow(
                "在手环上打开游戏",
                subtitle = if (state.connected) "《甜蜜女友2》" else "请先连接手环",
                onClick = controller::launchGame,
                enabled = connectedAndIdle,
                showDisclosure = false,
            )
        }
    }
    item(key = "transfer-settings") {
        Group("传输") {
            GlasmioListRow("分片大小", detail = "${state.chunkBytes / 1024} KiB", showTopSeparator = false)
            GlasmioListRow(
                "清理断点缓存",
                subtitle = "删除手环上未完成的传输",
                onClick = controller::clearTransferCache,
                enabled = connectedAndIdle,
                showDisclosure = false,
            )
        }
    }
    item(key = "logs") {
        Group("运行日志") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.logLines.isEmpty()) {
                    SecondaryText("暂无日志")
                } else {
                    state.logLines.takeLast(18).forEach { SecondaryText(it) }
                }
            }
            GlasmioListRow(
                "复制日志",
                onClick = onCopyLogs,
                enabled = state.logLines.isNotEmpty(),
                showDisclosure = false,
            )
            GlasmioListRow(
                "清空日志",
                onClick = controller::clearLogs,
                enabled = state.logLines.isNotEmpty(),
                showDisclosure = false,
            )
        }
    }
}

private fun LazyListScope.transferItem(state: AndroidState, controller: AndroidController) {
    val progress = state.transfer
    if (progress != null) {
        item(key = "transfer") {
            Group("正在同步") {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(progress.chapter, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("${(progress.fraction * 100).toInt()}%", color = MaterialTheme.colorScheme.primary)
                    }
                    LinearProgressIndicator(
                        progress = { progress.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryText(
                        "${progress.completedChunks} / ${progress.totalChunks} · " +
                            "${formatBytes(progress.transferredBytes.toLong())} / ${formatBytes(progress.totalBytes.toLong())}",
                    )
                    SecondaryText(progress.message)
                }
                GlasmioListRow("停止传输", onClick = controller::stopTransfer, showDisclosure = false)
            }
        }
    } else if (state.pendingPackId.isNotBlank()) {
        item(key = "transfer") {
            val pack = state.library.firstOrNull { it.id == state.pendingPackId }
            Group("传输已暂停") {
                GlasmioListRow(
                    state.pendingChapter,
                    subtitle = "已传 ${state.pendingPercent}% · 断点保存在手环",
                    showTopSeparator = false,
                    trailing = pack?.let {
                        {
                            TextButton(onClick = { controller.sync(it) }, enabled = state.connected && !state.busy) {
                                Text("继续")
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        GlasmioGroupedList(content = content)
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun SecondaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AppIcon(resource: Int, modifier: Modifier = Modifier.size(22.dp), tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(painterResource(resource), contentDescription = null, modifier = modifier, tint = tint)
}

private val AppPage.screenTitle: String
    get() = when (this) {
        AppPage.HOME -> "甜蜜女友2"
        AppPage.PACKS -> "章节同步"
        AppPage.SAVES -> "手环存档"
        AppPage.STATS -> "阅读统计"
        AppPage.SETTINGS -> "设置"
    }

private val AppPage.icon: Int
    get() = when (this) {
        AppPage.HOME -> R.drawable.ic_home
        AppPage.PACKS -> R.drawable.ic_layers
        AppPage.SAVES -> R.drawable.ic_bookmark
        AppPage.STATS -> R.drawable.ic_chart
        AppPage.SETTINGS -> R.drawable.ic_settings
    }

@Composable
private fun successTextColor() = if (GlasmioTheme.colors.isDark) Color(0xFF92D6B3) else Color(0xFF1D6747)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.0f KB".format(Locale.ROOT, bytes / 1_000.0)
    else -> "$bytes B"
}

private fun formatTime(timestamp: Long): String {
    if (timestamp <= 0) return "时间未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
