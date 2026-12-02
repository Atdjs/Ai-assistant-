package com.example.services

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveCallUiState(
    val hasCall: Boolean = false,
    val callerLabel: String = "",
    val stateLabel: String = "IDLE",
    val isRinging: Boolean = false,
    val isSpeakerOn: Boolean = false
)

object CallManager {
    private var inCallService: InCallService? = null
    private var currentCall: Call? = null

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            refreshState(call)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            refreshState(call)
        }
    }

    fun attachService(service: InCallService) {
        inCallService = service
    }

    fun detachService() {
        inCallService = null
        currentCall?.unregisterCallback(callCallback)
        currentCall = null
        _callState.value = ActiveCallUiState()
    }

    fun onCallAdded(call: Call) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)
        refreshState(call)
    }

    fun onCallRemoved(call: Call) {
        if (currentCall == call) {
            call.unregisterCallback(callCallback)
            currentCall = null
            _callState.value = ActiveCallUiState()
        }
    }

    fun onAudioStateChanged(audioState: CallAudioState?) {
        val speaker = audioState?.route == CallAudioState.ROUTE_SPEAKER
        _callState.value = _callState.value.copy(isSpeakerOn = speaker)
    }

    fun answer(): Boolean {
        val call = currentCall ?: return false
        return try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun reject(): Boolean {
        val call = currentCall ?: return false
        return try {
            call.reject(false, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun endCall(): Boolean {
        val call = currentCall ?: return false
        return try {
            if (call.state == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setSpeaker(enabled: Boolean): Boolean {
        val service = inCallService ?: return false
        return try {
            val route = if (enabled) {
                CallAudioState.ROUTE_SPEAKER
            } else {
                CallAudioState.ROUTE_WIRED_OR_EARPIECE
            }
            service.setAudioRoute(route)
            _callState.value = _callState.value.copy(isSpeakerOn = enabled)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun refreshState(call: Call) {
        val handle = call.details?.handle?.schemeSpecificPart
        val callerName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
        val label = callerName ?: handle ?: "Unknown Caller"
        val stateName = when (call.state) {
            Call.STATE_RINGING -> "RINGING"
            Call.STATE_DIALING -> "DIALING"
            Call.STATE_CONNECTING -> "CONNECTING"
            Call.STATE_ACTIVE -> "ACTIVE"
            Call.STATE_HOLDING -> "ON HOLD"
            Call.STATE_DISCONNECTED -> "DISCONNECTED"
            else -> "CONNECTING"
        }
        val speaker = inCallService?.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
        _callState.value = ActiveCallUiState(
            hasCall = call.state != Call.STATE_DISCONNECTED,
            callerLabel = label,
            stateLabel = stateName,
            isRinging = call.state == Call.STATE_RINGING,
            isSpeakerOn = speaker
        )
    }
}
