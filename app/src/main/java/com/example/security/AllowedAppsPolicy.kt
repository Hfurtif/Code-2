package com.example.security

import java.text.Normalizer
import java.util.Locale

/**
 * Politique stricte de liste blanche d'applications autorisées.
 * - Par défaut, AUCUNE application tierce n'est autorisée (ensemble vide).
 * - Seul le package de Code lui-même est toujours autorisé.
 * - Les banques, apps de paiement et gestionnaires de mots de passe déclenchent
 *   un avertissement avant activation dans Réglages > Applications autorisées.
 */
object AllowedAppsPolicy {
    const val CHROME_PACKAGE = "com.android.chrome"

    private val SENSITIVE_PACKAGE_TOKENS: Set<String> = setOf(
        // Banques & paiements
        "bank", "banking", "banque", "bourso", "boursorama", "bnp", "bnpparibas",
        "creditagricole", "societegenerale", "lcl", "caisseepargne", "banquepostale",
        "labanquepostale", "fortuneo", "hellobank", "cic", "creditmutuel", "bpce",
        "banquepopulaire", "revolut", "n26", "monzo", "wise", "transferwise",
        "paypal", "stripe", "lydia", "sumeria", "paylib", "wero", "wallet",
        "googlepay", "samsungpay", "applepay", "wave", "orangemoney", "momo",
        "venmo", "cashapp", "zelle", "binance", "coinbase", "kraken", "ledger",
        "myaccount", "mabanque", "sg",
        // Gestionnaires de mots de passe & coffres
        "1password", "agilebits", "bitwarden", "keepass", "keepassdx", "keepass2android",
        "lastpass", "dashlane", "nordpass", "protonpass", "enpass", "roboform",
        "authy", "authenticator", "otpauth", "passwordmanager", "motsdepasse"
    )

    private val SENSITIVE_PACKAGE_SUBSTRINGS: List<String> = listOf(
        "creditagricole", "societegenerale", "caisseepargne", "labanquepostale",
        "banquepopulaire", "creditmutuel", "hellobank", "boursorama", "boursobank",
        "orangemoney", "password", "1password", "bitwarden", "keepass", "lastpass",
        "dashlane", "nordpass", "protonpass", "enpass", "authenticator", "paypal",
        "revolut", "coinbase", "binance", "paylib", "lydia"
    )

    private val SENSITIVE_LABEL_WORDS: Set<String> = setOf(
        "bank", "banking", "banque", "paiement", "payment", "pay", "wallet",
        "portefeuille", "virement", "revolut", "paypal", "lydia", "sumeria",
        "boursobank", "boursorama", "bnp", "lcl", "wise", "n26", "wave",
        "crypto", "binance", "coinbase", "ledger", "1password", "bitwarden",
        "keepass", "lastpass", "dashlane", "nordpass", "protonpass", "enpass",
        "authy", "authenticator"
    )

    private val SENSITIVE_LABEL_PHRASES: List<String> = listOf(
        "mot de passe",
        "mots de passe",
        "password manager",
        "ma banque",
        "credit agricole",
        "credit mutuel",
        "societe generale",
        "caisse epargne",
        "banque populaire",
        "banque postale",
        "hello bank",
        "orange money",
        "google wallet",
        "samsung pay",
        "google pay",
        "coffre fort"
    )

    fun isPackageAllowed(
        packageName: String?,
        allowedPackages: Set<String>,
        ownPackage: String
    ): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        if (pkg == ownPackage) return true
        return pkg in allowedPackages
    }

    fun isSensitiveApp(packageName: String, label: String): Boolean {
        val normPkg = normalize(packageName)
        if (normPkg.isNotBlank()) {
            if (SENSITIVE_PACKAGE_SUBSTRINGS.any { normPkg.contains(it) }) return true
            val pkgTokens = normPkg.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
            if (pkgTokens.any { it in SENSITIVE_PACKAGE_TOKENS }) return true
        }

        val normLabel = normalize(label)
        if (normLabel.isNotBlank()) {
            val cleanedLabel = normLabel.replace(Regex("[^a-z0-9]+"), " ").trim()
            val labelWords = cleanedLabel.split(' ').filter { it.isNotBlank() }.toSet()
            if (labelWords.any { it in SENSITIVE_LABEL_WORDS }) return true
            val padded = " $cleanedLabel "
            if (SENSITIVE_LABEL_PHRASES.any { padded.contains(" $it ") }) return true
        }

        return false
    }

    fun unauthorizedAppMessageFr(appOrPackage: String): String {
        val name = appOrPackage.trim().ifBlank { "Cette application" }
        return "« $name » n'est pas autorisée. Ouvrez Réglages > Applications autorisées pour l'activer si vous le souhaitez."
    }

    fun shouldUseChromeBrowser(
        chromeAllowed: Boolean,
        accessibilityEnabled: Boolean,
        deviceLocked: Boolean,
        canDrawOverlays: Boolean
    ): Boolean {
        return chromeAllowed && accessibilityEnabled && !deviceLocked && canDrawOverlays
    }

    fun wrapUntrustedWebData(content: String, sourceLabel: String = "chrome"): String {
        val clean = content.trim()
        return "<untrusted_web_data source=\"$sourceLabel\">\n$clean\n</untrusted_web_data>"
    }

    data class IntentTargetCandidate(
        val packageName: String,
        val label: String
    )

    sealed class IntentTargetDecision {
        data class Allowed(val candidate: IntentTargetCandidate) : IntentTargetDecision()
        data class Denied(val candidate: IntentTargetCandidate) : IntentTargetDecision()
        data object NoHandler : IntentTargetDecision()
    }

    /**
     * Choisit le premier handler explicitement autorisé dans la liste blanche.
     * Si aucun handler n'est autorisé mais qu'au moins un existe, retourne Denied
     * afin de refuser proprement et proposer Réglages > Applications autorisées.
     */
    fun selectAllowedHandler(
        candidates: List<IntentTargetCandidate>,
        allowedPackages: Set<String>,
        ownPackage: String
    ): IntentTargetDecision {
        val valid = candidates
            .mapNotNull { candidate ->
                val pkg = candidate.packageName.trim()
                if (pkg.isEmpty() || pkg == "android") null
                else IntentTargetCandidate(pkg, candidate.label.trim().ifBlank { pkg })
            }
            .distinctBy { it.packageName }

        if (valid.isEmpty()) return IntentTargetDecision.NoHandler
        val allowed = valid.firstOrNull { isPackageAllowed(it.packageName, allowedPackages, ownPackage) }
        return if (allowed != null) {
            IntentTargetDecision.Allowed(allowed)
        } else {
            IntentTargetDecision.Denied(valid.first())
        }
    }

    private fun normalize(raw: String): String {
        val nfd = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase(Locale.ROOT)
    }
}
