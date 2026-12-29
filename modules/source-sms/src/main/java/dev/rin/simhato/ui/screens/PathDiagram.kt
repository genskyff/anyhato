package dev.rin.simhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.ForwardPath
import dev.rin.simhato.forward.Route
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.Status
import dev.rin.simhato.source.sms.R
import dev.rin.simhato.ui.SimTag
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits

private const val HOME_SIM_WEIGHT = 0.31f
private const val SIM_WEIGHT = 0.19f
private const val ARROW_WEIGHT = 0.07f
private const val RULE_WEIGHT = 0.25f
private const val TARGET_WEIGHT = 0.30f

@Composable
internal fun PathHeadings(details: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.sim),
            Modifier.weight(if (details == null) SIM_WEIGHT else HOME_SIM_WEIGHT)
                .then(
                    if (details == null) Modifier
                    else Modifier.clickable(role = Role.Button, onClick = details),
                ),
            style = Type.caption,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(ARROW_WEIGHT))
        Text(
            stringResource(CoreR.string.rules),
            Modifier.weight(RULE_WEIGHT),
            style = Type.caption,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(ARROW_WEIGHT))
        Text(
            stringResource(CoreR.string.targets),
            Modifier.weight(TARGET_WEIGHT),
            style = Type.caption,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun PathDiagram(
    path: ForwardPath,
    running: Boolean,
    vertical: Boolean,
    openRule: (String?) -> Unit,
    configure: ((String?) -> Unit)?,
) {
    val c = MaterialTheme.colorScheme
    val home = configure == null
    val overview =
        if (home)
            Modifier.clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_paths),
            ) {
                openRule(null)
            }
        else Modifier
    val status = if (running) Status.RUNNING else Status.STOPPED
    val nodeLabel = Type.label.copy(lineBreak = Type.shortText.lineBreak)
    val steps: List<Rule?> = path.rules.ifEmpty { listOf(null) }
    val card: @Composable (Sim) -> Unit = { sim ->
        Column(
            Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SimTag(sim.number)
            if (vertical || home)
                Text(
                    sim.carrierLabel(),
                    style = Type.hint.copy(lineBreak = Type.shortText.lineBreak),
                    color = c.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
        }
    }
    val via: @Composable (Rule?) -> Unit = { rule ->
        Box(
            Modifier.fillMaxWidth()
                .padding(vertical = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (running) c.primaryContainer else c.surfaceContainerHigh)
                .then(
                    if (home) Modifier
                    else
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel =
                                stringResource(
                                    if (rule == null) CoreR.string.rules else R.string.edit_rule,
                                ),
                        ) {
                            openRule(rule?.id)
                        },
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                rule?.name ?: stringResource(R.string.default_path),
                style = nodeLabel,
                textAlign = TextAlign.Center,
                color = if (running) c.onPrimaryContainer else c.onSurface,
            )
        }
    }
    val target: @Composable (Route) -> Unit = { route ->
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .then(
                    if (configure == null) Modifier
                    else Modifier.clickable(role = Role.Button) { configure(route.id) },
                )
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(route.destination.name, style = nodeLabel, textAlign = TextAlign.Center)
            Text(
                route.destination.maskedTarget,
                style = Type.note.digits,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (vertical) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(overview.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                path.cards.forEach { card(it) }
                RouteLines(status, listOf(listOf(0)), 1, Modifier.size(28.dp).rotate(90f))
                steps.forEach { via(it) }
                RouteLines(status, listOf(listOf(0)), 1, Modifier.size(28.dp).rotate(90f))
            }
            path.targets.forEach { target(it) }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(IntrinsicSize.Min)) {
            val sourceWeight = if (home) HOME_SIM_WEIGHT else SIM_WEIGHT
            Row(
                Modifier.weight(sourceWeight + RULE_WEIGHT + 2 * ARROW_WEIGHT)
                    .fillMaxHeight()
                    .then(overview),
            ) {
                PathColumn(Modifier.weight(sourceWeight), path.cards, card)
                Arrows(status, path.cards.size, steps.size)
                PathColumn(Modifier.weight(RULE_WEIGHT), steps, via)
                Arrows(status, steps.size, path.targets.size)
            }
            PathColumn(Modifier.weight(TARGET_WEIGHT), path.targets, target)
        }
    }
}

@Composable
private fun <T> PathColumn(modifier: Modifier, nodes: List<T>, draw: @Composable (T) -> Unit) {
    Column(modifier.fillMaxHeight()) {
        nodes.forEach { node ->
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                draw(node)
            }
        }
    }
}

@Composable
private fun RowScope.Arrows(status: Status, from: Int, to: Int) {
    val ends = (0 until to).toList()
    RouteLines(
        status,
        List(from) { ends },
        to,
        Modifier.weight(ARROW_WEIGHT).fillMaxHeight().padding(horizontal = 3.dp),
    )
}
