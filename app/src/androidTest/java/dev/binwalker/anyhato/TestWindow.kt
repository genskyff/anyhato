package dev.binwalker.anyhato

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry

internal fun ComposeTestRule.awaitInputFocus() {
    fun focused() = WindowInspector.getGlobalWindowViews().any { it.hasWindowFocus() }
    if (runOnIdle(::focused)) return

    // Compose can be idle while the notification shade still owns input focus
    InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
    waitUntil("an app window has input focus", 5000) { runOnUiThread(::focused) }
}
