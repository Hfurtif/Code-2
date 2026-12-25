package com.example.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import com.example.tools.PhoneToolDefinitions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

data class LiveToolCall(
    val id: String,
    val name: String,
    val args: JSONObject
)

interface GeminiLiveCallbacks {
    fun onConnected()
    fun onListening()
    fun onSpeaking()
    fun onThinking()
    fun onUserTranscript(text: String)
    fun onAssistantTranscript(text: String)
    fun onAudioLevel(level: Float)
    fun onToolCall(call: LiveToolCall)
    fun onInterrupted()
    fun onSessionResumptionHandle(handle: String) {}
    fun onGoAway(timeLeft: String?) {}
    fun onClosed(reasonFr: String?, wasExplicitStop: Boolean)
    fun onError(messageFr: String, httpCode: Int? = null)
}

/**
 * Client WebSocket natif pour Gemini Live API (BidiGenerateContent).
 * - Entrée audio : PCM 16 bits 16 kHz mono (AudioRecord VOICE_COMMUNICATION + AEC + NS)
 * - Sortie audio : PCM 16 bits 24 kHz mono (AudioTrack)
 * - Interruption immédiate (barge-in), transcription des deux côtés, appel de fonctions.
 */
class GeminiLiveClient(
    private val callbacks: GeminiLiveCallbacks,
    private val context: Context? = null
) {
    private val audioOutputRouter: AudioOutputRouter? = context?.let { AudioOutputRouter(it.applicationContext) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private val playbackLock = Any()
    private var audioQueue: Channel<AudioChunk> = Channel(Channel.UNLIMITED)

    @Volatile
    private var playbackEpoch: Int = 0

    private data class AudioChunk(val epoch: Int, val bytes: ByteArray)

    @Volatile
    private var isMuted: Boolean = false

    @Volatile
    private var pushToTalkMode: Boolean = false

    @Volatile
    private var pttActive: Boolean = false

    @Volatile
    private var setupComplete: Boolean = false

    @Volatile
    private var antiEchoMode: Boolean = false

    @Volatile
    private var explicitStop: Boolean = false

    @Volatile
    private var socketGeneration: Long = 0L

    fun start(
        apiKey: String,
        model: String,
        voiceName: String,
        systemInstruction: String,
        pushToTalk: Boolean,
        antiEchoMode: Boolean = false,
        resumptionHandle: String? = null
    ) {
        stopInternal(markExplicit = false)
        explicitStop = false
        pushToTalkMode = pushToTalk
        this.antiEchoMode = antiEchoMode
        pttActive = false
        isMuted = false
        setupComplete = false

        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            callbacks.onError("Ajoutez votre clé API Gemini dans Réglages > Clé pour lancer une session vocale.", httpCode = 401)
            return
        }

        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$cleanKey"
        val request = Request.Builder().url(url).build()

        callbacks.onThinking()
        val myGeneration = ++socketGeneration
        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (myGeneration != socketGeneration) return
                val setupModel = if (model.startsWith("models/")) model else "models/$model"
                val setupPayload = JSONObject().put(
                    "setup",
                    JSONObject()
                        .put("model", setupModel)
                        .put(
                            "generationConfig",
                            JSONObject()
                                .put("responseModalities", JSONArray().put("AUDIO"))
                                .put(
                                    "speechConfig",
                                    JSONObject().put(
                                        "voiceConfig",
                                        JSONObject().put(
                                            "prebuiltVoiceConfig",
                                            JSONObject().put("voiceName", voiceName.ifBlank { "Puck" })
                                        )
                                    )
                                )
                        )
                        .put("inputAudioTranscription", JSONObject())
                        .put("outputAudioTranscription", JSONObject())
                        .put(
                            "systemInstruction",
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                        )
                        .put(
                            "sessionResumption",
                            if (!resumptionHandle.isNullOrBlank()) {
                                JSONObject().put("handle", resumptionHandle)
                            } else {
                                JSONObject()
                            }
                        )
                        .put("tools", PhoneToolDefinitions.buildToolsArray())
                )
                webSocket.send(setupPayload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleServerMessage(bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (myGeneration != socketGeneration) return
                val code = response?.code
                val msg = when (code) {
                    401, 403 -> "Clé API invalide ou accès refusé pour Gemini Live."
                    429 -> "Quota Gemini dépassé (429). Réessayez dans un instant."
                    404 -> "Modèle vocal introuvable. Vérifiez-le dans Réglages > Modèles Gemini."
                    else -> "Connexion vocale interrompue : ${t.localizedMessage ?: "vérifiez votre réseau"}."
                }
                cleanupAudio()
                callbacks.onError(msg, httpCode = code)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (myGeneration != socketGeneration) return
                cleanupAudio()
                val friendly = if (code == 1000) null else "Session terminée ($code)."
                callbacks.onClosed(friendly, wasExplicitStop = explicitStop || code == 1000)
            }
        })
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    fun setAntiEchoMode(enabled: Boolean) {
        antiEchoMode = enabled
        audioOutputRouter?.updateAntiEchoMode(enabled)
    }

    fun setPushToTalkActive(active: Boolean) {
        val wasActive = pttActive
        pttActive = active
        if (active) {
            // Interrompre immédiatement Code si l'utilisateur appuie pour parler
            flushPlayback()
            callbacks.onListening()
        } else if (wasActive && setupComplete) {
            // Indique au serveur que l'utilisateur a fini son tour
            val msg = JSONObject().put(
                "realtimeInput",
                JSONObject().put("audioStreamEnd", true)
            )
            webSocket?.send(msg.toString())
            callbacks.onThinking()
        }
    }

    fun sendToolResponse(callId: String, name: String, responseObj: JSONObject) {
        val payload = JSONObject().put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(
                    JSONObject()
                        .put("id", callId)
                        .put("name", name)
                        .put("response", JSONObject().put("output", responseObj))
                )
            )
        )
        webSocket?.send(payload.toString())
    }

    fun stop() {
        stopInternal(markExplicit = true)
    }

    private fun stopInternal(markExplicit: Boolean) {
        if (markExplicit) explicitStop = true
        captureJob?.cancel()
        captureJob = null
        cleanupAudio()
        runCatching { webSocket?.close(1000, "Session terminée par l'utilisateur") }
        webSocket = null
        setupComplete = false
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun handleServerMessage(rawJson: String) {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return

        if (root.has("setupComplete")) {
            setupComplete = true
            startAudioEngines()
            callbacks.onConnected()
            if (!pushToTalkMode) {
                callbacks.onListening()
            }
            return
        }

        val resumption = root.optJSONObject("sessionResumptionUpdate")
        if (resumption != null) {
            val resumable = resumption.optBoolean("resumable", true)
            val newHandle = resumption.optString("newHandle", "").trim()
            if (resumable && newHandle.isNotEmpty()) {
                callbacks.onSessionResumptionHandle(newHandle)
            }
        }

        val goAway = root.optJSONObject("goAway")
        if (goAway != null) {
            val timeLeft = goAway.optString("timeLeft", "").trim().takeIf { it.isNotEmpty() }
            callbacks.onGoAway(timeLeft)
        }

        val toolCall = root.optJSONObject("toolCall")
        if (toolCall != null) {
            val calls = toolCall.optJSONArray("functionCalls")
            if (calls != null) {
                for (i in 0 until calls.length()) {
                    val item = calls.optJSONObject(i) ?: continue
                    val id = item.optString("id", "call_$i")
                    val name = item.optString("name", "")
                    val args = item.optJSONObject("args") ?: JSONObject()
                    if (name.isNotBlank()) {
                        callbacks.onToolCall(LiveToolCall(id, name, args))
                    }
                }
            }
            return
        }

        val serverContent = root.optJSONObject("serverContent") ?: return

        if (serverContent.optBoolean("interrupted", false)) {
            flushPlayback()
            callbacks.onInterrupted()
            return
        }

        serverContent.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            callbacks.onUserTranscript(it)
        }

        serverContent.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            callbacks.onAssistantTranscript(it)
        }

        val modelTurn = serverContent.optJSONObject("modelTurn")
        val parts = modelTurn?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData")
                if (inlineData != null) {
                    val mime = inlineData.optString("mimeType", "")
                    val dataB64 = inlineData.optString("data", "")
                    if (mime.startsWith("audio/pcm") && dataB64.isNotEmpty()) {
                        val pcm = Base64.decode(dataB64, Base64.DEFAULT)
                        playPcm24k(pcm)
                        callbacks.onSpeaking()
                    }
                }
            }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
            if (!pushToTalkMode && !isMuted) {
                callbacks.onListening()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioEngines() {
        // Lecteur PCM 24 kHz mono
        val outBufSize = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        audioOutputRouter?.applyRouting(antiEchoMode)

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioRoutingPolicy.SPEECH_OUTPUT_USAGE)
                    .setContentType(AudioRoutingPolicy.SPEECH_CONTENT_TYPE)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(outBufSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .apply { play() }

        playbackJob?.cancel()
        audioQueue.close()
        val queue = Channel<AudioChunk>(Channel.UNLIMITED)
        synchronized(playbackLock) {
            playbackEpoch++
            audioQueue = queue
        }
        playbackJob = scope.launch {
            for (chunk in queue) {
                if (!isActive || !setupComplete) break
                if (chunk.epoch != playbackEpoch) continue
                val track = synchronized(playbackLock) { audioTrack } ?: continue
                if (chunk.epoch != playbackEpoch) continue
                runCatching {
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                    track.write(chunk.bytes, 0, chunk.bytes.size, AudioTrack.WRITE_BLOCKING)
                }
            }
        }

        // Enregistreur PCM 16 kHz mono avec VOICE_COMMUNICATION (AEC + réduction de bruit)
        val inBufSize = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                inBufSize * 2
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            callbacks.onError("Impossible d'ouvrir le microphone. Vérifiez la permission micro.")
            return
        }

        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
        }

        audioRecord = recorder
        recorder.startRecording()

        captureJob = scope.launch {
            val readBuf = ByteArray(1600) // ~50 ms @ 16kHz 16-bit mono
            while (isActive && setupComplete) {
                val read = recorder.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    val shouldSend = !isMuted && (!pushToTalkMode || pttActive)
                    if (shouldSend) {
                        val level = computeRmsNormalized(readBuf, read)
                        callbacks.onAudioLevel(level)
                        val b64 = Base64.encodeToString(readBuf.copyOf(read), Base64.NO_WRAP)
                        val payload = JSONObject().put(
                            "realtimeInput",
                            JSONObject().put(
                                "audio",
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=16000")
                                    .put("data", b64)
                            )
                        )
                        webSocket?.send(payload.toString())
                    } else {
                        callbacks.onAudioLevel(0f)
                    }
                }
            }
        }
    }

    private fun playPcm24k(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val epoch = playbackEpoch
        val queue = audioQueue
        var offset = 0
        while (offset < bytes.size) {
            val end = (offset + PLAYBACK_CHUNK_BYTES).coerceAtMost(bytes.size)
            val slice = if (offset == 0 && end == bytes.size) bytes else bytes.copyOfRange(offset, end)
            queue.trySend(AudioChunk(epoch, slice))
            offset = end
        }
    }

    private fun flushPlayback() {
        synchronized(playbackLock) {
            playbackEpoch++
            while (audioQueue.tryReceive().isSuccess) {
                // Vide la file d'attente pour qu'aucun ancien morceau ne soit joué.
            }
            val track = audioTrack ?: return
            runCatching {
                track.pause()
                track.flush()
                track.play()
            }
        }
    }

    private fun cleanupAudio() {
        captureJob?.cancel()
        captureJob = null
        synchronized(playbackLock) {
            playbackEpoch++
            while (audioQueue.tryReceive().isSuccess) {
                // Vide la file restante avant fermeture.
            }
            audioQueue.close()
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }
        playbackJob?.cancel()
        playbackJob = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        synchronized(playbackLock) {
            runCatching {
                audioTrack?.stop()
                audioTrack?.release()
            }
            audioTrack = null
        }
        audioOutputRouter?.restore()
    }

    private fun computeRmsNormalized(pcm: ByteArray, length: Int): Float {
        var sumSq = 0.0
        val samples = length / 2
        if (samples == 0) return 0f
        var i = 0
        while (i + 1 < length) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sumSq += norm * norm
            i += 2
        }
        val rms = sqrt(sumSq / samples).toFloat()
        return (rms * 4.2f).coerceIn(0f, 1f)
    }

    companion object {
        private const val INPUT_SAMPLE_RATE = 16000
        private const val OUTPUT_SAMPLE_RATE = 24000
        // ~100 ms de PCM 24 kHz 16 bits mono pour permettre une interruption instantanée
        private const val PLAYBACK_CHUNK_BYTES = 4800
    }
}
