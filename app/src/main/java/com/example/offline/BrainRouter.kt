package com.example.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class BrainMode(val id: String, val label: String, val description: String) {
    AUTO("auto", "Automatique", "En ligne si internet fonctionne, sinon bascule hors ligne."),
    ONLINE("online", "En ligne", "Utilise toujours Gemini (internet requis)."),
    OFFLINE("offline", "Hors ligne", "Zéro donnée envoyée sur internet.");

    companion object {
        fun fromId(id: String): BrainMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ActiveBrain(val labelFr: String) {
    ONLINE("En ligne"),
    OFFLINE("Hors ligne")
}

data class BrainDecision(
    val activeBrain: ActiveBrain,
    val shouldFallbackToOfflineNotice: Boolean = false,
    val blockingErrorFr: String? = null
)

/**
 * Sélection déterministe et testable entre le cerveau en ligne (Gemini)
 * et le mode hors ligne (parseur de commandes local + Qwen3-0.6B).
 */
object BrainRouter {

    fun decide(
        mode: BrainMode,
        hasInternet: Boolean,
        hasGeminiKey: Boolean,
        offlineModelReady: Boolean,
        deviceEligibleForOffline: Boolean
    ): BrainDecision {
        return when (mode) {
            BrainMode.OFFLINE -> BrainDecision(
                activeBrain = ActiveBrain.OFFLINE,
                blockingErrorFr = if (!offlineModelReady && !deviceEligibleForOffline) {
                    "Mode hors ligne : les commandes locales fonctionnent, mais le modèle de discussion n'est pas compatible avec cet appareil."
                } else null
            )

            BrainMode.ONLINE -> {
                if (!hasInternet) {
                    BrainDecision(
                        activeBrain = ActiveBrain.ONLINE,
                        blockingErrorFr = "Aucune connexion internet. Passez le réglage « Cerveau » sur Automatique ou Hors ligne."
                    )
                } else if (!hasGeminiKey) {
                    BrainDecision(
                        activeBrain = ActiveBrain.ONLINE,
                        blockingErrorFr = "Ajoutez votre clé API Gemini dans Réglages > Clé, ou passez en mode Hors ligne."
                    )
                } else {
                    BrainDecision(activeBrain = ActiveBrain.ONLINE)
                }
            }

            BrainMode.AUTO -> {
                if (hasInternet && hasGeminiKey) {
                    BrainDecision(activeBrain = ActiveBrain.ONLINE)
                } else {
                    BrainDecision(
                        activeBrain = ActiveBrain.OFFLINE,
                        shouldFallbackToOfflineNotice = !hasInternet
                    )
                }
            }
        }
    }

    fun hasValidatedInternet(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasTransport = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return hasTransport && validated
    }
}
