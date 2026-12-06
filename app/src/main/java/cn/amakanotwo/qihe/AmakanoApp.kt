package cn.amakanotwo.qihe

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioOverscrollHost
import io.github.neoruaa.glasmio.scaffold.GlasmioScaffold
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AmakanoApp(state: AndroidState, controller: AndroidController, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val connectedAndIdle = state.connected && !state.busy
    val libraryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.importLibrary(uri)
    }

    // Dock 收缩进度：目前固定展开（0f）。预留将来滚动时收缩成图标。
    val compactProgress = remember { mutableStateOf(0f) }

    GlasmioScaffold(
        modifier = modifier.fillMaxSize().clipToBounds(),
        containerColor = GlasmioTheme.colors.groupedBackground,
        contentWindowInsets = WindowInsets(0),
        edgeBlur = true,
        topBar = {
            // 玻璃顶栏：标题 + 页面动作。渐进模糊由 edgeBlur 对整条 bar 生效。
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.page.screenTitle,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    when (state.page) {
                        AppPage.PACKS -> TextButton(
                            onClick = { libraryPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                            enabled = !state.busy,
                        ) { Text("导入 ZIP") }
                        AppPage.STATS -> TextButton(
                            onClick = controller::refreshStats,
                            enabled = connectedAndIdle,
                        ) { Text("刷新") }
                        else -> Unit
                    }
                }
                // 未找到手环的错误提示：浮动玻璃卡片，淡入淡出，不再红色铺满顶部。
                AnimatedVisibility(
                    visible = state.error.isNotBlank(),
                    enter = fadeIn(tween(220)) + slideInVertically(tween(280)) { -it / 2 },
                    exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 2 },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            emphasis = GlassEmphasis.Prominent,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SfIcon(
                                    symbol = SfSymbol.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    size = 18.dp,
                                )
                                Text(
                                    state.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            LiquidNavigationDock(
                selectedPage = state.page,
                onSelect = controller::navigate,
                compactProgress = compactProgress,
            )
        },
    ) { bars ->
        // 页面切换动画：新页从右侧滑入 + 淡入，旧页向左淡出，方向随 tab 顺序。
        AnimatedContent(
            targetState = state.page,
            transitionSpec = {
                val from = AppPage.entries.indexOf(initialState)
                val to = AppPage.entries.indexOf(targetState)
                val forward = to > from
                val slide = if (forward) 1 else -1
                (slideInHorizontally(tween(300)) { slide * it / 4 } + fadeIn(tween(240)))
                    .togetherWith(slideOutHorizontally(tween(240)) { -slide * it / 4 } + fadeOut(tween(180)))
            },
            label = "page-transition",
        ) { page ->
            // Each tab owns the list and overscroll effect. Switching tabs discards any in-flight bounce.
            GlasmioOverscrollHost(Modifier.fillMaxSize().padding(top = bars.calculateTopPadding()).clipToBounds()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().consumeWindowInsets(bars),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        top = 12.dp,
                        end = 20.dp,
                        bottom = bars.calculateBottomPadding() + 16.dp,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    when (page) {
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
                        AppPage.ABOUT -> aboutItems(state, controller)
                    }
                }
            }
        }
    }
}

