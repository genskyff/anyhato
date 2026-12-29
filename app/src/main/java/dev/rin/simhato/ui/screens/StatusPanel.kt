package dev.rin.simhato.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.ForwardingSummary
import dev.rin.simhato.forward.Status
import dev.rin.simhato.ui.Action
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.onWarnContainer
import dev.rin.simhato.ui.theme.warnContainer
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun StatusPanel(
    state: HomeState,
    summary: ForwardingSummary,
    toggle: () -> Unit,
    grant: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val status = summary.status
    val interrupted = status == Status.INTERRUPTED
    val running = status == Status.RUNNING
    val title = stringResource(summary.title)
    val subtitle = stringResource(summary.detail)
    val icon =
        when (status) {
            Status.SETUP -> CoreR.drawable.ic_tune
            Status.GRANT -> R.drawable.ic_shield_lock
            Status.RUNNING -> CoreR.drawable.ic_check_circle_fill
            Status.STOPPED -> R.drawable.ic_pause_circle
            Status.INTERRUPTED -> R.drawable.ic_warning_fill
        }
    val background by
        animateColorAsState(
            when {
                interrupted -> warnContainer
                running -> c.primaryContainer
                else -> c.surfaceContainerHigh
            },
        )
    val ink =
        when {
            interrupted -> onWarnContainer
            running -> c.onPrimaryContainer
            else -> c.onSurface
        }
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(background, RoundedCornerShape(28.dp))
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Symbol(icon, 28, ink)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.title, color = ink)
                Text(
                    subtitle,
                    style = Type.shortText,
                    color = if (running || interrupted) ink else c.onSurfaceVariant,
                )
            }
            ForwardSwitch(
                state.enabled,
                status != Status.SETUP && status != Status.GRANT,
                interrupted,
                toggle,
            )
        }
        if (
            interrupted ||
                (status == Status.STOPPED &&
                    state.agreed &&
                    state.sources.none { it.state.agreed && it.state.granted })
        ) {
            Action(
                stringResource(CoreR.string.allow),
                grant,
                Modifier.align(Alignment.End).padding(top = 12.dp),
                if (interrupted) onWarnContainer else warnContainer,
                if (interrupted) warnContainer else onWarnContainer,
            )
        }
    }
}
