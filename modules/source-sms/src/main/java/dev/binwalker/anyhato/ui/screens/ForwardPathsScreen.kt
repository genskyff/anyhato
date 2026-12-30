package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.ForwardPath
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.Action
import dev.binwalker.anyhato.ui.Choice
import dev.binwalker.anyhato.ui.Hint
import dev.binwalker.anyhato.ui.PageBar
import dev.binwalker.anyhato.ui.SimTag
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.SmsUi

private fun SmsUi.pathGroups(cards: List<Sim>) =
    routing.paths(cards).flatMap { path ->
        // Keep each SIM close to its destinations even when many rules match
        if (path.rules.size <= 5) listOf(path)
        else path.rules.chunked(5).map { path.copy(rules = it) }
    }

@Composable
internal fun HomePaths(
    state: SmsUi,
    expanded: Boolean,
    details: () -> Unit,
    toggle: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val cards = if (state.phoneAccess) state.cards else emptyList()
    val canExpand =
        state.rules.isNotEmpty() || (cards.isNotEmpty() && state.routes.any { it.enabled })
    val paths =
        remember(expanded, cards, state.routes, state.rules) {
            if (expanded) state.pathGroups(cards) else emptyList()
        }
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (canExpand) SectionToggle(stringResource(R.string.forward_paths), expanded, toggle)
        else
            Text(
                stringResource(R.string.forward_paths),
                Modifier.semantics { heading() },
                style = Type.heading,
            )
        Row(
            Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = details)
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.open_paths), style = Type.label, color = c.primary)
            Symbol(CoreR.drawable.ic_chevron_right, 18, c.primary)
        }
    }
    if (paths.isEmpty()) {
        ForwardRoute(state, details)
        if (expanded && state.rules.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (state.phoneAccess) {
                    WaitingRules(state) { details() }
                    PathNote(
                        R.string.unlinked_rules,
                        state.routing.activeRules.filterNot { it.waiting(cards) }.map { it.name },
                    )
                } else PathNote(CoreR.string.rules, state.routing.activeRules.map { it.name })
                PathNote(
                    R.string.disabled_rules,
                    state.rules.filterNot { it.enabled }.map { it.name },
                )
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val vertical = maxWidth < 292.dp * LocalDensity.current.fontScale
        Column {
            if (!vertical) PathHeadings(details)
            paths.forEachIndexed { index, path ->
                if (index > 0) HorizontalDivider(color = c.outlineVariant)
                PathDiagram(path, state.summary.running, vertical, { details() }, null)
            }
            Unlinked(state, cards, paths, true, vertical = true, { details() }, null)
        }
    }
}

@Composable
internal fun ForwardPathsScreen(
    state: SmsUi,
    back: () -> Unit,
    openRule: (String?) -> Unit,
    configure: (String?) -> Unit,
) {
    val cards = if (state.phoneAccess) state.cards else emptyList()
    val slots = cards.mapNotNull { it.number }.distinct()
    var chosen by rememberSaveable(slots) { mutableStateOf<Int?>(null) }
    val slot = chosen?.takeIf { it in slots }
    val visible = if (slot == null) cards else cards.filter { it.number == slot }
    val paths = remember(visible, state.routes, state.rules) { state.pathGroups(visible) }
    val running = state.summary.running
    Column(
        Modifier.fillMaxSize().statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(stringResource(R.string.forward_paths), back)
        BoxWithConstraints(
            Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
        ) {
            val vertical = maxWidth < 292.dp * LocalDensity.current.fontScale
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (state.routes.isEmpty() || cards.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            when {
                                state.routes.isEmpty() -> {
                                    Text(
                                        stringResource(R.string.paths_empty),
                                        style = Type.heading,
                                        textAlign = TextAlign.Center,
                                    )
                                    Action(
                                        stringResource(CoreR.string.add_target),
                                        { configure(null) },
                                    )
                                }
                                !state.phoneAccess ->
                                    Text(
                                        stringResource(R.string.paths_without_phone),
                                        style = Type.body,
                                        textAlign = TextAlign.Center,
                                    )
                                else -> Text(stringResource(R.string.no_sim), style = Type.heading)
                            }
                        }
                    }
                    if (state.routes.isNotEmpty())
                        item {
                            if (state.phoneAccess) WaitingRules(state, openRule)
                            PathLinks(
                                CoreR.string.targets,
                                state.routes.map { it.id to it.destination.name },
                                configure,
                            )
                            if (state.rules.isNotEmpty())
                                PathLinks(
                                    CoreR.string.rules,
                                    state.rules
                                        .filterNot {
                                            state.phoneAccess &&
                                                it.missingCards(state) != null &&
                                                it.enabled
                                        }
                                        .map { it.id to it.name },
                                    openRule,
                                )
                        }
                    return@LazyColumn
                }
                item { PathFilter(cards, slot, vertical) { chosen = it } }
                item {
                    val message =
                        when {
                            state.routes.none { it.enabled } -> CoreR.string.no_targets_on
                            state.routing.activeRules.isNotEmpty() &&
                                state.routing.activeRules.all { it.waiting(cards) } ->
                                R.string.waiting_card
                            paths.isEmpty() -> R.string.sim_no_routes
                            !running -> R.string.paths_paused
                            state.routing.automatic -> R.string.rules_default
                            else -> R.string.rules_active
                        }
                    Hint(stringResource(message))
                    Spacer(Modifier.height(12.dp))
                    if (paths.isNotEmpty() && !vertical) PathHeadings()
                }
                itemsIndexed(paths) { index, path ->
                    if (index > 0)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PathDiagram(path, running, vertical, openRule, configure)
                }
                item {
                    Unlinked(state, visible, paths, slot == null, vertical, openRule, configure)
                }
            }
        }
    }
}

