package dev.binwalker.anyhato.forward

import androidx.annotation.StringRes
import dev.binwalker.anyhato.core.R

enum class QuickAction {
    OPEN,
    START,
    STOP,
}

data class ForwardingSummary(
    val action: QuickAction,
    @StringRes val issue: Int? = null,
) {
    val running
        get() = action == QuickAction.STOP

    val canToggle
        get() = running || issue == null

    @get:StringRes
    val title
        get() = if (running) R.string.running else R.string.stopped

    @get:StringRes
    val detail
        get() = issue ?: if (running) R.string.forwarding_active else R.string.ready_to_start
}

fun SourceState.summary(available: (SourceRule) -> Boolean = { true }): ForwardingSummary {
    val automatic = source.sendsAll(rules)
    val active = rules.filter { it.enabled }
    val eligible = active.filter(available)
    val candidates = routes.filter { route ->
        route.enabled && (automatic || eligible.any { route.id in it.targets })
    }
    val issue =
        when {
            routes.isEmpty() -> R.string.setup_hint
            routes.none { it.enabled } -> R.string.no_targets_on
            blockedReason != null -> blockedReason
            !granted -> R.string.missing_access
            !automatic && active.isEmpty() -> R.string.needs_rules
            candidates.isEmpty() -> R.string.no_routes
            candidates.none { it.granted } -> R.string.missing_channel_permission
            else -> null
        }
    val action =
        when {
            issue != null || !agreed -> QuickAction.OPEN
            enabled -> QuickAction.STOP
            else -> QuickAction.START
        }
    return ForwardingSummary(action, issue)
}
