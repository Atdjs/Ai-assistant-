package com.example.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_security_prefs")

data class JarvisSettingsState(
    val isPaused: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val hasPinConfigured: Boolean = false,
    val spokenRepliesEnabled: Boolean = true,
    val floatingOrbEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val preferredLanguage: String = "Auto",
    val skipBankingApps: Boolean = true,
    val workoutStreak: Int = 0,
    val lastWorkoutDate: String = ""
)

class SecurityPrefs(private val context: Context) {

    private object Keys {
        val IS_PAUSED = booleanPreferencesKey("is_paused")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val SPOKEN_REPLIES = booleanPreferencesKey("spoken_replies")
        val FLOATING_ORB = booleanPreferencesKey("floating_orb")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val SKIP_BANKING = booleanPreferencesKey("skip_banking")
        val WORKOUT_STREAK = intPreferencesKey("workout_streak")
        val LAST_WORKOUT_DATE = stringPreferencesKey("last_workout_date")
    }

    val settingsFlow: Flow<JarvisSettingsState> = context.jarvisDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            JarvisSettingsState(
                isPaused = prefs[Keys.IS_PAUSED] ?: false,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
                hasPinConfigured = !prefs[Keys.PIN_HASH].isNullOrBlank(),
                spokenRepliesEnabled = prefs[Keys.SPOKEN_REPLIES] ?: true,
                floatingOrbEnabled = prefs[Keys.FLOATING_ORB] ?: false,
                wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
                preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE] ?: "Auto",
                skipBankingApps = prefs[Keys.SKIP_BANKING] ?: true,
                workoutStreak = prefs[Keys.WORKOUT_STREAK] ?: 0,
                lastWorkoutDate = prefs[Keys.LAST_WORKOUT_DATE] ?: ""
            )
        }

    suspend fun getSnapshot(): JarvisSettingsState = settingsFlow.first()

    suspend fun setPaused(paused: Boolean) {
        context.jarvisDataStore.edit { it[Keys.IS_PAUSED] = paused }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setSpokenRepliesEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SPOKEN_REPLIES] = enabled }
    }

    suspend fun setFloatingOrbEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.FLOATING_ORB] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setPreferredLanguage(language: String) {
        context.jarvisDataStore.edit { it[Keys.PREFERRED_LANGUAGE] = language }
    }

    suspend fun setSkipBankingApps(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SKIP_BANKING] = enabled }
    }

    suspend fun recordWorkoutCompleted(): Pair<Int, Boolean> {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = dateFmt.format(Date())
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = dateFmt.format(cal.time)

        var newStreak = 1
        var incrementedToday = true
        context.jarvisDataStore.edit { prefs ->
            val currentStreak = prefs[Keys.WORKOUT_STREAK] ?: 0
            val lastDate = prefs[Keys.LAST_WORKOUT_DATE] ?: ""
            when (lastDate) {
                today -> {
                    newStreak = currentStreak.coerceAtLeast(1)
                    incrementedToday = false
                }
                yesterday -> {
                    newStreak = currentStreak + 1
                    prefs[Keys.WORKOUT_STREAK] = newStreak
                    prefs[Keys.LAST_WORKOUT_DATE] = today
                }
                else -> {
                    newStreak = 1
                    prefs[Keys.WORKOUT_STREAK] = 1
                    prefs[Keys.LAST_WORKOUT_DATE] = today
                }
            }
        }
        return newStreak to incrementedToday
    }

    suspend fun resetWorkoutStreak() {
        context.jarvisDataStore.edit {
            it[Keys.WORKOUT_STREAK] = 0
            it[Keys.LAST_WORKOUT_DATE] = ""
        }
    }

    suspend fun savePin(pin: String) {
        val salt = CryptoManager.generateSalt()
        val hash = CryptoManager.hashPin(pin, salt)
        context.jarvisDataStore.edit {
            it[Keys.PIN_SALT] = CryptoManager.encrypt(salt)
            it[Keys.PIN_HASH] = CryptoManager.encrypt(hash)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        var matched = false
        context.jarvisDataStore.edit { prefs ->
            val encSalt = prefs[Keys.PIN_SALT] ?: ""
            val encHash = prefs[Keys.PIN_HASH] ?: ""
            if (encSalt.isNotBlank() && encHash.isNotBlank()) {
                val salt = CryptoManager.decrypt(encSalt)
                val hash = CryptoManager.decrypt(encHash)
                matched = CryptoManager.verifyPin(pin, salt, hash)
            }
        }
        return matched
    }

    suspend fun clearPin() {
        context.jarvisDataStore.edit {
            it.remove(Keys.PIN_SALT)
            it.remove(Keys.PIN_HASH)
            it[Keys.APP_LOCK_ENABLED] = false
        }
    }
}
