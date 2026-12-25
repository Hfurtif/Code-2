package com.example.offline

import org.json.JSONObject
import java.text.Normalizer

sealed class OfflineParseResult {
    data class ToolCommand(
        val toolName: String,
        val args: JSONObject,
        val labelFr: String
    ) : OfflineParseResult()

    data class OnlineOnlyRefusal(val replyFr: String) : OfflineParseResult()

    data object UnknownCommandOrChat : OfflineParseResult()
}

/**
 * Parseur de commandes françaises par règles strictes pour le mode hors ligne.
 * Le petit modèle local ne décide d'AUCUNE action : toute action passe par ce parseur
 * puis par ToolOrchestrator avec toutes les protections existantes (écran verrouillé,
 * applications autorisées, confirmations obligatoires).
 */
object OfflineCommandParser {

    private val ONLINE_ONLY_PATTERNS = listOf(
        Regex("""\b(m[eé]t[eé]o|temps qu'il fait|temp[eé]rature dehors|pluie)\b"""),
        Regex("""\b(actualit[eé]s?|actus?|infos? du jour|nouvelles?|journal)\b"""),
        Regex("""\b(cherche|recherche|google|sur internet|sur le web|site web|url|http|wikipedia|youtube)\b"""),
        Regex("""\b(mode agent|contr[oô]le l'[eé]cran|lis l'[eé]cran|capture d'[eé]cran|screenshot|analyse l'[eé]cran|regarde l'[eé]cran)\b"""),
        Regex("""\b(navigue|itin[eé]raire|maps)\b""")
    )

    private val ACTION_VERB_PREFIX = Regex(
        """^(envoie|envoyer|appelle|appeler|paye|payer|ach[eè]te|acheter|vire|transf[eè]re|supprime|efface|installe|d[eé]sinstalle|poste|publie|tweete|partage)\b"""
    )

    private val SETTING_KEYWORDS = mapOf(
        "wifi" to "wifi",
        "wi-fi" to "wifi",
        "bluetooth" to "bluetooth",
        "son" to "sound",
        "audio" to "sound",
        "luminosite" to "display",
        "ecran" to "display",
        "affichage" to "display",
        "batterie" to "battery",
        "localisation" to "location",
        "gps" to "location",
        "applications" to "apps",
        "accessibilite" to "accessibility",
        "avion" to "airplane",
        "notifications" to "notifications",
        "reglages" to "settings",
        "parametres" to "settings"
    )

    fun parse(rawInput: String): OfflineParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return OfflineParseResult.UnknownCommandOrChat
        val norm = normalize(trimmed)

        // 1. Demandes nécessitant internet (web, actus, météo, mode agent, capture d'écran)
        if (ONLINE_ONLY_PATTERNS.any { it.containsMatchIn(norm) }) {
            return OfflineParseResult.OnlineOnlyRefusal(
                "Cette demande nécessite une connexion internet (web, météo, actualités, mode agent ou analyse d'écran)."
            )
        }

        // 2. Lampe torche
        if (norm.contains("lampe") || norm.contains("torche") || norm.contains("flashlight")) {
            val turnOff = Regex("""\b([eé]teins|[eé]teindre|coupe|couper|stop|off|d[eé]sactive)\b""").containsMatchIn(norm)
            val turnOn = Regex("""\b(allume|allumer|active|activer|on|mets)\b""").containsMatchIn(norm)
            if (turnOff || turnOn) {
                val enabled = !turnOff
                return OfflineParseResult.ToolCommand(
                    toolName = "flashlight",
                    args = JSONObject().put("enabled", enabled),
                    labelFr = if (enabled) "allumer la lampe torche" else "éteindre la lampe torche"
                )
            }
        }

        // 3. Batterie
        if (Regex("""\b(batterie|niveau de charge|pourcentage.*batterie|combien.*batterie)\b""").containsMatchIn(norm)) {
            return OfflineParseResult.ToolCommand(
                toolName = "get_battery",
                args = JSONObject(),
                labelFr = "vérifier la batterie"
            )
        }

        // 4. Volume
        if (norm.contains("volume") || norm.contains("son")) {
            Regex("""(?:volume|son).*?(\d{1,3})\s*(?:%|pour\s*cent)?""").find(norm)?.let { m ->
                val pct = m.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
                if (pct != null) {
                    return OfflineParseResult.ToolCommand(
                        toolName = "set_volume",
                        args = JSONObject().put("percent", pct),
                        labelFr = "régler le volume à $pct %"
                    )
                }
            }
            when {
                Regex("""\b(coupe|muet|silence|z[eé]ro)\b""").containsMatchIn(norm) ->
                    return OfflineParseResult.ToolCommand(
                        toolName = "set_volume",
                        args = JSONObject().put("percent", 0),
                        labelFr = "couper le volume"
                    )
                Regex("""\b(monte|augmente|plus fort|hausse)\b""").containsMatchIn(norm) ->
                    return OfflineParseResult.ToolCommand(
                        toolName = "set_volume",
                        args = JSONObject().put("direction", "up"),
                        labelFr = "augmenter le volume"
                    )
                Regex("""\b(baisse|diminue|moins fort|r[eé]duis)\b""").containsMatchIn(norm) ->
                    return OfflineParseResult.ToolCommand(
                        toolName = "set_volume",
                        args = JSONObject().put("direction", "down"),
                        labelFr = "baisser le volume"
                    )
            }
        }

