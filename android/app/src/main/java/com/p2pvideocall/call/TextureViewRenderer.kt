package com.p2pvideocall.call

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * WebRTC video renderer backed by a TextureView instead of a SurfaceView.
 *
 * Why: a SurfaceView makes the window punch a "transparent region" hole for it. On some
 * devices (e.g. OnePlus / OxygenOS) that hole is not cleared after the SurfaceView is removed,
 * so after a call the app shows black bands over the UI. A TextureView is composed like any other
 * view: no holes, correct z-order (overlays draw on top of it), nothing left behind.
 *
 * Rendering is done by WebRTC's own EglRenderer; the layout aspect ratio is passed in so frames are
 * center-cropped to fill the view (same look as SCALE_ASPECT_FILL).
 */
class TextureViewRenderer(context: Context) : TextureView(context), TextureView.SurfaceTextureListener, VideoSink {

    private val eglRenderer = EglRenderer("NearCallTextureRenderer")
    private var initialized = false

    init {
        surfaceTextureListener = this
        isOpaque = false // nothing visible until the first frame arrives
    }

    fun init(sharedContext: EglBase.Context) {
        if (initialized) return
        eglRenderer.init(sharedContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
        initialized = true
        // The view may already have its SurfaceTexture (e.g. re-attached).
        surfaceTexture?.let { eglRenderer.createEglSurface(it) }
    }

    fun setMirror(mirror: Boolean) = eglRenderer.setMirror(mirror)

    fun clearImage() {
        if (initialized) eglRenderer.clearImage()
    }

    fun release() {
        if (!initialized) return
        initialized = false
        eglRenderer.release()
    }

    // ---------------- VideoSink ----------------

    override fun onFrame(frame: VideoFrame) {
        if (initialized) eglRenderer.onFrame(frame)
    }

    // ---------------- Layout ----------------

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) eglRenderer.setLayoutAspectRatio(w.toFloat() / h) // center-crop to fill
    }

    // ---------------- SurfaceTextureListener ----------------

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (initialized) eglRenderer.createEglSurface(surface)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        if (!initialized) return true
        // Release the EGL surface on the render thread BEFORE the SurfaceTexture goes away.
        val latch = CountDownLatch(1)
        eglRenderer.releaseEglSurface { latch.countDown() }
        try { latch.await(1, TimeUnit.SECONDS) } catch (e: InterruptedException) { Thread.currentThread().interrupt() }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
}
