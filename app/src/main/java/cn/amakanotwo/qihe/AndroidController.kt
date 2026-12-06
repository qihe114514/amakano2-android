package cn.amakanotwo.qihe

import android.app.Application
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class AppPage(val title: String, val symbol: String) {
    HOME("首页", "house.fill"),
    PACKS("章节", "square.stack.3d.up.fill"),
    SAVES("存档", "bookmark.fill"),
    STATS("统计", "chart.bar.fill"),
    SETTINGS("设置", "gearshape.fill"),
    ABOUT("关于", "info.circle.fill"),
}

data class TransferProgress(
    val chapter: String,
    val completedChunks: Int,
    val totalChunks: Int,
    val transferredBytes: Int,
    val totalBytes: Int,
    val message: String,
) {
    val fraction: Float
        get() = if (totalChunks > 0) completedChunks.toFloat() / totalChunks else 0f
}

data class AndroidState(
    val page: AppPage = AppPage.HOME,
    val deviceName: String = "",
    val connected: Boolean = false,
    val gameReady: Boolean = false,
    val status: String = "正在查找已连接的手环…",
    val error: String = "",
    val busy: Boolean = false,
    val library: List<ChapterPack> = emptyList(),
    val installed: List<InstalledPack> = emptyList(),
    val pendingPackId: String = "",
    val pendingChapter: String = "",
    val pendingPercent: Int = 0,
    val transfer: TransferProgress? = null,
    val chunkBytes: Int = BandProtocol.CHUNK_BYTES,
    val saves: JSONArray = JSONArray(),
    val autoSave: JSONObject? = null,
    val stats: JSONObject? = null,
    val logLines: List<String> = emptyList(),
    // 更新检测
    val updateChecking: Boolean = false,
    val updateStatus: String = "",
    val updateAvailable: Boolean = false,
    val updateLatest: String = "",
    val appVersion: String = "",
)

private data class ReplyAssembly(val total: Int, val pieces: MutableMap<Int, String>)

private class PackInstallReceipt(private val requestId: String, private val packId: String) {
    private val reply = CompletableDeferred<JSONObject>()

    val isReceived: Boolean
        get() = reply.isCompleted

    fun receive(message: JSONObject) {
        if (message.optString("requestId") == requestId) reply.complete(message)
    }

    suspend fun awaitConfirmation(timeoutMs: Long) {
        val message = kotlinx.coroutines.withTimeout(timeoutMs) { reply.await() }
        check(message.optString("type") == "amakano.files.complete") {
            "手环安装章节失败：${message.optString("error", "未知错误")}"
        }
        check(message.optString("packId") == packId) {
            "手环返回了其他章节的安装完成回执"
        }
    }
}

