package dev.binwalker.anyhato.data

import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramConfig
import dev.binwalker.anyhato.forward.*
import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    private val settingsJson = installed.json
    private val Settings.profile
        get() = profile(SmsSource) as SmsProfile

    private val config = TelegramConfig("123456789:" + "A".repeat(35), "123454821")
    private val other = TelegramConfig("123456780:" + "B".repeat(35), config.chatId)
    private val a = SavedChannel("a", "Personal", config)
    private val b = SavedChannel("b", "Backup", other)
    private val ready =
        Settings(channels = listOf(a, b), acceptedSources = setOf(SmsSource.id), enabled = true)
    private val sms = IncomingSms("Puffin Express", Sim(1, "Test"), 111L, "Your parcel has arrived")

    private fun Settings.roundTrip() = installed.decodeSettings(settingsJson.encodeToString(this))

    @Test
    fun newProfilesMaskBothNumbersAndPersistIndependentChoices() {
        assertEquals(NumberDisplay.MASKED, Settings().profile.senderDisplay)
        assertEquals(NumberDisplay.MASKED, Settings().profile.receiverDisplay)
        for (sender in NumberDisplay.entries) {
            for (receiver in NumberDisplay.entries) {
                val profile = SmsProfile(sender, receiver)
                val state = ready.updateProfile(SmsSource) { profile }
                val restored = state.roundTrip()
                assertEquals(profile, restored.profile)
            }
        }
    }

    @Test
    fun rejectsUnknownSettingsFormatsAndRulesWithoutARegisteredSource() {
        assertThrows(IllegalArgumentException::class.java) { installed.decodeSettings("{}") }
        assertThrows(IllegalArgumentException::class.java) {
            installed.decodeSettings("""{"schemaVersion":-1}""")
        }
        val state = ready.save(Rule("r", "SIM 1", setOf(a.id), setOf(1)))
        val data = settingsJson.encodeToString(state)
        for (type in listOf("", "\"type\":\"unknown\",")) {
            assertThrows(IllegalArgumentException::class.java) {
                installed.decodeSettings(data.replace("\"type\":\"sms\",", type))
            }
        }
    }

    @Test
    fun invalidRulesAreRejectedOnSaveAndLoad() {
        val saved = Rule("a", "SIM 1", setOf(a.id))
        val state = ready.save(saved)
        val rule = saved.copy(id = "b", name = "SIM 2")
        val multiline = TextCondition(MatchField.BODY, "one\ntwo", regex = true)
        for (invalid in
            listOf(
                rule.copy(name = saved.name),
                rule.copy(name = " "),
                rule.copy(name = "x".repeat(25)),
                rule.copy(targets = emptySet()),
                rule.copy(targets = setOf("missing")),
                rule.copy(filter = FilterGroup(listOf(multiline))),
            )) {
            assertThrows(IllegalArgumentException::class.java) { state.save(invalid) }
            assertThrows(IllegalArgumentException::class.java) {
                state.copy(rules = state.rules + invalid).roundTrip()
            }
        }
    }

    @Test
    fun notificationModesRoundTripWithoutChangingForwarding() {
        assertEquals(NoticeMode.SHADE_ONLY, Settings().noticeMode)
        for (mode in NoticeMode.entries) {
            val restored = ready.copy(noticeMode = mode).roundTrip()
            assertEquals(mode, restored.noticeMode)
            assertEquals(ready.profile, restored.profile)
            assertEquals(listOf("a", "b"), restored.targetsFor(sms).map { it.id })
        }
    }

    @Test
    fun targetUniquenessUsesBothBotAndChatAndNotLastFourDigits() {
        assertNotNull(ready.channelProblem(SavedChannel("c", "Duplicate", config)))
        assertNotNull(
            ready.channelProblem(
                SavedChannel(
                    "c",
                    "Same bot",
                    TelegramConfig("123456789:" + "B".repeat(35), config.chatId),
                ),
            ),
        )
        assertNull(
            ready.channelProblem(
                SavedChannel("c", "Other account", TelegramConfig(config.token, "987654821")),
            ),
        )
        assertNull(ready.channelProblem(b))
        assertEquals(2, ready.targetsFor(sms).size)
        assertTrue(ready.copy(acceptedSources = emptySet()).targetsFor(sms).isEmpty())
        assertTrue(ready.copy(enabled = false).targetsFor(sms).isEmpty())
        assertFalse(ready.removeChannel("a").removeChannel("b").enabled)
    }

    @Test
    fun filterAndTargetSwitchesRoundTripWithoutBroadeningRoutes() {
        val child =
            FilterGroup(
                listOf(TextCondition(MatchField.BODY, "parcel|arrived", regex = true)),
                Logic.ANY,
            )
        val rule = Rule("id", "Shipping", setOf("a", "b"), setOf(1), FilterGroup(listOf(child)))
        val state =
            ready
                .save(a.copy(enabled = false))
                .save(rule)
                .copy(
                    profiles =
                        listOf(
                            SmsProfile(
                                senderDisplay = NumberDisplay.FULL,
                                receiverDisplay = NumberDisplay.MASKED,
                            ),
                        ),
                    noticeMode = NoticeMode.OFF,
                    askedNotifications = true,
                )
        val restored = state.roundTrip()
        assertFalse(restored.toString().contains(config.token))
        assertEquals(rule, restored.rules.single())
        assertEquals(NumberDisplay.FULL, restored.profile.senderDisplay)
        assertEquals(NumberDisplay.MASKED, restored.profile.receiverDisplay)
        assertFalse(restored.profile.recordReceiver)
        assertEquals(NoticeMode.OFF, restored.noticeMode)
        assertTrue(restored.askedNotifications)
        assertEquals(listOf("b"), restored.targetsFor(sms).map { it.route.id })
        assertThrows(IllegalArgumentException::class.java) { restored.removeChannel("a") }
        assertTrue(restored.targetsFor(IncomingSms("A", Sim(1, "Test"), 111, "hello")).isEmpty())
    }

    @Test
    fun subscriptionChoicesAndReceiverOptInRoundTrip() {
        val rule = Rule("r", "Family", setOf("b"), subscriptions = mapOf(10 to "A", 20 to "B"))
        val state = ready.save(rule).copy(profiles = listOf(SmsProfile(recordReceiver = true)))
        val current = state.roundTrip()
        assertEquals(rule, current.rules.single())
        assertTrue(current.profile.recordReceiver)
        assertEquals(NumberDisplay.MASKED, current.profile.receiverDisplay)
        assertTrue(current.targetsFor(sms).isEmpty())
        assertEquals(
            listOf(b.id),
            current.targetsFor(IncomingSms("B", Sim(2, "test", true, 10), 22, "Hi")).map { it.id },
        )
    }

    @Test
    fun templateSelectionFollowsIdsAcrossRenameReplacementAndRestart() {
        val shared = MessageTemplate("t", SmsSource.id, Telegram.id, "Inbox", "{{to}}")
        val customized = ready.save(shared)
        val first = a.copy(templateIds = mapOf("sms" to "t"))
        val second = b.copy(enabled = false, templateIds = first.templateIds)
        val state = customized.save(first).save(second)
        assertEquals("{{to}}", state.patternFor(first, SmsSource))
        assertNull(ready.patternFor(a, SmsSource))
        val renamed = state.save(shared.copy(name = "Renamed", pattern = "{{sender_number}}"))
        val again = renamed.roundTrip()
        assertEquals(listOf(a.id), again.targetsFor(sms).map { it.id })
        assertTrue(again.channels.all { again.patternFor(it, SmsSource) == "{{sender_number}}" })
        val oneLeft = again.save(a)
        assertNull(oneLeft.patternFor(oneLeft.channels.first(), SmsSource))
        assertThrows(IllegalArgumentException::class.java) { oneLeft.removeTemplate("t") }
        val replaced = oneLeft.removeChannel("b").save(b.copy(id = "c")).removeTemplate("t")
        assertTrue(replaced.templates.isEmpty())
        assertNull(replaced.patternFor(replaced.channels.last(), SmsSource))
    }

    @Test
    fun wrongSourceBrokenReferencesAndNameCollisionsNeverSelectTheBuiltInTemplate() {
        val t = MessageTemplate("custom", SmsSource.id, Telegram.id, "Short", "{{body}}")
        val saved = ready.save(t)
        val bound = a.copy(templateIds = mapOf(SmsSource.id to t.id))
        assertThrows(IllegalArgumentException::class.java) { saved.save(t.copy(id = "another")) }
        assertThrows(IllegalArgumentException::class.java) {
            saved.save(t.copy(pattern = "{{token}}"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ready.save(t.copy(channelType = "unknown"))
        }
        assertThrows(IllegalArgumentException::class.java) { ready.save(bound) }
        assertThrows(IllegalArgumentException::class.java) {
            saved.save(a.copy(templateIds = mapOf("other" to t.id)))
        }
        assertEquals("", ready.patternFor(bound, SmsSource))
        assertEquals(
            "",
            ready.copy(templates = listOf(t.copy(sourceId = "other"))).patternFor(bound, SmsSource),
        )
        assertEquals(
            "",
            ready
                .copy(templates = listOf(t.copy(pattern = "{{bad}}")))
                .patternFor(bound, SmsSource),
        )
    }
}
