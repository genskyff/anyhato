package dev.rin.simhato.forward

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusTest {
    @Test
    fun firstRunRequiresConfigurationThenSmsAccessThenConsent() {
        val none = Access(false, false)
        val smsOnly = Access(true, false)
        assertEquals(Status.SETUP, forwardingStatus(false, none.sms, false, false))
        assertEquals(Status.GRANT, forwardingStatus(true, none.sms, false, false))
        assertEquals(Status.STOPPED, forwardingStatus(true, smsOnly.sms, false, false))
        assertEquals(Status.STOPPED, forwardingStatus(true, smsOnly.sms, false, true))
        assertEquals(Status.RUNNING, forwardingStatus(true, smsOnly.sms, true, true))
    }

    @Test
    fun missingPermissionOnlyInterruptsAnEnabledRoute() {
        listOf(Access(false, true), Access(false, false)).forEach { access ->
            assertEquals(Status.GRANT, forwardingStatus(true, access.sms, false, false))
            assertEquals(Status.INTERRUPTED, forwardingStatus(true, access.sms, true, true))
            assertEquals(Status.STOPPED, forwardingStatus(true, access.sms, true, false))
        }
    }

    @Test
    fun phoneAccessOnlyAffectsIdentifyingTheReceivingSim() {
        val smsOnly = Access(true, false)
        val routing = Routing(listOf(Route("a", Destination("Example", "••••7890"))), emptyList())
        val slot = Rule("s", "slot", setOf("a"), slots = setOf(1))
        val bound = Rule("b", "bound", setOf("a"), subscriptions = mapOf(10 to "Test"))
        fun summary(vararg rules: Rule) =
            Routing(routing.routes, rules.toList()).summary(smsOnly, true, true, emptyList())

        assertEquals(QuickAction.START, routing.summary(smsOnly, true, false, emptyList()).action)
        assertEquals(Status.RUNNING, summary().status)
        assertEquals(Status.RUNNING, summary(slot).status)
        assertEquals(Status.STOPPED, summary(bound).status)
        assertEquals(QuickAction.STOP, summary(bound).action)
        assertEquals(Status.RUNNING, summary(bound, slot).status)
    }

    @Test
    fun unrelatedEnabledTargetDoesNotMakeARuleUsable() {
        val routes =
            listOf(
                Route("on", Destination("A", "••••0001")),
                Route("off", Destination("B", "••••0002"), enabled = false),
            )
        val disabled = Rule("f", "Inactive", setOf("off"))
        val bound = Rule("b", "Bound", setOf("on"), subscriptions = mapOf(10 to "Card"))
        fun summary(vararg rules: Rule) =
            Routing(routes, rules.toList()).summary(Access(true, false), true, true, emptyList())

        assertEquals(Status.STOPPED, summary(disabled).status)
        assertEquals(QuickAction.STOP, summary(disabled).action)
        assertEquals(Status.STOPPED, summary(disabled, bound).status)
        assertEquals(Status.RUNNING, summary(disabled.copy(enabled = false)).status)
    }

    @Test
    fun quickControlsFollowTheSwitchWithoutSkippingConsentOrMissingAccess() {
        val target = Route("a", Destination("Example", "••••7890"))
        val granted = Access(true, true)
        val missing = Access(false, true)
        val ready = Routing(listOf(target), emptyList())
        val card = listOf(Sim(1, "test"))
        assertEquals(QuickAction.OPEN, ready.summary(granted, false, false, card).action)
        assertEquals(QuickAction.OPEN, ready.summary(missing, true, false, card).action)
        assertEquals(QuickAction.STOP, ready.summary(missing, true, true, card).action)
        assertEquals(QuickAction.START, ready.summary(granted, true, false, card).action)
        val disabled =
            Routing(listOf(target.copy(enabled = false)), emptyList())
                .summary(granted, true, true, card)
        assertEquals(Status.STOPPED, disabled.status)
        assertEquals(QuickAction.STOP, disabled.action)
        val rule = Rule("r", "test", setOf("a"), slots = setOf(2))
        assertEquals(
            Status.STOPPED,
            Routing(listOf(target), listOf(rule)).summary(granted, true, true, card).status,
        )
        assertEquals(
            Status.RUNNING,
            Routing(listOf(target), listOf(rule.copy(enabled = false)))
                .summary(granted, true, true, card)
                .status,
        )
    }
}
