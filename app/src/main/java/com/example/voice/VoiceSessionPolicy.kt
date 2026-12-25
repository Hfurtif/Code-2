package com.example.voice

import java.util.Locale

/**
 * Règles pures pour le délai d'arrêt automatique après silence,
 * le backoff de reconnexion et les conseils d'arrière-plan par fabricant.
 */
object VoiceSessionPolicy {
    val SILENCE_TIMEOUT_OPTIONS_MINUTES: List<Int> = listOf(5, 15, 30, 0)

    const val MAX_RECONNECT_ATTEMPTS = 8

    fun silenceTimeoutLabel(minutes: Int): String = when (minutes) {
        0 -> "Jamais"
        else -> "$minutes min"
    }

    fun shouldStopForSilence(timeoutMinutes: Int, elapsedSilenceMs: Long): Boolean {
        if (timeoutMinutes <= 0) return false
        return elapsedSilenceMs >= timeoutMinutes * 60_000L
    }

    fun computeReconnectDelayMs(attempt: Int): Long {
        val safeAttempt = attempt.coerceAtLeast(0)
        val raw = 1000L * (1L shl safeAttempt.coerceAtMost(4))
        return raw.coerceAtMost(15_000L)
    }

    fun isFatalVoiceErrorCode(httpCode: Int?): Boolean {
        return httpCode == 401 || httpCode == 403 || httpCode == 404
    }

    fun getManufacturerAutostartHint(manufacturerRaw: String): Pair<String, String> {
        val m = manufacturerRaw.trim().lowercase(Locale.ROOT)
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                "Xiaomi / Redmi / POCO" to
                    "Ouvrez Infos de l'appli > Économiseur de batterie > « Aucune restriction » et activez « Démarrage automatique »."
            m.contains("samsung") ->
                "Samsung" to
                    "Allez dans Batterie > Limites d'utilisation en arrière-plan > ajoutez Code à « Applications jamais mises en veille »."
            m.contains("huawei") || m.contains("honor") ->
                "Huawei / Honor" to
                    "Allez dans Paramètres > Batterie > Lancement d'applications > passez Code en gestion manuelle (arrière-plan autorisé)."
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") ->
                "OPPO / OnePlus / Realme" to
                    "Allez dans Infos de l'appli > Utilisation de la batterie > autorisez « Activité en arrière-plan » et « Démarrage automatique »."
            m.contains("vivo") || m.contains("iqoo") ->
                "Vivo / iQOO" to
                    "Allez dans Infos de l'appli > Batterie > sélectionnez « Consommation en arrière-plan élevée »."
            else ->
                "Arrière-plan fiable" to
                    "Excluez Code de l'optimisation de batterie pour éviter que la session vocale ne soit coupée quand l'écran s'éteint."
        }
    }
}
