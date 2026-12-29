package dev.rin.simhato.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
import dev.rin.simhato.core.R
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.onWarnContainer
import dev.rin.simhato.ui.theme.warnContainer

@Composable
fun ForwardSwitch(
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
