package cn.amakanotwo.qihe

import android.content.Context
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.message.MessageApi
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.Node
import com.xiaomi.xms.wearable.node.NodeApi
import com.xiaomi.xms.wearable.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class WearDevice(val id: String, val name: String)

class WearableLink(context: Context) {
    private val nodeApi: NodeApi = Wearable.getNodeApi(context.applicationContext)
    private val messageApi: MessageApi = Wearable.getMessageApi(context.applicationContext)
    private val authApi = Wearable.getAuthApi(context.applicationContext)
    private val listeners = ConcurrentHashMap<String, OnMessageReceivedListener>()
    private val responseWaiters = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
    private val received = MutableSharedFlow<JSONObject>(extraBufferCapacity = 32)
    @Volatile private var activeNode: Node? = null
    @Volatile private var onMessage: ((JSONObject) -> Unit)? = null

    val messages: SharedFlow<JSONObject> = received.asSharedFlow()

    fun setMessageHandler(handler: (JSONObject) -> Unit) {
        onMessage = handler
    }

    fun expectResponse(requestId: String): CompletableDeferred<JSONObject> {
        val waiter = CompletableDeferred<JSONObject>()
        responseWaiters[requestId] = waiter
        return waiter
    }

    suspend fun awaitExpected(
        requestId: String,
        waiter: CompletableDeferred<JSONObject>,
        timeoutMs: Long = 5_000,
    ): JSONObject = try {
        kotlinx.coroutines.withTimeout(timeoutMs) { waiter.await() }
    } finally {
        responseWaiters.remove(requestId, waiter)
    }

    suspend fun connectedDevices(): List<WearDevice> = withContext(Dispatchers.IO) {
        val nodes = nodeApi.connectedNodes.awaitTask()
        nodes.map { WearDevice(it.id, it.name.ifBlank { "小米手环" }) }
    }

    suspend fun select(deviceId: String): WearDevice {
        val node = nodeApi.connectedNodes.awaitTask().firstOrNull { it.id == deviceId }
            ?: error("当前没有找到这台手表，请先在小米运动健康中确认设备已连接")
        ensureDeviceManagerPermission(node)
        val current = activeNode
        if (current?.id != node.id) {
            current?.let { removeListener(it.id) }
            activeNode = node
        }
        if (listeners[node.id] == null) addListener(node)
        return WearDevice(node.id, node.name.ifBlank { "小米手环" })
    }

    suspend fun selectFirst(): WearDevice {
        val node = nodeApi.connectedNodes.awaitTask().firstOrNull()
            ?: error("没有找到已连接的手环，请先在小米运动健康中连接手环")
        return select(node.id)
    }

    suspend fun launchGame(): String {
        val node = activeNode ?: selectFirst().let { activeNode!! }
        ensureDeviceManagerPermission(node)
        if (!nodeApi.isWearAppInstalled(node.id).awaitTask()) {
            error("手环上还没有安装《甜蜜女友2》快应用")
        }
        nodeApi.launchWearApp(node.id, "pages/index").awaitTask()
        return node.name
    }

    suspend fun send(payload: JSONObject) {
        val node = activeNode ?: selectFirst().let { activeNode!! }
        messageApi.sendMessage(node.id, payload.toString().toByteArray(Charsets.UTF_8)).awaitTask()
    }

    suspend fun sendAndAwait(payload: JSONObject, timeoutMs: Long = 3_000): JSONObject {
        val requestId = payload.optString("requestId")
        require(requestId.isNotBlank()) { "互联消息缺少 requestId" }
        val waiter = expectResponse(requestId)
        return try {
            val node = activeNode ?: selectFirst().let { activeNode!! }
            messageApi.sendMessage(node.id, payload.toString().toByteArray(Charsets.UTF_8)).awaitTask()
            awaitExpected(requestId, waiter, timeoutMs)
        } finally {
            responseWaiters.remove(requestId, waiter)
        }
    }

    fun close() {
        activeNode?.let { removeListener(it.id) }
        activeNode = null
        responseWaiters.values.forEach { it.cancel() }
        responseWaiters.clear()
    }

    private suspend fun addListener(node: Node) {
        val listener = OnMessageReceivedListener { _, data ->
            val envelope = runCatching { JSONObject(String(data, Charsets.UTF_8)) }.getOrNull()
                ?: return@OnMessageReceivedListener
            val message = envelope.optString("str").takeIf(String::isNotBlank)?.let { payload ->
                runCatching { JSONObject(payload) }.getOrNull()
            } ?: envelope
            received.tryEmit(message)
            message.optString("requestId").takeIf(String::isNotEmpty)?.let { id ->
                responseWaiters[id]?.complete(message)
            }
            onMessage?.invoke(message)
        }
        messageApi.addListener(node.id, listener).awaitTask()
        listeners[node.id] = listener
    }

    private suspend fun ensureDeviceManagerPermission(node: Node) {
        if (authApi.checkPermission(node.id, Permission.DEVICE_MANAGER).awaitTask()) return
        val grantedPermissions = authApi.requestPermission(node.id, Permission.DEVICE_MANAGER).awaitTask()
        check(grantedPermissions.contains(Permission.DEVICE_MANAGER)) {
            "需要允许此应用管理小米穿戴设备，才能与手环快应用通信"
        }
    }

    private fun removeListener(nodeId: String) {
        if (listeners.remove(nodeId) != null) messageApi.removeListener(nodeId)
    }
}

private suspend fun <T> Task<T>.awaitTask(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        if (isCanceled && continuation.isActive) continuation.cancel(CancellationException("小米互联请求已取消"))
    }
