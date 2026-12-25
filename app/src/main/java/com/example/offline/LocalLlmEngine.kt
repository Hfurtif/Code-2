package com.example.offline

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Moteur LLM local LiteRT-LM (Qwen3-0.6B) :
 * - Chargement paresseux uniquement à la demande
 * - Exécution CPU par défaut, contexte court (1536 tokens)
 * - Mode « thinking » de Qwen désactivé et jamais affiché
 * - Déchargement automatique après 5 minutes d'inactivité ou sous pression mémoire (onTrimMemory)
 * - Réservé à la discussion simple (aucune décision d'outil).
 */
object LocalLlmEngine {

    private val mutex = Mutex()
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleJob: Job? = null

    @Volatile
    private var engine: Engine? = null

    @Volatile
    private var loadedModelPath: String? = null

    private val THINK_BLOCK_REGEX = Regex("(?is)<think>.*?</think>")

    private const val OFFLINE_SYSTEM_PROMPT =
        "Tu es Code en mode hors ligne. Réponds en français, de manière brève, claire et honnête (2 à 4 phrases maximum). " +
            "Tu n'as pas accès à internet, ni à la météo, ni aux actualités, ni au contrôle de l'écran. " +
            "N'affirme jamais avoir exécuté une action sur le téléphone."

    fun isLoaded(): Boolean = engine != null

    suspend fun generateReply(context: Context, userMessage: String): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val eligibility = OfflineModelConfig.checkDevice(appContext)
        if (!eligibility.canDownloadAndRun && !OfflineModelConfig.isModelInstalled(appContext)) {
            return@withContext Result.failure(
                IllegalStateException(eligibility.blockingReasonFr ?: "Appareil non compatible avec le modèle local.")
            )
        }
        val modelFile = OfflineModelConfig.modelFile(appContext)
        if (!OfflineModelConfig.isModelInstalled(appContext)) {
            return@withContext Result.failure(
                IllegalStateException("Modèle hors ligne non installé. Téléchargez-le dans Réglages > Mode hors ligne.")
            )
        }

        mutex.withLock {
            try {
                val activeEngine = ensureLoadedLocked(modelFile.absolutePath)
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(OFFLINE_SYSTEM_PROMPT)
                )
                val rawText = activeEngine.createConversation(convConfig).use { conversation: Conversation ->
                    val response = conversation.sendMessage(
                        userMessage.take(1200),
                        extraContext = mapOf("enable_thinking" to false)
                    )
                    response.toString()
                }
                scheduleIdleUnload()
                val cleaned = stripThinking(rawText).ifBlank {
                    "Je n'ai pas pu formuler de réponse hors ligne pour cette demande."
                }
                Result.success(cleaned)
            } catch (t: Throwable) {
                unloadLocked()
                Result.failure(
                    IllegalStateException("Erreur du modèle local : ${t.message ?: "mémoire insuffisante"}.")
                )
            }
        }
    }

    private fun ensureLoadedLocked(modelPath: String): Engine {
        val existing = engine
        if (existing != null && loadedModelPath == modelPath) {
            return existing
        }
        unloadLocked()
        val config = EngineConfig(
            modelPath = modelPath,
            backend = Backend.CPU(),
            maxNumTokens = OfflineModelConfig.MAX_CONTEXT_TOKENS
        )
        val created = Engine(config)
        created.initialize()
        engine = created
        loadedModelPath = modelPath
        return created
    }

    private fun scheduleIdleUnload() {
        idleJob?.cancel()
        idleJob = idleScope.launch {
            delay(OfflineModelConfig.IDLE_UNLOAD_DELAY_MS)
            unload()
        }
    }

    fun unload() {
        idleJob?.cancel()
        idleJob = null
        idleScope.launch {
            mutex.withLock {
                unloadLocked()
            }
        }
    }

    fun unloadImmediatelyFromMemoryPressure() {
        idleJob?.cancel()
        idleJob = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
    }

    private fun unloadLocked() {
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
    }

    internal fun stripThinking(raw: String): String {
        var out = THINK_BLOCK_REGEX.replace(raw, "")
        val openIdx = out.indexOf("<think>", ignoreCase = true)
        if (openIdx >= 0) {
            out = out.substring(0, openIdx)
        }
        return out.replace(Regex("(?i)</think>"), "").trim()
    }
}
