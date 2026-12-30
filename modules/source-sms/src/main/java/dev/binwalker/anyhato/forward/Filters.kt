package dev.binwalker.anyhato.forward

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import dev.binwalker.anyhato.source.sms.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class MatchField(@androidx.annotation.StringRes val title: Int) {
    SENDER(R.string.sender),
    BODY(R.string.message_body),
    CARRIER(R.string.carrier),
}

enum class Logic {
    ALL,
    ANY,
}

@Serializable
sealed interface Condition {
    val negated: Boolean

    fun matches(sms: IncomingSms): Boolean = evaluate(sms) == true

    // Negating a filter must not turn a missing carrier into a match
    fun evaluate(sms: IncomingSms): Boolean?
}

@Serializable
@SerialName("group")
data class FilterGroup(
    val children: List<Condition> = emptyList(),
    val logic: Logic = Logic.ALL,
    override val negated: Boolean = false,
) : Condition {
    override fun evaluate(sms: IncomingSms): Boolean? {
        if (children.isEmpty()) return false
        var unknown = false
        for (child in children) {
            when (child.evaluate(sms)) {
                false -> if (logic == Logic.ALL) return negated
                true -> if (logic == Logic.ANY) return !negated
                null -> unknown = true
            }
        }
        if (unknown) return null
        return (logic == Logic.ALL) != negated
    }
}

@Serializable
@SerialName("text")
data class TextCondition(
    val field: MatchField,
    val value: String,
    val regex: Boolean = false,
    override val negated: Boolean = false,
) : Condition {
    // RE2/J avoids backtracking that could exceed the broadcast time limit
    private val pattern by lazy { if (regex) Pattern.compile(value) else null }
    private val keywords by lazy { value.lines().map(String::trim).filter(String::isNotEmpty) }

    fun error(): Int? {
        if (regex && value.any { it == '\n' || it == '\r' }) return R.string.regex_line_break
        if (value.isBlank()) return if (regex) R.string.regex_empty else R.string.keyword_empty
        if (value.length > 512) return R.string.condition_too_long
        return try {
            pattern
            null
        } catch (_: PatternSyntaxException) {
            R.string.bad_pattern
        }
    }

    override fun evaluate(sms: IncomingSms): Boolean? {
        val actual =
            when (field) {
                MatchField.SENDER -> sms.sender
                MatchField.BODY -> sms.body
                MatchField.CARRIER ->
                    sms.sim.carrier.ifBlank {
                        return null
                    }
            }
        val match =
            pattern?.matcher(actual)?.find()
                ?: keywords.any { actual.contains(it, ignoreCase = true) }
        return match != negated
    }
}

fun Condition.isValid(): Boolean =
    when (this) {
        is TextCondition -> error() == null
        is FilterGroup -> children.isNotEmpty() && children.all { it.isValid() }
    }
