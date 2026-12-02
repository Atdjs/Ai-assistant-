package com.example.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.util.Log
import android.view.KeyEvent
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import kotlin.coroutines.resume

data class ContactMatch(
    val name: String,
    val phoneNumber: String
)

data class ToolExecutionResult(
    val success: Boolean,
    val statusCode: String,
    val message: String,
    val data: Map<String, String> = emptyMap()
)

class DeviceToolsExecutor(private val context: Context) {
    companion object {
        private const val TAG = "DeviceToolsExecutor"
    }

    fun lookupContacts(query: String): Pair<Boolean, List<ContactMatch>> {
        if (!PermissionInspector.isGranted(context, Manifest.permission.READ_CONTACTS)) {
            return false to emptyList()
        }
        val matches = mutableListOf<ContactMatch>()
        val seen = mutableSetOf<String>()
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        val args = arrayOf("%$query%", "%$query%")

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < 12) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    val norm = num.replace(Regex("[^+0-9]"), "")
                    val dedupeKey = "${name.lowercase()}|$norm"
                    if (name.isNotBlank() && num.isNotBlank() && seen.add(dedupeKey)) {
                        matches.add(ContactMatch(name, num))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query contacts", e)
        }
        return true to matches
    }

    @SuppressLint("MissingPermission")
    fun placeCall(phoneNumber: String): ToolExecutionResult {
        val clean = phoneNumber.trim()
        if (clean.isBlank()) {
            return ToolExecutionResult(false, "invalid_number", "Phone number is empty.")
        }
        val uri = Uri.fromParts("tel", clean, null)
        return if (PermissionInspector.isGranted(context, Manifest.permission.CALL_PHONE)) {
            try {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ToolExecutionResult(true, "executed", "Dialing $clean now.")
            } catch (e: Exception) {
                Log.e(TAG, "ACTION_CALL failed", e)
                ToolExecutionResult(false, "failed", e.localizedMessage ?: "Failed to place call.")
            }
        } else {
            try {
                val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ToolExecutionResult(
                    true,
                    "opened_dialer",
                    "CALL_PHONE permission is off, so I opened your dialer with $clean ready to call."
                )
            } catch (e: Exception) {
                ToolExecutionResult(
                    false,
                    "permission_denied",
                    "Phone call permission is denied and dialer could not be opened."
                )
            }
        }
    }

    fun sendSmsOrWhatsApp(
        phoneNumber: String,
        message: String,
        channel: String
    ): ToolExecutionResult {
        val cleanNumber = phoneNumber.trim()
        if (cleanNumber.isBlank() || message.isBlank()) {
            return ToolExecutionResult(false, "invalid_input", "Phone number and message cannot be empty.")
        }

        if (channel.equals("whatsapp", ignoreCase = true)) {
            return openWhatsAppPrefilled(cleanNumber, message)
        }

        return if (PermissionInspector.isGranted(context, Manifest.permission.SEND_SMS)) {
            try {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                if (smsManager == null) {
                    return openSmsComposerFallback(cleanNumber, message)
                }
                val parts = smsManager.divideMessage(message)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(cleanNumber, null, message, null, null)
                }
                ToolExecutionResult(true, "executed", "SMS sent to $cleanNumber.")
            } catch (e: Exception) {
                Log.e(TAG, "Direct SMS failed", e)
                ToolExecutionResult(false, "failed", e.localizedMessage ?: "Failed to send SMS.")
            }
        } else {
            openSmsComposerFallback(cleanNumber, message)
        }
    }

    private fun openSmsComposerFallback(phoneNumber: String, message: String): ToolExecutionResult {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(
                true,
                "opened_composer",
                "SEND_SMS permission is off, so I opened your SMS app pre-filled to $phoneNumber ready for you to tap send."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                false,
                "permission_denied",
                "SMS permission is denied and no SMS composer app was found."
            )
        }
    }

    private fun openWhatsAppPrefilled(phoneNumber: String, message: String): ToolExecutionResult {
        val digitsOnly = phoneNumber.replace(Regex("[^0-9]"), "")
        val encodedText = URLEncoder.encode(message, "UTF-8")
        val waUri = if (digitsOnly.isNotBlank()) {
            Uri.parse("https://wa.me/$digitsOnly?text=$encodedText")
        } else {
            Uri.parse("https://wa.me/?text=$encodedText")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(
                true,
                "opened_whatsapp",
                "Opened WhatsApp with your message ready for $phoneNumber to send."
            )
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp intent failed", e)
            ToolExecutionResult(
                false,
                "failed",
                "Could not open WhatsApp. Make sure WhatsApp is installed."
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getOneShotLocationLink(): ToolExecutionResult {
        if (!PermissionInspector.hasLocation(context)) {
            return ToolExecutionResult(
                false,
                "permission_denied",
                "Location permission is denied. Enable Location in the Permissions tab first."
            )
        }

        val client = LocationServices.getFusedLocationProviderClient(context)
        val location = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val cts = CancellationTokenSource()
                    cont.invokeOnCancellation { cts.cancel() }
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (loc != null) {
                                cont.resume(loc)
                            } else {
                                client.lastLocation
                                    .addOnSuccessListener { last -> cont.resume(last) }
                                    .addOnFailureListener { cont.resume(null) }
                            }
                        }
                        .addOnFailureListener {
                            client.lastLocation
                                .addOnSuccessListener { last -> cont.resume(last) }
                                .addOnFailureListener { cont.resume(null) }
                        }
                } catch (e: Exception) {
                    Log.e(TAG, "Location client error", e)
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

        return if (location != null) {
            val lat = String.format(java.util.Locale.US, "%.6f", location.latitude)
            val lng = String.format(java.util.Locale.US, "%.6f", location.longitude)
            val mapUrl = "https://maps.google.com/?q=$lat,$lng"
            ToolExecutionResult(
                true,
                "executed",
                "Fetched current location.",
                mapOf("latitude" to lat, "longitude" to lng, "map_link" to mapUrl)
            )
        } else {
            ToolExecutionResult(
                false,
                "location_unavailable",
                "Could not obtain a GPS or network location fix right now. Make sure device Location is turned on."
            )
        }
    }

    fun openInstalledApp(appName: String): ToolExecutionResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val target = appName.trim().lowercase()
        val exact = apps.firstOrNull {
            it.loadLabel(pm).toString().trim().lowercase() == target
        }
        val partial = exact ?: apps.firstOrNull {
            it.loadLabel(pm).toString().trim().lowercase().contains(target)
        }

        if (partial == null) {
            return ToolExecutionResult(
                false,
                "not_found",
                "Could not find an installed app matching '$appName'."
            )
        }

        val pkg = partial.activityInfo.packageName
        val label = partial.loadLabel(pm).toString()
        val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ToolExecutionResult(false, "failed", "$label cannot be launched.")

        return try {
            context.startActivity(launchIntent)
            ToolExecutionResult(true, "executed", "Opened $label.")
        } catch (e: Exception) {
            ToolExecutionResult(false, "failed", e.localizedMessage ?: "Failed to launch $label.")
        }
    }

    fun playOnYouTube(query: String): ToolExecutionResult {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val ytUrl = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        return try {
            val ytIntent = Intent(Intent.ACTION_VIEW, ytUrl).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
            } else {
                val browserIntent = Intent(Intent.ACTION_VIEW, ytUrl).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            }
            ToolExecutionResult(true, "executed", "Opened YouTube search for '$query'.")
        } catch (e: Exception) {
            ToolExecutionResult(false, "failed", e.localizedMessage ?: "Failed to open YouTube.")
        }
    }

    fun setFlashlight(enabled: Boolean): ToolExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ToolExecutionResult(false, "unavailable", "Camera manager unavailable.")
        return try {
            val torchCameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (torchCameraId == null) {
                ToolExecutionResult(false, "unavailable", "This device has no camera flashlight.")
            } else {
                cm.setTorchMode(torchCameraId, enabled)
                ToolExecutionResult(
                    true,
                    "executed",
                    if (enabled) "Flashlight turned on." else "Flashlight turned off."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight error", e)
            ToolExecutionResult(false, "failed", e.localizedMessage ?: "Could not control flashlight.")
        }
    }

    fun adjustVolume(stream: String, action: String, levelPercent: Int?): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ToolExecutionResult(false, "unavailable", "Audio manager unavailable.")
        val streamType = when (stream.lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        return try {
            when (action.lowercase()) {
                "up" -> am.adjustStreamVolume(
                    streamType,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                "down" -> am.adjustStreamVolume(
                    streamType,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                "mute" -> am.adjustStreamVolume(
                    streamType,
                    AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                "set" -> {
                    val max = am.getStreamMaxVolume(streamType)
                    val pct = (levelPercent ?: 50).coerceIn(0, 100)
                    val target = ((pct / 100f) * max).toInt().coerceIn(0, max)
                    am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
                }
            }
            val current = am.getStreamVolume(streamType)
            val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
            val pctNow = (current * 100) / max
            ToolExecutionResult(true, "executed", "$stream volume is now $pctNow%.")
        } catch (e: SecurityException) {
            ToolExecutionResult(
                false,
                "permission_denied",
                "Do Not Disturb access is blocking ringer volume changes."
            )
        } catch (e: Exception) {
            ToolExecutionResult(false, "failed", e.localizedMessage ?: "Failed to adjust volume.")
        }
    }

    fun controlMedia(command: String): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ToolExecutionResult(false, "unavailable", "Audio manager unavailable.")
        val keyCode = when (command.lowercase()) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            val eventTime = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
            ToolExecutionResult(true, "executed", "Sent media command: $command.")
        } catch (e: Exception) {
            ToolExecutionResult(false, "failed", e.localizedMessage ?: "Media control failed.")
        }
    }
}
