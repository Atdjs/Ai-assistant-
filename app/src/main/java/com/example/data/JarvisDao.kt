package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {
    // Chats
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeChats(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    suspend fun getChatsSnapshot(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(entity: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteChatById(id: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChats()

    // Notes & To-Dos
    @Query("SELECT * FROM notes_todos ORDER BY updatedAt DESC")
    fun observeNotesTodos(): Flow<List<NoteTodoEntity>>

    @Query("SELECT * FROM notes_todos ORDER BY updatedAt DESC")
    suspend fun getNotesTodosSnapshot(): List<NoteTodoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNoteTodo(entity: NoteTodoEntity): Long

    @Update
    suspend fun updateNoteTodo(entity: NoteTodoEntity)

    @Query("DELETE FROM notes_todos WHERE id = :id")
    suspend fun deleteNoteTodoById(id: Long)

    @Query("DELETE FROM notes_todos")
    suspend fun clearNotesTodos()

    // Reminders & Alarms
    @Query("SELECT * FROM reminders_alarms ORDER BY triggerAtMillis ASC")
    fun observeAlarms(): Flow<List<ReminderAlarmEntity>>

    @Query("SELECT * FROM reminders_alarms WHERE isActive = 1 ORDER BY triggerAtMillis ASC")
    suspend fun getActiveAlarmsSnapshot(): List<ReminderAlarmEntity>

    @Query("SELECT * FROM reminders_alarms ORDER BY triggerAtMillis ASC")
    suspend fun getAllAlarmsSnapshot(): List<ReminderAlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(entity: ReminderAlarmEntity): Long

    @Query("UPDATE reminders_alarms SET isActive = :active, triggerAtMillis = :triggerAtMillis WHERE id = :id")
    suspend fun updateAlarmSchedule(id: Long, active: Boolean, triggerAtMillis: Long)

    @Query("UPDATE reminders_alarms SET isActive = :active WHERE id = :id")
    suspend fun setAlarmActive(id: Long, active: Boolean)

    @Query("DELETE FROM reminders_alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Long)

    @Query("DELETE FROM reminders_alarms")
    suspend fun clearAlarms()

    // Action Logs
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC")
    fun observeActionLogs(): Flow<List<ActionLogEntity>>

    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC")
    suspend fun getActionLogsSnapshot(): List<ActionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActionLog(entity: ActionLogEntity): Long

    @Query("DELETE FROM action_logs WHERE id = :id")
    suspend fun deleteActionLogById(id: Long)

    @Query("DELETE FROM action_logs")
    suspend fun clearActionLogs()

    // Gemini Audit Logs
    @Query("SELECT * FROM gemini_audit_logs ORDER BY timestamp DESC")
    fun observeGeminiAudits(): Flow<List<GeminiAuditEntity>>

    @Query("SELECT * FROM gemini_audit_logs ORDER BY timestamp DESC")
    suspend fun getGeminiAuditsSnapshot(): List<GeminiAuditEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGeminiAudit(entity: GeminiAuditEntity): Long

    @Query("DELETE FROM gemini_audit_logs WHERE id = :id")
    suspend fun deleteGeminiAuditById(id: Long)

    @Query("DELETE FROM gemini_audit_logs")
    suspend fun clearGeminiAudits()
}
