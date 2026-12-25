package com.example

import com.example.voice.VoiceSessionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionPolicyTest {

    @Test
    fun silenceTimeoutRespectsMinutesAndNever() {
        assertEquals(listOf(5, 15, 30, 0), VoiceSessionPolicy.SILENCE_TIMEOUT_OPTIONS_MINUTES)
        assertEquals("5 min", VoiceSessionPolicy.silenceTimeoutLabel(5))
        assertEquals("15 min", VoiceSessionPolicy.silenceTimeoutLabel(15))
        assertEquals("30 min", VoiceSessionPolicy.silenceTimeoutLabel(30))
        assertEquals("Jamais", VoiceSessionPolicy.silenceTimeoutLabel(0))

        assertFalse(VoiceSessionPolicy.shouldStopForSilence(0, 999_999_999L))
        assertFalse(VoiceSessionPolicy.shouldStopForSilence(5, 4 * 60_000L + 59_000L))
        assertTrue(VoiceSessionPolicy.shouldStopForSilence(5, 5 * 60_000L))
        assertTrue(VoiceSessionPolicy.shouldStopForSilence(15, 16 * 60_000L))
    }

    @Test
    fun reconnectBackoffIsBoundedExponential() {
        assertEquals(1_000L, VoiceSessionPolicy.computeReconnectDelayMs(0))
        assertEquals(2_000L, VoiceSessionPolicy.computeReconnectDelayMs(1))
        assertEquals(4_000L, VoiceSessionPolicy.computeReconnectDelayMs(2))
        assertEquals(8_000L, VoiceSessionPolicy.computeReconnectDelayMs(3))
        assertEquals(15_000L, VoiceSessionPolicy.computeReconnectDelayMs(4))
        assertEquals(15_000L, VoiceSessionPolicy.computeReconnectDelayMs(10))
    }

    @Test
    fun fatalErrorCodesDoNotLoopReconnect() {
        assertTrue(VoiceSessionPolicy.isFatalVoiceErrorCode(401))
        assertTrue(VoiceSessionPolicy.isFatalVoiceErrorCode(403))
        assertTrue(VoiceSessionPolicy.isFatalVoiceErrorCode(404))
        assertFalse(VoiceSessionPolicy.isFatalVoiceErrorCode(503))
        assertFalse(VoiceSessionPolicy.isFatalVoiceErrorCode(null))
    }

    @Test
    fun manufacturerHintsCoverMajorBrands() {
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("Xiaomi").first.contains("Xiaomi"))
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("samsung").first.contains("Samsung"))
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("HONOR").first.contains("Honor"))
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("OnePlus").first.contains("OnePlus"))
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("vivo").first.contains("Vivo"))
        assertTrue(VoiceSessionPolicy.getManufacturerAutostartHint("Google").second.isNotBlank())
    }
}
