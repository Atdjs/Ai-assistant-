package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.ui.AiUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyGlass
import com.example.ui.theme.NavyMid
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    aiUiState: AiUiState,
    isListening: Boolean,
    partialTranscript: String,
    preferredLanguage: String,
    isPaused: Boolean,
    onLanguageChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("Auto", "English", "Hindi", "Hinglish").forEach { lang ->
                    FilterChip(
                        selected = preferredLanguage == lang,
                        onClick = { onLanguageChange(lang) },
                        label = { Text(lang, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanGlow.copy(alpha = 0.2f),
                            selectedLabelColor = CyanGlow,
                            labelColor = SlateIce
                        )
                    )
                }
            }

            if (aiUiState is AiUiState.Thinking) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    color = CyanGlow,
                    trackColor = NavyMid
                )
                Text(
                    text = aiUiState.activityLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSoft
                )
            }

            if (aiUiState is AiUiState.Error) {
                Surface(
                    color = RedAlert.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = aiUiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FrostWhite,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Jarvis Neural Link Ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = CyanGlow
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ask anything or give a command in English, Hindi, or Hinglish.\nTry: \"Remind me for gym at 7 AM\", \"Mummy ko call karo\", \"Send my location to Rahul\", or \"Play Kesariya on YouTube\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateIce
                            )
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(msg)
                }
            }

            if (isListening) {
                Text(
                    text = partialTranscript.ifBlank { "Listening..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmeraldActive,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isListening) EmeraldActive.copy(alpha = 0.25f) else NavyMid,
                    border = BorderStroke(
                        1.dp,
                        if (isListening) EmeraldActive else CyanGlow.copy(alpha = 0.45f)
                    )
                ) {
                    IconButton(
                        onClick = onToggleMic,
                        enabled = !isPaused,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isListening) "Stop listening" else "Talk to Jarvis",
                            tint = if (isListening) EmeraldActive else CyanGlow
                        )
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    enabled = !isPaused,
                    placeholder = {
                        Text(
                            if (isPaused) "Jarvis is paused" else "Type in English, Hindi, or Hinglish...",
                            color = SlateIce
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanGlow,
                        unfocusedBorderColor = CyanGlow.copy(alpha = 0.35f),
                        focusedContainerColor = NavyGlass,
                        unfocusedContainerColor = NavyGlass,
                        focusedTextColor = FrostWhite,
                        unfocusedTextColor = FrostWhite
                    ),
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Surface(
                    shape = CircleShape,
                    color = CyanGlow
                ) {
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        },
                        enabled = !isPaused && inputText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = NavyDeep
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    val timeText = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) CyanGlow.copy(alpha = 0.18f) else NavyGlass,
            border = BorderStroke(
                1.dp,
                if (isUser) CyanGlow.copy(alpha = 0.55f) else CyanGlow.copy(alpha = 0.22f)
            ),
            modifier = Modifier.widthIn(max = 500.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = if (isUser) "YOU" else "JARVIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) CyanSoft else CyanGlow
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 23.sp
                    ),
                    color = FrostWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateIce
                )
            }
        }
    }
}
