package dev.binwalker.anyhato.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.isValidName
import dev.binwalker.anyhato.source.sms.R
import java.util.UUID

class RuleDraft(val original: Rule?, state: SmsUi, defaultName: (Int) -> String) {
    private fun nextName(state: SmsUi, defaultName: (Int) -> String): String {
        val names = state.rules.mapTo(hashSetOf()) { it.name }
        return generateSequence(1) { it + 1 }.map(defaultName).first { it !in names }
    }

    // A restored dialog may still refer to indices from the previous draft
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

    fun error(state: SmsUi): Int? {
        val rule = value
        val name = rule.name.trim()
        return when {
            !name.isValidName() -> R.string.rule_name_error
            state.rules.any { it.id != rule.id && it.name == name } -> R.string.duplicate_rule
            rule.targets.isEmpty() -> R.string.target_required
            else -> null
        }
    }
}
