package com.example.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatMessage
import com.example.data.NoteTodoItem
import com.example.data.ReminderAlarm
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudSyncUiState {
    data object Loading : CloudSyncUiState
    data class Ready(
        val profile: CloudUserProfile?,
        val notesCount: Int,
        val alarmsCount: Int,
        val chatsCount: Int,
        val isSyncing: Boolean = false,
        val lastMessage: String? = null
    ) : CloudSyncUiState
    data class Error(val message: String) : CloudSyncUiState
}

class CloudSyncViewModel(
    private val repository: FirestoreSyncRepository,
    val currentUserId: String
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    private val _lastMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<CloudSyncUiState> = combine(
        repository.observeUserProfile(),
        repository.observeNotesTodos(),
        repository.observeAlarms(),
        repository.observeChats(),
        _isSyncing,
        _lastMessage
    ) { values ->
        val profile = values[0] as CloudUserProfile?
        @Suppress("UNCHECKED_CAST")
        val notes = values[1] as List<CloudNoteTodo>
        @Suppress("UNCHECKED_CAST")
        val alarms = values[2] as List<CloudAlarm>
        @Suppress("UNCHECKED_CAST")
        val chats = values[3] as List<CloudChat>
        val syncing = values[4] as Boolean
        val lastMsg = values[5] as String?
        CloudSyncUiState.Ready(
            profile = profile,
            notesCount = notes.size,
            alarmsCount = alarms.size,
            chatsCount = chats.size,
            isSyncing = syncing,
            lastMessage = lastMsg
        ) as CloudSyncUiState
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudSyncUiState.Error(rootError.message ?: "Failed to sync with Firebase Firestore"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CloudSyncUiState.Loading
    )

    fun syncProfile(
        displayName: String,
        workoutStreak: Int,
        lastWorkoutDate: String,
        preferredLanguage: String
    ) {
        viewModelScope.launch {
            val res = repository.upsertUserProfile(
                displayName = displayName,
                workoutStreak = workoutStreak,
                lastWorkoutDate = lastWorkoutDate,
                preferredLanguage = preferredLanguage
            )
            if (res.isFailure) {
                _lastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Profile sync failed"
            }
        }
    }

    fun syncAllToCloud(
        displayName: String,
        workoutStreak: Int,
        lastWorkoutDate: String,
        preferredLanguage: String,
        notes: List<NoteTodoItem>,
        alarms: List<ReminderAlarm>,
        chats: List<ChatMessage>
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val profileRes = repository.upsertUserProfile(
                    displayName = displayName,
                    workoutStreak = workoutStreak,
                    lastWorkoutDate = lastWorkoutDate,
                    preferredLanguage = preferredLanguage
                )
                if (profileRes.isFailure) {
                    _lastMessage.value = profileRes.exceptionOrNull()?.localizedMessage ?: "Cloud profile sync failed"
                    return@launch
                }
                notes.forEach { repository.upsertNoteTodo(it) }
                alarms.forEach { repository.upsertAlarm(it) }
                chats.takeLast(50).forEach { repository.upsertChat(it) }
                _lastMessage.value = "Synced with Firebase Cloud"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncNote(item: NoteTodoItem) {
        viewModelScope.launch { repository.upsertNoteTodo(item) }
    }

    fun deleteNote(localId: Long) {
        viewModelScope.launch { repository.deleteNoteTodo(localId) }
    }

    fun syncAlarm(alarm: ReminderAlarm) {
        viewModelScope.launch { repository.upsertAlarm(alarm) }
    }

    fun deleteAlarm(localId: Long) {
        viewModelScope.launch { repository.deleteAlarm(localId) }
    }

    fun syncChat(chat: ChatMessage) {
        viewModelScope.launch { repository.upsertChat(chat) }
    }

    fun deleteChat(localId: Long) {
        viewModelScope.launch { repository.deleteChat(localId) }
    }

    fun clearCloudData() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = repository.clearAllCloudData()
                _lastMessage.value = if (res.isSuccess) {
                    "Firebase cloud backup cleared"
                } else {
                    res.exceptionOrNull()?.localizedMessage ?: "Failed to clear cloud backup"
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
