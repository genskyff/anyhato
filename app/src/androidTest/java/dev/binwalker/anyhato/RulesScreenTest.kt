package dev.binwalker.anyhato

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.forward.Rule as ForwardRule
import dev.binwalker.anyhato.source.sms.R as SmsR
import dev.binwalker.anyhato.ui.screens.DataManagementScreen
import dev.binwalker.anyhato.ui.screens.PermissionSettings
import dev.binwalker.anyhato.ui.screens.RuleEditor
import dev.binwalker.anyhato.ui.screens.SettingsScreen
import dev.binwalker.anyhato.ui.theme.AppTheme
import dev.binwalker.anyhato.viewmodel.RuleDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class RulesScreenTest {
    @get:Rule val compose = createComposeRule()
    private val personal = testRoute("a", Destination("Personal", "Chat ••••4821"))
    private val work = testRoute("b", Destination("Work", "Chat ••••3021"))
    private val state =
        SmsScenario(
            listOf(personal, work),
            true,
            true,
            listOf(Sim(1, "Test SIM", subscriptionId = 11), Sim(2, "Test SIM", true, 22)),
            emptyList(),
        )

    private fun chooseOption(value: Int, confirm: Int = CoreR.string.ok) {
        compose.onNode(hasText(resource(value)) and isSelectable()).performScrollTo().performClick()
        compose.onNodeWithText(resource(confirm)).performScrollTo().performClick()
    }

    @Test
    fun settingsTogglesAreIndependentAndGuideIsCollapsed() {
        val rule = ForwardRule("rule", "Shipping", setOf(work.id))
        var opened = false
        compose.setContent {
            var model by remember {
                mutableStateOf(
                    state.copy(
                        rules = listOf(rule),
                        numberAccess = true,
                    ),
                )
            }
            AppTheme {
                Surface {
                    SettingsScreen(
                        model.home,
                        {},
                        {},
                        { opened = true },
                        { id ->
                            model =
                                model.copy(
                                    routes =
                                        model.routes.map {
                                            if (it.id == id) it.copy(enabled = !it.enabled) else it
                                        },
                                )
                        },
                        { _, _ -> },
                        { model = model.copy(noticeMode = it) },
                        model.actions { model = it },
                        openTemplates = {},
                        openPermissions = {},
                        openData = {},
                        openAbout = {},
                    )
                }
            }
        }
        fun toggle(name: String) = compose.onNodeWithContentDescription(name).performScrollTo()
        toggle(resource(R.string.target_switch, "Work")).assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("Shipping").assertDoesNotExist()
        compose
            .onNodeWithText(resource(R.string.rules_count, 1, 1))
            .performScrollTo()
            .performClick()
        compose.runOnIdle { check(opened) }
        toggle(resource(R.string.target_switch, "Personal")).assertIsOn()
        compose
            .onNodeWithContentDescription(resource(SmsR.string.record_receiver))
            .assertDoesNotExist()
        val guide =
            compose.onNodeWithText(resource(R.string.background_setup), useUnmergedTree = true)
        val background = compose.onNodeWithText(resource(R.string.background))
        val permissions = compose.onNodeWithText(resource(R.string.permissions))
        val guideTop = guide.getUnclippedBoundsInRoot().top
        check(background.getUnclippedBoundsInRoot().top < guideTop)
        check(guideTop < permissions.getUnclippedBoundsInRoot().top)
        fun row(title: Int, value: Int) =
            compose.onNode(hasText(resource(title)) and hasText(resource(value)))
        row(R.string.notice_option, R.string.notice_shade_only).performScrollTo().performClick()
        compose
            .onNode(hasText(resource(R.string.notice_shade_only)) and isSelectable())
            .assertIsSelected()
        chooseOption(R.string.notice_off, CoreR.string.cancel)
        row(R.string.notice_option, R.string.notice_shade_only).performScrollTo().performClick()
        chooseOption(R.string.notice_with_icon)
        row(R.string.notice_option, R.string.notice_with_icon).performScrollTo().performClick()
        chooseOption(R.string.notice_off)
        row(R.string.notice_option, R.string.notice_off).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.notice_off_hint)).assertExists()
        chooseOption(R.string.notice_shade_only)
        row(R.string.notice_option, R.string.notice_shade_only).assertExists()
        row(SmsR.string.sender_number, SmsR.string.number_masked).performScrollTo().performClick()
        chooseOption(SmsR.string.number_hidden)
        row(SmsR.string.sender_number, SmsR.string.number_hidden).performScrollTo().performClick()
        compose.onNodeWithText(resource(SmsR.string.sender_hidden_hint)).assertExists()
        chooseOption(SmsR.string.number_full)
        row(SmsR.string.receiving_number, SmsR.string.number_masked)
            .performScrollTo()
            .performClick()
        chooseOption(SmsR.string.number_full)
        row(SmsR.string.sender_number, SmsR.string.number_full).performScrollTo().performClick()
        chooseOption(SmsR.string.number_masked)
        row(SmsR.string.receiving_number, SmsR.string.number_full).performScrollTo().performClick()
        chooseOption(SmsR.string.number_hidden, CoreR.string.cancel)
        row(SmsR.string.receiving_number, SmsR.string.number_full).performScrollTo().performClick()
        chooseOption(SmsR.string.number_hidden)
        row(SmsR.string.receiving_number, SmsR.string.number_hidden).assertExists()
        row(SmsR.string.sender_number, SmsR.string.number_masked).assertExists()
        compose.onNodeWithText(resource(R.string.guide_title)).assertDoesNotExist()
        compose.onNodeWithText(resource(R.string.help_link)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.guide_background_hint)).assertExists()
        compose.onNodeWithText(resource(SmsR.string.guide_protection)).assertExists()
        compose.onNodeWithText(resource(CoreR.string.got_it)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.guide_title)).assertDoesNotExist()
    }

    @Test
    fun receiverPreferencesStayEditableAndReflectMissingPermissions() {
        var model by
            mutableStateOf(
                state.copy(
                    phoneAccess = false,
                    numberAccess = true,
                    recordReceiver = true,
                ),
            )
        compose.setContent {
            AppTheme {
                SettingsScreen(
                    model.home,
                    {},
                    {},
                    {},
                    {},
                    { _, _ -> },
                    { model = model.copy(noticeMode = it) },
                    model.actions { model = it },
                    openTemplates = {},
                    openPermissions = {},
                    openData = {},
                    openAbout = {},
                )
            }
        }
        fun receiver(value: Int, inactive: Boolean = false): SemanticsNodeInteraction {
            val label = resource(value)
            val subtitle = if (inactive) resource(CoreR.string.inactive_option, label) else label
            return compose.onNode(
                hasText(resource(SmsR.string.receiving_number)) and hasText(subtitle),
            )
        }
        receiver(SmsR.string.number_masked, inactive = true).performScrollTo().performClick()
        chooseOption(SmsR.string.number_full)
        receiver(SmsR.string.number_full, inactive = true).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = false) }
        receiver(SmsR.string.number_full, inactive = true).performScrollTo().performClick()
        compose
            .onNodeWithText(
                resource(
                    SmsR.string.receiver_pending,
                    resource(SmsR.string.receiver_consent_full),
                    resource(SmsR.string.number_needs_both),
                ),
            )
            .assertExists()
        chooseOption(SmsR.string.number_masked)
        receiver(SmsR.string.number_masked, inactive = true).assertExists()
        compose.runOnIdle { model = model.copy(phoneAccess = true) }
        receiver(SmsR.string.number_masked, inactive = true).performScrollTo().performClick()
        compose
            .onNodeWithText(
                resource(
                    SmsR.string.receiver_pending,
                    resource(SmsR.string.receiver_consent_mask),
                    resource(SmsR.string.number_needs_read),
                ),
            )
            .assertExists()
        chooseOption(SmsR.string.number_full)
        receiver(SmsR.string.number_full, inactive = true).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = true) }
        receiver(SmsR.string.number_full).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = false) }
        receiver(SmsR.string.number_full, inactive = true).performScrollTo().performClick()
        chooseOption(SmsR.string.number_hidden)
        receiver(SmsR.string.number_hidden).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = true) }
        receiver(SmsR.string.number_hidden).assertExists()
        compose.runOnIdle { check(model.recordReceiver) }
    }

    @Test
    fun numberPermissionShowsWhenItCannotBeUsed() {
        var model by mutableStateOf(state.copy(phoneAccess = false, numberAccess = true))
        compose.setContent {
            AppTheme {
                PermissionSettings(
                    model.home,
                    back = {},
                    grant = { error("Unexpected SIM permission request") },
                    actions = model.actions { model = it },
                    requestNotices = {},
                )
            }
        }
        val numbers = hasText(resource(SmsR.string.read_numbers))
        compose
            .onNode(
                numbers and
                    hasText(resource(CoreR.string.granted)) and
                    hasText(
                        resource(
                            SmsR.string.number_inactive,
                            resource(SmsR.string.number_needs_sim),
                        ),
                    ),
            )
            .performScrollTo()
            .performClick()
        compose.runOnIdle { model = model.copy(numberAccess = false) }
        compose.onNode(numbers and hasText(resource(SmsR.string.not_granted))).assertExists()
    }

    @Test
    fun loggingRemainsIndependentWhilePermissionsChange() {
        var model by
            mutableStateOf(
                state.copy(
                    phoneAccess = false,
                    numberAccess = true,
                    receiverDisplay = NumberDisplay.HIDDEN,
                ),
            )
        compose.setContent {
            AppTheme {
                DataManagementScreen(
                    model.home,
                    back = {},
                    actions = model.actions { model = it },
                    deleteLogs = {},
                    clearAppData = {},
                )
            }
        }
        fun toggle(name: String) = compose.onNodeWithContentDescription(name).performScrollTo()
        toggle(resource(SmsR.string.record_receiver)).assertIsOff().performClick().assertIsOn()
        check(
            !resource(SmsR.string.record_receiver_hint).endsWith(".") &&
                !resource(SmsR.string.record_receiver_hint).endsWith("。"),
        )
        val record = compose.onNodeWithContentDescription(resource(SmsR.string.record_receiver))
        record.performScrollTo().assertIsEnabled().assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText(resource(SmsR.string.record_receiver_hint)).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = false) }
        record.performScrollTo().performClick().assertIsOn()
        compose
            .onNodeWithText(
                resource(SmsR.string.number_inactive, resource(SmsR.string.number_needs_both)),
            )
            .assertExists()
        compose.runOnIdle { model = model.copy(phoneAccess = true) }
        compose
            .onNodeWithText(resource(SmsR.string.number_needs_read), substring = true)
            .assertExists()
        record.assertIsEnabled().assertIsOn()
        compose.runOnIdle { model = model.copy(numberAccess = true) }
        record.assertIsEnabled().assertIsOn()
        compose.onNodeWithText(resource(SmsR.string.record_receiver_hint)).assertExists()
        compose.runOnIdle { model = model.copy(numberAccess = false) }
        record.performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle {
            assertEquals(NumberDisplay.HIDDEN, model.receiverDisplay)
            model = model.copy(numberAccess = true)
        }
        record.assertIsOff()
    }

    @Test
    fun cleanupOnlyRunsTheConfirmedAction() {
        val receipt =
            Receipt(
                SmsDetails("10010", state.cards.first()),
                10L,
                personal.destination,
                personal.id,
            )
        var model by mutableStateOf(state.copy(logs = listOf(LogEntry(1, receipt, 20L, null))))
        var resets = 0
        compose.setContent {
            AppTheme {
                DataManagementScreen(
                    model.home,
                    back = {},
                    actions = model.actions { model = it },
                    deleteLogs = { model = model.copy(logs = emptyList()) },
                    clearAppData = { resets++ },
                )
            }
        }
        fun button(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo()
        button(R.string.delete_logs).performClick()
        compose.onNodeWithText(resource(R.string.delete_logs_hint)).assertExists()
        button(CoreR.string.cancel).performClick()
        button(R.string.delete_logs).assertIsEnabled().performClick()
        button(CoreR.string.delete).performClick()
        button(R.string.delete_logs).assertIsNotEnabled()
        button(R.string.clear_data).performClick()
        compose.onNodeWithText(resource(R.string.clear_data_hint)).assertExists()
        button(CoreR.string.cancel).performClick()
        compose.runOnIdle { assertEquals(0, resets) }
        button(R.string.clear_data).performClick()
        button(R.string.clear_and_exit).performClick()
        compose.runOnIdle { assertEquals(1, resets) }
    }

    @Test
    fun rulesCanBeFoundByNestedConditionNameOrTargetAndSwitchedIndependently() {
        val model =
            ForwardRule(
                "delivery",
                "Shipping",
                setOf(work.id),
                setOf(2),
                FilterGroup(listOf(FilterGroup(listOf(TextCondition(MatchField.BODY, "Parcel"))))),
            )
        val others =
            List(23) {
                if (it == 0)
                    ForwardRule("r0", "Private 0", setOf(work.id), setOf(3), enabled = false)
                else ForwardRule("r$it", "Private $it", setOf(personal.id), enabled = false)
            }
        var opened: String? = null
        compose.setContent {
            var snapshot by remember { mutableStateOf(state.copy(rules = others + model)) }
            AppTheme {
                Surface {
                    snapshot.ui.RuleList(
                        {},
                        { id ->
                            opened = id
                            if (id == null)
                                snapshot =
                                    snapshot.copy(
                                        rules =
                                            snapshot.rules +
                                                ForwardRule("new", "New rule", setOf(personal.id)),
                                    )
                        },
                        { id, _ ->
                            snapshot =
                                snapshot.copy(
                                    rules =
                                        snapshot.rules.map {
                                            if (it.id == id) it.copy(enabled = !it.enabled) else it
                                        },
                                )
                        },
                    )
                }
            }
        }
        compose.onNodeWithText(resource(SmsR.string.rules_last)).assertExists()
        val search = compose.onNode(hasSetTextAction())
        search.performTextReplacement("nothing")
        compose.onNodeWithText(resource(SmsR.string.no_rules_found)).assertExists()
        search.performTextReplacement("parcel")
        compose.onNodeWithText("Shipping").performClick()
        compose.runOnIdle { assertEquals("delivery", opened) }
        compose.onNodeWithText("Private 1").assertDoesNotExist()
        search.performTextReplacement("Work")
        val last =
            compose.onNodeWithContentDescription(resource(SmsR.string.rule_switch, "Shipping"))
        last.assertIsOn().performClick()
        compose.onNodeWithText(resource(CoreR.string.cancel)).performScrollTo().performClick()
        last.assertIsOn().performClick()
        compose.onNodeWithText(resource(R.string.turn_off_rule)).performScrollTo().performClick()
        last.assertIsOff()
        compose.onNodeWithText(resource(SmsR.string.rules_default)).assertExists()
        search.performTextReplacement("Private 22")
        compose.onNodeWithText(resource(SmsR.string.any_message)).assertExists()
        compose
            .onNodeWithContentDescription(resource(SmsR.string.rule_switch, "Private 22"))
            .assertIsOff()
        compose.onNodeWithContentDescription(resource(SmsR.string.clear_search)).performClick()
        compose.onNodeWithText("Private 0").assertExists()
        compose.onNodeWithText(resource(SmsR.string.waiting_card), substring = true).assertExists()
        search.performTextReplacement("parcel")
        compose.onNodeWithText(resource(SmsR.string.add_rule)).performClick()
        compose.onNodeWithText("New rule").assertIsDisplayed()
    }

    @Test
    fun restoringAConditionDialogRequiresTheSameDraft() {
        val saved = ForwardRule("existing", "Shipping", setOf(personal.id))
        fun newDraft() = RuleDraft(saved, state.ui) { resource(R.string.default_rule, it) }
        var draft = newDraft()
        draft.value =
            saved.copy(filter = FilterGroup(listOf(TextCondition(MatchField.BODY, "pickup"))))
        val restore = StateRestorationTester(compose)
        restore.setContent {
            AppTheme { Surface { RuleEditor(draft, state.ui, {}, {}, {}) } }
        }
        compose.onNodeWithText(resource(SmsR.string.add_condition)).performScrollTo().performClick()
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        field.performTextReplacement("Draft")
        restore.emulateSavedInstanceStateRestore()
        field.assertTextContains("Draft")
        draft = newDraft()
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("pickup").assertDoesNotExist()
        compose.onNodeWithText(resource(SmsR.string.add_condition)).performScrollTo().performClick()
        compose.onNodeWithText(resource(CoreR.string.cancel)).performClick()
        compose.runOnIdle { assertEquals(saved, draft.value) }
    }

    @Test
    fun collapsedGroupsPreserveNestedLogicAndUnsavedChanges() {
        val group =
            FilterGroup(
                listOf(
                    TextCondition(MatchField.SENDER, "Courier"),
                    TextCondition(MatchField.BODY, "Do not disturb", negated = true),
                ),
                Logic.ANY,
                negated = true,
            )
        val old =
            ForwardRule(
                "rule",
                "Alerts",
                setOf(work.id),
                setOf(2),
                FilterGroup(listOf(TextCondition(MatchField.CARRIER, "Test SIM"), group)),
                enabled = false,
            )
        val draft =
            RuleDraft(old, state.copy(rules = listOf(old)).ui) {
                resource(R.string.default_rule, it)
            }
        var saved: ForwardRule? = null
        var closed = false
        compose.setContent {
            AppTheme {
                Surface { RuleEditor(draft, state.ui, { closed = true }, { saved = it }, {}) }
            }
        }
        compose.onNodeWithText("Do not disturb").assertDoesNotExist()
        compose
            .onNodeWithContentDescription(resource(CoreR.string.expand))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Do not disturb").assertExists()
        compose.saveEditor()
        compose.runOnIdle { assertEquals(old, saved) }
        compose
            .onAllNodesWithContentDescription(resource(SmsR.string.remove_condition, 1))
            .onFirst()
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Do not disturb").assertExists()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(CoreR.string.discard_title)).assertExists()
        compose.onNodeWithText(resource(CoreR.string.cancel)).performClick()
        compose.saveEditor()
        compose.runOnIdle {
            check(!closed)
            assertEquals(listOf(group), saved!!.filter!!.children)
        }
    }

    @Test
    fun newGroupNeedsAFirstConditionAndTargetsOnlyTheOpenGroup() {
        val draft = RuleDraft(null, state.ui) { resource(R.string.default_rule, it) }
        var saved: ForwardRule? = null
        val restore = StateRestorationTester(compose)
        restore.setContent {
            AppTheme { Surface { RuleEditor(draft, state.ui, {}, { saved = it }, {}) } }
        }
        fun click(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo().performClick()
        val input = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        fun addCondition(value: String) {
            click(SmsR.string.add_condition)
            input.performTextReplacement(value)
            input.assertTextContains(value)
            compose
                .onNode(hasText(resource(CoreR.string.ok)) and hasAnyAncestor(isDialog()))
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText(value).assertExists()
        }
        click(SmsR.string.add_group)
        compose.onNodeWithText(resource(SmsR.string.first_condition)).assertExists()
        click(CoreR.string.cancel)
        compose.runOnIdle { check(!draft.changed) }

        click(SmsR.string.add_group)
        compose.onNodeWithText(resource(SmsR.string.message_body)).performClick()
        input.performTextReplacement("pickup")
        restore.emulateSavedInstanceStateRestore()
        input.assertTextContains("pickup")
        click(SmsR.string.create_group)
        compose.onAllNodesWithText("pickup", substring = true).assertCountEquals(1)
        compose.onAllNodesWithText(resource(SmsR.string.add_condition)).assertCountEquals(1)
        compose.onNodeWithText(resource(SmsR.string.add_group)).assertDoesNotExist()
        compose.onNodeWithText(resource(SmsR.string.add_subgroup)).assertExists()

        addCondition("Shipping")
        fun select(current: Int, next: Int, logic: Logic, negate: Boolean) {
            click(current)
            compose.onNodeWithText(resource(next)).performClick()
            compose.runOnIdle {
                val inner = draft.value.filter!!.children.single() as FilterGroup
                assertEquals(logic, inner.logic)
                assertEquals(negate, inner.negated)
            }
        }
        select(SmsR.string.match_all, SmsR.string.exclude_all, Logic.ALL, true)
        select(SmsR.string.exclude_all, SmsR.string.exclude_any, Logic.ANY, true)
        select(SmsR.string.exclude_any, SmsR.string.match_all, Logic.ALL, false)
        select(SmsR.string.match_all, SmsR.string.match_any, Logic.ANY, false)
        click(CoreR.string.collapse)
        addCondition("Shop")
        compose.saveEditor()
        compose.runOnIdle {
            val inner =
                FilterGroup(
                    listOf(
                        TextCondition(MatchField.BODY, "pickup"),
                        TextCondition(MatchField.SENDER, "Shipping"),
                    ),
                    Logic.ANY,
                )
            assertEquals(
                FilterGroup(listOf(inner, TextCondition(MatchField.SENDER, "Shop"))),
                saved!!.filter,
            )
        }
    }

    @Test
    fun deletionBeforeAnExpandedBranchPreservesWhereTheNextConditionGoes() {
        val first = TextCondition(MatchField.BODY, "signed")
        val inner = FilterGroup(listOf(first), Logic.ANY)
        val outer = FilterGroup(listOf(inner))
        val old = FilterGroup(listOf(TextCondition(MatchField.CARRIER, "Test SIM"), outer))
        val draft =
            RuleDraft(
                ForwardRule("old", "Deliveries", setOf(personal.id), filter = old),
                state.ui,
            ) {
                resource(R.string.default_rule, it)
            }
        val restore = StateRestorationTester(compose)
        restore.setContent { AppTheme { Surface { RuleEditor(draft, state.ui, {}, {}, {}) } } }
        repeat(2) {
            compose
                .onNodeWithContentDescription(resource(CoreR.string.expand))
                .performScrollTo()
                .performClick()
        }
        compose
            .onAllNodesWithContentDescription(resource(SmsR.string.remove_condition, 1))
            .onFirst()
            .performScrollTo()
            .performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onAllNodesWithText(resource(CoreR.string.collapse)).assertCountEquals(2)
        compose.onNodeWithText(resource(SmsR.string.add_condition)).performScrollTo().performClick()
        compose
            .onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            .performTextReplacement("Courier")
        compose.onNodeWithText(resource(CoreR.string.ok)).performScrollTo().performClick()
        compose.runOnIdle {
            val edited =
                inner.copy(children = listOf(first, TextCondition(MatchField.SENDER, "Courier")))
            assertEquals(FilterGroup(listOf(FilterGroup(listOf(edited)))), draft.value.filter)
        }
    }

    @Test
    fun removingLastItemCannotLeaveAnEmptyGroupOrSilentlyClearTheFilter() {
        val keep = TextCondition(MatchField.SENDER, "Shipping")
        val group = FilterGroup(listOf(TextCondition(MatchField.BODY, "arrived")))
        val filter = FilterGroup(listOf(keep, group))
        val draft =
            RuleDraft(
                ForwardRule("old", "Deliveries", setOf(personal.id), filter = filter),
                state.ui,
            ) {
                resource(R.string.default_rule, it)
            }
        compose.setContent { AppTheme { Surface { RuleEditor(draft, state.ui, {}, {}, {}) } } }
        fun click(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo().performClick()
        val removeFirst =
            compose.onAllNodesWithContentDescription(resource(SmsR.string.remove_condition, 1))

        compose
            .onNodeWithContentDescription(resource(SmsR.string.remove_group, 2))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(resource(SmsR.string.remove_group_hint)).assertExists()
        click(CoreR.string.cancel)
        compose.runOnIdle { assertEquals(filter, draft.value.filter) }
        compose
            .onNodeWithContentDescription(resource(CoreR.string.expand))
            .performScrollTo()
            .performClick()
        removeFirst.onLast().performScrollTo().performClick()
        compose.onNodeWithText(resource(SmsR.string.last_item_hint)).assertExists()
        click(SmsR.string.remove)
        compose.runOnIdle { assertEquals(FilterGroup(listOf(keep)), draft.value.filter) }
        removeFirst.onFirst().performScrollTo().performClick()
        compose.onNodeWithText(resource(SmsR.string.clear_filter_hint)).assertExists()
        click(CoreR.string.cancel)
        compose.runOnIdle { assertEquals(FilterGroup(listOf(keep)), draft.value.filter) }
        removeFirst.onFirst().performScrollTo().performClick()
        click(SmsR.string.remove)
        compose.onNodeWithText(resource(SmsR.string.no_filter)).assertExists()
        compose.runOnIdle { assertNull(draft.value.filter) }
    }

    @Test
    fun pickingSubscriptionsIsExplicitAndKeepsAbsentCardsUntilRemoved() {
        val rule =
            ForwardRule("sub", "Family", setOf(work.id), subscriptions = mapOf(33 to "Old SIM"))
        val draft = RuleDraft(rule, state.ui) { resource(R.string.default_rule, it) }
        compose.setContent {
            AppTheme { Surface { RuleEditor(draft, state.ui, {}, {}, {}) } }
        }
        fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        click(resource(SmsR.string.by_subscription))
        compose.onNodeWithText("Old SIM").assertIsOn().performClick()
        click(resource(CoreR.string.ok))
        compose.onNodeWithText(resource(SmsR.string.pick_subscription)).assertExists()
        click("SIM 2 · #22")
        click("SIM 1 · #11")
        click(resource(CoreR.string.ok))
        compose.runOnIdle {
            assertEquals(setOf(11, 22), draft.value.subscriptions.keys)
            assertEquals(emptySet<Int>(), draft.value.slots)
        }
        click("SIM 1")
        compose.runOnIdle {
            assertEquals(setOf(1), draft.value.slots)
            assertEquals(emptySet<Int>(), draft.value.subscriptions.keys)
        }
    }

    @Test
    fun conditionEditorValidatesRegexAndSavesOnlySelectedTargets() {
        val draft = RuleDraft(null, state.ui) { resource(R.string.default_rule, it) }
        var saved: ForwardRule? = null
        compose.setContent {
            AppTheme { Surface { RuleEditor(draft, state.ui, {}, { saved = it }, {}) } }
        }
        fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        compose.onNodeWithText(resource(SmsR.string.match_all)).assertDoesNotExist()
        compose.onNodeWithText(resource(SmsR.string.add_group)).assertExists()
        compose.onNodeWithText(resource(SmsR.string.all_sims)).assertIsSelected()
        click("SIM 1")
        compose.onNodeWithText("SIM 1").assertIsOn()
        compose.onNodeWithText(resource(SmsR.string.selected_sims_hint)).assertExists()
        click(resource(SmsR.string.all_sims))
        click("SIM 2")
        click(resource(SmsR.string.add_condition))
        compose.onNodeWithText(resource(SmsR.string.message_body)).performClick()
        compose.onNodeWithText(resource(SmsR.string.contains)).performClick()
        compose.onNodeWithText(resource(SmsR.string.regex_exclude)).performClick()
        val input = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        input.performTextReplacement("[")
        compose.onNodeWithText(resource(CoreR.string.ok)).performClick()
        compose.onNodeWithText(resource(SmsR.string.bad_pattern)).assertExists()
        input.performTextReplacement("parcel|delivery\n")
        compose.onNodeWithText(resource(CoreR.string.ok)).performClick()
        compose.onNodeWithText(resource(SmsR.string.regex_line_break)).assertExists()
        input.performTextReplacement("parcel|delivery")
        compose.onNodeWithText(resource(CoreR.string.ok)).performClick()
        compose
            .onNode(
                hasText(resource(SmsR.string.message_body)) and
                    hasText(resource(SmsR.string.regex_exclude)) and
                    hasText("parcel|delivery"),
            )
            .assertExists()
        compose.onNodeWithText(resource(SmsR.string.match_any)).assertDoesNotExist()
        compose.onNodeWithText("Personal").assertIsOn()
        click("Personal")
        click("Work")
        compose.saveEditor()
        compose.onNodeWithText(resource(SmsR.string.target_required)).assertIsDisplayed()
        assertNull(saved)
        click("Work")
        compose.saveEditor()
        compose.runOnIdle {
            val rule = checkNotNull(saved)
            assertEquals(setOf(2), rule.slots)
            assertEquals(setOf("b"), rule.targets)
            assertEquals(
                TextCondition(MatchField.BODY, "parcel|delivery", regex = true, negated = true),
                rule.filter?.children?.single(),
            )
        }
    }
}
