package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.offline.LocalLlmEngine
import com.example.security.InternalLaunchBridge
import com.example.security.TrustedLaunchDirective
import com.example.ui.CodeViewModel
import com.example.ui.MainTab
import com.example.ui.SettingsRoute
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.components.CodeBottomNavigationBar
import com.example.ui.components.CodeTopBar
import com.example.ui.components.MiniNoyau
import com.example.ui.screens.CodeHomeScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HistorySheet
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsFlowScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.CodeAppTheme
import com.example.ui.theme.CodeTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Les Intents externes (dont ACTION_ASSIST / ACTION_VOICE_COMMAND) ouvrent uniquement
        // l'application micro éteint : aucun extra externe n'est lu ni exécuté.
        setContent {
            val vm: CodeViewModel = viewModel()
            val directive by InternalLaunchBridge.directive.collectAsStateWithLifecycle()
            CodeApp(
                vm = vm,
                directive = directive,
                onDirectiveHandled = { InternalLaunchBridge.consume() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Aucun démarrage automatique du micro depuis un Intent externe.
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            LocalLlmEngine.unloadImmediatelyFromMemoryPressure()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeApp(
    vm: CodeViewModel,
    directive: TrustedLaunchDirective,
    onDirectiveHandled: () -> Unit
) {
    val context = LocalContext.current
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val keyStatus by vm.keyStatus.collectAsStateWithLifecycle()
    val keyTestState by vm.keyTestState.collectAsStateWithLifecycle()
    val assistants by vm.assistants.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val openTasksCount by vm.openTasksCount.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val actionLogs by vm.actionLogs.collectAsStateWithLifecycle()
    val messages by vm.currentMessages.collectAsStateWithLifecycle()
    val lastSources by vm.lastSources.collectAsStateWithLifecycle()
    val agentStatus by vm.agentStatus.collectAsStateWithLifecycle()
    val briefState by vm.briefState.collectAsStateWithLifecycle()
    val isSending by vm.isSending.collectAsStateWithLifecycle()
    val sphereState by vm.sphereState.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val pendingConfirmation by vm.pendingConfirmation.collectAsStateWithLifecycle()
    val onboardingOverride by vm.showOnboardingOverride.collectAsStateWithLifecycle()
    val activeBrain by vm.activeBrain.collectAsStateWithLifecycle()
    val offlineDownloadState by vm.offlineDownloadState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(MainTab.CODE) }
    var settingsRoute by remember { mutableStateOf<SettingsRoute?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showAssistantMenu by remember { mutableStateOf(false) }
    var autoExpandComposer by remember { mutableStateOf(false) }

    val voicePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            vm.startVoiceSession()
        }
    }

    val startVoiceWithPermissions: () -> Unit = {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            vm.startVoiceSession()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            voicePermissionsLauncher.launch(perms)
        }
    }

    val showOnboarding = !prefs.onboardingCompleted || onboardingOverride

    // Exécute les raccourcis provenant du widget, de la tuile rapide, du bouton assistant ou de la notif brief
    LaunchedEffect(directive.nonce, showOnboarding) {
        if (directive.nonce == 0L || showOnboarding) return@LaunchedEffect
        settingsRoute = null
        when {
            directive.openBrief -> {
                selectedTab = MainTab.TODAY
                vm.generateMorningBrief(autoSpeak = true)
            }
            directive.launchVoice -> {
                selectedTab = MainTab.CODE
                startVoiceWithPermissions()
            }
            directive.launchWrite -> {
                selectedTab = MainTab.CODE
                autoExpandComposer = true
            }
        }
        onDirectiveHandled()
    }

    val activeAssistant = assistants.firstOrNull { it.id == prefs.activeAssistantId } ?: assistants.firstOrNull()
    val activeAssistantName = activeAssistant?.name ?: "Code"

    CodeAppTheme(
        themeMode = prefs.themeMode,
        accentHue = prefs.accentHue,
        accentSaturation = prefs.accentSaturation,
        accentLightness = prefs.accentLightness
    ) {
        val colors = CodeTheme.colors

        when {
            showOnboarding -> {
                OnboardingScreen(
                    initialName = prefs.userName,
                    initialMicMode = prefs.micMode,
                    hasSavedKey = keyStatus.hasGeminiKey,
                    keyTestState = keyTestState,
                    onSaveName = vm::setUserName,
                    onSaveKey = vm::saveGeminiKey,
                    onTestKey = vm::testGeminiKey,
                    onSelectMicMode = vm::setMicMode,
                    onFinish = {
                        vm.completeOnboarding()
                        settingsRoute = null
                    }
                )
            }

            settingsRoute != null -> {
                SettingsFlowScreen(
                    route = settingsRoute ?: SettingsRoute.Root,
                    preferences = prefs,
                    assistants = assistants,
                    actionLogs = actionLogs,
                    keyStatus = keyStatus,
                    keyTestState = keyTestState,
                    onNavigate = {
                        vm.resetKeyTestState()
                        settingsRoute = it
                    },
                    onClose = {
                        vm.resetKeyTestState()
                        settingsRoute = null
                    },
                    onSaveName = vm::setUserName,
                    onSelectAssistant = vm::setActiveAssistant,
                    onCreateAssistant = vm::saveAssistant,
                    onDeleteAssistant = vm::deleteAssistant,
                    onSelectTheme = vm::setThemeMode,
                    onSelectPreset = vm::setAccentPreset,
                    onHueChange = vm::setCustomHue,
                    onLightnessChange = vm::setAccentLightness,
                    onResetAppearance = vm::resetAppearance,
                    onToggleHaptics = vm::setHapticsEnabled,
                    onToggleSounds = vm::setSoundEffectsEnabled,
                    onTestSpeaker = vm::testSpeaker,
                    onSelectMicMode = vm::setMicMode,
                    onToggleAntiEcho = vm::setAntiEchoMode,
                    onSelectSilenceTimeout = vm::setVoiceSilenceTimeoutMinutes,
                    onSelectLanguage = vm::setAppLanguage,
                    onToggleAllowedApp = vm::setAppAllowed,
                    onClearActionLogs = vm::clearActionLogs,
                    onWipeAllData = vm::wipeAllUserData,
                    activeBrain = activeBrain,
                    offlineDownloadState = offlineDownloadState,
                    onRefreshOfflineState = vm::refreshOfflineState,
                    onSelectBrainMode = vm::setBrainMode,
                    onToggleOfflineMobileData = vm::setOfflineAllowMobileData,
                    onStartOrResumeOfflineDownload = vm::startOrResumeOfflineDownload,
                    onPauseOfflineDownload = vm::pauseOfflineDownload,
                    onDeleteOfflineModel = vm::deleteOfflineModel,
                    onSaveGeminiKey = vm::saveGeminiKey,
                    onSaveTavilyKey = vm::saveTavilyKey,
                    onSaveFirecrawlKey = vm::saveFirecrawlKey,
                    onTestGeminiKey = vm::testGeminiKey,
                    onSaveModels = vm::setModels,
                    onRelaunchOnboarding = {
                        settingsRoute = null
                        vm.relaunchOnboarding()
                    }
                )
            }

            else -> {
                Scaffold(
                    containerColor = colors.background,
                    topBar = {
                        if (selectedTab != MainTab.CODE) {
                            CodeTopBar(
                                title = selectedTab.label,
                                showDropdown = false,
                                onHistoryClick = { showHistory = true },
                                onSettingsClick = { settingsRoute = SettingsRoute.Root }
                            )
                        }
                    },
                    bottomBar = {
                        CodeBottomNavigationBar(
                            selectedTab = selectedTab,
                            todayBadgeCount = openTasksCount,
                            onTabSelected = { selectedTab = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .padding(innerPadding)
                    ) {
                        Crossfade(
                            targetState = selectedTab,
                            modifier = Modifier.fillMaxSize(),
                            label = "tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                MainTab.CODE -> Box(modifier = Modifier.fillMaxSize()) {
                                    CodeHomeScreen(
                                        assistantName = activeAssistantName,
                                        userName = prefs.userName,
                                        hasGeminiKey = keyStatus.hasGeminiKey,
                                        micMode = prefs.micMode,
                                        messages = messages,
                                        lastSources = lastSources,
                                        agentStatus = agentStatus,
                                        autoExpandComposer = autoExpandComposer,
                                        isSending = isSending,
                                        sphereState = sphereState,
                                        voiceState = voiceState,
                                        activeBrain = activeBrain,
                                        onStartVoice = startVoiceWithPermissions,
                                        onStopVoice = vm::stopVoiceSession,
                                        onToggleMute = vm::toggleMute,
                                        onPttChanged = vm::setPushToTalkPressed,
                                        onClearVoiceError = vm::clearVoiceError,
                                        onStopAgent = vm::stopAgent,
                                        onSendMessage = vm::sendMessage,
                                        onRetryLast = vm::retryLastMessage,
                                        onNewConversation = vm::startNewConversation,
                                        onOpenKeySettings = { settingsRoute = SettingsRoute.ApiKeys },
                                        onOpenAllowedApps = { settingsRoute = SettingsRoute.AllowedApps },
                                        onHistoryClick = { showHistory = true },
                                        onSettingsClick = { settingsRoute = SettingsRoute.Root },
                                        onOpenAssistantMenu = { showAssistantMenu = true },
                                        onNavigateToday = { selectedTab = MainTab.TODAY }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 16.dp, top = 76.dp)
                                    ) {
                                        DropdownMenu(
                                            expanded = showAssistantMenu,
                                            onDismissRequest = { showAssistantMenu = false },
                                            containerColor = colors.surface
                                        ) {
                                            assistants.forEach { assistant ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            MiniNoyau(modifier = Modifier.size(22.dp))
                                                            Spacer(modifier = Modifier.width(10.dp))
                                                            Column {
                                                                Text(
                                                                    text = assistant.name,
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    color = if (assistant.id == prefs.activeAssistantId) colors.accent else colors.textPrimary
                                                                )
                                                                Text(
                                                                    text = assistant.tone,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.textSecondary
                                                                )
                                                            }
                                                        }
                                                    },
                                                    onClick = {
                                                        vm.setActiveAssistant(assistant.id)
                                                        showAssistantMenu = false
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        "Gérer les assistants…",
                                                        color = colors.accent,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                },
                                                onClick = {
                                                    showAssistantMenu = false
                                                    settingsRoute = SettingsRoute.Assistants
                                                }
                                            )
                                        }
                                    }
                                }
                                MainTab.TODAY -> TodayScreen(
                                    preferences = prefs,
                                    tasks = tasks,
                                    briefState = briefState,
                                    onGenerateBrief = { vm.generateMorningBrief(autoSpeak = false) },
                                    onToggleBriefSpeech = vm::toggleBriefSpeech,
                                    onAddTask = vm::addTask,
                                    onMarkDone = vm::markTaskDone,
                                    onMarkDropped = vm::markTaskDropped,
                                    onSaveBriefSchedule = vm::saveMorningBriefSchedule,
                                    onSaveWeatherCity = vm::saveWeatherCity
                                )
                                MainTab.MEMORY -> MemoryScreen(
                                    memories = memories,
                                    onAddMemory = vm::addMemory,
                                    onUpdateMemory = vm::updateMemory,
                                    onDeleteMemory = vm::deleteMemory,
                                    onClearAll = vm::clearMemories,
                                    onExportJson = vm::exportMemoriesJson,
                                    onImportJson = vm::importMemoriesJson
                                )
                                MainTab.FILES -> FilesScreen(
                                    notes = notes,
                                    onCreateNote = vm::createNote,
                                    onUpdateNote = vm::updateNote,
                                    onDeleteNote = vm::deleteNote
                                )
                            }
                        }
                    }
                }

                if (showHistory) {
                    HistorySheet(
                        conversations = conversations,
                        onSelect = { convId ->
                            vm.openConversation(convId)
                            selectedTab = MainTab.CODE
                        },
                        onDelete = vm::deleteConversation,
                        onNewConversation = {
                            vm.startNewConversation()
                            selectedTab = MainTab.CODE
                        },
                        onDismiss = { showHistory = false }
                    )
                }
            }
        }

        // Boîte de confirmation obligatoire avant toute action sensible
        pendingConfirmation?.let { confirmation ->
            ActionConfirmationDialog(
                confirmation = confirmation,
                onConfirm = { vm.resolveConfirmation(true) },
                onCancel = { vm.resolveConfirmation(false) }
            )
        }
    }
}
