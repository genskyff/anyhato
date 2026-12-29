package dev.binwalker.anyhato.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.ui.theme.Type

@Composable
fun Symbol(
    @DrawableRes id: Int,
    size: Int = 24,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    description: String? = null,
) {
    Icon(painterResource(id), description, Modifier.size(size.dp), tint)
}

@Composable
fun SymbolButton(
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
fun PageBar(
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
fun Action(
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
