package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ActionLogItem
import com.example.data.ChatMessage
import com.example.data.GeminiAuditItem
import com.example.data.NoteTodoItem
import com.example.data.ReminderAlarm
import com.example.ui.components.GlassCard
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DataCategory(val label: String) {
    CHATS("Chats"),
    NOTES("Notes & To-Dos"),
    ALARMS("Alarms"),
    ACTIONS("Action Log"),
    GEMINI("Sent to Gemini")
}

@Composable
fun MyDataScreen(
    chats: List<ChatMessage>,
    notesTodos: List<NoteTodoItem>,
    alarms: List<ReminderAlarm>,
    actionLogs: List<ActionLogItem>,
    geminiAudits: List<GeminiAuditItem>,
    onToggleTodo: (NoteTodoItem) -> Unit,
    onToggleAlarm: (ReminderAlarm) -> Unit,
    onDeleteChat: (ChatMessage) -> Unit,
    onDeleteNoteTodo: (NoteTodoItem) -> Unit,
    onDeleteAlarm: (ReminderAlarm) -> Unit,
    onDeleteActionLog: (ActionLogItem) -> Unit,
    onDeleteGeminiAudit: (GeminiAuditItem) -> Unit,
    onClearAll: () -> Unit,
    onBuildExportJson: suspend () -> String,
    cloudSyncSummary: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedCategory by remember { mutableStateOf(DataCategory.CHATS) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onBuildExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "My Data Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = FrostWhite
                )

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = EmeraldActive.copy(alpha = 0.45f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Encrypted Vault",
                            tint = EmeraldActive,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AES-256-GCM Keystore Encrypted",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldActive
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (cloudSyncSummary.isNullOrBlank()) {
                            "All chats, notes, reminders, action logs, and outbound Gemini payloads are encrypted locally. Export or delete any record below."
                        } else {
                            "All chats, notes, reminders, action logs, and outbound Gemini payloads are encrypted locally & synced with Firebase ($cloudSyncSummary)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateIce
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                try {
                                    saveFileLauncher.launch("jarvis_data_export.json")
                                } catch (_: Exception) {
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanGlow,
                                contentColor = NavyDeep
                            ),
                            modifier = Modifier.testTag("export_json_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Export JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        val json = onBuildExportJson()
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Jarvis Encrypted Vault Export")
                                            putExtra(Intent.EXTRA_TEXT, json)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Jarvis Data"))
                                    } catch (_: Exception) {
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(16.dp))
                            Text(" Share", color = FrostWhite)
                        }
                        OutlinedButton(
                            onClick = onClearAll,
                            border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("clear_all_data_button")
                        ) {
                            Text("Wipe All", color = RedAlert)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DataCategory.entries.forEach { cat ->
                        val count = when (cat) {
                            DataCategory.CHATS -> chats.size
                            DataCategory.NOTES -> notesTodos.size
                            DataCategory.ALARMS -> alarms.size
                            DataCategory.ACTIONS -> actionLogs.size
                            DataCategory.GEMINI -> geminiAudits.size
                        }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text("${cat.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanGlow.copy(alpha = 0.2f),
                                selectedLabelColor = CyanGlow,
                                labelColor = SlateIce
                            )
                        )
                    }
                }
            }
        }

        when (selectedCategory) {
            DataCategory.CHATS -> {
                if (chats.isEmpty()) {
                    item { EmptyVaultCard("No saved chats yet.") }
                } else {
                    items(chats.reversed(), key = { "chat_${it.id}" }) { chat ->
                        VaultRecordCard(
                            tag = "${chat.role.uppercase()} • ${fmt.format(Date(chat.timestamp))}",
                            title = chat.text,
                            onDelete = { onDeleteChat(chat) }
                        )
                    }
                }
            }
            DataCategory.NOTES -> {
                if (notesTodos.isEmpty()) {
                    item { EmptyVaultCard("No notes or to-dos saved yet.") }
                } else {
                    items(notesTodos, key = { "note_${it.id}" }) { note ->
                        GlassCard(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (note.itemType == "TODO") {
                                    IconButton(onClick = { onToggleTodo(note) }) {
                                        Icon(
                                            imageVector = if (note.isCompleted) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                            contentDescription = "Toggle task",
                                            tint = if (note.isCompleted) EmeraldActive else CyanGlow
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${note.itemType} • ${fmt.format(Date(note.updatedAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanSoft
                                    )
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = FrostWhite
                                    )
                                    if (note.body.isNotBlank() && note.body != note.title) {
                                        Text(
                                            text = note.body,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SlateIce
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteNoteTodo(note) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = RedAlert)
                                }
                            }
                        }
                    }
                }
            }
            DataCategory.ALARMS -> {
                if (alarms.isEmpty()) {
                    item { EmptyVaultCard("No alarms, timers, or workout reminders saved.") }
                } else {
                    items(alarms, key = { "alarm_${it.id}" }) { alarm ->
                        GlassCard(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${alarm.alarmType}${if (alarm.repeatDaily) " • DAILY" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanGlow
                                    )
                                    Text(
                                        text = alarm.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = FrostWhite
                                    )
                                    Text(
                                        text = fmt.format(Date(alarm.triggerAtMillis)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SlateIce
                                    )
                                }
                                Switch(
                                    checked = alarm.isActive,
                                    onCheckedChange = { onToggleAlarm(alarm) }
                                )
                                IconButton(onClick = { onDeleteAlarm(alarm) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = RedAlert)
                                }
                            }
                        }
                    }
                }
            }
            DataCategory.ACTIONS -> {
                if (actionLogs.isEmpty()) {
                    item { EmptyVaultCard("No actions executed yet.") }
                } else {
                    items(actionLogs, key = { "act_${it.id}" }) { log ->
                        VaultRecordCard(
                            tag = "${log.actionName} • ${log.status} • ${fmt.format(Date(log.timestamp))}",
                            title = log.summary,
                            onDelete = { onDeleteActionLog(log) }
                        )
                    }
                }
            }
            DataCategory.GEMINI -> {
                if (geminiAudits.isEmpty()) {
                    item { EmptyVaultCard("Nothing has been sent to Gemini yet.") }
                } else {
                    items(geminiAudits, key = { "gem_${it.id}" }) { audit ->
                        VaultRecordCard(
                            tag = "SENT TO GEMINI • ${fmt.format(Date(audit.timestamp))}",
                            title = audit.payload,
                            subtitle = "Tools declared: ${audit.toolNames}",
                            onDelete = { onDeleteGeminiAudit(audit) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultCard(message: String) {
    GlassCard(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = SlateIce
        )
    }
}

@Composable
private fun VaultRecordCard(
    tag: String,
    title: String,
    subtitle: String? = null,
    onDelete: () -> Unit
) {
    GlassCard(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSoft
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = FrostWhite
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateIce
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Delete record",
                    tint = RedAlert
                )
            }
        }
    }
}
