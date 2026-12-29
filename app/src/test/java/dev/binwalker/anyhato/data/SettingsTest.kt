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
    private val a = SavedChannel("a", "个人", config)
    private val b = SavedChannel("b", "备用", other)
    private val ready =
        Settings(channels = listOf(a, b), acceptedSources = setOf(SmsSource.id), enabled = true)
    private val sms = IncomingSms("海雀快递", Sim(1, "测试"), 111L, "包裹已到")

    @Test
    fun oldConfigurationKeepsCredentialsConsentAndSwitchAndMasksSender() {
        var writes = 0
        val legacy =
            """{"telegram":{"token":"${config.token}","chatId":"${config.chatId}"},"agreed":true,"enabled":true,"askedPhone":true}"""
        val migrated = decodeSettings(legacy) { writes++ }
        val again = decodeSettings(settingsJson.encodeToString(migrated)) { writes++ }
        assertEquals(1, writes)
        assertTrue(again.profile.askedPhone && again.agreed && again.enabled)
        assertEquals(NumberDisplay.MASKED, again.profile.senderDisplay)
        assertEquals(NumberDisplay.HIDDEN, again.profile.receiverDisplay)
        assertEquals(NoticeMode.WITH_ICON, again.noticeMode)
        assertFalse(again.askedNotifications)
        assertEquals(config.token, (again.channels.single().config as TelegramConfig).token)
        assertEquals("original", again.targetsFor(sms).single().route.id)
        assertFalse(again.toString().contains(config.token))
    }

    @Test
    fun newProfilesMaskBothNumbersAndPersistIndependentChoices() {
        assertEquals(NumberDisplay.MASKED, Settings().profile.senderDisplay)
        assertEquals(NumberDisplay.MASKED, Settings().profile.receiverDisplay)
        for (sender in NumberDisplay.entries) {
            for (receiver in NumberDisplay.entries) {
                val profile = SmsProfile(sender, receiver)
                val state = ready.updateProfile(SmsSource) { profile }
                val restored = decodeSettings(settingsJson.encodeToString(state)) { fail() }
                assertEquals(profile, restored.profile)
            }
        }
    }

    @Test
    fun upgradingSmsPreferencesNeverOptsInToSendingTheReceivingNumber() {
        fun upgrade(raw: String): SmsProfile {
            val writes = mutableListOf<String>()
            decodeSettings(raw) { writes += settingsJson.encodeToString(it) }
            return decodeSettings(writes.single()) { fail() }.profile
        }
        val hidden = SmsProfile(receiverDisplay = NumberDisplay.HIDDEN)
        assertEquals(hidden, upgrade("""{"acceptedSources":["sms"]}"""))
        assertEquals(
            hidden.copy(askedPhone = true, senderDisplay = NumberDisplay.FULL),
            upgrade("""{"profiles":[{"type":"sms","showFullSender":true,"askedPhone":true}]}"""),
        )
        assertEquals(
            SmsProfile(),
            upgrade("""{"profiles":[{"type":"sms","receiverDisplay":"LAST_FOUR"}]}"""),
        )
        assertEquals(
            SmsProfile(receiverDisplay = NumberDisplay.FULL),
            upgrade(
                """{"profiles":[{"type":"sms","showFullSender":false,"receiverDisplay":"FULL"}]}""",
            ),
        )
    }

    @Test
    fun untypedRulesFromTheOriginalAppKeepTheirIdsAndRestrictions() {
        val old =
            """{"channels":[{"id":"a","name":"Home","config":{"type":"telegram","token":"${config.token}","chatId":"${config.chatId}"}}],"rules":[{"id":"r","name":"SIM 1","targets":["a"],"slots":[1]}],"agreed":true,"enabled":true}"""
        var migrations = 0
        val current = decodeSettings(old) { migrations++ }
        assertEquals(1, migrations)
        assertEquals(setOf(SmsSource.id), current.acceptedSources)
        assertEquals(Rule("r", "SIM 1", setOf("a"), setOf(1)), current.rules.single())
        assertEquals("a", current.targetsFor(sms).single().id)
        assertTrue(current.targetsFor(IncomingSms("Test", Sim(2, ""), 0, "Text")).isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            decodeSettings(old.replace("\"id\":\"r\"", "\"type\":\"unknown\",\"id\":\"r\"")) {}
        }
    }

    @Test
    fun notificationModesPreserveExistingPreferencesAndLeaveForwardingAlone() {
        assertEquals(NoticeMode.SHADE_ONLY, Settings().noticeMode)
        for ((legacy, mode) in
            listOf(
                """{}""" to NoticeMode.WITH_ICON,
                """{"showStatusIcon":false}""" to NoticeMode.SHADE_ONLY,
                """{"showStatus":false}""" to NoticeMode.OFF,
                """{"showStatus":false,"showStatusIcon":false}""" to NoticeMode.OFF,
            )) {
            val updated = decodeSettings(legacy) {}
            assertEquals(mode, updated.noticeMode)
            val state = ready.copy(noticeMode = mode)
            val restored = decodeSettings(settingsJson.encodeToString(state)) { fail() }
            assertEquals(mode, restored.noticeMode)
            assertEquals(ready.profile, restored.profile)
            assertEquals(listOf("a", "b"), restored.targetsFor(sms).map { it.id })
        }
    }

    @Test
    fun targetUniquenessUsesBothBotAndChatAndNotLastFourDigits() {
        assertNotNull(ready.channelProblem(SavedChannel("c", "同目标", config)))
        assertNotNull(
            ready.channelProblem(
                SavedChannel(
                    "c",
                    "相同 Bot",
                    TelegramConfig("123456789:" + "B".repeat(35), config.chatId),
                ),
            ),
        )
        assertNull(
            ready.channelProblem(
                SavedChannel("c", "其他账号", TelegramConfig(config.token, "987654821")),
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
            FilterGroup(listOf(TextCondition(MatchField.BODY, "包裹|到站", regex = true)), Logic.ANY)
        val rule = Rule("id", "物流", setOf("a", "b"), setOf(1), FilterGroup(listOf(child)))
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
        val encoded = settingsJson.encodeToString(state)
        assertFalse(encoded.contains("showFullSender"))
        val restored = decodeSettings(encoded) { error("unexpected migration") }
        assertEquals(rule, restored.rules.single())
        assertEquals(NumberDisplay.FULL, restored.profile.senderDisplay)
        assertEquals(NumberDisplay.MASKED, restored.profile.receiverDisplay)
        assertFalse(restored.profile.recordReceiver)
        assertEquals(NoticeMode.OFF, restored.noticeMode)
        assertTrue(restored.askedNotifications)
        assertEquals(listOf("b"), restored.targetsFor(sms).map { it.route.id })
        assertThrows(IllegalArgumentException::class.java) { restored.removeChannel("a") }
        assertTrue(restored.targetsFor(IncomingSms("A", Sim(1, "测试"), 111, "hello")).isEmpty())
    }

    private fun migrateTargetSlots(settings: Settings): Settings {
        val source =
            settingsJson
                .encodeToString(settings)
                .replace(
                    "\"id\":\"a\"",
                    "\"id\":\"a\",\"slots\":[1]",
                )
        var writes = 0
        val migrated = decodeSettings(source) { writes++ }
        val again = decodeSettings(settingsJson.encodeToString(migrated)) { writes++ }
        assertEquals(1, writes)
        assertFalse(again.profile.recordReceiver)
        return again
    }

    @Test
    fun legacyTargetLimitsBecomeVisibleRulesEvenWhenExistingRulesAreOff() {
        val off = Rule("off", "个人", setOf("b"), enabled = false)
        val migrated = migrateTargetSlots(ready.save(off))
        assertTrue(migrated.agreed && migrated.enabled)
        assertEquals(3, migrated.rules.map { it.name }.distinct().size)
        assertEquals(off, migrated.rules.first())
        assertEquals(listOf(a.id, b.id), migrated.targetsFor(sms).map { it.id })
        assertEquals(
            listOf(b.id),
            migrated.targetsFor(IncomingSms("A", Sim(2, "test"), 12, "短信")).map { it.id },
        )
        assertEquals(
            listOf(b.id),
            migrated.targetsFor(IncomingSms("A", Sim(null, ""), 12, "短信")).map { it.id },
        )
    }

    @Test
    fun migrationPreservesMixedIntersectionsAndDoesNotActivateAnImpossibleRoute() {
        val filter = FilterGroup(listOf(TextCondition(MatchField.BODY, "包裹")))
        val mixed = Rule("rule", "物流", setOf("a", "b"), setOf(1, 2), filter)
        val migrated = migrateTargetSlots(ready.save(mixed))
        assertEquals(2, migrated.rules.size)
        assertEquals(listOf(a.id, b.id), migrated.targetsFor(sms).map { it.id })
        assertEquals(
            listOf(b.id),
            migrated.targetsFor(IncomingSms("B", Sim(2, ""), 4, "包裹")).map { it.id },
        )
        assertTrue(migrated.targetsFor(IncomingSms("B", Sim(2, ""), 4, "其他")).isEmpty())
        val impossible =
            migrateTargetSlots(ready.save(mixed.copy(targets = setOf("a"), slots = setOf(2))))
        assertFalse(impossible.enabled || impossible.agreed || impossible.rules.single().enabled)
        assertTrue(impossible.targetsFor(sms).isEmpty())
    }

    @Test
    fun subscriptionChoicesAndReceiverOptInRoundTrip() {
        val rule = Rule("r", "家庭", setOf("b"), subscriptions = mapOf(10 to "A", 20 to "B"))
        val state = ready.save(rule).copy(profiles = listOf(SmsProfile(recordReceiver = true)))
        val current =
            decodeSettings(settingsJson.encodeToString(state)) { error("already migrated") }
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
    fun existingTemplatesKeepTheirBindingsAndMoveToTelegramOnlyOnce() {
        val legacy =
            """{
                "acceptedSources":["sms"],"enabled":true,
                "channels":[
                    {"id":"a","name":"Home","config":{"type":"telegram","token":"${config.token}","chatId":"${config.chatId}"},"templateIds":{"sms":"shared"}},
                    {"id":"b","name":"Work","config":{"type":"telegram","token":"${other.token}","chatId":"${other.chatId}"},"templateIds":{"sms":"shared"},"enabled":false}
                ],
                "templates":[
                    {"id":"shared","sourceId":"sms","name":"Short","pattern":"||{{body}}||"},
                    {"id":"free","sourceId":"sms","name":"Unused","pattern":"{{sender_number}}"}
                ]
            }"""
        val writes = mutableListOf<String>()
        decodeSettings(legacy) { writes += settingsJson.encodeToString(it) }
        val state = decodeSettings(writes.single()) { error("Repeated migration") }
        assertEquals(
            listOf(
                MessageTemplate("shared", SmsSource.id, Telegram.id, "Short", "||{{body}}||"),
                MessageTemplate("free", SmsSource.id, Telegram.id, "Unused", "{{sender_number}}"),
            ),
            state.templates,
        )
        assertTrue(state.channels.all { state.patternFor(it, SmsSource) == "||{{body}}||" })
        assertEquals(listOf("a"), state.targetsFor(sms).map { it.id })
    }

    @Test
    fun templateSelectionFollowsIdsAcrossRenameReplacementAndRestart() {
        val shared = MessageTemplate("t", SmsSource.id, Telegram.id, "收件", "{{to}}")
        val customized = ready.save(shared)
        val first = a.copy(templateIds = mapOf("sms" to "t"))
        val second = b.copy(enabled = false, templateIds = first.templateIds)
        val state = customized.save(first).save(second)
        assertEquals("{{to}}", state.patternFor(first, SmsSource))
        assertNull(ready.patternFor(a, SmsSource))
        val renamed = state.save(shared.copy(name = "名称已变", pattern = "{{sender_number}}"))
        val again =
            decodeSettings(settingsJson.encodeToString(renamed)) { error("unexpected migration") }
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
