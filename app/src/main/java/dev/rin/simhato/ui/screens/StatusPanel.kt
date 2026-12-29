package dev.rin.simhato.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.forward.Status
import dev.rin.simhato.ui.Action
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.onWarnContainer
import dev.rin.simhato.ui.theme.warnContainer
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun StatusPanel(state: HomeState, toggle: () -> Unit, grant: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val status = state.status
    val interrupted = status == Status.INTERRUPTED
    val running = status == Status.RUNNING
    val title = stringResource(state.summary.title)
    val subtitle = stringResource(state.summary.detail)
    val icon =
        when (status) {
            Status.SETUP -> R.drawable.ic_tune
            Status.GRANT -> R.drawable.ic_shield_lock
            Status.RUNNING -> R.drawable.ic_check_circle_fill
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
        if (interrupted || (status == Status.STOPPED && !state.access.sms)) {
            Action(
                stringResource(R.string.allow),
                grant,
                Modifier.align(Alignment.End).padding(top = 12.dp),
                if (interrupted) onWarnContainer else warnContainer,
                if (interrupted) warnContainer else onWarnContainer,
            )
        }
    }
}

@Composable
internal fun ForwardSwitch(
    checked: Boolean,
    enabled: Boolean,
    warning: Boolean,
    toggle: () -> Unit,
    label: String = stringResource(R.string.forwarding),
) {
    val c = MaterialTheme.colorScheme
    val ink =
        when {
            !enabled -> c.onSurfaceVariant
            warning -> onWarnContainer
            else -> c.primary
        }
    val size by animateDpAsState(if (checked) 24.dp else 16.dp)
    val x by animateDpAsState(if (checked) 24.dp else 8.dp)
    Box(
        Modifier.size(52.dp, 48.dp)
            .alpha(if (enabled) 1f else .42f)
            .semantics { contentDescription = label }
            .then(
                if (enabled) Modifier.toggleable(checked, role = Role.Switch) { toggle() }
                // 禁用的 toggleable 仍会拦截点击，由外层设置行说明原因。
                else
                    Modifier.semantics(mergeDescendants = true) {
                        role = Role.Switch
                        toggleableState = ToggleableState(checked)
                        disabled()
                    },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val track =
            if (checked) Modifier.background(ink, CircleShape)
            else
                Modifier.background(c.surfaceContainerHighest, CircleShape)
                    .border(2.dp, c.outline, CircleShape)
        Box(Modifier.size(52.dp, 32.dp).then(track), contentAlignment = Alignment.CenterStart) {
            val fill =
                when {
                    !checked -> c.outline
                    !enabled -> c.surface
                    warning -> warnContainer
                    else -> c.onPrimary
                }
            Box(
                Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }
                    .size(size)
                    .background(fill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Symbol(R.drawable.ic_check, 16, ink)
            }
        }
    }
}
