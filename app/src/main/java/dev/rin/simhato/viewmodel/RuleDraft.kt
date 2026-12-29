package dev.rin.simhato.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.rin.simhato.R
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.isValid
import java.util.UUID

internal class RuleDraft(val original: Rule?, state: HomeState, defaultName: (Int) -> String) {
    private fun nextName(state: HomeState, defaultName: (Int) -> String): String {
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

    fun error(state: HomeState): Int? {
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
