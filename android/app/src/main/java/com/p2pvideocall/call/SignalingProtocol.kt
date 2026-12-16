package com.p2pvideocall.call

import org.java_websocket.WebSocket
import org.json.JSONObject

const val SIGNALING_PORT = 8089

object MsgType {
    const val HELLO = "hello"
    const val WELCOME = "welcome"
    const val REJECT = "reject"
    // Phase 2
    const val CALL_REQUEST = "call_request"
    const val CALL_CANCEL = "call_cancel"
    const val CALL_ACCEPT = "call_accept"
    const val CALL_REJECT = "call_reject"
    const val OFFER = "offer"
    const val ANSWER = "answer"
    const val ICE = "ice"
    const val MEDIA_STATE = "media_state"
    const val ICE_RESTART_REQUEST = "ice_restart_request"
    const val HANGUP = "hangup"
    const val BYE = "bye"   // sender is leaving the room on purpose: do NOT auto-reconnect
}

object Signal {
    fun encode(type: String, build: JSONObject.() -> Unit = {}): String =
        JSONObject().put("type", type).apply(build).toString()

    fun decode(text: String?): JSONObject? =
        try { text?.let { JSONObject(it) } } catch (e: Exception) { null }
}

/** send() throws if the socket already closed; we never want that to crash the state machine. */
fun WebSocket.safeSend(text: String): Boolean =
    try { send(text); true } catch (e: Exception) { false }