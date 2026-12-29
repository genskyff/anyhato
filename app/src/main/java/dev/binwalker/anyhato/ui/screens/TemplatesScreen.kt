package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.channel.Channel
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.Source
import dev.binwalker.anyhato.ui.EditorPage
import dev.binwalker.anyhato.ui.Hint
import dev.binwalker.anyhato.ui.SectionLabel
import dev.binwalker.anyhato.viewmodel.HomeState

@Composable
internal fun templateScope(source: Source, channel: Channel) =
    stringResource(source.title) + " → " + stringResource(channel.title)

@Composable
internal fun TemplatesScreen(
    state: HomeState,
    back: () -> Unit,
    open: (Source, Channel, String?, Boolean) -> Unit,
) {
    var selected by rememberSaveable {
        mutableStateOf(state.configuredSources.first().state.source.id)
    }
    val source = state.registry.sources.getValue(selected)
    EditorPage(stringResource(R.string.templates), back) {
        if (state.multi) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.registry.sources.values.forEach { option ->
                    FilterChip(
                        selected = selected == option.id,
                        onClick = { selected = option.id },
                        label = { Text(stringResource(option.title)) },
                    )
                }
            }
        }
        for (channel in state.registry.channels.values) {
            SectionLabel(templateScope(source, channel), stringResource(R.string.template_add)) {
                open(source, channel, null, false)
            }
            val templates = state.templates.filter { it.matches(source.id, channel.id) }
            val usage =
                state.routes
                    .filter { it.channelType == channel.id }
                    .groupBy { it.templateIds[source.id] }
            val separator = stringResource(CoreR.string.list_separator)
            (listOf(null) + templates).forEachIndexed { index, template ->
                val names =
                    usage[template?.id].orEmpty().joinToString(separator) { it.destination.name }
                SettingRow(
                    title = template?.name ?: stringResource(R.string.template_builtin),
                    subtitle =
                        if (names.isEmpty()) stringResource(R.string.template_unused)
                        else stringResource(R.string.template_usage, names),
                    index = index,
                    size = templates.size + 1,
                    icon = channel.icon,
                    click = { open(source, channel, template?.id, template == null) },
                )
            }
        }
        Hint(stringResource(R.string.template_builtin_hint))
    }
}