        // 5. Minuteur
        if (norm.contains("minuteur") || norm.contains("timer") || norm.contains("compte a rebours")) {
            val hours = Regex("""(\d+)\s*h(?:eures?)?""").find(norm)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val minutes = Regex("""(\d+)\s*m(?:in(?:utes?)?)?""").find(norm)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val seconds = Regex("""(\d+)\s*s(?:ec(?:ondes?)?)?""").find(norm)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val totalSeconds = hours * 3600 + minutes * 60 + seconds
            if (totalSeconds > 0) {
                return OfflineParseResult.ToolCommand(
                    toolName = "set_timer",
                    args = JSONObject()
                        .put("seconds", totalSeconds)
                        .put("label", "Minuteur"),
                    labelFr = "lancer un minuteur"
                )
            }
        }

        // 6. Alarme / réveil
        if (norm.contains("alarme") || norm.contains("reveil")) {
            Regex("""\b([01]?\d|2[0-3])\s*(?:h|:|heures?)\s*([0-5]\d)?\b""").find(norm)?.let { m ->
                val hour = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return@let
                val minute = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                return OfflineParseResult.ToolCommand(
                    toolName = "set_alarm",
                    args = JSONObject()
                        .put("hour", hour)
                        .put("minute", minute)
                        .put("label", "Alarme Code"),
                    labelFr = "programmer une alarme à %02d:%02d".format(hour, minute)
                )
            }
        }

        // 7. Mémoire : « retiens que… » / « souviens-toi que… »
        Regex("""^(?:retiens|note en m[eé]moire|souviens[- ]toi)\s+(?:que\s+|qu'|de\s+|:\s*)?(.+)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val content = m.groupValues[1].trim()
                if (content.isNotBlank()) {
                    return OfflineParseResult.ToolCommand(
                        toolName = "save_memory",
                        args = JSONObject()
                            .put("category", "Moi")
                            .put("content", content),
                        labelFr = "enregistrer un souvenir"
                    )
                }
            }

        // 8. Rappel
        Regex("""^(?:rappelle[- ]moi|cr[eé]e(?:r)? un rappel|ajoute(?:r)? un rappel)\s+(?:de\s+|d'|:\s*)?(.+)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val body = m.groupValues[1].trim()
                val inMin = Regex("""dans\s+(\d+)\s*min(?:utes?)?""", RegexOption.IGNORE_CASE).find(body)
                val minutes = inMin?.groupValues?.get(1)?.toIntOrNull() ?: 60
                val title = if (inMin != null) {
                    body.replace(inMin.value, "").trim().ifBlank { "Rappel" }
                } else {
                    body
                }
                return OfflineParseResult.ToolCommand(
                    toolName = "add_reminder",
                    args = JSONObject()
                        .put("title", title)
                        .put("in_minutes", minutes),
                    labelFr = "créer un rappel"
                )
            }

        // 9. Tâche
        Regex("""^(?:ajoute(?:r)?(?:\s+une)?\s+t[aâ]che|nouvelle t[aâ]che|t[aâ]che)\s*[:\-]?\s*(.+)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val title = m.groupValues[1].trim()
                if (title.isNotBlank()) {
                    return OfflineParseResult.ToolCommand(
                        toolName = "add_task",
                        args = JSONObject().put("title", title),
                        labelFr = "ajouter une tâche"
                    )
                }
            }

        // 10. Note
        Regex("""^(?:note|cr[eé]e(?:r)?(?:\s+une)?\s+note|prends?\s+en\s+note)\s*[:\-]?\s*(.+)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val content = m.groupValues[1].trim()
                if (content.isNotBlank()) {
                    return OfflineParseResult.ToolCommand(
                        toolName = "create_note",
                        args = JSONObject()
                            .put("title", content.take(40))
                            .put("content", content),
                        labelFr = "créer une note"
                    )
                }
            }

        // 11. Ouvrir un réglage ou une application autorisée
        Regex("""^(?:ouvre|ouvrir|lance|lancer|d[eé]marre|d[eé]marrer)\s+(.+)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val rawTarget = m.groupValues[1]
                    .trim()
                    .trimEnd('.', '!', '?')
                    .replace(Regex("""^(?:les?\s+|la\s+|l'|mon\s+|ma\s+|mes\s+)""", RegexOption.IGNORE_CASE), "")
                    .trim()
                val targetNorm = normalize(rawTarget)
                if (targetNorm.contains("reglage") || targetNorm.contains("parametre")) {
                    val matchedSetting = SETTING_KEYWORDS.entries.firstOrNull { (k, _) ->
                        k != "reglages" && k != "parametres" && targetNorm.contains(k)
                    }?.value ?: "settings"
                    return OfflineParseResult.ToolCommand(
                        toolName = "open_settings",
                        args = JSONObject().put("section", matchedSetting),
                        labelFr = "ouvrir les réglages"
                    )
                }
                SETTING_KEYWORDS[targetNorm]?.let { section ->
                    return OfflineParseResult.ToolCommand(
                        toolName = "open_settings",
                        args = JSONObject().put("section", section),
                        labelFr = "ouvrir les réglages ($targetNorm)"
                    )
                }
                if (rawTarget.isNotBlank()) {
                    return OfflineParseResult.ToolCommand(
                        toolName = "open_app",
                        args = JSONObject().put("app_name", rawTarget),
                        labelFr = "ouvrir $rawTarget"
                    )
                }
            }

        // 12. Actions sensibles/complexes non prises en charge hors ligne
        if (ACTION_VERB_PREFIX.containsMatchIn(norm)) {
            return OfflineParseResult.OnlineOnlyRefusal(
                "Je ne peux pas effectuer cette action hors ligne. Reconnectez-vous à internet pour que je puisse vous aider."
            )
        }

        return OfflineParseResult.UnknownCommandOrChat
    }

    internal fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").trim()
    }
}
