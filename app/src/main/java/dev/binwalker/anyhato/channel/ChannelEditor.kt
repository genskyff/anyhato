package dev.binwalker.anyhato.channel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.data.Settings
import dev.binwalker.anyhato.forward.Registry
import dev.binwalker.anyhato.forward.Source
import dev.binwalker.anyhato.forward.sendsAll
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import java.util.UUID
import kotlinx.coroutines.launch

internal class ChannelDraft(
    id: String?,
    type: String,
    val settings: Settings,
    registry: Registry,
    text: (Int) -> String,
) {
    val original = id?.let { key -> settings.channels.find { it.id == key } }
    val sources =
        registry.sources.values.filter { source ->
            !settings.agreed ||
                source.id in settings.acceptedSources ||
                source.id in original?.templateIds.orEmpty() ||
                settings.templates.any { it.matches(source.id, type) }
        }
    val automaticSources = sources.filter { source ->
        source.id in settings.acceptedSources && source.sendsAll(settings.rules)
    }
    val usedBy =
        settings.rules
            .filter { id in it.targets }
            .map {
                if (registry.sources.size == 1) it.name else text(it.source.title) + " · " + it.name
            }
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
        require(id == null || choices(source).any { it.id == id })
        templateIds = if (id == null) templateIds - source.id else templateIds + (source.id to id)
    }

    fun choices(source: Source) = settings.templates.filter { it.matches(source.id, channel.id) }

    val missingTemplate
        get() = templateIds.any { (source, id) ->
            settings.templates.none { it.matches(source, channel.id) && it.id == id }
        }

    val nameFocus = FocusRequester()
    var problem by mutableStateOf<Int?>(null)

    fun read(onMissingTemplate: () -> Unit): SavedChannel? {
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
        if (config == null) return null
        if (missingTemplate) {
            onMissingTemplate()
            return null
        }
        require(config.channel.id == channel.id)
        return SavedChannel(key, trimmed, config, original?.enabled ?: true, templateIds)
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
    val scope = rememberCoroutineScope()
    val templateError = remember { BringIntoViewRequester() }
    var pending by remember { mutableStateOf<SavedChannel?>(null) }
    fun submit() {
        val channel =
            draft.read {
                focus.clearFocus()
                scope.launch { templateError.bringIntoView() }
            } ?: return
        focus.clearFocus()
        val original = draft.original
        if (
            draft.settings.agreed &&
                (original == null || !original.config.sameTarget(channel.config))
        ) {
            pending = channel
        } else save(channel)
    }
    EditorPage(
        stringResource(draft.channel.title),
        back,
        action = { draft.form.HelpButton() },
        save = ::submit,
    ) {
        EditorNameField(
            value = draft.name,
            onValueChange = {
                draft.name = it
                draft.problem = null
            },
            label =
                stringResource(CoreR.string.required_field, stringResource(R.string.target_name)),
            modifier = Modifier.focusRequester(draft.nameFocus),
            error = draft.problem,
        )
        Spacer(Modifier.height(20.dp))
        draft.form.Fields(::submit)
        for (source in draft.sources) {
            Spacer(Modifier.height(16.dp))
            TemplateChoice(draft, source)
        }
        if (draft.missingTemplate) {
            Box(Modifier.bringIntoViewRequester(templateError)) {
                Hint(stringResource(R.string.template_missing), error = true)
            }
        }
        draft.original?.let { original ->
            if (draft.usedBy.isEmpty()) {
                DeleteAction(
                    stringResource(R.string.delete_target_title),
                    stringResource(R.string.delete_target_hint, original.name),
                    delete,
                )
            } else {
                DeleteAction(
                    stringResource(R.string.target_used),
                    stringResource(R.string.target_used_hint) +
                        "\n\n" +
                        draft.usedBy.joinToString(stringResource(CoreR.string.list_separator)),
                )
            }
        }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateChoice(draft: ChannelDraft, source: Source) {
    val choices = remember(draft, source) { draft.choices(source) }
    val current = draft.templateIds[source.id]
    val builtin = stringResource(R.string.template_builtin)
    val heading = stringResource(R.string.template_selection)
    val title = stringResource(source.title) + " · " + heading
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = {
            if (it) focus.clearFocus()
            expanded = it
        },
    ) {
        OutlinedTextField(
            value =
                if (current == null) builtin
                else
                    choices.find { it.id == current }?.name
                        ?: stringResource(CoreR.string.not_configured),
            onValueChange = {},
            readOnly = true,
            label = { Text(title) },
            leadingIcon = { Symbol(source.icon) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            textStyle = Type.row,
            shape = RoundedCornerShape(12.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 256.dp),
        ) {
            val selectedItem = remember { BringIntoViewRequester() }
            for (template in listOf(null) + choices) {
                val chosen = current == template?.id
                DropdownMenuItem(
                    text = { Text(template?.name ?: builtin, Modifier.padding(vertical = 4.dp)) },
                    trailingIcon = { if (chosen) Symbol(CoreR.drawable.ic_check, 18) },
                    modifier =
                        Modifier.semantics { selected = chosen }
                            .then(
                                if (chosen) Modifier.bringIntoViewRequester(selectedItem)
                                else Modifier,
                            ),
                    onClick = {
                        draft.select(source, template?.id)
                        expanded = false
                    },
                )
            }
            if (choices.isEmpty()) Hint(stringResource(R.string.template_create_hint))
            LaunchedEffect(expanded) { if (expanded) selectedItem.bringIntoView() }
        }
    }
}
