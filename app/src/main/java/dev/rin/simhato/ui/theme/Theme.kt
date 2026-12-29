package dev.rin.simhato.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import dev.rin.simhato.R

private val light =
    lightColorScheme(
        primary = Color(0xFF4A6077),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE3EE),
        onPrimaryContainer = Color(0xFF294055),
        secondary = Color(0xFF585F68),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9DDE5),
        onSecondaryContainer = Color(0xFF2E353E),
        tertiary = Color(0xFF675A6D),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEEDDF4),
        onTertiaryContainer = Color(0xFF4E4255),
        surface = Color(0xFFFBF9FA),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F3F5),
        surfaceContainer = Color(0xFFEFEDEF),
        surfaceContainerHigh = Color(0xFFE9E8E9),
        surfaceContainerHighest = Color(0xFFE4E2E4),
        onSurface = Color(0xFF1B1C1D),
        onSurfaceVariant = Color(0xFF44474C),
        outline = Color(0xFF74777C),
        outlineVariant = Color(0xFFC4C6CC),
        error = Color(0xFFA93C2F),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFE5E1),
        onErrorContainer = Color(0xFF73261C),
        inverseSurface = Color(0xFF303032),
        inverseOnSurface = Color(0xFFF2F0F2),
        inversePrimary = Color(0xFFB2C9E3),
        scrim = Color(0xFF000000),
        background = Color(0xFFFBF9FA),
        onBackground = Color(0xFF1B1C1D),
    )

private val dark =
    darkColorScheme(
        primary = Color(0xFFB2C9E3),
        onPrimary = Color(0xFF1B3247),
        primaryContainer = Color(0xFF34414F),
        onPrimaryContainer = Color(0xFFDFE6F1),
        secondary = Color(0xFFC0C7D1),
        onSecondary = Color(0xFF2A3139),
        secondaryContainer = Color(0xFF444950),
        onSecondaryContainer = Color(0xFFDFE6F1),
        tertiary = Color(0xFFD1C1D8),
        onTertiary = Color(0xFF372C3E),
        tertiaryContainer = Color(0xFF4E4255),
        onTertiaryContainer = Color(0xFFEEDDF4),
        surface = Color(0xFF121315),
        surfaceContainerLowest = Color(0xFF0D0E10),
        surfaceContainerLow = Color(0xFF1B1C1D),
        surfaceContainer = Color(0xFF1F2021),
        surfaceContainerHigh = Color(0xFF292A2B),
        surfaceContainerHighest = Color(0xFF343536),
        onSurface = Color(0xFFE4E2E4),
        onSurfaceVariant = Color(0xFFC4C6CC),
        outline = Color(0xFF8E9196),
        outlineVariant = Color(0xFF44474C),
        error = Color(0xFFFFB4A8),
        onError = Color(0xFF650A05),
        errorContainer = Color(0xFF4A302C),
        onErrorContainer = Color(0xFFFFDAD5),
        inverseSurface = Color(0xFFE4E2E4),
        inverseOnSurface = Color(0xFF303032),
        inversePrimary = Color(0xFF4A6077),
        scrim = Color(0xFF000000),
        background = Color(0xFF121315),
        onBackground = Color(0xFFE4E2E4),
    )

private val ColorScheme.darkSurface
    get() = surface.luminance() < 0.5f

internal val ColorScheme.success
    get() = if (darkSurface) Color(0xFFA5D2A6) else Color(0xFF426A46)
internal val ColorScheme.warn
    get() = if (darkSurface) Color(0xFFFBBB58) else Color(0xFF845800)
internal val warnContainer = Color(0xFFFFC56D)
internal val onWarnContainer = Color(0xFF332000)

private val lightSims =
    listOf(
        Color(0xFFDAE3F1) to Color(0xFF3E4852),
        Color(0xFFEDDEEF) to Color(0xFF4E4351),
        Color(0xFFD3E6E5) to Color(0xFF394A49),
    )
private val darkSims =
    listOf(
        Color(0xFF3C4550) to Color(0xFFD7E0EE),
        Color(0xFF4B414E) to Color(0xFFEADBEC),
        Color(0xFF374847) to Color(0xFFD1E3E2),
    )

internal fun ColorScheme.simColors(number: Int?): Pair<Color, Color> =
    if (number == null) surfaceContainerHigh to onSurfaceVariant
    else (if (darkSurface) darkSims else lightSims)[(number - 1) % 3]

private fun sans(weight: Int, size: Int, round: Float = 0f) =
    Font(
        R.font.google_sans_flex,
        weight = FontWeight(weight),
        variationSettings =
            FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("opsz", size.toFloat()),
                FontVariation.Setting("ROND", round),
            ),
    )

internal object Type {
    private fun family(size: Int) = FontFamily(sans(400, size), sans(500, size))

    private val tight =
        LineHeightStyle(
            LineHeightStyle.Alignment.Center,
            LineHeightStyle.Trim.Both,
            LineHeightStyle.Mode.Tight,
        )
    val body =
        TextStyle(
            fontFamily = family(14),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            lineHeightStyle =
                LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    val paragraph = body.copy(lineHeight = 22.sp, lineBreak = LineBreak.Paragraph)
    val shortText = body.copy(lineBreak = LineBreak.Heading)
    val description =
        body.copy(lineBreak = LineBreak.Heading.copy(strategy = LineBreak.Strategy.HighQuality))
    val label = body.copy(fontWeight = FontWeight.Medium)
    val title =
        label.copy(
            fontFamily = family(22),
            fontSize = 22.sp,
            lineHeight = 28.sp,
            lineBreak = LineBreak.Heading,
            lineHeightStyle = tight,
        )
    val brand =
        title.copy(fontFamily = FontFamily(sans(600, 22, 100f)), fontWeight = FontWeight.SemiBold)
    val row = body.copy(fontFamily = family(16), fontSize = 16.sp, lineHeight = 24.sp)
    val heading = row.copy(fontWeight = FontWeight.Medium)
    val note =
        body.copy(
            fontFamily = family(12),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            lineHeightStyle = tight,
        )
    val hint =
        note.copy(
            lineHeight = 18.sp,
            lineBreak = description.lineBreak,
            lineHeightStyle = body.lineHeightStyle,
        )
    val caption = note.copy(fontWeight = FontWeight.Medium)
}

internal val TextStyle.digits
    get() = copy(fontFeatureSettings = "tnum")

@Composable
internal fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, content = content)
}
