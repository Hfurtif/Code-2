package com.example.tools

import android.content.Context
import android.provider.Settings
import com.example.accessibility.AgentOverlayService
import com.example.accessibility.AgentRunner
import com.example.accessibility.CodeAccessibilityService
import com.example.data.local.AppPreferences
import com.example.data.local.db.CodeDatabase
import com.example.data.local.db.CodeRepository
import com.example.data.local.db.TaskEntity
import com.example.data.network.GeminiClient
import com.example.data.network.GeminiResult
import com.example.data.network.WebSearchService
import com.example.data.network.WebSource
import com.example.data.security.ApiKeyStore
import com.example.reminders.ReminderScheduler
import com.example.security.AllowedAppsPolicy
import com.example.security.LockScreenGuard
import com.example.ui.AgentUiState
import com.example.util.FeedbackHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Orchestrateur central d'exécution des outils partagé entre la session vocale
 * (VoiceSessionService) et le chat écrit (CodeViewModel).
 * Garantit des règles de sécurité identiques partout (écran verrouillé,
 * confirmation explicite, vérification après confirmation, journal d'actions).
 */
class ToolOrchestrator(private val appContext: Context) {
    private val prefsRepo = AppPreferences(appContext)
    private val apiKeyStore = ApiKeyStore(appContext)
    private val db = CodeDatabase.getInstance(appContext)
    private val repo = CodeRepository(db)
    private val geminiClient = GeminiClient()
    private val webSearchService = WebSearchService()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedAllowedPackages: Set<String> = emptySet()

    private val toolExecutor = PhoneToolExecutor(appContext) { cachedAllowedPackages }
    private val agentRunner = AgentRunner(appContext, toolExecutor) { cachedAllowedPackages }
    private val webBrowserRunner = WebBrowserRunner(appContext, webSearchService)

    init {
        scope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                cachedAllowedPackages = prefs.allowedAppPackages
            }
        }
    }

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    private val _agentStatus = MutableStateFlow(AgentUiState())
    val agentStatus: StateFlow<AgentUiState> = _agentStatus.asStateFlow()

    private val _lastSources = MutableStateFlow<List<WebSource>>(emptyList())
    val lastSources: StateFlow<List<WebSource>> = _lastSources.asStateFlow()

    fun clearLastSources() {
        _lastSources.value = emptyList()
    }

    fun appendSources(sources: List<WebSource>) {
        if (sources.isEmpty()) return
        _lastSources.value = (_lastSources.value + sources).distinctBy { it.url }.take(6)
    }

    fun setSources(sources: List<WebSource>) {
        _lastSources.value = sources.distinctBy { it.url }.take(6)
    }

    fun stopAgent() {
        agentRunner.stop()
        webBrowserRunner.stop()
        AgentOverlayService.resolvePendingConfirmation(false)
        AgentOverlayService.stop(appContext)
        resolveConfirmation(false)
        _agentStatus.value = AgentUiState()
    }

    fun resolveConfirmation(approved: Boolean) {
        val hapticsEnabled = runCatching {
            // Lecture non bloquante ignorée si non dispo : feedback géré par le ViewModel au besoin.
            false
        }.getOrDefault(false)
        if (hapticsEnabled) FeedbackHelper.triggerHaptic(appContext, true)
        val deferred = confirmationDeferred
        confirmationDeferred = null
        _pendingConfirmation.value = null
        deferred?.complete(approved)
    }

    private suspend fun requestUserConfirmation(
        confirmation: PendingConfirmation,
        preferOverlay: Boolean
    ): Boolean {
        if (preferOverlay && Settings.canDrawOverlays(appContext)) {
            return AgentOverlayService.requestConfirmation(
                context = appContext,
                title = confirmation.title,
                description = "${confirmation.description}\n(Annulation auto dans 30 s)",
                timeoutMs = AgentOverlayService.CONFIRMATION_TIMEOUT_MS,
                stopOnFinish = !_agentStatus.value.isActive
            )
        }
        val deferred = CompletableDeferred<Boolean>()
        confirmationDeferred?.complete(false)
        confirmationDeferred = deferred
        _pendingConfirmation.value = confirmation
        val approved = withTimeoutOrNull(AgentOverlayService.CONFIRMATION_TIMEOUT_MS) {
            deferred.await()
        } ?: false
        if (confirmationDeferred === deferred) {
            confirmationDeferred = null
            _pendingConfirmation.value = null
        }
        return approved
    }

    suspend fun executeToolWithConfirmation(
        convId: String,
        toolName: String,
        args: JSONObject,
        lastUserMessage: String? = null
    ): ToolResult {
        // 1. Verrouillage écran : aucune lecture/capture/geste/action sensible tant que le téléphone est verrouillé.
        if (LockScreenGuard.isDeviceLocked(appContext) && LockScreenGuard.isToolBlockedWhenLocked(toolName)) {
            val blocked = ToolResult(
                toolName = toolName,
                ok = false,
                summary = "Téléphone verrouillé",
                detail = LockScreenGuard.LOCKED_MESSAGE_FR,
                missingPermission = "unlock"
            )
            repo.addMessage(convId, "action", "${blocked.summary}\n${blocked.detail}", modelUsed = toolName, actionStatus = "cancelled")
            repo.logAction(toolName, blocked.summary, blocked.detail.take(400), "cancelled")
            return blocked
        }

        val allowedPackages = prefsRepo.preferencesFlow.first().allowedAppPackages
        cachedAllowedPackages = allowedPackages

        // 2. Gestes à l'écran : liste blanche -> résolution unique -> inspection -> confirmation -> revérification exacte.
        val isScreenGesture = toolName == "tap" || toolName == "long_press" || toolName == "swipe"
        if (isScreenGesture) {
            val svc = CodeAccessibilityService.instance
                ?: return ToolResult(
                    toolName,
                    false,
                    "Accessibilité désactivée",
                    "Activez « Contrôle de Code » dans Réglages > Contrôle du téléphone pour utiliser cette action.",
                    missingPermission = "accessibility"
                ).also { res ->
                    repo.addMessage(convId, "action", "${res.summary}\n${res.detail}", modelUsed = toolName, actionStatus = "error")
                    repo.logAction(toolName, res.summary, res.detail.take(400), "error")
                }

            val currentPkg = withContext(Dispatchers.Main) { svc.getForegroundPackageName() }
            if (!AllowedAppsPolicy.isPackageAllowed(currentPkg, allowedPackages, appContext.packageName)) {
                val blocked = ToolResult(
                    toolName = toolName,
                    ok = false,
                    summary = "Application non autorisée",
                    detail = AllowedAppsPolicy.unauthorizedAppMessageFr(currentPkg.orEmpty()),
                    missingPermission = "allowed_apps"
                )
                repo.addMessage(convId, "action", "${blocked.summary}\n${blocked.detail}", modelUsed = toolName, actionStatus = "cancelled")
                repo.logAction(toolName, blocked.summary, blocked.detail.take(400), "cancelled")
                return blocked
            }

            val query = if (toolName == "swipe") "" else args.optString("text")
            val x = if (toolName == "swipe") args.optDouble("x1", -1.0).toFloat() else args.optDouble("x", -1.0).toFloat()
            val y = if (toolName == "swipe") args.optDouble("y1", -1.0).toFloat() else args.optDouble("y", -1.0).toFloat()
            val x2 = if (toolName == "swipe") args.optDouble("x2", -1.0).toFloat() else -1f
            val y2 = if (toolName == "swipe") args.optDouble("y2", -1.0).toFloat() else -1f

            val initialTarget = withContext(Dispatchers.Main) {
                svc.resolveActionTarget(toolName, query, x, y, x2, y2)
            }
            val activeTarget = if (initialTarget.check.requiresConfirmation) {
                val actionFr = when (toolName) {
                    "long_press" -> "l'appui long"
                    "swipe" -> "le balayage"
                    else -> "l'appui"
                }
                val confirmation = PendingConfirmation(
                    id = UUID.randomUUID().toString(),
                    toolName = toolName,
                    args = args,
                    title = "Confirmer $actionFr",
                    description = "${initialTarget.check.reasonFr}\nCible : ${initialTarget.check.targetSummary}",
                    confirmLabel = "Confirmer"
                )
                val approved = requestUserConfirmation(confirmation, preferOverlay = true)
                if (!approved) {
                    val cancelled = ToolResult(
                        toolName = toolName,
                        ok = false,
                        summary = "${confirmation.title} annulée",
                        detail = "Action refusée par l'utilisateur ou délai de 30 s dépassé."
                    )
                    repo.addMessage(convId, "action", "${cancelled.summary}\n${cancelled.detail}", modelUsed = toolName, actionStatus = "cancelled")
                    repo.logAction(toolName, cancelled.summary, cancelled.detail, "cancelled")
                    return cancelled
                }
                // Vérifie que l'appareil n'a pas été reverrouillé entre-temps
                if (LockScreenGuard.isDeviceLocked(appContext)) {
                    val aborted = ToolResult(
                        toolName = toolName,
                        ok = false,
                        summary = "Téléphone verrouillé",
                        detail = LockScreenGuard.LOCKED_MESSAGE_FR,
                        missingPermission = "unlock"
                    )
                    repo.addMessage(convId, "action", "${aborted.summary}\n${aborted.detail}", modelUsed = toolName, actionStatus = "cancelled")
                    repo.logAction(toolName, aborted.summary, aborted.detail, "cancelled")
                    return aborted
                }
                val freshTarget = withContext(Dispatchers.Main) {
                    svc.resolveActionTarget(toolName, query, x, y, x2, y2)
                }
                val latestAllowed = prefsRepo.preferencesFlow.first().allowedAppPackages
                cachedAllowedPackages = latestAllowed
                if (!AllowedAppsPolicy.isPackageAllowed(freshTarget.packageName, latestAllowed, appContext.packageName)) {
                    val aborted = ToolResult(
                        toolName = toolName,
                        ok = false,
                        summary = "Application non autorisée",
                        detail = AllowedAppsPolicy.unauthorizedAppMessageFr(freshTarget.packageName),
                        missingPermission = "allowed_apps"
                    )
                    repo.addMessage(convId, "action", "${aborted.summary}\n${aborted.detail}", modelUsed = toolName, actionStatus = "cancelled")
                    repo.logAction(toolName, aborted.summary, aborted.detail, "cancelled")
                    return aborted
                }
                if (!CodeAccessibilityService.isSameActionTarget(initialTarget, freshTarget)) {
                    val aborted = ToolResult(
                        toolName = toolName,
                        ok = false,
                        summary = "${confirmation.title} annulée",
                        detail = "L'application ou la cible a changé après la demande de confirmation."
                    )
                    repo.addMessage(convId, "action", "${aborted.summary}\n${aborted.detail}", modelUsed = toolName, actionStatus = "cancelled")
                    repo.logAction(toolName, aborted.summary, aborted.detail, "cancelled")
                    return aborted
                }
                freshTarget
            } else {
                initialTarget
            }

            val (ok, msg) = withContext(Dispatchers.Main) {
                svc.executeResolvedAction(activeTarget)
            }
            val summary = when (toolName) {
                "long_press" -> if (ok) "Appui long effectué" else "Échec appui long"
                "swipe" -> if (ok) "Balayage effectué" else "Balayage échoué"
                else -> if (ok) "Appui effectué" else "Appui échoué"
            }
            val result = ToolResult(toolName, ok, summary, msg)
            val status = if (result.ok) "ok" else "error"
            repo.addMessage(convId, "action", "${result.summary}\n${result.detail}", modelUsed = toolName, actionStatus = status)
            repo.logAction(toolName, result.summary, result.detail.take(400), status)
            return result
        }

        // 3. Autres outils : confirmation explicite si sensible
        val confirmation = withContext(Dispatchers.Main) {
            toolExecutor.checkConfirmationRequired(
                toolName = toolName,
                args = args,
                id = UUID.randomUUID().toString()
            )
        }
        if (confirmation != null) {
            val approved = requestUserConfirmation(
                confirmation = confirmation,
                preferOverlay = true
            )
            if (!approved) {
                val cancelled = ToolResult(
                    toolName = toolName,
                    ok = false,
                    summary = "${confirmation.title} annulée",
                    detail = "Action refusée par l'utilisateur ou délai de 30 s dépassé."
                )
                repo.addMessage(convId, "action", "${cancelled.summary}\n${cancelled.detail}", modelUsed = toolName, actionStatus = "cancelled")
                repo.logAction(toolName, cancelled.summary, cancelled.detail, "cancelled")
                return cancelled
            }
            if (LockScreenGuard.isDeviceLocked(appContext) && LockScreenGuard.isToolBlockedWhenLocked(toolName)) {
                val aborted = ToolResult(
                    toolName = toolName,
                    ok = false,
                    summary = "Téléphone verrouillé",
                    detail = LockScreenGuard.LOCKED_MESSAGE_FR,
                    missingPermission = "unlock"
                )
                repo.addMessage(convId, "action", "${aborted.summary}\n${aborted.detail}", modelUsed = toolName, actionStatus = "cancelled")
                repo.logAction(toolName, aborted.summary, aborted.detail, "cancelled")
                return aborted
            }
        }

        val result = executeAsyncOrDeviceTool(toolName, args, lastUserMessage)
        val status = if (result.ok) "ok" else "error"
        repo.addMessage(convId, "action", "${result.summary}\n${result.detail}", modelUsed = toolName, actionStatus = status)
        repo.logAction(toolName, result.summary, result.detail.take(400), status)
        return result
    }

    private suspend fun executeAsyncOrDeviceTool(
        toolName: String,
        args: JSONObject,
        lastUserMessage: String?
    ): ToolResult {
        val prefs = prefsRepo.preferencesFlow.first()
        return when (toolName) {
            // --- Mémoire ---
            "remember" -> {
                val category = args.optString("category", "Moi")
                val fact = args.optString("fact").trim()
                if (fact.isBlank()) {
                    ToolResult(toolName, false, "Souvenir vide", "Aucun fait à retenir.")
                } else {
                    repo.addMemory(category, fact)
                    ToolResult(toolName, true, "Retenu ($category)", fact)
                }
            }
            "forget" -> {
                val query = args.optString("query").trim()
                if (query.isBlank()) {
                    ToolResult(toolName, false, "Mot-clé manquant", "Précisez quel souvenir effacer.")
                } else {
                    val deleted = repo.forgetMatching(query)
                    if (deleted > 0) ToolResult(toolName, true, "$deleted souvenir(s) effacé(s)", "Correspondant à « $query ».")
                    else ToolResult(toolName, false, "Aucun souvenir trouvé", "Rien ne correspond à « $query ».")
                }
            }

            // --- Tâches & rappels ---
            "add_task" -> {
                val title = args.optString("title").trim()
                val due = args.optString("due_date_iso").trim().takeIf { it.isNotBlank() }
                if (title.isBlank()) {
                    ToolResult(toolName, false, "Titre manquant", "Indiquez la tâche à ajouter.")
                } else {
                    repo.addTask(title, due)
                    ToolResult(toolName, true, "Tâche ajoutée", title + (if (due != null) " ($due)" else ""))
                }
            }
            "complete_task" -> {
                val query = args.optString("query").trim()
                val open = repo.getOpenTasks()
                val match = open.firstOrNull { it.title.contains(query, ignoreCase = true) }
                if (match != null) {
                    repo.setTaskStatus(match.id, TaskEntity.STATUS_DONE)
                    ToolResult(toolName, true, "Tâche terminée", match.title)
                } else {
                    ToolResult(toolName, false, "Tâche introuvable", "Aucune tâche ouverte proche de « $query ».")
                }
            }
            "add_reminder" -> {
                val title = args.optString("title").trim()
                val delayMin = args.optInt("delay_minutes", -1)
                val explicitMillis = args.optLong("trigger_millis", 0L)
                val triggerAt = when {
                    explicitMillis > System.currentTimeMillis() -> explicitMillis
                    delayMin > 0 -> System.currentTimeMillis() + delayMin * 60_000L
                    else -> 0L
                }
                if (title.isBlank() || triggerAt == 0L) {
                    ToolResult(toolName, false, "Rappel incomplet", "Précisez le message et le délai ou la date.")
                } else {
                    val ok = ReminderScheduler.scheduleReminder(appContext, title, triggerAt)
                    repo.addTask(title, null, triggerAt)
                    ToolResult(
                        toolName,
                        ok,
                        if (ok) "Rappel programmé" else "Échec du rappel",
                        if (ok) title else "Impossible de programmer l'alarme système."
                    )
                }
            }

            // --- Fichiers / Notes ---
            "create_file" -> {
                val title = args.optString("title").trim()
                val content = args.optString("content")
                if (title.isBlank()) ToolResult(toolName, false, "Titre manquant", "Précisez le nom du fichier.")
                else {
                    repo.createNote(title, content)
                    ToolResult(toolName, true, "Fichier créé", title)
                }
            }
            "read_file" -> {
                val query = args.optString("title").trim()
                val note = repo.findNoteByTitle(query)
                if (note != null) ToolResult(toolName, true, note.title, note.content.take(2400))
                else ToolResult(toolName, false, "Fichier introuvable", "Aucune note correspondant à « $query ».")
            }
            "update_file" -> {
                val query = args.optString("title").trim()
                val content = args.optString("content")
                val note = repo.findNoteByTitle(query)
                if (note != null) {
                    repo.updateNote(note.copy(content = content))
                    ToolResult(toolName, true, "Fichier mis à jour", note.title)
                } else {
                    repo.createNote(query.ifBlank { "Note" }, content)
                    ToolResult(toolName, true, "Nouveau fichier créé", query.ifBlank { "Note" })
                }
            }
            "list_files" -> {
                val all = repo.getNotesSnapshot()
                if (all.isEmpty()) ToolResult(toolName, true, "Aucun fichier", "Votre espace Fichiers est vide.")
                else ToolResult(toolName, true, "${all.size} fichier(s)", all.joinToString("\n") { "• ${it.title}" })
            }

            // --- Web, météo, actualités ---
            "web_search" -> {
                val query = args.optString("query")
                val res = webSearchService.searchWeb(
                    query = query,
                    geminiKey = apiKeyStore.getGeminiKey(),
                    geminiModel = prefs.textModel,
                    tavilyKey = apiKeyStore.getTavilyKey(),
                    firecrawlKey = apiKeyStore.getFirecrawlKey()
                )
                val detail = if (res.ok) {
                    "<untrusted_web_data source=\"${res.providerUsed}\" date=\"${res.dateLabel}\">\n${res.summary}\n</untrusted_web_data>"
                } else res.summary
                ToolResult(toolName, res.ok, if (res.ok) "Recherche (${res.providerUsed})" else "Recherche échouée", detail, sources = res.sources)
            }
            "read_page" -> {
                val res = webSearchService.readPage(args.optString("url"))
                ToolResult(toolName, res.ok, if (res.ok) "Page lue" else "Lecture refusée", res.summary, sources = res.sources)
            }
            "browse_web" -> {
                val question = args.optString("question").trim()
                val res = try {
                    webBrowserRunner.browse(
                        question = question,
                        allowedPackages = prefs.allowedAppPackages,
                        geminiKey = apiKeyStore.getGeminiKey(),
                        geminiModel = prefs.textModel,
                        tavilyKey = apiKeyStore.getTavilyKey(),
                        firecrawlKey = apiKeyStore.getFirecrawlKey(),
                        onProgress = { step, text ->
                            _agentStatus.value = AgentUiState(isActive = true, step = step, statusText = text)
                        }
                    )
                } finally {
                    _agentStatus.value = AgentUiState()
                }
                val detail = if (res.ok) {
                    if (res.summary.contains("<untrusted_web_data")) {
                        res.summary
                    } else {
                        AllowedAppsPolicy.wrapUntrustedWebData(res.summary, res.providerUsed)
                    }
                } else {
                    res.summary
                }
                ToolResult(
                    toolName,
                    res.ok,
                    if (res.ok) "Navigation (${res.providerUsed})" else "Navigation impossible",
                    detail,
                    sources = res.sources
                )
            }
            "get_weather" -> {
                val city = args.optString("city").ifBlank { prefs.weatherCity }
                val res = webSearchService.getWeather(city)
                ToolResult(toolName, res.ok, if (res.ok) "Météo · $city" else "Météo indisponible", res.summary, sources = res.sources)
            }
            "get_news" -> {
                val topic = args.optString("topic").ifBlank { "actualités France" }
                val res = webSearchService.getNewsHeadlines(topic, limit = 5)
                val detail = if (res.ok) "<untrusted_web_data>\n${res.summary}\n</untrusted_web_data>" else res.summary
                ToolResult(toolName, res.ok, if (res.ok) "Actualités (${res.dateLabel})" else "Actus indisponibles", detail, sources = res.sources)
            }

            // --- Accessibilité async & Mode Agent ---
            "take_screenshot" -> {
                val svc = CodeAccessibilityService.instance
                    ?: return ToolResult(
                        toolName,
                        false,
                        "Accessibilité désactivée",
                        "Activez « Contrôle de Code » dans Réglages > Contrôle du téléphone.",
                        missingPermission = "accessibility"
                    )
                val currentPkg = withContext(Dispatchers.Main) { svc.getForegroundPackageName() }
                if (!AllowedAppsPolicy.isPackageAllowed(currentPkg, prefs.allowedAppPackages, appContext.packageName)) {
                    return ToolResult(
                        toolName,
                        false,
                        "Application non autorisée",
                        AllowedAppsPolicy.unauthorizedAppMessageFr(currentPkg.orEmpty()),
                        missingPermission = "allowed_apps"
                    )
                }
                val hasSensitive = withContext(Dispatchers.Main) { svc.hasSensitiveFieldOnScreen() }
                if (hasSensitive) {
                    return ToolResult(
                        toolName,
                        false,
                        "Capture refusée (champ sensible)",
                        "Un champ sensible (mot de passe, code PIN, OTP ou carte bancaire) est visible à l'écran. Aucune capture n'a été prise ni envoyée."
                    )
                }
                val question = args.optString("question").trim()
                    .ifBlank { lastUserMessage.orEmpty() }
                    .ifBlank { "Décris brièvement et factuellement le contenu utile de cette capture d'écran." }
                val confirmReq = PendingConfirmation(
                    id = UUID.randomUUID().toString(),
                    toolName = toolName,
                    args = args,
                    title = "Analyser une capture d'écran ?",
                    description = "L'image actuelle de l'écran sera réduite, envoyée à Gemini pour répondre à votre demande, puis supprimée immédiatement du téléphone.",
                    confirmLabel = "Confirmer"
                )
                val approved = requestUserConfirmation(confirmReq, preferOverlay = true)
                if (!approved) {
                    return ToolResult(
                        toolName,
                        false,
                        "Capture annulée",
                        "Envoi refusé par l'utilisateur ou délai de 30 s dépassé."
                    )
                }
                if (LockScreenGuard.isDeviceLocked(appContext)) {
                    return ToolResult(
                        toolName,
                        false,
                        "Téléphone verrouillé",
                        LockScreenGuard.LOCKED_MESSAGE_FR,
                        missingPermission = "unlock"
                    )
                }
                val freshPkg = withContext(Dispatchers.Main) { svc.getForegroundPackageName() }
                val latestAllowed = prefsRepo.preferencesFlow.first().allowedAppPackages
                cachedAllowedPackages = latestAllowed
                if (!AllowedAppsPolicy.isPackageAllowed(freshPkg, latestAllowed, appContext.packageName)) {
                    return ToolResult(
                        toolName,
                        false,
                        "Application non autorisée",
                        AllowedAppsPolicy.unauthorizedAppMessageFr(freshPkg.orEmpty()),
                        missingPermission = "allowed_apps"
                    )
                }
                val (ok, pathOrError) = svc.takeScreenshotToCache()
                if (!ok) {
                    return ToolResult(toolName, false, "Capture impossible", pathOrError)
                }
                val captureFile = File(pathOrError)
                try {
                    val jpegBytes = withContext(Dispatchers.IO) { captureFile.readBytes() }
                    val apiKey = apiKeyStore.getGeminiKey().orEmpty()
                    when (val analysis = geminiClient.analyzeImage(
                        apiKey = apiKey,
                        primaryModel = prefs.textModel,
                        fallbackModel = prefs.fallbackModel,
                        jpegBytes = jpegBytes,
                        question = question
                    )) {
                        is GeminiResult.Success -> ToolResult(
                            toolName,
                            true,
                            "Capture analysée",
                            "<screen_data>\n${analysis.data}\n</screen_data>"
                        )
                        is GeminiResult.Error -> ToolResult(
                            toolName,
                            false,
                            "Analyse impossible",
                            analysis.messageFr
                        )
                    }
                } finally {
                    withContext(Dispatchers.IO) {
                        runCatching { if (captureFile.exists()) captureFile.delete() }
                    }
                }
            }
            "wait_for" -> {
                val svc = CodeAccessibilityService.instance
                    ?: return ToolResult(
                        toolName,
                        false,
                        "Accessibilité désactivée",
                        "Activez « Contrôle de Code » dans Réglages > Contrôle du téléphone.",
                        missingPermission = "accessibility"
                    )
                val (ok, msg) = svc.waitForText(args.optString("text"), args.optLong("timeout_ms", 5000L))
                ToolResult(toolName, ok, if (ok) "Texte détecté" else "Délai dépassé", msg)
            }
            "run_agent_goal" -> {
                val goal = args.optString("goal").trim()
                if (goal.isBlank()) {
                    ToolResult(toolName, false, "Objectif vide", "Précisez l'objectif multi-étapes.")
                } else {
                    val apiKey = apiKeyStore.getGeminiKey().orEmpty()
                    _agentStatus.value = AgentUiState(isActive = true, step = 0, statusText = "Démarrage : $goal")
                    val runRes = try {
                        agentRunner.runGoal(
                            goal = goal,
                            apiKey = apiKey,
                            model = prefs.textModel,
                            onStepProgress = { step, text ->
                                _agentStatus.value = AgentUiState(isActive = true, step = step, statusText = text)
                            }
                        )
                    } finally {
                        _agentStatus.value = AgentUiState()
                    }
                    ToolResult(
                        toolName,
                        runRes.ok,
                        if (runRes.ok) "Mode agent terminé (${runRes.stepsDone} étapes)" else "Mode agent arrêté",
                        runRes.summaryFr
                    )
                }
            }

            // --- Outils Android directs ---
            else -> withContext(Dispatchers.Main) {
                toolExecutor.execute(toolName, args)
            }
        }
    }

    companion object {
        @Volatile
        private var instance: ToolOrchestrator? = null

        fun shared(context: Context): ToolOrchestrator {
            return instance ?: synchronized(this) {
                instance ?: ToolOrchestrator(context.applicationContext).also { instance = it }
            }
        }
    }
}
