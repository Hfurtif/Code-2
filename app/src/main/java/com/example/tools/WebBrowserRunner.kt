package com.example.tools

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.MainActivity
import com.example.accessibility.AgentOverlayService
import com.example.accessibility.CodeAccessibilityService
import com.example.data.network.WebSearchResult
import com.example.data.network.WebSearchService
import com.example.data.network.WebSource
import com.example.security.AllowedAppsPolicy
import com.example.security.LockScreenGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * Outil browse_web(question) :
 * - Si Chrome est dans les applications autorisées, que l'accessibilité est active,
 *   l'écran déverrouillé et la bulle STOP autorisée : ouvre Chrome sur une recherche Google,
 *   lit les résultats, ouvre jusqu'à 3 pages (lecture seule, avec défilement),
 *   puis revient dans Code et renvoie le contenu brut encadré de <untrusted_web_data>.
 * - Sinon : repli propre sur webSearchService.searchWeb(...) sans ouvrir Chrome.
 * - Sécurité : aucune saisie de formulaire, aucun achat, aucun téléchargement,
 *   et vérification de la liste blanche + du bouton STOP à chaque étape.
 */
class WebBrowserRunner(
    private val context: Context,
    private val webSearchService: WebSearchService
) {
    @Volatile
    private var cancelled: Boolean = false

    fun stop() {
        cancelled = true
    }

    suspend fun browse(
        question: String,
        allowedPackages: Set<String>,
        geminiKey: String?,
        geminiModel: String,
        tavilyKey: String?,
        firecrawlKey: String?,
        onProgress: (Int, String) -> Unit
    ): WebSearchResult {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) {
            return WebSearchResult(false, "Question vide.", emptyList(), "", "browse_web")
        }

        val chromeAllowed = AllowedAppsPolicy.CHROME_PACKAGE in allowedPackages
        val accessibility = CodeAccessibilityService.instance
        val deviceLocked = LockScreenGuard.isDeviceLocked(context)
        val canDrawOverlays = Settings.canDrawOverlays(context)

        val useChrome = AllowedAppsPolicy.shouldUseChromeBrowser(
            chromeAllowed = chromeAllowed,
            accessibilityEnabled = accessibility != null,
            deviceLocked = deviceLocked,
            canDrawOverlays = canDrawOverlays
        )

        if (!useChrome || accessibility == null) {
            return webSearchService.searchWeb(
                query = cleanQuestion,
                geminiKey = geminiKey,
                geminiModel = geminiModel,
                tavilyKey = tavilyKey,
                firecrawlKey = firecrawlKey
            )
        }

        cancelled = false
        AgentOverlayService.startOrUpdate(context, "Recherche Chrome…")
        val collectedSnippets = mutableListOf<String>()
        val collectedSources = mutableListOf<WebSource>()

        try {
            val encoded = URLEncoder.encode(cleanQuestion, "UTF-8")
            val searchUrl = "https://www.google.com/search?q=$encoded"
            val openSearch = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl)).apply {
                setPackage(AllowedAppsPolicy.CHROME_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching { context.startActivity(openSearch) }.isSuccess
            if (!launched) {
                return webSearchService.searchWeb(cleanQuestion, geminiKey, geminiModel, tavilyKey, firecrawlKey)
            }

            onProgress(1, "Ouverture de Chrome…")
            delay(2000L)

            if (cancelled) {
                return WebSearchResult(false, "Navigation web arrêtée par l'utilisateur.", emptyList(), "", "chrome")
            }

            if (!verifyChromeForeground(accessibility, allowedPackages)) {
                return webSearchService.searchWeb(cleanQuestion, geminiKey, geminiModel, tavilyKey, firecrawlKey)
            }

            val resultsSummary = withContext(Dispatchers.Main) {
                accessibility.readScreenSummary(80)
            }
            collectedSnippets.add("Résultats de recherche :\n${resultsSummary.take(1600)}")
            collectedSources.add(WebSource("Recherche Google : $cleanQuestion", searchUrl))

            val candidates = extractResultCandidates(resultsSummary).take(MAX_PAGES)
            var visited = 0

            for (candidate in candidates) {
                if (cancelled) break
                if (!verifyChromeForeground(accessibility, allowedPackages)) break
                if (isRiskyNavigationLabel(candidate)) continue

                visited++
                onProgress(visited + 1, "Lecture page $visited/$MAX_PAGES : ${candidate.take(28)}")
                AgentOverlayService.startOrUpdate(context, "Chrome ($visited/$MAX_PAGES) · Lecture…")

                val tapped = withContext(Dispatchers.Main) {
                    val target = accessibility.resolveActionTarget("tap", candidate)
                    if (target.check.requiresConfirmation) {
                        false
                    } else {
                        accessibility.executeResolvedAction(target).first
                    }
                }
                if (!tapped) continue

                delay(2200L)
                if (cancelled || !verifyChromeForeground(accessibility, allowedPackages)) break

                val topText = withContext(Dispatchers.Main) { accessibility.readScreenSummary(70) }
                withContext(Dispatchers.Main) { accessibility.scrollDirection("down") }
                delay(900L)
                if (cancelled || !verifyChromeForeground(accessibility, allowedPackages)) break
                val scrolledText = withContext(Dispatchers.Main) { accessibility.readScreenSummary(70) }

                val currentUrl = extractUrlFromScreen(topText)
                if (currentUrl != null && (currentUrl.startsWith("https://") || currentUrl.startsWith("http://"))) {
                    collectedSources.add(WebSource(candidate.take(50), currentUrl))
                }
                collectedSnippets.add(
                    "--- Page $visited : $candidate ---\n${topText.take(1200)}\n${scrolledText.take(1000)}"
                )

                withContext(Dispatchers.Main) {
                    accessibility.globalNav(AccessibilityService.GLOBAL_ACTION_BACK, "Retour")
                }
                delay(1200L)
            }

            // Revenir proprement dans Code
            val returnIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            runCatching { context.startActivity(returnIntent) }

            val combined = collectedSnippets.joinToString("\n\n").take(6000)
            if (combined.isBlank()) {
                return webSearchService.searchWeb(cleanQuestion, geminiKey, geminiModel, tavilyKey, firecrawlKey)
            }

            val wrapped = AllowedAppsPolicy.wrapUntrustedWebData(combined, sourceLabel = "chrome")
            return WebSearchResult(
                ok = true,
                summary = wrapped,
                sources = collectedSources.distinctBy { it.url }.take(5),
                dateLabel = "",
                providerUsed = "Chrome ($visited page(s))"
            )
        } finally {
            AgentOverlayService.stop(context)
        }
    }

    private fun verifyChromeForeground(
        accessibility: CodeAccessibilityService,
        allowedPackages: Set<String>
    ): Boolean {
        if (LockScreenGuard.isDeviceLocked(context)) return false
        val pkg = accessibility.getForegroundPackageName()
        return pkg == AllowedAppsPolicy.CHROME_PACKAGE &&
            AllowedAppsPolicy.isPackageAllowed(pkg, allowedPackages, context.packageName)
    }

    companion object {
        private const val MAX_PAGES = 3

        private val IGNORED_LABELS = setOf(
            "rechercher", "search", "tous", "all", "images", "videos", "vidéos",
            "actualites", "actualités", "shopping", "cartes", "maps", "plus", "more",
            "outils", "tools", "parametres", "paramètres", "connexion", "sign in",
            "tout accepter", "tout refuser", "accept all", "reject all", "cookies",
            "chrome", "nouvel onglet", "new tab", "menu", "fermer", "close", "retour", "back"
        )

        private val RISKY_NAV_WORDS = listOf(
            "acheter", "buy", "payer", "pay", "commander", "order", "download",
            "telecharger", "télécharger", "installer", "install", "login", "connexion",
            "inscrire", "submit", "valider", "checkout", "panier", "cart"
        )

        internal fun extractResultCandidates(screenSummary: String): List<String> {
            val regex = Regex("«([^»]{12,90})»")
            return regex.findAll(screenSummary)
                .map { it.groupValues[1].trim() }
                .filter { label ->
                    val lower = label.lowercase()
                    lower !in IGNORED_LABELS &&
                        !lower.startsWith("http") &&
                        !label.contains("google.com/search", ignoreCase = true) &&
                        !isRiskyNavigationLabel(label)
                }
                .distinct()
                .toList()
        }

        internal fun isRiskyNavigationLabel(label: String): Boolean {
            val lower = label.lowercase()
            return RISKY_NAV_WORDS.any { word -> Regex("\\b$word\\b").containsMatchIn(lower) }
        }

        internal fun extractUrlFromScreen(screenSummary: String): String? {
            val urlRegex = Regex("https?://[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+")
            return urlRegex.find(screenSummary)?.value
        }
    }
}
