package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.data.ReminderAlarm
import com.example.services.ActiveCallUiState
import com.example.services.CallManager
import com.example.ui.AiUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.JarvisOrb
import com.example.ui.components.OrbState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyGlass
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    orbState: OrbState,
    aiUiState: AiUiState,
    partialTranscript: String,
    latestReply: ChatMessage?,
    activeAlarms: List<ReminderAlarm>,
    callState: ActiveCallUiState,
    flashlightOn: Boolean,
    isPaused: Boolean,
    workoutStreak: Int,
    onOrbTap: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onToggleFlashlight: () -> Unit,
    onLogWorkout: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val greeting = remember(nowMillis) {
        when (cal.get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Good Night"
        }
    }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(Date(nowMillis))
    }
    val nextReminder = activeAlarms.minByOrNull { it.triggerAtMillis }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Greeting + Time Row
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = CyanGlow.copy(alpha = 0.25f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            color = FrostWhite
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateIce
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = CyanGlow
                        )
                        Surface(
                            onClick = onLogWorkout,
                            shape = RoundedCornerShape(50),
                            color = EmeraldActive.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.45f)),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = "Workout Streak",
                                    tint = EmeraldActive,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "$workoutStreak day streak",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldActive
                                )
                            }
                        }
                    }
                }
            }

            // Big Animated Orb
            JarvisOrb(
                orbState = orbState,
                onClick = onOrbTap,
                orbSize = 236.dp
            )

            Text(
                text = when {
                    isPaused -> "Jarvis is paused — tap Resume above"
                    orbState == OrbState.LISTENING -> partialTranscript.ifBlank { "Listening... Speak in English, Hindi, or Hinglish" }
                    aiUiState is AiUiState.Thinking -> aiUiState.activityLabel
                    orbState == OrbState.SPEAKING -> "Speaking — tap orb to stop"
                    else -> "Tap the orb to talk, or say \"Hey Jarvis\""
                },
                style = MaterialTheme.typography.bodyLarge,
                color = when (orbState) {
                    OrbState.LISTENING -> EmeraldActive
                    OrbState.PAUSED -> AmberWarn
                    OrbState.THINKING -> CyanSoft
                    else -> FrostWhite.copy(alpha = 0.85f)
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // Active Call Banner (when Telecom call is active)
            if (callState.hasCall) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = EmeraldActive.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "ACTIVE CALL • ${callState.stateLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldActive
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = callState.callerLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = FrostWhite
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (callState.isRinging) {
                            Button(
                                onClick = { CallManager.answer() },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldActive),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Answer")
                                Text(" Answer")
                            }
                            Button(
                                onClick = { CallManager.reject() },
                                colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "Reject")
                                Text(" Reject")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { CallManager.setSpeaker(!callState.isSpeakerOn) },
                                border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.VolumeUp, contentDescription = "Speaker", tint = CyanGlow)
                                Text(
                                    text = if (callState.isSpeakerOn) " Speaker On" else " Speaker Off",
                                    color = FrostWhite
                                )
                            }
                            Button(
                                onClick = { CallManager.endCall() },
                                colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "End Call")
                                Text(" End")
                            }
                        }
                    }
                }
            }

            // Next Reminder Card
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("next_reminder_card"),
                borderColor = CyanGlow.copy(alpha = 0.30f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NEXT REMINDER",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanGlow
                    )
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = CyanSoft,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (nextReminder != null) {
                    val remTime = SimpleDateFormat("EEE, dd MMM • hh:mm a", Locale.getDefault())
                        .format(Date(nextReminder.triggerAtMillis))
                    Text(
                        text = nextReminder.label,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                        color = FrostWhite
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${nextReminder.alarmType} • $remTime",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyanSoft
                    )
                } else {
                    Text(
                        text = "No upcoming alarms or reminders",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SlateIce
                    )
                }
            }

            // 4 Quick Buttons (2x2 clean glass grid, large readable text)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickTileButton(
                        title = "Briefing",
                        subtitle = "Weather & plan",
                        icon = Icons.Filled.WbSunny,
                        accent = CyanGlow,
                        enabled = !isPaused,
                        onClick = { onQuickCommand("Give me my morning briefing") },
                        modifier = Modifier.weight(1f)
                    )
                    QuickTileButton(
                        title = if (flashlightOn) "Torch Off" else "Torch On",
                        subtitle = "Works offline",
                        icon = if (flashlightOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        accent = if (flashlightOn) AmberWarn else CyanGlow,
                        enabled = !isPaused,
                        onClick = onToggleFlashlight,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickTileButton(
                        title = "Screen Help",
                        subtitle = "Ask on demand",
                        icon = Icons.Filled.Visibility,
                        accent = CyanSoft,
                        enabled = !isPaused,
                        onClick = { onQuickCommand("What is on my screen right now? Explain briefly.") },
                        modifier = Modifier.weight(1f)
                    )
                    QuickTileButton(
                        title = "10m Timer",
                        subtitle = "Survives reboot",
                        icon = Icons.Filled.Alarm,
                        accent = EmeraldActive,
                        enabled = !isPaused,
                        onClick = { onQuickCommand("Set a 10 minute timer") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Latest Response Card
            if (latestReply != null) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("latest_reply_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "JARVIS SAID",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanGlow
                        )
                        Surface(
                            onClick = onOpenChat,
                            shape = RoundedCornerShape(50),
                            color = CyanGlow.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Open Chat",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanSoft,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = latestReply.text,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = FrostWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTileButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = NavyGlass,
        border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.35f else 0.15f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.15f),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                    color = FrostWhite,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = SlateIce,
                    maxLines = 1
                )
            }
        }
    }
}
