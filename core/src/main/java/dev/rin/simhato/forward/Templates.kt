package dev.rin.simhato.forward

import androidx.annotation.StringRes
import dev.rin.simhato.core.R
import kotlinx.serialization.Serializable

@Serializable
data class MessageTemplate(
    val id: String,
    val sourceId: String,
    val name: String,
    val pattern: String,
)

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

private val emphasis = Regex("""\*([^*\n]+)\*""")

fun renderTemplate(pattern: String, valueOf: (String) -> String?): List<MessagePart> = buildList {
    var first = true
    for (line in pattern.lineSequence()) {
        val parts = mutableListOf<MessagePart>()
        var hasVariable = false
        var populated = false

        // 只解析模板，变量值中的占位符和格式符按原文发送。
        fun expand(chunk: String, bold: Boolean = false) {
            var start = 0
            for (match in marker.findAll(chunk)) {
                hasVariable = true
                if (start < match.range.first)
                    parts.add(MessagePart(chunk.substring(start, match.range.first), bold))
                val value = valueOf(match.value)
                if (value != null) {
                    populated = true
                    if (value.isNotEmpty()) parts.add(MessagePart(value, bold))
                }
                start = match.range.last + 1
            }
            if (start < chunk.length) parts.add(MessagePart(chunk.substring(start), bold))
        }

        var start = 0
        for (match in emphasis.findAll(line)) {
            expand(line.substring(start, match.range.first))
            expand(match.groupValues[1], bold = true)
            start = match.range.last + 1
        }
        expand(line.substring(start))
        if (hasVariable && !populated) continue
        if (!first) add(MessagePart("\n"))
        first = false
        addAll(parts)
    }
}
