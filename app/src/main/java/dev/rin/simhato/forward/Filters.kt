package dev.rin.simhato.forward

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import dev.rin.simhato.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal enum class MatchField(@androidx.annotation.StringRes val title: Int) {
    SENDER(R.string.sender),
    BODY(R.string.message_body),
    CARRIER(R.string.carrier),
}

internal enum class Logic {
    ALL,
    ANY,
}

@Serializable
internal sealed interface Condition {
    val negated: Boolean
    val count: Int

    fun matches(sms: IncomingSms): Boolean = evaluate(sms) == true

    // 保留未知状态，避免取反时误匹配缺失的运营商。
    fun evaluate(sms: IncomingSms): Boolean?
}

@Serializable
@SerialName("group")
internal data class FilterGroup(
    val children: List<Condition> = emptyList(),
    val logic: Logic = Logic.ALL,
    override val negated: Boolean = false,
) : Condition {
    override val count
        get() = children.sumOf { it.count }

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
internal data class TextCondition(
    val field: MatchField,
    val value: String,
    val regex: Boolean = false,
    override val negated: Boolean = false,
) : Condition {
    override val count
        get() = 1

    // RE2/J 避免正则回溯耗尽广播处理时间。
    private val pattern by lazy { if (regex) Pattern.compile(value) else null }
    private val keywords by lazy { value.lines().map(String::trim).filter(String::isNotEmpty) }

    fun error(): Int? {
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

internal fun Condition.isValid(): Boolean =
    when (this) {
        is TextCondition -> error() == null
        is FilterGroup -> children.isNotEmpty() && children.all { it.isValid() }
    }
