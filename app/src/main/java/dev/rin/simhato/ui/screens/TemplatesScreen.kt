package dev.rin.simhato.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.Source
import dev.rin.simhato.forward.sources
import dev.rin.simhato.ui.EditorPage
import dev.rin.simhato.ui.Hint
import dev.rin.simhato.ui.SectionLabel
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun TemplatesScreen(
    state: HomeState,
    back: () -> Unit,
    open: (Source, String?, Boolean) -> Unit,
) {
    EditorPage(stringResource(R.string.templates), back) {
        for (source in sources.keys) {
            SectionLabel(stringResource(source.title), stringResource(R.string.template_add)) {
                open(source, null, false)
            }
            val templates = state.templates.filter { it.sourceId == source.id }
            val usage = state.routes.groupBy { it.templateIds[source.id] }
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
                    icon = R.drawable.ic_sms,
                    click = { open(source, template?.id, template == null) },
                )
            }
        }
        Hint(stringResource(R.string.template_builtin_hint))
    }
}
