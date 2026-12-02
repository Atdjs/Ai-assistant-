package com.example.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.ConfirmationRequest
import com.example.ai.JarvisAiEngine
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import com.example.security.SecurityPrefs
import com.example.tools.DeviceToolsExecutor
import com.example.tools.OfflineCommandRouter
import com.example.tools.PermissionInspector
import com.example.voice.OpenWakeWordEngine
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class WakeWordService : Service() {
    companion object {
        private const val TAG = "WakeWordService"
        const val CHANNEL_ID = "jarvis_wake_word_channel"
        const val RESUME_CHANNEL_ID = "jarvis_wake_word_resume_channel"
        const val NOTIF_ID = 3302
        const val RESUME_NOTIF_ID = 3303
        const val ACTION_START = "com.example.wakeword.START"
        const val ACTION_STOP = "com.example.wakeword.STOP"
        const val ACTION_PAUSE_ALL = "com.example.wakeword.PAUSE"
        const val EXTRA_RESUME_WAKE_WORD = "extra_resume_wake_word"

        private val _isWakeWordListening = MutableStateFlow(false)
        val isWakeWordListening: StateFlow<Boolean> = _isWakeWordListening.asStateFlow()

        fun start(context: Context): Boolean {
            if (!PermissionInspector.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
                return false
            }
            return try {
                val intent = Intent(context, WakeWordService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start WakeWordService", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, WakeWordService::class.java))
            } catch (_: Exception) {
            }
        }

        fun postBootResumeNotification(context: Context) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val ch = NotificationChannel(
                        RESUME_CHANNEL_ID,
                        "Jarvis Wake Word Resume",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                    nm.createNotificationChannel(ch)
                }
                val resumeIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_RESUME_WAKE_WORD, true)
                }
                val pending = PendingIntent.getActivity(
                    context,
                    33,
                    resumeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(context, RESUME_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_jarvis_notif)
                    .setContentTitle("Tap to resume \"Hey Jarvis\"")
                    .setContentText("Device restarted. Tap to resume wake-word listening.")
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()
                nm.notify(RESUME_NOTIF_ID, notification)
            } catch (e: Exception) {
                Log.w(TAG, "Could not post boot resume notification", e)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var monitorJob: Job? = null
    private var wakeEngine: OpenWakeWordEngine? = null
    private var voiceEngine: VoiceEngine? = null
    private var aiEngine: JarvisAiEngine? = null
    private var repository: JarvisRepository? = null
    private var securityPrefs: SecurityPrefs? = null
    private var toolsExecutor: DeviceToolsExecutor? = null
    private var offlineRouter: OfflineCommandRouter? = null

    private var windowManager: WindowManager? = null
    private var popupView: View? = null
    private var popupStatusText: TextView? = null
    private var popupBodyText: TextView? = null

    @Volatile
    private var handlingCommand = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val prefs = SecurityPrefs(applicationContext)
        val repo = JarvisRepository(JarvisDatabase.getInstance(applicationContext).jarvisDao())
        val tools = DeviceToolsExecutor(applicationContext)
        securityPrefs = prefs
        repository = repo
        toolsExecutor = tools
        voiceEngine = VoiceEngine(applicationContext)
        aiEngine = JarvisAiEngine(applicationContext, repo, tools)
        offlineRouter = OfflineCommandRouter(applicationContext, repo, tools, prefs)
    }

    private fun enterForegroundSafely(): Boolean {
        return try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), fgType)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote WakeWordService to foreground", e)
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_ALL -> {
                serviceScope.launch {
                    securityPrefs?.setPaused(true)
                    securityPrefs?.setWakeWordEnabled(false)
                    securityPrefs?.setFloatingOrbEnabled(false)
                }
                FloatingOrbService.stop(applicationContext)
                stopMonitoring()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!PermissionInspector.isGranted(this, Manifest.permission.RECORD_AUDIO)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!enterForegroundSafely()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(RESUME_NOTIF_ID)
                startMonitoring()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopMonitoring()
        removePopup()
        voiceEngine?.release()
        wakeEngine?.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Jarvis Wake Word (Hey Jarvis)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "On-device listening for Hey Jarvis"
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            31,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePending = PendingIntent.getService(
            this,
            32,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_jarvis_notif)
            .setContentTitle("Listening for \"Hey Jarvis\"")
            .setContentText("On-device wake word active (openWakeWord)")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Pause Jarvis", pausePending)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun startMonitoring() {
        if (monitorJob?.isActive == true) return
        _isWakeWordListening.value = true

        monitorJob = serviceScope.launch(Dispatchers.IO) {
            try {
                if (wakeEngine == null) {
                    wakeEngine = OpenWakeWordEngine(applicationContext)
                }
                val minBuf = AudioRecord.getMinBufferSize(
                    OpenWakeWordEngine.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferSize = maxOf(minBuf, OpenWakeWordEngine.CHUNK_SAMPLES * 4)
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    OpenWakeWordEngine.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord failed to initialize")
                    _isWakeWordListening.value = false
                    return@launch
                }

                val chunk = ShortArray(OpenWakeWordEngine.CHUNK_SAMPLES)
                recorder.startRecording()

                while (isActive) {
                    if (handlingCommand) {
                        delay(150)
                        continue
                    }
                    var readTotal = 0
                    while (readTotal < chunk.size && isActive && !handlingCommand) {
                        val read = recorder.read(chunk, readTotal, chunk.size - readTotal)
                        if (read > 0) {
                            readTotal += read
                        } else {
                            break
                        }
                    }
                    if (readTotal == chunk.size && !handlingCommand) {
                        val hit = wakeEngine?.processAudioChunk(chunk) == true
                        if (hit) {
                            handlingCommand = true
                            try {
                                recorder.stop()
                            } catch (_: Exception) {
                            }
                            withContext(Dispatchers.Main) {
                                handleWakeWordTriggered()
                            }
                            while (handlingCommand && isActive) {
                                delay(150)
                            }
                            wakeEngine?.resetBuffers()
                            try {
                                recorder.startRecording()
                            } catch (_: Exception) {
                            }
                        }
                    }
                }

                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
            } catch (e: Exception) {
                Log.e(TAG, "Wake word loop error", e)
            } finally {
                _isWakeWordListening.value = false
            }
        }
    }

    private fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
        _isWakeWordListening.value = false
    }

    private fun handleWakeWordTriggered() {
        serviceScope.launch {
            try {
                val cfg = securityPrefs?.getSnapshot()
                if (cfg?.isPaused == true) {
                    handlingCommand = false
                    return@launch
                }
                val lang = cfg?.preferredLanguage ?: "Auto"

                showGlowingPopup("JARVIS • LISTENING", "Yes?")
                voiceEngine?.speak("Yes?", lang)
                delay(750)

                val transcript = listenOnceWithTimeout(lang, timeoutMs = 5000L)
                if (transcript.isNullOrBlank()) {
                    updatePopup("JARVIS • TIMEOUT", "Closing after silence...")
                    delay(800)
                    removePopup()
                    return@launch
                }

                updatePopup("JARVIS • THINKING", "\"$transcript\"")
                repository?.addChat("user", transcript, lang)

                val offlineResult = offlineRouter?.tryExecuteOffline(transcript) { req ->
                    askVoiceConfirmationInPopup(req, lang)
                }

                val replyText = if (offlineResult != null) {
                    offlineResult
                } else if (cfg != null) {
                    val recent = emptyList<Pair<String, String>>()
                    val res = aiEngine?.sendTurn(
                        userText = transcript,
                        recentHistory = recent,
                        settings = cfg,
                        requestConfirmation = { req -> askVoiceConfirmationInPopup(req, lang) },
                        onToolActivity = { label -> updatePopup("JARVIS • WORKING", label) }
                    )
                    res?.getOrElse { err -> err.localizedMessage ?: "Couldn't reach Gemini right now." }
                        ?: "Assistant unavailable."
                } else {
                    "Settings unavailable."
                }

                repository?.addChat("jarvis", replyText, lang)
                updatePopup("JARVIS", replyText)
                if (cfg?.spokenRepliesEnabled != false) {
                    voiceEngine?.speak(replyText, lang)
                    delay(2800)
                } else {
                    delay(2200)
                }
                removePopup()
            } finally {
                handlingCommand = false
            }
        }
    }

    private suspend fun listenOnceWithTimeout(lang: String, timeoutMs: Long): String? {
        return withTimeoutOrNull(timeoutMs) {
            val deferred = CompletableDeferred<String?>()
            voiceEngine?.startListening(
                preferredLanguage = lang,
                onResult = { if (!deferred.isCompleted) deferred.complete(it) },
                onError = { if (!deferred.isCompleted) deferred.complete(null) }
            )
            val result = deferred.await()
            result
        }.also {
            if (it == null) {
                voiceEngine?.stopListening()
            }
        }
    }

    private suspend fun askVoiceConfirmationInPopup(
        req: ConfirmationRequest,
        lang: String
    ): Boolean {
        val prompt = "${req.title}. ${req.description} Say yes or no."
        updatePopup("CONFIRM ACTION", "${req.description}\nSay Yes or No...")
        voiceEngine?.speak(prompt, lang)
        delay(1600)
        val answer = listenOnceWithTimeout(lang, timeoutMs = 5000L)?.lowercase().orEmpty()
        return listOf("yes", "yeah", "yep", "haan", "ha", "confirm", "karo", "ok", "okay", "sure")
            .any { answer.contains(it) }
    }

    private fun showGlowingPopup(status: String, body: String) {
        if (!Settings.canDrawOverlays(this)) return
        removePopup()
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 22 * density
                setColor(Color.parseColor("#EE081428"))
                setStroke((2 * density).toInt(), Color.parseColor("#FF00F0FF"))
            }
        }

        val statusTv = TextView(this).apply {
            text = status
            setTextColor(Color.parseColor("#FF00F0FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val bodyTv = TextView(this).apply {
            text = body
            setTextColor(Color.parseColor("#FFF0F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        card.addView(statusTv)
        card.addView(bodyTv)
        popupStatusText = statusTv
        popupBodyText = bodyTv

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.86f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (56 * density).toInt()
        }

        try {
            wm.addView(card, params)
            popupView = card
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach wake-word popup overlay", e)
            popupStatusText = null
            popupBodyText = null
        }
    }

    private fun updatePopup(status: String, body: String) {
        popupStatusText?.text = status
        popupBodyText?.text = body
    }

    private fun removePopup() {
        popupView?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
        popupView = null
        popupStatusText = null
        popupBodyText = null
    }
}
