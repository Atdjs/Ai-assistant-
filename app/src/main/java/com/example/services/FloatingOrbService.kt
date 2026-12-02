package com.example.services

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
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.security.SecurityPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOrbService : Service() {
    companion object {
        private const val TAG = "FloatingOrbService"
        const val CHANNEL_ID = "jarvis_orb_channel"
        const val NOTIF_ID = 3301
        const val ACTION_START = "com.example.orb.START"
        const val ACTION_STOP = "com.example.orb.STOP"
        const val ACTION_PAUSE_JARVIS = "com.example.orb.PAUSE"
        const val EXTRA_TRIGGER_VOICE = "extra_trigger_voice"

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            return try {
                val intent = Intent(context, FloatingOrbService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start FloatingOrbService", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FloatingOrbService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var orbView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun enterForegroundSafely(): Boolean {
        return try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), fgType)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground in FloatingOrbService", e)
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                removeOrbOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_JARVIS -> {
                serviceScope.launch {
                    SecurityPrefs(applicationContext).setPaused(true)
                    SecurityPrefs(applicationContext).setFloatingOrbEnabled(false)
                }
                removeOrbOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!enterForegroundSafely()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (Settings.canDrawOverlays(this)) {
                    showOrbOverlay()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        removeOrbOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Jarvis Floating Orb",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent status for the Jarvis floating orb"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            21,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, FloatingOrbService::class.java).apply {
            action = ACTION_PAUSE_JARVIS
        }
        val pausePending = PendingIntent.getService(
            this,
            22,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_jarvis_notif)
            .setContentTitle("Jarvis Orb Active")
            .setContentText("Tap the floating cyan orb to talk or get screen help")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Pause Jarvis", pausePending)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOrbOverlay() {
        if (orbView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val sizePx = (62 * density).toInt()

        val container = FrameLayout(this)
        val circleDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            colors = intArrayOf(Color.parseColor("#FF00F0FF"), Color.parseColor("#FF08162D"))
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = sizePx * 0.65f
            setStroke((2 * density).toInt(), Color.parseColor("#CC00F0FF"))
        }
        container.background = circleDrawable

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_jarvis_notif)
            setColorFilter(Color.parseColor("#FF00F0FF"))
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        container.addView(
            iconView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    try {
                        wm.updateViewLayout(container, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        try {
                            val launch = Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(EXTRA_TRIGGER_VOICE, true)
                            }
                            startActivity(launch)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to open MainActivity from orb", e)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, params)
            orbView = container
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating orb overlay", e)
        }
    }

    private fun removeOrbOverlay() {
        orbView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        orbView = null
    }
}
