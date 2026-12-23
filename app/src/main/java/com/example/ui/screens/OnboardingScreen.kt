package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.MicMode
import com.example.ui.KeyTestState
import com.example.ui.components.CodeCard
import com.example.ui.components.MiniParticleSphere
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun OnboardingScreen(
    initialName: String,
    initialMicMode: MicMode,
    hasSavedKey: Boolean,
    keyTestState: KeyTestState,
    onSaveName: (String) -> Unit,
    onSaveKey: (String) -> Unit,
    onTestKey: (String?) -> Unit,
    onSelectMicMode: (MicMode) -> Unit,
    onFinish: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(initialName) }
    var keyDraft by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var micMode by remember { mutableStateOf(initialMicMode) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Indicateur d'étapes
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp, bottom = 28.dp)
            ) {
                repeat(4) { i ->
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (i == step) 32.dp else 16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (i <= step) colors.accent else colors.border)
                    )
                }
            }

            MiniParticleSphere(modifier = Modifier.size(92.dp))
            Spacer(modifier = Modifier.height(20.dp))

            AnimatedContent(targetState = step, label = "onboarding_step") { current ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (current) {
                        0 -> {
                            Text(
                                text = "Bienvenue dans Code",
                                style = MaterialTheme.typography.displayMedium,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Comment souhaitez-vous que Code vous appelle ? Aucun compte n'est requis : tout reste sur votre téléphone.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(28.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Votre prénom") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedContainerColor = colors.surface,
                                    unfocusedContainerColor = colors.surface,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_name_input")
                            )
                        }

                        1 -> {
                            Text(
                                text = "Votre clé Gemini",
                                style = MaterialTheme.typography.displayMedium,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Votre clé est chiffrée avec Android Keystore et ne quitte jamais ce téléphone sauf pour interroger Google Gemini.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            OutlinedTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it },
                                label = { Text(if (hasSavedKey) "Clé enregistrée (remplacer)" else "Collez votre clé AIza…") },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showKey) "Masquer la clé" else "Afficher la clé",
                                            tint = colors.textSecondary
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedContainerColor = colors.surface,
                                    unfocusedContainerColor = colors.surface,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_key_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                        runCatching { context.startActivity(intent) }
                                    },
                                    modifier = Modifier.testTag("onboarding_get_key_button")
                                ) {
                                    Text("Obtenir une clé gratuite", color = colors.accent)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        Icons.Outlined.OpenInNew,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (keyDraft.isNotBlank()) onSaveKey(keyDraft)
                                        onTestKey(keyDraft.ifBlank { null })
                                    },
                                    modifier = Modifier.testTag("onboarding_test_key_button")
                                ) {
                                    if (keyTestState is KeyTestState.Testing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent
                                        )
                                    } else {
                                        Text("Tester la clé", color = colors.textPrimary)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            when (keyTestState) {
                                is KeyTestState.Valid -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Clé valide (${keyTestState.modelsCount} modèles disponibles).", color = StatusSuccess, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                is KeyTestState.Invalid -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(keyTestState.errorMessage, color = StatusError, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                else -> {}
                            }
                        }

                        2 -> {
                            Text(
                                text = "Votre microphone",
                                style = MaterialTheme.typography.displayMedium,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Choisissez comment vous parlerez à Code dès l'activation du mode vocal en phase 2.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            MicOptionCard(
                                title = MicMode.CONTINUOUS.label,
                                description = "Le micro reste actif pendant une conversation vocale, avec interruption naturelle.",
                                selected = micMode == MicMode.CONTINUOUS,
                                onClick = { micMode = MicMode.CONTINUOUS }
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            MicOptionCard(
                                title = MicMode.PUSH_TO_TALK.label,
                                description = "Le micro ne s'active que lorsque vous appuyez. Idéal en environnement bruyant.",
                                selected = micMode == MicMode.PUSH_TO_TALK,
                                onClick = { micMode = MicMode.PUSH_TO_TALK }
                            )
                        }

                        3 -> {
                            Text(
                                text = "Contrôle du téléphone",
                                style = MaterialTheme.typography.displayMedium,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Facultatif et entièrement sous votre contrôle.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            CodeCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Aucune action cachée", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Appeler, envoyer, supprimer ou modifier un réglage de sécurité demandera toujours votre confirmation à l'écran.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            CodeCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Déploiement progressif", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Les actions directes et l'accessibilité « Contrôle de Code » (désactivée par défaut) seront ajoutées dans les phases suivantes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    when (step) {
                        0 -> {
                            onSaveName(name)
                            step = 1
                        }
                        1 -> {
                            if (keyDraft.isNotBlank()) onSaveKey(keyDraft)
                            step = 2
                        }
                        2 -> {
                            onSelectMicMode(micMode)
                            step = 3
                        }
                        else -> onFinish()
                    }
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_button")
            ) {
                Text(
                    text = if (step == 3) "Commencer" else "Continuer",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (step < 3) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        when (step) {
                            0 -> step = 1
                            1 -> step = 2
                            2 -> step = 3
                        }
                    },
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text("Passer pour l'instant", color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun MicOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = CodeTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (selected) colors.surfaceElevated else colors.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.accent else colors.border),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }
    }
}
