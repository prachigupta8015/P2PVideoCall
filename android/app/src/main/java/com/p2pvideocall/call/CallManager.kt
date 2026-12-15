package com.p2pvideocall.call

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import org.java_websocket.WebSocket
import org.json.JSONObject
import java.net.URI
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Owns ALL connection/call state. Every callback (sockets, NSD, network) is posted onto
 * one single-threaded executor, so state is never touched concurrently -> no races, no locks.
 */
class CallManager(context: Context, private val emitter: Emitter) {

    interface Emitter {
        fun emit(type: String, payload: Map<String, Any?>)
    }

    private val appContext = context.applicationContext
    private val exec = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "p2p-call-manager") }
    private val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    private val clientId = UUID.randomUUID().toString()

    // ---------------- state (exec thread only) ----------------
    private var role = "none"            // none | host | client
    private var connection = "idle"      // idle | starting | listening | connecting | connected | reconnecting | failed
    private var peerName: String? = null

    // host
    private var server: SignalingServer? = null
    private var peerConn: WebSocket? = null
    private var peerClientId: String? = null
    private var roomId: String? = null
    private var hostIps: List<String> = emptyList()

    // client
    private var client: SignalingClient? = null
    private var targetIp: String? = null
    private var targetPort = SIGNALING_PORT
    private var targetRoom: String? = null
    private var joinedOnce = false
    private var reconnectAttempt = 0
    private var reconnectTask: ScheduledFuture<*>? = null

    // discovery
    private var userDiscovery = false      // Join screen is open
    private var recoveryDiscovery = false  // looking for the host's new IP while reconnecting
    private var nsdDiscovering = false
    private val hosts = linkedMapOf<String, NsdHelper.DiscoveredHost>()

    // ---------------- listeners (declared before use) ----------------

    private val serverListener = object : SignalingServer.Listener {
        override fun onServerStarted(server: SignalingServer) = post {
            if (server !== this@CallManager.server) return@post
            connection = "listening"
            roomId?.let { nsd.register(it, deviceName, SIGNALING_PORT) }
            emitState()
        }

        override fun onServerError(server: SignalingServer, message: String) = post {
            if (server !== this@CallManager.server) return@post
            stopServerInternal()
            connection = "failed"
            emitError("SERVER_START_FAILED", "Could not start the local server: $message")
            emitState()
        }

        override fun onClientOpen(server: SignalingServer, conn: WebSocket) = post {
            if (server !== this@CallManager.server) { conn.close(); return@post }
            // A socket that never says hello gets dropped.
            schedule(HELLO_TIMEOUT_MS) {
                if (conn !== peerConn && conn.isOpen) conn.close(CLOSE_POLICY, "hello timeout")
            }
        }

        override fun onClientMessage(server: SignalingServer, conn: WebSocket, msg: JSONObject) = post {
            if (server !== this@CallManager.server) return@post
            when (msg.optString("type")) {
                MsgType.HELLO -> handleHello(conn, msg)
                else -> if (conn === peerConn) handlePeerMessage(msg)
            }
        }

        override fun onClientClosed(server: SignalingServer, conn: WebSocket, reason: String) = post {
            if (server !== this@CallManager.server || conn !== peerConn) return@post
            peerConn = null
            peerClientId = null
            peerName = null
            connection = "listening"
            emitEvent("peerDisconnected", mapOf("reason" to reason))
            emitState()
        }
    }

    private val clientListener = object : SignalingClient.Listener {
        override fun onConnected(client: SignalingClient) = post {
            if (client !== this@CallManager.client) return@post
            client.safeSend(Signal.encode(MsgType.HELLO) {
                put("roomId", targetRoom)
                put("clientId", clientId)
                put("name", deviceName)
            })
        }

        override fun onSignal(client: SignalingClient, msg: JSONObject) = post {
            if (client !== this@CallManager.client) return@post
            when (msg.optString("type")) {
                MsgType.WELCOME -> onJoined(msg.optString("name", "Host"))
                MsgType.REJECT -> failClient("JOIN_REJECTED", rejectText(msg.optString("reason")))
                else -> handlePeerMessage(msg)
            }
        }

        override fun onDisconnected(client: SignalingClient, reason: String) = post {
            // Stale sockets (we already replaced / closed them on purpose) are ignored here.
            if (client !== this@CallManager.client) return@post
            this@CallManager.client = null
            if (role != "client") return@post
            if (!joinedOnce) {
                failClient(
                    "CONNECT_FAILED",
                    "Could not reach host at $targetIp:$targetPort ($reason). " +
                        "Check both devices are on the same Wi-Fi or hotspot.",
                )
            } else {
                scheduleReconnect()
            }
        }
    }

    private val nsdListener = object : NsdHelper.Listener {
        override fun onRegistered(serviceName: String) {
            Log.i(TAG, "NSD registered as $serviceName")
        }

        override fun onHostFound(host: NsdHelper.DiscoveredHost) = post {
            hosts[host.serviceName] = host
            // Host's IP changed (e.g. Wi-Fi rejoined): follow it by room ID.
            if (role == "client" && connection == "reconnecting" && host.roomId == targetRoom &&
                (host.ip != targetIp || host.port != targetPort)
            ) {
                Log.i(TAG, "Host moved to ${host.ip}:${host.port}")
                targetIp = host.ip
                targetPort = host.port
                if (client == null) {
                    reconnectTask?.cancel(false)
                    openClient()
                }
            }
            emitState()
        }

        override fun onHostLost(serviceName: String) = post {
            if (hosts.remove(serviceName) != null) emitState()
        }

        override fun onNsdError(message: String) = post { emitError("NSD_ERROR", message) }
    }

    private val nsd = NsdHelper(appContext, nsdListener)

    private val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = post { onNetworkChanged(available = true) }
        override fun onLost(network: Network) = post { onNetworkChanged(available = false) }
        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = post { onNetworkChanged(available = true) }
    }

    init {
        runCatching {
            connectivity.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                networkCallback,
            )
        }
    }

    // ================= Public API (called from the RN module) =================

    fun startLocalServer() = post {
        if (role == "host" && server != null) { emitState(); return@post }
        resetInternal()
        role = "host"
        connection = "starting"
        roomId = generateRoomId()
        hostIps = NetUtils.localIpv4Addresses()
        if (hostIps.isEmpty()) {
            emitError("NO_LOCAL_NETWORK", "No Wi-Fi or hotspot address found. Connect to Wi-Fi or turn on hotspot.")
        }
        val s = SignalingServer(SIGNALING_PORT, serverListener)
        server = s
        s.start()
        emitState()
    }

    fun stopLocalServer() = post {
        resetInternal()
        emitState()
    }

    fun connectToHost(ip: String, port: Int, room: String) = post {
        resetInternal()
        role = "client"
        targetIp = ip
        targetPort = port
        targetRoom = room
        connection = "connecting"
        openClient()
        emitState()
    }

    /** Manual retry after "failed", or skip the current backoff wait. */
    fun reconnect() = post {
        if (role != "client" || targetIp == null) return@post
        reconnectTask?.cancel(false)
        reconnectAttempt = 0
        if (client == null) {
            connection = if (joinedOnce) "reconnecting" else "connecting"
            openClient()
        }
        emitState()
    }

    fun disconnect() = post {
        if (role == "client") resetInternal()
        emitState()
    }

    fun startDiscovery() = post {
        userDiscovery = true
        hosts.clear()
        updateDiscovery(restart = true)
        emitState()
    }

    fun stopDiscovery() = post {
        userDiscovery = false
        updateDiscovery()
        emitState()
    }

    fun getStateBlocking(): Map<String, Any?> =
        try {
            exec.submit(Callable { snapshot() }).get(1, TimeUnit.SECONDS)
        } catch (e: Exception) {
            mapOf("role" to "none", "connection" to "idle")
        }

    fun release() {
        runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        post {
            userDiscovery = false
            resetInternal()
            nsd.release()
        }
        exec.shutdown()
    }

    // ================= Host internals =================

    private fun handleHello(conn: WebSocket, msg: JSONObject) {
        val room = msg.optString("roomId").uppercase()
        val cid = msg.optString("clientId")
        if (room != roomId) { reject(conn, "bad_room"); return }

        val current = peerConn
        if (current != null && current !== conn) {
            if (current.isOpen && cid != peerClientId) { reject(conn, "room_full"); return }
            // Same client reconnecting before we noticed the old socket died -> replace it.
            peerConn = null
            current.close(CLOSE_NORMAL, "replaced by reconnect")
        }

        peerConn = conn
        peerClientId = cid
        peerName = msg.optString("name", "Unknown device")
        connection = "connected"
        conn.safeSend(Signal.encode(MsgType.WELCOME) { put("name", deviceName) })
        emitEvent("peerConnected", mapOf("name" to peerName))
        emitState()
    }

    private fun reject(conn: WebSocket, reason: String) {
        conn.safeSend(Signal.encode(MsgType.REJECT) { put("reason", reason) })
        conn.close(CLOSE_POLICY, reason)
    }

    private fun stopServerInternal() {
        nsd.unregister()
        val s = server ?: return
        server = null
        peerConn = null
        peerClientId = null
        try { s.stop(500) } catch (e: Exception) { Log.w(TAG, "Server stop failed", e) }
    }

    // ================= Client internals =================

    private fun openClient() {
        val ip = targetIp ?: return
        val uri = try {
            URI("ws://$ip:$targetPort")
        } catch (e: Exception) {
            failClient("INVALID_ADDRESS", "Invalid host address: $ip")
            return
        }
        val c = SignalingClient(uri, clientListener)
        client = c
        c.connect()
    }

    private fun onJoined(hostName: String) {
        joinedOnce = true
        reconnectAttempt = 0
        reconnectTask?.cancel(false)
        reconnectTask = null
        recoveryDiscovery = false
        updateDiscovery()
        peerName = hostName
        connection = "connected"
        emitEvent("peerConnected", mapOf("name" to hostName))
        emitState()
    }

    private fun scheduleReconnect() {
        if (reconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            failClient("RECONNECT_FAILED", "Lost connection to the host and could not reconnect.")
            return
        }
        val delay = minOf(MAX_BACKOFF_MS, 1000L shl reconnectAttempt) // 1,2,4,8,8,8...
        reconnectAttempt++
        connection = "reconnecting"
        recoveryDiscovery = true
        updateDiscovery()
        reconnectTask?.cancel(false)
        reconnectTask = schedule(delay) {
            if (role == "client" && client == null) openClient()
        }
        emitState()
    }

    private fun failClient(code: String, message: String) {
        reconnectTask?.cancel(false)
        reconnectTask = null
        recoveryDiscovery = false
        updateDiscovery()
        client?.let { client = null; it.close() }
        connection = "failed"
        emitError(code, message)
        emitState()
    }

    private fun rejectText(reason: String) = when (reason) {
        "bad_room" -> "Room ID does not match the host's room."
        "room_full" -> "The host is already connected to another device."
        else -> "The host refused the connection ($reason)."
    }

    // ================= Shared internals =================

    /** Phase 2 adds call signaling here (call_request, offer, answer, ice, hangup...). */
    private fun handlePeerMessage(msg: JSONObject) {
        Log.d(TAG, "Unhandled signal: ${msg.optString("type")}")
    }

    private fun onNetworkChanged(available: Boolean) {
        if (role == "host") {
            val ips = NetUtils.localIpv4Addresses()
            if (ips != hostIps) { hostIps = ips; emitState() }
        }
        if (available && role == "client" && connection == "reconnecting" && client == null) {
            // Wi-Fi is back: don't wait for the backoff timer.
            reconnectTask?.cancel(false)
            openClient()
        }
    }

    private fun updateDiscovery(restart: Boolean = false) {
        val want = userDiscovery || recoveryDiscovery
        if (want && (restart || !nsdDiscovering)) {
            nsd.startDiscovery()
            nsdDiscovering = true
        } else if (!want && nsdDiscovering) {
            nsd.stopDiscovery()
            nsdDiscovering = false
            hosts.clear()
        }
    }

    private fun resetInternal() {
        // client side
        reconnectTask?.cancel(false)
        reconnectTask = null
        client?.let { client = null; it.close() } // null first -> its onDisconnected is ignored
        recoveryDiscovery = false
        updateDiscovery()
        targetIp = null
        targetRoom = null
        targetPort = SIGNALING_PORT
        joinedOnce = false
        reconnectAttempt = 0
        // host side
        stopServerInternal()
        roomId = null
        hostIps = emptyList()
        // common
        role = "none"
        connection = "idle"
        peerName = null
    }

    private fun snapshot(): Map<String, Any?> = mapOf(
        "role" to role,
        "connection" to connection,
        "deviceName" to deviceName,
        "roomId" to roomId,
        "port" to SIGNALING_PORT,
        "hostIps" to hostIps,
        "peerName" to peerName,
        "targetIp" to targetIp,
        "targetPort" to targetPort,
        "targetRoom" to targetRoom,
        "reconnectAttempt" to reconnectAttempt,
        "maxReconnectAttempts" to MAX_RECONNECT_ATTEMPTS,
        "discovering" to (userDiscovery || recoveryDiscovery),
        "hosts" to hosts.values.map {
            mapOf("serviceName" to it.serviceName, "name" to it.name, "roomId" to it.roomId, "ip" to it.ip, "port" to it.port)
        },
    )

    private fun generateRoomId(): String {
        val rnd = SecureRandom()
        return (1..6).map { ROOM_ALPHABET[rnd.nextInt(ROOM_ALPHABET.length)] }.joinToString("")
    }

    private fun emitState() = emitter.emit("state", snapshot())

    private fun emitEvent(type: String, payload: Map<String, Any?> = emptyMap()) = emitter.emit(type, payload)

    private fun emitError(code: String, message: String) {
        Log.w(TAG, "$code: $message")
        emitter.emit("error", mapOf("code" to code, "message" to message))
    }

    private fun post(block: () -> Unit) {
        try {
            exec.execute {
                try { block() } catch (t: Throwable) {
                    Log.e(TAG, "CallManager error", t)
                    emitError("INTERNAL", t.message ?: t.javaClass.simpleName)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Executor shut down, dropping task")
        }
    }

    private fun schedule(delayMs: Long, block: () -> Unit): ScheduledFuture<*>? =
        try {
            exec.schedule({
                try { block() } catch (t: Throwable) { Log.e(TAG, "Scheduled task failed", t) }
            }, delayMs, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            null
        }

    companion object {
        private const val TAG = "CallManager"
        private const val HELLO_TIMEOUT_MS = 5000L
        private const val MAX_RECONNECT_ATTEMPTS = 8
        private const val MAX_BACKOFF_MS = 8000L
        private const val CLOSE_NORMAL = 1000
        private const val CLOSE_POLICY = 1008
        private const val ROOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no 0/O/1/I
    }
}