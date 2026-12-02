package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudSyncUiState
import com.example.security.JarvisSettingsState
import com.example.tools.PermissionInspector
import com.example.ui.components.GlassCard
import com.example.ui.components.SetPinDialog
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMid
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce

@Composable
fun SettingsScreen(
    settings: JarvisSettingsState,
    isDefaultDialer: Boolean,
    isWakeWordListening: Boolean,
    accountName: String,
    accountEmail: String,
    cloudSyncState: CloudSyncUiState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleSpokenReplies: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleFloatingOrb: (Boolean) -> Unit,
    onToggleSkipBanking: (Boolean) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onLogWorkoutToday: () -> Unit,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPinDialog by remember { mutableStateOf(false) }
    var showDialerPrompt by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    if (showPinDialog) {
        SetPinDialog(
            onSavePin = { pin ->
                onSavePin(pin)
                showPinDialog = false
            },
            onDismiss = { showPinDialog = false }
        )
    }

    if (showDialerPrompt) {
        AlertDialog(
            onDismissRequest = { showDialerPrompt = false },
            containerColor = NavyMid,
            title = { Text("Set Jarvis as Default Phone App?", color = FrostWhite) },
            text = {
                Text(
                    "This is optional. Only if you set Jarvis as your default phone app can it answer, reject, end active calls, and toggle speakerphone for you.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SlateIce
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDialerPrompt = false
                        val intent = PermissionInspector.createDefaultDialerRoleIntent(context)
                        if (intent != null && context is Activity) {
                            try {
                                roleLauncher.launch(intent)
                            } catch (_: Exception) {
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyDeep)
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialerPrompt = false }) {
                    Text("Not Now", color = SlateIce)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Settings & Security",
                style = MaterialTheme.typography.headlineMedium,
                color = FrostWhite
            )

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (settings.isPaused) AmberWarn.copy(alpha = 0.6f) else CyanGlow.copy(alpha = 0.28f)
            ) {
                SettingsSwitchRow(
                    title = "Pause Jarvis",
                    subtitle = "Immediately stops microphone, \"Hey Jarvis\" wake word, floating orb, and screen reading.",
                    checked = settings.isPaused,
                    onCheckedChange = { onTogglePause() },
                    testTag = "settings_pause_switch"
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = EmeraldActive.copy(alpha = 0.35f)
            ) {
                Text(
                    text = "FIREBASE CLOUD & ACCOUNT",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanGlow
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = accountName.ifBlank { "Google Account" },
                    style = MaterialTheme.typography.titleMedium,
                    color = FrostWhite
                )
                if (accountEmail.isNotBlank()) {
                    Text(
                        text = accountEmail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateIce
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                val syncLabel = when (cloudSyncState) {
                    is CloudSyncUiState.Loading -> "Connecting to Firebase Firestore..."
                    is CloudSyncUiState.Error -> "Cloud error: ${cloudSyncState.message}"
                    is CloudSyncUiState.Ready -> {
                        val base = "Firestore Active • ${cloudSyncState.notesCount} notes, ${cloudSyncState.alarmsCount} alarms, ${cloudSyncState.chatsCount} chats"
                        if (cloudSyncState.isSyncing) "Syncing now..." else cloudSyncState.lastMessage ?: base
                    }
                }
                Text(
                    text = syncLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cloudSyncState is CloudSyncUiState.Error) RedAlert else EmeraldActive
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = cloudSyncState !is CloudSyncUiState.Ready || !cloudSyncState.isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyDeep),
                        modifier = Modifier.testTag("cloud_sync_now_button")
                    ) {
                        Text("Sync Now")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("firebase_sign_out_button")
                    ) {
                        Text("Sign Out", color = RedAlert)
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "VOICE, WAKE WORD & OVERLAY",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanGlow
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsSwitchRow(
                    title = "\"Hey Jarvis\" Wake Word",
                    subtitle = if (isWakeWordListening) {
                        "Active on-device (openWakeWord). Say \"Hey Jarvis\" anytime."
                    } else {
                        "On-device wake word detection via microphone service (no cloud keys)."
                    },
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord,
                    testTag = "settings_wakeword_switch"
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "Spoken Replies",
                    subtitle = "Auto-match English, Hindi, or Hinglish using Text-to-Speech.",
                    checked = settings.spokenRepliesEnabled,
                    onCheckedChange = onToggleSpokenReplies,
                    testTag = "settings_tts_switch"
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "Floating Orb Over Other Apps",
                    subtitle = "Runs a persistent notification and draggable cyan orb over other apps.",
                    checked = settings.floatingOrbEnabled,
                    onCheckedChange = onToggleFloatingOrb,
                    testTag = "settings_orb_switch"
                )
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "FITNESS & WORKOUT STREAK",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanGlow
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${settings.workoutStreak} Day Streak",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldActive
                        )
                        Text(
                            text = if (settings.lastWorkoutDate.isBlank()) {
                                "Log today's workout to start your streak."
                            } else {
                                "Last logged: ${settings.lastWorkoutDate}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateIce
                        )
                    }
                    Button(
                        onClick = onLogWorkoutToday,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyDeep)
                    ) {
                        Text("Log Today")
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "SCREEN HELP & PHONE CALLS",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanGlow
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsSwitchRow(
                    title = "Skip Banking & Password Apps",
                    subtitle = "Blocks Screen Help from reading passwords, OTPs, UPI, and banking apps.",
                    checked = settings.skipBankingApps,
                    onCheckedChange = onToggleSkipBanking,
                    testTag = "settings_banking_switch"
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Default Phone App (Optional)",
                            style = MaterialTheme.typography.titleMedium,
                            color = FrostWhite
                        )
                        Text(
                            text = if (isDefaultDialer) {
                                "Active: answer, reject, end calls, and speaker controls enabled."
                            } else {
                                "Optional: needed only to answer, reject, end calls, and toggle speaker."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDefaultDialer) EmeraldActive else SlateIce
                        )
                    }
                    Button(
                        onClick = { showDialerPrompt = true },
                        enabled = !isDefaultDialer,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyDeep)
                    ) {
                        Text(if (isDefaultDialer) "Active" else "Ask Setup")
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "APP LOCK & AUTHENTICATION",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanGlow
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsSwitchRow(
                    title = "Require App Lock",
                    subtitle = "Lock Jarvis on launch using Fingerprint or your PIN.",
                    checked = settings.appLockEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !settings.hasPinConfigured) {
                            showPinDialog = true
                        }
                        onToggleAppLock(enabled)
                    },
                    testTag = "settings_applock_switch"
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "Fingerprint / Biometrics",
                    subtitle = "Use device fingerprint or face unlock with PIN fallback.",
                    checked = settings.biometricEnabled,
                    onCheckedChange = onToggleBiometric,
                    testTag = "settings_biometric_switch"
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (settings.hasPinConfigured) "PIN configured (SHA-256 salted)" else "No fallback PIN set yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (settings.hasPinConfigured) EmeraldActive else RedAlert
                    )
                    OutlinedButton(
                        onClick = { showPinDialog = true },
                        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("configure_pin_button")
                    ) {
                        Text(
                            text = if (settings.hasPinConfigured) "Change PIN" else "Set PIN",
                            color = FrostWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = FrostWhite)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = SlateIce)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
