package com.example.offline

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

data class OfflineVoiceAvailability(
    val onDeviceSttSupported: Boolean,
    val offlineTtsFrenchReady: Boolean,
    val statusMessageFr: String
)

/**
 * Voix hors ligne 100 % locale :
 * - Entrée : SpeechRecognizer.createOnDeviceSpeechRecognizer (Android 12+), fr-FR
 * - Sortie : TextToSpeech avec une voix française locale (!isNetworkConnectionRequired) sur haut-parleur (USAGE_MEDIA)
 * - Ne écoute jamais pendant que Code parle.
 * - Si la voix locale est indisponible, le chat écrit reste pleinement fonctionnel.
 */
class OfflineVoiceController(
    private val context: Context,
    private val onListening: () -> Unit,
    private val onAudioLevel: (Float) -> Unit,
    private val onUserText: (String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var offlineFrenchVoiceAvailable = false
    private var active = false
    private var isSpeaking = false
    private var isMuted = false

    fun checkAvailability(): OfflineVoiceAvailability {
        val sttSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        val ttsReadyLocal = ttsReady && offlineFrenchVoiceAvailable
        val msg = when {
            sttSupported && ttsReadyLocal -> "Voix française hors ligne prête."
            !sttSupported && Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
                "Dictée hors ligne disponible à partir d'Android 12. Utilisez le chat écrit."
            !sttSupported ->
                "Pack vocal français hors ligne manquant. Installez-le dans les réglages vocaux Android."
            !ttsReadyLocal ->
                "Voix de synthèse française hors ligne manquante. Installez-la dans les réglages TTS Android."
            else -> "Voix hors ligne indisponible."
        }
        return OfflineVoiceAvailability(
            onDeviceSttSupported = sttSupported,
            offlineTtsFrenchReady = ttsReadyLocal,
            statusMessageFr = msg
        )
    }

    fun start(onReady: (() -> Unit)? = null) {
        active = true
        mainHandler.post {
            initTts {
                val availability = checkAvailability()
                if (!availability.onDeviceSttSupported) {
                    onError(availability.statusMessageFr)
                    return@initTts
                }
                if (!isSpeaking && !isMuted && active) {
                    startListeningInternal()
                }
                onReady?.invoke()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        mainHandler.post {
            if (muted) {
                stopListeningInternal()
            } else if (active && !isSpeaking) {
                startListeningInternal()
            }
        }
    }

    fun speak(text: String, onFinished: () -> Unit = {}) {
        mainHandler.post {
            stopListeningInternal()
            isSpeaking = true
            onSpeakingChanged(true)
            val engine = tts
            if (!ttsReady || engine == null || !offlineFrenchVoiceAvailable) {
                isSpeaking = false
                onSpeakingChanged(false)
                onFinished()
                if (active && !isMuted) startListeningInternal()
                return@post
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    onSpeakingChanged(true)
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        isSpeaking = false
                        onSpeakingChanged(false)
                        onFinished()
                        if (active && !isMuted) startListeningInternal()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        isSpeaking = false
                        onSpeakingChanged(false)
                        onFinished()
                        if (active && !isMuted) startListeningInternal()
                    }
                }
            })
            engine.speak(text.take(600), TextToSpeech.QUEUE_FLUSH, null, "code_offline_${System.nanoTime()}")
        }
    }

    fun stop() {
        active = false
        isSpeaking = false
        mainHandler.post {
            stopListeningInternal()
            runCatching { recognizer?.destroy() }
            recognizer = null
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady = false
            onSpeakingChanged(false)
        }
    }

    private fun initTts(onInitialized: () -> Unit) {
        if (tts != null && ttsReady) {
            onInitialized()
            return
        }
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        engine.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        val offlineFr = runCatching {
                            engine.voices?.firstOrNull { v ->
                                v.locale.language.equals("fr", ignoreCase = true) && !v.isNetworkConnectionRequired
                            }
                        }.getOrNull()
                        if (offlineFr != null) {
                            engine.voice = offlineFr
                            offlineFrenchVoiceAvailable = true
                        } else {
                            engine.language = Locale.FRANCE
                            offlineFrenchVoiceAvailable = false
                        }
                        ttsReady = true
                    }
                }
                mainHandler.post { onInitialized() }
            }
        }.onFailure {
            mainHandler.post { onInitialized() }
        }
    }

    private fun startListeningInternal() {
        if (!active || isSpeaking || isMuted) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (recognizer == null) {
            recognizer = runCatching {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
            }.getOrNull()
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onListening()
                }

                override fun onBeginningOfSpeech() {
                    onListening()
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onAudioLevel(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (!active || isSpeaking || isMuted) return
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            onError("Pack vocal français hors ligne manquant. Installez-le dans les réglages Android.")
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            onError("Permission microphone requise pour la voix hors ligne.")
                        }
                        else -> {
                            mainHandler.postDelayed({
                                if (active && !isSpeaking && !isMuted) startListeningInternal()
                            }, 350L)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!text.isNullOrBlank()) {
                        onUserText(text)
                    } else if (active && !isSpeaking && !isMuted) {
                        startListeningInternal()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { recognizer?.startListening(intent) }
    }

    private fun stopListeningInternal() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        onAudioLevel(0f)
    }

    companion object {
        fun buildInstallTtsVoiceIntent(): Intent =
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)

        fun buildOpenVoiceInputSettingsIntent(): Intent =
            Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)
    }
}
