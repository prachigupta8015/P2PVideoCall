package com.p2pvideocall.call

import org.webrtc.EglBase

/** One EGL context for the whole app: shared by the encoder/decoder factory, capturer and every renderer. */
object EglProvider {
    val eglBase: EglBase by lazy { EglBase.create() }
    val context: EglBase.Context get() = eglBase.eglBaseContext
}