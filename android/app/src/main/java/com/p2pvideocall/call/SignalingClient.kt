package com.p2pvideocall.call

import org.java_websocket.client.WebSocketClient
import org.java_websocket.drafts.Draft_6455
import org.java_websocket.handshake.ServerHandshake
import org.json.JSONObject
import java.net.URI

/** Client-side socket. One instance = one connection attempt (Java-WebSocket clients are single-use). */
class SignalingClient(
    uri: URI,
    private val listener: Listener,
) : WebSocketClient(uri, Draft_6455(), null, CONNECT_TIMEOUT_MS) {

    interface Listener {
        fun onConnected(client: SignalingClient)
        fun onSignal(client: SignalingClient, msg: JSONObject)
        fun onDisconnected(client: SignalingClient, reason: String)
    }

    init {
        connectionLostTimeout = 5
    }

    override fun onOpen(handshake: ServerHandshake?) = listener.onConnected(this)

    override fun onMessage(message: String?) {
        Signal.decode(message)?.let { listener.onSignal(this, it) }
    }

    override fun onClose(code: Int, reason: String?, remote: Boolean) =
        listener.onDisconnected(this, reason?.takeIf { it.isNotBlank() } ?: "closed ($code)")

    override fun onError(ex: Exception?) {
        // Always followed by onClose, which is where we react.
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5000
    }
}