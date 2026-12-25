package com.example

import com.example.security.ActionLogSanitizer
import com.example.security.IntentDataValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    @Test
    fun sanitizerRemovesScreenContentAndTags() {
        val log = ActionLogSanitizer.sanitize(
            toolName = "read_screen",
            summary = "Lecture écran : solde 1234 EUR",
            detail = "<screen_data>Mot de passe secret</screen_data>",
            status = "ok"
        )
        assertFalse(log.summary.contains("1234"))
        assertFalse(log.detail.contains("Mot de passe"))
        assertEquals("[contenu d'écran non conservé]", log.detail)
    }

    @Test
    fun sanitizerRemovesMessageBodyForSmsAndWhatsapp() {
        val smsLog = ActionLogSanitizer.sanitize(
            toolName = "draft_sms",
            summary = "SMS préparé vers +33 6 12 34 56 78",
            detail = "Texte : Salut, mon code est 987654",
            status = "ok"
        )
        assertFalse(smsLog.summary.contains("12 34 56"))
        assertTrue(smsLog.summary.contains("••••78"))
        assertFalse(smsLog.detail.contains("987654"))
        assertEquals("[contenu du message non conservé]", smsLog.detail)
    }

    @Test
    fun sanitizerMasksPhoneNumbersAndTruncatesLongFields() {
        val longText = "Appel vers 06 11 22 33 44 " + "a".repeat(500)
        val log = ActionLogSanitizer.sanitize(
            toolName = "dial_number",
            summary = longText,
            detail = longText,
            status = "ok"
        )
        assertFalse(log.summary.contains("06 11 22 33"))
        assertTrue(log.summary.contains("••••44"))
        assertTrue(log.summary.length <= ActionLogSanitizer.MAX_SUMMARY_LEN)
        assertTrue(log.detail.length <= ActionLogSanitizer.MAX_DETAIL_LEN)
    }

    @Test
    fun retentionCutoffIsThirtyDays() {
        val now = 1_700_000_000_000L
        val expected = now - (30L * 24L * 60L * 60L * 1000L)
        assertEquals(expected, ActionLogSanitizer.retentionCutoffMillis(now))
    }

    @Test
    fun intentDataValidatorEnforcesBounds() {
        assertNull(IntentDataValidator.sanitizeAction("a".repeat(200)))
        assertEquals("ok", IntentDataValidator.sanitizeAction(" ok "))
        assertEquals(120, IntentDataValidator.sanitizeTitle("x".repeat(300)).length)
        assertEquals(0, IntentDataValidator.sanitizeHour(-5))
        assertEquals(23, IntentDataValidator.sanitizeHour(42))
        assertEquals(0, IntentDataValidator.sanitizeMinute(-1))
        assertEquals(59, IntentDataValidator.sanitizeMinute(99))
    }
}
