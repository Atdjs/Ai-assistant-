package com.example.data

import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class JarvisRepository(private val dao: JarvisDao) {

    val chats: Flow<List<ChatMessage>> = dao.observeChats().map { list ->
        list.map { it.toDomain() }
    }

    val notesTodos: Flow<List<NoteTodoItem>> = dao.observeNotesTodos().map { list ->
        list.map { it.toDomain() }
    }

    val alarms: Flow<List<ReminderAlarm>> = dao.observeAlarms().map { list ->
        list.map { it.toDomain() }
    }

    val actionLogs: Flow<List<ActionLogItem>> = dao.observeActionLogs().map { list ->
        list.map { it.toDomain() }
    }

    val geminiAudits: Flow<List<GeminiAuditItem>> = dao.observeGeminiAudits().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun addChat(role: String, text: String, languageTag: String = "Auto"): Long {
        return dao.insertChat(
            ChatMessageEntity(
                role = role,
                encryptedText = CryptoManager.encrypt(text),
                languageTag = languageTag
            )
        )
    }

    suspend fun deleteChat(id: Long) = dao.deleteChatById(id)
    suspend fun clearChats() = dao.clearChats()

    suspend fun addNoteTodo(title: String, body: String, itemType: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertNoteTodo(
            NoteTodoEntity(
                encryptedTitle = CryptoManager.encrypt(title),
                encryptedBody = CryptoManager.encrypt(body),
                itemType = itemType,
                isCompleted = false,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun toggleTodoCompleted(item: NoteTodoItem) {
        dao.updateNoteTodo(
            NoteTodoEntity(
                id = item.id,
                encryptedTitle = CryptoManager.encrypt(item.title),
                encryptedBody = CryptoManager.encrypt(item.body),
                itemType = item.itemType,
                isCompleted = !item.isCompleted,
                createdAt = item.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getNotesTodosSnapshot(): List<NoteTodoItem> =
        dao.getNotesTodosSnapshot().map { it.toDomain() }

    suspend fun deleteNoteTodo(id: Long) = dao.deleteNoteTodoById(id)
    suspend fun clearNotesTodos() = dao.clearNotesTodos()

    suspend fun addAlarm(
        label: String,
        alarmType: String,
        triggerAtMillis: Long,
        repeatDaily: Boolean
    ): Long {
        return dao.insertAlarm(
            ReminderAlarmEntity(
                encryptedLabel = CryptoManager.encrypt(label),
                alarmType = alarmType,
                triggerAtMillis = triggerAtMillis,
                repeatDaily = repeatDaily,
                isActive = true
            )
        )
    }

    suspend fun getActiveAlarmsSnapshot(): List<ReminderAlarm> =
        dao.getActiveAlarmsSnapshot().map { it.toDomain() }

    suspend fun getAllAlarmsSnapshot(): List<ReminderAlarm> =
        dao.getAllAlarmsSnapshot().map { it.toDomain() }

    suspend fun setAlarmActive(id: Long, active: Boolean) = dao.setAlarmActive(id, active)
    suspend fun updateAlarmSchedule(id: Long, active: Boolean, triggerAtMillis: Long) =
        dao.updateAlarmSchedule(id, active, triggerAtMillis)
    suspend fun deleteAlarm(id: Long) = dao.deleteAlarmById(id)
    suspend fun clearAlarms() = dao.clearAlarms()

    suspend fun logAction(actionName: String, summary: String, status: String): Long {
        return dao.insertActionLog(
            ActionLogEntity(
                actionName = actionName,
                encryptedSummary = CryptoManager.encrypt(summary),
                status = status
            )
        )
    }

    suspend fun deleteActionLog(id: Long) = dao.deleteActionLogById(id)
    suspend fun clearActionLogs() = dao.clearActionLogs()

    suspend fun logGeminiPayload(payload: String, toolNames: String): Long {
        return dao.insertGeminiAudit(
            GeminiAuditEntity(
                encryptedPayload = CryptoManager.encrypt(payload),
                toolNames = toolNames
            )
        )
    }

    suspend fun deleteGeminiAudit(id: Long) = dao.deleteGeminiAuditById(id)
    suspend fun clearGeminiAudits() = dao.clearGeminiAudits()

    suspend fun clearAllData() {
        dao.clearChats()
        dao.clearNotesTodos()
        dao.clearAlarms()
        dao.clearActionLogs()
        dao.clearGeminiAudits()
    }

    suspend fun exportAllAsJson(): String {
        val root = JSONObject()
        root.put("exportedAtMillis", System.currentTimeMillis())
        root.put("encryption", "Decrypted for user export from Android Keystore AES-256-GCM vault")

        val chatsArray = JSONArray()
        dao.getChatsSnapshot().map { it.toDomain() }.forEach { chat ->
            chatsArray.put(JSONObject().apply {
                put("id", chat.id)
                put("role", chat.role)
                put("text", chat.text)
                put("languageTag", chat.languageTag)
                put("timestamp", chat.timestamp)
            })
        }
        root.put("chats", chatsArray)

        val notesArray = JSONArray()
        dao.getNotesTodosSnapshot().map { it.toDomain() }.forEach { note ->
            notesArray.put(JSONObject().apply {
                put("id", note.id)
                put("type", note.itemType)
                put("title", note.title)
                put("body", note.body)
                put("completed", note.isCompleted)
                put("updatedAt", note.updatedAt)
            })
        }
        root.put("notesAndTodos", notesArray)

        val alarmsArray = JSONArray()
        dao.getAllAlarmsSnapshot().map { it.toDomain() }.forEach { alarm ->
            alarmsArray.put(JSONObject().apply {
                put("id", alarm.id)
                put("type", alarm.alarmType)
                put("label", alarm.label)
                put("triggerAtMillis", alarm.triggerAtMillis)
                put("repeatDaily", alarm.repeatDaily)
                put("active", alarm.isActive)
            })
        }
        root.put("alarmsAndReminders", alarmsArray)

        val actionsArray = JSONArray()
        dao.getActionLogsSnapshot().map { it.toDomain() }.forEach { log ->
            actionsArray.put(JSONObject().apply {
                put("id", log.id)
                put("actionName", log.actionName)
                put("summary", log.summary)
                put("status", log.status)
                put("timestamp", log.timestamp)
            })
        }
        root.put("actionLogs", actionsArray)

        val geminiArray = JSONArray()
        dao.getGeminiAuditsSnapshot().map { it.toDomain() }.forEach { audit ->
            geminiArray.put(JSONObject().apply {
                put("id", audit.id)
                put("payloadSentToGemini", audit.payload)
                put("tools", audit.toolNames)
                put("timestamp", audit.timestamp)
            })
        }
        root.put("sentToGeminiLog", geminiArray)

        return root.toString(2)
    }

    private fun ChatMessageEntity.toDomain() = ChatMessage(
        id = id,
        role = role,
        text = CryptoManager.decrypt(encryptedText),
        languageTag = languageTag,
        timestamp = timestamp
    )

    private fun NoteTodoEntity.toDomain() = NoteTodoItem(
        id = id,
        title = CryptoManager.decrypt(encryptedTitle),
        body = CryptoManager.decrypt(encryptedBody),
        itemType = itemType,
        isCompleted = isCompleted,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ReminderAlarmEntity.toDomain() = ReminderAlarm(
        id = id,
        label = CryptoManager.decrypt(encryptedLabel),
        alarmType = alarmType,
        triggerAtMillis = triggerAtMillis,
        repeatDaily = repeatDaily,
        isActive = isActive,
        createdAt = createdAt
    )

    private fun ActionLogEntity.toDomain() = ActionLogItem(
        id = id,
        actionName = actionName,
        summary = CryptoManager.decrypt(encryptedSummary),
        status = status,
        timestamp = timestamp
    )

    private fun GeminiAuditEntity.toDomain() = GeminiAuditItem(
        id = id,
        payload = CryptoManager.decrypt(encryptedPayload),
        toolNames = toolNames,
        timestamp = timestamp
    )
}
