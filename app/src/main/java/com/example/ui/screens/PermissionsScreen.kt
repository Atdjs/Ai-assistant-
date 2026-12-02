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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.tools.JarvisPermissionInfo
import com.example.tools.PermissionInspector
import com.example.tools.PermissionKind
import com.example.ui.components.GlassCard
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce

@Composable
fun PermissionsScreen(
    permissions: List<JarvisPermissionInfo>,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _: androidx.activity.result.ActivityResult ->
        onRefreshPermissions()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                Text(
                    text = "Permissions Control",
                    style = MaterialTheme.typography.headlineMedium,
                    color = FrostWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Jarvis works even if you deny permissions. Turn on only what you want Jarvis to use.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateIce
                )
            }
        }

        items(permissions, key = { it.id }) { perm ->
            GlassCard(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .testTag("permission_card_${perm.id}"),
                borderColor = if (perm.isGranted) {
                    EmeraldActive.copy(alpha = 0.45f)
                } else {
                    CyanGlow.copy(alpha = 0.24f)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = perm.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = FrostWhite,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (perm.isGranted) EmeraldActive.copy(alpha = 0.16f) else RedAlert.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (perm.isGranted) EmeraldActive.copy(alpha = 0.55f) else RedAlert.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = if (perm.isGranted) "ON" else "OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (perm.isGranted) EmeraldActive else RedAlert,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = perm.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateIce
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (perm.isGranted && perm.kind == PermissionKind.RUNTIME) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    settingsLauncher.launch(PermissionInspector.openAppSettingsIntent(context))
                                } catch (_: Exception) {
                                }
                            },
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("change_permission_${perm.id}")
                        ) {
                            Text("Change in Settings", color = FrostWhite)
                        }
                    } else {
                        Button(
                            onClick = {
                                try {
                                    when (perm.kind) {
                                        PermissionKind.RUNTIME -> {
                                            if (!perm.isGranted && perm.manifestPermissions.isNotEmpty()) {
                                                runtimeLauncher.launch(perm.manifestPermissions.toTypedArray())
                                            } else {
                                                settingsLauncher.launch(PermissionInspector.openAppSettingsIntent(context))
                                            }
                                        }
                                        PermissionKind.OVERLAY -> {
                                            settingsLauncher.launch(PermissionInspector.openOverlaySettingsIntent(context))
                                        }
                                        PermissionKind.EXACT_ALARM -> {
                                            settingsLauncher.launch(PermissionInspector.openExactAlarmSettingsIntent(context))
                                        }
                                        PermissionKind.ACCESSIBILITY -> {
                                            settingsLauncher.launch(PermissionInspector.openAccessibilitySettingsIntent())
                                        }
                                        PermissionKind.DEFAULT_DIALER -> {
                                            val intent = PermissionInspector.createDefaultDialerRoleIntent(context)
                                            if (intent != null && context is Activity) {
                                                roleLauncher.launch(intent)
                                            } else {
                                                settingsLauncher.launch(PermissionInspector.openAppSettingsIntent(context))
                                            }
                                        }
                                    }
                                } catch (_: Exception) {
                                    try {
                                        settingsLauncher.launch(PermissionInspector.openAppSettingsIntent(context))
                                    } catch (_: Exception) {
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (perm.isGranted) CyanGlow.copy(alpha = 0.2f) else CyanGlow,
                                contentColor = if (perm.isGranted) FrostWhite else NavyDeep
                            ),
                            modifier = Modifier.testTag("change_permission_${perm.id}")
                        ) {
                            Text(if (perm.isGranted) "Change" else "Turn On")
                        }
                    }
                }
            }
        }
    }
}
