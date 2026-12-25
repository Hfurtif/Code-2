package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Règles pures de routage audio pour la conversation mains libres.
 * Testables sur JVM sans émulateur.
 */
object AudioRoutingPolicy {
    const val SPEECH_OUTPUT_USAGE: Int = AudioAttributes.USAGE_MEDIA
    const val SPEECH_CONTENT_TYPE: Int = AudioAttributes.CONTENT_TYPE_SPEECH

    private val EXTERNAL_HEADSET_TYPES: Set<Int> = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        31 // AudioDeviceInfo.TYPE_BLE_HEADSET (API 31+)
    )

    fun isExternalHeadsetOrBluetoothType(deviceType: Int): Boolean {
        return deviceType in EXTERNAL_HEADSET_TYPES
    }

    /**
     * Détermine s'il faut forcer le haut-parleur en mode anti-écho.
     * - Jamais si un casque filaire ou Bluetooth est branché.
     * - Jamais si le mode anti-écho est désactivé (le routage USAGE_MEDIA standard suffit).
     */
    fun shouldForceSpeakerphone(
        antiEchoMode: Boolean,
        hasExternalHeadsetOrBluetooth: Boolean
    ): Boolean = antiEchoMode && !hasExternalHeadsetOrBluetooth

    /**
     * Ne jamais activer un mode appel (MODE_IN_COMMUNICATION / MODE_IN_CALL).
     */
    fun allowsCallMode(): Boolean = false
}

/**
 * Gère le routage haut-parleur / casque pendant une session vocale active.
 * - Par défaut : AudioTrack utilise USAGE_MEDIA + CONTENT_TYPE_SPEECH, donc la voix sort
 *   sur le haut-parleur principal (ou le casque/Bluetooth s'il est branché), contrôlée par
 *   le volume multimédia.
 * - En mode anti-écho (et seulement sans casque/Bluetooth) : force le haut-parleur via
 *   setCommunicationDevice (Android 12+) ou isSpeakerphoneOn (Android < 12), sans jamais
 *   basculer AudioManager en mode appel.
 */
class AudioOutputRouter(private val context: Context) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile
    private var antiEchoEnabled: Boolean = false

    @Volatile
    private var appliedSpeakerForce: Boolean = false

    @Volatile
    private var previousSpeakerphoneOn: Boolean? = null

    private var deviceCallback: AudioDeviceCallback? = null

    fun applyRouting(antiEchoMode: Boolean) {
        antiEchoEnabled = antiEchoMode
        registerDeviceCallbackIfNeeded()
        updateRoutingNow()
    }

    fun updateAntiEchoMode(antiEchoMode: Boolean) {
        antiEchoEnabled = antiEchoMode
        updateRoutingNow()
    }

    fun restore() {
        unregisterDeviceCallback()
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (appliedSpeakerForce) {
                    manager.clearCommunicationDevice()
                }
            } else {
                previousSpeakerphoneOn?.let { prev ->
                    @Suppress("DEPRECATION")
                    manager.isSpeakerphoneOn = prev
                }
            }
        }
        appliedSpeakerForce = false
        previousSpeakerphoneOn = null
    }

    fun hasExternalHeadsetOrBluetooth(): Boolean {
        val manager = audioManager ?: return false
        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(it.type) }
    }

    private fun updateRoutingNow() {
        val manager = audioManager ?: return
        val hasExternal = hasExternalHeadsetOrBluetooth()
        val forceSpeaker = AudioRoutingPolicy.shouldForceSpeakerphone(
            antiEchoMode = antiEchoEnabled,
            hasExternalHeadsetOrBluetooth = hasExternal
        )

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (forceSpeaker) {
                    val speaker = manager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        manager.setCommunicationDevice(speaker)
                        appliedSpeakerForce = true
                    }
                } else if (appliedSpeakerForce) {
                    manager.clearCommunicationDevice()
                    appliedSpeakerForce = false
                }
            } else {
                if (forceSpeaker) {
                    if (previousSpeakerphoneOn == null) {
                        @Suppress("DEPRECATION")
                        previousSpeakerphoneOn = manager.isSpeakerphoneOn
                    }
                    @Suppress("DEPRECATION")
                    manager.isSpeakerphoneOn = true
                    appliedSpeakerForce = true
                } else if (appliedSpeakerForce) {
                    @Suppress("DEPRECATION")
                    manager.isSpeakerphoneOn = previousSpeakerphoneOn ?: false
                    previousSpeakerphoneOn = null
                    appliedSpeakerForce = false
                }
            }
        }
    }

    private fun registerDeviceCallbackIfNeeded() {
        if (deviceCallback != null) return
        val manager = audioManager ?: return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                updateRoutingNow()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                updateRoutingNow()
            }
        }
        deviceCallback = callback
        runCatching {
            manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
    }

    private fun unregisterDeviceCallback() {
        val manager = audioManager ?: return
        val cb = deviceCallback ?: return
        deviceCallback = null
        runCatching { manager.unregisterAudioDeviceCallback(cb) }
    }
}
