package com.p2pvideocall.call

import android.content.Context
import android.widget.FrameLayout
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

/** Native view that renders the local or remote stream. Attaches to a ProxyVideoSink while on screen. */
class RTCVideoView(context: Context) : FrameLayout(context) {

    private val renderer = SurfaceViewRenderer(context)
    private var streamType = "remote"
    private var initialized = false
    private var attachedTo: ProxyVideoSink? = null

    init {
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        renderer.setEnableHardwareScaler(true)
        addView(renderer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setStreamType(type: String) {
        if (type == streamType) return
        streamType = type
        if (initialized) attach()
    }

    fun setMirror(mirror: Boolean) = renderer.setMirror(mirror)

    /** Must be set before the surface is created; RN sets props before mounting, so this is fine. */
    fun setZOrderMediaOverlay(onTop: Boolean) = renderer.setZOrderMediaOverlay(onTop)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!initialized) {
            renderer.init(EglProvider.context, null)
            initialized = true
        }
        attach()
    }

    override fun onDetachedFromWindow() {
        detach()
        super.onDetachedFromWindow()
    }

    private fun attach() {
        detach()
        val sink = VideoSinks.forType(streamType)
        sink.addTarget(renderer)
        attachedTo = sink
    }

    private fun detach() {
        attachedTo?.removeTarget(renderer)
        attachedTo = null
    }

    fun release() {
        detach()
        if (initialized) {
            renderer.release()
            initialized = false
        }
    }
}