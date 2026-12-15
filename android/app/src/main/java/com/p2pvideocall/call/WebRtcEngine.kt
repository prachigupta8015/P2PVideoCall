package com.p2pvideocall.call

import android.content.Context
import android.util.Log
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * One instance per call. Owns capturer, tracks and the PeerConnection, and releases them in
 * a fixed order in dispose(). The PeerConnectionFactory is app-scoped and reused.
 */
class WebRtcEngine(context: Context, private val listener: Listener) {

    interface Listener {
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onIceConnectionChange(state: PeerConnection.IceConnectionState)
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    private val factory = getFactory(appContext)

    private var pc: PeerConnection? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localVideo: VideoTrack? = null
    private var localAudio: AudioTrack? = null
    private var remoteVideo: VideoTrack? = null
    private var capturing = false
    private var disposed = false

    private val iceLock = Any()
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false

    @Volatile
    var isFrontCamera = true
        private set

    // ---------------- Local media ----------------

    fun startLocalMedia() {
        audioSource = factory.createAudioSource(MediaConstraints())
        localAudio = factory.createAudioTrack(AUDIO_TRACK_ID, audioSource)

        val cap = createCapturer(preferFront = true)
        if (cap == null) {
            listener.onError("No camera available on this device.")
            return
        }
        val helper = SurfaceTextureHelper.create("CaptureThread", EglProvider.context)
        val source = factory.createVideoSource(cap.isScreencast)
        cap.initialize(helper, appContext, source.capturerObserver)
        cap.startCapture(WIDTH, HEIGHT, FPS)
        capturing = true

        val track = factory.createVideoTrack(VIDEO_TRACK_ID, source)
        track.addSink(VideoSinks.local)

        capturer = cap
        surfaceHelper = helper
        videoSource = source
        localVideo = track
    }

    fun setMicEnabled(enabled: Boolean) {
        localAudio?.setEnabled(enabled)
    }

    /** Camera off = track disabled AND capture stopped, so the camera hardware (and LED) is released. */
    fun setCameraEnabled(enabled: Boolean) {
        localVideo?.setEnabled(enabled)
        if (enabled) {
            startCapture()
        } else {
            stopCapture()
            VideoSinks.local.clearImage()
        }
    }

