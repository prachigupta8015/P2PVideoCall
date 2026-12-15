package com.p2pvideocall.call

import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.viewmanagers.RTCVideoViewManagerDelegate
import com.facebook.react.viewmanagers.RTCVideoViewManagerInterface

@ReactModule(name = RTCVideoViewManager.NAME)
class RTCVideoViewManager :
    SimpleViewManager<RTCVideoView>(),
    RTCVideoViewManagerInterface<RTCVideoView> {

    private val delegate: ViewManagerDelegate<RTCVideoView> = RTCVideoViewManagerDelegate(this)

    override fun getDelegate(): ViewManagerDelegate<RTCVideoView> = delegate

    override fun getName(): String = NAME

    override fun createViewInstance(context: ThemedReactContext): RTCVideoView = RTCVideoView(context)

    override fun setStreamType(view: RTCVideoView, value: String?) = view.setStreamType(value ?: "remote")

    override fun setMirror(view: RTCVideoView, value: Boolean) = view.setMirror(value)

    override fun setZOrderMediaOverlay(view: RTCVideoView, value: Boolean) = view.setZOrderMediaOverlay(value)

    /** Release the EGL renderer when React removes the view: prevents GL/surface leaks. */
    override fun onDropViewInstance(view: RTCVideoView) {
        view.release()
        super.onDropViewInstance(view)
    }

    companion object {
        const val NAME = "RTCVideoView"
    }
}