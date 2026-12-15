package com.p2pvideocall.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Call-mode audio + [P3] audio focus (phone call / other VoIP app interrupts us) +
 * [P3] re-routing when a headset is plugged/unplugged. Everything is restored in stop().
 */
@Suppress("DEPRECATION")
class AudioController(context: Context, private val onFocusChange: (Boolean) -> Unit) {

    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var active = false
    private var savedMode = AudioManager.MODE_NORMAL
    private var savedSpeaker = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (!active) return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Telephony often resets the mode during a GSM call; put call mode back.
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                applyRoute()
                onFocusChange(true)
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onFocusChange(false)
            else -> {} // LOSS_TRANSIENT_CAN_DUCK (notification sounds): keep talking
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { if (active) applyRoute() }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { if (active) applyRoute() }
    }

    fun start() {
        if (active) return
        active = true
        savedMode = am.mode
        savedSpeaker = am.isSpeakerphoneOn
        requestFocus()
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        applyRoute()
        am.registerAudioDeviceCallback(deviceCallback, main)
    }

    /** Ask for focus again (e.g. after a permanent loss, when the user comes back to the app). */
    fun requestFocus(): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setOnAudioFocusChangeListener(focusListener, main)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        } else {
            am.requestAudioFocus(focusListener, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN)
        } == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        onFocusChange(granted) // denied = e.g. a phone call is already ringing/active
        return granted
    }

    fun stop() {
        if (!active) return
        active = false
        am.unregisterAudioDeviceCallback(deviceCallback)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            am.abandonAudioFocus(focusListener)
        }
        focusRequest = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.clearCommunicationDevice()
        } else {
            am.isSpeakerphoneOn = savedSpeaker
        }
        am.mode = savedMode
    }

    private fun applyRoute() {
        val headset = findHeadset()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val target = headset
                ?: am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            target?.let { am.setCommunicationDevice(it) }
        } else {
            am.isSpeakerphoneOn = headset == null
        }
    }

    private fun findHeadset(): AudioDeviceInfo? {
        val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.availableCommunicationDevices
        } else {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }
        return devices.firstOrNull { it.type in HEADSET_TYPES }
    }

    companion object {
        private val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        )
    }
}