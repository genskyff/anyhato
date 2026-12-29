package dev.rin.simhato.forward

import androidx.annotation.StringRes
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.source.sms.R

data class Access(val sms: Boolean, val phone: Boolean)

fun Routing.summary(
    access: Access,
    agreed: Boolean,
    enabled: Boolean,
    cards: List<Sim>,
): ForwardingSummary =
    forwardingSummary(
        routes.isNotEmpty(),
        access.sms,
        agreed,
        enabled,
        running =
            when {
                activeRules.isNotEmpty() -> R.string.running_rules
                rules.isNotEmpty() -> R.string.running_default
                else -> R.string.running_all
            },
        stopped = R.string.stopped_hint,
        denied = R.string.missing_sms,
        needAccess = R.string.need_sms,
    ) {
        pauseReason(access, cards)
    }

@StringRes
private fun Routing.pauseReason(access: Access, cards: List<Sim>): Int? {
    if (routes.none { it.enabled }) return CoreR.string.no_targets_on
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
