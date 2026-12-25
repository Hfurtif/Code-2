package com.example.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.local.AppPreferences
import com.example.data.local.MicMode
import com.example.data.local.db.CodeDatabase
import com.example.data.local.db.CodeRepository
import com.example.data.security.ApiKeyStore
import com.example.security.LockScreenGuard
import com.example.tools.CodeSystemPrompt
import com.example.tools.ToolOrchestrator
import com.example.ui.VoiceUiState
import com.example.ui.components.SphereState
import com.example.util.FeedbackHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Service au premier plan (microphone | mediaPlayback) qui possède intégralement
 * la session vocale : GeminiLiveClient, micro, lecture audio, exécution des outils,
 * WakeLock/WifiLock, reconnexion automatique et délai d'arrêt après silence.
 * L'interface ne fait qu'observer l'état et envoyer des commandes.
 */
class VoiceSessionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var prefsRepo: AppPreferences
    private lateinit var apiKeyStore: ApiKeyStore
    private lateinit var repo: CodeRepository
    private lateinit var toolOrchestrator: ToolOrchestrator
    private lateinit var liveClient: GeminiLiveClient

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var screenOffReceiver: BroadcastReceiver? = null

    private var silenceJob: Job? = null
    private var reconnectJob: Job? = null
    private var lockCheckJob: Job? = null

    private val userTranscriptBuffer = StringBuilder()
    private val assistantTranscriptBuffer = StringBuilder()

    @Volatile
    private var sessionRunning: Boolean = false

    @Volatile
    private var explicitStopRequested: Boolean = false

    @Volatile
    private var lastActivityAtMs: Long = 0L

    @Volatile
    private var resumptionHandle: String? = null

    @Volatile
    private var reconnectAttempt: Int = 0

    @Volatile
    private var currentStatusText: String = "Connexion…"

    @Volatile
    private var isMuted: Boolean = false

    @Volatile
    private var sessionIncludesMemories: Boolean = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        prefsRepo = AppPreferences(applicationContext)
        apiKeyStore = ApiKeyStore(applicationContext)
        repo = CodeRepository(CodeDatabase.getInstance(applicationContext))
        toolOrchestrator = ToolOrchestrator.shared(applicationContext)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        liveClient = GeminiLiveClient(
            callbacks = object : GeminiLiveCallbacks {
                override fun onConnected() {
                    reconnectAttempt = 0
                    touchActivity()
                    serviceScope.launch {
                        val isPtt = prefsRepo.preferencesFlow.first().micMode == MicMode.PUSH_TO_TALK
                        val status = if (isMuted) "Micro coupé" else if (isPtt) "Maintenez pour parler" else "Écoute"
                        liveClient.setMuted(isMuted)
                        _voiceState.update {
                            it.copy(
                                isActive = true,
                                isMuted = isMuted,
                                statusLabel = status,
                                errorMessage = null
                            )
                        }
                        updateNotification(
                            if (isMuted) "Micro coupé"
                            else if (isPtt) "Prêt (appui pour parler)"
                            else "Écoute en cours…"
                        )
                    }
                }

                override fun onListening() {
                    if (isMuted) return
                    _sphereState.value = SphereState.LISTENING
                    _voiceState.update { it.copy(statusLabel = "Écoute") }
                    updateNotification("Écoute en cours…")
                }

                override fun onSpeaking() {
                    touchActivity()
                    _sphereState.value = SphereState.SPEAKING
                    _voiceState.update { it.copy(statusLabel = "Parle", audioLevel = 0.35f) }
                    updateNotification("Code parle…")
                }

                override fun onThinking() {
                    _sphereState.value = SphereState.THINKING
                    _voiceState.update { it.copy(statusLabel = "Réfléchit", audioLevel = 0f) }
                    updateNotification("Réfléchit…")
                }

                override fun onUserTranscript(text: String) {
                    touchActivity()
                    userTranscriptBuffer.append(text)
                    _voiceState.update { it.copy(userTranscript = userTranscriptBuffer.toString().trim()) }
                }

                override fun onAssistantTranscript(text: String) {
                    touchActivity()
                    assistantTranscriptBuffer.append(text)
                    _voiceState.update { it.copy(assistantTranscript = assistantTranscriptBuffer.toString().trim()) }
                }

                override fun onAudioLevel(level: Float) {
                    if (level > 0.08f) touchActivity()
                    _voiceState.update { it.copy(audioLevel = level) }
                }

                override fun onInterrupted() {
                    touchActivity()
                    _sphereState.value = SphereState.LISTENING
                    _voiceState.update { it.copy(statusLabel = if (isMuted) "Micro coupé" else "Écoute") }
                    assistantTranscriptBuffer.clear()
                }

                override fun onSessionResumptionHandle(handle: String) {
                    resumptionHandle = handle
                }

                override fun onGoAway(timeLeft: String?) {
                    if (sessionRunning && !explicitStopRequested) {
                        scheduleReconnect("Reconnexion…")
                    }
                }

                override fun onToolCall(call: LiveToolCall) {
                    touchActivity()
                    serviceScope.launch {
                        _sphereState.value = SphereState.ACTING
                        _voiceState.update { it.copy(statusLabel = "Agit") }
                        updateNotification("Action : ${call.name}")
                        val convId = ensureActiveConversation("Session vocale")
                        val result = toolOrchestrator.executeToolWithConfirmation(
                            convId = convId,
                            toolName = call.name,
                            args = call.args,
                            lastUserMessage = userTranscriptBuffer.toString().trim().takeIf { it.isNotBlank() }
                        )
                        if (result.sources.isNotEmpty()) {
                            toolOrchestrator.appendSources(result.sources)
                        }
                        touchActivity()
                        liveClient.sendToolResponse(call.id, call.name, result.toJson())
                        if (sessionRunning) {
                            _sphereState.value = SphereState.THINKING
                            _voiceState.update { it.copy(statusLabel = "Réfléchit") }
                        }
                    }
                }

                override fun onClosed(reasonFr: String?, wasExplicitStop: Boolean) {
                    if (wasExplicitStop || explicitStopRequested || !sessionRunning) {
                        stopSessionInternal(reasonFr)
                    } else {
                        scheduleReconnect(reasonFr ?: "Reconnexion en cours…")
                    }
                }

                override fun onError(messageFr: String, httpCode: Int?) {
                    if (explicitStopRequested || !sessionRunning) {
                        stopSessionInternal(messageFr)
                    } else if (VoiceSessionPolicy.isFatalVoiceErrorCode(httpCode)) {
                        stopSessionInternal(messageFr)
                    } else {
                        scheduleReconnect("Connexion instable, reconnexion…", fallbackError = messageFr)
                    }
                }
            },
            context = applicationContext
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSessionInternal(errorMsg = null)
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                if (sessionRunning) {
                    toggleMuteInternal()
                }
                return START_NOT_STICKY
            }
            ACTION_SET_PTT -> {
                if (sessionRunning) {
                    val pressed = intent.getBooleanExtra(EXTRA_PTT_PRESSED, false)
                    touchActivity()
                    liveClient.setPushToTalkActive(pressed)
                    _voiceState.update { it.copy(isPttPressed = pressed) }
                }
                return START_NOT_STICKY
            }
            ACTION_SET_ANTI_ECHO -> {
                val enabled = intent.getBooleanExtra(EXTRA_ANTI_ECHO, false)
                liveClient.setAntiEchoMode(enabled)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val seedConvId = intent.getStringExtra(EXTRA_CONVERSATION_ID)
                promoteToForeground("Connexion à Gemini Live…")
                startSessionInternal(seedConvId)
                return START_NOT_STICKY
            }
            else -> {
                if (!sessionRunning) {
                    promoteToForeground("Session vocale Code")
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseLocksAndWatchers()
        runCatching { liveClient.release() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(statusText: String) {
        currentStatusText = statusText
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startSessionInternal(seedConversationId: String?) {
        if (sessionRunning) {
            updateNotification(currentStatusText)
            return
        }
        explicitStopRequested = false
        sessionRunning = true
        isMuted = false
        resumptionHandle = null
        reconnectAttempt = 0
        userTranscriptBuffer.clear()
        assistantTranscriptBuffer.clear()
        if (!seedConversationId.isNullOrBlank()) {
            _activeConversationId.value = seedConversationId
        }
        touchActivity()
        acquireLocks()
        registerNetworkCallback()
        registerScreenOffReceiver()
        startSilenceWatchdog()

        serviceScope.launch {
            val apiKey = apiKeyStore.getGeminiKey().orEmpty()
            if (apiKey.isBlank()) {
                stopSessionInternal("Ajoutez votre clé API Gemini dans Réglages > Clé pour parler avec Code.")
                return@launch
            }
            val prefs = prefsRepo.preferencesFlow.first()
            if (prefs.soundEffectsEnabled) {
                FeedbackHelper.playChime(applicationContext, useVoiceUsage = true)
            }
            _sphereState.value = SphereState.THINKING
            _voiceState.value = VoiceUiState(
                isActive = true,
                statusLabel = "Connexion…",
                isMuted = false,
                isPttPressed = false
            )
            connectLiveClient(apiKey, isReconnect = false)
        }
    }

    private suspend fun connectLiveClient(apiKey: String, isReconnect: Boolean) {
        if (!sessionRunning || explicitStopRequested) return
        val prefs = prefsRepo.preferencesFlow.first()
        repo.ensurePrimaryAssistant()
        val assistant = repo.assistants.first().firstOrNull { it.id == prefs.activeAssistantId }
            ?: CodeDatabase.defaultPrimaryAssistant()
        val isLocked = LockScreenGuard.isDeviceLocked(applicationContext)
        val memories = if (LockScreenGuard.shouldIncludeMemories(isLocked)) {
            repo.memories.first()
        } else {
            emptyList()
        }
        sessionIncludesMemories = LockScreenGuard.shouldIncludeMemories(isLocked) && memories.isNotEmpty()
        val systemInstruction = CodeSystemPrompt.build(
            assistant = assistant,
            prefs = prefs,
            memories = memories,
            isVoice = true,
            isDeviceLocked = isLocked
        )
        // Ne pas reprendre une ancienne session ayant eu des souvenirs si le téléphone est verrouillé.
        val safeHandle = if (isReconnect && !isLocked) resumptionHandle else null
        if (isLocked) {
            resumptionHandle = null
        }

        liveClient.start(
            apiKey = apiKey,
            model = prefs.liveModel,
            voiceName = assistant.voiceName,
            systemInstruction = systemInstruction,
            pushToTalk = prefs.micMode == MicMode.PUSH_TO_TALK,
            antiEchoMode = prefs.antiEchoMode,
            resumptionHandle = safeHandle
        )
    }

    private fun scheduleReconnect(statusLabel: String, fallbackError: String? = null) {
        if (!sessionRunning || explicitStopRequested) return
        if (reconnectJob?.isActive == true) return
        if (reconnectAttempt >= VoiceSessionPolicy.MAX_RECONNECT_ATTEMPTS) {
            stopSessionInternal(fallbackError ?: "Connexion vocale perdue après plusieurs tentatives.")
            return
        }
        val delayMs = VoiceSessionPolicy.computeReconnectDelayMs(reconnectAttempt)
        reconnectAttempt++
        _sphereState.value = SphereState.THINKING
        _voiceState.update { it.copy(isActive = true, statusLabel = statusLabel) }
        updateNotification(statusLabel)

        reconnectJob = serviceScope.launch {
            delay(delayMs)
            if (!sessionRunning || explicitStopRequested) return@launch
            val apiKey = apiKeyStore.getGeminiKey().orEmpty()
            if (apiKey.isBlank()) {
                stopSessionInternal("Clé API Gemini manquante.")
                return@launch
            }
            connectLiveClient(apiKey, isReconnect = true)
        }
    }

    private fun toggleMuteInternal() {
        isMuted = !isMuted
        liveClient.setMuted(isMuted)
        touchActivity()
        _voiceState.update {
            it.copy(
                isMuted = isMuted,
                statusLabel = if (isMuted) "Micro coupé" else "Écoute",
                audioLevel = if (isMuted) 0f else it.audioLevel
            )
        }
        updateNotification(if (isMuted) "Micro coupé" else "Écoute en cours…")
    }

    private fun stopSessionInternal(errorMsg: String?) {
        val wasRunning = sessionRunning
        explicitStopRequested = true
        sessionRunning = false
        reconnectJob?.cancel()
        reconnectJob = null
        releaseLocksAndWatchers()

        val uText = userTranscriptBuffer.toString().trim()
        val aText = assistantTranscriptBuffer.toString().trim()
        userTranscriptBuffer.clear()
        assistantTranscriptBuffer.clear()
        resumptionHandle = null
        reconnectAttempt = 0
        isMuted = false
        sessionIncludesMemories = false

        runCatching { liveClient.stop() }
        _sphereState.value = SphereState.IDLE
        _voiceState.value = VoiceUiState(
            isActive = false,
            errorMessage = errorMsg
        )

        if (wasRunning && (uText.isNotBlank() || aText.isNotBlank())) {
            val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            persistScope.launch {
                try {
                    val convId = ensureActiveConversation(uText.ifBlank { "Conversation vocale" })
                    if (uText.isNotBlank()) repo.addMessage(convId, "user", uText)
                    if (aText.isNotBlank()) {
                        val model = prefsRepo.preferencesFlow.first().liveModel
                        repo.addMessage(convId, "model", aText, modelUsed = model)
                    }
                } finally {
                    persistScope.cancel()
                }
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun ensureActiveConversation(seedTitle: String): String {
        val existing = _activeConversationId.value
        if (!existing.isNullOrBlank()) return existing
        val prefs = prefsRepo.preferencesFlow.first()
        val created = repo.createConversation(prefs.activeAssistantId, seedTitle)
        _activeConversationId.value = created.id
        return created.id
    }

    private fun touchActivity() {
        lastActivityAtMs = System.currentTimeMillis()
    }

    private fun startSilenceWatchdog() {
        silenceJob?.cancel()
        silenceJob = serviceScope.launch {
            while (isActive && sessionRunning) {
                delay(SILENCE_CHECK_INTERVAL_MS)
                if (!sessionRunning) break
                val timeoutMinutes = prefsRepo.preferencesFlow.first().voiceSilenceTimeoutMinutes
                val elapsed = System.currentTimeMillis() - lastActivityAtMs
                if (VoiceSessionPolicy.shouldStopForSilence(timeoutMinutes, elapsed)) {
                    stopSessionInternal("Session arrêtée automatiquement après $timeoutMinutes min de silence.")
                    break
                }
            }
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Code:VoiceSessionWakeLock")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
        }
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "Code:VoiceSessionWifiLock")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
        }
    }

    private fun releaseLocksAndWatchers() {
        silenceJob?.cancel()
        silenceJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        lockCheckJob?.cancel()
        lockCheckJob = null
        unregisterNetworkCallback()
        unregisterScreenOffReceiver()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_SCREEN_OFF) return
                if (!sessionRunning || explicitStopRequested || !sessionIncludesMemories) return
                lockCheckJob?.cancel()
                lockCheckJob = serviceScope.launch {
                    delay(1200L)
                    if (!sessionRunning || explicitStopRequested || !sessionIncludesMemories) return@launch
                    if (LockScreenGuard.isDeviceLocked(applicationContext)) {
                        // Purge les souvenirs du contexte modèle si le téléphone se verrouille en cours de session.
                        sessionIncludesMemories = false
                        resumptionHandle = null
                        reconnectAttempt = 0
                        val apiKey = apiKeyStore.getGeminiKey().orEmpty()
                        if (apiKey.isNotBlank()) {
                            connectLiveClient(apiKey, isReconnect = false)
                        }
                    }
                }
            }
        }
        screenOffReceiver = receiver
        runCatching {
            registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
    }

    private fun unregisterScreenOffReceiver() {
        val receiver = screenOffReceiver ?: return
        screenOffReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = connectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (sessionRunning && !explicitStopRequested && _voiceState.value.statusLabel.contains("reconnexion", ignoreCase = true)) {
                    reconnectAttempt = 0
                    reconnectJob?.cancel()
                    reconnectJob = null
                    scheduleReconnect("Réseau retrouvé, reconnexion…")
                }
            }
        }
        networkCallback = cb
        runCatching { cm.registerDefaultNetworkCallback(cb) }
    }

    private fun unregisterNetworkCallback() {
        val cm = connectivityManager ?: return
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun updateNotification(statusText: String) {
        currentStatusText = statusText
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Session vocale Code",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notification visible pendant qu'une session vocale Code est active."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, VoiceSessionService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteLabel = if (isMuted) "Réactiver" else "Couper le micro"
        val title = if (isMuted) "Code · Micro coupé" else "Code · Conversation active"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_lock_silent_mode, muteLabel, muteIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Arrêter", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "code_voice_session"
        private const val NOTIFICATION_ID = 4201
        private const val SILENCE_CHECK_INTERVAL_MS = 15_000L

        private const val ACTION_START = "com.example.voice.ACTION_START"
        private const val ACTION_STOP = "com.example.voice.ACTION_STOP"
        private const val ACTION_TOGGLE_MUTE = "com.example.voice.ACTION_TOGGLE_MUTE"
        private const val ACTION_SET_PTT = "com.example.voice.ACTION_SET_PTT"
        private const val ACTION_SET_ANTI_ECHO = "com.example.voice.ACTION_SET_ANTI_ECHO"

        private const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        private const val EXTRA_PTT_PRESSED = "extra_ptt_pressed"
        private const val EXTRA_ANTI_ECHO = "extra_anti_echo"

        private val _voiceState = MutableStateFlow(VoiceUiState())
        val voiceState: StateFlow<VoiceUiState> = _voiceState.asStateFlow()

        private val _sphereState = MutableStateFlow(SphereState.IDLE)
        val sphereState: StateFlow<SphereState> = _sphereState.asStateFlow()

        private val _activeConversationId = MutableStateFlow<String?>(null)
        val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

        fun startSession(context: Context, conversationId: String? = null) {
            val intent = Intent(context, VoiceSessionService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stopSession(context: Context) {
            if (!_voiceState.value.isActive) return
            val intent = Intent(context, VoiceSessionService::class.java).setAction(ACTION_STOP)
            runCatching {
                context.startService(intent)
            }
        }

        fun toggleMute(context: Context) {
            if (!_voiceState.value.isActive) return
            val intent = Intent(context, VoiceSessionService::class.java).setAction(ACTION_TOGGLE_MUTE)
            runCatching {
                context.startService(intent)
            }
        }

        fun setPushToTalkPressed(context: Context, pressed: Boolean) {
            if (!_voiceState.value.isActive) return
            val intent = Intent(context, VoiceSessionService::class.java)
                .setAction(ACTION_SET_PTT)
                .putExtra(EXTRA_PTT_PRESSED, pressed)
            runCatching {
                context.startService(intent)
            }
        }

        fun updateAntiEchoMode(context: Context, enabled: Boolean) {
            if (!_voiceState.value.isActive) return
            val intent = Intent(context, VoiceSessionService::class.java)
                .setAction(ACTION_SET_ANTI_ECHO)
                .putExtra(EXTRA_ANTI_ECHO, enabled)
            runCatching {
                context.startService(intent)
            }
        }

        fun clearError() {
            _voiceState.update { it.copy(errorMessage = null) }
        }

        fun setActiveConversationId(convId: String?) {
            _activeConversationId.value = convId
        }
    }
}
