package dev.rin.simhato.viewmodel

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import dev.rin.simhato.R
import dev.rin.simhato.channel.Channel
import dev.rin.simhato.data.Settings
import dev.rin.simhato.data.nameProblem
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.forward.Source
import dev.rin.simhato.forward.TemplateVariable
import dev.rin.simhato.forward.patternError
import java.util.UUID

internal class TemplateDraft(
    val source: Source,
    val channel: Channel,
    id: String?,
    settings: Settings,
    text: (Int) -> String,
) {
    val format = channel.templateFormat
    private val templates = settings.templates.filter { it.matches(source.id, channel.id) }
    val original = id?.let { key -> templates.single { it.id == key } }
    val profile = settings.profile(source)
    val usedBy =
        if (id == null) emptyList()
        else settings.channels.filter { it.templateIds[source.id] == id }.map { it.name }
    private val key = id ?: UUID.randomUUID().toString()
    private val builtInName = text(R.string.template_builtin)
    private val initialName =
        original?.name
            ?: generateSequence(1) { it + 1 }
                .map { text(R.string.template_default_name).format(it) }
                .first { candidate -> templates.none { it.name == candidate } }
    private val initialPattern = original?.pattern ?: source.defaultTemplate(format, text)
    var name by mutableStateOf(initialName)
    val content = TextFieldState(initialPattern)
    val pattern
        get() = content.text.toString()

    val changed
        get() = name != initialName || pattern != initialPattern

    val template
        get() = MessageTemplate(key, source.id, channel.id, name.trim(), pattern)

    val nameProblem
        get() =
            if (name.trim() == builtInName) R.string.template_duplicate
            else template.nameProblem(templates)

    val patternProblem
        get() = source.patternError(pattern)

    fun insert(variable: TemplateVariable) {
        content.edit {
            val start = selection.min
            replace(start, selection.max, variable.token)
            selection = TextRange(start + variable.token.length)
        }
    }
}
