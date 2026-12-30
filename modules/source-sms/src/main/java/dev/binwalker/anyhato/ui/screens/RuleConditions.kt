package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type

private const val CREATE_GROUP = -1
private val emptyGroup = FilterGroup()

@Composable
internal fun RuleConditions(filter: FilterGroup?, change: (FilterGroup?) -> Unit) {
    // Keep nested groups open when a preceding sibling is removed
    var path by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    ConditionGroup(filter ?: emptyGroup, path, { path = it }, depth = 0, onlyBranch = true) {
        change(it.takeIf { group -> group.children.isNotEmpty() })
    }
}

@Composable
private fun ConditionGroup(
    group: FilterGroup,
    path: List<Int>,
    show: (List<Int>) -> Unit,
    depth: Int,
    onlyBranch: Boolean,
    remove: (() -> Unit)? = null,
    change: (FilterGroup) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val nested = remove != null
    val last = group.children.size == 1
    val hasMode = nested || group.children.size > 1 || group.negated
    val accent = if (group.logic == Logic.ALL) c.primary else c.tertiary
    val expanded = path.getOrNull(depth)
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var removing by rememberSaveable { mutableStateOf<Int?>(null) }

    fun replace(index: Int, item: Condition?) {
        val children = group.children.toMutableList()
        when {
            item == null -> {
                children.removeAt(index)
                if (expanded != null) {
                    if (index == expanded) show(path.take(depth))
                    else if (index < expanded) show(path.toMutableList().apply { this[depth]-- })
                }
            }
            index == children.size -> children.add(item)
            else -> children[index] = item
        }
        change(group.copy(children = children))
    }

    fun removeAt(index: Int) {
        if (last || group.children[index] is FilterGroup) removing = index else replace(index, null)
    }

    if (!nested) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp).heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.filter_title),
                Modifier.semantics { heading() },
                style = Type.label,
                color = c.onSurfaceVariant,
            )
            if (hasMode) MatchMenu(group, change)
        }
    }
    val indent =
        when {
            !hasMode -> 4.dp
            depth <= 2 -> 12.dp
            depth <= 4 -> 8.dp
            else -> 4.dp
        }
    Column(
        Modifier.fillMaxWidth()
            .background(
                if (nested) accent.copy(alpha = .08f) else c.surfaceContainer,
                RoundedCornerShape(12.dp),
            )
            .drawBehind {
                if (hasMode) {
                    val x = 2.dp.toPx()
                    val inset = 10.dp.toPx()
                    drawLine(
                        accent,
                        Offset(x, inset),
                        Offset(x, size.height - inset),
                        if (depth < 3) 3.dp.toPx() else 2.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
            .padding(
                start = indent,
                end = if (depth < 3) 4.dp else 0.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (remove != null) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                MatchMenu(group, change)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { show(path.take(depth - 1)) }) {
                        Text(stringResource(CoreR.string.collapse), style = Type.label)
                        Icon(
                            painterResource(CoreR.drawable.ic_chevron_right),
                            null,
                            Modifier.size(18.dp).rotate(-90f),
                        )
                    }
                    RemoveButton(stringResource(R.string.delete_group), remove)
                }
            }
        }
        if (group.children.isEmpty()) Hint(stringResource(R.string.no_filter))
        group.children.forEachIndexed { index, item ->
            if (item is FilterGroup && expanded == index) {
                ConditionGroup(
                    item,
                    path,
                    show,
                    depth + 1,
                    onlyBranch && last,
                    remove = { removeAt(index) },
                ) { next ->
                    replace(index, next.takeIf { it.children.isNotEmpty() })
                }
            } else {
                ConditionRow(
                    item,
                    index,
                    open = {
                        if (item is FilterGroup) show(path.take(depth) + index) else editing = index
                    },
                    remove = { removeAt(index) },
                )
            }
        }
        if (expanded == null) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { editing = group.children.size }) {
                    Text(stringResource(R.string.add_condition), style = Type.label)
                }
                TextButton(onClick = { editing = CREATE_GROUP }) {
                    Text(
                        stringResource(if (nested) R.string.add_subgroup else R.string.add_group),
                        style = Type.label,
                    )
                }
            }
        }
    }
    editing?.let { index ->
        val creating = index == CREATE_GROUP
        TextConditionDialog(
            group.children.getOrNull(index) as? TextCondition,
            creating,
            { editing = null },
        ) { condition ->
            if (creating) {
                show(path.take(depth) + group.children.size)
                replace(group.children.size, FilterGroup(listOf(condition)))
            } else replace(index, condition)
            editing = null
        }
    }
    removing?.let { index ->
        val clear = onlyBranch && last
        Confirm(
            stringResource(if (clear) R.string.clear_filter_title else R.string.remove_group_title),
            stringResource(
                when {
                    clear -> R.string.clear_filter_hint
                    last -> R.string.last_item_hint
                    else -> R.string.remove_group_hint
                },
            ),
            stringResource(R.string.remove),
            { removing = null },
            true,
        ) {
            removing = null
            replace(index, null)
        }
    }
}

