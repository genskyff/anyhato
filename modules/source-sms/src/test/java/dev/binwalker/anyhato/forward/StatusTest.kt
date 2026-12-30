package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.core.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusTest {
    private val target = Route("a", Destination("Example", "••••7890"), 0, "test")
    private val ready = Routing(listOf(target), emptyList())
    private val sms = Access(true, false)

    @Test
    fun missingAccessHasTheSameResultBeforeAndAfterConsent() {
        val missing = ready.summary(Access(false, false), false, false, emptyList())
        assertEquals(R.string.missing_access, missing.detail)
        assertEquals(R.string.stopped, missing.title)
        assertEquals(QuickAction.OPEN, missing.action)
        assertFalse(missing.canToggle)
        for (phone in listOf(false, true)) {
            for (enabled in listOf(false, true)) {
                assertEquals(
                    missing,
                    ready.summary(Access(false, phone), true, enabled, emptyList()),
                )
            }
        }
    }

    @Test
    fun firstStartRequiresConsentAndTheTileCannotBypassIt() {
        val unconfigured = Routing(emptyList(), emptyList()).summary(sms, false, false, emptyList())
        assertFalse(unconfigured.canToggle)
        assertEquals(R.string.setup_hint, unconfigured.detail)
        val first = ready.summary(sms, false, false, emptyList())
        assertTrue(first.canToggle)
        assertFalse(first.running)
        assertEquals(QuickAction.OPEN, first.action)
        assertEquals(QuickAction.START, ready.summary(sms, true, false, emptyList()).action)
        val active = ready.summary(sms, true, true, emptyList())
        assertTrue(active.running)
        assertEquals(QuickAction.STOP, active.action)
        assertEquals(R.string.forwarding_active, active.detail)
    }

    @Test
    fun optionalPhoneAccessOnlyBlocksRulesThatRequireIt() {
        val slot = Rule("s", "slot", setOf("a"), slots = setOf(1))
        val bound = Rule("b", "bound", setOf("a"), subscriptions = mapOf(10 to "Test"))
        fun summary(vararg rules: Rule) =
            Routing(ready.routes, rules.toList()).summary(sms, true, true, emptyList())

        assertTrue(summary().running)
        assertTrue(summary(slot).running)
        assertFalse(summary(bound).canToggle)
        assertEquals(R.string.no_routes, summary(bound).detail)
        assertTrue(summary(bound, slot).running)
        val missing = Routing(ready.routes, listOf(slot))
        assertFalse(
            missing.summary(Access(true, true), true, true, listOf(Sim(2, "Test"))).canToggle,
        )
        assertTrue(missing.summary(Access(true, true), true, true, listOf(Sim(1, "Test"))).running)
    }

    @Test
    fun onlyReachableTargetsCountAndDisablingAllRulesKeepsTheSmsDefault() {
        val off = target.copy(id = "off", enabled = false)
        val denied = target.copy(id = "denied", granted = false)
        val selected = Rule("f", "Inactive", setOf(off.id))
        fun summary(vararg rules: Rule) =
            Routing(listOf(target, off, denied), rules.toList())
                .summary(sms, true, true, emptyList())

        assertFalse(summary(selected).canToggle)
        assertEquals(QuickAction.OPEN, summary(selected).action)
        val blocked = selected.copy(targets = setOf(denied.id))
        assertEquals(R.string.missing_channel_permission, summary(blocked).detail)
        assertFalse(summary(blocked).canToggle)
        assertTrue(summary(selected.copy(enabled = false)).running)
        assertTrue(summary(selected.copy(targets = setOf(denied.id, target.id))).running)
        val disabled = Routing(listOf(off), emptyList())
        for (enabled in listOf(false, true)) {
            val status = disabled.summary(sms, true, enabled, emptyList())
            assertFalse(status.canToggle)
            assertEquals(R.string.no_targets_on, status.detail)
        }
    }
}
