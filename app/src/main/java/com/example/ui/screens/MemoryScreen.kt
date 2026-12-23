package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.db.CodeRepository
import com.example.data.local.db.MemoryEntity
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSectionGroup
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.StatusError
import kotlinx.coroutines.launch

@Composable
fun MemoryScreen(
    memories: List<MemoryEntity>,
    onAddMemory: (category: String, content: String) -> Unit,
    onUpdateMemory: (MemoryEntity) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAll: () -> Unit,
    onExportJson: () -> String,
    onImportJson: suspend (String) -> Pair<Boolean, String>,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty()
                val (_, msg) = onImportJson(raw)
                feedbackBanner = msg
            }
        }
    }

    val filtered = remember(memories, query) {
        val q = query.trim()
        if (q.isBlank()) memories
        else memories.filter {
            it.content.contains(q, ignoreCase = true) || it.category.contains(q, ignoreCase = true)
        }
    }
    val grouped = remember(filtered) {
        CodeRepository.VALID_CATEGORIES.mapNotNull { cat ->
            val items = filtered.filter { it.category.equals(cat, ignoreCase = true) }
            if (items.isEmpty()) null else cat to items
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Recherche
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Rechercher dans la mémoire…", color = colors.textSecondary) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .testTag("memory_search_input")
            )
        }

        // Actions rapides (Ajouter / Exporter / Importer / Tout effacer)
        item(key = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.testTag("memory_add_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ajouter")
                }
                OutlinedButton(
                    onClick = {
                        val json = onExportJson()
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_TEXT, json)
                            putExtra(Intent.EXTRA_SUBJECT, "Sauvegarde Mémoire Code")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Exporter la mémoire"))
                    },
                    shape = RoundedCornerShape(18.dp),
                    enabled = memories.isNotEmpty()
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exporter", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importer", color = colors.textPrimary)
                }
                if (memories.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusError)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tout effacer", color = StatusError)
                    }
                }
            }
        }

        if (!feedbackBanner.isNullOrBlank()) {
            item(key = "feedback") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f)),
                    onClick = { feedbackBanner = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Text(
                        text = feedbackBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (grouped.isEmpty()) {
            item(key = "empty") {
                CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Text(
                        text = if (query.isBlank()) "Votre mémoire est vide" else "Aucun souvenir trouvé",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Dites à Code ce que vous voulez qu'il retienne sur vous, ou ajoutez un souvenir manuellement. Tout reste chiffré/local sur votre téléphone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            grouped.forEach { (category, items) ->
                item(key = "cat_$category") {
                    CodeSectionGroup(
                        title = category,
                        modifier = Modifier.widthIn(max = 600.dp)
                    ) {
                        items.forEachIndexed { idx, memory ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingMemory = memory }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = memory.content,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { editingMemory = memory }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Modifier", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteMemory(memory.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.border)
                            }
                        }
                    }
                }
            }
        }

        item(key = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showAddDialog) {
        MemoryEditorDialog(
            title = "Nouveau souvenir",
            initialCategory = "Moi",
            initialContent = "",
            onDismiss = { showAddDialog = false },
            onSave = { cat, content ->
                onAddMemory(cat, content)
                showAddDialog = false
            }
        )
    }

    editingMemory?.let { target ->
        MemoryEditorDialog(
            title = "Modifier le souvenir",
            initialCategory = target.category,
            initialContent = target.content,
            onDismiss = { editingMemory = null },
            onSave = { cat, content ->
                onUpdateMemory(target.copy(category = cat, content = content))
                editingMemory = null
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = { Text("Effacer toute la mémoire ?", color = colors.textPrimary) },
            text = {
                Text(
                    "Tous les souvenirs enregistrés localement seront définitivement supprimés.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = androidx.compose.ui.graphics.Color.White)
                ) { Text("Tout effacer") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    title: String,
    initialCategory: String,
    initialContent: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val colors = CodeTheme.colors
    var category by remember { mutableStateOf(initialCategory) }
    var content by remember { mutableStateOf(initialContent) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(title, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CodeRepository.VALID_CATEGORIES.forEach { cat ->
                        val selected = category == cat
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.accent else colors.surfaceElevated,
                            border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
                            onClick = { category = cat }
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.onAccent else colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Ce que Code doit retenir") },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, content) },
                enabled = content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = colors.textSecondary) }
        }
    )
}