private enum class MatchMode(val logic: Logic, val negated: Boolean, val title: Int) {
    ALL(Logic.ALL, false, R.string.match_all),
    ANY(Logic.ANY, false, R.string.match_any),
    NONE(Logic.ANY, true, R.string.exclude_any),
    NOT_ALL(Logic.ALL, true, R.string.exclude_all),
}

@Composable
private fun MatchMenu(group: FilterGroup, change: (FilterGroup) -> Unit) {
    val c = MaterialTheme.colorScheme
    var choosing by remember { mutableStateOf(false) }
    val mode = MatchMode.entries.first { it.logic == group.logic && it.negated == group.negated }
    val all = mode.logic == Logic.ALL
    Box {
        Box(
            Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { choosing = true }
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.background(
                        if (all) c.primaryContainer else c.tertiaryContainer,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val ink = if (all) c.onPrimaryContainer else c.onTertiaryContainer
                Text(
                    stringResource(mode.title),
                    Modifier.weight(1f, fill = false),
                    style = Type.label,
                    color = ink,
                )
                Icon(
                    painterResource(CoreR.drawable.ic_chevron_right),
                    null,
                    Modifier.size(18.dp).rotate(90f),
                    tint = ink,
                )
            }
        }
        DropdownMenu(
            expanded = choosing,
            onDismissRequest = { choosing = false },
            border = BorderStroke(1.dp, c.outlineVariant),
            containerColor = c.surface,
        ) {
            MatchMode.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.title)) },
                    trailingIcon = { if (mode == option) Symbol(CoreR.drawable.ic_check, 18) },
                    onClick = {
                        change(group.copy(logic = option.logic, negated = option.negated))
                        choosing = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RemoveButton(label: String, remove: () -> Unit) {
    IconButton(onClick = remove) {
        Symbol(CoreR.drawable.ic_cancel_fill, 18, MaterialTheme.colorScheme.onSurfaceVariant, label)
    }
}

@Composable
private fun ConditionRow(item: Condition, index: Int, open: () -> Unit, remove: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val action =
            Modifier.weight(1f)
                .clickable(role = Role.Button, onClick = open)
                .heightIn(min = 48.dp)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
        when (item) {
            is TextCondition -> {
                FlowRow(
                    action,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(item.field.title),
                        style = Type.label,
                        color = c.onSurfaceVariant,
                    )
                    Text(
                        stringResource(MatchOperator.of(item.regex, item.negated).label),
                        Modifier.background(c.surfaceContainerHigh, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        style = Type.label,
                        color = c.primary,
                    )
                    Text(
                        item.preview(),
                        style = Type.heading,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            is FilterGroup -> {
                Row(
                    action,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val tint = if (item.logic == Logic.ALL) c.primary else c.tertiary
                    Symbol(
                        CoreR.drawable.ic_chevron_right,
                        18,
                        tint,
                        stringResource(CoreR.string.expand),
                    )
                    Column {
                        Text(
                            item.summary(),
                            style = Type.label,
                            color = tint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.children.size > 1) {
                            Text(
                                item.firstCondition().summary() + "…",
                                style = Type.description,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        RemoveButton(
            stringResource(
                if (item is FilterGroup) R.string.remove_group else R.string.remove_condition,
                index + 1,
            ),
            remove,
        )
    }
}

private tailrec fun FilterGroup.firstCondition(): TextCondition =
    when (val first = children.first()) {
        is TextCondition -> first
        is FilterGroup -> first.firstCondition()
    }
