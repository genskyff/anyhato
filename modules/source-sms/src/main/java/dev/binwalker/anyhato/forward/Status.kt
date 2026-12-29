package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.core.R

data class Access(val sms: Boolean, val phone: Boolean)

fun Routing.summary(
    access: Access,
    agreed: Boolean,
    enabled: Boolean,
    cards: List<Sim>,
): ForwardingSummary {
    val available =
        if (access.phone) activeRules.filterNot { it.waiting(cards) } else rulesWithoutPhone
    return forwardingSummary(routes, access.sms, agreed, enabled, R.string.no_routes) { route ->
        activeRules.isEmpty() || available.any { route.id in it.targets }
    }
}
