package com.example.cloud

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = Firebase.auth
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun normalizeJarvisLanguage(raw: String): String {
    return when (raw) {
        "Auto", "English", "Hindi", "Hinglish" -> raw
        else -> "Auto"
    }
}

fun normalizeNoteType(raw: String): String {
    return when (raw.uppercase()) {
        "NOTE", "TODO" -> raw.uppercase()
        else -> "NOTE"
    }
}

fun normalizeAlarmType(raw: String): String {
    return when (raw.uppercase()) {
        "ALARM", "WORKOUT", "TIMER" -> raw.uppercase()
        else -> "ALARM"
    }
}

fun normalizeChatRole(raw: String): String {
    return when (raw.lowercase()) {
        "user", "jarvis" -> raw.lowercase()
        else -> "jarvis"
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val workoutStreak: Long = 0L,
    val lastWorkoutDate: String = "",
    val preferredLanguage: String = "Auto",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudNoteTodo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val itemType: String = "NOTE",
    val completed: Boolean = false,
    val localId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAlarm(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val alarmType: String = "ALARM",
    val triggerAtMillis: Long = 0L,
    val repeatDaily: Boolean = false,
    val active: Boolean = true,
    val localId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudChat(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "jarvis",
    val text: String = "",
    val languageTag: String = "Auto",
    val localId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
