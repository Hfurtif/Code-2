package com.example.ui

import android.app.Application
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AgentOverlayService
import com.example.data.local.AppLanguage
import com.example.data.local.AppPreferences
import com.example.data.local.MicMode
import com.example.data.local.UserPreferences
import com.example.data.local.db.ActionLogEntity
import com.example.data.local.db.AssistantEntity
import com.example.data.local.db.CodeDatabase
import com.example.data.local.db.CodeRepository
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MemoryEntity
import com.example.data.local.db.MessageEntity
import com.example.data.local.db.NoteEntity
import com.example.data.local.db.TaskEntity
import com.example.data.network.GeminiClient
import com.example.data.network.GeminiResult
import com.example.data.network.WebSearchService
import com.example.data.network.WebSource
import com.example.data.security.ApiKeyStore
import com.example.offline.ActiveBrain
import com.example.offline.BrainMode
import com.example.offline.BrainRouter
import com.example.offline.LocalLlmEngine
import com.example.offline.OfflineCommandParser
import com.example.offline.OfflineDownloadState
import com.example.offline.OfflineModelConfig
import com.example.offline.OfflineModelDownloader
import com.example.offline.OfflineParseResult
import com.example.reminders.ReminderScheduler
import com.example.security.LockScreenGuard
import com.example.tools.CodeSystemPrompt
import com.example.tools.PendingConfirmation
import com.example.tools.PhoneToolExecutor
import com.example.tools.ToolOrchestrator
import com.example.tools.ToolResult
import com.example.ui.components.SphereState
import com.example.ui.theme.ThemeMode
import com.example.util.FeedbackHelper
import com.example.voice.VoiceSessionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

sealed class KeyTestState {
    data object Idle : KeyTestState()
    data object Testing : KeyTestState()
    data class Valid(val modelsCount: Int) : KeyTestState()
    data class Invalid(val errorMessage: String) : KeyTestState()
}

data class VoiceUiState(
    val isActive: Boolean = false,
    val statusLabel: String = "",
    val isMuted: Boolean = false,
    val isPttPressed: Boolean = false,
    val userTranscript: String = "",
    val assistantTranscript: String = "",
    val audioLevel: Float = 0f,
    val errorMessage: String? = null,
    val activeBrain: ActiveBrain = ActiveBrain.ONLINE
)

data class BriefUiState(
    val isLoading: Boolean = false,
    val text: String? = null,
    val errorMessage: String? = null,
    val isSpeaking: Boolean = false
)

data class AgentUiState(
    val isActive: Boolean = false,
    val step: Int = 0,
    val statusText: String = ""
)

enum class MainTab(val route: String, val label: String) {
    CODE("code", "Parler"),
    TODAY("today", "Journée"),
    MEMORY("memory", "Souvenirs"),
    FILES("files", "Documents")
}

sealed class SettingsRoute {
    data object Root : SettingsRoute()
    data object Assistants : SettingsRoute()
    data object Appearance : SettingsRoute()
    data object Sound : SettingsRoute()
    data object Microphone : SettingsRoute()
    data object Language : SettingsRoute()
    data object PhoneControl : SettingsRoute()
    data object AllowedApps : SettingsRoute()
    data object OfflineMode : SettingsRoute()
    data object ApiKeys : SettingsRoute()
    data object AdvancedModels : SettingsRoute()
    data object Privacy : SettingsRoute()
}

