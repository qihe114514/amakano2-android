package cn.amakanotwo.qihe

import android.animation.ValueAnimator
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioButton
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sign
import androidx.compose.runtime.LaunchedEffect

@Composable
fun AmakanoApp(state: AndroidState, controller: AndroidController, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scrollDepth = remember { mutableFloatStateOf(0f) }
    val pageContentBackdrop = rememberLayerBackdrop()
    val glassBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, pageContentBackdrop)
    val density = LocalDensity.current
    val blurDistancePx = with(density) { 48.dp.toPx() }
    LaunchedEffect(state.page) { scrollDepth.floatValue = 0f }

    Box(modifier = modifier.fillMaxSize()) {
        ElasticPageContainer(
            modifier = Modifier.fillMaxSize(),
            page = state.page,
            scrollDepth = scrollDepth,
            pageBackdrop = pageContentBackdrop,
        ) {
            AnimatedContent(
                targetState = state.page,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "root tab",
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    AppPage.HOME -> HomePage(state, controller)
                    AppPage.PACKS -> PacksPage(state, controller)
                    AppPage.SAVES -> SavesPage(state, controller)
                    AppPage.STATS -> StatsPage(state, controller)
                    AppPage.SETTINGS -> SettingsPage(state, controller)
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(if (state.error.isBlank()) 114.dp else 176.dp)
                .progressiveBlurBackdrop(
                    backdrop = glassBackdrop,
                    active = true,
                    alpha = { (scrollDepth.floatValue / blurDistancePx).coerceIn(0f, 1f) },
                    maxRadius = 28.dp,
                )
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xE6171722), Color(0x8C1A1822), Color.Transparent),
                    ),
                ),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                AppHeader(state)
                state.error.takeIf(String::isNotBlank)?.let { detail ->
                    GlassCard(modifier = Modifier.fillMaxWidth(), emphasis = GlassEmphasis.Regular) {
                        Text(
                            detail,
                            color = Color(0xFFFFC6B8),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        NavigationDock(
            selectedPage = state.page,
            onSelect = controller::navigate,
            backdrop = glassBackdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun NavigationDock(
    selectedPage: AppPage,
    onSelect: (AppPage) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(34.dp),
        material = NavigationGlassMaterial.RegularMedium,
        backdrop = backdrop,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppPage.entries.forEach { page ->
                val selected = selectedPage == page
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.06f else 1f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                    label = "dock selection",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(if (selected) Color(0x40F3A8C8) else Color.Transparent)
                        .clickable(role = Role.Tab, onClick = { onSelect(page) })
                        .semantics { this.selected = selected },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(symbolFor(page)),
                        contentDescription = page.title,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale },
                        tint = if (selected) Color.White else Color(0xFFD9D4E0),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = page.title,
                        color = if (selected) Color.White else Color(0xFFD9D4E0),
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun ElasticPageContainer(
    modifier: Modifier,
    page: AppPage,
    scrollDepth: androidx.compose.runtime.MutableFloatState,
    pageBackdrop: LayerBackdrop,
    content: @Composable BoxScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val overscroll = remember { mutableFloatStateOf(0f) }
        LaunchedEffect(page) { overscroll.floatValue = 0f }
        val connection = remember(heightPx, overscroll, scrollDepth) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val current = overscroll.floatValue
                    if (current == 0f || current * available.y >= 0f) return Offset.Zero
                    val consumed = available.y.coerceIn(-abs(current), abs(current))
                    overscroll.floatValue = current + consumed
                    return Offset(x = 0f, y = consumed)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    scrollDepth.floatValue = (scrollDepth.floatValue - consumed.y).coerceAtLeast(0f)
                    if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                    overscroll.floatValue = (overscroll.floatValue + available.y).coerceIn(-heightPx, heightPx)
                    return Offset(x = 0f, y = available.y)
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    val initial = overscroll.floatValue
                    if (initial != 0f) {
                        if (ValueAnimator.areAnimatorsEnabled()) {
                            animate(
                                initialValue = initial,
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                            ) { value, _ -> overscroll.floatValue = value }
                        } else {
                            overscroll.floatValue = 0f
                        }
                    }
                    return Velocity(x = 0f, y = available.y)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(connection)
                .graphicsLayer {
                    translationY = rubberBandOffset(overscroll.floatValue, heightPx)
                }
                .layerBackdrop(pageBackdrop),
            content = content,
        )
    }
}

private fun rubberBandOffset(distance: Float, dimension: Float): Float {
    if (distance == 0f || dimension <= 0f) return 0f
    val resisted = abs(distance) * dimension * RUBBER_BAND_CONSTANT /
        (dimension + RUBBER_BAND_CONSTANT * abs(distance))
    return resisted * distance.sign
}

private const val RUBBER_BAND_CONSTANT = 0.55f

private fun pageTopInset(state: AndroidState) = if (state.error.isBlank()) 96.dp else 176.dp

@Composable
private fun AppHeader(state: AndroidState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("AMAKANO 2", color = Color(0xFFFFC3D7), fontSize = 10.sp, letterSpacing = 2.1.sp, fontWeight = FontWeight.SemiBold)
            Text(state.page.title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (state.connected) Color(0x333CC78E) else Color(0x33FFFFFF))
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (state.connected) Color(0xFF76E4AD) else Color(0xFFB8B4BF)))
            Spacer(Modifier.width(7.dp))
            Text(
                state.deviceName.ifBlank { if (state.connected) "已连接" else "未连接" },
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomePage(state: AndroidState, controller: AndroidController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = pageTopInset(state), bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            emphasis = GlassEmphasis.Regular,
        ) {
            Box(Modifier.fillMaxWidth().padding(21.dp)) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(125.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0x669A73AA), Color.Transparent))),
                )
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Text("把故事带去手腕", color = Color.White, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "同步个人线章节，查看手环存档与阅读统计。",
                        color = Color(0xFFE2D9E7),
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    GlasmioButton(
                        onClick = { if (state.connected) controller.refreshInstalled() else controller.connect() },
                        modifier = Modifier.fillMaxWidth(),
                        emphasis = GlassEmphasis.Prominent,
                    ) {
                        Text(if (state.connected) "刷新手环状态" else "连接手环", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        state.transfer?.let { TransferCard(it, controller) }
        if (state.pendingPackId.isNotBlank() && state.transfer == null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Eyebrow("传输已暂停")
                        Text(state.pendingChapter, color = Color.White, fontWeight = FontWeight.Medium)
                        Text("已传 ${state.pendingPercent}% · 断点保存在手环", color = Muted, fontSize = 12.sp)
                    }
                    val pack = state.library.firstOrNull { it.id == state.pendingPackId }
                    if (pack != null) {
                        GlasmioButton(onClick = { controller.sync(pack) }, emphasis = GlassEmphasis.Prominent) {
                            Text("继续", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Eyebrow("手环状态")
                    Text(if (state.connected) "${state.deviceName} 已连接" else "等待手环连接", color = Color.White, fontWeight = FontWeight.Medium)
                    Text(state.status, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Text(if (state.gameReady) "●" else "○", color = if (state.gameReady) Color(0xFF9BE4B9) else Color(0xFFB6B2C0), fontSize = 22.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile("已安装章节", state.installed.size.toString(), Modifier.weight(1f))
            SummaryTile("可用线路", state.library.size.toString(), Modifier.weight(1f))
        }
        Text("常用操作", color = Color.White.copy(alpha = .78f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShortcutTile("章节同步", "查看 ${state.library.size} 条线路", R.drawable.ic_layers, Modifier.weight(1f)) {
                controller.navigate(AppPage.PACKS)
            }
            ShortcutTile("阅读统计", "查看手环记录", R.drawable.ic_clock, Modifier.weight(1f)) {
                controller.navigate(AppPage.STATS)
            }
        }
    }
}

@Composable
private fun PacksPage(state: AndroidState, controller: AndroidController) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, top = pageTopInset(state), end = 18.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item {
            SectionIntro(
                "章节同步",
                "选择个人线资源包，发送到已连接的手环。",
                trailing = {
                    TextButton(onClick = controller::refreshInstalled, enabled = !state.busy) { Text("刷新") }
                },
            )
        }
        state.transfer?.let { progress -> item { TransferCard(progress, controller) } }
        if (state.pendingPackId.isNotBlank() && state.transfer == null) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Eyebrow("断点待续")
                            Text(state.pendingChapter, color = Color.White, fontWeight = FontWeight.Medium)
                            Text("已传 ${state.pendingPercent}%", color = Muted, fontSize = 12.sp)
                        }
                        state.library.firstOrNull { it.id == state.pendingPackId }?.let { pack ->
                            GlasmioButton(onClick = { controller.sync(pack) }, emphasis = GlassEmphasis.Prominent) {
                                Text("继续传输")
                            }
                        }
                    }
                }
            }
        }
        items(state.library, key = { it.number }) { pack ->
            ChapterCard(
                pack = pack,
                installed = state.installed.any { it.id == pack.id },
                enabled = state.connected && !state.busy,
                onSync = { controller.sync(pack) },
                onDelete = { installed -> controller.deletePack(installed) },
            )
        }
    }
}

