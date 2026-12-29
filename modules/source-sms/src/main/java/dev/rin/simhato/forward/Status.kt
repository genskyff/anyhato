package dev.rin.simhato.forward

import dev.rin.simhato.core.R

data class Access(val sms: Boolean, val phone: Boolean)

fun Routing.summary(
    access: Access,
    agreed: Boolean,
    enabled: Boolean,
    cards: List<Sim>,
): ForwardingSummary {
    val available = activeRules.filter { rule ->
        if (access.phone) !rule.waiting(cards) else rule.subscriptions.isEmpty()
    }
    return forwardingSummary(routes, access.sms, agreed, enabled, R.string.no_routes) { route ->
        activeRules.isEmpty() || available.any { route.id in it.targets }
    }
}
