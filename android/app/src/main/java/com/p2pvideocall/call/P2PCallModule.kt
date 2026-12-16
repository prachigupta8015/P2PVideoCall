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
import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.Promise
import com.google.zxing.integration.android.IntentIntegrator

@ReactModule(name = NativeP2PCallSpec.NAME)
class P2PCallModule(reactContext: ReactApplicationContext) :
    NativeP2PCallSpec(reactContext), CallManager.Emitter, LifecycleEventListener {

    private val manager = CallManager(reactContext, this)

    /** [QR] Pending scanQrCode() call; only one scan at a time. */
    private var scanPromise: Promise? = null

    private val activityListener = object : BaseActivityEventListener() {
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
            if (requestCode != QR_REQUEST_CODE) return
            val promise = scanPromise ?: return
            scanPromise = null
            // contents == null when the user backed out of the scanner
            promise.resolve(IntentIntegrator.parseActivityResult(resultCode, data)?.contents)
        }
    }

    init {
        reactContext.addActivityEventListener(activityListener)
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

    /** [QR] Full-screen camera scanner (ZXing). JS checks the CAMERA permission first. */
    override fun scanQrCode(promise: Promise) {
        val activity = reactApplicationContext.currentActivity
            ?: return promise.reject("NO_ACTIVITY", "The app is not in the foreground.")
        if (scanPromise != null) return promise.reject("SCAN_IN_PROGRESS", "A scan is already open.")
        scanPromise = promise
        UiThreadUtil.runOnUiThread {
            try {
                IntentIntegrator(activity)
                    .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                    .setPrompt("Point the camera at the QR code on the host's screen")
                    .setBeepEnabled(false)
                    .setOrientationLocked(false)
                    .setRequestCode(QR_REQUEST_CODE)
                    .initiateScan()
            } catch (e: Exception) {
                scanPromise = null
                promise.reject("SCAN_FAILED", e.message ?: "Could not open the scanner", e)
            }
        }
    }

    /** [UI] "Copy details" on the Host lobby (RN core has no clipboard API any more). */
    override fun copyToClipboard(text: String) {
        UiThreadUtil.runOnUiThread {
            val cm = reactApplicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("NearCall room", text))
        }
    }
    
    /** Screen-off pauses the Activity, which would start the 30 s leave timer while someone waits in a room. */
    override fun setKeepScreenOn(on: Boolean) {
        UiThreadUtil.runOnUiThread {
            val window = reactApplicationContext.currentActivity?.window ?: return@runOnUiThread
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Activity lifecycle
    override fun onHostResume() = manager.onAppForeground()
    override fun onHostPause() = manager.onAppBackground()
    /** Only a real close (Back / swipe from Recents) leaves the room, not an Activity re-creation. */
    override fun onHostDestroy() {
        val activity = reactApplicationContext.currentActivity
        if (activity == null || activity.isFinishing) manager.onAppClosed()
    }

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
        reactApplicationContext.removeActivityEventListener(activityListener)
        scanPromise?.resolve(null)
        scanPromise = null
        manager.release()
        super.invalidate()
    }

    companion object {
        const val EVENT_NAME = "P2PCallEvent"
        private const val QR_REQUEST_CODE = 0x4E43 // "NC"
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