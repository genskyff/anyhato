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

fun forwardingSummary(
    routes: List<Route>,
    granted: Boolean,
    agreed: Boolean,
    enabled: Boolean,
    @StringRes noMatch: Int,
    matches: (Route) -> Boolean,
): ForwardingSummary {
    val candidates = routes.filter { it.enabled && matches(it) }
    val issue =
        when {
            routes.isEmpty() -> R.string.setup_hint
            routes.none { it.enabled } -> R.string.no_targets_on
            !granted -> R.string.missing_access
            candidates.isEmpty() -> noMatch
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

fun SourceState.summary(): ForwardingSummary {
    val active = rules.filter { it.enabled }
    val noMatch = if (active.isEmpty()) R.string.needs_rules else R.string.no_routes
    return forwardingSummary(routes, granted, agreed, enabled, noMatch) { route ->
        if (active.isEmpty()) source.sendAllWithoutRules else active.any { route.id in it.targets }
    }
}
