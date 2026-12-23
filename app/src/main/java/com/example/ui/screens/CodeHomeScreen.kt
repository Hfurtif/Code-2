package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.MicMode
import com.example.data.local.db.MessageEntity
import com.example.data.network.WebSource
import com.example.ui.AgentUiState
import com.example.ui.VoiceUiState
import com.example.ui.components.CodeCard
import com.example.ui.components.MiniParticleSphere
import com.example.ui.components.ParticleSphere
import com.example.ui.components.SphereState
import com.example.ui.components.StatusDot
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.delay
import java.time.LocalTime

private val HomeSuggestions = listOf(
    "Dites : ouvre WhatsApp",
    "Demandez le niveau de batterie",
    "Allumez la lampe torche",
    "Mettez un minuteur de 5 minutes"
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
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var composerExpanded by remember(autoExpandComposer) { mutableStateOf(autoExpandComposer) }
    var draft by remember { mutableStateOf("") }
    var suggestionIdx by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val greeting = remember(userName) {
        val hour = LocalTime.now().hour
        val base = when {
            hour < 12 -> "Bonjour"
            hour < 18 -> "Bon après-midi"
            else -> "Bonsoir"
        }
        val cleanName = userName.trim()
        if (cleanName.isNotEmpty()) "$base, $cleanName." else "$base."
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5500L)
            suggestionIdx = (suggestionIdx + 1) % HomeSuggestions.size
        }
    }

    LaunchedEffect(composerExpanded) {
        if (composerExpanded) {
            delay(60L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    if (voiceState.isActive) {
        LiveVoiceSessionView(
            assistantName = assistantName,
            micMode = micMode,
            sphereState = sphereState,
            voiceState = voiceState,
            onToggleMute = onToggleMute,
            onPttChanged = onPttChanged,
            onStopVoice = onStopVoice,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(visible = agentStatus.isActive, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDot(color = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Agent (${agentStatus.step}/25) · ${agentStatus.statusText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onStopAgent, modifier = Modifier.testTag("home_agent_stop_button")) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("STOP", color = StatusError)
                    }
                }
            }
        }

        AnimatedVisibility(visible = voiceState.errorMessage != null, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                color = StatusError.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                onClick = onClearVoiceError
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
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
            // Accueil serein : toucher la sphère lance la conversation vocale Gemini Live
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ParticleSphere(
                        state = if (isSending) SphereState.THINKING else sphereState,
                        audioLevel = voiceState.audioLevel,
                        contentDescription = "Toucher pour parler à $assistantName",
                        onClick = onStartVoice,
                        modifier = Modifier
                            .size(if (composerExpanded) 190.dp else 248.dp)
                            .testTag("home_particle_sphere")
                    )

                    Spacer(modifier = Modifier.height(if (composerExpanded) 18.dp else 30.dp))

                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = HomeSuggestions[suggestionIdx],
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) {
                                draft = HomeSuggestions[suggestionIdx].removePrefix("Dites : ")
                                composerExpanded = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )

                    Text(
                        text = "Touchez la sphère pour parler",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    if (!hasGeminiKey) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            onClick = onOpenKeySettings,
                            modifier = Modifier.testTag("home_missing_key_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                }
            }
        } else {
            // Fil de discussion éditorial avec cartes d'action réelles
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
                        .clickable(role = Role.Button, onClick = onStartVoice)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    MiniParticleSphere(modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            sphereState == SphereState.ACTING -> "Agit…"
                            isSending -> "Réfléchit…"
                            else -> assistantName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSending || sphereState == SphereState.ACTING) colors.accent else colors.textSecondary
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
                    Text("Nouveau", color = colors.textSecondary)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    if (message.role == "action") {
                        ActionResultCard(message = message)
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
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.surface,
                                        border = BorderStroke(1.dp, colors.border),
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = source.title.take(32),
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
                            shape = RoundedCornerShape(20.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (sphereState == SphereState.ACTING) "$assistantName agit…" else "$assistantName réfléchit…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Zone de saisie en bas : bouton « Écrire » -> champ « Message à Code… » + micro
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!composerExpanded && messages.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    onClick = { composerExpanded = true },
                    modifier = Modifier.testTag("home_write_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Keyboard,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Écrire",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = "Message à $assistantName…",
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
                        shape = RoundedCornerShape(24.dp),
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
                                .size(48.dp)
                                .testTag("home_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Envoyer",
                                    tint = if (!isSending) colors.onAccent else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            onClick = onStartVoice,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_mic_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "Parler à $assistantName",
                                    tint = colors.accent,
                                    modifier = Modifier.size(21.dp)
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
private fun LiveVoiceSessionView(
    assistantName: String,
    micMode: MicMode,
    sphereState: SphereState,
    voiceState: VoiceUiState,
    onToggleMute: () -> Unit,
    onPttChanged: (Boolean) -> Unit,
    onStopVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Pastille d'état en direct
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(
                    color = when {
                        voiceState.isMuted -> StatusError
                        sphereState == SphereState.SPEAKING -> StatusSuccess
                        else -> colors.accent
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = voiceState.statusLabel.ifBlank { "Écoute" },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
            }
        }

        // Sphère active + transcriptions en direct
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ParticleSphere(
                state = sphereState,
                audioLevel = voiceState.audioLevel,
                contentDescription = "Session vocale active avec $assistantName",
                onClick = if (micMode == MicMode.CONTINUOUS) onToggleMute else null,
                modifier = Modifier
                    .size(236.dp)
                    .testTag("voice_live_sphere")
            )

            Spacer(modifier = Modifier.height(22.dp))

            if (voiceState.userTranscript.isNotBlank()) {
                Text(
                    text = "« ${voiceState.userTranscript} »",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (voiceState.assistantTranscript.isNotBlank()) {
                CodeCard {
                    Text(
                        text = assistantName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = voiceState.assistantTranscript,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                }
            }
        }

        // Contrôles vocaux : Appui pour parler (si sélectionné) + Couper micro + Terminer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (micMode == MicMode.PUSH_TO_TALK) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (voiceState.isPttPressed) colors.accent else colors.surface,
                    border = BorderStroke(1.5.dp, colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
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
                            tint = if (voiceState.isPttPressed) colors.onAccent else colors.accent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (voiceState.isPttPressed) "Parlez… relâchez pour envoyer" else "Maintenir pour parler",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (voiceState.isPttPressed) colors.onAccent else colors.textPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (voiceState.isMuted) colors.surfaceElevated else colors.surface,
                    border = BorderStroke(1.dp, if (voiceState.isMuted) StatusError else colors.border),
                    onClick = onToggleMute,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("voice_mute_button")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (voiceState.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = if (voiceState.isMuted) StatusError else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (voiceState.isMuted) "Réactiver" else "Couper le micro",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = StatusError,
                    onClick = onStopVoice,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("voice_end_button")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CallEnd,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Terminer",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionResultCard(message: MessageEntity) {
    val colors = CodeTheme.colors
    val lines = message.text.split("\n", limit = 2)
    val summary = lines.firstOrNull().orEmpty()
    val detail = lines.getOrNull(1).orEmpty()
    val status = message.actionStatus ?: "ok"
    val (icon, tint, label) = when (status) {
        "ok" -> Triple(Icons.Outlined.CheckCircle, StatusSuccess, "Réussi")
        "cancelled" -> Triple(Icons.Outlined.Cancel, colors.textSecondary, "Annulé")
        else -> Triple(Icons.Outlined.ErrorOutline, StatusError, "Échoué")
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, tint.copy(alpha = 0.4f))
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
            shape = RoundedCornerShape(22.dp),
            color = when {
                isUser -> colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                isError -> StatusError.copy(alpha = 0.12f)
                else -> colors.surface
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> colors.accent.copy(alpha = 0.4f)
                    isError -> StatusError.copy(alpha = 0.45f)
                    else -> colors.border
                }
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (!isUser && !isError) {
                    Text(
                        text = assistantName,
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
                            tint = StatusError,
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
