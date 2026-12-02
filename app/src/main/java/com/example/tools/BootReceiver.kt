package com.example.tools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import com.example.security.SecurityPrefs
import com.example.services.WakeWordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = JarvisRepository(JarvisDatabase.getInstance(context).jarvisDao())
                val activeAlarms = repo.getActiveAlarmsSnapshot()
                val now = System.currentTimeMillis()
                activeAlarms.forEach { alarm ->
                    if (alarm.triggerAtMillis > now) {
                        AlarmScheduler.schedule(context, alarm)
                    } else if (alarm.repeatDaily) {
                        var next = alarm.triggerAtMillis
                        while (next <= now) {
                            next += 24L * 60L * 60L * 1000L
                        }
                        repo.updateAlarmSchedule(alarm.id, true, next)
                        AlarmScheduler.schedule(context, alarm.copy(triggerAtMillis = next))
                    } else {
                        repo.setAlarmActive(alarm.id, false)
                    }
                }

                // Notify user to tap and resume "Hey Jarvis" wake word listening after restart
                val prefs = SecurityPrefs(context).getSnapshot()
                if (prefs.wakeWordEnabled && !prefs.isPaused) {
                    WakeWordService.postBootResumeNotification(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
