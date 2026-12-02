package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val encryptedText: String,
    val languageTag: String = "Auto",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes_todos")
data class NoteTodoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encryptedTitle: String,
    val encryptedBody: String,
    val itemType: String, // "NOTE" or "TODO"
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders_alarms")
data class ReminderAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encryptedLabel: String,
    val alarmType: String, // "ALARM", "WORKOUT", "TIMER"
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionName: String,
    val encryptedSummary: String,
    val status: String, // "SUCCESS", "DENIED", "CANCELLED", "FAILED", "PENDING"
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "gemini_audit_logs")
data class GeminiAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encryptedPayload: String,
    val toolNames: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: Long = 0,
    val role: String,
    val text: String,
    val languageTag: String = "Auto",
    val timestamp: Long = System.currentTimeMillis()
)

data class NoteTodoItem(
    val id: Long = 0,
    val title: String,
    val body: String,
    val itemType: String,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ReminderAlarm(
    val id: Long = 0,
    val label: String,
    val alarmType: String,
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class ActionLogItem(
    val id: Long = 0,
    val actionName: String,
    val summary: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class GeminiAuditItem(
    val id: Long = 0,
    val payload: String,
    val toolNames: String,
    val timestamp: Long = System.currentTimeMillis()
)
