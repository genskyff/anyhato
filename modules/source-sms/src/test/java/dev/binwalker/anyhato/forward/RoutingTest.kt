package dev.binwalker.anyhato.forward

import org.junit.Assert.*
import org.junit.Test

class RoutingTest {
    private val a = Route("a", Destination("Work", "Chat ••••1111"), 0, "test")
    private val b = Route("b", Destination("Personal", "Chat ••••1111"), 0, "test")
    private val c = Route("c", Destination("Backup", "Chat ••••2222"), 0, "test", enabled = false)
    private val routes = listOf(a, b, c)

    private fun Routing.matches(event: IncomingSms) = matchingTargets(event, routes, rules)

    private fun sms(slot: Int?, body: String = "Parcel ready", sender: String = "+8613512345678") =
        IncomingSms(sender, Sim(slot, "Nagi"), 12, body)

    private val sim1 = Sim(1, "Sora — Example Mobile", subscriptionId = 10)
    private val sim2 = Sim(2, "Sora", true, 20)
    private val cards = listOf(sim1, sim2)

    @Test
    fun noRulesAndAllDisabledBothUseDefaultWithoutReactivatingDisabledTargets() {
        val off = Rule("day", "Daytime", setOf("a"), enabled = false)
        listOf(emptyList(), listOf(off)).forEach { rules ->
            val routing = Routing(routes, rules)
            for (slot in listOf(1, 2, null)) {
                assertEquals(setOf("a", "b"), routing.matches(sms(slot)))
            }
            assertEquals(routing.possible(sim1), routing.matches(sms(1)))
            assertEquals(
                listOf(ForwardPath(cards, emptyList(), listOf(a, b))),
                routing.paths(cards),
            )
        }
    }

    @Test
    fun diagramMergesOnlyRulesWithTheSameActiveEndpoints() {
        val both = Rule("1", "All SIMs", setOf("a", "b", "c"))
        val local = Rule("2", "First slot", setOf("a", "b"), setOf(1))
        val bound =
            Rule("3", "Follow subscription", setOf("a", "b"), subscriptions = mapOf(10 to "Sora"))
        val off = Rule("4", "Disabled", setOf("a"), enabled = false)
        val missing = Rule("5", "Missing SIM", setOf("b"), setOf(3))
        val routing = Routing(routes, listOf(both, local, bound, off, missing))
        assertEquals(
            listOf(
                ForwardPath(cards, listOf(both), listOf(a, b)),
                ForwardPath(listOf(sim1), listOf(local, bound), listOf(a, b)),
            ),
            routing.paths(cards),
        )
        assertTrue(routing.paths(emptyList()).isEmpty())
        assertTrue(Routing(routes, listOf(missing)).paths(cards).isEmpty())
    }

    @Test
    fun replacingSwappingOrDeactivatingACardNeverEnablesFallback() {
        val slot = Rule("1", "Slot", setOf("a"), setOf(2))
        val bound = Rule("2", "Subscriptions", setOf("b"), subscriptions = mapOf(20 to "Sora"))
        val routing = Routing(routes, listOf(slot, bound))
        assertEquals(setOf("a"), routing.slotDependentTargets())
        val replacement = sim2.copy(subscriptionId = 30)
        val moved = sim2.copy(number = 1)
        assertEquals(setOf("a", "b"), routing.possible(sim2))
        assertEquals(setOf("a"), routing.possible(replacement))
        assertEquals(setOf("b"), routing.matches(IncomingSms("A", moved, 23, "SMS")))
        assertTrue(bound.waiting(listOf(sim1, replacement)))
        assertFalse(bound.waiting(listOf(moved)))
        assertTrue(routing.matches(sms(1)).isEmpty())
        assertTrue(routing.matches(sms(null)).isEmpty())
        assertTrue(routing.paths(listOf(sim1)).isEmpty())
        val multi = bound.copy(subscriptions = mapOf(10 to "Nagi", 20 to "Sora"))
        assertFalse(multi.waiting(listOf(sim1)))
        assertEquals(
            listOf(sim1),
            Routing(routes, listOf(multi)).paths(listOf(sim1)).single().cards,
        )
        assertFalse(slot.copy(slots = setOf(1, 2)).waiting(listOf(sim1)))
    }

