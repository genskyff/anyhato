package dev.rin.simhato.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.ui.theme.simColors

@Composable
internal fun Symbol(
    @DrawableRes id: Int,
    size: Int = 24,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    description: String? = null,
) {
    Icon(painterResource(id), description, Modifier.size(size.dp), tint)
}

@Composable
internal fun SymbolButton(
    @DrawableRes id: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(id, tint = tint, description = label)
    }
}

@Composable
internal fun PageBar(
    title: String,
    onBack: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SymbolButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack)
        Text(title, modifier = Modifier.weight(1f), style = Type.title)
        action?.invoke()
    }
}

@Composable
internal fun Action(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.primary,
    foreground: Color = MaterialTheme.colorScheme.onPrimary,
    outlined: Boolean = false,
    large: Boolean = false,
) {
    Box(
        modifier
            .clip(CircleShape)
            .background(background)
            .then(if (outlined) Modifier.border(1.dp, foreground, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = if (large) 56.dp else 40.dp)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = if (large) Type.heading else Type.label, color = foreground)
    }
}

@Composable
internal fun SimTag(slot: Int?) {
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
