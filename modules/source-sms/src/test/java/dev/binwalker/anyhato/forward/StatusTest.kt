package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.core.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusTest {
    private val target = Route("a", Destination("Example", "••••7890"), 0, "test")

    private fun status(
        routes: List<Route> = listOf(target),
        rules: List<Rule> = emptyList(),
        granted: Boolean = true,
        agreed: Boolean = true,
        enabled: Boolean = true,
        phoneAccess: Boolean = false,
        cards: List<Sim> = emptyList(),
    ) =
        SourceState(SmsSource, SmsProfile(), routes, rules, emptyList(), granted, agreed, enabled)
            .smsSummary(phoneAccess, cards)

    @Test
    fun missingAccessHasTheSameResultBeforeAndAfterConsent() {
        val missing = status(granted = false, agreed = false, enabled = false)
        assertEquals(R.string.missing_access, missing.detail)
        assertEquals(R.string.stopped, missing.title)
        assertEquals(QuickAction.OPEN, missing.action)
        assertFalse(missing.canToggle)
        for (phone in listOf(false, true)) {
            for (enabled in listOf(false, true)) {
                assertEquals(
                    missing,
                    status(granted = false, enabled = enabled, phoneAccess = phone),
                )
            }
        }
    }

    @Test
    fun firstStartRequiresConsentAndTheTileCannotBypassIt() {
        val unconfigured = status(routes = emptyList(), agreed = false, enabled = false)
        assertFalse(unconfigured.canToggle)
        assertEquals(R.string.setup_hint, unconfigured.detail)
        val first = status(agreed = false, enabled = false)
        assertTrue(first.canToggle)
        assertFalse(first.running)
        assertEquals(QuickAction.OPEN, first.action)
        assertEquals(QuickAction.START, status(enabled = false).action)
        val active = status()
        assertTrue(active.running)
        assertEquals(QuickAction.STOP, active.action)
        assertEquals(R.string.forwarding_active, active.detail)
    }

    @Test
    fun optionalPhoneAccessOnlyBlocksRulesThatRequireIt() {
        val slot = Rule("s", "slot", setOf("a"), slots = setOf(1))
        val bound = Rule("b", "bound", setOf("a"), subscriptions = mapOf(10 to "Test"))
        fun summary(vararg rules: Rule) = status(rules = rules.toList())

        assertTrue(summary().running)
        assertTrue(summary(slot).running)
        assertFalse(summary(bound).canToggle)
        assertEquals(R.string.no_routes, summary(bound).detail)
        assertTrue(summary(bound, slot).running)
        assertFalse(
            status(rules = listOf(slot), phoneAccess = true, cards = listOf(Sim(2, "Test")))
                .canToggle,
        )
        assertTrue(
            status(rules = listOf(slot), phoneAccess = true, cards = listOf(Sim(1, "Test")))
                .running,
        )
    }

    @Test
    fun onlyReachableTargetsCountAndDisablingAllRulesKeepsTheSmsDefault() {
        val off = target.copy(id = "off", enabled = false)
        val denied = target.copy(id = "denied", granted = false)
        val selected = Rule("f", "Inactive", setOf(off.id))
        fun summary(vararg rules: Rule) = status(listOf(target, off, denied), rules.toList())

        assertFalse(summary(selected).canToggle)
        assertEquals(QuickAction.OPEN, summary(selected).action)
        val blocked = selected.copy(targets = setOf(denied.id))
        assertEquals(R.string.missing_channel_permission, summary(blocked).detail)
        assertFalse(summary(blocked).canToggle)
        assertTrue(summary(selected.copy(enabled = false)).running)
        assertTrue(summary(selected.copy(targets = setOf(denied.id, target.id))).running)
        for (enabled in listOf(false, true)) {
            val status = status(listOf(off), enabled = enabled)
            assertFalse(status.canToggle)
            assertEquals(R.string.no_targets_on, status.detail)
        }
    }
}
