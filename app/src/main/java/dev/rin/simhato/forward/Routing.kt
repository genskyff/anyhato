package dev.rin.simhato.forward

import kotlinx.serialization.Serializable

@Serializable
internal data class Rule(
    val id: String,
    val name: String,
    val targets: Set<String>,
    val slots: Set<Int> = emptySet(),
    val filter: FilterGroup? = null,
    val enabled: Boolean = true,
    val subscriptions: Map<Int, String> = emptyMap(),
) {
    init {
        require(slots.isEmpty() || subscriptions.isEmpty())
    }

    fun accepts(sim: Sim?): Boolean =
        when {
            subscriptions.isNotEmpty() -> sim?.subscriptionId?.let { it in subscriptions } == true
            slots.isNotEmpty() -> sim?.number?.let { it in slots } == true
            else -> true
        }

    fun waiting(cards: List<Sim>): Boolean =
        (slots.isNotEmpty() || subscriptions.isNotEmpty()) && cards.none(::accepts)
}

internal data class ForwardPath(
    val cards: List<Sim>,
    val rules: List<Rule>,
    val targets: List<Route>,
)

internal class Routing(val routes: List<Route>, val rules: List<Rule>) {
    // 缺卡时保留启用的规则，防止回退到全量转发。
    val activeRules = rules.filter { it.enabled }

    fun matches(sms: IncomingSms): Set<String> =
        select(sms.sim) { it.filter?.matches(sms) != false }

    fun possible(sim: Sim?): Set<String> = select(sim) { true }

    fun paths(cards: List<Sim>): List<ForwardPath> {
        if (cards.isEmpty()) return emptyList()
        if (activeRules.isEmpty()) {
            val targets = activeTargets(null)
            return if (targets.isEmpty()) emptyList()
            else listOf(ForwardPath(cards, emptyList(), targets))
        }
        val groups = linkedMapOf<Pair<List<Sim>, List<Route>>, MutableList<Rule>>()
        for (rule in activeRules) {
            val sources = cards.filter(rule::accepts)
            val targets = activeTargets(rule.targets)
            if (sources.isNotEmpty() && targets.isNotEmpty())
                groups.getOrPut(sources to targets) { mutableListOf() } += rule
        }
        return groups.map { (ends, via) -> ForwardPath(ends.first, via, ends.second) }
    }

    private fun activeTargets(selected: Set<String>?) = routes.filter {
        it.enabled && (selected == null || it.id in selected)
    }

    private inline fun select(sim: Sim?, matches: (Rule) -> Boolean): Set<String> {
        val selected =
            if (activeRules.isEmpty()) null
            else
                buildSet<String> {
                    for (rule in activeRules) {
                        if (rule.accepts(sim) && matches(rule)) addAll(rule.targets)
                    }
                }
        return activeTargets(selected).mapTo(linkedSetOf()) { it.id }
    }
}
