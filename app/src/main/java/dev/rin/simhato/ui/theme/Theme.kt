package dev.rin.simhato.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light =
    lightColorScheme(
        primary = Color(0xFF5148DA),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE8E6FF),
        onPrimaryContainer = Color(0xFF4439C5),
        background = Color(0xFFF6F7FB),
        onBackground = Color(0xFF191B2C),
        surface = Color.White,
        onSurface = Color(0xFF191B2C),
        onSurfaceVariant = Color(0xFF60647B),
        outlineVariant = Color(0xFFDFE1EB),
    )

private val dark =
    darkColorScheme(
        primary = Color(0xFFBCB7FF),
        onPrimary = Color(0xFF221975),
        primaryContainer = Color(0xFF393377),
        onPrimaryContainer = Color(0xFFE4E1FF),
        background = Color(0xFF11121A),
        onBackground = Color(0xFFEEEFF8),
        surface = Color(0xFF20222F),
        onSurface = Color(0xFFEEEFF8),
        onSurfaceVariant = Color(0xFFB2B6CA),
        outlineVariant = Color(0xFF383B4F),
    )

@Composable
internal fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
