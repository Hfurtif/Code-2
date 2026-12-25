package com.example.security

/**
 * Nettoyage et limitation de rétention du journal des actions,
 * ainsi que validation des données reçues depuis les Intents internes.
 */
object ActionLogSanitizer {

    const val RETENTION_DAYS = 30L
    const val RETENTION_MS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    const val MAX_TOOL_NAME_LEN = 64
    const val MAX_SUMMARY_LEN = 160
    const val MAX_DETAIL_LEN = 240

    private val SCREEN_DATA_REGEX = Regex("(?is)<screen_data>.*?</screen_data>")
    private val UNTRUSTED_WEB_REGEX = Regex("(?is)<untrusted_web_data>.*?</untrusted_web_data>")
    private val PHONE_NUMBER_REGEX = Regex("""(?<!\d)(?:\+?\d[\d\s.\-()]{6,}\d)(?!\d)""")
    private val MESSAGE_BODY_TOOLS = setOf(
        "draft_sms",
        "draft_whatsapp",
        "send_sms",
        "send_whatsapp",
        "type_text",
        "share_text"
    )
    private val SCREEN_CONTENT_TOOLS = setOf(
        "read_screen",
        "inspect_screen",
        "screenshot",
        "agent_step"
    )

    data class SanitizedLog(
        val toolName: String,
        val summary: String,
        val detail: String,
        val status: String
    )

    fun retentionCutoffMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        nowMillis - RETENTION_MS

    fun sanitize(toolName: String, summary: String, detail: String, status: String): SanitizedLog {
        val cleanTool = toolName.trim().take(MAX_TOOL_NAME_LEN).ifBlank { "action" }
        val lowerTool = cleanTool.lowercase()
        val cleanStatus = when (status.lowercase()) {
            "ok", "error", "cancelled" -> status.lowercase()
            else -> "ok"
        }

        val cleanSummary = stripSensitive(summary)
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_SUMMARY_LEN)

        val cleanDetail = when {
            lowerTool in SCREEN_CONTENT_TOOLS -> "[contenu d'écran non conservé]"
            lowerTool in MESSAGE_BODY_TOOLS -> "[contenu du message non conservé]"
            else -> stripSensitive(detail)
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(MAX_DETAIL_LEN)
        }

        return SanitizedLog(
            toolName = cleanTool,
            summary = if (lowerTool in SCREEN_CONTENT_TOOLS) {
                cleanSummary.replace(Regex(":.*"), ": [masqué]")
            } else {
                cleanSummary
            },
            detail = cleanDetail,
            status = cleanStatus
        )
    }

    internal fun stripSensitive(input: String): String {
        if (input.isBlank()) return ""
        var out = input
        out = SCREEN_DATA_REGEX.replace(out, "[contenu d'écran masqué]")
        out = UNTRUSTED_WEB_REGEX.replace(out, "[contenu web masqué]")
        // Supprime les balises orphelines si la réponse était tronquée avant la balise fermante
        val screenIdx = out.indexOf("<screen_data>", ignoreCase = true)
        if (screenIdx >= 0) {
            out = out.substring(0, screenIdx) + "[contenu d'écran masqué]"
        }
        val webIdx = out.indexOf("<untrusted_web_data>", ignoreCase = true)
        if (webIdx >= 0) {
            out = out.substring(0, webIdx) + "[contenu web masqué]"
        }
        // Masque le texte cité après "message :" / "texte :" / "contenu :"
        out = out.replace(
            Regex("""(?i)\b(message|texte|contenu|body|sms|whatsapp)\s*[:=]\s*.+$"""),
            "$1 : [masqué]"
        )
        // Masque les numéros de téléphone complets (ne garde que les 2 derniers chiffres)
        out = PHONE_NUMBER_REGEX.replace(out) { match ->
            val digits = match.value.filter { it.isDigit() }
            if (digits.length >= 8) {
                "••••${digits.takeLast(2)}"
            } else {
                match.value
            }
        }
        return out
    }
}

/**
 * Validation et bornage stricts des paramètres reçus via Intent.
 */
object IntentDataValidator {
    const val MAX_ACTION_LEN = 128
    const val MAX_TITLE_LEN = 120

    fun sanitizeAction(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length > MAX_ACTION_LEN) return null
        return raw.trim()
    }

    fun sanitizeTitle(raw: String?, fallback: String = "Rappel Code"): String {
        if (raw.isNullOrBlank()) return fallback
        return raw.replace(Regex("[\\p{Cntrl}]+"), " ").trim().take(MAX_TITLE_LEN).ifBlank { fallback }
    }

    fun sanitizeHour(raw: Int): Int = raw.coerceIn(0, 23)
    fun sanitizeMinute(raw: Int): Int = raw.coerceIn(0, 59)
    fun sanitizeNotifId(raw: Int, fallback: Int): Int = if (raw == 0) fallback else raw
}
