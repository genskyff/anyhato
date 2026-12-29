package dev.rin.simhato.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.viewmodel.TemplateDraft

@Composable
internal fun TemplateEditor(
    draft: TemplateDraft,
    previewOnly: Boolean,
    back: () -> Unit,
    save: (MessageTemplate) -> Unit,
    delete: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(!previewOnly) }
    var discarding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val nameFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }
    fun leave() {
        if (draft.changed) discarding = true else back()
    }
    BackHandler(enabled = draft.changed) { leave() }
    val title =
        when {
            !editing -> R.string.template_builtin
            draft.original == null -> R.string.template_add
            else -> R.string.template_edit
        }
    EditorPage(stringResource(title), ::leave) {
        if (editing) {
            TemplateFields(draft, nameFocus, contentFocus)
        }
        TemplatePreview(draft, builtIn = !editing)
        val action = if (editing) CoreR.string.save else R.string.template_from_builtin
        Action(
            stringResource(action),
            {
                when {
                    !editing -> editing = true
                    draft.nameProblem != null -> nameFocus.requestFocus()
                    draft.patternProblem != null -> contentFocus.requestFocus()
                    else -> {
                        focus.clearFocus()
                        save(draft.template)
                    }
                }
            },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            large = true,
        )
        if (draft.original != null) DeleteAction { deleting = true }
    }
    if (discarding) {
        Confirm(
            stringResource(CoreR.string.discard_title),
            stringResource(R.string.template_discard_hint),
            stringResource(CoreR.string.discard),
            { discarding = false },
            true,
        ) {
            discarding = false
            back()
        }
    }
    if (deleting) {
        val original = checkNotNull(draft.original)
        if (draft.usedBy.isEmpty()) {
            Confirm(
                stringResource(R.string.template_delete),
                stringResource(R.string.template_delete_hint, original.name),
                stringResource(CoreR.string.delete),
                { deleting = false },
                true,
            ) {
                deleting = false
                delete(original.id)
            }
        } else {
            Confirm(
                stringResource(R.string.template_in_use),
                stringResource(R.string.template_in_use_hint) +
                    "\n\n" +
                    draft.usedBy.joinToString(stringResource(CoreR.string.list_separator)),
                stringResource(CoreR.string.got_it),
                { deleting = false },
            )
        }
    }
}

@Composable
private fun TemplateFields(
    draft: TemplateDraft,
    nameFocus: FocusRequester,
    contentFocus: FocusRequester,
) {
    val nameProblem = draft.nameProblem
    val patternProblem = draft.patternProblem
    val shape = RoundedCornerShape(12.dp)
    if (draft.usedBy.isNotEmpty()) {
        Hint(
            stringResource(
                R.string.template_usage,
                draft.usedBy.joinToString(stringResource(CoreR.string.list_separator)),
            ),
        )
        Spacer(Modifier.height(12.dp))
    }
    OutlinedTextField(
        value = draft.name,
        onValueChange = { draft.name = it },
        label = { Text(stringResource(R.string.template_name)) },
        singleLine = true,
        isError = nameProblem != null,
        supportingText = nameProblem?.let { { Text(stringResource(it)) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        textStyle = Type.row,
        shape = shape,
        modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
    )
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        state = draft.content,
        label = { Text(stringResource(R.string.template_text)) },
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4, maxHeightInLines = 9),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        isError = patternProblem != null,
        supportingText = patternProblem?.let { { Text(stringResource(it)) } },
        textStyle = Type.paragraph,
        shape = shape,
        modifier = Modifier.fillMaxWidth().focusRequester(contentFocus),
    )
    var expanded by rememberSaveable { mutableStateOf(false) }
    val variables = draft.source.variables
    val action =
        if (variables.size <= 3) null
        else stringResource(if (expanded) R.string.template_fewer else R.string.template_more)
    SectionLabel(stringResource(R.string.template_variables), action) { expanded = !expanded }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (if (expanded) variables else variables.take(3)).forEach { variable ->
            AssistChip(
                onClick = { draft.insert(variable) },
                label = { Text(stringResource(variable.title), style = Type.label) },
                shape = RoundedCornerShape(12.dp),
            )
        }
    }
    Hint(stringResource(R.string.template_hint))
}

@Composable
private fun TemplatePreview(draft: TemplateDraft, builtIn: Boolean) {
    val examples = draft.source.examples
    var index by rememberSaveable { mutableIntStateOf(0) }
    val resources = LocalResources.current
    SectionLabel(stringResource(R.string.template_preview))
    if (examples.size > 1) {
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChoiceGroup(examples.map { stringResource(it) }) { i, title, modifier ->
                CompactChoice(
                    title,
                    i == index,
                    modifier,
                    first = i == 0,
                    last = i == examples.lastIndex,
                ) {
                    index = i
                }
            }
        }
    }
    if (!builtIn && draft.patternProblem != null) return
    val pattern = if (builtIn) draft.source.defaultTemplate(resources::getString) else draft.pattern
    val parts =
        remember(draft, pattern, index, LocalConfiguration.current.locales) {
            draft.profile.preview(examples[index], pattern, resources::getString)
        }
    val c = MaterialTheme.colorScheme
    if (parts.all { it.value.isBlank() }) {
        Hint(stringResource(R.string.template_preview_empty), error = true)
    } else {
        val content = buildAnnotatedString {
            for (part in parts) {
                if (part.bold)
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part.value) }
                else append(part.value)
            }
        }
        Text(
            content,
            Modifier.fillMaxWidth()
                .padding(vertical = 6.dp)
                .background(c.surfaceContainer, RoundedCornerShape(16.dp))
                .padding(16.dp),
            style = Type.paragraph.digits,
        )
    }
    Hint(stringResource(R.string.template_sample_hint))
}
