package com.p2pvideocall.call

import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Tracks always render into these fixed proxies; views attach/detach to the proxy whenever
 * they mount. Decouples React's view lifecycle from WebRTC's track lifecycle.
 */
class ProxyVideoSink : VideoSink {
    private val targets = CopyOnWriteArraySet<VideoSink>()

    fun addTarget(target: VideoSink) { targets.add(target) }
    fun removeTarget(target: VideoSink) { targets.remove(target) }

    override fun onFrame(frame: VideoFrame) {
        for (t in targets) t.onFrame(frame)
    }

    fun clearImage() {
        for (t in targets) (t as? SurfaceViewRenderer)?.clearImage()
    }
}

object VideoSinks {
    val local = ProxyVideoSink()
    val remote = ProxyVideoSink()
    fun forType(type: String): ProxyVideoSink = if (type == "local") local else remote
}