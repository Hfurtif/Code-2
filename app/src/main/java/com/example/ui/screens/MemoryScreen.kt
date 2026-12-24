package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.CodeRepository
import com.example.data.local.db.MemoryEntity
import com.example.ui.components.CodeCard
import com.example.ui.theme.CodeTheme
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
    var selectedCategory by remember { mutableStateOf<String?>(null) }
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

    val filtered = remember(memories, query, selectedCategory) {
        val q = query.trim()
        memories.filter { mem ->
            val catOk = selectedCategory == null || mem.category.equals(selectedCategory, ignoreCase = true)
            val queryOk = q.isBlank() || mem.content.contains(q, ignoreCase = true) || mem.category.contains(q, ignoreCase = true)
            catOk && queryOk
        }
    }
    val rows = remember(filtered) { filtered.chunked(2) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Recherche
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Rechercher un souvenir…", color = colors.textSecondary) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .testTag("memory_search_input")
            )
        }

        // Filtres par catégorie
        item(key = "category_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategoryFilterChip(
                    label = "Toutes",
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null }
                )
                CodeRepository.VALID_CATEGORIES.forEach { cat ->
                    CategoryFilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                    )
                }
            }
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
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    enabled = memories.isNotEmpty()
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exporter", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importer", color = colors.textPrimary)
                }
                if (memories.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.alertCoral.copy(alpha = 0.14f),
                        onClick = { showClearConfirm = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.alertCoral)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tout effacer", style = MaterialTheme.typography.labelLarge, color = colors.alertCoral)
                        }
                    }
                }
            }
        }

        if (!feedbackBanner.isNullOrBlank()) {
            item(key = "feedback") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    onClick = { feedbackBanner = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Text(
                        text = feedbackBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (rows.isEmpty()) {
            item(key = "empty") {
                CodeCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Text(
                        text = if (query.isBlank() && selectedCategory == null) "Aucun souvenir enregistré" else "Aucun souvenir trouvé",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Dites à Code ce qu'il doit retenir sur vous, ou ajoutez un souvenir manuellement. Tout reste local.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            // Grille de 2 colonnes
            items(rows, key = { pair -> "row_${pair.joinToString("_") { it.id.toString() }}" }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { memory ->
                        MemoryGridCard(
                            memory = memory,
                            onEdit = { editingMemory = memory },
                            onDelete = { onDeleteMemory(memory.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        MemoryEditorDialog(
            title = "Nouveau souvenir",
            initialCategory = selectedCategory ?: "Moi",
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
            shape = RoundedCornerShape(14.dp),
            title = { Text("Effacer tous les souvenirs ?", color = colors.textPrimary) },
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
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.alertCoral, contentColor = Color(0xFF07110F))
                ) { Text("Tout effacer") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Annuler", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = CodeTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.accent else colors.surface,
        onClick = onClick
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onAccent else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun MemoryGridCard(
    memory: MemoryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = modifier.clickable(onClick = onEdit)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = memory.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = memory.content,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                minLines = 2,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Modifier",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Supprimer",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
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
        shape = RoundedCornerShape(14.dp),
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
                            onClick = { category = cat }
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.onAccent else colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Ce que Code doit retenir") },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, content) },
                enabled = content.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = colors.textSecondary) }
        }
    )
}
