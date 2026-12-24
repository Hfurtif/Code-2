package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.security.ApiKeyStore
import com.example.ui.KeyTestState
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSubTopBar
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun ApiKeysScreen(
    keyStatus: ApiKeyStore.KeyStoreStatus,
    keyTestState: KeyTestState,
    onSaveGeminiKey: (String) -> Unit,
    onSaveTavilyKey: (String) -> Unit,
    onSaveFirecrawlKey: (String) -> Unit,
    onTestGeminiKey: (String?) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current

    var geminiDraft by remember { mutableStateOf("") }
    var tavilyDraft by remember { mutableStateOf("") }
    var firecrawlDraft by remember { mutableStateOf("") }
    var showGemini by remember { mutableStateOf(false) }
    var savedNotice by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        CodeSubTopBar(title = "Clé", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Clé API Gemini",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Chiffrée localement avec Android Keystore (AES-256-GCM). Aucune clé n'est intégrée à l'application.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (keyStatus.hasGeminiKey) {
                CodeCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Clé enregistrée", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Gemini · ${keyStatus.maskedGeminiKey}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        }
                        TextButton(
                            onClick = {
                                onSaveGeminiKey("")
                                savedNotice = "Clé Gemini supprimée."
                            },
                            modifier = Modifier.testTag("key_clear_gemini_button")
                        ) {
                            Text("Supprimer", color = StatusError)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = geminiDraft,
                onValueChange = { geminiDraft = it },
                placeholder = { Text(if (keyStatus.hasGeminiKey) "Coller une nouvelle clé pour remplacer" else "Collez votre clé AIza…", color = colors.textSecondary) },
                singleLine = true,
                visualTransformation = if (showGemini) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGemini = !showGemini }) {
                        Icon(
                            imageVector = if (showGemini) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showGemini) "Masquer" else "Afficher",
                            tint = colors.textSecondary
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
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
                    .testTag("key_gemini_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (geminiDraft.isNotBlank()) {
                            onSaveGeminiKey(geminiDraft)
                            savedNotice = "Clé Gemini chiffrée et enregistrée."
                            geminiDraft = ""
                        }
                    },
                    enabled = geminiDraft.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_save_gemini_button")
                ) {
                    Text("Enregistrer")
                }

                OutlinedButton(
                    onClick = { onTestGeminiKey(geminiDraft.ifBlank { null }) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_test_gemini_button")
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

            if (savedNotice != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(savedNotice.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.accent)
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (keyTestState) {
                is KeyTestState.Valid -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Connexion réussie (${keyTestState.modelsCount} modèles accessibles).",
                            color = StatusSuccess,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is KeyTestState.Invalid -> {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(keyTestState.errorMessage, color = StatusError, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {}
            }

            TextButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.testTag("key_get_free_gemini_link")
            ) {
                Text("Obtenir une clé gratuite sur Google AI Studio", color = colors.accent)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Recherche web (facultatif — phase 3)",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Pré-enregistrez vos clés Tavily ou Firecrawl chiffrées pour la recherche web de la phase 3. Sinon, l'actualité, Wikipédia et la météo resteront disponibles sans clé.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            OptionalKeyRow(
                label = "Tavily",
                placeholder = "tvly-…",
                savedMask = keyStatus.maskedTavilyKey,
                value = tavilyDraft,
                onValueChange = { tavilyDraft = it },
                onSave = {
                    onSaveTavilyKey(tavilyDraft)
                    tavilyDraft = ""
                    savedNotice = "Clé Tavily enregistrée."
                },
                onClear = { onSaveTavilyKey("") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            OptionalKeyRow(
                label = "Firecrawl",
                placeholder = "fc-…",
                savedMask = keyStatus.maskedFirecrawlKey,
                value = firecrawlDraft,
                onValueChange = { firecrawlDraft = it },
                onSave = {
                    onSaveFirecrawlKey(firecrawlDraft)
                    firecrawlDraft = ""
                    savedNotice = "Clé Firecrawl enregistrée."
                },
                onClear = { onSaveFirecrawlKey("") }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OptionalKeyRow(
    label: String,
    placeholder: String,
    savedMask: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit
) {
    val colors = CodeTheme.colors
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            if (savedMask.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(savedMask, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(onClick = onClear) {
                        Text("Retirer", color = StatusError, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(placeholder, color = colors.textSecondary) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onSave,
                enabled = value.isNotBlank(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Sauver", color = if (value.isNotBlank()) colors.accent else colors.textSecondary)
            }
        }
    }
}