    fun switchCamera(onDone: (Boolean) -> Unit) {
        val cap = capturer ?: return onDone(isFrontCamera)
        cap.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                isFrontCamera = isFront
                onDone(isFront)
            }
            override fun onCameraSwitchError(error: String?) {
                listener.onError("Could not switch camera: $error")
                onDone(isFrontCamera)
            }
        })
    }

    private fun startCapture() {
        val cap = capturer ?: return
        if (!capturing) {
            cap.startCapture(WIDTH, HEIGHT, FPS)
            capturing = true
        }
    }

    private fun stopCapture() {
        val cap = capturer ?: return
        if (capturing) {
            try { cap.stopCapture() } catch (e: InterruptedException) { Thread.currentThread().interrupt() }
            capturing = false
        }
    }

    private fun createCapturer(preferFront: Boolean): CameraVideoCapturer? {
        val enumerator: CameraEnumerator =
            if (Camera2Enumerator.isSupported(appContext)) Camera2Enumerator(appContext) else Camera1Enumerator(true)
        val names = enumerator.deviceNames
        val name = names.firstOrNull { enumerator.isFrontFacing(it) == preferFront } ?: names.firstOrNull() ?: return null
        isFrontCamera = enumerator.isFrontFacing(name)
        return enumerator.createCapturer(name, cameraEvents)
    }

    private val cameraEvents = object : CameraVideoCapturer.CameraEventsHandler {
        override fun onCameraError(error: String?) = listener.onError("Camera error: $error")
        override fun onCameraDisconnected() { Log.w(TAG, "Camera disconnected") }
        override fun onCameraFreezed(error: String?) { Log.w(TAG, "Camera frozen: $error") }
        override fun onCameraOpening(cameraName: String?) {}
        override fun onFirstFrameAvailable() {}
        override fun onCameraClosed() {}
    }

    // ---------------- Peer connection ----------------

    fun createPeerConnection() {
        // No STUN/TURN: only local "host" candidates -> works on the same LAN / hotspot only.
        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.DISABLED
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val peer = factory.createPeerConnection(config, pcObserver)
        if (peer == null) {
            listener.onError("Could not create the peer connection.")
            return
        }
        localAudio?.let { peer.addTrack(it, listOf(STREAM_ID)) }
        localVideo?.let { peer.addTrack(it, listOf(STREAM_ID)) }
        pc = peer
    }

    fun createOffer(iceRestart: Boolean = false, onResult: (String?, String?) -> Unit) {
        val peer = pc ?: return onResult(null, "No peer connection")
        if (iceRestart) peer.restartIce()
        peer.createOffer(object : SdpAdapter() {
            override fun onCreateSuccess(sdp: SessionDescription) = setLocal(peer, sdp, onResult)
            override fun onCreateFailure(error: String?) = onResult(null, "createOffer: $error")
        }, MediaConstraints())
    }

    fun createAnswer(onResult: (String?, String?) -> Unit) {
        val peer = pc ?: return onResult(null, "No peer connection")
        peer.createAnswer(object : SdpAdapter() {
            override fun onCreateSuccess(sdp: SessionDescription) = setLocal(peer, sdp, onResult)
            override fun onCreateFailure(error: String?) = onResult(null, "createAnswer: $error")
        }, MediaConstraints())
    }

    private fun setLocal(peer: PeerConnection, sdp: SessionDescription, onResult: (String?, String?) -> Unit) {
        peer.setLocalDescription(object : SdpAdapter() {
            override fun onSetSuccess() = onResult(sdp.description, null)
            override fun onSetFailure(error: String?) = onResult(null, "setLocalDescription: $error")
        }, sdp)
    }

    fun setRemoteDescription(type: SessionDescription.Type, sdp: String, onResult: (String?) -> Unit) {
        val peer = pc ?: return onResult("No peer connection")
        peer.setRemoteDescription(object : SdpAdapter() {
            override fun onSetSuccess() {
                drainPendingIce()
                onResult(null)
            }
            override fun onSetFailure(error: String?) = onResult("setRemoteDescription: $error")
        }, SessionDescription(type, sdp))
    }

    /** Candidates can arrive before the remote SDP; adding them early fails, so queue them. */
    fun addRemoteIceCandidate(candidate: IceCandidate) {
        synchronized(iceLock) {
            if (!remoteDescriptionSet) {
                pendingRemoteIce.add(candidate)
                return
            }
        }
        pc?.addIceCandidate(candidate)
    }

    private fun drainPendingIce() {
        val queued = synchronized(iceLock) {
            remoteDescriptionSet = true
            pendingRemoteIce.toList().also { pendingRemoteIce.clear() }
        }
        queued.forEach { pc?.addIceCandidate(it) }
    }

    private val pcObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) =
            listener.onIceConnectionChange(state)
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(candidate: IceCandidate) = listener.onLocalIceCandidate(candidate)
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track()
            if (track is VideoTrack) {
                synchronized(this@WebRtcEngine) {
                    if (!disposed) {
                        remoteVideo = track
                        track.addSink(VideoSinks.remote)
                    }
                }
            }
        }
    }

    // ---------------- Teardown ----------------

    /** Order matters: stop frames -> detach sinks -> close PC -> tracks -> sources -> capturer -> helper. */
    fun dispose() {
        synchronized(this) {
            if (disposed) return
            disposed = true
        }
        stopCapture()
        localVideo?.removeSink(VideoSinks.local)
        remoteVideo?.removeSink(VideoSinks.remote)
        pc?.dispose()
        localVideo?.dispose()
        localAudio?.dispose()
        videoSource?.dispose()
        audioSource?.dispose()
        capturer?.dispose()
        surfaceHelper?.dispose()

        pc = null; remoteVideo = null; localVideo = null; localAudio = null
        videoSource = null; audioSource = null; capturer = null; surfaceHelper = null
        synchronized(iceLock) {
            pendingRemoteIce.clear()
            remoteDescriptionSet = false
        }
        VideoSinks.local.clearImage()
        VideoSinks.remote.clearImage()
    }

    private open class SdpAdapter : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        private const val TAG = "WebRtcEngine"
        private const val STREAM_ID = "p2pcall"
        private const val AUDIO_TRACK_ID = "audio0"
        private const val VIDEO_TRACK_ID = "video0"
        private const val WIDTH = 1280
        private const val HEIGHT = 720
        private const val FPS = 30

        @Volatile
        private var sharedFactory: PeerConnectionFactory? = null

        @Synchronized
        private fun getFactory(ctx: Context): PeerConnectionFactory {
            sharedFactory?.let { return it }
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(ctx).createInitializationOptions(),
            )
            val egl = EglProvider.context
            val adm = JavaAudioDeviceModule.builder(ctx)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            val f = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl))
                .createPeerConnectionFactory()
            adm.release() // the factory keeps its own reference (same as Google's AppRTC sample)
            sharedFactory = f
            return f
        }
    }
}