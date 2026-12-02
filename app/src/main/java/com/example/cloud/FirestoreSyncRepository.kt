package com.example.cloud

import android.content.Context
import com.example.R
import com.example.data.ChatMessage
import com.example.data.NoteTodoItem
import com.example.data.ReminderAlarm
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    fun observeUserProfile(): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotesTodos(): Flow<List<CloudNoteTodo>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notes_todos"
        emitAll(
            db.collection("users").document(uid).collection("notes_todos")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudNoteTodo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAlarms(): Flow<List<CloudAlarm>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/alarms"
        emitAll(
            db.collection("users").document(uid).collection("alarms")
                .orderBy("triggerAtMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudAlarm::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChats(): Flow<List<CloudChat>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/chats"
        emitAll(
            db.collection("users").document(uid).collection("chats")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(
        displayName: String,
        workoutStreak: Int,
        lastWorkoutDate: String,
        preferredLanguage: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        var op = OperationType.WRITE
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().take(100)
            val safeStreak = workoutStreak.coerceIn(0, 10000)
            val safeDate = lastWorkoutDate.trim().take(20)
            val safeLang = normalizeJarvisLanguage(preferredLanguage)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                op = OperationType.UPDATE
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "workoutStreak" to safeStreak,
                        "lastWorkoutDate" to safeDate,
                        "preferredLanguage" to safeLang,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                op = OperationType.CREATE
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "workoutStreak" to safeStreak,
                        "lastWorkoutDate" to safeDate,
                        "preferredLanguage" to safeLang,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertNoteTodo(item: NoteTodoItem): Result<Unit> {
        val docId = "note_${item.id.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes_todos/$docId"
        var op = OperationType.WRITE
        return try {
            val uid = requireUserId()
            val safeTitle = item.title.trim().take(300).ifBlank { "Untitled" }
            val safeBody = item.body.take(4000)
            val safeType = normalizeNoteType(item.itemType)
            val safeLocalId = item.id.coerceAtLeast(0L)

            val docRef = db.collection("users").document(uid)
                .collection("notes_todos").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                op = OperationType.UPDATE
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "body" to safeBody,
                        "itemType" to safeType,
                        "completed" to item.isCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                op = OperationType.CREATE
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "body" to safeBody,
                        "itemType" to safeType,
                        "completed" to item.isCompleted,
                        "localId" to safeLocalId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertAlarm(alarm: ReminderAlarm): Result<Unit> {
        val docId = "alarm_${alarm.id.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$docId"
        var op = OperationType.WRITE
        return try {
            val uid = requireUserId()
            val safeLabel = alarm.label.trim().take(200).ifBlank { "Reminder" }
            val safeType = normalizeAlarmType(alarm.alarmType)
            val safeTrigger = alarm.triggerAtMillis.coerceAtLeast(0L)
            val safeLocalId = alarm.id.coerceAtLeast(0L)

            val docRef = db.collection("users").document(uid)
                .collection("alarms").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                op = OperationType.UPDATE
                docRef.update(
                    mapOf(
                        "label" to safeLabel,
                        "alarmType" to safeType,
                        "triggerAtMillis" to safeTrigger,
                        "repeatDaily" to alarm.repeatDaily,
                        "active" to alarm.isActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                op = OperationType.CREATE
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to safeLabel,
                        "alarmType" to safeType,
                        "triggerAtMillis" to safeTrigger,
                        "repeatDaily" to alarm.repeatDaily,
                        "active" to alarm.isActive,
                        "localId" to safeLocalId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertChat(chat: ChatMessage): Result<Unit> {
        val docId = "chat_${chat.id.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$docId"
        var op = OperationType.WRITE
        return try {
            val uid = requireUserId()
            val safeText = chat.text.trim().take(16000)
            if (safeText.isBlank()) return Result.success(Unit)
            val safeRole = normalizeChatRole(chat.role)
            val safeLang = normalizeJarvisLanguage(chat.languageTag)
            val safeLocalId = chat.id.coerceAtLeast(0L)

            val docRef = db.collection("users").document(uid)
                .collection("chats").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                op = OperationType.UPDATE
                docRef.update(
                    mapOf(
                        "text" to safeText,
                        "languageTag" to safeLang,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                op = OperationType.CREATE
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "role" to safeRole,
                        "text" to safeText,
                        "languageTag" to safeLang,
                        "localId" to safeLocalId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNoteTodo(localId: Long): Result<Unit> {
        val docId = "note_${localId.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes_todos/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notes_todos").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(localId: Long): Result<Unit> {
        val docId = "alarm_${localId.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("alarms").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChat(localId: Long): Result<Unit> {
        val docId = "chat_${localId.coerceAtLeast(0L)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("chats").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllCloudData(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            docPath = userDoc.path
            val subCollections = listOf("notes_todos", "alarms", "chats")
            for (sub in subCollections) {
                val snap = userDoc.collection(sub).get().await()
                val chunks = snap.documents.chunked(400)
                for (chunk in chunks) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
