package com.example.tools

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.services.JarvisAccessibilityService

enum class PermissionKind {
    RUNTIME,
    OVERLAY,
    EXACT_ALARM,
    ACCESSIBILITY,
    DEFAULT_DIALER
}

data class JarvisPermissionInfo(
    val id: String,
    val title: String,
    val description: String,
    val isGranted: Boolean,
    val kind: PermissionKind,
    val manifestPermissions: List<String> = emptyList()
)

object PermissionInspector {

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasLocation(context: Context): Boolean {
        return isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        return alarmManager?.canScheduleExactAlarms() ?: false
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isAccessibilityEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        val expectedComponent = "${context.packageName}/${JarvisAccessibilityService::class.java.name}"
        val shortComponent = "${context.packageName}/.services.JarvisAccessibilityService"
        return enabledServices.any { info ->
            val id = info.id
            id.equals(expectedComponent, ignoreCase = true) ||
                id.equals(shortComponent, ignoreCase = true) ||
                id.contains("JarvisAccessibilityService", ignoreCase = true)
        }
    }

    fun isDefaultDialer(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            telecom?.defaultDialerPackage == context.packageName
        }
    }

    fun inspectAll(context: Context): List<JarvisPermissionInfo> {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val list = mutableListOf(
            JarvisPermissionInfo(
                id = "mic",
                title = "Microphone",
                description = "Required when you tap the orb or enable \"Hey Jarvis\" on-device wake word detection.",
                isGranted = isGranted(context, Manifest.permission.RECORD_AUDIO),
                kind = PermissionKind.RUNTIME,
                manifestPermissions = listOf(Manifest.permission.RECORD_AUDIO)
            ),
            JarvisPermissionInfo(
                id = "contacts",
                title = "Contacts",
                description = "Lets Jarvis look up phone numbers by name when you ask to call or message someone.",
                isGranted = isGranted(context, Manifest.permission.READ_CONTACTS),
                kind = PermissionKind.RUNTIME,
                manifestPermissions = listOf(Manifest.permission.READ_CONTACTS)
            ),
            JarvisPermissionInfo(
                id = "phone",
                title = "Phone Calls",
                description = "Allows Jarvis to place outgoing calls after you confirm the contact.",
                isGranted = isGranted(context, Manifest.permission.CALL_PHONE),
                kind = PermissionKind.RUNTIME,
                manifestPermissions = listOf(Manifest.permission.CALL_PHONE)
            ),
            JarvisPermissionInfo(
                id = "default_dialer",
                title = "Default Phone App",
                description = "Required by Android to answer, reject, end calls, and toggle speakerphone via voice.",
                isGranted = isDefaultDialer(context),
                kind = PermissionKind.DEFAULT_DIALER
            ),
            JarvisPermissionInfo(
                id = "sms",
                title = "Send SMS",
                description = "Allows Jarvis to send SMS messages or location links directly after your confirmation.",
                isGranted = isGranted(context, Manifest.permission.SEND_SMS),
                kind = PermissionKind.RUNTIME,
                manifestPermissions = listOf(Manifest.permission.SEND_SMS)
            ),
            JarvisPermissionInfo(
                id = "location",
                title = "Location (One-Shot)",
                description = "Used once when you ask to share your current location link. Never tracked in the background.",
                isGranted = hasLocation(context),
                kind = PermissionKind.RUNTIME,
                manifestPermissions = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            ),
            JarvisPermissionInfo(
                id = "alarms",
                title = "Exact Alarms",
                description = "Ensures your alarms, timers, and workout reminders fire right on time and survive device restarts.",
                isGranted = canScheduleExactAlarms(context),
                kind = PermissionKind.EXACT_ALARM
            ),
            JarvisPermissionInfo(
                id = "overlay",
                title = "Floating Orb Overlay",
                description = "Displays the draggable Jarvis Orb over other apps when enabled.",
                isGranted = canDrawOverlays(context),
                kind = PermissionKind.OVERLAY
            ),
            JarvisPermissionInfo(
                id = "accessibility",
                title = "Screen Help (Accessibility)",
                description = "Reads visible screen text ONLY when you explicitly ask for screen help. Always skips passwords and banking apps.",
                isGranted = isAccessibilityEnabled(context),
                kind = PermissionKind.ACCESSIBILITY
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(
                6,
                JarvisPermissionInfo(
                    id = "notifications",
                    title = "Notifications",
                    description = "Shows alarm alerts, active Floating Orb status, and incoming call controls.",
                    isGranted = notificationsGranted,
                    kind = PermissionKind.RUNTIME,
                    manifestPermissions = listOf(Manifest.permission.POST_NOTIFICATIONS)
                )
            )
        }
        return list
    }

    fun openAppSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun openOverlaySettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    fun openExactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        } else {
            openAppSettingsIntent(context)
        }

    fun openAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun createDefaultDialerRoleIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }
}
