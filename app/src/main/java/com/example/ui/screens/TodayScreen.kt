package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.local.db.TaskEntity
import com.example.ui.BriefUiState
import com.example.ui.components.CodeCard
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WarmAmber = Color(0xFFD9A64A)

@Composable
fun TodayScreen(
    preferences: UserPreferences,
    tasks: List<TaskEntity>,
    briefState: BriefUiState,
    onGenerateBrief: () -> Unit,
    onToggleBriefSpeech: () -> Unit,
    onAddTask: (title: String, dueDateIso: String?) -> Unit,
    onMarkDone: (Long) -> Unit,
    onMarkDropped: (Long) -> Unit,
    onSaveBriefSchedule: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onSaveWeatherCity: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    var showAddTask by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }
    val dateHeader = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH))
            .replaceFirstChar { it.uppercase() }
    }

    val openTasks = remember(tasks) { tasks.filter { it.status == TaskEntity.STATUS_OPEN } }
    val undatedTasks = remember(openTasks) { openTasks.filter { it.dueDateIso.isNullOrBlank() } }
    val datedTasks = remember(openTasks) { openTasks.filter { !it.dueDateIso.isNullOrBlank() } }

    // 5 prochains jours (aujourd'hui inclus)
    val weekDays = remember(today, openTasks) {
        val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.FRENCH)
        val isoFmt = DateTimeFormatter.ISO_LOCAL_DATE
        (0..4).map { offset ->
            val d = today.plusDays(offset.toLong())
            val iso = d.format(isoFmt)
            val count = openTasks.count { it.dueDateIso == iso }
            Triple(d.format(dayFmt).replace(".", "").take(3).replaceFirstChar { it.uppercase() }, count, offset == 0)
        }
    }
    val maxCount = remember(weekDays) { (weekDays.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1) }
    val busiestDay = remember(weekDays) {
        val top = weekDays.maxByOrNull { it.second }
        if (top == null || top.second == 0) "Semaine légère pour le moment."
        else "${top.first} est votre journée la plus chargée (${top.second} tâche${if (top.second > 1) "s" else ""})."
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // En-tête date + bouton « Mon brief »
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateHeader,
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary
                )
                Button(
                    onClick = onGenerateBrief,
                    enabled = !briefState.isLoading,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.testTag("today_brief_button")
                ) {
                    if (briefState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onAccent
                        )
                    } else {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mon brief")
                }
            }
        }

        // Carte Brief du matin (affichée si généré ou en erreur)
        if (!briefState.text.isNullOrBlank() || !briefState.errorMessage.isNullOrBlank()) {
            item(key = "brief_card") {
                CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WbSunny, contentDescription = null, tint = WarmAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Brief du jour · ${preferences.weatherCity}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        }
                        if (!briefState.text.isNullOrBlank()) {
                            IconButton(
                                onClick = onToggleBriefSpeech,
                                modifier = Modifier.testTag("today_brief_speak_button")
                            ) {
                                Icon(
                                    imageVector = if (briefState.isSpeaking) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                    contentDescription = if (briefState.isSpeaking) "Arrêter la lecture" else "Écouter le brief",
                                    tint = colors.accent
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = briefState.text ?: briefState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (!briefState.text.isNullOrBlank()) colors.textPrimary else StatusError
                    )
                }
            }
        }

        // Graphique « Votre semaine » (5 prochains jours)
        item(key = "week_chart") {
            CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                Text(
                    text = "VOTRE SEMAINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    weekDays.forEach { (label, count, isToday) ->
                        val ratio = if (count == 0) 0.10f else (count.toFloat() / maxCount).coerceIn(0.22f, 1f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) WarmAmber else colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height((56f * ratio).dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isToday) WarmAmber else colors.accent.copy(alpha = if (count > 0) 0.72f else 0.22f))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) colors.textPrimary else colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = busiestDay,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // Bouton Ajouter une tâche
        item(key = "add_task_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "TÂCHES OUVERTES (${openTasks.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                OutlinedButton(
                    onClick = { showAddTask = true },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("today_add_task_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ajouter", color = colors.textPrimary)
                }
            }
        }

        // Tâches datées
        if (datedTasks.isNotEmpty()) {
            items(datedTasks, key = { "dated_${it.id}" }) { task ->
                TaskActionCard(
                    task = task,
                    onDone = { onMarkDone(task.id) },
                    onDrop = { onMarkDropped(task.id) }
                )
            }
        }

        // Section « Pas encore de date »
        if (undatedTasks.isNotEmpty()) {
            item(key = "undated_header") {
                Text(
                    text = "PAS ENCORE DE DATE",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(top = 4.dp)
                )
            }
            items(undatedTasks, key = { "undated_${it.id}" }) { task ->
                TaskActionCard(
                    task = task,
                    onDone = { onMarkDone(task.id) },
                    onDrop = { onMarkDropped(task.id) }
                )
            }
        }

        if (openTasks.isEmpty()) {
            item(key = "empty_tasks") {
                CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Text(
                        text = "Rien en attente",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ajoutez une tâche ici ou demandez à Code par la voix : « ajoute acheter du pain demain ».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Carte Brief du matin programmable
        item(key = "brief_schedule") {
            var hour by remember(preferences.morningBriefHour) { mutableIntStateOf(preferences.morningBriefHour) }
            var minute by remember(preferences.morningBriefMinute) { mutableIntStateOf(preferences.morningBriefMinute) }
            CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Brief du matin automatique", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(
                                text = String.format(Locale.FRANCE, "Tous les jours à %02d:%02d", hour, minute),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = preferences.morningBriefEnabled,
                        onCheckedChange = { enabled -> onSaveBriefSchedule(enabled, hour, minute) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("today_brief_schedule_switch")
                    )
                }

                AnimatedVisibility(visible = preferences.morningBriefEnabled) {
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = colors.border)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Heure", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = {
                                    hour = (hour + 23) % 24
                                    onSaveBriefSchedule(true, hour, minute)
                                }) { Text("−1 h", color = colors.textPrimary) }
                                Text(String.format(Locale.FRANCE, "%02d:%02d", hour, minute), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                OutlinedButton(onClick = {
                                    hour = (hour + 1) % 24
                                    onSaveBriefSchedule(true, hour, minute)
                                }) { Text("+1 h", color = colors.textPrimary) }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Minutes", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0, 15, 30, 45).forEach { m ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (minute == m) colors.accent else colors.surfaceElevated,
                                        onClick = {
                                            minute = m
                                            onSaveBriefSchedule(true, hour, minute)
                                        }
                                    ) {
                                        Text(
                                            text = String.format(Locale.FRANCE, "%02d", m),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (minute == m) colors.onAccent else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = { showCityDialog = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Ville météo : ${preferences.weatherCity}", color = colors.accent)
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showAddTask) {
        var title by remember { mutableStateOf("") }
        var dueToday by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAddTask = false },
            containerColor = colors.surface,
            title = { Text("Nouvelle tâche", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("À faire") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(true to "Aujourd'hui", false to "Sans date").forEach { (isToday, label) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (dueToday == isToday) colors.accent else colors.surfaceElevated,
                                border = BorderStroke(1.dp, if (dueToday == isToday) colors.accent else colors.border),
                                onClick = { dueToday = isToday }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (dueToday == isToday) colors.onAccent else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val iso = if (dueToday) today.format(DateTimeFormatter.ISO_LOCAL_DATE) else null
                        onAddTask(title, iso)
                        showAddTask = false
                    },
                    enabled = title.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Ajouter") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTask = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }

    if (showCityDialog) {
        var city by remember { mutableStateOf(preferences.weatherCity) }
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            containerColor = colors.surface,
            title = { Text("Ville pour la météo", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    singleLine = true,
                    placeholder = { Text("Ex : Paris, Abidjan, Dakar, Lyon") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveWeatherCity(city)
                        showCityDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { showCityDialog = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun TaskActionCard(
    task: TaskEntity,
    onDone: () -> Unit,
    onDrop: () -> Unit
) {
    val colors = CodeTheme.colors
    CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
        Text(
            text = task.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        if (!task.dueDateIso.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Échéance : ${task.dueDateIso}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess.copy(alpha = 0.18f), contentColor = StatusSuccess),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Terminé")
            }
            OutlinedButton(
                onClick = onDrop,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textSecondary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Laisser tomber", color = colors.textSecondary)
            }
        }
    }
}
