package com.example.assistant

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Service de reconnaissance vocale associé au VoiceInteractionService de Code.
 * Code traite la voix directement via Gemini Live ; si une autre application
 * invoque ce service pour de la dictée système, une erreur propre est renvoyée
 * immédiatement afin de ne pas bloquer la dictée.
 */
class CodeRecognitionService : RecognitionService() {

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) }
    }

    override fun onCancel(listener: Callback?) {
        // Aucune session d'écoute système active.
    }

    override fun onStopListening(listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_NO_MATCH) }
    }
}
