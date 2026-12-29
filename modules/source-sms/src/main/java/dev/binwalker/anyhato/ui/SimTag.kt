package dev.binwalker.anyhato.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits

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

private fun ColorScheme.simColors(number: Int?): Pair<Color, Color> =
    if (number == null) surfaceContainerHigh to onSurfaceVariant
    else (if (surface.luminance() < 0.5f) darkSims else lightSims)[(number - 1) % 3]

@Composable
fun SimTag(slot: Int?) {
    val (background, foreground) = MaterialTheme.colorScheme.simColors(slot)
    val density = LocalDensity.current
    val shape =
        remember(density) {
            val cut = with(density) { 6.dp.toPx() }
            val r = with(density) { 4.dp.toPx() }
            GenericShape { size, _ ->
                val w = size.width
                val h = size.height
                moveTo(cut, 0f)
                lineTo(w - r, 0f)
                quadraticTo(w, 0f, w, r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, cut)
                close()
            }
        }
    Box(
        Modifier.background(background, shape).heightIn(min = 20.dp).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            slot?.let { "SIM $it" } ?: stringResource(R.string.unknown_sim),
            color = foreground,
            style = Type.caption.digits,
            maxLines = 1,
        )
    }
}