    @Test
    fun enabledRulesIntersectSlotsAndUnionDistinctMatchingTargets() {
        val a1 = Rule("1", "First SIM", setOf("a", "b", "c"), setOf(1))
        val a2 =
            Rule(
                "2",
                "order",
                setOf("a", "b"),
                filter = FilterGroup(listOf(TextCondition(MatchField.BODY, "order"))),
            )
        val routing = Routing(routes, listOf(a1, a2))
        assertEquals(setOf("a", "b"), routing.matches(sms(1, "order")))
        assertEquals(setOf("a", "b"), routing.matches(sms(2, "order")))
        assertEquals(emptySet<String>(), routing.matches(sms(2, "Hello there")))
        assertEquals(setOf("a", "b"), routing.possible(sim2))
        assertEquals(emptySet<String>(), Routing(routes, listOf(a1)).matches(sms(null)))
        assertTrue(Routing(routes, listOf(a1.copy(targets = setOf("c")))).matches(sms(1)).isEmpty())
    }

    @Test
    fun nestedAllAnyAndNegationCanMatchTheOriginalNumberBeforeMasking() {
        val positive =
            FilterGroup(
                listOf(
                    TextCondition(MatchField.SENDER, "^\\+86135[0-9]{8}$", regex = true),
                    FilterGroup(
                        listOf(
                            TextCondition(MatchField.BODY, "pickup\nwarehouse"),
                            TextCondition(MatchField.BODY, "shipped|dispatched", regex = true),
                        ),
                        Logic.ANY,
                    ),
                    TextCondition(MatchField.BODY, "promo", negated = true),
                    TextCondition(MatchField.CARRIER, "nagi"),
                ),
            )
        assertTrue(positive.isValid())
        assertTrue(positive.matches(sms(1, "Your parcel shipped today")))
        assertTrue(positive.matches(sms(1, "Ready for pickup")))
        assertTrue(positive.matches(sms(1, "Parcel at warehouse")))
        assertFalse(positive.matches(sms(1, "Warehouse promo")))
        assertFalse(positive.matches(sms(1, "shipped", "••••5678")))
        assertFalse(positive.matches(sms(1, "No matching words")))
        assertTrue(positive.copy(negated = true).matches(sms(1, "No matching words")))
    }

    @Test
    fun missingCarrierCannotMatchByNegationOrByMatchingAnEmptyString() {
        val message = IncomingSms("10010", Sim(1, UNKNOWN_CARRIER), 12, "parcel")
        val carrier = TextCondition(MatchField.CARRIER, "Nagi")
        val body = TextCondition(MatchField.BODY, "parcel")
        val unknown = FilterGroup(listOf(carrier), negated = true)
        val rule = Rule("1", "Exclude carrier", setOf("a"), filter = unknown)
        assertTrue(Routing(routes, listOf(rule)).matches(message).isEmpty())
        assertFalse(carrier.copy(negated = true).matches(message))
        assertFalse(carrier.copy(value = ".*", regex = true).matches(message))
        assertFalse(FilterGroup(listOf(unknown, body)).matches(message))
        assertFalse(FilterGroup(listOf(unknown, body), negated = true).matches(message))
        assertTrue(FilterGroup(listOf(unknown, body), Logic.ANY).matches(message))
        assertTrue(
            FilterGroup(listOf(unknown, body.copy(negated = true)), negated = true)
                .matches(message),
        )
    }

    @Test
    fun badPatternsAndEmptyGroupsAreRejectedAndKeywordsAreLiteral() {
        listOf("[", "(?=bad)", "(ab)\\1", "a".repeat(513), " ", "x\ny", "x\ry").forEach {
            assertNotNull(TextCondition(MatchField.BODY, it, true).error())
        }
        assertFalse(FilterGroup(listOf(FilterGroup())).isValid())
        assertFalse(TextCondition(MatchField.BODY, ".*").matches(sms(1)))
        assertTrue(TextCondition(MatchField.BODY, "a.b").matches(sms(1, "A.B")))
    }
}
