package dev.rin.simhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.*
import dev.rin.simhato.source.sms.R
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.SmsRuleState

@Composable
fun RulesScreen(
    state: SmsRuleState,
    back: () -> Unit,
    edit: (String?) -> Unit,
    toggle: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val targets = remember(state.routes) { state.routes.associateBy { it.id } }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val scroll = rememberLazyListState()
    var previousSize by rememberSaveable { mutableIntStateOf(state.rules.size) }
    LaunchedEffect(state.rules.size) {
        if (previousSize != 0 && state.rules.size > previousSize)
            scroll.requestScrollToItem(state.rules.size)
        previousSize = state.rules.size
    }
    fun add() {
        focus.clearFocus()
        query = ""
        edit(null)
    }
    val term = query.trim()
    val rules =
        remember(state.rules, targets, term) {
            if (term.isEmpty()) state.rules
            else
                state.rules.filter { rule ->
                    rule.name.contains(term, ignoreCase = true) ||
                        rule.targets.any {
                            targets[it]?.destination?.name?.contains(term, ignoreCase = true) ==
                                true
                        } ||
                        rule.filter?.containsTerm(term) == true
                }
        }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(stringResource(CoreR.string.rules), back) {
            if (state.rules.isNotEmpty())
                TextButton(onClick = ::add) {
                    Text(stringResource(R.string.add_rule), style = Type.label)
                }
        }
        if (state.rules.isNotEmpty()) {
            Box(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                Hint(
                    stringResource(
                        when (state.routing.activeRules.size) {
                            0 -> R.string.rules_default
                            1 -> R.string.rules_last
                            else -> R.string.rules_active
                        },
                    ),
                )
            }
        }
        LazyColumn(
            Modifier.widthIn(max = 600.dp).fillMaxWidth().weight(1f).navigationBarsPadding(),
            state = scroll,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item("intro") {
                if (state.rules.isEmpty()) {
                    Text(
                        stringResource(R.string.rules_default),
                        Modifier.padding(8.dp),
                        style = Type.description,
                    )
                    Hint(stringResource(R.string.rules_example))
                    Action(
                        stringResource(R.string.add_rule),
                        ::add,
                        Modifier.fillMaxWidth().padding(top = 16.dp),
                        large = true,
                    )
                } else {
                    if (state.rules.size > 1 || query.isNotEmpty()) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text(stringResource(R.string.find_rule)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            textStyle = Type.row,
                            trailingIcon =
                                if (query.isEmpty()) null
                                else {
                                    {
                                        SymbolButton(
                                            CoreR.drawable.ic_cancel_fill,
                                            stringResource(R.string.clear_search),
                                            { query = "" },
                                            c.onSurfaceVariant,
                                        )
                                    }
                                },
                        )
                    } else Spacer(Modifier.height(8.dp))
                    if (rules.isEmpty()) Hint(stringResource(R.string.no_rules_found))
                }
            }
            itemsIndexed(rules, key = { _, rule -> rule.id }) { i, rule ->
                val destinations = rule.targets.mapNotNull { targets[it] }
                val resources = LocalResources.current
                val needsSubscription = !state.access.phone && rule.subscriptions.isNotEmpty()
                val reachable =
                    destinations.any { it.enabled } &&
                        !needsSubscription &&
                        !(state.access.phone && rule.waiting(state.cards))
                val names =
                    destinations.joinToString(stringResource(CoreR.string.list_separator)) {
                        val name = it.destination.name
                        if (it.enabled) name else resources.getString(R.string.target_paused, name)
                    }
                val top = if (i == 0) 12.dp else 4.dp
                val bottom = if (i == rules.lastIndex) 12.dp else 4.dp
                Row(
                    Modifier.fillMaxWidth()
                        .padding(bottom = 2.dp)
                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(c.surfaceContainer)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f)
                            .clickable(role = Role.Button) { edit(rule.id) }
                            .padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
                    ) {
                        Text(
                            rule.name,
                            style = Type.heading,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val active = rule.activeCards(state)
                        if (active != null || rule.filter != null) {
                            Text(
                                listOfNotNull(active, rule.filter.summary()).joinToString(" · "),
                                style = Type.description,
                                color = c.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (
                            rule.enabled &&
                                !state.access.phone &&
                                (needsSubscription || rule.slots.isNotEmpty())
                        ) {
                            Text(
                                stringResource(
                                    if (needsSubscription) R.string.need_phone
                                    else R.string.slot_unverified,
                                ),
                                style = Type.description,
                                color = c.onSurfaceVariant,
                            )
                        }
                        rule.missingCards(state)?.let { missing ->
                            Text(
                                stringResource(R.string.waiting_card) + " · " + missing,
                                style = Type.description,
                                color = c.onSurfaceVariant,
                            )
                        }
                        Text(
                            if (reachable && rule.enabled)
                                stringResource(R.string.rule_destinations, names)
                            else names,
                            style = Type.description,
                            color =
                                if (reachable && rule.enabled) c.primary else c.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ForwardSwitch(
                        rule.enabled,
                        true,
                        false,
                        { toggle(rule.id) },
                        stringResource(R.string.rule_switch, rule.name),
                    )
                }
            }
        }
    }
}

private fun Condition.containsTerm(term: String): Boolean =
    when (this) {
        is TextCondition -> value.contains(term, ignoreCase = true)
        is FilterGroup -> children.any { it.containsTerm(term) }
    }

internal fun TextCondition.preview() =
    if (regex) value.replace("\r", "\\r").replace("\n", "\\n") else value.replace("\n", " / ")

@Composable
internal fun TextCondition.summary(inverted: Boolean = false) =
    stringResource(
        R.string.rule_condition,
        stringResource(field.title),
        stringResource(MatchOperator.of(regex, negated != inverted).label),
        preview(),
    )

@Composable
fun FilterGroup?.summary(inverted: Boolean = false): String {
    if (this == null) return stringResource(R.string.any_message)
    val inverse = negated != inverted
    return when (val only = children.singleOrNull()) {
        is FilterGroup -> only.summary(inverse)
        is TextCondition -> only.summary(inverse)
        null ->
            stringResource(
                when {
                    inverse && logic == Logic.ALL -> R.string.summary_not_all
                    inverse -> R.string.summary_none
                    logic == Logic.ALL -> R.string.summary_all
                    else -> R.string.summary_any
                },
                children.size,
            )
    }
}

internal enum class MatchOperator(val label: Int, val regex: Boolean, val negated: Boolean) {
    CONTAINS(R.string.contains, false, false),
    EXCLUDES(R.string.not_contains, false, true),
    MATCHES(R.string.regex_match, true, false),
    NOT_MATCHES(R.string.regex_exclude, true, true);

    companion object {
        fun of(regex: Boolean, negated: Boolean) = entries.first {
            it.regex == regex && it.negated == negated
        }
    }
}
