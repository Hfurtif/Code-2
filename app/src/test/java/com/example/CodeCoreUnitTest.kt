package com.example

import com.example.accessibility.CodeAccessibilityService
import com.example.data.network.WebSearchService
import com.example.data.security.ApiKeyStore
import com.example.tools.PhoneToolExecutor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeCoreUnitTest {

    @Test
    fun safePublicHttpUrl_acceptsPublicAndBlocksInternalOrDangerous() {
        assertTrue(WebSearchService.isSafePublicHttpUrl("https://example.com/article"))
        assertTrue(WebSearchService.isSafePublicHttpUrl("http://open-meteo.com/"))

        assertFalse(WebSearchService.isSafePublicHttpUrl("javascript:alert(1)"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("file:///etc/passwd"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("http://localhost:8080"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("http://127.0.0.1/secret"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("http://192.168.1.1/admin"))
        assertFalse(WebSearchService.isSafePublicHttpUrl("http://10.0.0.1/internal"))
    }

    @Test
    fun sensitiveFieldHint_blocksPasswordsPinsOtpAndCards() {
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("password"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("Entrez votre mot de passe"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("code PIN"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("otp verification code"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("cvv security"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("numéro de carte bancaire"))

        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("Rechercher un message"))
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("Prénom"))
    }

    @Test
    fun maskKey_hidesPrefixSafely() {
        assertEquals("", ApiKeyStore.maskKey(""))
        assertEquals("", ApiKeyStore.maskKey(null))
        assertEquals("••••", ApiKeyStore.maskKey("1234"))
        assertEquals("••••WXYZ", ApiKeyStore.maskKey("AIzaSyABCDEFGHWXYZ"))
    }

    @Test
    fun appMatchingHelpers_normalizeAndComputeLevenshtein() {
        assertEquals("whatsapp", PhoneToolExecutor.normalize("  WhatsApp  "))
        assertEquals("parametres", PhoneToolExecutor.normalize("Paramètres"))
        assertEquals(0, PhoneToolExecutor.levenshtein("code", "code"))
        assertEquals(1, PhoneToolExecutor.levenshtein("whatsap", "whatsapp"))
        assertEquals(2, PhoneToolExecutor.levenshtein("yutub", "youtube"))
    }
}
