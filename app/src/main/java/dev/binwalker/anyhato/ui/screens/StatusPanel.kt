package dev.binwalker.anyhato.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.ForwardingSummary
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.theme.Type

@Composable
internal fun StatusPanel(
    summary: ForwardingSummary,
    toggle: () -> Unit,
    grant: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val running = summary.running
    val title = stringResource(summary.title)
    val subtitle = stringResource(summary.detail)
    val icon = if (running) CoreR.drawable.ic_check_circle_fill else R.drawable.ic_pause_circle
    val background by
        animateColorAsState(if (running) c.primaryContainer else c.surfaceContainerHigh)
    val ink = if (running) c.onPrimaryContainer else c.onSurface
    val needsAccess = summary.issue == CoreR.string.missing_access
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(background, RoundedCornerShape(28.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Symbol(icon, 28, ink)
        val label = Modifier.weight(1f)
        Column(
            if (needsAccess)
                label.clickable(onClickLabel = stringResource(CoreR.string.allow), onClick = grant)
            else label,
        ) {
            Text(title, style = Type.title, color = ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val color =
                    when {
                        needsAccess -> c.primary
                        running -> ink
                        else -> c.onSurfaceVariant
                    }
                Text(
                    subtitle,
                    Modifier.weight(1f, fill = false),
                    style = Type.shortText,
                    color = color,
                )
                if (needsAccess) Symbol(CoreR.drawable.ic_chevron_right, 18, color)
            }
        }
        ForwardSwitch(running, summary.canToggle, toggle)
    }
}
