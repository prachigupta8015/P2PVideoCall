package com.p2pvideocall.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import org.java_websocket.WebSocket
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection.IceConnectionState
import org.webrtc.SessionDescription
import java.net.URI
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Owns ALL connection/call state. Every callback (sockets, NSD, network, WebRTC) is posted onto
 * one single-threaded executor, so state is never touched concurrently -> no races, no locks.
 */
class CallManager(context: Context, private val emitter: Emitter) {

    interface Emitter {
        fun emit(type: String, payload: Map<String, Any?>)
    }

    private val appContext = context.applicationContext
    private val exec = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "p2p-call-manager") }
    private val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    /**
     * Stable per install: after an app restart the host recognises us and replaces our old (not yet
     * timed-out) socket, instead of rejecting the rejoin as "room full".
     */
    private val clientId: String = appContext.getSharedPreferences("nearcall", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("clientId", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("clientId", it).apply()
        }
    }

    // ---------------- connection state (exec thread only) ----------------
    private var role = "none"            // none | host | client
    private var connection = "idle"      // idle | starting | listening | connecting | connected | reconnecting | failed
    private var peerName: String? = null

    // host
    private var server: SignalingServer? = null
    private var peerConn: WebSocket? = null
    private var peerClientId: String? = null
    private var roomId: String? = null
    private var hostIps: List<String> = emptyList()

    // [UI] this device's LAN addresses (Home footer), kept fresh by the network callback
    private var localIps: List<String> = NetUtils.localIpv4Addresses()

    // Leave-room policy: why we last left a room on our own (background / host_left / app_closed)
    private var leftReason: String? = null
    private var backgroundLeaveTask: ScheduledFuture<*>? = null

    // client
    private var client: SignalingClient? = null
    private var targetIp: String? = null
    private var targetPort = SIGNALING_PORT
    private var targetRoom: String? = null
    private var joinedOnce = false
    private var reconnectAttempt = 0
    private var reconnectTask: ScheduledFuture<*>? = null

    // discovery
    private var userDiscovery = false
    private var recoveryDiscovery = false
    private var nsdDiscovering = false
    private val hosts = linkedMapOf<String, NsdHelper.DiscoveredHost>()

    // [P2] ---------------- call state ----------------
    private var call = "idle"            // idle | outgoing | incoming | connecting | active | reconnecting
    private var micEnabled = true
    private var camEnabled = true
    private var frontCamera = true
    private var remoteMic = true
    private var remoteCam = true
    private var iceState = "new"
    private var engine: WebRtcEngine? = null
    private var callSeq = 0              // bumps on every call start/end -> stale WebRTC callbacks are ignored
    private var callTimer: ScheduledFuture<*>? = null
    private val audio = AudioController(appContext) { hasFocus -> post { onAudioFocusChanged(hasFocus) } }

    // ---------------- lifecycle / recovery state ----------------
    private var appInForeground = true
    private var audioInterrupted = false   // another app / phone call took audio focus
    private var remoteBackground = false   // peer's app is in background (its video is paused)
    private var awaitingAnswer = false     // client sent an offer and has no answer yet
    private var recoveryTimer: ScheduledFuture<*>? = null
    private var iceRestartTask: ScheduledFuture<*>? = null
    private var serviceRunning = false

    // ---------------- listeners ----------------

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
            schedule(HELLO_TIMEOUT_MS) {
                if (conn !== peerConn && conn.isOpen) conn.close(CLOSE_POLICY, "hello timeout")
            }
        }

        override fun onClientMessage(server: SignalingServer, conn: WebSocket, msg: JSONObject) = post {
            if (server !== this@CallManager.server) return@post
            when (msg.optString("type")) {
                MsgType.HELLO -> handleHello(conn, msg)
                MsgType.BYE -> if (conn === peerConn) {
                    onHostPeerGone("client_left", leftOnPurpose = true)
                    conn.close(CLOSE_NORMAL, "bye")
                }
                else -> if (conn === peerConn) handlePeerMessage(msg)
            }
        }

        // A ringing call can't continue without signaling. A connected call keeps going
        // (media is peer-to-peer); the client reconnects and ICE recovery covers the rest.
        override fun onClientClosed(server: SignalingServer, conn: WebSocket, reason: String) = post {
            if (server !== this@CallManager.server || conn !== peerConn) return@post
            onHostPeerGone(reason, leftOnPurpose = false)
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
                MsgType.BYE -> onHostLeft()
                MsgType.REJECT -> failClient("JOIN_REJECTED", rejectText(msg.optString("reason")))
                else -> handlePeerMessage(msg)
            }
        }

        override fun onDisconnected(client: SignalingClient, reason: String) = post {
            if (client !== this@CallManager.client) return@post
            this@CallManager.client = null
            if (role != "client") return@post
            if (call == "outgoing") endCallInternal("peer_left") // [P2]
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
        // app swiped away from Recents during a call -> hang up cleanly
        CallService.onTaskRemovedHook = {
            post {
                if (call != "idle") {
                    sendToPeer(MsgType.HANGUP) { put("reason", "peer_left") }
                    endCallInternal("local_hangup")
                }
            }
        }
    }

    // ================= Public API: connection =================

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
        sendBye("host_stopped") // client goes straight back to discovery instead of retrying ~47 s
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
        if (role == "client") {
            sendBye("client_left")
            resetInternal()
        }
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

    // [P2] ================= Public API: call =================

    /** Client -> Host. */
    fun startVideoCall() = post {
        if (role != "client" || connection != "connected" || call != "idle") {
            emitError("CALL_NOT_ALLOWED", "Connect to a host before starting a call.")
            return@post
        }
        if (!hasMediaPermissions()) {
            emitError("PERMISSION_DENIED", "Camera and microphone permissions are required for a video call.")
            return@post
        }
        call = "outgoing"
        sendToPeer(MsgType.CALL_REQUEST) { put("name", deviceName) }
        cancelCallTimer()
        callTimer = schedule(RING_TIMEOUT_MS) {
            if (call == "outgoing") {
                sendToPeer(MsgType.CALL_CANCEL)
                endCallInternal("no_answer")
            }
        }
        emitState()
    }

    /** Host accepts the ringing call. */
    fun acceptCall() = post {
        if (role != "host" || call != "incoming") return@post
        if (!hasMediaPermissions()) {
            emitError("PERMISSION_DENIED", "Camera and microphone permissions are required to accept the call.")
            return@post
        }
        call = "connecting"
        startMedia()
        sendToPeer(MsgType.CALL_ACCEPT) // client will now send the offer
        emitState()
    }

    fun rejectCall() = post {
        if (role != "host" || call != "incoming") return@post
        sendToPeer(MsgType.CALL_REJECT) { put("reason", "declined") }
        endCallInternal("local_declined")
    }

    /** Cancel an outgoing call, decline an incoming one, or hang up an active one. */
    fun endCall() = post {
        when (call) {
            "idle" -> return@post
            "incoming" -> sendToPeer(MsgType.CALL_REJECT) { put("reason", "declined") }
            "outgoing" -> sendToPeer(MsgType.CALL_CANCEL)
            else -> sendToPeer(MsgType.HANGUP) { put("reason", "remote_hangup") }
        }
        endCallInternal("local_hangup")
    }

    fun toggleMicrophone() = post {
        if (engine == null) return@post
        micEnabled = !micEnabled
        applyLocalMedia()
        sendMediaState()
        emitState()
    }

    fun toggleCamera() = post {
        if (engine == null) return@post
        camEnabled = !camEnabled
        applyLocalMedia()
        sendMediaState()
        emitState()
    }

    fun switchCamera() = post {
        val e = engine ?: return@post
        if (!camEnabled) return@post // capturer is stopped; nothing to switch
        val seq = callSeq
        e.switchCamera { isFront ->
            post {
                if (seq != callSeq) return@post
                frontCamera = isFront
                emitState()
            }
        }
    }

    // ================= Public API: app lifecycle =================

    fun onAppForeground() = post {
        appInForeground = true
        cancelBackgroundLeave()
        updateDiscovery()
        if (engine != null) {
            ensureCallService()                        // deferred if the call started in background
            if (audioInterrupted) audio.requestFocus() // permanent focus loss: take it back
            applyLocalMedia()                          // resume the camera
            sendMediaState()
            emitState()
        }
        if (role == "client" && connection == "reconnecting" && client == null) {
            reconnectTask?.cancel(false)
            openClient()
        }
    }

    /** Video pauses (camera released); audio keeps flowing via the foreground service. */
    fun onAppBackground() = post {
        appInForeground = false
        updateDiscovery()          // stop NSD scanning while nobody is looking
        scheduleBackgroundLeave()  // outside a call: leave the room after a short grace period
        if (engine != null) {
            applyLocalMedia()
            sendMediaState()
            emitState()
        }
    }

    /** Activity finished (Back out of the app, or swiped from Recents without a call): leave now. */
    fun onAppClosed() = post {
        cancelBackgroundLeave()
        if (call == "idle") leaveRoom("app_closed")
    }

    fun getStateBlocking(): Map<String, Any?> =
        try {
            exec.submit(Callable { snapshot() }).get(1, TimeUnit.SECONDS)
        } catch (e: Exception) {
            mapOf("role" to "none", "connection" to "idle")
        }

    fun release() {
        runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        CallService.onTaskRemovedHook = null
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

    /**
     * Host: the client's socket is gone. If it said BYE it left on purpose, so any call ends now.
     * Otherwise only a ringing call ends; an active call keeps going (media is peer-to-peer) while the
     * client reconnects, and ICE recovery decides if it is lost.
     */
    private fun onHostPeerGone(reason: String, leftOnPurpose: Boolean) {
        peerConn = null
        peerClientId = null
        if (call == "incoming" || (leftOnPurpose && call != "idle")) endCallInternal("peer_left")
        if (call == "idle") peerName = null
        connection = "listening"
        emitEvent("peerDisconnected", mapOf("reason" to reason))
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
        // Signaling came back mid-call: re-sync media state; restart ICE if media is broken too.
        if (engine != null) {
            awaitingAnswer = false
            sendMediaState()
            if (call == "reconnecting") scheduleIceRestart(0)
        }
        emitEvent("peerConnected", mapOf("name" to hostName))
        emitState()
    }

    private fun scheduleReconnect() {
        // While a call exists keep retrying; the ICE recovery timer decides when the call is lost.
        if (reconnectAttempt >= MAX_RECONNECT_ATTEMPTS && call == "idle") {
            failClient("RECONNECT_FAILED", "Lost connection to the host and could not reconnect.")
            return
        }
        val delay = minOf(MAX_BACKOFF_MS, 1000L shl reconnectAttempt)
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
        if (call != "idle") endCallInternal("peer_left") // [P2]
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

    // [P2] ================= Call signaling =================

    private fun handlePeerMessage(msg: JSONObject) {
        when (msg.optString("type")) {
            MsgType.CALL_REQUEST -> if (role == "host") onCallRequest(msg)
            // "connecting": the client cancelled at the same moment we accepted.
            MsgType.CALL_CANCEL -> if (role == "host" && (call == "incoming" || call == "connecting")) {
                endCallInternal("cancelled")
            }
            MsgType.CALL_ACCEPT -> if (role == "client") {
                // Accept crossed our cancel: tell the host so it doesn't sit on "Connecting…" with the camera on.
                if (call == "idle") sendToPeer(MsgType.HANGUP) { put("reason", "cancelled") }
                else onCallAccepted()
            }
            MsgType.CALL_REJECT -> if (role == "client" && call == "outgoing") {
                endCallInternal(msg.optString("reason", "declined"))
            }
            MsgType.OFFER -> onRemoteOffer(msg.optString("sdp"))
            MsgType.ANSWER -> onRemoteAnswer(msg.optString("sdp"))
            MsgType.ICE -> engine?.addRemoteIceCandidate(
                IceCandidate(msg.optString("sdpMid"), msg.optInt("sdpMLineIndex"), msg.optString("candidate")),
            )
            MsgType.MEDIA_STATE -> {
                // Peer thinks a call exists but we already ended it: tell it.
                if (engine == null) {
                    if (call == "idle") sendToPeer(MsgType.HANGUP) { put("reason", "connection_lost") }
                    return
                }
                remoteMic = msg.optBoolean("mic", true)
                remoteCam = msg.optBoolean("cam", true)
                remoteBackground = msg.optBoolean("bg", false)
                emitState()
            }
            MsgType.ICE_RESTART_REQUEST -> if (role == "client" && engine != null) {
                awaitingAnswer = false
                restartIceAsOfferer()
            }
            MsgType.HANGUP -> endCallInternal(msg.optString("reason", "remote_hangup").ifEmpty { "remote_hangup" })
        }
    }

    private fun onCallRequest(msg: JSONObject) {
        if (call != "idle") {
            sendToPeer(MsgType.CALL_REJECT) { put("reason", "busy") }
            return
        }
        call = "incoming"
        peerName = msg.optString("name", peerName ?: "Unknown device")
        emitEvent("incomingCall", mapOf("name" to peerName))
        emitState()
    }

    /** Client: host accepted -> start media and send the offer. */
    private fun onCallAccepted() {
        if (call != "outgoing") return
        call = "connecting"
        val seq = startMedia()
        awaitingAnswer = true
        engine?.createOffer { sdp, err ->
            post {
                if (seq != callSeq) return@post
                if (sdp == null) failCall(err ?: "createOffer failed")
                else sendToPeer(MsgType.OFFER) { put("sdp", sdp) }
            }
        }
        emitState()
    }

    /** Host: got the offer -> answer it. */
    private fun onRemoteOffer(sdp: String) {
        val e = engine ?: run {
            sendToPeer(MsgType.HANGUP) { put("reason", "connection_lost") } // stale offer for an ended call
            return
        }
        val seq = callSeq
        e.setRemoteDescription(SessionDescription.Type.OFFER, sdp) { err ->
            post {
                if (seq != callSeq) return@post
                if (err != null) { failCall(err); return@post }
                engine?.createAnswer { answer, err2 ->
                    post {
                        if (seq != callSeq) return@post
                        if (answer == null) failCall(err2 ?: "createAnswer failed")
                        else sendToPeer(MsgType.ANSWER) { put("sdp", answer) }
                    }
                }
            }
        }
    }

    /** Client: got the answer. */
    private fun onRemoteAnswer(sdp: String) {
        val e = engine ?: return
        val seq = callSeq
        awaitingAnswer = false
        e.setRemoteDescription(SessionDescription.Type.ANSWER, sdp) { err ->
            post {
                if (seq != callSeq || err == null) return@post
                // A late answer to an abandoned restart offer can fail; recovery will retry.
                if (call == "reconnecting") Log.w(TAG, "Ignoring answer during recovery: $err")
                else failCall(err)
            }
        }
    }

    // ================= Media recovery (ICE restart) =================

    private fun enterRecovery(restartDelayMs: Long) {
        if (call == "active") call = "reconnecting"
        if (recoveryTimer == null) {
            val seq = callSeq
            recoveryTimer = schedule(ICE_RECOVERY_TIMEOUT_MS) {
                if (seq == callSeq && call == "reconnecting") {
                    sendToPeer(MsgType.HANGUP) { put("reason", "connection_lost") }
                    endCallInternal("connection_lost")
                }
            }
        }
        scheduleIceRestart(restartDelayMs)
    }

    private fun scheduleIceRestart(delayMs: Long) {
        iceRestartTask?.cancel(false)
        val seq = callSeq
        iceRestartTask = schedule(delayMs) {
            if (seq != callSeq || call != "reconnecting") return@schedule
            awaitingAnswer = false
            when (role) {
                "client" -> restartIceAsOfferer()
                "host" -> sendToPeer(MsgType.ICE_RESTART_REQUEST)
            }
            scheduleIceRestart(ICE_RESTART_RETRY_MS)
        }
    }

    /** Only the client ever creates offers, so there is never offer "glare". */
    private fun restartIceAsOfferer() {
        val e = engine ?: return
        if (awaitingAnswer || connection != "connected") return // no signaling: onJoined() retries
        awaitingAnswer = true
        val seq = callSeq
        e.createOffer(iceRestart = true) { sdp, err ->
            post {
                if (seq != callSeq) return@post
                if (sdp == null) {
                    awaitingAnswer = false
                    Log.w(TAG, "ICE restart offer failed: $err")
                } else {
                    sendToPeer(MsgType.OFFER) { put("sdp", sdp) }
                }
            }
        }
    }

    private fun cancelRecovery() {
        recoveryTimer?.cancel(false)
        recoveryTimer = null
        iceRestartTask?.cancel(false)
        iceRestartTask = null
    }

    // ================= Local media policy =================

    /** Sent mic = user choice AND we hold audio focus. Sent cam = user choice AND app in foreground. */
    private fun applyLocalMedia() {
        val e = engine ?: return
        e.setMicEnabled(micEnabled && !audioInterrupted)
        e.setCameraEnabled(camEnabled && appInForeground)
    }

    private fun onAudioFocusChanged(hasFocus: Boolean) {
        if (engine == null || audioInterrupted == !hasFocus) return
        audioInterrupted = !hasFocus
        applyLocalMedia()
        sendMediaState()
        emitState()
    }

    private fun ensureCallService() {
        if (serviceRunning || !appInForeground) return
        serviceRunning = CallService.start(appContext, peerName)
    }

    private fun stopCallService() {
        if (!serviceRunning) return
        serviceRunning = false
        CallService.stop(appContext)
    }

    /** Creates engine + local media + PeerConnection. Returns this call's sequence id. */
    private fun startMedia(): Int {
        cancelCallTimer()
        val seq = ++callSeq
        audio.start()
        val e = WebRtcEngine(appContext, makeEngineListener(seq))
        engine = e
        e.startLocalMedia()
        frontCamera = e.isFrontCamera
        e.createPeerConnection()
        ensureCallService()
        applyLocalMedia() 
        callTimer = schedule(MEDIA_CONNECT_TIMEOUT_MS) {
            if (seq == callSeq && call == "connecting") {
                sendToPeer(MsgType.HANGUP) { put("reason", "connect_timeout") }
                endCallInternal("connect_timeout")
            }
        }
        return seq
    }

    private fun makeEngineListener(seq: Int) = object : WebRtcEngine.Listener {
        override fun onLocalIceCandidate(candidate: IceCandidate) = post {
            if (seq != callSeq) return@post
            sendToPeer(MsgType.ICE) {
                put("candidate", candidate.sdp)
                put("sdpMid", candidate.sdpMid)
                put("sdpMLineIndex", candidate.sdpMLineIndex)
            }
        }

        override fun onIceConnectionChange(state: IceConnectionState) = post {
            if (seq != callSeq || engine == null) return@post
            iceState = state.name.lowercase()
            when (state) {
                IceConnectionState.CONNECTED, IceConnectionState.COMPLETED ->
                    if (call == "connecting" || call == "reconnecting") {
                        call = "active"
                        cancelCallTimer()
                        cancelRecovery()
                    }
                // DISCONNECTED often heals by itself: wait a moment, then restart ICE.
                IceConnectionState.DISCONNECTED ->
                    if (call == "active" || call == "reconnecting") enterRecovery(ICE_RESTART_DELAY_MS)
                IceConnectionState.FAILED -> when (call) {
                    "connecting" -> { failCall("Media connection failed."); return@post }
                    "active", "reconnecting" -> enterRecovery(0)
                    else -> {}
                }
                else -> {}
            }
            emitState()
        }

        override fun onError(message: String) = post {
            if (seq == callSeq) emitError("MEDIA_ERROR", message)
        }
    }

    private fun failCall(message: String) {
        emitError("MEDIA_ERROR", message)
        sendToPeer(MsgType.HANGUP) { put("reason", "connection_failed") }
        endCallInternal("connection_failed")
    }

    /** The ONE place a call ends: releases every media resource and resets call state. */
    private fun endCallInternal(reason: String) {
        if (call == "idle") return
        cancelCallTimer()
        cancelRecovery()
        callSeq++ // invalidate pending callbacks from this call
        engine?.dispose()
        engine = null
        audio.stop()
        stopCallService()
        call = "idle"
        iceState = "new"
        micEnabled = true
        camEnabled = true
        frontCamera = true
        remoteMic = true
        remoteCam = true
        audioInterrupted = false
        remoteBackground = false
        awaitingAnswer = false
        emitEvent("callEnded", mapOf("reason" to reason))
        if (!appInForeground) scheduleBackgroundLeave() // call ended while we're in background
        emitState()
    }

    private fun sendMediaState() = sendToPeer(MsgType.MEDIA_STATE) {
        put("mic", micEnabled && !audioInterrupted)
        put("cam", camEnabled && appInForeground)
        put("bg", !appInForeground)
    }

    private fun sendToPeer(type: String, build: JSONObject.() -> Unit = {}) {
        val text = Signal.encode(type, build)
        when (role) {
            "host" -> peerConn?.safeSend(text)
            "client" -> client?.safeSend(text)
        }
    }

    private fun cancelCallTimer() {
        callTimer?.cancel(false)
        callTimer = null
    }

    private fun hasMediaPermissions(): Boolean =
        listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all {
            ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
        }

    // ================= Shared internals =================

    private fun onNetworkChanged(available: Boolean) {
        val ips = NetUtils.localIpv4Addresses()
        if (ips != localIps) { localIps = ips; emitState() }
        if (role == "host" && ips != hostIps) { hostIps = ips; emitState() }
        if (available && role == "client" && connection == "reconnecting" && client == null) {
            reconnectTask?.cancel(false)
            openClient()
        }
        // network came (back) while media is broken -> restart ICE now
        if (available && call == "reconnecting") scheduleIceRestart(NETWORK_RESTART_DELAY_MS)
    }

    // ================= Leave-room policy =================

    /**
     * App went to background with NO call running: keep the room for a short grace period (quick app
     * switch, notification shade, permission dialog), then leave it so the other phone isn't left
     * "connected" to someone who walked away. During a call nothing happens: the foreground service
     * keeps the call alive (Phase 3).
     */
    private fun scheduleBackgroundLeave() {
        cancelBackgroundLeave()
        if (role == "none" || call != "idle") return
        backgroundLeaveTask = schedule(BACKGROUND_LEAVE_MS) {
            if (!appInForeground && call == "idle" && role != "none") leaveRoom("background")
        }
    }

    private fun cancelBackgroundLeave() {
        backgroundLeaveTask?.cancel(false)
        backgroundLeaveTask = null
    }

    /** Tell the peer we are leaving on purpose, so it stops instead of auto-reconnecting. */
    private fun sendBye(reason: String) {
        if (call != "idle") sendToPeer(MsgType.HANGUP) { put("reason", "peer_left") }
        sendToPeer(MsgType.BYE) { put("reason", reason) }
    }

    /** Leave on purpose (background timeout / app closed). */
    private fun leaveRoom(reason: String) {
        if (role == "none") return
        sendBye(reason)
        resetInternal()
        leftReason = reason
        emitEvent("roomLeft", mapOf("reason" to reason))
        emitState()
    }

    /** Client: host closed the room on purpose -> back to discovery, no reconnect attempts. */
    private fun onHostLeft() {
        if (role != "client") return
        resetInternal()
        leftReason = "host_left"
        emitEvent("peerDisconnected", mapOf("reason" to "host_left"))
        emitState()
    }

    private fun updateDiscovery(restart: Boolean = false) {
        // User-requested scanning only while visible; reconnect-recovery scanning may run in background.
        val want = recoveryDiscovery || (userDiscovery && appInForeground)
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
        leftReason = null
        cancelBackgroundLeave()
        // [P2] end any call first, while the socket still exists to tell the peer
        if (call != "idle") {
            sendToPeer(MsgType.HANGUP) { put("reason", "peer_left") }
            endCallInternal("local_hangup")
        }
        // client side
        reconnectTask?.cancel(false)
        reconnectTask = null
        client?.let { client = null; it.close() }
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

        // [P2]
        "call" to call,
        "micEnabled" to micEnabled,
        "camEnabled" to camEnabled,
        "frontCamera" to frontCamera,
        "remoteMic" to remoteMic,
        "remoteCam" to remoteCam,
        "iceState" to iceState,

        // [P3]
        "audioInterrupted" to audioInterrupted,
        "remoteBackground" to remoteBackground,
        // [UI]
        "localIps" to localIps,
        "leftReason" to leftReason,
        "peerIp" to peerIp(),
    )

    /** Host: the client's address from its socket. Client: the host it dialed. */
    private fun peerIp(): String? = when (role) {
        "host" -> peerConn?.remoteSocketAddress?.address?.hostAddress
        "client" -> targetIp
        else -> null
    }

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
        private const val RING_TIMEOUT_MS = 30_000L          // [P2] unanswered call
        private const val MEDIA_CONNECT_TIMEOUT_MS = 20_000L // [P2] accepted but ICE never connected
        private const val CLOSE_NORMAL = 1000
        private const val CLOSE_POLICY = 1008
        private const val ROOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        private const val ICE_RECOVERY_TIMEOUT_MS = 20_000L
        private const val ICE_RESTART_DELAY_MS = 2_000L
        private const val ICE_RESTART_RETRY_MS = 5_000L
        private const val NETWORK_RESTART_DELAY_MS = 500L
        private const val BACKGROUND_LEAVE_MS = 30_000L      // outside a call: leave room after 30 s in background
    }
}