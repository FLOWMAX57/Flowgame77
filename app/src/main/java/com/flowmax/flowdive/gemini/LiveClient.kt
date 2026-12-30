package com.flowmax.flowdive.gemini

import kotlinx.coroutines.channels.Channel
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/** One WebSocket session. The token is never logged. */
class LiveClient(private val credentials: LiveCredentials) {
    val events = Channel<LiveEvent>(Channel.UNLIMITED)
    private var socket: WebSocket? = null

    fun connect() {
        val method = if (credentials.direct) "BidiGenerateContent?key=" else "BidiGenerateContentConstrained?access_token="
        val url = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.$method${credentials.token}"
        socket = httpClient.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("{\"setup\":${credentials.setup}}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) = deliver(text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = deliver(bytes.utf8())

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                events.trySend(LiveEvent.Closed("$code $reason"))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Exception messages can contain the URL, so only the type is reported.
                events.trySend(LiveEvent.Closed(response?.let { "HTTP ${it.code}" } ?: t.javaClass.simpleName))
            }
        })
    }

    private fun deliver(raw: String) {
        runCatching { Protocol.parse(raw) }.getOrDefault(emptyList()).forEach { events.trySend(it) }
    }

    fun send(message: String) {
        socket?.send(message)
    }

    fun close() {
        socket?.close(1000, null)
        socket = null
    }
}
