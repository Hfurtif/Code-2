package com.example.data.local.db

import com.example.security.ActionLogSanitizer
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class CodeRepository(private val db: CodeDatabase) {
    private val assistantDao = db.assistantDao()
    private val conversationDao = db.conversationDao()
    private val memoryDao = db.memoryDao()
    private val taskDao = db.taskDao()
    private val noteDao = db.noteDao()
    private val actionLogDao = db.actionLogDao()

    val assistants: Flow<List<AssistantEntity>> = assistantDao.observeAll()
    val conversations: Flow<List<ConversationEntity>> = conversationDao.observeAll()
    val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()
    val tasks: Flow<List<TaskEntity>> = taskDao.observeAll()
    val notes: Flow<List<NoteEntity>> = noteDao.observeAll()
    val actionLogs: Flow<List<ActionLogEntity>> = actionLogDao.observeRecent()

    suspend fun ensurePrimaryAssistant() {
        if (assistantDao.count() == 0) {
            assistantDao.upsert(CodeDatabase.defaultPrimaryAssistant())
        }
    }

    suspend fun saveAssistant(assistant: AssistantEntity) = assistantDao.upsert(assistant)
    suspend fun deleteAssistant(id: String) = assistantDao.deleteById(id)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        conversationDao.observeMessages(conversationId)

    suspend fun createConversation(assistantId: String, firstMessagePreview: String): ConversationEntity {
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = firstMessagePreview.trim().replace('\n', ' ').take(48).ifBlank { "Nouvelle discussion" },
            assistantId = assistantId,
            createdAt = now,
            updatedAt = now
        )
        conversationDao.upsert(conv)
        return conv
    }

    suspend fun touchConversation(id: String, title: String) {
        conversationDao.updateTitleAndTime(id, title, System.currentTimeMillis())
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        text: String,
        modelUsed: String? = null,
        actionStatus: String? = null
    ) {
        conversationDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role,
                text = text,
                modelUsed = modelUsed,
                actionStatus = actionStatus
            )
        )
    }

    suspend fun getHistoryForApi(conversationId: String): List<MessageEntity> =
        conversationDao.getHistoryForApi(conversationId)

    suspend fun deleteConversation(id: String) = conversationDao.deleteById(id)

    // --- Mémoire ---
    suspend fun getMemoriesSnapshot(): List<MemoryEntity> = memoryDao.getAllSnapshot()

    suspend fun addMemory(category: String, content: String): Long {
        val cleanCat = VALID_CATEGORIES.firstOrNull { it.equals(category.trim(), ignoreCase = true) } ?: "Moi"
        val now = System.currentTimeMillis()
        return memoryDao.insert(MemoryEntity(category = cleanCat, content = content.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun updateMemory(memory: MemoryEntity) {
        memoryDao.update(memory.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteMemory(id: Long) = memoryDao.deleteById(id)
    suspend fun forgetMatching(query: String): Int = memoryDao.deleteMatching(query.trim())
    suspend fun clearMemories() = memoryDao.clearAll()

    // --- Tâches & rappels ---
    suspend fun getOpenTasks(): List<TaskEntity> = taskDao.getOpenTasks()

    suspend fun addTask(title: String, dueDateIso: String? = null, reminderAtMillis: Long? = null): Long {
        return taskDao.insert(
            TaskEntity(
                title = title.trim(),
                dueDateIso = dueDateIso?.trim()?.takeIf { it.isNotBlank() },
                reminderAtMillis = reminderAtMillis,
                status = TaskEntity.STATUS_OPEN
            )
        )
    }

    suspend fun setTaskStatus(id: Long, status: String) {
        val completed = if (status == TaskEntity.STATUS_DONE) System.currentTimeMillis() else null
        taskDao.updateStatus(id, status, completed)
    }

    suspend fun deleteTask(id: Long) = taskDao.deleteById(id)

    // --- Notes / Fichiers ---
    suspend fun getNotesSnapshot(): List<NoteEntity> = noteDao.getAllSnapshot()
    suspend fun getNoteById(id: Long): NoteEntity? = noteDao.getById(id)
    suspend fun findNoteByTitle(query: String): NoteEntity? = noteDao.findByTitle(query.trim())

    suspend fun createNote(title: String, content: String): Long {
        val now = System.currentTimeMillis()
        return noteDao.insert(NoteEntity(title = title.trim().ifBlank { "Note sans titre" }, content = content, createdAt = now, updatedAt = now))
    }

    suspend fun updateNote(note: NoteEntity) {
        noteDao.update(note.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteNote(id: Long) = noteDao.deleteById(id)

    // --- Journal des actions ---
    suspend fun logAction(toolName: String, summary: String, detail: String, status: String) {
        val sanitized = ActionLogSanitizer.sanitize(toolName, summary, detail, status)
        actionLogDao.insert(
            ActionLogEntity(
                toolName = sanitized.toolName,
                summary = sanitized.summary,
                detail = sanitized.detail,
                status = sanitized.status
            )
        )
        actionLogDao.deleteOlderThan(ActionLogSanitizer.retentionCutoffMillis())
    }

    suspend fun pruneExpiredActionLogs() {
        actionLogDao.deleteOlderThan(ActionLogSanitizer.retentionCutoffMillis())
    }

    suspend fun clearActionLogs() = actionLogDao.clearAll()

    suspend fun clearAllUserData() {
        conversationDao.clearAll()
        memoryDao.clearAll()
        taskDao.clearAll()
        noteDao.clearAll()
        actionLogDao.clearAll()
    }

    companion object {
        val VALID_CATEGORIES = listOf("Moi", "Famille", "Travail", "Projets", "Préférences")
    }
}
