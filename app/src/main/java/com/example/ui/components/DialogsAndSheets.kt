package com.example.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.ConfirmationRequest
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMid
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce

@Composable
fun ActionConfirmationDialog(
    request: ConfirmationRequest,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val isDestructive = request.actionType == "DELETE"
    val accent = if (isDestructive) RedAlert else AmberWarn

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = NavyMid,
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Confirmation Required",
                tint = accent,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = request.title,
                style = MaterialTheme.typography.titleLarge,
                color = FrostWhite
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = SlateIce
                )
                if (request.actionType != "DELETE") {
                    Text(
                        text = "Tap below or say \"Yes\" / \"No\" to confirm.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanGlow
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) RedAlert else CyanGlow,
                    contentColor = if (isDestructive) FrostWhite else NavyDeep
                ),
                modifier = Modifier.testTag("confirm_action_button")
            ) {
                Text(request.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_action_button")
            ) {
                Text("Cancel", color = SlateIce)
            }
        }
    )
}

@Composable
fun AppLockScreen(
    canUseBiometric: Boolean,
    hasPin: Boolean,
    errorMessage: String?,
    onUnlockWithPin: (String) -> Unit,
    onRequestBiometric: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = CyanGlow.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Jarvis Locked",
                        tint = CyanGlow,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Text(
                text = "Jarvis Security Lock",
                style = MaterialTheme.typography.headlineMedium,
                color = FrostWhite
            )
            Text(
                text = if (hasPin) "Authenticate with fingerprint or enter your PIN" else "Authenticate with biometrics to continue",
                style = MaterialTheme.typography.bodyMedium,
                color = SlateIce
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RedAlert
                )
            }

            if (hasPin) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < enteredPin.length
                        Surface(
                            shape = CircleShape,
                            color = if (filled) CyanGlow else NavyMid,
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                            modifier = Modifier.size(16.dp)
                        ) {}
                    }
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            row.forEach { key ->
                                Surface(
                                    onClick = {
                                        when (key) {
                                            "DEL" -> if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                            }
                                            "BIO" -> if (canUseBiometric) onRequestBiometric()
                                            else -> {
                                                if (enteredPin.length < 6) {
                                                    val next = enteredPin + key
                                                    enteredPin = next
                                                    if (next.length >= 4) {
                                                        onUnlockWithPin(next)
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = NavyMid,
                                    border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.25f)),
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (key) {
                                            "DEL" -> Icon(
                                                Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Delete digit",
                                                tint = SlateIce
                                            )
                                            "BIO" -> Icon(
                                                Icons.Filled.Fingerprint,
                                                contentDescription = "Use Fingerprint",
                                                tint = if (canUseBiometric) CyanGlow else SlateIce.copy(alpha = 0.3f)
                                            )
                                            else -> Text(
                                                text = key,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = FrostWhite
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (canUseBiometric) {
                OutlinedButton(
                    onClick = onRequestBiometric,
                    border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = CyanGlow)
                    Text("  Use Fingerprint", color = CyanGlow)
                }
            }
        }
    }
}

@Composable
fun SetPinDialog(
    onSavePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyMid,
        title = { Text("Configure Security PIN", color = FrostWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Set a 4 to 6 digit PIN as fallback for App Lock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateIce
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    label = { Text("Enter PIN (4-6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length < 4 -> error = "PIN must be at least 4 digits."
                        pin != confirmPin -> error = "PINs do not match."
                        else -> onSavePin(pin)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyDeep)
            ) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SlateIce)
            }
        }
    )
}