@OptIn(ExperimentalCoroutinesApi::class)
class CodeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = AppPreferences(application)
    val apiKeyStore = ApiKeyStore(application)
    private val db = CodeDatabase.getInstance(application)
    private val repo = CodeRepository(db)
    private val geminiClient = GeminiClient()
    private val webSearchService = WebSearchService()
    private val toolExecutor = PhoneToolExecutor(application)
    private val toolOrchestrator = ToolOrchestrator.shared(application)

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val keyStatus: StateFlow<ApiKeyStore.KeyStoreStatus> = apiKeyStore.statusFlow

    val assistants: StateFlow<List<AssistantEntity>> = repo.assistants
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf(CodeDatabase.defaultPrimaryAssistant()))

    val conversations: StateFlow<List<ConversationEntity>> = repo.conversations
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repo.memories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tasks: StateFlow<List<TaskEntity>> = repo.tasks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val openTasksCount: StateFlow<Int> = tasks
        .map { list -> list.count { it.status == TaskEntity.STATUS_OPEN } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val notes: StateFlow<List<NoteEntity>> = repo.notes
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val actionLogs: StateFlow<List<ActionLogEntity>> = repo.actionLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    val currentMessages: StateFlow<List<MessageEntity>> = _currentConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList()) else repo.observeMessages(convId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _chatSphereState = MutableStateFlow(SphereState.IDLE)
    val sphereState: StateFlow<SphereState> = combine(
        VoiceSessionService.voiceState,
        VoiceSessionService.sphereState,
        _chatSphereState
    ) { voice, voiceSphere, chatSphere ->
        if (voice.isActive) voiceSphere else chatSphere
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SphereState.IDLE)

    val voiceState: StateFlow<VoiceUiState> = VoiceSessionService.voiceState

    private val _briefState = MutableStateFlow(BriefUiState())
    val briefState: StateFlow<BriefUiState> = _briefState.asStateFlow()

    val agentStatus: StateFlow<AgentUiState> = toolOrchestrator.agentStatus

    val lastSources: StateFlow<List<WebSource>> = toolOrchestrator.lastSources

    val pendingConfirmation: StateFlow<PendingConfirmation?> = toolOrchestrator.pendingConfirmation

    private val _keyTestState = MutableStateFlow<KeyTestState>(KeyTestState.Idle)
    val keyTestState: StateFlow<KeyTestState> = _keyTestState.asStateFlow()

    private val _lastUserMessage = MutableStateFlow<String?>(null)

    private val _showOnboardingOverride = MutableStateFlow(false)
    val showOnboardingOverride: StateFlow<Boolean> = _showOnboardingOverride.asStateFlow()

    val offlineDownloadState: StateFlow<OfflineDownloadState> = OfflineModelDownloader.state

    private val _activeBrain = MutableStateFlow(ActiveBrain.ONLINE)
    val activeBrain: StateFlow<ActiveBrain> = _activeBrain.asStateFlow()

    init {
        OfflineModelDownloader.initialize(application)
        viewModelScope.launch {
            repo.ensurePrimaryAssistant()
            repo.pruneExpiredActionLogs()
        }
        viewModelScope.launch {
            preferences.collect { prefs ->
                refreshActiveBrain(prefs.brainMode)
            }
        }
        viewModelScope.launch {
            VoiceSessionService.activeConversationId.collect { convId ->
                if (!convId.isNullOrBlank() && _currentConversationId.value != convId) {
                    _currentConversationId.value = convId
                }
            }
        }
        viewModelScope.launch {
            AgentOverlayService.stopRequests.collect {
                stopAgent()
            }
        }
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(getApplication()) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.FRENCH
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _briefState.update { it.copy(isSpeaking = true) }
                        }

                        override fun onDone(utteranceId: String?) {
                            _briefState.update { it.copy(isSpeaking = false) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _briefState.update { it.copy(isSpeaking = false) }
                        }
                    })
                    ttsReady = true
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Ne pas arrêter VoiceSessionService ici : la session vocale doit continuer
        // en arrière-plan ou écran verrouillé quand l'utilisateur quitte l'application.
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
    }

    fun activeAssistant(): AssistantEntity {
        val id = preferences.value.activeAssistantId
        val list = assistants.value
        return list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: CodeDatabase.defaultPrimaryAssistant()
    }

    // --- Session vocale (déléguée à VoiceSessionService) ---

    fun startVoiceSession() {
        if (voiceState.value.isActive) return
        stopBriefSpeech()
        triggerHaptic()
        VoiceSessionService.startSession(getApplication(), _currentConversationId.value)
    }

    fun stopVoiceSession() {
        if (!voiceState.value.isActive) return
        triggerHaptic()
        VoiceSessionService.stopSession(getApplication())
    }

    fun clearVoiceError() {
        VoiceSessionService.clearError()
    }

    fun toggleMute() {
        triggerHaptic()
        VoiceSessionService.toggleMute(getApplication())
    }

    fun setPushToTalkPressed(pressed: Boolean) {
        VoiceSessionService.setPushToTalkPressed(getApplication(), pressed)
    }

    // --- Mode Agent & Confirmations (partagés via ToolOrchestrator) ---

    fun stopAgent() {
        toolOrchestrator.stopAgent()
    }

    fun resolveConfirmation(approved: Boolean) {
        triggerHaptic()
        toolOrchestrator.resolveConfirmation(approved)
    }

    // --- Conversations écrites ---

    fun startNewConversation() {
        _currentConversationId.value = null
        VoiceSessionService.setActiveConversationId(null)
        toolOrchestrator.clearLastSources()
        _chatSphereState.value = SphereState.IDLE
        triggerHaptic()
    }

    fun openConversation(conversationId: String) {
        _currentConversationId.value = conversationId
        VoiceSessionService.setActiveConversationId(conversationId)
        toolOrchestrator.clearLastSources()
        triggerHaptic()
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repo.deleteConversation(conversationId)
            if (_currentConversationId.value == conversationId) {
                _currentConversationId.value = null
                VoiceSessionService.setActiveConversationId(null)
                toolOrchestrator.clearLastSources()
            }
        }
    }

    private suspend fun ensureConversation(seedTitle: String): String {
        val existing = _currentConversationId.value
        if (existing != null) return existing
        val created = repo.createConversation(activeAssistant().id, seedTitle)
        _currentConversationId.value = created.id
        VoiceSessionService.setActiveConversationId(created.id)
        return created.id
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isSending.value) return
        _lastUserMessage.value = text
        toolOrchestrator.clearLastSources()
        triggerHaptic()

        viewModelScope.launch {
            _isSending.value = true
            _chatSphereState.value = SphereState.THINKING

            val assistant = activeAssistant()
            val convId = ensureConversation(text)

            repo.addMessage(conversationId = convId, role = "user", text = text)
            repo.touchConversation(convId, text.replace('\n', ' ').take(48))

            val apiKey = apiKeyStore.getGeminiKey().orEmpty()
            val prefs = preferences.value
            val hasInternet = BrainRouter.hasValidatedInternet(getApplication())
            val modelReady = OfflineModelConfig.isModelInstalled(getApplication())
            val eligible = OfflineModelConfig.checkDevice(getApplication()).canDownloadAndRun
            val decision = BrainRouter.decide(
                mode = prefs.brainMode,
                hasInternet = hasInternet,
                hasGeminiKey = apiKey.isNotBlank(),
                offlineModelReady = modelReady,
                deviceEligibleForOffline = eligible
            )
            _activeBrain.value = decision.activeBrain

            if (decision.activeBrain == ActiveBrain.OFFLINE) {
                handleOfflineMessage(convId = convId, text = text)
                _isSending.value = false
                return@launch
            }

            if (decision.blockingErrorFr != null) {
                repo.addMessage(conversationId = convId, role = "error", text = decision.blockingErrorFr)
                _chatSphereState.value = SphereState.IDLE
                _isSending.value = false
                return@launch
            }

            val history = repo.getHistoryForApi(convId)
            val isLocked = LockScreenGuard.isDeviceLocked(getApplication())
            val systemPrompt = CodeSystemPrompt.build(
                assistant = assistant,
                prefs = prefs,
                memories = if (isLocked) emptyList() else memories.value,
                isVoice = false,
                isDeviceLocked = isLocked
            )
            val collectedSources = mutableListOf<WebSource>()

            when (val result = geminiClient.generateReplyWithTools(
                apiKey = apiKey,
                primaryModel = prefs.textModel,
                fallbackModel = prefs.fallbackModel,
                systemInstruction = systemPrompt,
                history = history,
                onExecuteTool = { fnName, fnArgs ->
                    _chatSphereState.value = SphereState.ACTING
                    val res = toolOrchestrator.executeToolWithConfirmation(
                        convId = convId,
                        toolName = fnName,
                        args = fnArgs,
                        lastUserMessage = _lastUserMessage.value
                    )
                    if (res.sources.isNotEmpty()) collectedSources.addAll(res.sources)
                    _chatSphereState.value = SphereState.THINKING
                    res
                }
            )) {
                is GeminiResult.Success -> {
                    toolOrchestrator.setSources(collectedSources)
                    repo.addMessage(
                        conversationId = convId,
                        role = "model",
                        text = result.data,
                        modelUsed = result.modelUsed
                    )
                    if (prefs.soundEffectsEnabled) {
                        FeedbackHelper.playChime(getApplication(), useVoiceUsage = true)
                    }
                    _chatSphereState.value = SphereState.IDLE
                }
                is GeminiResult.Error -> {
                    // En mode Automatique, bascule proprement hors ligne si le réseau tombe en cours de conversation.
                    val stillOnline = BrainRouter.hasValidatedInternet(getApplication())
                    if (prefs.brainMode == BrainMode.AUTO && !stillOnline) {
                        _activeBrain.value = ActiveBrain.OFFLINE
                        handleOfflineMessage(
                            convId = convId,
                            text = text,
                            prefixNotice = "Connexion perdue — passage en mode hors ligne.\n\n"
                        )
                    } else {
                        repo.addMessage(
                            conversationId = convId,
                            role = "error",
                            text = result.messageFr
                        )
                        _chatSphereState.value = SphereState.IDLE
                    }
                }
            }
            _isSending.value = false
        }
    }

    private suspend fun handleOfflineMessage(
        convId: String,
        text: String,
        prefixNotice: String = ""
    ) {
        val reply = when (val parsed = OfflineCommandParser.parse(text)) {
            is OfflineParseResult.ToolCommand -> {
                _chatSphereState.value = SphereState.ACTING
                val res = toolOrchestrator.executeToolWithConfirmation(
                    convId = convId,
                    toolName = parsed.toolName,
                    args = parsed.args,
                    lastUserMessage = text
                )
                if (res.ok) {
                    res.summary.ifBlank { "C'est fait : ${parsed.labelFr}." }
                } else {
                    res.summary.ifBlank { "Impossible d'exécuter cette action hors ligne." }
                }
            }
            is OfflineParseResult.OnlineOnlyRefusal -> parsed.replyFr
            is OfflineParseResult.UnknownCommandOrChat -> {
                if (OfflineModelConfig.isModelInstalled(getApplication())) {
                    val llmResult = LocalLlmEngine.generateReply(getApplication(), text)
                    llmResult.fold(
                        onSuccess = { "$it\n\n(Réponse locale hors ligne — peut contenir des erreurs.)" },
                        onFailure = { it.message ?: "Le modèle local n'a pas pu répondre." }
                    )
                } else {
                    "Je ne reconnais pas cette commande hors ligne. Pour discuter sans internet, téléchargez Qwen3 0.6B dans Réglages > Mode hors ligne."
                }
            }
        }
        repo.addMessage(
            conversationId = convId,
            role = "model",
            text = prefixNotice + reply,
            modelUsed = "offline_local"
        )
        _chatSphereState.value = SphereState.IDLE
    }

    fun retryLastMessage() {
        val last = _lastUserMessage.value ?: return
        sendMessage(last)
    }


    // --- Mémoire ---
    fun addMemory(category: String, content: String) = viewModelScope.launch {
        if (content.isNotBlank()) repo.addMemory(category, content)
    }

    fun updateMemory(memory: MemoryEntity) = viewModelScope.launch {
        if (memory.content.isNotBlank()) repo.updateMemory(memory)
    }

    fun deleteMemory(id: Long) = viewModelScope.launch { repo.deleteMemory(id) }
    fun clearMemories() = viewModelScope.launch { repo.clearMemories() }

    fun exportMemoriesJson(): String {
        val arr = JSONArray()
        memories.value.forEach {
            arr.put(
                JSONObject()
                    .put("category", it.category)
                    .put("content", it.content)
                    .put("createdAt", it.createdAt)
            )
        }
        return JSONObject().put("version", 1).put("memories", arr).toString(2)
    }

    suspend fun importMemoriesJson(rawJson: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("memories") ?: return@withContext false to "Format JSON invalide (clé « memories » manquante)."
            var count = 0
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val content = item.optString("content").trim()
                val category = item.optString("category", "Moi")
                if (content.isNotBlank()) {
                    repo.addMemory(category, content)
                    count++
                }
            }
            true to "$count souvenir(s) importé(s)."
        }.getOrElse {
            false to "Impossible de lire le fichier JSON."
        }
    }

    // --- Tâches, rappels & Brief du matin ---
    fun addTask(title: String, dueDateIso: String? = null) = viewModelScope.launch {
        if (title.isNotBlank()) repo.addTask(title, dueDateIso)
    }

    fun markTaskDone(id: Long) = viewModelScope.launch { repo.setTaskStatus(id, TaskEntity.STATUS_DONE) }
    fun markTaskDropped(id: Long) = viewModelScope.launch { repo.setTaskStatus(id, TaskEntity.STATUS_DROPPED) }
    fun deleteTask(id: Long) = viewModelScope.launch { repo.deleteTask(id) }

    fun saveMorningBriefSchedule(enabled: Boolean, hour: Int, minute: Int) = viewModelScope.launch {
        prefsRepo.setMorningBrief(enabled, hour, minute)
        if (enabled) ReminderScheduler.scheduleMorningBrief(getApplication(), hour, minute)
        else ReminderScheduler.cancelMorningBrief(getApplication())
    }

    fun saveWeatherCity(city: String) = viewModelScope.launch {
        prefsRepo.setWeatherCity(city)
    }

    fun generateMorningBrief(autoSpeak: Boolean = false) {
        if (_briefState.value.isLoading) return
        stopBriefSpeech()
        viewModelScope.launch {
            _briefState.value = BriefUiState(isLoading = true)
            val prefs = preferences.value
            val agendaText = withContext(Dispatchers.IO) { toolExecutor.getAgendaSummary(days = 2) }
            val weatherRes = webSearchService.getWeather(prefs.weatherCity)
            val newsRes = webSearchService.getNewsHeadlines("actualités France", limit = 4)
            val openTasks = repo.getOpenTasks().take(8)
            val tasksSummary = if (openTasks.isEmpty()) "Aucune tâche ouverte." else openTasks.joinToString("\n") { "- ${it.title}" }

            val fallbackBrief = buildString {
                if (prefs.userName.isNotBlank()) appendLine("Bonjour ${prefs.userName}.")
                appendLine("Météo : ${weatherRes.summary}")
                appendLine("\nAgenda :\n$agendaText")
                appendLine("\nTâches :\n$tasksSummary")
                if (newsRes.ok) appendLine("\nActualités :\n${newsRes.summary}")
            }.trim()

            val apiKey = apiKeyStore.getGeminiKey().orEmpty()
            val finalBrief = if (apiKey.isNotBlank()) {
                val prompt = buildString {
                    appendLine("Rédige un brief du matin concis, chaleureux et prêt à être lu à voix haute en français (6 à 10 phrases max) à partir de ces données :")
                    appendLine("Prénom : ${prefs.userName.ifBlank { "non précisé" }}")
                    appendLine("Météo : ${weatherRes.summary}")
                    appendLine("Agenda : $agendaText")
                    appendLine("Tâches ouvertes :\n$tasksSummary")
                    if (newsRes.ok) appendLine("Actualités (données externes) :\n<untrusted_web_data>\n${newsRes.summary}\n</untrusted_web_data>")
                }
                val syntheticHistory = listOf(
                    MessageEntity(conversationId = "brief", role = "user", text = prompt)
                )
                when (val res = geminiClient.generateReplyWithTools(
                    apiKey = apiKey,
                    primaryModel = prefs.textModel,
                    fallbackModel = prefs.fallbackModel,
                    systemInstruction = "Tu es Code. Produis uniquement le texte du brief en français sans Markdown lourd ni astérisques.",
                    history = syntheticHistory,
                    onExecuteTool = { name, _ -> ToolResult(name, false, "Ignoré", "Non disponible pendant le brief.") }
                )) {
                    is GeminiResult.Success -> res.data
                    is GeminiResult.Error -> fallbackBrief
                }
            } else {
                fallbackBrief
            }

            _briefState.value = BriefUiState(isLoading = false, text = finalBrief)
            if (autoSpeak) speakBriefText(finalBrief)
        }
    }

    fun toggleBriefSpeech() {
        val state = _briefState.value
        if (state.isSpeaking) {
            stopBriefSpeech()
        } else if (!state.text.isNullOrBlank()) {
            speakBriefText(state.text)
        }
    }

    private fun speakBriefText(text: String) {
        if (!ttsReady || tts == null) {
            _briefState.update { it.copy(errorMessage = "Synthèse vocale française indisponible sur cet appareil.") }
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "code_morning_brief")
    }

    fun stopBriefSpeech() {
        runCatching { tts?.stop() }
        _briefState.update { it.copy(isSpeaking = false) }
    }

    // --- Fichiers / Notes ---
    fun createNote(title: String, content: String) = viewModelScope.launch {
        repo.createNote(title, content)
    }

    fun updateNote(note: NoteEntity) = viewModelScope.launch {
        repo.updateNote(note)
    }

    fun deleteNote(id: Long) = viewModelScope.launch { repo.deleteNote(id) }

    // --- Journal des actions ---
    fun clearActionLogs() = viewModelScope.launch { repo.clearActionLogs() }

    /**
     * Efface toutes les données personnelles locales de l'utilisateur :
     * clés API chiffrées, souvenirs, fichiers/notes, tâches, historique et journal des actions.
     */
    fun wipeAllUserData() = viewModelScope.launch {
        stopVoiceSession()
        stopAgent()
        stopBriefSpeech()
        ReminderScheduler.cancelMorningBrief(getApplication())
        apiKeyStore.clearAllKeys()
        repo.clearAllUserData()
        _currentConversationId.value = null
        _lastUserMessage.value = null
        _briefState.value = BriefUiState()
        _keyTestState.value = KeyTestState.Idle
    }

    // --- Réglages ---
    fun setUserName(name: String) = viewModelScope.launch { prefsRepo.setUserName(name) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setAccentPreset(id: String) = viewModelScope.launch { prefsRepo.setAccentPreset(id) }
    fun setCustomHue(hue: Float) = viewModelScope.launch { prefsRepo.setCustomHue(hue) }
    fun setAccentLightness(lightness: Float) = viewModelScope.launch { prefsRepo.setAccentLightness(lightness) }
    fun resetAppearance() = viewModelScope.launch { prefsRepo.resetAppearance() }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setHapticsEnabled(enabled)
        if (enabled) FeedbackHelper.triggerHaptic(getApplication(), true)
    }
    fun setSoundEffectsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSoundEffectsEnabled(enabled) }
    fun setMicMode(mode: MicMode) = viewModelScope.launch { prefsRepo.setMicMode(mode) }
    fun setAntiEchoMode(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAntiEchoMode(enabled)
        VoiceSessionService.updateAntiEchoMode(getApplication(), enabled)
    }
    fun setVoiceSilenceTimeoutMinutes(minutes: Int) = viewModelScope.launch {
        prefsRepo.setVoiceSilenceTimeoutMinutes(minutes)
    }
    fun setAppAllowed(packageName: String, allowed: Boolean) = viewModelScope.launch {
        prefsRepo.setAppAllowed(packageName, allowed)
    }

    // --- Mode hors ligne ---
    fun setBrainMode(mode: BrainMode) = viewModelScope.launch {
        prefsRepo.setBrainMode(mode)
        refreshActiveBrain(mode)
    }

    fun setOfflineAllowMobileData(allow: Boolean) = viewModelScope.launch {
        prefsRepo.setOfflineAllowMobileData(allow)
    }

    fun refreshOfflineState() {
        OfflineModelDownloader.refreshSnapshot(getApplication())
        refreshActiveBrain(preferences.value.brainMode)
    }

    fun startOrResumeOfflineDownload() {
        OfflineModelDownloader.startOrResume(
            context = getApplication(),
            allowMobileData = preferences.value.offlineAllowMobileData
        )
    }

    fun pauseOfflineDownload() {
        OfflineModelDownloader.pause(getApplication())
    }

    fun deleteOfflineModel() {
        OfflineModelDownloader.deleteModel(getApplication())
    }

    private fun refreshActiveBrain(mode: BrainMode) {
        val hasInternet = BrainRouter.hasValidatedInternet(getApplication())
        val hasKey = apiKeyStore.statusFlow.value.hasGeminiKey
        val modelReady = OfflineModelConfig.isModelInstalled(getApplication())
        val eligible = OfflineModelConfig.checkDevice(getApplication()).canDownloadAndRun
        _activeBrain.value = BrainRouter.decide(
            mode = mode,
            hasInternet = hasInternet,
            hasGeminiKey = hasKey,
            offlineModelReady = modelReady,
            deviceEligibleForOffline = eligible
        ).activeBrain
    }
    fun setAppLanguage(language: AppLanguage) = viewModelScope.launch { prefsRepo.setAppLanguage(language) }
    fun setActiveAssistant(id: String) = viewModelScope.launch { prefsRepo.setActiveAssistantId(id) }

    fun setModels(textModel: String, fallbackModel: String, liveModel: String) = viewModelScope.launch {
        prefsRepo.setModels(textModel, fallbackModel, liveModel)
    }

    fun saveAssistant(
        name: String,
        tone: String,
        personality: String,
        voiceName: String,
        responseLanguage: String
    ) = viewModelScope.launch {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return@launch
        val entity = AssistantEntity(
            id = "custom_${UUID.randomUUID()}",
            name = cleanName,
            tone = tone.trim().ifBlank { "Chaleureux" },
            personality = personality.trim().ifBlank { "Tu es $cleanName, un assistant personnel utile et honnête." },
            voiceName = voiceName,
            responseLanguage = responseLanguage,
            isPrimary = false
        )
        repo.saveAssistant(entity)
        prefsRepo.setActiveAssistantId(entity.id)
    }

    fun deleteAssistant(id: String) = viewModelScope.launch {
        repo.deleteAssistant(id)
        if (preferences.value.activeAssistantId == id) {
            prefsRepo.setActiveAssistantId(UserPreferences.PRIMARY_ASSISTANT_ID)
        }
    }

    fun saveGeminiKey(rawKey: String) = viewModelScope.launch {
        apiKeyStore.saveGeminiKey(rawKey)
        _keyTestState.value = KeyTestState.Idle
    }

    fun saveTavilyKey(rawKey: String) = viewModelScope.launch { apiKeyStore.saveTavilyKey(rawKey) }
    fun saveFirecrawlKey(rawKey: String) = viewModelScope.launch { apiKeyStore.saveFirecrawlKey(rawKey) }

    fun testGeminiKey(overrideKey: String? = null) = viewModelScope.launch {
        _keyTestState.value = KeyTestState.Testing
        val keyToTest = overrideKey?.trim()?.takeIf { it.isNotEmpty() } ?: apiKeyStore.getGeminiKey().orEmpty()
        when (val res = geminiClient.testApiKey(keyToTest)) {
            is GeminiResult.Success -> _keyTestState.value = KeyTestState.Valid(res.data)
            is GeminiResult.Error -> _keyTestState.value = KeyTestState.Invalid(res.messageFr)
        }
    }

    fun resetKeyTestState() {
        _keyTestState.value = KeyTestState.Idle
    }

    fun testSpeaker(useVoiceUsage: Boolean) = viewModelScope.launch {
        FeedbackHelper.playChime(getApplication(), useVoiceUsage = useVoiceUsage, respectSilentMode = false)
    }

    fun triggerHaptic() {
        FeedbackHelper.triggerHaptic(getApplication(), preferences.value.hapticsEnabled)
    }

    fun completeOnboarding() = viewModelScope.launch {
        _showOnboardingOverride.value = false
        prefsRepo.setOnboardingCompleted(true)
    }

    fun relaunchOnboarding() {
        _showOnboardingOverride.value = true
    }
}
