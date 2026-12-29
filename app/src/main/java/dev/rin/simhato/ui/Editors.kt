package dev.rin.simhato.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.ui.theme.Type

@Composable
internal fun EditorPage(
    title: String,
    back: () -> Unit,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(title, back, action)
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
internal fun SectionLabel(text: String, action: String? = null, click: () -> Unit = {}) {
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
internal fun Hint(text: String, error: Boolean = false) {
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

// 优先整组换行，避免大字号下拆开标签。
@Composable
internal fun FlowRowScope.ChoiceGroup(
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
internal fun CompactChoice(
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
internal fun Choice(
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
internal fun DeleteAction(click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Action(
        stringResource(R.string.delete),
        click,
        Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp),
        Color.Transparent,
        c.error,
    )
}
