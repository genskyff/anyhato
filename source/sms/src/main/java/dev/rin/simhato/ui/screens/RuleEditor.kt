package dev.rin.simhato.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.*
import dev.rin.simhato.source.sms.R
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.RuleDraft
import dev.rin.simhato.viewmodel.SmsRuleState

@Composable
fun RuleEditor(
    draft: RuleDraft,
    state: SmsRuleState,
    back: () -> Unit,
    save: (Rule) -> Unit,
    delete: () -> Unit,
): Unit =
    key(draft.sessionId) {
        val c = MaterialTheme.colorScheme
        val rule = draft.value
        var error by remember { mutableStateOf<Int?>(null) }
        var deleting by rememberSaveable { mutableStateOf(false) }
        var discarding by rememberSaveable { mutableStateOf(false) }
        fun leave() {
            if (draft.changed) discarding = true else back()
        }
        BackHandler(enabled = draft.changed) { leave() }
        fun change(next: Rule) {
            draft.value = next
            error = null
        }
        fun submit() {
            error = draft.error(state)
            if (error == null) save(rule.copy(name = rule.name.trim()))
        }
        EditorPage(
            if (draft.original == null) stringResource(R.string.add_rule)
            else stringResource(R.string.edit_rule),
            ::leave,
        ) {
            OutlinedTextField(
                value = rule.name,
                onValueChange = { change(rule.copy(name = it)) },
                label = { Text(stringResource(R.string.rule_name)) },
                textStyle = Type.row,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            )
            RuleCards(state, rule, ::change)
            RuleConditions(rule.filter) { change(rule.copy(filter = it)) }
            SectionLabel(stringResource(R.string.send_to))
            state.routes.forEachIndexed { index, target ->
                val selected = target.id in rule.targets
                val top = if (index == 0) 12.dp else 4.dp
                val bottom = if (index == state.routes.lastIndex) 12.dp else 4.dp
                Row(
                    Modifier.fillMaxWidth()
                        .padding(bottom = 2.dp)
                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(c.surfaceContainer)
                        .toggleable(selected, role = Role.Checkbox) {
                            change(
                                rule.copy(
                                    targets =
                                        if (it) rule.targets + target.id
                                        else rule.targets - target.id,
                                ),
                            )
                        }
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = selected, onCheckedChange = null)
                    Column(Modifier.weight(1f)) {
                        Text(target.destination.name, style = Type.heading)
                        Text(
                            target.destination.maskedTarget,
                            style = Type.body,
                            color = c.onSurfaceVariant,
                        )
                    }
                    if (!target.enabled)
                        Text(
                            stringResource(CoreR.string.disabled),
                            style = Type.note,
                            color = c.onSurfaceVariant,
                        )
                }
            }
            error?.let { Hint(stringResource(it), true) }
            Action(
                stringResource(CoreR.string.save),
                ::submit,
                Modifier.fillMaxWidth().padding(top = 16.dp),
                large = true,
            )
            if (draft.original != null) DeleteAction { deleting = true }
        }
        if (discarding) {
            Confirm(
                stringResource(CoreR.string.discard_title),
                stringResource(R.string.discard_rule_hint),
                stringResource(CoreR.string.discard),
                { discarding = false },
                true,
            ) {
                discarding = false
                back()
            }
        }
        if (deleting) {
            val last = rule.enabled && state.routing.activeRules.none { it.id != rule.id }
            Confirm(
                stringResource(R.string.delete_rule_title),
                stringResource(
                    if (last) R.string.remove_last_rule else R.string.remove_rule_hint,
                    draft.original?.name.orEmpty(),
                ),
                stringResource(CoreR.string.delete),
                { deleting = false },
                true,
            ) {
                deleting = false
                delete()
            }
        }
    }