class AndroidController(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(AndroidState())
    val state: StateFlow<AndroidState> = _state.asStateFlow()
    private val assemblies = ConcurrentHashMap<String, ReplyAssembly>()
    private val shardWaiters = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
    @Volatile private var installReceipt: PackInstallReceipt? = null
    private var link: WearableLink? = null
    private var transferJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { BandProtocol.packs(getApplication<Application>()) }
                .onSuccess { packs -> _state.update { it.copy(library = packs) } }
                .onFailure {
                    if (it !is java.io.FileNotFoundException) reportError(it)
                }
        }
        val packageInfo = runCatching {
            getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
        }.getOrNull()
        val versionName = packageInfo?.versionName ?: "unknown"
        val versionCode = packageInfo?.longVersionCode ?: 0L
        _state.update { it.copy(appVersion = "$versionName ($versionCode)") }
    }

    /** 打开 QQ 群加群页（官方跳转链接）。失败时回退到群号展示。 */
    fun openQqGroup() {
        val context = getApplication<Application>()
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://qm.qq.com/q/Ow1AtIKsUi"),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            Toast.makeText(context, "无法打开链接，请手动搜索 QQ 群 1105166284", Toast.LENGTH_LONG).show()
        }
    }

    fun openReleasePage() {
        val context = getApplication<Application>()
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/qihe114514/amakano2-android/releases/latest"),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            Toast.makeText(context, "无法打开链接", Toast.LENGTH_LONG).show()
        }
    }

    fun openLicensePage() {
        val context = getApplication<Application>()
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://creativecommons.org/licenses/by-nc-nd/4.0/"),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            Toast.makeText(context, "无法打开链接", Toast.LENGTH_LONG).show()
        }
    }

    fun navigate(page: AppPage) {
        _state.update { it.copy(page = page) }
        val current = _state.value
        if (!current.connected) return
        if (page == AppPage.STATS && current.stats == null) refreshStats()
        if (page == AppPage.SAVES && current.saves.length() == 0) refreshSaves()
    }

    fun connect() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = "", status = "正在连接手环…") }
            try {
                val wearable = link ?: WearableLink(getApplication()).also { link = it }
                val devices = wearable.connectedDevices()
                val selected = devices.firstOrNull()
                    ?: error("没有找到已连接的手环，请先在小米运动健康中连接手环")
                wearable.select(selected.id)
                wearable.setMessageHandler(::receive)
                _state.update {
                    it.copy(connected = true, deviceName = selected.name, gameReady = false, status = "正在打开手环应用…")
                }
                runCatching { wearable.launchGame() }
                    .onSuccess { _state.update { it.copy(gameReady = true) } }
                    .onFailure { reportError(it) }
                delay(900)
                request("amakano.app.ping", timeoutMs = 5_000)
                val hello = request(
                    type = "amakano.app.hello",
                    extras = JSONObject().put("protocol", BandProtocol.SAVE_PROTOCOL),
                )
                _state.update {
                    it.copy(
                        status = "已连接 ${selected.name}",
                        connected = true,
                        gameReady = true,
                        chunkBytes = minOf(
                            BandProtocol.CHUNK_BYTES,
                            hello.optInt("maxChunkBytes", BandProtocol.CHUNK_BYTES).coerceAtLeast(1024),
                        ),
                    )
                }
                loadInstalled()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(connected = false, gameReady = false) }
                reportError(error)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun refreshInstalled() = launchAction("正在读取手环上的章节…") {
        loadInstalled()
    }

    fun importLibrary(uri: Uri) = launchAction("正在导入章节 ZIP…") {
        val context = getApplication<Application>()
        val imported = withContext(Dispatchers.IO) {
            val input = requireNotNull(context.contentResolver.openInputStream(uri)) { "无法读取所选 ZIP" }
            input.use { BandProtocol.importLibrary(it, context.filesDir) }
        }
        _state.update { it.copy(library = imported, error = "", status = "已导入 ${imported.size} 章") }
    }

    private suspend fun loadInstalled(): List<InstalledPack> {
        val response = request("amakano.pack.list", timeoutMs = 8_000)
        val packs = response.optJSONArray("packs")
        check(response.optString("type") == "amakano.pack.list" && packs != null) {
            "手环未返回有效的章节列表"
        }
        val installed = (0 until packs.length()).mapNotNull { index ->
            packs.optJSONObject(index)?.let { item ->
                InstalledPack(
                    id = item.optString("packId"),
                    name = item.optString("chapterName", item.optString("name")),
                    bytes = item.optLong("bytes"),
                    files = item.optInt("files"),
                )
            }
        }.sortedBy { item -> _state.value.library.firstOrNull { it.id == item.id }?.number ?: Int.MAX_VALUE }
        val pending = request("amakano.pack.pending")
            .optJSONObject("pending")
            ?.takeUnless { it == JSONObject.NULL }
        _state.update {
            it.copy(
                installed = installed,
                pendingPackId = pending?.optString("packId").orEmpty(),
                pendingChapter = pending?.optString("chapterName").orEmpty(),
                pendingPercent = pending?.let { info ->
                    val bytes = info.optInt("bytes")
                    if (bytes > 0) info.optInt("receivedBytes") * 100 / bytes else 0
                } ?: 0,
                status = if (pending != null) "发现未完成的传输" else "手环章节列表已更新",
            )
        }
        return installed
    }

    fun launchGame() = launchAction("正在手环上打开《甜蜜女友2》…") {
        val deviceName = requireNotNull(link).launchGame()
        _state.update { it.copy(deviceName = deviceName, gameReady = true, status = "已在手环上打开游戏") }
    }

    fun sync(pack: ChapterPack) {
        if (_state.value.busy || transferJob?.isActive == true) return
        transferJob = viewModelScope.launch {
            try {
                val wearable = requireNotNull(link) { "请先连接手环" }
                _state.update {
                    it.copy(
                        page = AppPage.PACKS,
                        busy = true,
                        transfer = TransferProgress(pack.title, 0, 0, 0, 0, "正在读取资源包…"),
                        status = "准备同步 ${pack.title}",
                        error = "",
                    )
                }
                val parsed = withContext(Dispatchers.IO) {
                    BandProtocol.readPack(getApplication<Application>(), pack)
                }
                val chunks = BandProtocol.chunks(parsed.files, _state.value.chunkBytes)
                val requestId = BandProtocol.newRequestId("pack")
                val packId = parsed.metadata.getString("packId")
                // The terminal reply can arrive before the last chunk waiter has returned.
                val receipt = PackInstallReceipt(requestId, packId)
                installReceipt = receipt
                val reply = requestWithId(BandProtocol.begin(requestId, pack, parsed, chunks, BandProtocol.PACK_PROTOCOL), 5_000)
                require(reply.optString("type") == "amakano.files.ready") {
                    "手环无法开始接收章节（${reply.optString("error", reply.optString("type", "无回应"))}）"
                }

                val resumeBytes = reply.optInt("resumeBytes")
                val resumePath = reply.optString("resumePath")
                var acked = BandProtocol.resumeIndex(
                    chunks = chunks,
                    resumeBytes = resumeBytes,
                    resumePath = resumePath,
                    fallbackIndex = reply.optInt("resumeFrom"),
                )
                var next = acked
                _state.update {
                    it.copy(
                        transfer = TransferProgress(
                            pack.title,
                            acked,
                            chunks.size,
                            resumeBytes,
                            parsed.byteCount,
                            if (reply.optBoolean("resumed")) "从手环断点继续传输" else "正在向手环传输",
                        ),
                    )
                }

                var stalledWindows = 0
                var transferredBytes = chunks.take(acked).sumOf { it.data.size }
                while (acked < chunks.size && !receipt.isReceived) {
                    try {
                        val chunkIndex = next.coerceAtMost(chunks.lastIndex)
                        val ack = wearable.sendAndAwait(BandProtocol.chunk(requestId, chunkIndex, chunks[chunkIndex]), 8_000)
                        next = chunkIndex + 1
                        when (ack.optString("type")) {
                            "amakano.files.chunk-ok" -> {
                                val acknowledged = (ack.optInt("upToIndex", ack.optInt("index")) + 1)
                                    .coerceIn(acked, chunks.size)
                                if (acknowledged > acked) {
                                    transferredBytes += chunks.subList(acked, acknowledged).sumOf { it.data.size }
                                    acked = acknowledged
                                    next = maxOf(next, acked)
                                    stalledWindows = 0
                                    _state.update {
                                        it.copy(transfer = TransferProgress(pack.title, acked, chunks.size, transferredBytes, parsed.byteCount, "正在传输到手环"))
                                    }
                                } else {
                                    stalledWindows += 1
                                    next = acked
                                }
                            }
                            "amakano.files.gap" -> {
                                next = ack.optInt("next", acked).coerceIn(acked, chunks.size)
                                stalledWindows += 1
                            }
                            "amakano.files.pause" -> {
                                delay(ack.optLong("ms", 1_000).coerceIn(100, 8_000))
                                next = acked
                            }
                            "amakano.files.complete", "amakano.files.error" -> {
                                receipt.receive(ack)
                            }
                            else -> error("收到了无法识别的手环传输回执")
                        }
                    } catch (timeout: TimeoutCancellationException) {
                        stalledWindows += 1
                        next = acked
                    }
                    if (receipt.isReceived) break
                    check(stalledWindows < MAX_WINDOW_RETRIES) { "手环多次没有确认传输进度，请重新连接后点「继续传输」" }
                    delay(25)
                }

                _state.update { it.copy(transfer = it.transfer?.copy(message = "正在确认手环安装结果…")) }
                receipt.awaitConfirmation(timeoutMs = 30_000)
                check(loadInstalled().any { it.id == packId }) {
                    "手环已发出安装回执，但章节列表中没有找到 ${pack.title}"
                }
                _state.update { it.copy(transfer = null, status = "${pack.title} 已同步到手环") }
            } catch (timeout: TimeoutCancellationException) {
                _state.update { it.copy(transfer = null) }
                reportError(IllegalStateException("等待手环确认章节安装超时", timeout))
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(transfer = null, status = "同步已停止") }
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(transfer = null) }
                reportError(error)
            } finally {
                installReceipt = null
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun stopTransfer() {
        transferJob?.cancel()
    }

    fun deletePack(pack: InstalledPack) = launchAction("正在从手环删除章节…") {
        val response = request("amakano.pack.delete", JSONObject().put("packId", pack.id))
        check(response.optString("type") == "amakano.pack.deleted" && response.optBoolean("success")) {
            "手环未能删除 ${pack.name}"
        }
        delay(180)
        loadInstalled()
        _state.update { it.copy(status = "已从手环删除 ${pack.name}") }
    }

    fun clearTransferCache() = launchAction("正在清理未完成的传输…") {
        val response = request("amakano.pack.clear-cache")
        check(response.optString("type") == "amakano.pack.cache-cleared" && response.optBoolean("success")) {
            "手环未能清理未完成的传输缓存"
        }
        loadInstalled()
        _state.update { it.copy(status = "手环上的未完成缓存已清理") }
    }

    fun refreshSaves() = launchAction("正在读取手环存档…") {
        readSaves()
        _state.update { it.copy(status = "手环存档已更新") }
    }

    fun refreshStats() = launchAction("正在读取阅读统计…") {
        readStats()
        _state.update { it.copy(status = "阅读统计已更新") }
    }

    fun exportSaves(): String {
        val current = _state.value
        return BandProtocol.saveEnvelope(current.autoSave, current.saves, System.currentTimeMillis()).toString(2)
    }

    fun clearLogs() = _state.update { it.copy(logLines = emptyList(), status = "已清空运行日志") }

    private fun receive(message: JSONObject) {
        addLog("← ${message.optString("type", "unknown")}")
        when (message.optString("type")) {
            "amakano.saves.data", "amakano.stats.data" -> collectShard(message)
            "amakano.files.complete", "amakano.files.error" -> installReceipt?.receive(message)
        }
    }

    private fun collectShard(message: JSONObject) {
        val type = message.optString("type")
        val requestId = message.optString("requestId")
        val seq = message.optInt("seq", -1)
        val total = message.optInt("total")
        if (requestId.isBlank() || seq < 0 || total < 1 || total > 256) return
        val assembly = assemblies.compute(requestId) { _, current ->
            val result = current ?: ReplyAssembly(total, mutableMapOf())
            if (result.total == total) result.pieces[seq] = message.optString("data")
            result
        } ?: return
        if (assembly.total != total || assembly.pieces.size != total || !message.optBoolean("last")) return
        assemblies.remove(requestId, assembly)
        val value = runCatching {
            JSONObject((0 until total).joinToString(separator = "") { assembly.pieces[it] ?: error("存档回包缺少分片") })
        }.getOrElse { error ->
            reportError(IllegalStateException("手环返回的数据不完整", error))
            return
        }
        if (type == "amakano.saves.data") {
            val saves = value.optJSONArray("saves") ?: JSONArray()
            val autoSave = value.optJSONObject("autoSave")
            _state.update { it.copy(saves = saves, autoSave = autoSave) }
        } else {
            _state.update { it.copy(stats = value) }
        }
        shardWaiters.remove(requestId)?.complete(value)
    }

    private suspend fun request(
        type: String,
        extras: JSONObject = JSONObject(),
        timeoutMs: Long = 3_000,
    ): JSONObject {
        val payload = JSONObject(extras.toString())
            .put("type", type)
            .put("requestId", BandProtocol.newRequestId(type.substringAfterLast('.')))
        return requestWithId(payload, timeoutMs)
    }

    private suspend fun request(type: String, extras: JSONObject): JSONObject = request(type, extras, 3_000)

    private suspend fun requestWithId(payload: JSONObject, timeoutMs: Long): JSONObject {
        val wearable = requireNotNull(link) { "请先连接手环" }
        var lastError: Throwable? = null
        repeat(REQUEST_ATTEMPTS) {
            try {
                return wearable.sendAndAwait(payload, timeoutMs)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                lastError = error
            }
        }
        throw IllegalStateException("等待手环回执超时，请确认《甜蜜女友2》仍在运行", lastError)
    }

    private suspend fun readSaves() {
        requestSharded("amakano.saves.list")
    }

    private suspend fun readStats() {
        requestSharded("amakano.stats.list")
    }

    private suspend fun requestSharded(requestType: String) {
        val wearable = requireNotNull(link) { "请先连接手环" }
        val requestId = BandProtocol.newRequestId(requestType.substringAfterLast('.'))
        val waiter = CompletableDeferred<JSONObject>()
        shardWaiters[requestId] = waiter
        assemblies.remove(requestId)
        try {
            wearable.send(
                JSONObject()
                    .put("type", requestType)
                    .put("requestId", requestId),
            )
            kotlinx.coroutines.withTimeout(12_000) { waiter.await() }
        } finally {
            shardWaiters.remove(requestId, waiter)
            assemblies.remove(requestId)
        }
    }

    private fun launchAction(message: String, action: suspend () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = "", status = message) }
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                reportError(error)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun reportError(error: Throwable) {
        val detail = error.message?.takeIf(String::isNotBlank) ?: "发生了未知错误"
        addLog("! $detail")
        _state.update { it.copy(error = detail, status = "操作未完成") }
        Log.w("AmakanoAndroid", detail, error)
    }

    private fun addLog(line: String) = _state.update {
        it.copy(logLines = (it.logLines + line).takeLast(MAX_LOG_LINES))
    }

    fun checkUpdate() {
        if (_state.value.updateChecking) return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(updateChecking = true, updateStatus = "正在检查更新…") }
            val result = runCatching {
                // 国内优先走 gh-proxy，失败后降级直连 GitHub API
                val ghProxyUrl = "https://gh-proxy.com/https://api.github.com/repos/qihe114514/amakano2-android/releases/latest"
                val directUrl = "https://api.github.com/repos/qihe114514/amakano2-android/releases/latest"
                val body = try {
                    fetchUrl(ghProxyUrl)
                } catch (_: Exception) {
                    fetchUrl(directUrl)
                }
                val json = org.json.JSONObject(body)
                json.optString("tag_name").ifEmpty { json.optString("name") }
                    .ifEmpty { error("发布信息中找不到版本号") }
            }
            val currentCode = getApplication<android.app.Application>().packageManager
                .getPackageInfo(getApplication<android.app.Application>().packageName, 0)
                .longVersionCode.toInt()
            val currentName = getApplication<android.app.Application>().packageManager
                .getPackageInfo(getApplication<android.app.Application>().packageName, 0)
                .versionName ?: "unknown"
            result.fold(
                onSuccess = { latest ->
                    val latestCode = latest.trimStart('v', 'V').split('.').mapNotNull(String::toIntOrNull)
                    val currentParts = currentName.split('.').mapNotNull(String::toIntOrNull)
                    val available = latestCode.zip(currentParts).any { (l, c) -> l > c } ||
                        (latestCode.size > currentParts.size && latestCode.take(currentParts.size) == currentParts)
                    _state.update {
                        it.copy(
                            updateChecking = false,
                            updateLatest = latest,
                            updateAvailable = available,
                            updateStatus = if (available) "发现新版本 $latest（当前 $currentName）" else "当前 $currentName 已是最新",
                        )
                    }
                },
                onFailure = { e ->
                    _state.update { it.copy(updateChecking = false, updateStatus = "检查失败：${e.message}") }
                }
            )
        }
    }

    private fun fetchUrl(url: String): String {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "amakano2-android/update-check")
        conn.connectTimeout = 12_000
        conn.readTimeout = 12_000
        try {
            check(conn.responseCode in 200..299) { "服务器返回 ${conn.responseCode}" }
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    override fun onCleared() {
        transferJob?.cancel()
        link?.close()
        super.onCleared()
    }

    private companion object {
        const val REQUEST_ATTEMPTS = 3
        const val MAX_WINDOW_RETRIES = 8
        const val MAX_LOG_LINES = 120
    }
}
