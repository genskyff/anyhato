package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.MessagePart
import dev.binwalker.anyhato.forward.MessageTemplate
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits
import dev.binwalker.anyhato.viewmodel.TemplateDraft
import kotlin.random.Random

@Composable
internal fun TemplateEditor(
    draft: TemplateDraft,
    previewOnly: Boolean,
    back: () -> Unit,
    save: (MessageTemplate) -> Unit,
    delete: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(!previewOnly) }
    val focus = LocalFocusManager.current
    val nameFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }
    val title =
        when {
            !editing -> R.string.template_builtin
            draft.original == null -> R.string.template_add
            else -> R.string.template_edit
        }
    fun submit() {
        when {
            draft.nameProblem != null -> nameFocus.requestFocus()
            draft.patternProblem != null -> contentFocus.requestFocus()
            else -> {
                focus.clearFocus()
                save(draft.template)
            }
        }
    }
    EditorPage(
        stringResource(title),
        back,
        save = if (editing) ::submit else null,
        discardHint = if (draft.changed) stringResource(R.string.template_discard_hint) else null,
    ) {
        SectionLabel(templateScope(draft.source, draft.channel))
        if (editing) {
            TemplateFields(draft, nameFocus, contentFocus)
        }
        TemplatePreview(draft, builtIn = !editing)
        if (!editing) {
            Action(
                stringResource(R.string.template_from_builtin),
                { editing = true },
                Modifier.fillMaxWidth().padding(top = 16.dp),
                large = true,
            )
        }
        draft.original?.let { original ->
            if (draft.usedBy.isEmpty()) {
                DeleteAction(
                    stringResource(R.string.template_delete),
                    stringResource(R.string.template_delete_hint, original.name),
                ) {
                    delete(original.id)
                }
            } else {
                DeleteAction(
                    stringResource(R.string.template_in_use),
                    stringResource(R.string.template_in_use_hint) +
                        "\n\n" +
                        draft.usedBy.joinToString(stringResource(CoreR.string.list_separator)),
                )
            }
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
    EditorNameField(
        value = draft.name,
        onValueChange = { draft.name = it },
        label = stringResource(R.string.template_name),
        modifier = Modifier.focusRequester(nameFocus),
        error = nameProblem,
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
    val hint =
        when {
            draft.format.supportsBold && draft.format.supportsSpoilers -> R.string.template_hint
            draft.format.supportsBold -> R.string.template_bold_hint
            draft.format.supportsSpoilers -> R.string.template_hidden_hint
            else -> R.string.template_plain_hint
        }
    Hint(stringResource(hint))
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
    val pattern =
        if (builtIn) draft.source.defaultTemplate(draft.format, resources::getString)
        else draft.pattern
    val parts =
        remember(draft, pattern, index, builtIn, LocalConfiguration.current.locales) {
            draft.profile.preview(examples[index], pattern, draft.format, resources::getString)
        }
    if (parts.all { it.value.isBlank() }) {
        Hint(stringResource(R.string.template_preview_empty), error = true)
    } else {
        PreviewMessage(parts)
    }
    Hint(
        stringResource(
            if (parts.any { it.spoiler }) R.string.template_spoiler_hint
            else R.string.template_sample_hint,
        ),
    )
}

@Composable
private fun PreviewMessage(parts: List<MessagePart>) {
    val c = MaterialTheme.colorScheme
    val revealed = remember(parts) { mutableStateSetOf<Int>() }
    val content =
        remember(parts) {
            buildAnnotatedString {
                var hidden = false
                for (part in parts) {
                    if (part.spoiler != hidden) {
                        hidden = part.spoiler
                        if (hidden) {
                            val start = length
                            pushLink(
                                LinkAnnotation.Clickable("spoiler-$start") {
                                    if (!revealed.add(start)) revealed.remove(start)
                                },
                            )
                        } else pop()
                    }
                    if (part.bold)
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part.value) }
                    else append(part.value)
                }
                if (hidden) pop()
            }
        }
    var layout by remember(content) { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val dust by remember(density, c.onSurface) { lazy { density.spoilerBrush(c.onSurface) } }
    BasicText(
        content,
        Modifier.fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(c.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .drawWithCache {
                val mask = layout?.spoilerMask(revealed)
                if (mask == null || mask.isEmpty)
                    return@drawWithCache onDrawWithContent { drawContent() }
                onDrawWithContent {
                    drawContent()
                    drawPath(mask, c.surfaceContainer)
                    drawPath(mask, dust)
                }
            },
        style = Type.paragraph.digits.copy(color = c.onSurface),
        onTextLayout = { layout = it },
    )
}

private fun Density.spoilerBrush(ink: Color): Brush {
    val width = 168.dp.roundToPx()
    val height = 39.dp.roundToPx()
    val tile = ImageBitmap(width, height)
    val canvas = Canvas(tile)
    val paint = Paint()
    val random = Random(0)
    repeat(980) {
        paint.color = ink.copy(alpha = 0.16f + random.nextFloat() * 0.84f)
        canvas.drawCircle(
            Offset(random.nextFloat() * width, random.nextFloat() * height),
            (0.4f + random.nextFloat() * 0.6f).dp.toPx(),
            paint,
        )
    }
    return ShaderBrush(ImageShader(tile, TileMode.Mirror, TileMode.Repeated))
}

private fun TextLayoutResult.spoilerMask(revealed: Set<Int>): Path {
    val mask = Path()
    val text = layoutInput.text
    for (link in text.getLinkAnnotations(0, text.length)) {
        if (link.start in revealed) continue
        // Newlines would extend the spoiler mask to the edge of the line
        for (line in getLineForOffset(link.start)..getLineForOffset(link.end - 1)) {
            val start = maxOf(link.start, getLineStart(line))
            val end = minOf(link.end, getLineEnd(line, visibleEnd = true))
            if (start < end) mask.addPath(getPathForRange(start, end))
        }
    }
    return mask
}
