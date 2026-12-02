package com.example.tools

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "jarvis_alarms_channel"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, 0L)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "Jarvis Reminder"
        val alarmType = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TYPE) ?: "ALARM"
        val repeatDaily = intent.getBooleanExtra(AlarmScheduler.EXTRA_REPEAT_DAILY, false)

        showAlarmNotification(context, alarmId, alarmType, label)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = JarvisRepository(JarvisDatabase.getInstance(context).jarvisDao())
                if (repeatDaily) {
                    val nextTrigger = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
                    repo.updateAlarmSchedule(alarmId, true, nextTrigger)
                    val all = repo.getActiveAlarmsSnapshot()
                    all.firstOrNull { it.id == alarmId }?.let { AlarmScheduler.schedule(context, it) }
                } else if (alarmId > 0L) {
                    repo.setAlarmActive(alarmId, false)
                }
                repo.logAction("alarm_triggered", "$alarmType: $label", "SUCCESS")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showAlarmNotification(
        context: Context,
        alarmId: Long,
        alarmType: String,
        label: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Jarvis Alarms & Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarms, workout reminders, and countdown timers"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            alarmId.toInt(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (alarmType) {
            "WORKOUT" -> "Workout Reminder"
            "TIMER" -> "Timer Complete"
            else -> "Jarvis Alarm"
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_jarvis_notif)
            .setContentTitle(title)
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        try {
            nm.notify(alarmId.toInt().coerceAtLeast(1001), notification)
        } catch (_: SecurityException) {
        }
    }
}
