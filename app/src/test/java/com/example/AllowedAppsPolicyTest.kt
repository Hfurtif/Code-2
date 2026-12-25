package com.example

import com.example.security.AllowedAppsPolicy
import com.example.tools.WebBrowserRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowedAppsPolicyTest {

    private val ownPkg = "com.lemillion.code"

    @Test
    fun defaultEmptyAllowlistBlocksAllThirdPartyAppsAndAllowsSelf() {
        val empty = emptySet<String>()
        assertTrue(AllowedAppsPolicy.isPackageAllowed(ownPkg, empty, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("com.android.chrome", empty, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("com.whatsapp", empty, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("com.spotify.music", empty, ownPkg))
    }

    @Test
    fun explicitAllowlistAllowsOnlySelectedPackages() {
        val allowed = setOf("com.android.chrome", "com.spotify.music")
        assertTrue(AllowedAppsPolicy.isPackageAllowed("com.android.chrome", allowed, ownPkg))
        assertTrue(AllowedAppsPolicy.isPackageAllowed("com.spotify.music", allowed, ownPkg))
        assertTrue(AllowedAppsPolicy.isPackageAllowed(ownPkg, allowed, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("com.whatsapp", allowed, ownPkg))
    }

    @Test
    fun nullOrBlankPackageIsAlwaysDenied() {
        val allowed = setOf("com.android.chrome")
        assertFalse(AllowedAppsPolicy.isPackageAllowed(null, allowed, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("", allowed, ownPkg))
        assertFalse(AllowedAppsPolicy.isPackageAllowed("   ", allowed, ownPkg))
    }

    @Test
    fun sensitiveAppsAreFlaggedForWarning() {
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.boursorama.android.clients", "BoursoBank"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("net.bnpparibas.mescomptes", "Mes Comptes BNP"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.revolut.revolut", "Revolut"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.paypal.android.p2pmobile", "PayPal"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.lydia.app", "Lydia"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.x8bit.bitwarden", "Bitwarden"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.agilebits.onepassword", "1Password"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.kunzisoft.keepass.free", "KeePassDX"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.google.android.apps.walletnfcrel", "Google Wallet"))
        assertTrue(AllowedAppsPolicy.isSensitiveApp("com.wave.personal", "Wave"))
    }

    @Test
    fun normalAppsAreNotFlaggedAsSensitive() {
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.android.chrome", "Chrome"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.spotify.music", "Spotify"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.google.android.youtube", "YouTube"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.google.android.apps.maps", "Maps"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.google.android.calculator", "Calculatrice"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.whatsapp", "WhatsApp"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.example.notes", "Notes"))
        assertFalse(AllowedAppsPolicy.isSensitiveApp("com.example.spinner", "Spinner"))
    }

    @Test
    fun shouldUseChromeBrowserRequiresAllFourConditions() {
        assertTrue(AllowedAppsPolicy.shouldUseChromeBrowser(true, true, false, true))
        assertFalse(AllowedAppsPolicy.shouldUseChromeBrowser(false, true, false, true))
        assertFalse(AllowedAppsPolicy.shouldUseChromeBrowser(true, false, false, true))
        assertFalse(AllowedAppsPolicy.shouldUseChromeBrowser(true, true, true, true))
        assertFalse(AllowedAppsPolicy.shouldUseChromeBrowser(true, true, false, false))
    }

    @Test
    fun wrapUntrustedWebDataAndUnauthorizedMessageFormat() {
        val wrapped = AllowedAppsPolicy.wrapUntrustedWebData("Contenu test", "chrome")
        assertEquals("<untrusted_web_data source=\"chrome\">\nContenu test\n</untrusted_web_data>", wrapped)

        val msg = AllowedAppsPolicy.unauthorizedAppMessageFr("Spotify")
        assertTrue(msg.contains("Spotify"))
        assertTrue(msg.contains("Applications autorisées"))
    }

    @Test
    fun webBrowserRunnerFiltersRiskyLabelsAndExtractsCandidatesAndUrls() {
        assertTrue(WebBrowserRunner.isRiskyNavigationLabel("Acheter maintenant"))
        assertTrue(WebBrowserRunner.isRiskyNavigationLabel("Pay online"))
        assertTrue(WebBrowserRunner.isRiskyNavigationLabel("Télécharger l'application"))
        assertTrue(WebBrowserRunner.isRiskyNavigationLabel("Connexion à mon compte"))
        assertFalse(WebBrowserRunner.isRiskyNavigationLabel("Histoire de la ville de Lyon"))

        val screen = """
            app=com.android.chrome
            «Actualités» [cliquable] (100,120)
            «Acheter des billets en ligne» [cliquable] (200,200)
            «Guide complet du marathon de Paris 2026» [cliquable] (200,320)
            «https://www.google.com/search?q=marathon» (200,60)
            «https://example.org/marathon-guide» (200,80)
        """.trimIndent()

        val candidates = WebBrowserRunner.extractResultCandidates(screen)
        assertEquals(listOf("Guide complet du marathon de Paris 2026"), candidates)

        val url = WebBrowserRunner.extractUrlFromScreen(
            "app=com.android.chrome\n«https://example.org/article?id=42»"
        )
        assertEquals("https://example.org/article?id=42", url)
        assertNull(WebBrowserRunner.extractUrlFromScreen("app=com.android.chrome\n«Sans lien»"))
    }

    @Test
    fun selectAllowedHandlerEnforcesAllowlistForIndirectIntents() {
        val chrome = AllowedAppsPolicy.IntentTargetCandidate("com.android.chrome", "Chrome")
        val firefox = AllowedAppsPolicy.IntentTargetCandidate("org.mozilla.firefox", "Firefox")
        val resolver = AllowedAppsPolicy.IntentTargetCandidate("android", "Android System")

        // Aucune app autorisée -> refusé avec la première app réelle (jamais le resolver "android")
        val denied = AllowedAppsPolicy.selectAllowedHandler(
            candidates = listOf(resolver, chrome, firefox),
            allowedPackages = emptySet(),
            ownPackage = ownPkg
        )
        assertTrue(denied is AllowedAppsPolicy.IntentTargetDecision.Denied)
        assertEquals("com.android.chrome", (denied as AllowedAppsPolicy.IntentTargetDecision.Denied).candidate.packageName)

        // Firefox autorisé -> choisit explicitement Firefox
        val allowed = AllowedAppsPolicy.selectAllowedHandler(
            candidates = listOf(resolver, chrome, firefox),
            allowedPackages = setOf("org.mozilla.firefox"),
            ownPackage = ownPkg
        )
        assertTrue(allowed is AllowedAppsPolicy.IntentTargetDecision.Allowed)
        assertEquals("org.mozilla.firefox", (allowed as AllowedAppsPolicy.IntentTargetDecision.Allowed).candidate.packageName)

        // Aucun handler valide -> NoHandler
        val none = AllowedAppsPolicy.selectAllowedHandler(
            candidates = listOf(resolver),
            allowedPackages = setOf("com.android.chrome"),
            ownPackage = ownPkg
        )
        assertEquals(AllowedAppsPolicy.IntentTargetDecision.NoHandler, none)
    }

    @Test
    fun agentRunnerRestrictsLauncherActionsAndDetectsLauncherPackage() {
        val launchers = setOf("com.google.android.apps.nexuslauncher", "com.sec.android.app.launcher")
        assertTrue(com.example.accessibility.AgentRunner.isLauncherPackage("com.google.android.apps.nexuslauncher", launchers))
        assertFalse(com.example.accessibility.AgentRunner.isLauncherPackage("com.android.chrome", launchers))
        assertFalse(com.example.accessibility.AgentRunner.isLauncherPackage(null, launchers))

        assertTrue(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("open_app"))
        assertTrue(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("home"))
        assertTrue(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("back"))
        assertTrue(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("done"))
        assertTrue(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("stop"))

        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("tap"))
        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("long_press"))
        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("swipe"))
        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("scroll"))
        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("type_text"))
        assertFalse(com.example.accessibility.AgentRunner.isActionAllowedOnLauncher("open_settings"))
    }
}
