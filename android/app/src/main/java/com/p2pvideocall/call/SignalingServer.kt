package com.p2pvideocall.call

import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress

/** Host-side WebSocket server. Dumb transport: all room/peer logic lives in CallManager. */
class SignalingServer(
    port: Int,
    private val listener: Listener,
) : WebSocketServer(InetSocketAddress(port)) {

    interface Listener {
        fun onServerStarted(server: SignalingServer)
        fun onServerError(server: SignalingServer, message: String)
        fun onClientOpen(server: SignalingServer, conn: WebSocket)
        fun onClientMessage(server: SignalingServer, conn: WebSocket, msg: JSONObject)
        fun onClientClosed(server: SignalingServer, conn: WebSocket, reason: String)
    }

    init {
        isReuseAddr = true          // allow immediate restart on the same port
        connectionLostTimeout = 5   // ping/pong heartbeat: dead peer detected in ~5-10 s
    }

    override fun onStart() = listener.onServerStarted(this)

    override fun onOpen(conn: WebSocket, handshake: ClientHandshake?) =
        listener.onClientOpen(this, conn)

    override fun onMessage(conn: WebSocket, message: String?) {
        Signal.decode(message)?.let { listener.onClientMessage(this, conn, it) }
    }

    override fun onClose(conn: WebSocket, code: Int, reason: String?, remote: Boolean) =
        listener.onClientClosed(this, conn, reason?.takeIf { it.isNotBlank() } ?: "closed ($code)")

    override fun onError(conn: WebSocket?, ex: Exception) {
        // conn == null means a server-level failure (e.g. port already in use).
        // Per-connection errors are always followed by onClose, so we ignore them here.
        if (conn == null) listener.onServerError(this, ex.message ?: ex.javaClass.simpleName)
    }
}