@Composable
private fun ChapterCard(
    pack: ChapterPack,
    installed: Boolean,
    enabled: Boolean,
    onSync: () -> Unit,
    onDelete: (InstalledPack) -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(43.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFBD7798), Color(0xFF665A86)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(pack.number.toString().padStart(2, '0'), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(pack.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("约 ${pack.minutes} 分钟 · ${formatBytes(pack.bytes)}", color = Muted, fontSize = 12.sp)
                }
                if (installed) StatusPill("已安装")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${pack.scenes} 场景  ·  ${pack.dialogues} 句对白", color = Color(0xFFD5CEDC), fontSize = 11.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                GlasmioButton(onClick = onSync, enabled = enabled, emphasis = GlassEmphasis.Prominent) {
                    Text(if (installed) "重新同步" else "同步", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun SavesPage(state: AndroidState, controller: AndroidController) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, top = pageTopInset(state), end = 18.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item {
            SectionIntro("手环存档", "可读取并导出。当前快应用版本暂不支持远程写入存档。")
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlasmioButton(onClick = controller::refreshSaves, enabled = state.connected && !state.busy) {
                    Text("读取存档")
                }
                GlasmioButton(onClick = {
                    clipboard.setText(AnnotatedString(controller.exportSaves()))
                    Toast.makeText(context, "存档数据已复制", Toast.LENGTH_SHORT).show()
                }, enabled = state.saves.length() > 0 || state.autoSave != null) {
                    Text("导出")
                }
            }
        }
        state.autoSave?.let { save ->
            item { SaveCard(title = "自动存档", save = save) }
        }
        items((0 until state.saves.length()).toList(), key = { it }) { slot ->
            val save = state.saves.optJSONObject(slot) ?: JSONObject()
            SaveCard(title = "手动存档 ${slot + 1}", save = save)
        }
        if (state.saves.length() == 0 && state.autoSave == null) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("还没有读取存档", color = Color.White, fontWeight = FontWeight.Medium)
                        Text("先在手环上打开《甜蜜女友2》，再读取存档列表。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveCard(title: String, save: JSONObject) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Eyebrow(title)
                Text(save.optString("chapterTitle", save.optString("chapter", "未命名存档")), color = Color.White, fontWeight = FontWeight.Medium)
                Text(
                    "${save.optString("sceneLabel", "场景 ${save.optInt("currentScene")}")}  ·  ${formatTime(save.optLong("savedAt"))}",
                    color = Muted,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun StatsPage(state: AndroidState, controller: AndroidController) {
    val stats = state.stats
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = pageTopInset(state), bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionIntro(
            "阅读统计",
            "统计数据由手环计算并返回。",
            trailing = {
                TextButton(onClick = controller::refreshStats, enabled = state.connected && !state.busy) { Text("刷新") }
            },
        )
        if (stats == null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("连接手环后读取统计记录。", color = Muted, fontSize = 13.sp)
            }
        } else {
            val values = listOf(
                "阅读天数" to stats.optString("readingDaysLabel", "—"),
                "总阅读时长" to stats.optString("totalLabel", "—"),
                "总阅读天数" to stats.optString("totalDaysLabel", "—"),
                "今日阅读" to stats.optString("todayLabel", "—"),
                "单日最长" to stats.optString("longestLabel", "—"),
            )
            values.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (label, value) ->
                        GlassCard(Modifier.weight(1f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Eyebrow(label)
                                Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Text("最近 30 天", color = Color.White.copy(alpha = .82f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val recent = stats.optJSONArray("recent") ?: JSONArray()
            (0 until recent.length()).forEach { index ->
                val day = recent.optJSONObject(index) ?: return@forEach
                GlassCard(Modifier.fillMaxWidth(), padding = 13.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(day.optString("date"), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(day.optString("label", "—"), color = Color(0xFFE9CCDB), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(state: AndroidState, controller: AndroidController) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = pageTopInset(state), bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionIntro("设置", "设备连接与传输偏好。")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Eyebrow("传输分片")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.chunkBytes / 1024} KiB", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("稳定优先", color = Muted, fontSize = 11.sp)
                }
                Slider(
                    value = state.chunkBytes.toFloat(),
                    onValueChange = { },
                    valueRange = 1024f..4096f,
                    steps = 2,
                    enabled = false,
                )
                Text("当前构建固定使用 4 KiB 分片，兼容手环端的保守接收上限。", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Eyebrow("连接方式")
                Text("小米互联 · 直连手环快应用", color = Color.White, fontWeight = FontWeight.Medium)
                Text("此 APK 使用官方互联 SDK，不需要 AstroBox。手机端应用与手环快应用使用相同包名和签名。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                GlasmioButton(onClick = controller::launchGame, enabled = state.connected && !state.busy) { Text("在手环上打开游戏") }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Eyebrow("存档与设备")
                Text("读档与同步使用手环的原始数据。存档可通过剪贴板导出 JSON。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioButton(onClick = controller::clearTransferCache, enabled = state.connected && !state.busy) { Text("清理断点缓存") }
                    GlasmioButton(onClick = controller::clearLogs) { Text("清空日志") }
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("运行日志", color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(state.logLines.joinToString("\n")))
                        Toast.makeText(context, "运行日志已复制", Toast.LENGTH_SHORT).show()
                    }) { Text("复制") }
                }
                if (state.logLines.isEmpty()) {
                    Text("暂无日志。", color = Muted, fontSize = 11.sp)
                } else {
                    state.logLines.takeLast(18).forEach { line ->
                        Text(line, color = Color(0xFFD6D0DC), fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("甜蜜女友2 导入器", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("独立 Android 版本 · Liquid Glass 界面", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TransferCard(progress: TransferProgress, controller: AndroidController) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("正在同步")
                    Text(progress.chapter, color = Color.White, fontWeight = FontWeight.Medium)
                }
                Text("${(progress.fraction * 100).toInt()}%", color = Color(0xFFFFCAE0), fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            }
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress.fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = Color(0xFFFFA8CB),
                trackColor = Color(0x44FFFFFF),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${progress.completedChunks} / ${progress.totalChunks}  ·  ${formatBytes(progress.transferredBytes.toLong())} / ${formatBytes(progress.totalBytes.toLong())}", color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                GlasmioButton(onClick = controller::stopTransfer) { Text("停止", fontSize = 12.sp) }
            }
            Text(progress.message, color = Color(0xFFE2D9E7), fontSize = 11.sp)
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Eyebrow(label)
            Text(value, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ShortcutTile(label: String, detail: String, symbol: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        material = NavigationGlassMaterial.RegularSmall,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(symbol),
                contentDescription = null,
                modifier = Modifier.size(23.dp),
                tint = Color(0xFFFFC3D7),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = Color.White, fontWeight = FontWeight.Medium)
                Text(detail, color = Muted, fontSize = 10.sp)
            }
            TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text("打开") }
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    padding: androidx.compose.ui.unit.Dp = 16.dp,
    emphasis: GlassEmphasis = GlassEmphasis.Regular,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        emphasis = emphasis,
        material = NavigationGlassMaterial.RegularSmall,
    ) {
        Box(Modifier.fillMaxWidth().padding(padding), content = content)
    }
}

@Composable
private fun SectionIntro(title: String, subtitle: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
        trailing?.invoke()
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(text.uppercase(Locale.ROOT), color = Color(0xFFFFC5D9), fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun StatusPill(text: String) {
    Box(Modifier.clip(CircleShape).background(Color(0x3376E4AD)).padding(horizontal = 9.dp, vertical = 5.dp)) {
        Text(text, color = Color(0xFFA8EAC5), fontSize = 10.sp)
    }
}

private fun symbolFor(page: AppPage): Int = when (page) {
    AppPage.HOME -> R.drawable.ic_home
    AppPage.PACKS -> R.drawable.ic_layers
    AppPage.SAVES -> R.drawable.ic_bookmark
    AppPage.STATS -> R.drawable.ic_chart
    AppPage.SETTINGS -> R.drawable.ic_settings
}

private val Muted = Color(0xFFC4BDCE)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.0f KB".format(Locale.ROOT, bytes / 1_000.0)
    else -> "$bytes B"
}

private fun formatTime(timestamp: Long): String {
    if (timestamp <= 0) return "时间未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
