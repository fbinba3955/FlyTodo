package com.flytodo.android.core.network

import com.flytodo.android.core.model.SseEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

/**
 * 全局 SSE 实时推送客户端（对齐设计文档 7.2 节）：
 * - 前台建立连接（Header Bearer 鉴权，避免 Token 暴露在 URL）；
 * - 退后台延迟 30 秒主动优雅断开；
 * - 指数退避重连（2s -> 4s -> 8s -> 16s -> 30s）；
 * - 重连成功后触发回调用于补查 pending/processing 事件。
 */
class SseEventClient(
    baseClient: OkHttpClient,
    private val serverProvider: ActiveServerProvider,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sseClient: OkHttpClient = baseClient.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _events = MutableSharedFlow<SseEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<SseEvent> = _events.asSharedFlow()

    private var eventSource: EventSource? = null
    private var backgroundDisconnectJob: Job? = null
    private var reconnectJob: Job? = null
    private var retryAttempt = 0
    private var isForeground = false
    private var onConnectedCallback: (() -> Unit)? = null

    fun setOnConnectedCallback(callback: () -> Unit) {
        onConnectedCallback = callback
    }

    fun onForeground() {
        isForeground = true
        backgroundDisconnectJob?.cancel()
        backgroundDisconnectJob = null
        connectIfReady()
    }

    fun onBackground() {
        isForeground = false
        backgroundDisconnectJob?.cancel()
        backgroundDisconnectJob = scope.launch {
            delay(30_000L)
            if (!isForeground) {
                disconnect()
            }
        }
    }

    fun reconnectNow() {
        disconnect()
        retryAttempt = 0
        if (isForeground) {
            connectIfReady()
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        eventSource?.cancel()
        eventSource = null
    }

    private fun connectIfReady() {
        if (!isForeground) return
        if (eventSource != null) return
        val baseUrl = serverProvider.currentBaseUrl() ?: return
        val token = serverProvider.currentToken() ?: return
        val streamUrl = "${ServerUrlNormalizer.stripTrailingApiAndSlashes(baseUrl)}/api/v1/events/stream"

        val request = Request.Builder()
            .url(streamUrl)
            .header("Accept", "text/event-stream")
            .header("Authorization", "Bearer $token")
            .build()

        val factory = EventSources.createFactory(sseClient)
        eventSource = factory.newEventSource(request, object : EventSourceListener() {
            override fun onOpen(eventSource: EventSource, response: Response) {
                retryAttempt = 0
                onConnectedCallback?.invoke()
            }

            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String,
            ) {
                parseAndEmit(type, data)
            }

            override fun onClosed(eventSource: EventSource) {
                this@SseEventClient.eventSource = null
                scheduleReconnect()
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                this@SseEventClient.eventSource = null
                if (response?.code == 401) {
                    serverProvider.currentProfileId()?.let { SessionExpiredBus.emitExpired(it) }
                    return
                }
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!isForeground) return
        if (serverProvider.currentToken().isNullOrBlank()) return
        reconnectJob?.cancel()
        val delayMs = when (retryAttempt) {
            0 -> 2_000L
            1 -> 4_000L
            2 -> 8_000L
            3 -> 16_000L
            else -> 30_000L
        }
        retryAttempt++
        reconnectJob = scope.launch {
            delay(delayMs)
            connectIfReady()
        }
    }

    private fun parseAndEmit(type: String?, data: String) {
        runCatching {
            val obj = json.parseToJsonElement(data).jsonObject
            when (type) {
                "connected" -> _events.tryEmit(SseEvent.Connected)
                "event.ai_processing" -> _events.tryEmit(
                    SseEvent.AiProcessing(
                        eventId = obj["event_id"]?.jsonPrimitive?.content.orEmpty(),
                        bookId = obj["book_id"]?.jsonPrimitive?.content.orEmpty(),
                        providerName = obj["provider_name"]?.jsonPrimitive?.content,
                    )
                )
                "event.ai_completed" -> _events.tryEmit(
                    SseEvent.AiCompleted(
                        eventId = obj["event_id"]?.jsonPrimitive?.content.orEmpty(),
                        bookId = obj["book_id"]?.jsonPrimitive?.content.orEmpty(),
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
                        todoCount = obj["todo_count"]?.jsonPrimitive?.intOrNull ?: 0,
                    )
                )
                "event.ai_failed" -> _events.tryEmit(
                    SseEvent.AiFailed(
                        eventId = obj["event_id"]?.jsonPrimitive?.content.orEmpty(),
                        bookId = obj["book_id"]?.jsonPrimitive?.content.orEmpty(),
                        aiError = obj["ai_error"]?.jsonPrimitive?.content.orEmpty(),
                    )
                )
            }
        }
    }
}
