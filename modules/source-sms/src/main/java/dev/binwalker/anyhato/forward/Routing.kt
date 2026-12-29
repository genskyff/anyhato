package dev.binwalker.anyhato.forward

import kotlinx.serialization.Serializable

@Serializable
@kotlinx.serialization.SerialName("sms")
data class Rule(
    override val id: String,
    override val name: String,
    override val targets: Set<String>,
    val slots: Set<Int> = emptySet(),
    val filter: FilterGroup? = null,
    override val enabled: Boolean = true,
    val subscriptions: Map<Int, String> = emptyMap(),
) : SourceRule {
    override val source
        get() = SmsSource

    override fun matches(event: SourceEvent) =
        event is IncomingSms && accepts(event.sim) && filter?.matches(event) != false

    override fun isValid() = filter?.isValid() != false

    override fun withEnabled(enabled: Boolean) = copy(enabled = enabled)

    init {
        require(slots.isEmpty() || subscriptions.isEmpty())
    }

    fun accepts(sim: Sim?): Boolean =
        when {
            subscriptions.isNotEmpty() -> sim?.subscriptionId?.let { it in subscriptions } == true
            slots.isNotEmpty() -> sim?.number?.let { it in slots } == true
            else -> true
        }

    val restrictsCards
        get() = slots.isNotEmpty() || subscriptions.isNotEmpty()

    fun waiting(cards: List<Sim>): Boolean = restrictsCards && cards.none(::accepts)
}

data class ForwardPath(
    val cards: List<Sim>,
    val rules: List<Rule>,
    val targets: List<Route>,
)

class Routing(val routes: List<Route>, val rules: List<Rule>) {
    // 缺卡时保留启用的规则，防止回退到全量转发。
    val activeRules = rules.filter { it.enabled }
    internal val rulesWithoutPhone
        get() = activeRules.filter { it.subscriptions.isEmpty() }

    fun matches(sms: IncomingSms): Set<String> = matchingTargets(sms, routes, rules)

    fun possible(sim: Sim?): Set<String> {
        val selected =
            if (activeRules.isEmpty()) null
            else activeRules.filter { it.accepts(sim) }.flatMapTo(mutableSetOf()) { it.targets }
        return activeTargets(selected).mapTo(linkedSetOf()) { it.id }
    }

    internal fun slotDependentTargets(): Set<String> {
        // 广播可能携带卡槽。已有不限卡规则的目标无需等待卡槽信息。
        val selected = rulesWithoutPhone.flatMapTo(mutableSetOf()) { it.targets }
        return activeTargets(selected).mapTo(mutableSetOf()) { it.id } - possible(null)
    }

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
        it.enabled && it.granted && (selected == null || it.id in selected)
    }
}
