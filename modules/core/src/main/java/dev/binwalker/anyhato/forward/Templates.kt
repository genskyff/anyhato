package dev.binwalker.anyhato.forward

import androidx.annotation.StringRes
import dev.binwalker.anyhato.core.R
import kotlinx.serialization.Serializable

@Serializable
data class MessageTemplate(
    val id: String,
    val sourceId: String,
    val channelType: String,
    val name: String,
    val pattern: String,
) {
    fun matches(source: String, channel: String) = sourceId == source && channelType == channel
}

class TemplateFormat(val supportsBold: Boolean = false, val supportsSpoilers: Boolean = false) {
    fun bold(value: String) = if (supportsBold) "*$value*" else value

    fun spoiler(value: String) = if (supportsSpoilers) "||$value||" else value

    companion object {
        val Plain = TemplateFormat()
    }
}

interface TemplateVariable {
    val token: String
    @get:StringRes val title: Int
}

private val token = Regex("""\{\{[a-z_][a-z_0-9]*\}\}""")
private val marker = Regex("""${token.pattern}|\{\{|\}\}""")

fun Source.validVariables() =
    variables.all { token.matches(it.token) } &&
        variables.distinctBy { it.token }.size == variables.size

fun Source.patternError(pattern: String): Int? =
    when {
        pattern.isBlank() -> R.string.template_empty
        marker.findAll(pattern).any { match -> variables.none { it.token == match.value } } ->
            R.string.template_unknown_variable
        else -> null
    }

private val fragment = Regex("""${marker.pattern}|\r\n?|\n|\|\||\*""")
private val emphasis = Regex("""\*[^*\r\n]+\*""")

fun TemplateFormat.renderTemplate(
    pattern: String,
    valueOf: (String) -> String?,
): List<MessagePart> = buildList {
    val line = mutableListOf<MessagePart>()
    var hasVariable = false
    var populated = false
    var bold = false
    var spoiler = false
    var pendingBreak: MessagePart? = null

    fun append(text: String) {
        if (text.isNotEmpty()) line.add(MessagePart(text, bold, spoiler))
    }

    fun finishLine() {
        if (!hasVariable || populated) {
            pendingBreak?.let { add(it) }
            addAll(line)
            pendingBreak = MessagePart("\n", spoiler = spoiler)
        }
        line.clear()
        hasVariable = false
        populated = false
    }

    // Treat variable values as literal text even when they contain template syntax
    var start = 0
    for (match in fragment.findAll(pattern)) {
        val pos = match.range.first
        append(pattern.substring(start, pos))
        start = match.range.last + 1
        when (val mark = match.value) {
            "\n",
            "\r",
            "\r\n" -> finishLine()
            "*" ->
                if (supportsBold && (bold || emphasis.matchesAt(pattern, pos))) bold = !bold
                else append(mark)
            "||" ->
                if (supportsSpoilers && (spoiler || pattern.indexOf(mark, start) > start))
                    spoiler = !spoiler
                else append(mark)
            else -> {
                hasVariable = true
                valueOf(mark)?.let {
                    populated = true
                    append(it)
                }
            }
        }
    }
    append(pattern.substring(start))
    finishLine()
}
