package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLanguage
import com.example.data.local.MicMode
import com.example.data.local.UserPreferences
import com.example.data.local.db.ActionLogEntity
import com.example.data.local.db.AssistantEntity
import com.example.data.security.ApiKeyStore
import com.example.offline.ActiveBrain
import com.example.offline.BrainMode
import com.example.offline.OfflineDownloadState
import com.example.ui.KeyTestState
import com.example.ui.SettingsRoute
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSectionGroup
import com.example.ui.components.CodeSettingsRow
import com.example.ui.components.CodeSubTopBar
import com.example.ui.components.MiniNoyau
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.ThemeMode

@Composable
fun SettingsFlowScreen(
    route: SettingsRoute,
    preferences: UserPreferences,
    assistants: List<AssistantEntity>,
    actionLogs: List<ActionLogEntity> = emptyList(),
    keyStatus: ApiKeyStore.KeyStoreStatus,
    keyTestState: KeyTestState,
    onNavigate: (SettingsRoute) -> Unit,
    onClose: () -> Unit,
    onSaveName: (String) -> Unit,
    onSelectAssistant: (String) -> Unit,
    onCreateAssistant: (name: String, tone: String, personality: String, voice: String, language: String) -> Unit,
    onDeleteAssistant: (String) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectPreset: (String) -> Unit,
    onHueChange: (Float) -> Unit,
    onLightnessChange: (Float) -> Unit,
    onResetAppearance: () -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSounds: (Boolean) -> Unit,
    onTestSpeaker: (Boolean) -> Unit,
    onSelectMicMode: (MicMode) -> Unit,
    onToggleAntiEcho: (Boolean) -> Unit = {},
    onSelectSilenceTimeout: (Int) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleAllowedApp: (String, Boolean) -> Unit = { _, _ -> },
    onClearActionLogs: () -> Unit = {},
    onWipeAllData: () -> Unit = {},
    activeBrain: ActiveBrain = ActiveBrain.ONLINE,
    offlineDownloadState: OfflineDownloadState = OfflineDownloadState(),
    onRefreshOfflineState: () -> Unit = {},
    onSelectBrainMode: (BrainMode) -> Unit = {},
    onToggleOfflineMobileData: (Boolean) -> Unit = {},
    onStartOrResumeOfflineDownload: () -> Unit = {},
    onPauseOfflineDownload: () -> Unit = {},
    onDeleteOfflineModel: () -> Unit = {},
    onSaveGeminiKey: (String) -> Unit,
    onSaveTavilyKey: (String) -> Unit,
    onSaveFirecrawlKey: (String) -> Unit,
    onTestGeminiKey: (String?) -> Unit,
    onSaveModels: (String, String, String) -> Unit,
    onRelaunchOnboarding: () -> Unit
) {
    BackHandler {
        if (route == SettingsRoute.Root) onClose() else onNavigate(SettingsRoute.Root)
    }

    when (route) {
        SettingsRoute.Root -> SettingsRootScreen(
            preferences = preferences,
            activeAssistant = assistants.firstOrNull { it.id == preferences.activeAssistantId } ?: assistants.firstOrNull(),
            keyStatus = keyStatus,
            activeBrain = activeBrain,
            onNavigate = onNavigate,
            onSaveName = onSaveName,
            onRelaunchOnboarding = onRelaunchOnboarding,
            onBack = onClose
        )
        SettingsRoute.Assistants -> AssistantsScreen(
            assistants = assistants,
            activeId = preferences.activeAssistantId,
            onSelect = onSelectAssistant,
            onCreate = onCreateAssistant,
            onDelete = onDeleteAssistant,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.Appearance -> AppearanceScreen(
            preferences = preferences,
            onSelectTheme = onSelectTheme,
            onSelectPreset = onSelectPreset,
            onHueChange = onHueChange,
            onLightnessChange = onLightnessChange,
            onReset = onResetAppearance,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.Sound -> SoundScreen(
            hapticsEnabled = preferences.hapticsEnabled,
            soundsEnabled = preferences.soundEffectsEnabled,
            onToggleHaptics = onToggleHaptics,
            onToggleSounds = onToggleSounds,
            onTestSpeaker = onTestSpeaker,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.Microphone -> MicrophoneScreen(
            micMode = preferences.micMode,
            antiEchoMode = preferences.antiEchoMode,
            silenceTimeoutMinutes = preferences.voiceSilenceTimeoutMinutes,
            onSelect = onSelectMicMode,
            onToggleAntiEcho = onToggleAntiEcho,
            onSelectSilenceTimeout = onSelectSilenceTimeout,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.Language -> LanguageScreen(
            selected = preferences.appLanguage,
            onSelect = onSelectLanguage,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.PhoneControl -> PhoneControlScreen(
            actionLogs = actionLogs,
            onClearLogs = onClearActionLogs,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.AllowedApps -> AllowedAppsScreen(
            allowedPackages = preferences.allowedAppPackages,
            onToggleApp = onToggleAllowedApp,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.OfflineMode -> OfflineModeScreen(
            brainMode = preferences.brainMode,
            activeBrain = activeBrain,
            allowMobileData = preferences.offlineAllowMobileData,
            downloadState = offlineDownloadState,
            onRefresh = onRefreshOfflineState,
            onSelectBrainMode = onSelectBrainMode,
            onToggleMobileData = onToggleOfflineMobileData,
            onStartOrResume = onStartOrResumeOfflineDownload,
            onPause = onPauseOfflineDownload,
            onDeleteModel = onDeleteOfflineModel,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.ApiKeys -> ApiKeysScreen(
            keyStatus = keyStatus,
            keyTestState = keyTestState,
            onSaveGeminiKey = onSaveGeminiKey,
            onSaveTavilyKey = onSaveTavilyKey,
            onSaveFirecrawlKey = onSaveFirecrawlKey,
            onTestGeminiKey = onTestGeminiKey,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.AdvancedModels -> AdvancedModelsScreen(
            preferences = preferences,
            onSave = onSaveModels,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
        SettingsRoute.Privacy -> PrivacyScreen(
            onWipeAllData = onWipeAllData,
            onBack = { onNavigate(SettingsRoute.Root) }
        )
    }
}

@Composable
private fun CollapsibleSettingsSection(
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = CodeTheme.colors
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        shadowElevation = if (colors.isDark) 0.dp else 1.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Replier $title" else "Déplier $title",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = colors.border.copy(alpha = 0.5f)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsRootScreen(
    preferences: UserPreferences,
    activeAssistant: AssistantEntity?,
    keyStatus: ApiKeyStore.KeyStoreStatus,
    activeBrain: ActiveBrain,
    onNavigate: (SettingsRoute) -> Unit,
    onSaveName: (String) -> Unit,
    onRelaunchOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var showNameDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Réglages", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CollapsibleSettingsSection(title = "Votre Code", initiallyExpanded = true) {
                CodeSettingsRow(
                    icon = Icons.Outlined.Person,
                    label = "Vous",
                    value = preferences.userName.ifBlank { "Non défini" },
                    onClick = { showNameDialog = true },
                    testTag = "settings_row_user"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "Assistants",
                    value = activeAssistant?.let { "${it.name} · ${it.tone}" } ?: "Code",
                    showDivider = false,
                    onClick = { onNavigate(SettingsRoute.Assistants) },
                    testTag = "settings_row_assistants"
                )
            }

            CollapsibleSettingsSection(title = "Application", initiallyExpanded = true) {
                CodeSettingsRow(
                    icon = Icons.Outlined.Palette,
                    label = "Apparence",
                    value = when (preferences.themeMode) {
                        ThemeMode.NUIT -> "Sombre"
                        ThemeMode.LIN -> "Clair"
                        ThemeMode.AUTO -> "Auto"
                    },
                    onClick = { onNavigate(SettingsRoute.Appearance) },
                    testTag = "settings_row_appearance"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.VolumeUp,
                    label = "Son et vibrations",
                    onClick = { onNavigate(SettingsRoute.Sound) },
                    testTag = "settings_row_sound"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.Mic,
                    label = "Microphone",
                    value = preferences.micMode.label,
                    onClick = { onNavigate(SettingsRoute.Microphone) },
                    testTag = "settings_row_mic"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.Language,
                    label = "Langue",
                    value = preferences.appLanguage.label,
                    showDivider = false,
                    onClick = { onNavigate(SettingsRoute.Language) },
                    testTag = "settings_row_language"
                )
            }

            CollapsibleSettingsSection(title = "Système", initiallyExpanded = false) {
                CodeSettingsRow(
                    icon = Icons.Outlined.AccessibilityNew,
                    label = "Contrôle du téléphone",
                    onClick = { onNavigate(SettingsRoute.PhoneControl) },
                    testTag = "settings_row_phone_control"
                )
                val allowedCount = preferences.allowedAppPackages.size
                CodeSettingsRow(
                    icon = Icons.Outlined.Apps,
                    label = "Applications autorisées",
                    value = if (allowedCount == 0) "Aucune" else "$allowedCount autorisée${if (allowedCount > 1) "s" else ""}",
                    onClick = { onNavigate(SettingsRoute.AllowedApps) },
                    testTag = "settings_row_allowed_apps"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.PhonelinkSetup,
                    label = "Définir comme assistant",
                    showDivider = false,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                        }
                    },
                    testTag = "settings_row_default_assistant"
                )
            }

            CollapsibleSettingsSection(title = "Avancé", initiallyExpanded = false) {
                CodeSettingsRow(
                    icon = Icons.Outlined.Key,
                    label = "Clé",
                    value = if (keyStatus.hasGeminiKey) keyStatus.maskedGeminiKey else "Non configurée",
                    onClick = { onNavigate(SettingsRoute.ApiKeys) },
                    testTag = "settings_row_key"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.CloudOff,
                    label = "Mode hors ligne",
                    value = "${preferences.brainMode.label} · ${activeBrain.labelFr}",
                    onClick = { onNavigate(SettingsRoute.OfflineMode) },
                    testTag = "settings_row_offline_mode"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.Tune,
                    label = "Modèles Gemini",
                    value = preferences.textModel,
                    showDivider = false,
                    onClick = { onNavigate(SettingsRoute.AdvancedModels) },
                    testTag = "settings_row_models"
                )
            }

            CollapsibleSettingsSection(title = "À propos", initiallyExpanded = false) {
                CodeSettingsRow(
                    icon = Icons.Outlined.Lock,
                    label = "Confidentialité",
                    onClick = { onNavigate(SettingsRoute.Privacy) },
                    testTag = "settings_row_privacy"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.Replay,
                    label = "Relancer l'intro",
                    value = "4 étapes",
                    showDivider = false,
                    onClick = onRelaunchOnboarding,
                    testTag = "settings_row_relaunch_intro"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showNameDialog) {
        var draft by remember { mutableStateOf(preferences.userName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(14.dp),
            title = { Text("Votre prénom", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    placeholder = { Text("Comment vous appeler ?", color = colors.textSecondary) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveName(draft)
                        showNameDialog = false
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun AssistantsScreen(
    assistants: List<AssistantEntity>,
    activeId: String,
    onSelect: (String) -> Unit,
    onCreate: (String, String, String, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    var showCreate by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Assistants", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Passez d'un assistant à l'autre ou créez-en un pour un besoin récurrent.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            assistants.forEach { assistant ->
                val isActive = assistant.id == activeId
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isActive) colors.surfaceElevated else colors.surface,
                    onClick = { onSelect(assistant.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniNoyau(modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(assistant.name, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${if (assistant.isPrimary) "principal · " else ""}${assistant.tone} · ${assistant.voiceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.accent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "ACTIF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        } else if (!assistant.isPrimary) {
                            IconButton(onClick = { onDelete(assistant.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer", tint = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showCreate = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("assistants_add_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Nouvel assistant", color = colors.textPrimary)
            }

            Text(
                text = "Ils partagent tous la même mémoire locale. Ce qui change, c'est leur comportement et leur voix.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var tone by remember { mutableStateOf("Direct") }
        var personality by remember { mutableStateOf("") }
        var voice by remember { mutableStateOf("Puck") }
        var language by remember { mutableStateOf("Français") }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(14.dp),
            title = { Text("Nouvel assistant", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tone,
                        onValueChange = { tone = it },
                        label = { Text("Ton (ex: Direct, Pédagogue)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = personality,
                        onValueChange = { personality = it },
                        label = { Text("Personnalité / instructions") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Français", "English").forEach { lang ->
                            OutlinedButton(
                                onClick = { language = lang },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (language == lang) colors.accent else colors.border)
                            ) {
                                Text(lang, color = if (language == lang) colors.accent else colors.textSecondary)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Puck", "Aoede", "Charon").forEach { v ->
                            OutlinedButton(
                                onClick = { voice = v },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (voice == v) colors.accent else colors.border)
                            ) {
                                Text(v, color = if (voice == v) colors.accent else colors.textSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreate(name, tone, personality, voice, language)
                        showCreate = false
                    },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Créer") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun SoundScreen(
    hapticsEnabled: Boolean,
    soundsEnabled: Boolean,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSounds: (Boolean) -> Unit,
    onTestSpeaker: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Son et vibrations", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CodeSectionGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vibrations", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Une petite vibration quand vous envoyez un message ou démarrez une conversation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Effets sonores", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "De brefs signaux à l'arrivée d'une réponse. Restent coupés en mode silencieux.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = soundsEnabled,
                        onCheckedChange = onToggleSounds,
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                    )
                }
            }

            CodeSectionGroup(title = "Tester le son") {
                CodeSettingsRow(
                    icon = Icons.Outlined.VolumeUp,
                    label = "Haut-parleur vocal",
                    value = "Tester",
                    onClick = { onTestSpeaker(true) },
                    testTag = "sound_test_voice"
                )
                CodeSettingsRow(
                    icon = Icons.Outlined.VolumeUp,
                    label = "Lecteur système",
                    value = "Tester",
                    showDivider = false,
                    onClick = { onTestSpeaker(false) },
                    testTag = "sound_test_system"
                )
            }
        }
    }
}

@Composable
private fun MicrophoneScreen(
    micMode: MicMode,
    antiEchoMode: Boolean,
    silenceTimeoutMinutes: Int,
    onSelect: (MicMode) -> Unit,
    onToggleAntiEcho: (Boolean) -> Unit,
    onSelectSilenceTimeout: (Int) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Votre microphone", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MicMode.entries.forEach { mode ->
                    val selected = mode == micMode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.accent else colors.surface,
                        onClick = { onSelect(mode) },
                        modifier = Modifier.testTag("mic_mode_${mode.id}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.onAccent else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
            Text(
                text = "En mode appui pour parler, le micro ne s'active que lorsque vous maintenez le bouton. Plus lent, mais le bruit et l'écho ne peuvent pas l'interrompre. En mode écoute permanente, vous pouvez interrompre Code naturellement pendant qu'il parle.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            CodeSectionGroup(title = "Sortie audio et écho") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Mode anti-écho",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Force le haut-parleur principal (hors casque/Bluetooth) si Code s'interrompt encore en entendant sa propre voix sur cet appareil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = antiEchoMode,
                        onCheckedChange = onToggleAntiEcho,
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("mic_anti_echo_switch")
                    )
                }
            }

            CodeSectionGroup(title = "Arrêt automatique après silence") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Coupe la session vocale en arrière-plan après un délai sans parole ni action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.voice.VoiceSessionPolicy.SILENCE_TIMEOUT_OPTIONS_MINUTES.forEach { minutes ->
                            val selected = minutes == silenceTimeoutMinutes
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.accent else colors.surfaceElevated,
                                onClick = { onSelectSilenceTimeout(minutes) },
                                modifier = Modifier.testTag("mic_silence_timeout_$minutes")
                            ) {
                                Text(
                                    text = com.example.voice.VoiceSessionPolicy.silenceTimeoutLabel(minutes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.onAccent else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageScreen(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Langue", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "La langue principale de l'interface. La langue de réponse de chaque assistant se règle dans Assistants.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            AppLanguage.entries.forEach { lang ->
                val isSelected = lang == selected
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) colors.surfaceElevated else colors.surface,
                    onClick = { onSelect(lang) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) colors.accent else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedModelsScreen(
    preferences: UserPreferences,
    onSave: (String, String, String) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    var textModel by remember(preferences.textModel) { mutableStateOf(preferences.textModel) }
    var fallbackModel by remember(preferences.fallbackModel) { mutableStateOf(preferences.fallbackModel) }
    var liveModel by remember(preferences.liveModel) { mutableStateOf(preferences.liveModel) }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Modèles Gemini", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Modifiez les noms de modèles si Google met à jour son catalogue. En cas d'indisponibilité ou de quota dépassé, Code bascule automatiquement sur le modèle de repli.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            OutlinedTextField(
                value = textModel,
                onValueChange = { textModel = it; saved = false },
                label = { Text("Modèle texte principal") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = fallbackModel,
                onValueChange = { fallbackModel = it; saved = false },
                label = { Text("Modèle texte de repli") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = liveModel,
                onValueChange = { liveModel = it; saved = false },
                label = { Text("Modèle vocal Gemini Live") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSave(textModel, fallbackModel, liveModel)
                        saved = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Enregistrer") }

                OutlinedButton(
                    onClick = {
                        textModel = UserPreferences.DEFAULT_TEXT_MODEL
                        fallbackModel = UserPreferences.DEFAULT_FALLBACK_MODEL
                        liveModel = UserPreferences.DEFAULT_LIVE_MODEL
                        onSave(textModel, fallbackModel, liveModel)
                        saved = true
                    },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Défaut", color = colors.textPrimary) }
            }
            if (saved) {
                Text("Modèles enregistrés.", color = colors.accent, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PrivacyScreen(
    onWipeAllData: () -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    var showConfirmWipe by remember { mutableStateOf(false) }
    var wipedNotice by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Confidentialité", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CodeCard {
                Text("Ce qui reste sur votre téléphone", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "• Votre clé API Gemini (chiffrée dans Android Keystore, sauvegarde cloud désactivée).\n• Vos conversations, assistants et préférences (stockés localement dans Room et DataStore).\n• Le journal des actions ne conserve ni contenu d'écran, ni texte de message, ni numéro complet, et purge automatiquement les entrées de plus de 30 jours.\n• Aucun serveur intermédiaire, aucun compte obligatoire.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
            CodeCard {
                Text("Ce qui est envoyé à Google", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "• Uniquement les messages texte que vous envoyez à Gemini et le flux audio du microphone pendant une session vocale active (signalée par une notification visible).\n• Aucune donnée n'est envoyée en arrière-plan sans votre action. Appeler, envoyer un SMS/WhatsApp ou ouvrir les réglages de sécurité demande toujours votre confirmation à l'écran.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
            CodeCard {
                Text("Suppression complète", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Supprime définitivement vos clés API, souvenirs, fichiers, tâches, conversations et le journal des actions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { showConfirmWipe = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alertCoral,
                        contentColor = colors.background
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("privacy_wipe_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Effacer toutes mes données")
                }
                if (wipedNotice) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Toutes vos données locales ont été effacées.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent
                    )
                }
            }
        }
    }

    if (showConfirmWipe) {
        AlertDialog(
            onDismissRequest = { showConfirmWipe = false },
            containerColor = colors.surface,
            title = {
                Text(
                    "Effacer toutes mes données ?",
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    "Cette action est irréversible. Elle supprime vos clés API, souvenirs, fichiers/notes, tâches, historique de conversations et le journal des actions.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmWipe = false
                        wipedNotice = true
                        onWipeAllData()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alertCoral,
                        contentColor = colors.background
                    ),
                    modifier = Modifier.testTag("privacy_wipe_all_confirm")
                ) {
                    Text("Tout effacer")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmWipe = false },
                    modifier = Modifier.testTag("privacy_wipe_all_cancel")
                ) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        )
    }
}
