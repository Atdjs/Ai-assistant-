package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ConfirmationRequest
import com.example.ai.JarvisAiEngine
import com.example.data.ActionLogItem
import com.example.data.ChatMessage
import com.example.data.GeminiAuditItem
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import com.example.data.NoteTodoItem
import com.example.data.ReminderAlarm
import com.example.security.JarvisSettingsState
import com.example.security.SecurityPrefs
import com.example.services.ActiveCallUiState
import com.example.services.CallManager
import com.example.services.FloatingOrbService
import com.example.services.JarvisAccessibilityService
import com.example.services.WakeWordService
import com.example.tools.AlarmScheduler
import com.example.tools.DeviceToolsExecutor
import com.example.tools.JarvisPermissionInfo
import com.example.tools.OfflineCommandRouter
import com.example.tools.PermissionInspector
import com.example.tools.WeatherService
import com.example.ui.components.OrbState
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Thinking(val activityLabel: String = "Thinking...") : AiUiState
    data class Error(val message: String) : AiUiState
}

class JarvisViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val repository = JarvisRepository(JarvisDatabase.getInstance(context).jarvisDao())
    private val securityPrefs = SecurityPrefs(context)
    private val toolsExecutor = DeviceToolsExecutor(context)
    private val aiEngine = JarvisAiEngine(context, repository, toolsExecutor)
    private val offlineRouter = OfflineCommandRouter(context, repository, toolsExecutor, securityPrefs)
    val voiceEngine = VoiceEngine(context)

    val settings: StateFlow<JarvisSettingsState> = securityPrefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettingsState())

    val chats: StateFlow<List<ChatMessage>> = repository.chats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notesTodos: StateFlow<List<NoteTodoItem>> = repository.notesTodos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alarms: StateFlow<List<ReminderAlarm>> = repository.alarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<ActionLogItem>> = repository.actionLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val geminiAudits: StateFlow<List<GeminiAuditItem>> = repository.geminiAudits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val callState: StateFlow<ActiveCallUiState> = CallManager.callState
    val isScreenReading: StateFlow<Boolean> = JarvisAccessibilityService.isScreenReading
    val isWakeWordListening: StateFlow<Boolean> = WakeWordService.isWakeWordListening
    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionInspector.inspectAll(context))
    val permissions: StateFlow<List<JarvisPermissionInfo>> = _permissions.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = _pendingConfirmation.asStateFlow()
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null
    private var voiceConfirmJob: Job? = null

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val orbState: StateFlow<OrbState> = combine(
        settings,
        isListening,
        _aiUiState,
        isSpeaking
    ) { cfg, listening, aiState, speaking ->
        when {
            cfg.isPaused -> OrbState.PAUSED
            listening -> OrbState.LISTENING
            aiState is AiUiState.Thinking -> OrbState.THINKING
            speaking -> OrbState.SPEAKING
            else -> OrbState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, OrbState.IDLE)

    private var initialLockEvaluated = false

    init {
        viewModelScope.launch {
            securityPrefs.settingsFlow.collect { cfg ->
                if (!initialLockEvaluated) {
                    initialLockEvaluated = true
                    if (cfg.appLockEnabled) {
                        _isLocked.value = true
                    }
                }
            }
        }
    }

    fun refreshPermissions() {
        _permissions.value = PermissionInspector.inspectAll(context)
    }

    fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val dialNumber = intent.getStringExtra(com.example.services.DialerActivity.EXTRA_DIAL_NUMBER)
        if (!dialNumber.isNullOrBlank()) {
            sendUserMessage("Call $dialNumber")
            return
        }
        val resumeWakeWord = intent.getBooleanExtra(WakeWordService.EXTRA_RESUME_WAKE_WORD, false)
        if (resumeWakeWord) {
            setWakeWordEnabled(true)
            return
        }
        val triggerVoice = intent.getBooleanExtra(FloatingOrbService.EXTRA_TRIGGER_VOICE, false)
        if (triggerVoice) {
            toggleVoiceCapture()
        }
    }

    fun togglePauseJarvis() {
        val nextPaused = !settings.value.isPaused
        viewModelScope.launch {
            securityPrefs.setPaused(nextPaused)
            if (nextPaused) {
                voiceEngine.stopAll()
                FloatingOrbService.stop(context)
                WakeWordService.stop(context)
                securityPrefs.setFloatingOrbEnabled(false)
                securityPrefs.setWakeWordEnabled(false)
                _aiUiState.value = AiUiState.Idle
                repository.logAction("pause_jarvis", "Jarvis paused: mic, wake word, orb, and screen reading stopped", "SUCCESS")
                _statusBanner.value = "Jarvis paused. Mic, wake word, orb, and screen access are disabled."
            } else {
                repository.logAction("resume_jarvis", "Jarvis resumed", "SUCCESS")
                _statusBanner.value = "Jarvis is back online."
            }
        }
    }

    fun toggleVoiceCapture() {
        if (settings.value.isPaused) {
            _statusBanner.value = "Jarvis is paused. Tap Resume first."
            return
        }
        if (isListening.value) {
            voiceEngine.stopListening()
            return
        }
        if (isSpeaking.value) {
            voiceEngine.stopSpeaking()
            return
        }
        if (!PermissionInspector.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
            _statusBanner.value = "Microphone permission is off. Enable it in the Permissions tab or type below."
            return
        }

        voiceEngine.startListening(
            preferredLanguage = settings.value.preferredLanguage,
            onResult = { spokenText ->
                sendUserMessage(spokenText, fromVoice = true)
            },
            onError = { err ->
                _statusBanner.value = err
            }
        )
    }

    fun sendUserMessage(text: String, fromVoice: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (settings.value.isPaused) {
            _statusBanner.value = "Jarvis is paused. Resume Jarvis to send commands."
            return
        }

        viewModelScope.launch {
            _statusBanner.value = null
            val currentCfg = settings.value
            val historySnapshot = chats.value.takeLast(12).map { it.role to it.text }
            repository.addChat("user", clean, currentCfg.preferredLanguage)
            _aiUiState.value = AiUiState.Thinking("Processing...")

            // Offline fast-path for alarms, calls, opening apps, torch, media, volume
            if (!WeatherService.isOnline(context)) {
                val offlineReply = offlineRouter.tryExecuteOffline(clean) { req ->
                    awaitUserConfirmation(req)
                }
                val finalOffline = offlineReply
                    ?: "You're offline. Alarms, calls, opening apps, and flashlight work offline; general AI questions need internet."
                _aiUiState.value = AiUiState.Idle
                repository.addChat("jarvis", finalOffline, currentCfg.preferredLanguage)
                if (currentCfg.spokenRepliesEnabled || fromVoice) {
                    voiceEngine.speak(finalOffline, currentCfg.preferredLanguage)
                }
                return@launch
            }

            val result = aiEngine.sendTurn(
                userText = clean,
                recentHistory = historySnapshot,
                settings = currentCfg,
                requestConfirmation = { req -> awaitUserConfirmation(req) },
                onToolActivity = { label -> _aiUiState.value = AiUiState.Thinking(label) }
            )

            result.fold(
                onSuccess = { reply ->
                    _aiUiState.value = AiUiState.Idle
                    repository.addChat("jarvis", reply, currentCfg.preferredLanguage)
                    if (currentCfg.spokenRepliesEnabled || fromVoice) {
                        voiceEngine.speak(reply, currentCfg.preferredLanguage)
                    }
                },
                onFailure = { error ->
                    val offlineFallback = offlineRouter.tryExecuteOffline(clean) { req ->
                        awaitUserConfirmation(req)
                    }
                    if (offlineFallback != null) {
                        _aiUiState.value = AiUiState.Idle
                        repository.addChat("jarvis", offlineFallback, currentCfg.preferredLanguage)
                        if (currentCfg.spokenRepliesEnabled || fromVoice) {
                            voiceEngine.speak(offlineFallback, currentCfg.preferredLanguage)
                        }
                    } else {
                        val errMsg = error.localizedMessage ?: "Failed to connect to Gemini."
                        _aiUiState.value = AiUiState.Error(errMsg)
                        repository.addChat("jarvis", "Error: $errMsg", currentCfg.preferredLanguage)
                    }
                }
            )
        }
    }

    private suspend fun awaitUserConfirmation(request: ConfirmationRequest): Boolean {
        confirmationDeferred?.cancel()
        voiceConfirmJob?.cancel()
        val deferred = CompletableDeferred<Boolean>()
        confirmationDeferred = deferred
        _pendingConfirmation.value = request

        // Support confirming by voice (yes/no) as well as tap
        if (!settings.value.isPaused && PermissionInspector.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
            voiceConfirmJob = viewModelScope.launch {
                val lang = settings.value.preferredLanguage
                if (settings.value.spokenRepliesEnabled) {
                    voiceEngine.speak("${request.title}. Say yes or no.", lang)
                    delay(1500)
                }
                if (deferred.isActive) {
                    voiceEngine.startListening(
                        preferredLanguage = lang,
                        onResult = { spoken ->
                            val low = spoken.lowercase()
                            val yes = listOf("yes", "yeah", "yep", "haan", "ha", "confirm", "karo", "ok", "okay", "sure")
                                .any { low.contains(it) }
                            val no = listOf("no", "nope", "nahi", "cancel", "mat", "stop", "don't")
                                .any { low.contains(it) }
                            if (yes && !no) {
                                resolveConfirmation(true)
                            } else if (no) {
                                resolveConfirmation(false)
                            }
                        },
                        onError = {}
                    )
                }
            }
        }

        return try {
            deferred.await()
        } finally {
            voiceConfirmJob?.cancel()
            voiceEngine.stopListening()
            _pendingConfirmation.value = null
            confirmationDeferred = null
        }
    }

    fun resolveConfirmation(confirmed: Boolean) {
        voiceConfirmJob?.cancel()
        voiceEngine.stopListening()
        confirmationDeferred?.complete(confirmed)
        _pendingConfirmation.value = null
    }

    fun toggleFlashlightQuick() {
        val next = !_flashlightOn.value
        val res = toolsExecutor.setFlashlight(next)
        if (res.success) {
            _flashlightOn.value = next
        }
        _statusBanner.value = res.message
        viewModelScope.launch {
            repository.logAction("flashlight", res.message, if (res.success) "SUCCESS" else "FAILED")
        }
    }

    fun logWorkoutToday() {
        viewModelScope.launch {
            val (streak, incremented) = securityPrefs.recordWorkoutCompleted()
            repository.logAction("workout_streak", "Streak $streak days", "SUCCESS")
            _statusBanner.value = if (incremented) {
                "Workout logged! Streak: $streak day(s)."
            } else {
                "Today's workout already logged. Streak: $streak day(s)."
            }
        }
    }

    fun toggleTodo(item: NoteTodoItem) {
        viewModelScope.launch { repository.toggleTodoCompleted(item) }
    }

    fun toggleAlarm(alarm: ReminderAlarm) {
        viewModelScope.launch {
            val next = !alarm.isActive
            repository.setAlarmActive(alarm.id, next)
            if (next) {
                AlarmScheduler.schedule(context, alarm.copy(isActive = true))
            } else {
                AlarmScheduler.cancel(context, alarm.id)
            }
        }
    }

    fun deleteItemWithConfirmation(
        title: String,
        description: String,
        onConfirmed: () -> Unit = {},
        onDelete: suspend () -> Unit
    ) {
        viewModelScope.launch {
            val confirmed = awaitUserConfirmation(
                ConfirmationRequest(
                    title = title,
                    description = description,
                    confirmLabel = "Delete",
                    actionType = "DELETE"
                )
            )
            if (confirmed) {
                onDelete()
                onConfirmed()
                repository.logAction("delete_data", title, "SUCCESS")
            }
        }
    }

    fun deleteChat(item: ChatMessage, onConfirmed: () -> Unit = {}) = deleteItemWithConfirmation(
        "Delete Chat Message",
        "Permanently delete this message from your encrypted vault and cloud backup?",
        onConfirmed = onConfirmed
    ) { repository.deleteChat(item.id) }

    fun deleteNoteTodo(item: NoteTodoItem, onConfirmed: () -> Unit = {}) = deleteItemWithConfirmation(
        "Delete ${item.itemType}",
        "Delete '${item.title}'?",
        onConfirmed = onConfirmed
    ) { repository.deleteNoteTodo(item.id) }

    fun deleteAlarm(alarm: ReminderAlarm, onConfirmed: () -> Unit = {}) = deleteItemWithConfirmation(
        "Delete Alarm",
        "Cancel and delete '${alarm.label}'?",
        onConfirmed = onConfirmed
    ) {
        AlarmScheduler.cancel(context, alarm.id)
        repository.deleteAlarm(alarm.id)
    }

    fun deleteActionLog(item: ActionLogItem) = deleteItemWithConfirmation(
        "Delete Action Log",
        "Delete log entry '${item.actionName}'?"
    ) { repository.deleteActionLog(item.id) }

    fun deleteGeminiAudit(item: GeminiAuditItem) = deleteItemWithConfirmation(
        "Delete Gemini Audit Entry",
        "Delete this Gemini payload audit record?"
    ) { repository.deleteGeminiAudit(item.id) }

    fun clearAllMyData(onConfirmed: () -> Unit = {}) = deleteItemWithConfirmation(
        "Wipe All Data",
        "Delete all encrypted local records and synced Firebase cloud chats, notes, and alarms?",
        onConfirmed = onConfirmed
    ) {
        alarms.value.forEach { AlarmScheduler.cancel(context, it.id) }
        aiEngine.resetSession()
        repository.clearAllData()
    }

    suspend fun buildExportJson(): String = withContext(Dispatchers.IO) {
        repository.exportAllAsJson()
    }

    fun setSpokenReplies(enabled: Boolean) {
        viewModelScope.launch {
            securityPrefs.setSpokenRepliesEnabled(enabled)
            if (!enabled) voiceEngine.stopSpeaking()
        }
    }

    fun setPreferredLanguage(lang: String) {
        viewModelScope.launch { securityPrefs.setPreferredLanguage(lang) }
    }

    fun setSkipBankingApps(enabled: Boolean) {
        viewModelScope.launch { securityPrefs.setSkipBankingApps(enabled) }
    }

    fun setFloatingOrbEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && settings.value.isPaused) {
                _statusBanner.value = "Resume Jarvis before enabling the Floating Orb."
                return@launch
            }
            if (enabled && !PermissionInspector.canDrawOverlays(context)) {
                _statusBanner.value = "Grant 'Display over other apps' in Permissions to show the Floating Orb."
                return@launch
            }
            if (enabled) {
                val started = FloatingOrbService.start(context)
                securityPrefs.setFloatingOrbEnabled(started)
                if (!started) {
                    _statusBanner.value = "Android blocked starting the Floating Orb service. Allow Notifications & Overlay in Permissions."
                }
            } else {
                securityPrefs.setFloatingOrbEnabled(false)
                FloatingOrbService.stop(context)
            }
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && settings.value.isPaused) {
                _statusBanner.value = "Resume Jarvis before enabling 'Hey Jarvis' wake word."
                return@launch
            }
            if (enabled && !PermissionInspector.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
                _statusBanner.value = "Grant Microphone permission in Permissions to enable 'Hey Jarvis'."
                return@launch
            }
            if (enabled) {
                val started = WakeWordService.start(context)
                securityPrefs.setWakeWordEnabled(started)
                if (!started) {
                    _statusBanner.value = "Could not start 'Hey Jarvis' microphone service. Check Microphone & Notification permissions."
                }
            } else {
                securityPrefs.setWakeWordEnabled(false)
                WakeWordService.stop(context)
            }
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { securityPrefs.setAppLockEnabled(enabled) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { securityPrefs.setBiometricEnabled(enabled) }
    }

    fun savePin(pin: String) {
        viewModelScope.launch {
            securityPrefs.savePin(pin)
            _statusBanner.value = "Security PIN saved."
        }
    }

    fun unlockWithPin(pin: String) {
        viewModelScope.launch {
            if (securityPrefs.verifyPin(pin)) {
                _isLocked.value = false
                _lockError.value = null
            } else {
                _lockError.value = "Incorrect PIN. Try again."
            }
        }
    }

    fun unlockWithBiometric() {
        _isLocked.value = false
        _lockError.value = null
    }

    fun setLockError(msg: String) {
        _lockError.value = msg
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }
}
