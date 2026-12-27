package dev.rin.simhato.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light =
    lightColorScheme(
        primary = Color(0xFF4A6077),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE3EE),
        onPrimaryContainer = Color(0xFF294055),
        background = Color(0xFFFBF9FA),
        onBackground = Color(0xFF1B1C1D),
        surface = Color(0xFFFBF9FA),
        onSurface = Color(0xFF1B1C1D),
        onSurfaceVariant = Color(0xFF44474C),
        outlineVariant = Color(0xFFC4C6CC),
    )

private val dark =
    darkColorScheme(
        primary = Color(0xFFB2C9E3),
        onPrimary = Color(0xFF1B3247),
        primaryContainer = Color(0xFF34414F),
        onPrimaryContainer = Color(0xFFDFE6F1),
        background = Color(0xFF121315),
        onBackground = Color(0xFFE4E2E4),
        surface = Color(0xFF121315),
        onSurface = Color(0xFFE4E2E4),
        onSurfaceVariant = Color(0xFFC4C6CC),
        outlineVariant = Color(0xFF44474C),
    )

@Composable
internal fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
