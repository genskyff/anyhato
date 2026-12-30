package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.PermissionKind
import dev.binwalker.anyhato.forward.Registry
import dev.binwalker.anyhato.forward.SourceUi
import dev.binwalker.anyhato.ui.Action
import dev.binwalker.anyhato.ui.AppDialog
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits

@Composable
internal fun SetupSteps(
    step: Int,
    ui: SourceUi,
    agreeOnly: Boolean,
    configure: () -> Unit,
    grant: () -> Unit,
    toggle: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = ui.state.source
    val required = source.permissions.filter { it.kind == PermissionKind.REQUIRED }
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    ) {
        Text(stringResource(R.string.first_title), style = Type.heading)
        Text(
            stringResource(R.string.first_description),
            Modifier.padding(top = 4.dp, bottom = 20.dp),
            style = Type.body,
            color = c.onSurfaceVariant,
        )
        SetupStep(
            1,
            step,
            step > 1,
            stringResource(R.string.configure_title),
            stringResource(R.string.configure_hint),
            stringResource(R.string.open_setup),
            configure,
        )
        SetupStep(
            2,
            step,
            ui.state.granted,
            stringResource(R.string.permissions_title),
            if (required.isEmpty()) stringResource(R.string.permissions_hint)
            else required.map { stringResource(it.purpose) }.joinToString("\n"),
            stringResource(R.string.review_scope),
            grant,
        )
        SetupStep(
            3,
            step,
            false,
            stringResource(if (agreeOnly) R.string.consent_source else R.string.enable_title),
            stringResource(if (agreeOnly) R.string.consent_paused else R.string.enable_hint),
            stringResource(if (agreeOnly) CoreR.string.ok else R.string.start),
            toggle,
        )
    }
}

@Composable
private fun SetupStep(
    number: Int,
    step: Int,
    done: Boolean,
    title: String,
    subtitle: String,
    label: String,
    action: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val current = step == number
    val wait = !current && !done
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            val dot =
                when {
                    done -> Modifier.background(c.primaryContainer, CircleShape)
                    current -> Modifier.background(c.primary, CircleShape)
                    else -> Modifier.border(1.dp, c.outline, CircleShape)
                }
            Box(Modifier.size(28.dp).then(dot), contentAlignment = Alignment.Center) {
                if (done) Symbol(CoreR.drawable.ic_check, 20, c.onPrimaryContainer)
                else
                    Text(
                        number.toString(),
                        Modifier.wrapContentSize(unbounded = true),
                        style = Type.label.digits,
                        color = if (current) c.onPrimary else c.onSurfaceVariant,
                    )
            }
            if (number != 3)
                Spacer(
                    Modifier.weight(1f)
                        .padding(vertical = 4.dp)
                        .width(2.dp)
                        .background(if (done) c.primary else c.outlineVariant, CircleShape),
                )
        }
        Column(Modifier.weight(1f).padding(top = 2.dp, bottom = 20.dp)) {
            Text(title, style = Type.heading, color = if (wait) c.onSurfaceVariant else c.onSurface)
            Text(
                subtitle,
                Modifier.padding(top = 2.dp),
                style = Type.body,
                color = c.onSurfaceVariant,
            )
            if (current) Action(label, action, Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
internal fun ConsentDialog(
    ui: SourceUi,
    registry: Registry,
    cancel: () -> Unit,
    agreeOnly: Boolean = false,
    confirm: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val needsPermission = !ui.state.granted
    AppDialog(
        stringResource(R.string.consent_title, stringResource(ui.state.source.title)),
        stringResource(
            when {
                needsPermission -> R.string.consent_grant
                agreeOnly -> R.string.consent_source
                else -> R.string.consent_accept
            },
        ),
        cancel,
        confirm,
        stringResource(R.string.consent_later),
    ) {
        ui.Consent()
        val notices = ui.state.routes.mapNotNull { registry.channels[it.channelType]?.disclosure }
        for (notice in notices.distinct()) {
            Text(stringResource(notice), style = Type.paragraph, color = c.onSurfaceVariant)
        }
        if (needsPermission) {
            for (permission in
                ui.state.source.permissions.filter { it.kind == PermissionKind.REQUIRED }) {
                Text(
                    stringResource(permission.fallback) +
                        " · " +
                        stringResource(permission.purpose),
                    Modifier.padding(top = 8.dp),
                    style = Type.body,
                    color = c.onSurface,
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ui.state.routes.forEach { route ->
                val destination = route.destination
                Row(
                    Modifier.fillMaxWidth()
                        .background(c.secondaryContainer, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Symbol(route.icon, 24, c.onSecondaryContainer)
                    Column {
                        Text(
                            destination.name,
                            style = Type.heading,
                            color = c.onSecondaryContainer,
                        )
                        Text(
                            destination.maskedTarget +
                                if (!route.enabled) " · " + stringResource(CoreR.string.disabled)
                                else "",
                            style = Type.note.digits,
                            color = c.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}
