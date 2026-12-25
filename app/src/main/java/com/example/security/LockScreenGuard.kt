package com.example.security

import android.app.KeyguardManager
import android.content.Context

/**
 * Liste blanche stricte des outils autorisés lorsque l'écran est verrouillé.
 * Tout autre outil (données personnelles, actions d'écran, ouvertures d'apps
 * et futurs outils non listés) est automatiquement bloqué jusqu'au déverrouillage.
 */
object LockScreenGuard {
    const val LOCKED_MESSAGE_FR =
        "Le téléphone est verrouillé. Déverrouillez-le d'abord pour effectuer cette action ou accéder à vos données personnelles."

    val ALLOWED_WHEN_LOCKED_TOOLS: Set<String> = setOf(
        "web_search",
        "get_weather",
        "get_news",
        "get_battery",
        "set_timer",
        "set_alarm",
        "set_volume",
        "media_control",
        "flashlight"
    )

    fun isDeviceLocked(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return keyguard.isKeyguardLocked
    }

    fun isToolAllowedWhenLocked(toolName: String): Boolean {
        return toolName in ALLOWED_WHEN_LOCKED_TOOLS
    }

    fun isToolBlockedWhenLocked(toolName: String): Boolean {
        return !isToolAllowedWhenLocked(toolName)
    }

    fun shouldIncludeMemories(isDeviceLocked: Boolean): Boolean = !isDeviceLocked
}
