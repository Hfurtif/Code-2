package com.example.ui.screens

import android.os.Build
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.offline.ActiveBrain
import com.example.offline.BrainMode
import com.example.offline.OfflineDownloadState
import com.example.offline.OfflineModelConfig
import com.example.offline.OfflineModelStatus
import com.example.offline.OfflineVoiceController
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSubTopBar
import com.example.ui.theme.CodeTheme

@Composable
fun OfflineModeScreen(
    brainMode: BrainMode,
    activeBrain: ActiveBrain,
    allowMobileData: Boolean,
    downloadState: OfflineDownloadState,
    onRefresh: () -> Unit,
    onSelectBrainMode: (BrainMode) -> Unit,
    onToggleMobileData: (Boolean) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onDeleteModel: () -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMobileConsent by remember { mutableStateOf(false) }
    var offlineTtsOk by remember { mutableStateOf<Boolean?>(null) }

    val sttAvailable = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val hasFr = runCatching {
                    engine?.voices?.any {
                        it.locale.language.equals("fr", ignoreCase = true) && !it.isNetworkConnectionRequired
                    } == true
                }.getOrDefault(false)
                offlineTtsOk = hasFr
            } else {
                offlineTtsOk = false
            }
        }
        onDispose {
            runCatching { engine?.shutdown() }
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val eligibility = downloadState.eligibility

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Mode hors ligne", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sélecteur « Cerveau »
            CodeCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (activeBrain == ActiveBrain.ONLINE) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (activeBrain == ActiveBrain.ONLINE) colors.accent else colors.alertCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Cerveau · Actuel : ${activeBrain.labelFr}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                BrainMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onSelectBrainMode(mode) }
                            .padding(vertical = 8.dp)
                            .testTag("brain_mode_${mode.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = brainMode == mode,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                            Text(mode.description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }

            // 2. État du modèle local Qwen3-0.6B
            CodeCard {
                Text(
                    text = OfflineModelConfig.MODEL_DISPLAY_NAME,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "État : ${downloadState.status.labelFr} · Taille : ${OfflineModelConfig.formatMb(OfflineModelConfig.MODEL_SIZE_BYTES)} (${OfflineModelConfig.MODEL_LICENSE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                if (eligibility != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Appareil : ${OfflineModelConfig.formatGb(eligibility.totalRamBytes)} RAM · ${OfflineModelConfig.formatGb(eligibility.freeStorageBytes)} libres",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    if (!eligibility.canDownloadAndRun && eligibility.blockingReasonFr != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = colors.alertCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = eligibility.blockingReasonFr,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.alertCoral
                            )
                        }
                    } else if (eligibility.warningMessageFr != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Note : ${eligibility.warningMessageFr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.alertCoral
                        )
                    }
                }

                if (downloadState.status == OfflineModelStatus.DOWNLOADING ||
                    downloadState.status == OfflineModelStatus.VERIFYING ||
                    downloadState.status == OfflineModelStatus.PAUSED
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accent,
                        trackColor = colors.surfaceElevated
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${OfflineModelConfig.formatMb(downloadState.bytesDownloaded)} / ${OfflineModelConfig.formatMb(downloadState.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                downloadState.errorMessage?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = colors.alertCoral)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Wi-Fi uniquement par défaut
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Autoriser les données mobiles",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            "Par défaut, téléchargement en Wi-Fi uniquement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = allowMobileData,
                        onCheckedChange = { checked ->
                            if (checked) showMobileConsent = true else onToggleMobileData(false)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("offline_mobile_data_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                val canDownload = eligibility?.canDownloadAndRun != false

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (downloadState.status) {
                        OfflineModelStatus.NOT_INSTALLED, OfflineModelStatus.ERROR -> {
                            Button(
                                onClick = onStartOrResume,
                                enabled = canDownload,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offline_download_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Télécharger")
                            }
                        }
                        OfflineModelStatus.DOWNLOADING, OfflineModelStatus.VERIFYING -> {
                            OutlinedButton(
                                onClick = onPause,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offline_pause_button")
                            ) {
                                Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pause", color = colors.textPrimary)
                            }
                        }
                        OfflineModelStatus.PAUSED -> {
                            Button(
                                onClick = onStartOrResume,
                                enabled = canDownload,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offline_resume_button")
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reprendre")
                            }
                        }
                        OfflineModelStatus.INSTALLED -> {
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offline_delete_button")
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.alertCoral, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Supprimer le modèle", color = colors.alertCoral)
                            }
                        }
                    }

                    if (downloadState.status == OfflineModelStatus.PAUSED || downloadState.status == OfflineModelStatus.ERROR) {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("offline_delete_partial_button")
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer", tint = colors.alertCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Note : hors ligne, le petit modèle local sert uniquement à discuter et peut se tromper. Les actions locales (lampe, volume, minuteur, alarme, rappel, tâche, note, ouvrir une appli autorisée) passent par des règles fiables et gardent toutes les confirmations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // 3. Voix française hors ligne
            CodeCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voix hors ligne (français)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Dictée locale : " + if (sttAvailable) "Disponible" else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) "Requiert Android 12+" else "Pack français manquant",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sttAvailable) colors.accent else colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Voix de synthèse locale : " + when (offlineTtsOk) {
                        true -> "Disponible"
                        false -> "Voix française hors ligne manquante"
                        null -> "Vérification…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (offlineTtsOk == true) colors.accent else colors.textSecondary
                )
                if (!sttAvailable || offlineTtsOk == false) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!sttAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(OfflineVoiceController.buildOpenVoiceInputSettingsIntent())
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("offline_install_stt_button")
                            ) {
                                Text("Installer dictée", color = colors.textPrimary)
                            }
                        }
                        if (offlineTtsOk == false) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(OfflineVoiceController.buildInstallTtsVoiceIntent())
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("offline_install_tts_button")
                            ) {
                                Text("Installer voix FR", color = colors.textPrimary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Si la voix hors ligne est absente, le chat écrit hors ligne reste disponible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    if (showMobileConsent) {
        AlertDialog(
            onDismissRequest = { showMobileConsent = false },
            containerColor = colors.surface,
            title = { Text("Utiliser les données mobiles ?", color = colors.textPrimary) },
            text = {
                Text(
                    "Le modèle pèse environ ${OfflineModelConfig.formatMb(OfflineModelConfig.MODEL_SIZE_BYTES)}. Télécharger sans Wi-Fi peut consommer votre forfait mobile.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMobileConsent = false
                        onToggleMobileData(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.testTag("offline_mobile_consent_confirm")
                ) {
                    Text("Autoriser")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMobileConsent = false }) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text("Supprimer le modèle hors ligne ?", color = colors.textPrimary) },
            text = {
                Text(
                    "Cela libère l'espace disque utilisé par Qwen3-0.6B. Vous pourrez le retélécharger plus tard.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteModel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.alertCoral, contentColor = colors.background),
                    modifier = Modifier.testTag("offline_delete_confirm")
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        )
    }
}
