package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.MicMode
import com.example.data.local.db.MessageEntity
import com.example.data.network.WebSource
import com.example.offline.ActiveBrain
import com.example.ui.AgentUiState
import com.example.ui.VoiceUiState
import com.example.ui.components.CodeCard
import com.example.ui.components.MiniNoyau
import com.example.ui.components.NoyauCore
import com.example.ui.components.SphereState
import com.example.ui.components.StatusDot
import com.example.ui.theme.CodeMonoClockStyle
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private data class HomeShortcut(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val QuickShortcuts = listOf(
    HomeShortcut("news", "Mes actus", Icons.Outlined.Newspaper),
    HomeShortcut("today", "Ma journée", Icons.Outlined.CalendarToday),
    HomeShortcut("open_app", "Ouvrir une appli", Icons.Outlined.Apps),
    HomeShortcut("remember", "Retiens ça", Icons.Outlined.BookmarkAdd)
)

@Composable
fun CodeHomeScreen(
    assistantName: String,
    userName: String,
    hasGeminiKey: Boolean,
    micMode: MicMode,
    messages: List<MessageEntity>,
    lastSources: List<WebSource> = emptyList(),
    agentStatus: AgentUiState = AgentUiState(),
    autoExpandComposer: Boolean = false,
    isSending: Boolean,
    sphereState: SphereState,
    voiceState: VoiceUiState,
    activeBrain: ActiveBrain = ActiveBrain.ONLINE,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onPttChanged: (Boolean) -> Unit,
    onClearVoiceError: () -> Unit,
    onStopAgent: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onRetryLast: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenKeySettings: () -> Unit,
    onOpenAllowedApps: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onOpenAssistantMenu: () -> Unit = {},
    onNavigateToday: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var currentTimeText by remember {
        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val cleanName = userName.trim()
    val greeting = if (cleanName.isNotEmpty()) "Salut $cleanName" else "Salut"

    LaunchedEffect(Unit) {
        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        while (true) {
            currentTimeText = LocalTime.now().format(fmt)
            delay(15_000L)
        }
    }

    LaunchedEffect(autoExpandComposer) {
        if (autoExpandComposer) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val effectiveState = when {
        agentStatus.isActive -> SphereState.ACTING
        isSending -> SphereState.THINKING
        else -> sphereState
    }

    val stateLabel = when {
        voiceState.isActive && voiceState.isMuted -> "MUET"
        voiceState.isActive && voiceState.statusLabel.isNotBlank() -> voiceState.statusLabel.uppercase()
        else -> when (effectiveState) {
            SphereState.IDLE -> "PRÊT"
            SphereState.LISTENING -> "ÉCOUTE"
            SphereState.THINKING -> "RÉFLÉCHIT"
            SphereState.SPEAKING -> "PARLE"
            SphereState.ACTING -> "ACTION"
        }
    }

    val toggleVoice: () -> Unit = {
        if (voiceState.isActive) onStopVoice() else onStartVoice()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // En-tête Accueil : heure mono + « Salut {prénom} » à gauche, Historique + Réglages à droite
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = currentTimeText,
                        style = CodeMonoClockStyle,
                        color = colors.accent
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surface,
                        onClick = onOpenAssistantMenu,
                        modifier = Modifier.testTag("topbar_assistant_dropdown")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = assistantName,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Changer d'assistant",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    val effectiveBrain = if (voiceState.isActive) voiceState.activeBrain else activeBrain
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surface,
                        modifier = Modifier.testTag("home_brain_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            StatusDot(
                                color = if (effectiveBrain == ActiveBrain.ONLINE) colors.accent else colors.alertCoral
                            )
                            Text(
                                text = effectiveBrain.labelFr,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effectiveBrain == ActiveBrain.ONLINE) colors.textSecondary else colors.alertCoral,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onHistoryClick,
                    modifier = Modifier.testTag("topbar_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "Historique",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("topbar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Réglages",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Bannière Mode Agent avec bouton STOP très visible en corail
        AnimatedVisibility(visible = agentStatus.isActive, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.surface
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDot(color = colors.alertCoral)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AGENT ${agentStatus.step}/25 · ${agentStatus.statusText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.alertCoral,
                        onClick = onStopAgent,
                        modifier = Modifier.testTag("home_agent_stop_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Stop,
                                contentDescription = null,
                                tint = Color(0xFF07110F),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "STOP",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF07110F)
                            )
                        }
                    }
                }
            }
        }

        // Bannière erreur vocale
        AnimatedVisibility(visible = voiceState.errorMessage != null, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.alertCoral.copy(alpha = 0.16f),
                onClick = onClearVoiceError
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colors.alertCoral, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = voiceState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (messages.isEmpty()) {
            // Accueil : Noyau centré (~55% de la largeur) + rangée défilante de 4 raccourcis
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                contentAlignment = Alignment.Center
            ) {
                val noyauSize = (maxWidth * 0.55f).coerceIn(156.dp, 244.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NoyauCore(
                        state = effectiveState,
                        audioLevel = voiceState.audioLevel,
                        actionLabel = agentStatus.statusText,
                        contentDescription = if (voiceState.isActive) {
                            "Toucher pour arrêter la conversation avec $assistantName"
                        } else {
                            "Toucher pour parler à $assistantName"
                        },
                        onClick = toggleVoice,
                        modifier = Modifier
                            .size(noyauSize)
                            .testTag("home_particle_sphere")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (voiceState.isActive) {
                            "$stateLabel · TOUCHEZ LE NOYAU POUR ARRÊTER"
                        } else {
                            "$stateLabel · TOUCHEZ POUR PARLER"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            voiceState.isActive && voiceState.isMuted -> colors.alertCoral
                            effectiveState == SphereState.ACTING -> colors.alertCoral
                            voiceState.isActive -> colors.accent
                            else -> colors.textSecondary
                        }
                    )

                    AnimatedVisibility(visible = voiceState.isActive, enter = fadeIn(), exit = fadeOut()) {
                        InlineVoiceControlsAndTranscript(
                            assistantName = assistantName,
                            micMode = micMode,
                            voiceState = voiceState,
                            onToggleMute = onToggleMute,
                            onPttChanged = onPttChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        )
                    }

                    if (!hasGeminiKey) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
                            onClick = onOpenKeySettings,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .testTag("home_missing_key_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Ajoutez votre clé Gemini pour commencer",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }

                    if (!voiceState.isActive) {
                        Spacer(modifier = Modifier.height(24.dp))

                        // Rangée défilante de 4 raccourcis
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickShortcuts.forEach { shortcut ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.surface,
                                    onClick = {
                                        when (shortcut.id) {
                                            "news" -> onSendMessage("Donne-moi les actualités du jour")
                                            "today" -> onNavigateToday()
                                            "open_app" -> {
                                                draft = "Ouvre "
                                                runCatching { focusRequester.requestFocus() }
                                            }
                                            "remember" -> {
                                                draft = "Retiens que "
                                                runCatching { focusRequester.requestFocus() }
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("home_shortcut_${shortcut.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = shortcut.icon,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = shortcut.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        } else {
            // Fil de discussion avec mini Noyau + Nouveau
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = toggleVoice)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    MiniNoyau(modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (effectiveState == SphereState.ACTING || voiceState.isMuted) colors.alertCoral else colors.accent
                    )
                }
                TextButton(
                    onClick = onNewConversation,
                    modifier = Modifier.testTag("new_conversation_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nouveau", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }

            AnimatedVisibility(visible = voiceState.isActive, enter = fadeIn(), exit = fadeOut()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NoyauCore(
                        state = effectiveState,
                        audioLevel = voiceState.audioLevel,
                        actionLabel = agentStatus.statusText,
                        contentDescription = "Toucher pour arrêter la conversation avec $assistantName",
                        onClick = onStopVoice,
                        modifier = Modifier
                            .size(128.dp)
                            .testTag("home_particle_sphere")
                    )
                    InlineVoiceControlsAndTranscript(
                        assistantName = assistantName,
                        micMode = micMode,
                        voiceState = voiceState,
                        onToggleMute = onToggleMute,
                        onPttChanged = onPttChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    if (message.role == "action") {
                        ActionResultCard(
                            message = message,
                            onOpenAllowedApps = onOpenAllowedApps
                        )
                    } else {
                        MessageBubble(
                            message = message,
                            assistantName = assistantName,
                            onRetry = onRetryLast
                        )
                    }
                }
                if (lastSources.isNotEmpty()) {
                    item(key = "web_sources_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lastSources.forEach { source ->
                                val safe = source.url.startsWith("https://") || source.url.startsWith("http://")
                                if (safe) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surface,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = source.title.take(30),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (isSending) {
                    item(key = "thinking_indicator") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusDot(color = if (effectiveState == SphereState.ACTING) colors.alertCoral else colors.accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (effectiveState == SphereState.ACTING) "$assistantName agit…" else "$assistantName réfléchit…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Barre de saisie TOUJOURS visible avec grand bouton micro rond à droite
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text(
                        text = "Écrire à $assistantName…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draft.isNotBlank() && !isSending) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = colors.accent
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .testTag("home_message_input")
            )

            if (draft.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = if (!isSending) colors.accent else colors.surfaceElevated,
                    onClick = {
                        if (!isSending) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    enabled = !isSending,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("home_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Envoyer",
                            tint = if (!isSending) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = if (voiceState.isActive) colors.alertCoral else colors.accent,
                    onClick = toggleVoice,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("home_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (voiceState.isActive) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = if (voiceState.isActive) {
                                "Arrêter la conversation avec $assistantName"
                            } else {
                                "Parler à $assistantName"
                            },
                            tint = if (voiceState.isActive) Color(0xFF07110F) else colors.onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineVoiceControlsAndTranscript(
    assistantName: String,
    micMode: MicMode,
    voiceState: VoiceUiState,
    onToggleMute: () -> Unit,
    onPttChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (voiceState.isMuted) colors.alertCoral.copy(alpha = 0.18f) else colors.surface,
                onClick = onToggleMute,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_mute_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (voiceState.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = if (voiceState.isMuted) colors.alertCoral else colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (voiceState.isMuted) "Réactiver le micro" else "Couper le micro",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (voiceState.isMuted) colors.alertCoral else colors.textPrimary
                    )
                }
            }
        }

        if (micMode == MicMode.PUSH_TO_TALK) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (voiceState.isPttPressed) colors.accent else colors.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .height(48.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                onPttChanged(true)
                                tryAwaitRelease()
                                onPttChanged(false)
                            }
                        )
                    }
                    .testTag("voice_ptt_button")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = if (voiceState.isPttPressed) colors.onAccent else colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (voiceState.isPttPressed) "Parlez… relâchez" else "Maintenir pour parler",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (voiceState.isPttPressed) colors.onAccent else colors.textPrimary
                    )
                }
            }
        }

        if (voiceState.userTranscript.isNotBlank()) {
            Text(
                text = "« ${voiceState.userTranscript} »",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (voiceState.assistantTranscript.isNotBlank()) {
            CodeCard {
                Text(
                    text = assistantName.uppercase(),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = voiceState.assistantTranscript,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun ActionResultCard(
    message: MessageEntity,
    onOpenAllowedApps: () -> Unit = {}
) {
    val colors = CodeTheme.colors
    val lines = message.text.split("\n", limit = 2)
    val summary = lines.firstOrNull().orEmpty()
    val detail = lines.getOrNull(1).orEmpty()
    val status = message.actionStatus ?: "ok"
    val showAllowedAppsShortcut = status != "ok" && message.text.contains("Applications autorisées", ignoreCase = true)
    val (icon, tint, label) = when (status) {
        "ok" -> Triple(Icons.Outlined.CheckCircle, colors.success, "Réussi")
        "cancelled" -> Triple(Icons.Outlined.Cancel, colors.textSecondary, "Annulé")
        else -> Triple(Icons.Outlined.ErrorOutline, colors.alertCoral, "Échoué")
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(14.dp),
            color = colors.surface
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    if (detail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (showAllowedAppsShortcut) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = onOpenAllowedApps,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("action_open_allowed_apps_button")
                        ) {
                            Text(
                                text = "Ouvrir Applications autorisées",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: MessageEntity,
    assistantName: String,
    onRetry: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    val isUser = message.role == "user"
    val isError = message.role == "error"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(14.dp),
            color = when {
                isUser -> colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.14f)
                isError -> colors.alertCoral.copy(alpha = 0.14f)
                else -> colors.surface
            }
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (!isUser && !isError) {
                    Text(
                        text = assistantName.uppercase(),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (isError) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = colors.alertCoral,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = onRetry, modifier = Modifier.align(Alignment.End)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Réessayer", color = colors.accent)
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                    if (!isUser) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = message.modelUsed.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Code", message.text))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copier la réponse",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
