package com.example

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import com.example.voice.AudioRoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioRoutingPolicyTest {

    @Test
    fun defaultSpeechOutputUsesMediaAndSpeech() {
        assertEquals(AudioAttributes.USAGE_MEDIA, AudioRoutingPolicy.SPEECH_OUTPUT_USAGE)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, AudioRoutingPolicy.SPEECH_CONTENT_TYPE)
        assertFalse(AudioRoutingPolicy.allowsCallMode())
    }

    @Test
    fun externalHeadsetAndBluetoothTypesAreDetected() {
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertTrue(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(31)) // BLE headset
        assertFalse(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertFalse(AudioRoutingPolicy.isExternalHeadsetOrBluetoothType(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
    }

    @Test
    fun forceSpeakerphoneOnlyWhenAntiEchoEnabledAndNoHeadset() {
        assertFalse(AudioRoutingPolicy.shouldForceSpeakerphone(antiEchoMode = false, hasExternalHeadsetOrBluetooth = false))
        assertFalse(AudioRoutingPolicy.shouldForceSpeakerphone(antiEchoMode = false, hasExternalHeadsetOrBluetooth = true))
        assertFalse(AudioRoutingPolicy.shouldForceSpeakerphone(antiEchoMode = true, hasExternalHeadsetOrBluetooth = true))
        assertTrue(AudioRoutingPolicy.shouldForceSpeakerphone(antiEchoMode = true, hasExternalHeadsetOrBluetooth = false))
    }
}
