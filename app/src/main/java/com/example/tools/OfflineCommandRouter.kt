package com.example.tools

import android.app.KeyguardManager
import android.content.Context
import com.example.ai.ConfirmationRequest
import com.example.data.JarvisRepository
import com.example.security.SecurityPrefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Handles core local commands (alarms, timers, calls, opening apps, flashlight, volume, media)
 * completely offline without requiring Gemini or network access.
 */
class OfflineCommandRouter(
    private val context: Context,
    private val repository: JarvisRepository,
    private val toolsExecutor: DeviceToolsExecutor,
    private val securityPrefs: SecurityPrefs
) {
    fun isDeviceLocked(): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceLocked
    }

    suspend fun tryExecuteOffline(
        rawQuery: String,
        requestConfirmation: suspend (ConfirmationRequest) -> Boolean
    ): String? {
        val text = rawQuery.trim()
        val lower = text.lowercase()

        // 1. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light")) {
            val enable = !(lower.contains("off") || lower.contains("band") || lower.contains("disable"))
            val res = toolsExecutor.setFlashlight(enable)
            repository.logAction("offline_flashlight", res.message, if (res.success) "SUCCESS" else "FAILED")
            return res.message
        }

        // 2. Open installed app
        val openMatch = Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("^(.+?)\\s+(?:kholo|chalu karo)$", RegexOption.IGNORE_CASE).find(text)
        if (openMatch != null && !lower.contains("youtube")) {
            val appName = openMatch.groupValues[1].trim()
            val res = toolsExecutor.openInstalledApp(appName)
            repository.logAction("offline_open_app", "$appName -> ${res.message}", if (res.success) "SUCCESS" else "FAILED")
            return res.message
        }

        // 3. Call contact or number
        val callMatch = Regex("^(?:call|dial|phone)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("^(.+?)\\s+(?:ko call karo|ko phone karo)$", RegexOption.IGNORE_CASE).find(text)
        if (callMatch != null) {
            if (isDeviceLocked()) {
                repository.logAction("offline_call", "Blocked while phone locked", "BLOCKED_LOCKED")
                return "Your phone is locked. Please unlock it before I place a call."
            }
            val target = callMatch.groupValues[1].trim()
            val digitsOnly = target.replace(Regex("[^+0-9]"), "")
            if (digitsOnly.length >= 3 && target.none { it.isLetter() }) {
                val ok = requestConfirmation(
                    ConfirmationRequest("Confirm Phone Call", "Call $digitsOnly?", "Call Now", "CALL")
                )
                if (!ok) return "Call cancelled."
                val res = toolsExecutor.placeCall(digitsOnly)
                repository.logAction("offline_call", res.message, if (res.success) "SUCCESS" else "FAILED")
                return res.message
            } else {
                val (permitted, matches) = toolsExecutor.lookupContacts(target)
                if (!permitted) {
                    return "Contacts permission is off. Enable Contacts in Permissions or tell me the exact phone number."
                }
                return when {
                    matches.isEmpty() -> "I couldn't find any contact matching '$target'."
                    matches.size > 1 -> {
                        val list = matches.take(5).joinToString(", ") { "${it.name} (${it.phoneNumber})" }
                        "Multiple contacts match '$target': $list. Which one should I call?"
                    }
                    else -> {
                        val c = matches.first()
                        val ok = requestConfirmation(
                            ConfirmationRequest("Confirm Phone Call", "Call ${c.name} (${c.phoneNumber})?", "Call Now", "CALL")
                        )
                        if (!ok) return "Call cancelled."
                        val res = toolsExecutor.placeCall(c.phoneNumber)
                        repository.logAction("offline_call", "${c.name}: ${res.message}", if (res.success) "SUCCESS" else "FAILED")
                        res.message
                    }
                }
            }
        }

        // 4. Timer (e.g., "set 10 minute timer", "timer 5 min")
        val timerMatch = Regex("(\\d+)\\s*(?:min|minute|minutes)\\s*timer|timer\\s*(?:for|of)?\\s*(\\d+)\\s*(?:min|minute|minutes)", RegexOption.IGNORE_CASE)
            .find(text)
        if (timerMatch != null) {
            val mins = (timerMatch.groupValues[1].ifBlank { timerMatch.groupValues[2] }).toIntOrNull() ?: 5
            val trigger = System.currentTimeMillis() + mins * 60_000L
            val label = "$mins minute timer"
            val id = repository.addAlarm(label, "TIMER", trigger, false)
            val alarm = repository.getActiveAlarmsSnapshot().firstOrNull { it.id == id }
            if (alarm != null) AlarmScheduler.schedule(context, alarm)
            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(trigger))
            repository.logAction("offline_timer", label, "SUCCESS")
            return "Set a $mins minute timer for $fmt."
        }

        // 5. Alarm (e.g., "set alarm for 7:30 am" or "alarm 06:45")
        val alarmMatch = Regex("(?:alarm|reminder).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE)
            .find(text)
        if (alarmMatch != null) {
            var hr = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val min = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val amPm = alarmMatch.groupValues[3].lowercase()
            if (amPm == "pm" && hr < 12) hr += 12
            if (amPm == "am" && hr == 12) hr = 0
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hr.coerceIn(0, 23))
                set(Calendar.MINUTE, min.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val type = if (lower.contains("workout") || lower.contains("gym")) "WORKOUT" else "ALARM"
            val label = if (type == "WORKOUT") "Workout Reminder" else "Jarvis Alarm"
            val id = repository.addAlarm(label, type, cal.timeInMillis, false)
            val alarm = repository.getActiveAlarmsSnapshot().firstOrNull { it.id == id }
            if (alarm != null) AlarmScheduler.schedule(context, alarm)
            val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(cal.timeInMillis))
            repository.logAction("offline_alarm", "$label at $fmt", "SUCCESS")
            return "Scheduled $label for $fmt."
        }

        // 6. Media play/pause
        if (lower in listOf("play", "pause", "play pause", "play/pause", "resume music", "pause music")) {
            val res = toolsExecutor.controlMedia("play_pause")
            repository.logAction("offline_media", res.message, if (res.success) "SUCCESS" else "FAILED")
            return res.message
        }

        // 7. Volume up/down/mute
        if (lower.contains("volume")) {
            val action = when {
                lower.contains("up") || lower.contains("increase") || lower.contains("badhao") -> "up"
                lower.contains("down") || lower.contains("decrease") || lower.contains("kam") -> "down"
                lower.contains("mute") -> "mute"
                else -> null
            }
            if (action != null) {
                val res = toolsExecutor.adjustVolume("media", action, null)
                repository.logAction("offline_volume", res.message, if (res.success) "SUCCESS" else "FAILED")
                return res.message
            }
        }

        // 8. Workout streak log
        if (lower.contains("workout done") || lower.contains("completed workout") || lower.contains("log workout")) {
            val (streak, incremented) = securityPrefs.recordWorkoutCompleted()
            repository.logAction("workout_streak", "Streak $streak days", "SUCCESS")
            return if (incremented) {
                "Awesome! Workout logged. Your streak is now $streak day(s)!"
            } else {
                "Today's workout is already logged! Streak stands at $streak day(s)."
            }
        }

        return null
    }
}
