package com.example.security

import android.app.KeyguardManager
import android.content.Context

/**
 * Empêche toute lecture d'écran, capture, geste ou action sensible lorsque
 * le téléphone est verrouillé. Les discussions vocales et questions simples restent autorisées.
 */
object LockScreenGuard {
    const val LOCKED_MESSAGE_FR =
        "Le téléphone est verrouillé. Déverrouillez-le d'abord pour effectuer cette action ou lire l'écran."

    private val BLOCKED_WHEN_LOCKED_TOOLS: Set<String> = setOf(
        // Lecture / capture / gestes à l'écran et navigation autonome
        "read_screen",
        "take_screenshot",
        "tap",
        "long_press",
        "swipe",
        "type_text",
        "scroll",
        "press_back",
        "press_home",
        "open_recents",
        "open_notifications",
        "open_quick_settings",
        "wait_for",
        "run_agent_goal",
        "browse_web",
        // Lancement d'applis, navigation et actions sensibles
        "open_app",
        "open_settings",
        "open_url",
        "youtube_search",
        "maps_navigate",
        "social_search",
        "call",
        "draft_sms",
        "draft_whatsapp",
        "set_brightness",
        "take_photo",
        "share_text",
        "read_clipboard"
    )

    fun isDeviceLocked(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return keyguard.isKeyguardLocked
    }

    fun isToolBlockedWhenLocked(toolName: String): Boolean {
        return toolName in BLOCKED_WHEN_LOCKED_TOOLS
    }
}
