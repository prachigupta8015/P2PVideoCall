package com.p2pvideocall.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/** Puts audio into call mode and routes to speaker (or headset if one is plugged in). Restores on stop. */
@Suppress("DEPRECATION")
class AudioController(context: Context) {

    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var active = false
    private var savedMode = AudioManager.MODE_NORMAL
    private var savedSpeaker = false

    fun start() {
        if (active) return
        active = true
        savedMode = am.mode
        savedSpeaker = am.isSpeakerphoneOn
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        applyRoute()
    }

    fun stop() {
        if (!active) return
        active = false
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