@Composable
private fun PathFilter(cards: List<Sim>, slot: Int?, vertical: Boolean, choose: (Int?) -> Unit) {
    if (cards.size > 1) {
        FlowRow(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Choice(stringResource(R.string.all_sims), slot == null, first = true) {
                choose(null)
            }
            cards.forEach { sim ->
                val n = sim.number ?: return@forEach
                Choice(
                    "SIM $n",
                    slot == n,
                    if (vertical) null else sim.carrierLabel(),
                    last = sim == cards.last(),
                ) {
                    choose(n)
                }
            }
        }
    } else if (!vertical) {
        CardLabel(cards.single())
    }
}

@Composable
private fun CardLabel(card: Sim, showCarrier: Boolean = true) {
    Row(
        Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SimTag(card.number)
        if (showCarrier) Text(card.carrierLabel(), style = Type.body)
    }
}

@Composable
private fun Unlinked(
    state: SmsUi,
    visible: List<Sim>,
    paths: List<ForwardPath>,
    all: Boolean,
    vertical: Boolean,
    openRule: (String?) -> Unit,
    configure: ((String?) -> Unit)?,
) {
    val unlinked = visible.filterNot { card -> paths.any { card in it.cards } }
    if (unlinked.isNotEmpty()) {
        PathSection(stringResource(R.string.unlinked_sims))
        unlinked.forEach { CardLabel(it, showCarrier = vertical) }
    }
    if (!all) return
    WaitingRules(state, openRule)
    val linkedRules = paths.flatMapTo(mutableSetOf()) { path -> path.rules.map { it.id } }
    val linkedTargets = paths.flatMapTo(mutableSetOf()) { path -> path.targets.map { it.id } }
    PathLinks(
        R.string.unlinked_rules,
        state.routing.activeRules
            .filterNot { it.id in linkedRules || it.waiting(state.cards) }
            .map { it.id to it.name },
        openRule,
    )
    PathLinks(
        R.string.unlinked_targets,
        state.routes
            .filter { it.enabled && it.id !in linkedTargets }
            .map { it.id to it.destination.name },
        configure,
    )
    PathLinks(
        R.string.disabled_rules,
        state.rules.filterNot { it.enabled }.map { it.id to it.name },
        openRule,
    )
    PathLinks(
        R.string.disabled_targets,
        state.routes.filterNot { it.enabled }.map { it.id to it.destination.name },
        configure,
    )
}

@Composable
private fun WaitingRules(state: SmsUi, openRule: (String?) -> Unit) {
    val missing =
        state.routing.activeRules.mapNotNull { rule ->
            rule.missingCards(state)?.let { rule to it }
        }
    if (missing.isEmpty()) return
    PathSection(stringResource(R.string.waiting_rules))
    val c = MaterialTheme.colorScheme
    for ((rule, cards) in missing) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { openRule(rule.id) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(rule.name, style = Type.label)
                Text(cards, style = Type.body, color = c.onSurfaceVariant)
            }
            Symbol(CoreR.drawable.ic_chevron_right, 18, c.onSurfaceVariant)
        }
    }
}

@Composable
private fun PathSection(title: String) {
    Text(
        title,
        Modifier.padding(start = 8.dp, top = 16.dp, bottom = 2.dp).semantics { heading() },
        style = Type.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PathNote(title: Int, names: List<String>) {
    if (names.isEmpty()) return
    PathSection(stringResource(title))
    Text(names.joinToString(" · "), Modifier.padding(horizontal = 8.dp), style = Type.body)
}

@Composable
private fun PathLinks(title: Int, links: List<Pair<String, String>>, edit: ((String?) -> Unit)?) {
    if (links.isEmpty()) return
    if (edit == null) {
        PathNote(title, links.map { it.second })
        return
    }
    PathSection(stringResource(title))
    links.forEach { (id, name) ->
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { edit(id) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), style = Type.label)
            Symbol(CoreR.drawable.ic_chevron_right, 18, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
