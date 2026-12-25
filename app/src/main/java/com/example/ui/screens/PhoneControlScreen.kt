package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.accessibility.CodeAccessibilityService
import com.example.data.local.db.ActionLogEntity
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSectionGroup
import com.example.ui.components.CodeSubTopBar
import com.example.ui.components.StatusDot
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.voice.VoiceSessionPolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhoneControlScreen(
    actionLogs: List<ActionLogEntity>,
    onClearLogs: () -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    // Actualise l'état réel des permissions au retour depuis les paramètres Android
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val hasMic = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val hasNotif = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val hasContacts = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    val hasCalendar = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
    val hasLocation = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val hasAccessibility = remember(refreshTick) { CodeAccessibilityService.isEnabled() }
    val hasOverlay = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val hasWriteSettings = remember(refreshTick) { Settings.System.canWrite(context) }
    val ignoringBatteryOpt = remember(refreshTick) {
        val pm = context.getSystemService(PowerManager::class.java)
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }
    val (manufacturerTitle, manufacturerHint) = remember {
        VoiceSessionPolicy.getManufacturerAutostartHint(Build.MANUFACTURER.orEmpty())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Contrôle du téléphone", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            CodeSectionGroup(title = "Autorisations de base") {
                PermissionStatusRow(
                    icon = Icons.Outlined.Mic,
                    title = "Microphone",
                    description = "Nécessaire pour parler avec Code en direct.",
                    granted = hasMic,
                    actionLabel = "Autoriser",
                    onAction = { permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Notifications",
                    description = "Rappels locaux, brief du matin et session vocale active.",
                    granted = hasNotif,
                    actionLabel = "Autoriser",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.Contacts,
                    title = "Contacts",
                    description = "Permet de trouver un numéro avant un appel ou SMS confirmé.",
                    granted = hasContacts,
                    actionLabel = "Autoriser",
                    onAction = { permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS)) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.CalendarMonth,
                    title = "Agenda",
                    description = "Lecture de vos événements pour vos questions et le brief.",
                    granted = hasCalendar,
                    actionLabel = "Autoriser",
                    onAction = { permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR)) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.LocationOn,
                    title = "Localisation",
                    description = "Connaître votre position approximative sur demande.",
                    granted = hasLocation,
                    actionLabel = "Autoriser",
                    onAction = {
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    }
                )
            }

            CodeSectionGroup(title = "Actions avancées (optionnelles)") {
                PermissionStatusRow(
                    icon = Icons.Outlined.AccessibilityNew,
                    title = "Accessibilité « Contrôle de Code »",
                    description = "Désactivée par défaut. Permet de lire et manipuler l'écran et le mode agent.",
                    granted = hasAccessibility,
                    actionLabel = "Configurer",
                    onAction = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.Layers,
                    title = "Superposition (bulle agent)",
                    description = "Affiche le bouton flottant STOP pendant une tâche multi-étapes.",
                    granted = hasOverlay,
                    actionLabel = "Configurer",
                    onAction = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                PermissionStatusRow(
                    icon = Icons.Outlined.SettingsBrightness,
                    title = "Modifier les paramètres système",
                    description = "Permet de régler la luminosité de l'écran.",
                    granted = hasWriteSettings,
                    actionLabel = "Configurer",
                    onAction = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }
                )
            }

            CodeSectionGroup(title = "Arrière-plan et batterie") {
                PermissionStatusRow(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "Exclure de l'optimisation de batterie",
                    description = "Indispensable pour que la conversation continue écran éteint ou en arrière-plan.",
                    granted = ignoringBatteryOpt,
                    actionLabel = "Exclure",
                    onAction = {
                        val requested = runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }.isSuccess
                        if (!requested) {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Démarrage automatique ($manufacturerTitle)",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = manufacturerHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // Note APK sideload Android 13+
            CodeCard {
                Text("APK installé manuellement (Android 13+)", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Si Android bloque « Contrôle de Code » comme paramètre restreint : ouvrez Infos de l'application > menu ⋮ en haut à droite > « Autoriser les paramètres restreints », puis revenez dans Accessibilité.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("phone_control_app_info_button")
                ) {
                    Text("Ouvrir Infos de l'application", color = colors.textPrimary)
                }
            }

            // Journal des actions réelles
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "JOURNAL DES ACTIONS (${actionLogs.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                if (actionLogs.isNotEmpty()) {
                    TextButton(onClick = onClearLogs, modifier = Modifier.testTag("phone_control_clear_logs")) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Vider", color = colors.textSecondary)
                    }
                }
            }

            if (actionLogs.isEmpty()) {
                CodeCard {
                    Text(
                        text = "Aucune action enregistrée",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Chaque outil déclenché par Code (ou refusé à l'écran) est tracé ici.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            } else {
                val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.FRENCH) }
                CodeSectionGroup {
                    actionLogs.take(40).forEachIndexed { idx, log ->
                        val statusColor = when (log.status) {
                            "ok" -> StatusSuccess
                            "cancelled" -> colors.textSecondary
                            else -> StatusError
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (log.status == "ok") Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = log.status,
                                tint = statusColor,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.summary, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                if (log.detail.isNotBlank()) {
                                    Text(log.detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2)
                                }
                                Text(
                                    text = "${log.toolName} · ${fmt.format(Date(log.timestamp))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary.copy(alpha = 0.8f)
                                )
                            }
                        }
                        if (idx < actionLogs.take(40).lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = CodeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (granted) colors.accent else colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                StatusDot(color = if (granted) StatusSuccess else colors.textSecondary.copy(alpha = 0.5f))
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.success.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "ACTIF",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.success,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(actionLabel, color = colors.accent, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