/** 真正的液态 dock：GlasmioNavigationBar + SF Symbols 图标 + 液态玻璃材质与折射。 */
@Composable
private fun LiquidNavigationDock(
    selectedPage: AppPage,
    onSelect: (AppPage) -> Unit,
    compactProgress: MutableState<Float>,
) {
    // SfSymbol 枚举覆盖有限；BookmarkFilled / ChartBarFilled 不在其中，
    // 用语义最近的 StarFilled（存档）和 ClockFilled（阅读时长统计）代替。
    val items = remember {
        listOf(
            GlasmioTabItem(AppPage.HOME, "首页", SfSymbol.HouseFilled),
            GlasmioTabItem(AppPage.PACKS, "章节", SfSymbol.Layers),
            GlasmioTabItem(AppPage.SAVES, "存档", SfSymbol.StarFilled),
            GlasmioTabItem(AppPage.STATS, "统计", SfSymbol.ClockFilled),
            GlasmioTabItem(AppPage.SETTINGS, "设置", SfSymbol.Settings),
            GlasmioTabItem(AppPage.ABOUT, "关于", SfSymbol.InfoCircle),
        )
    }
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlasmioNavigationBar(
            items = items,
            selectedKey = selectedPage,
            onSelected = onSelect,
            onExpand = {},
            compactProgress = compactProgress,
            compactSize = CompactBottomControlSize,
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        )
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
                leading = { SfIcon(SfSymbol.Layers, contentDescription = null, modifier = Modifier.size(22.dp)) },
                onClick = { controller.navigate(AppPage.PACKS) },
                showTopSeparator = false,
                showDisclosure = false,
            )
            GlasmioListRow(
                title = "阅读统计",
                subtitle = "查看手环上的阅读记录",
                leading = { SfIcon(SfSymbol.ClockFilled, contentDescription = null, modifier = Modifier.size(22.dp)) },
                onClick = { controller.navigate(AppPage.STATS) },
                showDisclosure = false,
            )
        }
    }
}

private fun LazyListScope.packItems(state: AndroidState, controller: AndroidController) {
    transferItem(state, controller)
    item(key = "routes") {
        Group("章节") {
            if (state.library.isEmpty()) {
                GlasmioListRow(
                    title = "尚未导入章节",
                    subtitle = "选择 ZIP 文件后即可同步",
                    showTopSeparator = false,
                    showDisclosure = false,
                )
            }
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


private val AppPage.screenTitle: String
    get() = when (this) {
        AppPage.HOME -> "甜蜜女友2"
        AppPage.PACKS -> "章节同步"
        AppPage.SAVES -> "手环存档"
        AppPage.STATS -> "阅读统计"
        AppPage.SETTINGS -> "设置"
        AppPage.ABOUT -> "关于"
    }

@Composable
private fun successTextColor() = if (GlasmioTheme.colors.isDark) Color(0xFF92D6B3) else Color(0xFF1D6747)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.0f KB".format(Locale.ROOT, bytes / 1_000.0)
    else -> "$bytes B"
}

private fun LazyListScope.aboutItems(state: AndroidState, controller: AndroidController) {
    item(key = "about-info") {
        Group("关于") {
            GlasmioListRow("应用名称", detail = "甜蜜女友2 导入器", showTopSeparator = false)
            GlasmioListRow("开发者", detail = "其核")
            GlasmioListRow("版本", detail = state.appVersion)
        }
    }
    item(key = "about-contact") {
        Group("联系") {
            GlasmioListRow(
                title = "官方 QQ 群",
                subtitle = "1105166284 · 点击跳转",
                onClick = { controller.openQqGroup() },
                showTopSeparator = false,
                showDisclosure = true,
            )
        }
    }
    item(key = "about-update") {
        Group("更新") {
            GlasmioListRow(
                title = "检查更新",
                subtitle = state.updateStatus.ifEmpty { null },
                onClick = controller::checkUpdate,
                enabled = !state.updateChecking,
                showTopSeparator = false,
                showDisclosure = false,
            )
            if (state.updateAvailable) {
                GlasmioListRow(
                    title = "下载新版本 ${state.updateLatest}",
                    onClick = { controller.openReleasePage() },
                    showDisclosure = true,
                )
            }
        }
    }
    item(key = "about-license") {
        Group("开源许可") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SecondaryText("本项目在 CC BY-NC-ND 4.0 许可下发布，禁止商业使用、禁止再分发、禁止在闭源衍生作品中使用。")
                SecondaryText("《甜蜜女友2》原作版权归 AZARASHI SOFT 所有，本项目与原权利方不存在授权关系。")
            }
            GlasmioListRow(
                title = "查看许可证",
                onClick = { controller.openLicensePage() },
                showDisclosure = true,
            )
        }
    }
}

private fun formatTime(timestamp: Long): String {
    if (timestamp <= 0) return "时间未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
