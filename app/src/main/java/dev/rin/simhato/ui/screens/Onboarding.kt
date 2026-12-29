package dev.rin.simhato.ui.screens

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
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.ReceiverDisplay
import dev.rin.simhato.forward.availableChannels
import dev.rin.simhato.ui.Action
import dev.rin.simhato.ui.AppDialog
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun SetupSteps(
    step: Int,
    granted: Boolean,
    configure: () -> Unit,
    grant: () -> Unit,
    toggle: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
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
            granted,
            stringResource(R.string.permissions_title),
            stringResource(R.string.permissions_hint),
            stringResource(R.string.allow),
            grant,
        )
        SetupStep(
            3,
            step,
            false,
            stringResource(R.string.enable_title),
            stringResource(R.string.enable_hint),
            stringResource(R.string.start),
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
internal fun ConsentDialog(state: HomeState, cancel: () -> Unit, confirm: () -> Unit) {
    val c = MaterialTheme.colorScheme
    AppDialog(
        stringResource(R.string.consent_title),
        stringResource(R.string.consent_accept),
        cancel,
        confirm,
        stringResource(R.string.consent_later),
    ) {
        Text(
            stringResource(
                R.string.consent_intro,
                stringResource(
                    if (state.showFullSender) R.string.consent_full else R.string.consent_mask,
                ),
            ),
            style = Type.paragraph,
            color = c.onSurfaceVariant,
        )
        if (state.receiverDisplay != ReceiverDisplay.HIDDEN) {
            Text(
                state.receiverNumberHint(state.receiverDisplay),
                style = Type.paragraph,
                color = c.onSurfaceVariant,
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            state.routes.forEach { route ->
                val destination = route.destination
                Row(
                    Modifier.fillMaxWidth()
                        .background(c.secondaryContainer, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Symbol(availableChannels.first().icon, 24, c.onSecondaryContainer)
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
        Text(
            stringResource(
                if (state.routing.activeRules.isEmpty()) R.string.consent_no_rules
                else R.string.consent_rules,
            ),
            style = Type.paragraph,
            color = c.onSurfaceVariant,
        )
    }
}
