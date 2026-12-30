package dev.binwalker.anyhato

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import dev.binwalker.anyhato.channel.telegram.R as TgR
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.NumberDisplay
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Rule as SendRule
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.source.sms.R as SmsR
import dev.binwalker.anyhato.ui.screens.HomeScreen
import dev.binwalker.anyhato.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule val compose = createComposeRule()
    private val target = Destination("Test chat", "Chat ••••1234")
    private val sim = Sim(2, "Bay Mobile", true)
    private val ready =
        SmsScenario(
            listOf(testRoute("a", target)),
            false,
            false,
            listOf(sim),
            emptyList(),
        )

    @Test
    fun homeShowsRulesAndOnlyTheOverviewOpensFromTheRoute() {
        val carrier = "Sora — Example Mobile"
        val state =
            ready.copy(
                agreed = true,
                enabled = true,
                cards = listOf(Sim(1, carrier), sim),
                rules = listOf(SendRule("r", "Travel alerts", setOf("a"))),
            )
        var opens = 0
        var edits = 0
        compose.setContent {
            AppTheme {
                Surface {
                    HomeScreen(state.home, {}, { edits++ }, {}, { opens++ }, {}, {})
                }
            }
        }
        val name = compose.onNodeWithText(carrier, useUnmergedTree = true)
        name.assertIsDisplayed()
        val lines = mutableListOf<TextLayoutResult>()
        name.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { check(it(lines)) }
        val text = lines.single()
        assertFalse(text.multiParagraph.didExceedMaxLines)
        assertEquals(carrier.length, text.getLineEnd(text.lineCount - 1))
        name.performTouchInput { click() }
        compose.onNodeWithText("Travel alerts").assertIsDisplayed()
        compose.onNodeWithText(target.name).assertHasNoClickAction()
        val header = compose.onNodeWithText(resource(SmsR.string.forward_paths))
        header.performClick()
        compose.onNodeWithText("Travel alerts").assertDoesNotExist()
        val summary = compose.onNode(hasText(carrier) and hasText(target.name))
        summary.assertHasClickAction()
        name.performTouchInput { click() }
        summary.performTouchInput { click() }
        compose.onNodeWithText(target.name, useUnmergedTree = true).performTouchInput { click() }
        compose
            .onNodeWithText(resource(CoreR.string.targets), useUnmergedTree = true)
            .performTouchInput {
                click()
            }
        compose.onNodeWithText(resource(SmsR.string.open_paths)).performClick()
        header.performClick()
        compose.runOnIdle {
            assertEquals(6, opens)
            assertEquals(0, edits)
        }
    }

    @Test
    fun pathsAndHistoryRememberCollapseIndependentlyAcrossReopening() {
        val state =
            ready.copy(
                agreed = true,
                enabled = true,
                rules = listOf(SendRule("r", "Order alerts", setOf("a"))),
                logs =
                    listOf(
                        LogEntry(
                            1,
                            Receipt(SmsDetails("Parcel Hub", sim), 10L, target, "a"),
                            20L,
                            null,
                        ),
                    ),
            )
        var launch by mutableStateOf(0)
        compose.setContent {
            key(launch) {
                AppTheme { Surface { HomeScreen(state.home, {}, {}, {}, {}, {}, {}) } }
            }
        }
        fun click(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo().performClick()
        val row = compose.onNodeWithText("Parcel Hub")
        val rule = compose.onNodeWithText("Order alerts")
        row.assertExists()
        rule.assertExists()
        click(CoreR.string.log_heading)
        row.assertDoesNotExist()
        compose.onNodeWithContentDescription(resource(SmsR.string.filter_logs)).assertDoesNotExist()
        rule.assertExists()
        click(SmsR.string.forward_paths)
        compose.runOnIdle { launch++ }
        row.assertDoesNotExist()
        rule.assertDoesNotExist()
        click(CoreR.string.log_heading)
        row.assertExists()
        rule.assertDoesNotExist()
        click(SmsR.string.forward_paths)
        rule.assertExists()
    }

    @Test
    fun pathFilterShowsSelectedSimAndLinksToTheRightRuleAndDestination() {
        val state =
            ready.copy(
                agreed = true,
                enabled = true,
                cards = listOf(Sim(1, "Sea Mobile"), sim),
                routes = ready.routes + testRoute("b", Destination("Archive", "••••2345")),
                rules =
                    listOf(
                        SendRule("one", "pickup", setOf("a"), setOf(1)),
                        SendRule("two", "Subscriptions", setOf("b"), setOf(2)),
                    ),
            )
        var rule: String? = null
        var destination: String? = null
        compose.setContent {
            AppTheme {
                Surface { state.ui.Paths({}, { rule = it }, { destination = it }) }
            }
        }
        compose.onNodeWithText(resource(CoreR.string.source)).assertIsDisplayed()
        compose.onNodeWithText("pickup").assertExists()
        compose.onNode(hasText("SIM 2") and hasClickAction()).performClick()
        compose.onNodeWithText("pickup").assertDoesNotExist()
        compose.onNodeWithText(target.name).assertDoesNotExist()
        compose.onNodeWithText("Subscriptions").performScrollTo().performClick()
        compose.onNodeWithText("Archive").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("two", rule)
            assertEquals("b", destination)
        }
        compose.onNodeWithText(resource(SmsR.string.all_sims)).performScrollTo().performClick()
        compose.onNodeWithText("pickup").assertExists()
    }

    @Test
    fun everyDestinationCanBeEditedFromDetailsEvenWithoutAnActiveSim() {
        val other = testRoute("b", Destination("Backup", "••••6789"), enabled = false)
        val state = ready.copy(cards = emptyList(), routes = ready.routes + other)
        val edited = mutableListOf<String?>()
        compose.setContent {
            AppTheme {
                Surface { state.ui.Paths({}, {}, { edited.add(it) }) }
            }
        }
        compose.onNodeWithText(target.name).performScrollTo().performClick()
        compose.onNodeWithText(other.destination.name).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("a", "b"), edited) }
    }

    @Test
    fun slotOnlyPathIsConditionalWithoutPhoneAccess() {
        val slot = SendRule("slot", "By slot", setOf("a"), setOf(2))
        var state by
            mutableStateOf(
                ready.copy(
                    agreed = true,
                    enabled = true,
                    phoneAccess = false,
                    cards = emptyList(),
                    rules = listOf(slot),
                ),
            )
        compose.setContent {
            AppTheme { Surface { HomeScreen(state.home, {}, {}, {}, {}, {}, {}) } }
        }
        val hint = compose.onNodeWithText(resource(SmsR.string.slot_unverified))
        val disconnected = compose.onNodeWithText(resource(SmsR.string.disconnected))
        compose.onNodeWithText(resource(CoreR.string.running)).assertIsDisplayed()
        hint.assertIsDisplayed()
        disconnected.assertDoesNotExist()
        compose.runOnIdle {
            state = state.copy(rules = listOf(slot, SendRule("all", "Any SIM", setOf("a"))))
        }
        hint.assertDoesNotExist()
        compose.onNodeWithText(target.maskedTarget).assertIsDisplayed()
        compose.runOnIdle { state = state.copy(rules = listOf(slot), phoneAccess = true) }
        hint.assertDoesNotExist()
        disconnected.assertIsDisplayed()
    }

    @Test
    fun unavailablePathsDisableTheSwitchWithoutImplyingAutomaticRecovery() {
        var state by mutableStateOf(ready.copy(agreed = true, enabled = true))
        var requested: String? = null
        compose.setContent {
            AppTheme { Surface { HomeScreen(state.home, {}, {}, { requested = it }, {}, {}, {}) } }
        }
        val toggle = compose.onNodeWithContentDescription(resource(CoreR.string.forwarding))
        toggle.assertIsOn().assertIsEnabled()
        compose.onNodeWithText(resource(CoreR.string.source)).assertExists()
        compose.runOnIdle { state = state.copy(granted = false, phoneAccess = false) }
        toggle.assertIsOff().assertIsNotEnabled()
        compose.onNodeWithText(resource(CoreR.string.stopped)).assertIsDisplayed()
        compose
            .onNodeWithText(resource(CoreR.string.missing_access))
            .assertIsDisplayed()
            .performClick()
        assertEquals(null, requested)
        compose.onNodeWithText(resource(R.string.consent_grant)).performScrollTo().performClick()
        assertEquals("sms", requested)
        compose.runOnIdle { state = state.copy(granted = true, enabled = false) }
        toggle.assertIsOff().assertIsEnabled()
        compose.onNodeWithText(resource(CoreR.string.ready_to_start)).assertIsDisplayed()
    }

    @Test
    fun aPermissionRequestNeedsConsentAndDoesNotStartForwarding() {
        var state by mutableStateOf(ready.copy(granted = false, phoneAccess = false))
        var requests = 0
        compose.setContent {
            AppTheme {
                Surface {
                    HomeScreen(
                        state.home,
                        {},
                        {},
                        {
                            requests++
                            state = state.copy(granted = true)
                        },
                        {},
                        {},
                    ) {
                        state = state.copy(agreed = true, enabled = true)
                    }
                }
            }
        }
        val review = compose.onNodeWithText(resource(R.string.review_scope))
        review.performScrollTo().performClick()
        compose.onNodeWithText(resource(TgR.string.telegram_disclosure)).assertExists()
        compose.onNodeWithText(resource(SmsR.string.consent_no_rules)).assertExists()
        compose.onNodeWithText(resource(R.string.consent_later)).performScrollTo().performClick()
        assertEquals(0, requests)
        review.performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.consent_grant)).performScrollTo().performClick()
        val toggle = compose.onNodeWithContentDescription(resource(CoreR.string.forwarding))
        toggle.assertIsOff()
        assertEquals(1, requests)
        compose.onNodeWithText(resource(R.string.start)).performScrollTo().performClick()
        toggle.assertIsOn()
    }

    @Test
    fun consentIsRequiredOnlyForFirstEnableWithSmsAccessAlone() {
        compose.setContent {
            var state by remember {
                mutableStateOf(
                    ready.copy(
                        phoneAccess = false,
                        cards = emptyList(),
                        senderDisplay = NumberDisplay.HIDDEN,
                        receiverDisplay = NumberDisplay.FULL,
                    ),
                )
            }
            AppTheme {
                Surface {
                    HomeScreen(state.home, {}, {}, {}, {}, { state = state.copy(enabled = it) }) {
                        state = state.copy(agreed = true, enabled = true)
                    }
                }
            }
        }
        val toggle = compose.onNodeWithContentDescription(resource(CoreR.string.forwarding))
        toggle.performClick()
        compose
            .onNodeWithText(resource(SmsR.string.sender_hidden_hint), substring = true)
            .assertExists()
        compose
            .onNodeWithText(
                resource(
                    SmsR.string.receiver_pending,
                    resource(SmsR.string.receiver_consent_full),
                    resource(SmsR.string.number_needs_both),
                ),
            )
            .assertExists()
        compose.onNodeWithText(resource(R.string.consent_later)).performScrollTo().performClick()
        toggle.assertIsOff()
        compose.onNodeWithText(resource(R.string.start)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.consent_accept)).performScrollTo().performClick()
        toggle.assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(resource(R.string.empty_log)).assertExists()
    }

    @Test
    fun listMasksBothNumbersAndDetailsShowTheOriginalNumbersAndSlots() {
        val saved =
            Receipt(
                SmsDetails("13812345678", sim, receiver = "13989995678", senderSlot = 1),
                111L,
                target,
                "a",
            )
        val state =
            ready.copy(
                agreed = true,
                enabled = true,
                logs = listOf(LogEntry(1, saved, 122L, null, startedAt = 117L)),
                currentSenderCards = mapOf(saved.sms.sender to Sim(2, "New carrier")),
                senderDisplay = NumberDisplay.FULL,
                receiverDisplay = NumberDisplay.FULL,
            )
        compose.setContent {
            AppTheme {
                Surface { HomeScreen(state.home, {}, {}, {}, {}, {}, {}) }
            }
        }
        compose.onNodeWithText(saved.sms.sender, substring = true).assertDoesNotExist()
        compose
            .onNodeWithText(checkNotNull(saved.sms.receiver), substring = true)
            .assertDoesNotExist()
        val sent = resource(SmsR.string.log_from)
        val received = resource(SmsR.string.log_to)
        val row =
            hasText(resource(SmsR.string.sender)) and
                hasText(resource(SmsR.string.sim)) and
                hasText("138••••5678") and
                hasText("139••••5678", substring = true) and
                hasText(sent) and
                hasText(received) and
                hasText("SIM 1") and
                hasText("SIM 2")
        compose.onNode(row).performScrollTo()
        compose.onNodeWithText("New carrier").assertDoesNotExist()
        val inLog = hasAnyAncestor(hasClickAction() and hasAnyDescendant(hasText("138••••5678")))
        fun bounds(label: String) =
            compose
                .onNode(hasText(label) and inLog, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        val from = bounds(sent)
        val to = bounds(received)
        val sender = bounds("138••••5678")
        val receiver = bounds("139••••5678")
        assertEquals(from.center.x, to.center.x, 1f)
        check(from.right < sender.left)
        assertEquals(sender.left, receiver.left)
        assertEquals(sender.left, bounds(target.name + " · " + target.maskedTarget).left)
        assertEquals(from.center.y, bounds("SIM 1").center.y, 1f)
        assertEquals(to.center.y, bounds("SIM 2").center.y, 1f)
        check(from.top < sender.top && sender.top < to.top && to.top < receiver.top)
        compose.onNode(row).performClick()
        compose.onNode(hasText(saved.sms.sender) and hasText("SIM 1")).assertExists()
        compose
            .onNode(hasText(checkNotNull(saved.sms.receiver)) and hasText("SIM 2"))
            .assertExists()
        compose.onNodeWithText(resource(SmsR.string.finish_time)).assertDoesNotExist()
        compose.onNodeWithText(resource(SmsR.string.forward_time)).assertExists()
        compose.onNodeWithText(resource(SmsR.string.sender_current_slot)).assertDoesNotExist()
    }

    @Test
    fun missingSenderSnapshotShowsOnlyTheCurrentMatch() {
        val local = Receipt(SmsDetails("8613812345678", sim), 111L, target, "a")
        val other = local.copy(details = local.sms.copy(sender = "8613999995678"))
        val state =
            ready.copy(
                agreed = true,
                enabled = true,
                logs =
                    listOf(
                        LogEntry(1, local, 112L, null),
                        LogEntry(2, other, 113L, Failure.Timeout),
                        LogEntry(
                            3,
                            other.copy(
                                details = other.sms.copy(sender = "12306", sim = Sim(null, "")),
                            ),
                            114L,
                            null,
                        ),
                    ),
                numberAccess = true,
                currentSenderCards = mapOf(local.sms.sender to Sim(1, "Sender Mobile")),
            )
        compose.setContent {
            AppTheme {
                Surface { HomeScreen(state.home, {}, {}, {}, {}, {}, {}) }
            }
        }
        val localRow = hasText("861••••5678") and hasText(resource(SmsR.string.success))
        val otherRow = hasText("861••••5678") and hasText(resource(SmsR.string.failed))
        val directions =
            hasText(resource(SmsR.string.log_from)) and hasText(resource(SmsR.string.log_to))
        compose
            .onNode(otherRow and directions and hasText("SIM 2") and !hasText("SIM 1"))
            .performScrollTo()
        compose
            .onNode(hasText("12306") and directions and hasText(resource(SmsR.string.unknown_sim)))
            .performScrollTo()
        compose
            .onNode(
                localRow and
                    directions and
                    hasText("SIM 1") and
                    hasText("Sender Mobile") and
                    hasText("SIM 2"),
            )
            .performScrollTo()
            .performClick()
        compose
            .onNode(
                hasText(resource(SmsR.string.sender_current_slot)) and
                    hasText("SIM 1") and
                    hasText("Sender Mobile") and
                    hasText(local.sms.sender),
            )
            .assertExists()
    }

    private fun openFilters() {
        compose
            .onNodeWithContentDescription(resource(SmsR.string.filter_logs))
            .performScrollTo()
            .performClick()
    }

    private fun backFromFilters() {
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
    }

    @Test
    fun filterAndDetailShowTheSnapshotFromDeliveryTime() {
        val saved =
            Receipt(
                SmsDetails("Alpha", sim.copy(carrier = "Previous Mobile")),
                111L,
                Destination("Original chat", "Chat ••••4321"),
                "a",
            )
        val logs =
            listOf(
                LogEntry(1, saved, 222L, null),
                LogEntry(
                    2,
                    saved.copy(details = saved.sms.copy(sender = "Beta")),
                    333L,
                    Failure.Timeout,
                ),
            )
        compose.setContent {
            AppTheme {
                Surface {
                    HomeScreen(
                        ready.copy(agreed = true, enabled = true, logs = logs).home,
                        {},
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }
        }
        openFilters()
        compose
            .onNode(
                hasText(resource(SmsR.string.failed)) and
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
            )
            .performClick()
        backFromFilters()
        val heading = compose.onNodeWithText(resource(CoreR.string.log_heading))
        heading.performClick()
        compose.onNodeWithText("Beta").assertDoesNotExist()
        heading.performClick()
        compose.onNodeWithText("Alpha").assertDoesNotExist()
        compose.onNodeWithText("Beta").performScrollTo().performClick()
        compose.onNodeWithText("Original chat").assertExists()
        compose.onNodeWithText("Chat ••••4321").assertExists()
        compose
            .onNode(
                !hasClickAction() and
                    hasText(resource(SmsR.string.sim)) and
                    hasText(resource(SmsR.string.carrier_esim, "Previous Mobile")),
            )
            .assertExists()
        compose.onNodeWithText(resource(SmsR.string.check_destination)).assertDoesNotExist()
        compose.onNodeWithContentDescription(resource(SmsR.string.close_detail)).performClick()
        compose.onNodeWithText("Original chat").assertDoesNotExist()
        compose.onNodeWithText(resource(SmsR.string.reset_filters)).performClick()
    }

    @Test
    fun quickDatesAndSimChipsComposeAndPersistAfterReopening() {
        val now = System.currentTimeMillis()
        val first = Receipt(SmsDetails("10086", sim), now, target, "a")
        val logs =
            listOf(
                LogEntry(1, first, now, null),
                LogEntry(
                    2,
                    first.copy(
                        details = SmsDetails("10010", Sim(1, "A")),
                        receivedAt = now - 86_400_000L,
                    ),
                    now,
                    null,
                ),
            )
        var launch by mutableStateOf(0)
        compose.setContent {
            key(launch) {
                AppTheme {
                    Surface {
                        HomeScreen(
                            ready.copy(agreed = true, enabled = true, logs = logs).home,
                            {},
                            {},
                            {},
                            {},
                            {},
                            {},
                        )
                    }
                }
            }
        }
        fun date(label: Int) = compose.onNode(hasText(resource(label)) and isSelectable())
        fun slot(n: Int) = compose.onNode(hasText("SIM $n") and isToggleable())
        date(SmsR.string.today).performClick()
        compose.onNodeWithText("10010").assertDoesNotExist()
        date(SmsR.string.yesterday).performClick()
        date(SmsR.string.today).assertIsNotSelected()
        compose.onNodeWithText("10086").assertDoesNotExist()
        compose.onNodeWithText("10010").assertExists()
        compose.runOnIdle { launch++ }
        date(SmsR.string.yesterday).assertIsSelected()
        date(SmsR.string.last_seven_days).performClick()
        date(SmsR.string.yesterday).assertIsNotSelected()
        slot(1).performClick()
        compose.onNodeWithText("10086").assertDoesNotExist()
        compose.onNodeWithText("10010").assertExists()
        slot(2).performClick()
        compose.runOnIdle { launch++ }
        slot(1).assertIsOn()
        slot(2).assertIsOn()
        date(SmsR.string.last_seven_days).assertIsSelected()
        compose.onNodeWithText("10086").assertExists()
        compose.onNodeWithText("10010").assertExists()
        date(SmsR.string.last_seven_days).performClick().assertIsNotSelected()
        compose.onNodeWithText(resource(SmsR.string.reset_filters)).performClick()
        compose.runOnIdle { launch++ }
        slot(1).assertIsOff()
        slot(2).assertIsOff()
    }

    @Test
    fun filtersCanCombineWithStatusAndResetWithoutChangingStoredHistory() {
        val now = System.currentTimeMillis()
        val first =
            Receipt(
                SmsDetails("10086", sim, receiver = "5550123"),
                now,
                Destination("Work", "••••4580"),
                "a",
            )
        val entries =
            listOf(
                LogEntry(1, first, now + 1, Failure.Timeout),
                LogEntry(
                    2,
                    first.copy(details = first.sms.copy(sender = "10010", receiver = null)),
                    now + 1,
                    null,
                ),
            )
        compose.setContent {
            AppTheme {
                Surface {
                    HomeScreen(
                        ready.copy(agreed = true, enabled = true, logs = entries).home,
                        {},
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }
        }
        fun click(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo().performClick()
        fun field(id: Int) =
            compose.onNode(hasSetTextAction() and hasText(resource(id))).performScrollTo()
        openFilters()
        field(SmsR.string.keyword).performTextReplacement("Work")
        field(SmsR.string.sender_number).performTextReplacement("100")
        field(SmsR.string.receiving_number).performTextReplacement("0123")
        backFromFilters()
        compose.onNodeWithText("0123").assertDoesNotExist()
        compose.onNodeWithText("10010").assertDoesNotExist()
        compose.onNodeWithText("10086").performScrollTo().performClick()
        compose
            .onNode(
                !hasClickAction() and
                    hasText(resource(SmsR.string.sim)) and
                    hasText("5550123") and
                    hasText("SIM 2"),
            )
            .assertExists()
        compose.onNodeWithContentDescription(resource(SmsR.string.close_detail)).performClick()
        openFilters()
        field(SmsR.string.receiving_number).assertTextContains("0123")
        compose
            .onNode(
                hasText(resource(SmsR.string.success)) and
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
            )
            .performScrollTo()
            .performClick()
        backFromFilters()
        compose.onNodeWithText(resource(SmsR.string.log_no_match)).assertExists()
        click(SmsR.string.reset_filters)
        compose.onNodeWithText("10086").assertExists()
        compose.onNodeWithText("10010").assertExists()
        compose.onNodeWithText(resource(SmsR.string.reset_filters)).assertDoesNotExist()
    }
}
