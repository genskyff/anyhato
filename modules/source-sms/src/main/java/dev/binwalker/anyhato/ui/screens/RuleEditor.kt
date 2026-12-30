package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.RuleDraft
import dev.binwalker.anyhato.viewmodel.SmsUi
import kotlinx.coroutines.launch

@Composable
fun RuleEditor(
    draft: RuleDraft,
    state: SmsUi,
    back: () -> Unit,
    save: (Rule) -> Unit,
    delete: () -> Unit,
): Unit =
    key(draft.sessionId) {
        val c = MaterialTheme.colorScheme
        val rule = draft.value
        val focus = LocalFocusManager.current
        val nameFocus = remember { FocusRequester() }
        val targets = remember { BringIntoViewRequester() }
        val scope = rememberCoroutineScope()
        var error by remember { mutableStateOf<Int?>(null) }
        fun change(next: Rule) {
            draft.value = next
            error = null
        }
        fun submit() {
            error = draft.error(state)
            when (error) {
                null -> save(rule.copy(name = rule.name.trim()))
                R.string.target_required -> {
                    focus.clearFocus()
                    scope.launch { targets.bringIntoView() }
                }
                else -> nameFocus.requestFocus()
            }
        }
        EditorPage(
            if (draft.original == null) stringResource(R.string.add_rule)
            else stringResource(R.string.edit_rule),
            back,
            save = ::submit,
            discardHint = if (draft.changed) stringResource(R.string.discard_rule_hint) else null,
        ) {
            EditorNameField(
                value = rule.name,
                onValueChange = { change(rule.copy(name = it)) },
                label = stringResource(R.string.rule_name),
                modifier = Modifier.focusRequester(nameFocus),
                error = error?.takeUnless { it == R.string.target_required },
                imeAction = ImeAction.Default,
            )
            RuleConditions(rule.filter) { change(rule.copy(filter = it)) }
            RuleCards(state, rule, ::change)
            Column(Modifier.bringIntoViewRequester(targets)) {
                SectionLabel(stringResource(R.string.send_to))
                if (error == R.string.target_required)
                    Hint(stringResource(R.string.target_required), true)
            }
            state.routes.forEachIndexed { index, target ->
                val selected = target.id in rule.targets
                Row(
                    Modifier.fillMaxWidth()
                        .padding(bottom = 2.dp)
                        .clip(groupedRowShape(index, state.routes.size))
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
            draft.original?.let { original ->
                val last = rule.enabled && state.routing.activeRules.none { it.id != rule.id }
                DeleteAction(
                    stringResource(R.string.delete_rule_title),
                    stringResource(
                        if (last) R.string.remove_last_rule else R.string.remove_rule_hint,
                        original.name,
                    ),
                    delete,
                )
            }
        }
    }
