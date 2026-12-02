package com.example.services

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenCaptureResult(
    val success: Boolean,
    val packageName: String = "",
    val textContent: String = "",
    val reason: String = ""
)

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: JarvisAccessibilityService? = null

        private val _isScreenReading = MutableStateFlow(false)
        val isScreenReading: StateFlow<Boolean> = _isScreenReading.asStateFlow()

        private val sensitivePackageHints = listOf(
            "bank", "upi", "paytm", "phonepe", "paisa", "gpay", "bhim", "paypal",
            "sbi", "hdfc", "icici", "axis", "kotak", "chase", "wellsfargo",
            "bankofamerica", "citibank", "hsbc", "barclays", "revolut",
            "wallet", "authenticator", "bitwarden", "1password", "lastpass",
            "dashlane", "keepass", "zerodha", "groww", "coinbase", "binance"
        )

        fun isConnected(): Boolean = instance != null

        fun captureScreenOnDemand(
            isPaused: Boolean,
            skipBankingApps: Boolean
        ): ScreenCaptureResult {
            if (isPaused) {
                return ScreenCaptureResult(
                    success = false,
                    reason = "Jarvis is paused. Resume Jarvis before using Screen Help."
                )
            }
            val service = instance ?: return ScreenCaptureResult(
                success = false,
                reason = "Screen Help accessibility service is currently turned off. Enable it in the Permissions tab."
            )

            _isScreenReading.value = true
            return try {
                val root = service.rootInActiveWindow ?: return ScreenCaptureResult(
                    success = false,
                    reason = "No active window is currently readable."
                )
                val pkg = root.packageName?.toString().orEmpty()
                if (skipBankingApps && isSensitiveApp(pkg)) {
                    return ScreenCaptureResult(
                        success = false,
                        packageName = pkg,
                        reason = "Skipped for your privacy: '$pkg' is protected as a banking, payment, or credential app."
                    )
                }

                val collected = mutableListOf<String>()
                var skippedPasswordCount = 0
                collectVisibleText(root, collected, maxItems = 60) {
                    skippedPasswordCount++
                }

                val summary = collected
                    .distinct()
                    .joinToString("\n")
                    .take(3000)

                if (summary.isBlank()) {
                    ScreenCaptureResult(
                        success = false,
                        packageName = pkg,
                        reason = if (skippedPasswordCount > 0) {
                            "Only password or protected fields were detected, so nothing was read."
                        } else {
                            "No readable non-sensitive text found on the current screen."
                        }
                    )
                } else {
                    ScreenCaptureResult(
                        success = true,
                        packageName = pkg,
                        textContent = summary
                    )
                }
            } finally {
                _isScreenReading.value = false
            }
        }

        private fun isSensitiveApp(packageName: String): Boolean {
            val lower = packageName.lowercase()
            if (lower.contains("packageinstaller") || lower.contains("settings.biometrics")) return true
            return sensitivePackageHints.any { hint -> lower.contains(hint) }
        }

        private fun collectVisibleText(
            node: AccessibilityNodeInfo?,
            out: MutableList<String>,
            maxItems: Int,
            onPasswordSkipped: () -> Unit
        ) {
            if (node == null || out.size >= maxItems) return

            // Strictly skip password fields and obscured sensitive inputs
            if (node.isPassword) {
                onPasswordSkipped()
                return
            }

            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            if (viewId.contains("password") || viewId.contains("pin") || viewId.contains("otp") || viewId.contains("cvv")) {
                onPasswordSkipped()
                return
            }

            val text = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()
            if (!text.isNullOrBlank() && text.length <= 400) {
                out.add(text)
            } else if (!desc.isNullOrBlank() && desc.length <= 200) {
                out.add(desc)
            }

            for (i in 0 until node.childCount) {
                if (out.size >= maxItems) break
                val child = node.getChild(i)
                collectVisibleText(child, out, maxItems, onPasswordSkipped)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally NO passive background reading!
        // Screen content is captured strictly on demand when the user asks.
    }

    override fun onInterrupt() {
        _isScreenReading.value = false
    }

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        _isScreenReading.value = false
        super.onDestroy()
    }
}
