package com.p2pvideocall.call

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.WritableArray
import com.facebook.react.bridge.WritableMap
import com.facebook.react.module.annotations.ReactModule
import com.p2pvideocall.specs.NativeP2PCallSpec
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.UiThreadUtil

@ReactModule(name = NativeP2PCallSpec.NAME)
class P2PCallModule(reactContext: ReactApplicationContext) :
    NativeP2PCallSpec(reactContext), CallManager.Emitter, LifecycleEventListener {

    private val manager = CallManager(reactContext, this)

    init {
        // background / foreground -> CallManager. Removed again in invalidate().
        reactContext.addLifecycleEventListener(this)
    }

    override fun startLocalServer() = manager.startLocalServer()
    override fun stopLocalServer() = manager.stopLocalServer()
    override fun startDiscovery() = manager.startDiscovery()
    override fun stopDiscovery() = manager.stopDiscovery()
    override fun connectToHost(ip: String, port: Double, roomId: String) =
        manager.connectToHost(ip.trim(), port.toInt(), roomId.trim().uppercase())
    override fun reconnect() = manager.reconnect()
    override fun disconnect() = manager.disconnect()
    override fun startVideoCall() = manager.startVideoCall()
    override fun acceptCall() = manager.acceptCall()
    override fun rejectCall() = manager.rejectCall()
    override fun endCall() = manager.endCall()
    override fun switchCamera() = manager.switchCamera()
    override fun toggleMicrophone() = manager.toggleMicrophone()
    override fun toggleCamera() = manager.toggleCamera()
    override fun getState(): WritableMap = toWritableMap(manager.getStateBlocking())

    /** [UI] "Copy details" on the Host lobby (RN core has no clipboard API any more). */
    override fun copyToClipboard(text: String) {
        UiThreadUtil.runOnUiThread {
            val cm = reactApplicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("NearCall room", text))
        }
    }
    
    // Activity lifecycle
    override fun onHostResume() = manager.onAppForeground()
    override fun onHostPause() = manager.onAppBackground()
    override fun onHostDestroy() {}

    /** Every native event goes out on ONE channel; JS keeps a single subscription. */
    override fun emit(type: String, payload: Map<String, Any?>) {
        val ctx = reactApplicationContext
        if (!ctx.hasActiveReactInstance()) return
        val map = toWritableMap(payload).apply { putString("type", type) }
        ctx.emitDeviceEvent(EVENT_NAME, map)
    }

    /** JS reload / app teardown: release sockets, NSD, timers. */
    override fun invalidate() {
        reactApplicationContext.removeLifecycleEventListener(this)
        manager.release()
        super.invalidate()
    }

    companion object {
        const val EVENT_NAME = "P2PCallEvent"
    }
}

internal fun toWritableMap(map: Map<*, *>): WritableMap {
    val out = Arguments.createMap()
    for ((k, v) in map) {
        val key = k.toString()
        when (v) {
            null -> out.putNull(key)
            is Boolean -> out.putBoolean(key, v)
            is Int -> out.putInt(key, v)
            is Number -> out.putDouble(key, v.toDouble())
            is String -> out.putString(key, v)
            is Map<*, *> -> out.putMap(key, toWritableMap(v))
            is List<*> -> out.putArray(key, toWritableArray(v))
            else -> out.putString(key, v.toString())
        }
    }
    return out
}

internal fun toWritableArray(list: List<*>): WritableArray {
    val out = Arguments.createArray()
    for (v in list) {
        when (v) {
            null -> out.pushNull()
            is Boolean -> out.pushBoolean(v)
            is Int -> out.pushInt(v)
            is Number -> out.pushDouble(v.toDouble())
            is String -> out.pushString(v)
            is Map<*, *> -> out.pushMap(toWritableMap(v))
            is List<*> -> out.pushArray(toWritableArray(v))
            else -> out.pushString(v.toString())
        }
    }
    return out
}