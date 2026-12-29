package dev.rin.simhato.forward

import androidx.annotation.StringRes
import dev.rin.simhato.core.R

enum class Status {
    SETUP,
    GRANT,
    STOPPED,
    RUNNING,
    INTERRUPTED,
}

enum class QuickAction {
    OPEN,
    START,
    STOP,
}

data class ForwardingSummary(
    val status: Status,
    @StringRes val title: Int,
    @StringRes val detail: Int,
    val action: QuickAction,
)

fun forwardingStatus(
    configured: Boolean,
    granted: Boolean,
    agreed: Boolean,
    enabled: Boolean,
): Status =
    when {
        !configured -> Status.SETUP
        !granted && !agreed -> Status.GRANT
        !enabled || !agreed -> Status.STOPPED
        !granted -> Status.INTERRUPTED
        else -> Status.RUNNING
    }

fun forwardingSummary(
    configured: Boolean,
    granted: Boolean,
    agreed: Boolean,
    enabled: Boolean,
    @StringRes running: Int = R.string.forwarding_active,
    @StringRes stopped: Int = R.string.forwarding_off,
    @StringRes denied: Int = R.string.missing_access,
    @StringRes needAccess: Int = R.string.missing_access,
    pauseReason: () -> Int?,
): ForwardingSummary {
    val status = forwardingStatus(configured, granted, agreed, enabled)
    val action =
        when {
            !agreed || !configured -> QuickAction.OPEN
            enabled -> QuickAction.STOP
            !granted -> QuickAction.OPEN
            else -> QuickAction.START
        }
    val (title, detail) =
        when (status) {
            Status.SETUP -> R.string.setup to R.string.setup_hint
            Status.GRANT -> R.string.grant to R.string.grant_hint
            Status.STOPPED ->
                R.string.stopped to
                    when {
                        !agreed -> R.string.ready_to_start
                        !granted -> needAccess
                        else -> stopped
                    }
            Status.INTERRUPTED -> R.string.interrupted to denied
            Status.RUNNING -> {
                val paused = pauseReason()
                if (paused != null)
                    return ForwardingSummary(Status.STOPPED, R.string.paused, paused, action)
                R.string.running to running
            }
        }
    return ForwardingSummary(status, title, detail, action)
}

fun SourceState.summary() =
    forwardingSummary(routes.isNotEmpty(), granted, agreed, enabled) {
        val active = rules.filter { it.enabled }
        when {
            routes.none { it.enabled } -> R.string.no_targets_on
            active.isEmpty() && source.sendAllWithoutRules -> null
            routes.any { target -> target.enabled && active.any { target.id in it.targets } } ->
                null
            else -> R.string.needs_rules
        }
    }
