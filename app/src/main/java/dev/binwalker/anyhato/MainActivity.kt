package dev.binwalker.anyhato

import android.os.Bundle
import android.view.View
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.binwalker.anyhato.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        setContent { AppTheme { AnyHatoApp() } }
    }

    override fun onTopResumedActivityChanged(isTopResumed: Boolean) {
        super.onTopResumedActivityChanged(isTopResumed)
        // Recents can show live windows, including dialogs, before the activity pauses
        for (root in WindowInspector.getGlobalWindowViews()) {
            val content = root.findViewById<View>(android.R.id.content) ?: root
            content.alpha = if (isTopResumed) 1f else 0f
        }
    }
}
