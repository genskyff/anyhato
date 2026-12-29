package dev.rin.simhato.forward

import androidx.annotation.StringRes
import dev.rin.simhato.R

internal data class Access(val sms: Boolean, val phone: Boolean)

internal enum class Status {
    SETUP,
    GRANT,
    STOPPED,
    RUNNING,
    INTERRUPTED,
}

internal fun forwardingStatus(
    configured: Boolean,
    access: Access,
    agreed: Boolean,
    enabled: Boolean,
): Status =
    when {
        !configured -> Status.SETUP
        !access.sms && !agreed -> Status.GRANT
        !enabled || !agreed -> Status.STOPPED
        !access.sms -> Status.INTERRUPTED
        else -> Status.RUNNING
    }

internal enum class QuickAction {
    OPEN,
    START,
    STOP,
}

internal data class ForwardingSummary(
    val status: Status,
    @StringRes val title: Int,
    @StringRes val detail: Int,
    val action: QuickAction,
)

internal fun Routing.summary(
    access: Access,
    agreed: Boolean,
    enabled: Boolean,
    cards: List<Sim>,
): ForwardingSummary {
    val status = forwardingStatus(routes.isNotEmpty(), access, agreed, enabled)
    val action =
        when {
            !agreed || routes.isEmpty() -> QuickAction.OPEN
            enabled -> QuickAction.STOP
            !access.sms -> QuickAction.OPEN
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
                        !access.sms -> R.string.need_sms
                        else -> R.string.stopped_hint
                    }
            Status.INTERRUPTED -> R.string.interrupted to R.string.missing_sms
            Status.RUNNING -> {
                val paused = pauseReason(access, cards)
                if (paused != null)
                    return ForwardingSummary(Status.STOPPED, R.string.paused, paused, action)
                R.string.running to
                    when {
                        activeRules.isNotEmpty() -> R.string.running_rules
                        rules.isNotEmpty() -> R.string.running_default
                        else -> R.string.running_all
                    }
            }
        }
    return ForwardingSummary(status, title, detail, action)
}

@StringRes
private fun Routing.pauseReason(access: Access, cards: List<Sim>): Int? {
    if (routes.none { it.enabled }) return R.string.no_targets_on
    if (activeRules.isEmpty()) return null
    var hasSource = false
    for (rule in activeRules) {
        val usable = if (access.phone) !rule.waiting(cards) else rule.subscriptions.isEmpty()
        if (!usable) continue
        hasSource = true
        if (routes.any { it.enabled && it.id in rule.targets }) return null
    }
    return when {
        hasSource -> R.string.no_routes
        access.phone -> R.string.waiting_card
        else -> R.string.need_phone
    }
}
