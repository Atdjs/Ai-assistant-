package com.example.services

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMid
import com.example.ui.theme.RedAlert

class IncomingCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                val callState by CallManager.callState.collectAsStateWithLifecycle()

                LaunchedEffect(callState.hasCall) {
                    if (!callState.hasCall) {
                        finish()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(NavyDeep, NavyMid, NavyDeep))
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "JARVIS TELECOM",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanGlow
                        )
                        Surface(
                            shape = CircleShape,
                            color = CyanGlow.copy(alpha = 0.14f),
                            modifier = Modifier.size(112.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "Active Call",
                                    tint = CyanGlow,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Text(
                            text = callState.callerLabel.ifBlank { "Connecting..." },
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = callState.stateLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CyanGlow
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        if (callState.isRinging) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { CallManager.reject() },
                                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                ) {
                                    Icon(Icons.Filled.CallEnd, contentDescription = "Reject")
                                    Text("  Reject")
                                }
                                Button(
                                    onClick = { CallManager.answer() },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldActive),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Answer")
                                    Text("  Answer")
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { CallManager.setSpeaker(!callState.isSpeakerOn) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.VolumeUp,
                                        contentDescription = "Speaker",
                                        tint = if (callState.isSpeakerOn) CyanGlow else Color.White
                                    )
                                    Text(
                                        text = if (callState.isSpeakerOn) "  Speaker On" else "  Speaker Off",
                                        color = if (callState.isSpeakerOn) CyanGlow else Color.White
                                    )
                                }
                                Button(
                                    onClick = { CallManager.endCall() },
                                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                ) {
                                    Icon(Icons.Filled.CallEnd, contentDescription = "End Call")
                                    Text("  End Call")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
