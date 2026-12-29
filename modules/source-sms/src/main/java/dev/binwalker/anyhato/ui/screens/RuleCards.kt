package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.AppDialog
import dev.binwalker.anyhato.ui.ChoiceGroup
import dev.binwalker.anyhato.ui.CompactChoice
import dev.binwalker.anyhato.ui.Hint
import dev.binwalker.anyhato.ui.SectionLabel
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.SmsRuleState

@Composable
fun Rule.missingCards(state: SmsRuleState): String? {
    if (!state.access.phone) return null
    val join = stringResource(CoreR.string.list_separator)
    val missing =
        if (subscriptions.isEmpty()) {
            slots.sorted().filter { n -> state.cards.none { it.number == n } }.map { "SIM $it" }
        } else {
            subscriptions
                .filterKeys { id -> state.cards.none { it.subscriptionId == id } }
                .map { (id, name) ->
                    name.ifEmpty { stringResource(R.string.unknown_carrier) } + " #" + id
                }
        }
    return missing.takeIf { it.isNotEmpty() }?.joinToString(join)
}

@Composable
internal fun Rule.activeCards(state: SmsRuleState): String? {
    val join = stringResource(CoreR.string.list_separator)
    if (subscriptions.isNotEmpty()) {
        val items = subscriptions.mapNotNull { (id, name) ->
            val label = state.cards.find { it.subscriptionId == id }?.label
            if (label == null && state.access.phone) null else (label ?: name) + " #" + id
        }
        if (items.isEmpty()) return null
        return stringResource(R.string.by_subscription) + " · " + items.joinToString(join)
    }
    if (slots.isEmpty()) return null
    val present =
        slots.sorted().filter { n -> !state.access.phone || state.cards.any { it.number == n } }
    return present.takeIf { it.isNotEmpty() }?.joinToString(join) { "SIM $it" }
}

@Composable
internal fun RuleCards(state: SmsRuleState, rule: Rule, change: (Rule) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val selected = rule.slots
    val bound = rule.subscriptions.isNotEmpty()
    val slots = (state.slots + selected).distinct().sorted()
    val labels =
        listOf(stringResource(R.string.all_sims)) +
            slots.map { "SIM $it" } +
            stringResource(R.string.by_subscription)
    SectionLabel(stringResource(R.string.rule_cards))
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ChoiceGroup(labels) { index, label, modifier ->
            when (index) {
                0 ->
                    CompactChoice(label, !rule.restrictsCards, modifier, first = true) {
                        change(rule.copy(slots = emptySet(), subscriptions = emptyMap()))
                    }
                labels.lastIndex ->
                    CompactChoice(label, bound, modifier, last = true) { picking = true }
                else -> {
                    val slot = slots[index - 1]
                    CompactChoice(label, slot in selected, modifier, multiple = true) {
                        if (slot !in selected)
                            change(rule.copy(slots = selected + slot, subscriptions = emptyMap()))
                        else if (selected.size > 1) change(rule.copy(slots = selected - slot))
                    }
                }
            }
        }
    }
    when {
        bound -> {
            rule.subscriptions.forEach { (id, name) ->
                val sim = state.cards.find { it.subscriptionId == id }
                val label =
                    sim?.carrierLabel() ?: name.ifEmpty { stringResource(R.string.unknown_carrier) }
                val where =
                    sim?.label
                        ?: stringResource(
                            if (state.access.phone) R.string.waiting_card else R.string.sim_pending,
                        )
                Hint("$label #$id · $where")
            }
        }
        selected.isEmpty() -> Hint(stringResource(R.string.all_sims_hint))
        else -> {
            rule.missingCards(state)?.let {
                Hint(stringResource(R.string.waiting_card) + " · " + it)
            }
            Hint(
                stringResource(
                    if (state.access.phone) R.string.selected_sims_hint
                    else R.string.slot_unverified,
                ),
            )
        }
    }
    if (picking) {
        SubscriptionPicker(state, rule, { picking = false }) {
            change(rule.copy(slots = emptySet(), subscriptions = it))
            picking = false
        }
    }
}

@Composable
private fun SubscriptionPicker(
    state: SmsRuleState,
    rule: Rule,
    close: () -> Unit,
    apply: (Map<Int, String>) -> Unit,
) {
    val active = state.cards.mapNotNull { sim -> sim.subscriptionId?.let { it to sim } }.toMap()
    var picked by rememberSaveable { mutableStateOf(rule.subscriptions) }
    val ids = active.keys + rule.subscriptions.keys + picked.keys
    var invalid by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    AppDialog(
        stringResource(R.string.choose_subscription),
        stringResource(if (ids.isEmpty()) CoreR.string.got_it else CoreR.string.ok),
        close,
        if (ids.isEmpty()) null
        else {
            {
                if (picked.isEmpty()) invalid = true else apply(picked)
            }
        },
    ) {
        Text(
            stringResource(R.string.subscription_hint),
            style = Type.paragraph,
            color = c.onSurfaceVariant,
        )
        if (ids.isEmpty())
            Hint(
                stringResource(
                    if (state.access.phone) R.string.no_subscriptions else R.string.need_phone,
                ),
            )
        for (id in ids) {
            val sim = active[id]
            val name =
                sim?.carrierLabel()
                    ?: (rule.subscriptions[id] ?: picked.getValue(id)).ifEmpty {
                        stringResource(R.string.unknown_carrier)
                    }
            val checked = id in picked
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(checked, role = Role.Checkbox) {
                        picked = if (it) picked + (id to (sim?.carrier ?: name)) else picked - id
                        invalid = false
                    }
                    .heightIn(min = 60.dp)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked, onCheckedChange = null)
                Column(Modifier.weight(1f)) {
                    Text(name, style = Type.label)
                    val position =
                        sim?.label
                            ?: stringResource(
                                if (state.access.phone) R.string.waiting_card
                                else R.string.sim_pending,
                            )
                    Text("$position · #$id", style = Type.body, color = c.onSurfaceVariant)
                }
            }
        }
        if (invalid) Hint(stringResource(R.string.pick_subscription), true)
    }
}

@Composable
fun Sim.carrierLabel(): String {
    val name = carrier.ifEmpty { stringResource(R.string.unknown_carrier) }
    return if (embedded) stringResource(R.string.carrier_esim, name) else name
}
