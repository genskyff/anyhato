package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type

@Composable
internal fun TextConditionDialog(
    saved: TextCondition?,
    newGroup: Boolean,
    close: () -> Unit,
    save: (TextCondition) -> Unit,
) {
    var field by rememberSaveable { mutableStateOf(saved?.field ?: MatchField.SENDER) }
    var op by rememberSaveable {
        mutableStateOf(
            saved?.let { MatchOperator.of(it.regex, it.negated) } ?: MatchOperator.CONTAINS,
        )
    }
    var choosing by remember { mutableStateOf(false) }
    var value by rememberSaveable { mutableStateOf(saved?.value.orEmpty()) }
    var error by remember { mutableStateOf<Int?>(null) }
    AppDialog(
        stringResource(
            when {
                newGroup -> R.string.first_condition
                saved == null -> R.string.add_condition
                else -> R.string.edit_condition
            },
        ),
        stringResource(if (newGroup) R.string.create_group else CoreR.string.ok),
        close,
        {
            val condition =
                TextCondition(field, if (op.regex) value else value.trim(), op.regex, op.negated)
            error =
                when {
                    op.regex && value.any { it == '\n' || it == '\r' } -> R.string.regex_line_break
                    else -> condition.error()
                }
            if (error == null) save(condition)
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MatchField.entries.forEach { f ->
                Choice(
                    stringResource(f.title),
                    field == f,
                    first = f == MatchField.entries.first(),
                    last = f == MatchField.entries.last(),
                ) {
                    field = f
                }
            }
        }
        Box {
            TextButton(onClick = { choosing = true }) {
                Text(stringResource(op.label), style = Type.label)
                Icon(
                    painterResource(CoreR.drawable.ic_chevron_right),
                    null,
                    Modifier.size(20.dp).rotate(90f),
                )
            }
            DropdownMenu(
                expanded = choosing,
                onDismissRequest = { choosing = false },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                MatchOperator.entries.forEach { next ->
                    DropdownMenuItem(
                        text = { Text(stringResource(next.label)) },
                        trailingIcon = { if (next == op) Symbol(CoreR.drawable.ic_check, 18) },
                        onClick = {
                            op = next
                            choosing = false
                            error = null
                        },
                    )
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                error = null
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textStyle = Type.row,
            shape = RoundedCornerShape(12.dp),
            isError = error != null,
            label = {
                Text(
                    if (op.regex) stringResource(R.string.pattern)
                    else stringResource(R.string.keyword),
                )
            },
            minLines = 2,
            maxLines = 5,
        )
        Hint(
            error?.let { stringResource(it) }
                ?: when {
                    op.regex -> stringResource(R.string.regex_hint)
                    op.negated -> stringResource(R.string.excluded_keyword_hint)
                    else -> stringResource(R.string.keyword_hint)
                },
            error != null,
        )
        if (field == MatchField.SENDER) Hint(stringResource(R.string.sender_hint))
    }
}
