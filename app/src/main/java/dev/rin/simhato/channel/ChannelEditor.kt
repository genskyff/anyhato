package dev.rin.simhato.channel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.data.Settings
import dev.rin.simhato.forward.Registry
import dev.rin.simhato.forward.Source
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.screens.ChoiceOption
import dev.rin.simhato.ui.screens.SettingRow
import dev.rin.simhato.ui.theme.Type
import java.util.UUID

internal class ChannelDraft(
    id: String?,
    type: String,
    val settings: Settings,
    registry: Registry,
    text: (Int) -> String,
) {
    val sources = registry.sources.values
    val automaticSources = sources.filter { source ->
        source.id in settings.acceptedSources &&
            source.sendAllWithoutRules &&
            settings.rules.none { it.source.id == source.id && it.enabled }
    }
    val original = id?.let { key -> settings.channels.find { it.id == key } }
    private val key = original?.id ?: UUID.randomUUID().toString()
    val channel = registry.channels.getValue(type)

    init {
        require(id == null || original?.config?.channel?.id == type)
    }

    private val title = text(channel.title)
    val form = channel.form(original?.config)
    private val defaultName =
        generateSequence(1) { it + 1 }
            .map {
                if (it == 1) title else title + " " + it
            }
            .first { candidate -> settings.channels.none { it.name == candidate } }
    var name by mutableStateOf(original?.name ?: defaultName)
    var templateIds by mutableStateOf(original?.templateIds.orEmpty())
        private set

    fun select(source: Source, id: String?) {
        templateIds = if (id == null) templateIds - source.id else templateIds + (source.id to id)
    }

    val missingTemplate
        get() = templateIds.any { (source, id) ->
            settings.templates.none { it.sourceId == source && it.id == id }
        }

    val nameFocus = FocusRequester()
    var problem by mutableStateOf<Int?>(null)

    fun read(): SavedChannel? {
        val trimmed = name.trim()
        problem = settings.nameProblem(key, trimmed)
        val config =
            form.read(focus = problem == null) { next ->
                settings.duplicateTarget(key, next)
            }
        if (problem != null) {
            nameFocus.requestFocus()
            return null
        }
        if (missingTemplate) return null
        require(config == null || config.channel.id == channel.id)
        return config?.let {
            SavedChannel(key, trimmed, it, original?.enabled ?: true, templateIds)
        }
    }
}

@Composable
internal fun ChannelEditor(
    draft: ChannelDraft,
    back: () -> Unit,
    save: (SavedChannel) -> Unit,
    delete: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var deleting by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<SavedChannel?>(null) }
    fun submit() {
        val channel = draft.read() ?: return
        focus.clearFocus()
        val original = draft.original
        if (
            draft.settings.agreed &&
                (original == null || !original.config.sameTarget(channel.config))
        ) {
            pending = channel
        } else save(channel)
    }
    EditorPage(stringResource(draft.channel.title), back, action = { draft.form.HelpButton() }) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = {
                draft.name = it
                draft.problem = null
            },
            label = {
                Text(
                    stringResource(
                        CoreR.string.required_field,
                        stringResource(R.string.target_name),
                    ),
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            isError = draft.problem != null,
            supportingText = draft.problem?.let { problem -> { Text(stringResource(problem)) } },
            textStyle = Type.row,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(draft.nameFocus),
        )
        Spacer(Modifier.height(20.dp))
        draft.form.Fields(::submit)
        Spacer(Modifier.height(16.dp))
        for (source in draft.sources) {
            TemplateChoice(draft, source)
        }
        if (draft.missingTemplate) Hint(stringResource(R.string.template_missing), error = true)
        Action(
            stringResource(CoreR.string.save),
            ::submit,
            Modifier.fillMaxWidth().padding(top = 20.dp),
            large = true,
        )
        if (draft.original != null) DeleteAction { deleting = true }
    }
    pending?.let { channel ->
        val summary = channel.name + " · " + channel.route.destination.maskedTarget
        val automatic =
            draft.automaticSources
                .map { stringResource(it.title) }
                .joinToString(stringResource(CoreR.string.list_separator))
        val extra =
            if (automatic.isEmpty()) ""
            else "\n\n" + stringResource(R.string.confirm_all_sources, automatic)
        Confirm(
            stringResource(R.string.confirm_target),
            summary + "\n\n" + stringResource(R.string.confirm_target_hint) + extra,
            stringResource(R.string.confirm_save),
            { pending = null },
        ) {
            pending = null
            save(channel)
        }
    }
    if (deleting) {
        val used = draft.settings.rules.filter { draft.original?.id in it.targets }
        if (used.isEmpty()) {
            Confirm(
                stringResource(R.string.delete_target_title),
                stringResource(R.string.delete_target_hint, draft.original?.name.orEmpty()),
                stringResource(CoreR.string.delete),
                { deleting = false },
                true,
            ) {
                deleting = false
                delete()
            }
        } else {
            Confirm(
                stringResource(R.string.target_used),
                stringResource(R.string.target_used_hint) +
                    "\n\n" +
                    used.joinToString(", ") { it.name },
                stringResource(CoreR.string.got_it),
                { deleting = false },
            )
        }
    }
}

@Composable
private fun TemplateChoice(draft: ChannelDraft, source: Source) {
    val choices = draft.settings.templates.filter { it.sourceId == source.id }
    val current = draft.templateIds[source.id]
    val builtin = stringResource(R.string.template_builtin)
    val heading = stringResource(R.string.template_selection)
    val title =
        if (draft.sources.size == 1) heading else stringResource(source.title) + " · " + heading
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    SettingRow(
        title,
        if (current == null) builtin
        else choices.find { it.id == current }?.name ?: stringResource(CoreR.string.not_configured),
        index = draft.sources.indexOf(source),
        size = draft.sources.size,
        icon = source.icon,
        click = {
            focus.clearFocus()
            expanded = true
        },
    )
    if (expanded) {
        var selected by remember { mutableStateOf(current) }
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { expanded = false },
            {
                draft.select(source, selected)
                expanded = false
            },
        ) {
            Column(Modifier.selectableGroup()) {
                ChoiceOption(builtin, selected == null) { selected = null }
                choices.forEach { value ->
                    ChoiceOption(value.name, selected == value.id) { selected = value.id }
                }
            }
            if (choices.isEmpty()) Hint(stringResource(R.string.template_create_hint))
        }
    }
}
