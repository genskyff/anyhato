package dev.binwalker.anyhato.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.isValid
import dev.binwalker.anyhato.source.sms.R
import java.util.UUID

class RuleDraft(val original: Rule?, state: SmsRuleState, defaultName: (Int) -> String) {
    private fun nextName(state: SmsRuleState, defaultName: (Int) -> String): String {
        val names = state.rules.mapTo(hashSetOf()) { it.name }
        return generateSequence(1) { it + 1 }.map(defaultName).first { it !in names }
    }

    // 进程重建后，旧弹窗的下标对新草稿无效。
    val sessionId = UUID.randomUUID().toString()
    private val initial =
        original
            ?: Rule(
                sessionId,
                nextName(state, defaultName),
                state.routes.mapTo(linkedSetOf()) { it.id },
            )
    var value by mutableStateOf(initial)
    val changed
        get() = value != initial

    fun error(state: SmsRuleState): Int? {
        val rule = value
        val name = rule.name.trim()
        return when {
            name.isEmpty() || name.length > 24 -> R.string.rule_name_error
            state.rules.any { it.id != rule.id && it.name == name } -> R.string.duplicate_rule
            rule.filter?.isValid() == false -> R.string.group_error
            rule.targets.isEmpty() -> R.string.target_required
            else -> null
        }
    }
}
