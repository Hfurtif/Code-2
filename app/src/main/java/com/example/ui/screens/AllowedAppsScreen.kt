package com.example.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.security.AllowedAppsPolicy
import com.example.ui.components.CodeSubTopBar
import com.example.ui.theme.CodeTheme
import java.util.Locale

private data class InstalledAppEntry(
    val label: String,
    val packageName: String,
    val isSensitive: Boolean
)

@Composable
fun AllowedAppsScreen(
    allowedPackages: Set<String>,
    onToggleApp: (packageName: String, allowed: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var pendingWarningApp by remember { mutableStateOf<InstalledAppEntry?>(null) }

    val installedApps = remember(context) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherApps = pm.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                InstalledAppEntry(
                    label = label,
                    packageName = pkg,
                    isSensitive = AllowedAppsPolicy.isSensitiveApp(pkg, label)
                )
            }
            .toMutableList()

        // Inclut toujours « Paramètres » même s'il n'apparaît pas dans CATEGORY_LAUNCHER.
        val settingsResolved = pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), PackageManager.MATCH_DEFAULT_ONLY)
        val settingsPkg = settingsResolved?.activityInfo?.packageName?.takeIf { it.isNotBlank() && it != "android" && it != context.packageName }
        if (settingsPkg != null && launcherApps.none { it.packageName == settingsPkg }) {
            val rawLabel = settingsResolved.loadLabel(pm)?.toString()?.trim().orEmpty()
            val label = if (rawLabel.equals("Settings", ignoreCase = true) || rawLabel.isBlank()) "Paramètres" else rawLabel
            launcherApps.add(
                InstalledAppEntry(
                    label = label,
                    packageName = settingsPkg,
                    isSensitive = AllowedAppsPolicy.isSensitiveApp(settingsPkg, label)
                )
            )
        }

        launcherApps
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.FRENCH) }
    }

    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase(Locale.ROOT).contains(q) || it.packageName.lowercase(Locale.ROOT).contains(q)
        }
    }

    val activeCount = remember(installedApps, allowedPackages) {
        installedApps.count { it.packageName in allowedPackages }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Applications autorisées", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Aucune application n'est autorisée par défaut. Code ne peut ouvrir, lire ou manipuler que celles activées ici ($activeCount autorisée(s)).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Rechercher une application…", color = colors.textSecondary) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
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
                    .testTag("allowed_apps_search_input")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Aucune application trouvée.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filtered, key = { it.packageName }) { app ->
                    val isAllowed = app.packageName in allowedPackages
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (app.isSensitive) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.alertCoral.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "SENSIBLE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.alertCoral,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = isAllowed,
                                onCheckedChange = { checked ->
                                    if (checked && app.isSensitive) {
                                        pendingWarningApp = app
                                    } else {
                                        onToggleApp(app.packageName, checked)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                                modifier = Modifier.testTag("allowed_app_switch_${app.packageName}")
                            )
                        }
                    }
                }
            }
        }
    }

    pendingWarningApp?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingWarningApp = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(14.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = colors.alertCoral
                )
            },
            title = {
                Text("Application sensible", color = colors.textPrimary)
            },
            text = {
                Text(
                    "« ${target.label} » semble être une application bancaire, de paiement ou un gestionnaire de mots de passe. Autoriser Code à y accéder augmente le risque de lecture ou d'action involontaire. Voulez-vous vraiment l'activer ?",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleApp(target.packageName, true)
                        pendingWarningApp = null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.alertCoral, contentColor = colors.background),
                    modifier = Modifier.testTag("allowed_app_warning_confirm")
                ) {
                    Text("Autoriser quand même")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingWarningApp = null },
                    modifier = Modifier.testTag("allowed_app_warning_cancel")
                ) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        )
    }
}
