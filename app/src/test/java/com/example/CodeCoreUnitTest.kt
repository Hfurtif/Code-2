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
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("pin_code"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("pinInput"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("com.app.bank:id/pinInput"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("otp verification code"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("cvv security"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("numéro de carte bancaire"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("card number"))
        assertTrue(CodeAccessibilityService.isSensitiveFieldHint("cardNumber"))

        // Pas de faux positifs sur sous-chaînes ni sur le nom de package
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("spinner"))
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("shopping_list"))
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("com.pinterest"))
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("com.pinterest:id/search_box"))
        assertFalse(CodeAccessibilityService.isSensitiveFieldHint("com.pin.app:id/username"))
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

    @Test
    fun gestureConfirmation_matchesAllSensitiveKeywordsIncludingAccentsAndIds() {
        val sensitiveLabels = listOf(
            // Anciens mots-clés
            "Envoyer", "send", "Publier maintenant", "Post",
            "Supprimer", "Delete item", "Acheter", "Buy now",
            "Payer", "Pay", "Confirmer", "Commander",
            "Transférer", "Appeler", "Installer", "Désinstaller", "Autoriser",
            // Nouveaux mots-clés ajoutés
            "Envoyez", "Envoi", "Publiez", "Partager", "Share",
            "Submit", "Valider", "Confirm", "Order", "Purchase",
            "Checkout", "Payez", "Paiement", "Payment", "Virement",
            "Transfer", "Remove", "Effacer", "Install", "Uninstall",
            "Allow", "Accepter", "Accept", "Call"
        )
        for (label in sensitiveLabels) {
            val check = CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.example.neutral",
                visibleTextAndDesc = label,
                allIdentifiersAndLabels = label
            )
            assertTrue("Expected confirmation for '$label'", check.requiresConfirmation)
        }

        // Identifiants camelCase / snake_case sur un élément parent ou enfant
        assertTrue(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.example.neutral",
                visibleTextAndDesc = "",
                allIdentifiersAndLabels = "sendButton"
            ).requiresConfirmation
        )
        assertTrue(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.example.neutral",
                visibleTextAndDesc = "OK",
                allIdentifiersAndLabels = "OK btn_delete_forever"
            ).requiresConfirmation
        )

        // Pas de faux positifs sur des mots entiers proches ou neutres
        val safeLabels = listOf(
            "Code postal", "Paysage", "Rechercher", "Annuler",
            "Paramètres", "Suivant", "Callback", "Border", "Halloween"
        )
        for (label in safeLabels) {
            val check = CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.example.neutral",
                visibleTextAndDesc = label,
                allIdentifiersAndLabels = label
            )
            assertFalse("Unexpected confirmation for '$label'", check.requiresConfirmation)
        }
    }

    @Test
    fun gestureConfirmation_missingTextFallsBackToCoordsAndRequiresConfirmation() {
        // Texte introuvable + coordonnées sur un bouton « Envoyer » -> confirmation obligatoire
        val resolved = CodeAccessibilityService.resolveSingleTarget(
            query = "Bouton Introuvable",
            x = 540f,
            y = 1800f,
            findByQuery = { null },
            findAtCoords = { cx, cy -> if (cx == 540 && cy == 1800) "Envoyer" else null }
        )
        assertEquals("Envoyer", resolved)
        val check = CodeAccessibilityService.shouldConfirmResolvedAction(
            packageName = "com.example.neutral",
            targetFound = resolved != null,
            visibleTextAndDesc = resolved.orEmpty(),
            allIdentifiersAndLabels = resolved.orEmpty()
        )
        assertTrue("Expected confirmation when query misses and coords hit 'Envoyer'", check.requiresConfirmation)

        // Cible introuvable (écran illisible ou rien aux coordonnées) -> confirmation obligatoire
        assertTrue(
            CodeAccessibilityService.shouldConfirmResolvedAction(
                packageName = "com.example.neutral",
                targetFound = false,
                visibleTextAndDesc = "",
                allIdentifiersAndLabels = ""
            ).requiresConfirmation
        )
    }

    @Test
    fun postConfirmationVerification_rejectsChangedAppOrTarget() {
        val before = com.example.accessibility.ResolvedTargetInfo(
            packageName = "com.whatsapp",
            visibleTextAndDesc = "Envoyer",
            allIdentifiersAndLabels = "Envoyer send_btn",
            boundsKey = "800,1900,1040,2040",
            fromFallbackCoordinates = true
        )
        val identical = before.copy()
        val changedApp = before.copy(packageName = "com.revolut.revolut")
        val changedLabel = before.copy(visibleTextAndDesc = "Supprimer", allIdentifiersAndLabels = "Supprimer delete_btn")
        val changedBounds = before.copy(boundsKey = "100,1900,340,2040")

        assertTrue(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", before, "com.whatsapp", identical))
        assertFalse(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", before, "com.revolut.revolut", changedApp))
        assertFalse(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", before, "com.whatsapp", changedLabel))
        assertFalse(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", before, "com.whatsapp", changedBounds))
        assertFalse(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", before, "com.whatsapp", null))
        assertFalse(CodeAccessibilityService.isSameResolvedTarget("com.whatsapp", null, "com.whatsapp", identical))
    }

    @Test
    fun gestureConfirmation_requiresConfirmationForUnlabeledElementsInHighRiskApps() {
        assertTrue(CodeAccessibilityService.isHighRiskAppPackage("com.whatsapp"))
        assertTrue(CodeAccessibilityService.isHighRiskAppPackage("com.google.android.gm"))
        assertTrue(CodeAccessibilityService.isHighRiskAppPackage("com.revolut.revolut"))
        assertTrue(CodeAccessibilityService.isHighRiskAppPackage("com.amazon.mShop.android.shopping"))
        assertFalse(CodeAccessibilityService.isHighRiskAppPackage("com.android.calculator2"))
        assertFalse(CodeAccessibilityService.isHighRiskAppPackage("com.figma.mirror"))

        // Élément sans libellé dans une messagerie / banque / boutique -> confirmation obligatoire
        assertTrue(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.whatsapp",
                visibleTextAndDesc = "   ",
                allIdentifiersAndLabels = "fab_icon"
            ).requiresConfirmation
        )
        assertTrue(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.revolut.revolut",
                visibleTextAndDesc = "",
                allIdentifiersAndLabels = ""
            ).requiresConfirmation
        )

        // Élément sans libellé dans une app neutre -> pas de confirmation
        assertFalse(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.android.settings",
                visibleTextAndDesc = "",
                allIdentifiersAndLabels = "icon_frame"
            ).requiresConfirmation
        )

        // Élément clairement libellé et non sensible dans une app à risque -> pas de confirmation
        assertFalse(
            CodeAccessibilityService.shouldConfirmGestureAction(
                packageName = "com.whatsapp",
                visibleTextAndDesc = "Rechercher",
                allIdentifiersAndLabels = "Rechercher search_input"
            ).requiresConfirmation
        )
    }
}
