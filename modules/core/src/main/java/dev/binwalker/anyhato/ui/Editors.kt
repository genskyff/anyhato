package dev.binwalker.anyhato.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.ui.theme.Type

@Composable
fun EditorPage(
    title: String,
    back: () -> Unit,
    action: (@Composable () -> Unit)? = null,
    save: (() -> Unit)? = null,
    discardHint: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var discarding by rememberSaveable { mutableStateOf(false) }
    fun leave() {
        if (discardHint == null) back() else discarding = true
    }
    BackHandler(enabled = discardHint != null, onBack = ::leave)
    if (discarding && discardHint != null) {
        Confirm(
            stringResource(R.string.discard_title),
            discardHint,
            stringResource(R.string.discard),
            { discarding = false },
            destructive = true,
        ) {
            discarding = false
            back()
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(title, ::leave) {
            action?.invoke()
            if (save != null)
                SymbolButton(
                    R.drawable.ic_check,
                    stringResource(R.string.save),
                    save,
                    MaterialTheme.colorScheme.primary,
                )
        }
        Column(
            Modifier.widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            content = content,
        )
    }
}

@Composable
fun EditorNameField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: Int? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        textStyle = Type.row,
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
fun SectionLabel(text: String, action: String? = null, click: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 8.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.padding(vertical = 8.dp).semantics { heading() },
            style = Type.label,
            color = c.onSurfaceVariant,
        )
        if (action != null) TextButton(onClick = click) { Text(action, style = Type.label) }
    }
}

@Composable
fun Hint(text: String, error: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        style = Type.hint,
        color = if (error) c.error else c.onSurfaceVariant,
    )
}

internal fun choiceShape(selected: Boolean, first: Boolean, last: Boolean) =
    if (selected) CircleShape
    else {
        val start = if (first) 16.dp else 4.dp
        val end = if (last) 16.dp else 4.dp
        RoundedCornerShape(start, end, end, start)
    }

// Wrap choices as a group to keep labels intact at large font sizes
@Composable
fun FlowRowScope.ChoiceGroup(
    labels: List<String>,
    modifier: Modifier = Modifier,
    content: @Composable (Int, String, Modifier) -> Unit,
) {
    if (labels.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = labels.map { label ->
        val text = measurer.measure(label, style = Type.label).size.width
        with(density) { maxOf(48.dp, text.toDp() + 14.dp).value }
    }
    val total = widths.sum() + (labels.size - 1) * 4
    FlowRow(
        modifier.weight(total).widthIn(min = total.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            content(index, label, Modifier.weight(widths[index]))
        }
    }
}

@Composable
fun CompactChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    last: Boolean = false,
    multiple: Boolean = false,
    inset: Dp = 6.dp,
    select: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val action =
        if (multiple) Modifier.toggleable(selected, role = Role.Checkbox) { select() }
        else Modifier.selectable(selected, role = Role.RadioButton, onClick = select)
    Box(
        modifier
            .then(action)
            .heightIn(min = 48.dp)
            .padding(vertical = inset)
            .background(
                if (selected) c.secondary else c.surfaceContainer,
                choiceShape(selected, first, last),
            )
            .widthIn(min = 48.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            modifier = Modifier.width(IntrinsicSize.Max),
            style = Type.label,
            color = if (selected) c.onSecondary else c.onSurfaceVariant,
        )
    }
}

@Composable
fun Choice(
    text: String,
    selected: Boolean,
    subtitle: String? = null,
    first: Boolean = false,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            if (subtitle == null) Text(text, style = Type.label)
            else
                Column(
                    Modifier.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text, style = Type.label)
                    Text(subtitle, style = Type.note)
                }
        },
        shape = choiceShape(selected, first, last),
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = c.surfaceContainer,
                selectedContainerColor = c.secondary,
                selectedLabelColor = c.onSecondary,
            ),
        border = null,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
fun DeleteAction(title: String, message: String, delete: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    var confirming by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
        SymbolButton(
            R.drawable.ic_delete,
            stringResource(R.string.delete),
            { confirming = true },
            c.error,
        )
    }
    if (confirming) {
        val close = { confirming = false }
        if (delete == null) {
            Confirm(title, message, stringResource(R.string.got_it), close)
        } else {
            Confirm(title, message, stringResource(R.string.delete), close, destructive = true) {
                close()
                delete()
            }
        }
    }
}
