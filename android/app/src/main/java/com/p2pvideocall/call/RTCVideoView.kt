package com.p2pvideocall.call

import android.content.Context
import android.widget.FrameLayout

/**
 * Native view that renders the local or remote stream. Attaches to a ProxyVideoSink while on screen.
 * Uses a TextureView renderer (not SurfaceView) so no window "holes" are left after a call.
 */
class RTCVideoView(context: Context) : FrameLayout(context) {

    private val renderer = TextureViewRenderer(context)
    private var streamType = "remote"
    private var attachedTo: ProxyVideoSink? = null

    init {
        addView(renderer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setStreamType(type: String) {
        if (type == streamType) return
        streamType = type
        if (isAttachedToWindow) attach()
    }

    fun setMirror(mirror: Boolean) = renderer.setMirror(mirror)

    /** Kept for API compatibility: a TextureView is ordinary view content, so z-order just follows the layout. */
    @Suppress("UNUSED_PARAMETER")
    fun setZOrderMediaOverlay(onTop: Boolean) {}

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        renderer.init(EglProvider.context)
        attach()
    }

    override fun onDetachedFromWindow() {
        detach()
        renderer.clearImage()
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
        renderer.release()
    }
}
