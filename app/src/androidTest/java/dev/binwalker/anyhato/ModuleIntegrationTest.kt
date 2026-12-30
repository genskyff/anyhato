package dev.binwalker.anyhato

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager.PERMISSION_DENIED
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.channel.Channel
import dev.binwalker.anyhato.channel.ChannelConfig
import dev.binwalker.anyhato.channel.ChannelDraft
import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.channel.fake.FakeChannel
import dev.binwalker.anyhato.channel.fake.FakeConfig
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramConfig
import dev.binwalker.anyhato.control.Controls
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.data.*
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.forward.fake.*
import dev.binwalker.anyhato.ui.screens.permissionGroups
import dev.binwalker.anyhato.ui.theme.AppTheme
import dev.binwalker.anyhato.viewmodel.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

class ModuleIntegrationTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val context =
        object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this

            override fun checkSelfPermission(permission: String): Int =
                when (permission) {
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS,
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.READ_PHONE_NUMBERS -> PERMISSION_DENIED
                    else -> super.checkSelfPermission(permission)
                }
        }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:org.junit.Rule val folder = TemporaryFolder(app.cacheDir)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modules = Registry(listOf(SmsSource, FakeSource), listOf(Telegram, FakeChannel))
    private lateinit var store: AppStore
    private val format =
        MessageTemplate("sample", FakeSource.id, FakeChannel.id, "Short", "Event {{value}}")
    private val telegram =
        SavedChannel("chat", "Chat", TelegramConfig("123456789:" + "A".repeat(35), "123450000"))

    @Before
    fun setup() {
        store = AppStore(context, folder.root, modules)
        store.update { it.copy(noticeMode = NoticeMode.OFF).save(format, modules) }
    }

    @After
    fun close() {
        val job = scope.coroutineContext.job
        job.cancel()
        try {
            compose.waitUntil(5000) { job.isCompleted }
        } finally {
            store.close()
            FakeChannel.sent.clear()
        }
    }

    private fun host(data: AppStore = store) =
        Forwarder(context, data, scope) { delivery, deadline ->
            delivery.send(deadline - android.os.SystemClock.elapsedRealtime())
        }

    private fun show() {
        val controls = Controls(context, store, scope)
        val activity = compose.activity
        compose.setContent {
            val model = viewModel { HomeViewModel(controls) }
            AppTheme { AnyHatoContent(model, activity) }
        }
    }

    private fun awaitText(label: String) {
        compose.waitUntil(6000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun enableWithNotifications() {
        store.update {
            it.copy(noticeMode = NoticeMode.SHADE_ONLY)
                .save(SavedChannel("local", "Local", FakeConfig("address")))
                .save(FakeRule("rule", "Match", setOf("local")))
                .accept(FakeSource.id, true, startIfFirst = true)
        }
        assertTrue(store.settings().enabled)
    }

    @Test
    fun cancellingNotificationReviewDoesNotCountAsAPermissionRequest() {
        enableWithNotifications()
        show()
        awaitText(resource(R.string.notice_review))
        compose.onNodeWithText(resource(CoreR.string.cancel)).performClick()
        compose.waitUntil(5000) { store.settings().dismissedNotificationReview }
        assertFalse(store.settings().askedNotifications)
        assertTrue(store.settings().enabled)
        compose.onNodeWithText(resource(R.string.notice_review)).assertDoesNotExist()
    }

    @Test
    fun restoringDuringTheSystemPromptKeepsNotificationReviewClosed() {
        enableWithNotifications()
        val requests = mutableListOf<String>()
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry =
                    object : ActivityResultRegistry() {
                        override fun <I, O> onLaunch(
                            requestCode: Int,
                            contract: ActivityResultContract<I, O>,
                            input: I,
                            options: ActivityOptionsCompat?,
                        ) {
                            requests += input as String
                        }
                    }
            }
        val restoration = StateRestorationTester(compose)
        val activity = compose.activity
        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                val model = viewModel { HomeViewModel(Controls(context, store, scope)) }
                AppTheme { AnyHatoContent(model, activity) }
            }
        }
        val review = resource(R.string.notice_review)
        awaitText(review)
        compose.onNodeWithText(resource(CoreR.string.ok)).performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(review).assertDoesNotExist()
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), requests)
    }

    @Test
    fun addSecondChannelAndRouteWithoutSmsAccess() {
        show()
        val type = resource(FakeChannel.title)
        val topic = resource(FakeSource.title)
        val rules = resource(CoreR.string.source_rules, topic)
        awaitText(resource(R.string.open_setup))
        compose.onNodeWithText(resource(R.string.open_setup)).performClick()
        compose.onNodeWithText("Telegram Bot").assertExists()
        compose.onNodeWithText(type).performClick()
        compose.onNode(hasSetTextAction() and hasText(type)).performTextReplacement("Archive")
        compose.onNode(hasSetTextAction() and hasText("Fake address")).performTextInput("local")
        compose
            .onNodeWithText(topic + " · " + resource(R.string.template_selection))
            .performScrollTo()
            .performClick()
        compose.onNode(hasText("Short") and isSelectable()).performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.saveEditor()
        awaitText(resource(R.string.consent_source))
        compose.onNodeWithText(resource(CoreR.string.ok)).performScrollTo().performClick()
        compose.onNodeWithText("Local test only").assertExists()
        compose
            .onNode(hasText(resource(R.string.consent_source)) and hasAnyAncestor(isDialog()))
            .performScrollTo()
            .performClick()
        compose.waitUntil(6000) { store.settings().agreed }
        assertFalse(store.settings().enabled)
        assertEquals(setOf(FakeSource.id), store.settings().acceptedSources)
        runBlocking { FakeSource.emit(host(), "no rule") }
        assertTrue(store.history.snapshot().entries.isEmpty())
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        compose
            .onNodeWithText(resource(dev.binwalker.anyhato.source.sms.R.string.sms_settings))
            .assertDoesNotExist()
        compose
            .onNodeWithText(resource(dev.binwalker.anyhato.source.sms.R.string.sms))
            .assertDoesNotExist()
        compose.onNodeWithText("Uppercase").performScrollTo().performClick()
        compose.onNodeWithText(rules).performScrollTo().performClick()
        compose.onNodeWithText("New fake rule").performClick()
        compose.onNodeWithText("Route to Archive").performClick()
        awaitText("Fake rule")
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        awaitText(resource(CoreR.string.ready_to_start))
        compose
            .onNodeWithContentDescription(resource(CoreR.string.forwarding))
            .assertIsOff()
            .assertIsEnabled()
            .performClick()
        compose.waitUntil(6000) { store.settings().enabled }
        runBlocking {
            host().submit(SmsSource.id) { throw AssertionError("SMS must not be read") }
            FakeSource.emit(host(), "ok")
        }
        assertEquals(listOf("local" to "Event OK"), FakeChannel.sent.toList())
        awaitText("test · ok")
        compose.onNodeWithText("test · ok").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("local")).assertExists()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        compose.onNodeWithText(resource(R.string.data_management)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.delete_logs)).performScrollTo().assertIsEnabled()
    }

    @Test
    fun mixedRulesTemplatesSuccessAndFailureSurviveReopen() = runBlocking {
        val local =
            SavedChannel(
                "a",
                "Archive",
                FakeConfig("local"),
                templateIds = mapOf(FakeSource.id to format.id),
            )
        val error = SavedChannel("b", "Error", FakeConfig("reject"))
        store.update {
            it.save(telegram)
                .save(local)
                .save(error)
                .save(dev.binwalker.anyhato.forward.Rule("same", "SMS", setOf(telegram.id)))
                .save(FakeRule("same", "Event", setOf(local.id, error.id)))
                .updateProfile(FakeSource) { FakeProfile(true) }
                .accept(SmsSource.id, true)
                .accept(FakeSource.id, true)
                .copy(enabled = true)
        }
        val original = Controls(context, store, scope)
        assertTrue(original.current().running)
        assertEquals(R.string.some_sources_paused, original.current().detail)
        assertEquals(QuickAction.STOP, original.current().action)
        host().submit(SmsSource.id) { throw AssertionError("Permission gate must run first") }
        FakeSource.emit(host(), "skip", "other")
        assertTrue(store.history.snapshot().entries.isEmpty())
        val sms = IncomingSms("12345", Sim(1, "Carrier"), 10, "PRIVATE_TEXT")
        assertEquals(listOf(telegram.id), store.settings().targetsFor(sms).map { it.id })
        val receipt =
            Receipt(SmsDetails(sms.sender, sms.sim), 10, telegram.route.destination, telegram.id)
        store.history.finish(checkNotNull(store.history.begin(listOf(receipt))).single(), 20L, null)
        FakeSource.emit(host(), "private_text")
        assertEquals(listOf("local" to "Event PRIVATE_TEXT"), FakeChannel.sent.toList())
        store.close()
        val reverse = Registry(listOf(FakeSource, SmsSource), listOf(FakeChannel, Telegram))
        store = AppStore(context, folder.root, reverse)
        val saved = store.settings()
        assertEquals(FakeProfile(true), saved.profile(FakeSource))
        assertEquals(setOf(SmsSource.id, FakeSource.id), saved.acceptedSources)
        assertEquals(
            listOf(Telegram.id, FakeChannel.id, FakeChannel.id),
            saved.channels.map { it.config.channel.id },
        )
        assertEquals(listOf("a", "b"), saved.targetsFor(FakeEvent("hello")).map { it.id })
        assertEquals(format.pattern, saved.patternFor(saved.channels[1], FakeSource))
        val logs = store.history.snapshot().entries
        assertEquals(3, logs.size)
        assertEquals(FakeChannel.rejected, logs.single { it.receipt.channelId == "b" }.failure)
        assertNull(logs.single { it.receipt.channelId == "a" }.failure)
        val pages = saved.sourceStates(context, reverse, logs)
        assertEquals(listOf(2, 1), pages.map { it.state.logs.size })
        assertTrue(pages.first().state.logs.all { it.receipt.details == FakeDetails("test") })
        assertEquals(receipt, pages.last().state.logs.single().receipt)
        val savedText = SettingsCipher().decrypt(File(folder.root, "channel.json").readText())
        assertFalse(savedText.contains("PRIVATE_TEXT", true))
        store.history.readableDatabase.rawQuery("SELECT metadata FROM delivery", null).use { rows ->
            while (rows.moveToNext()) assertFalse(rows.getString(0).contains("PRIVATE_TEXT", true))
        }
        val controls = Controls(context, store, scope)
        val model = HomeViewModel(controls)
        model.toggleRule(FakeSource.id, "same")
        compose.waitUntil(5000) {
            !store.settings().rules.single { it.source.id == FakeSource.id }.enabled
        }
        assertFalse(store.settings().enabled)
        assertTrue(store.settings().targetsFor(sms).isEmpty())
        assertEquals(CoreR.string.missing_access, controls.current().detail)
        model.deleteRule(FakeSource.id, "same")
        assertEquals(SmsSource.id, store.settings().rules.single().source.id)
        store.update { it.accept(FakeSource.id, false) }
        assertFalse(controls.current().canToggle)
        host().submit(FakeSource.id) { throw AssertionError("Disabled source") }
        store.history.deleteLogs()
        assertTrue(store.history.snapshot().entries.isEmpty())
    }

    @Test
    fun losingTheLastRoutePersistsOffUntilManualRestart() = runBlocking {
        val target = SavedChannel("local", "Local", FakeConfig("address"))
        val rule = FakeRule("rule", "Match", setOf(target.id))
        store.update {
            it.save(target)
                .save(telegram)
                .save(rule)
                .accept(FakeSource.id, true, startIfFirst = true)
        }
        assertTrue(store.settings().enabled)
        FakeSource.emit(host(), "ignored", "unmatched")
        assertTrue(store.settings().enabled)
        store.update { it.save(target.copy(enabled = false)) }
        assertFalse(store.settings().enabled)
        val stored = SettingsCipher().decrypt(File(folder.root, "channel.json").readText())
        assertFalse(modules.decodeSettings(stored).enabled)
        store.update { it.copy(enabled = true) }
        assertFalse(store.settings().enabled)
        store.update { it.save(target) }
        store.close()
        store = AppStore(context, folder.root, modules)
        assertEquals(QuickAction.START, Controls(context, store, scope).current().action)
        host().submit(FakeSource.id) { throw AssertionError("Target was just re-enabled") }
        store.update { it.copy(enabled = true) }
        FakeSource.emit(host(), "ok")
        assertEquals("address" to "ok", FakeChannel.sent.single())
        store.update {
            it.copy(rules = emptyList()).removeChannel(target.id).removeChannel(telegram.id)
        }
        assertFalse(store.settings().agreed)
        assertFalse(store.settings().enabled)
        store.update { it.save(target) }
        assertFalse(store.settings().enabled)
    }

    @Test
    fun fakeModulesWorkAloneWithoutProductionRegistrations() = runBlocking {
        val allowed = AtomicBoolean(true)
        val failOnce = AtomicBoolean(true)
        val source =
            object : Source by FakeSource {
                override fun granted(context: Context) = allowed.get()

                override val listener = SourceListener { context, host, profile ->
                    if (failOnce.getAndSet(false)) error("sensitive")
                    FakeSource.listener.listen(context, host, profile)
                }
            }
        val registry = Registry(listOf(source), listOf(FakeChannel))
        val folder = folder.newFolder()
        val other = AppStore(context, folder, registry)
        try {
            val channel = SavedChannel("test", "Local", FakeConfig("out"))
            other.update {
                it.copy(noticeMode = NoticeMode.OFF)
                    .save(channel)
                    .save(FakeRule("one", "Test", setOf(channel.id)))
                    .accept(FakeSource.id, true)
                    .copy(enabled = true)
            }
            val controls = Controls(context, other, scope)
            assertTrue(controls.current().running)
            host(other).submit(SmsSource.id) { throw AssertionError("Unregistered source") }
            val queue = (app.applicationContext as AnyHato).queue
            val ingress = Forwarder(context, other, scope, queue::enqueue)
            other.startListeners(context, ingress, controls::publishStatus)
            suspend fun listeners(count: Int) {
                withTimeout(5000) { FakeSource.events.subscriptionCount.first { it == count } }
            }
            withTimeout(5000) { other.listenerFailures.first { it.contains(FakeSource.id) } }
            assertFalse(controls.current().running)
            withTimeout(5000) { other.listenerFailures.first { it.isEmpty() } }
            other.refresh()
            assertFalse(other.settings().enabled)
            controls.update { it.copy(enabled = true) }
            listeners(1)
            assertTrue(controls.current().running)
            FakeSource.events.emit("test")
            withTimeout(9000) { other.history.changes.first { it.version > 0 } }
            assertEquals("out" to "test", FakeChannel.sent.single())
            assertEquals(
                FakeDetails("test"),
                other.history.snapshot().entries.single().receipt.details,
            )
            assertEquals(
                FakeSource.id,
                other.settings().sourceStates(context, registry).single().state.source.id,
            )
            allowed.set(false)
            other.refresh()
            listeners(0)
            ingress.submit(FakeSource.id) { throw AssertionError("revoked") }
            assertFalse(other.settings().enabled)
            allowed.set(true)
            other.refresh()
            assertEquals(QuickAction.START, controls.current().action)
            assertFalse(other.settings().enabled)
            ingress.submit(FakeSource.id) { throw AssertionError("Needs manual restart") }
            controls.update { it.copy(enabled = true) }
            listeners(1)
            controls.update { it.copy(enabled = false) }
            listeners(0)
            controls.update { it.copy(enabled = true) }
            listeners(1)
            controls.update { it.accept(FakeSource.id, false) }
            listeners(0)
            val content = SettingsCipher().decrypt(File(folder, "channel.json").readText())
            val restored = registry.decodeSettings(content)
            assertEquals(other.settings(), restored)
        } finally {
            withTimeout(5000) { scope.coroutineContext.job.cancelAndJoin() }
            other.close()
        }
    }

    @Test
    fun templatesBelongToASourceAndChannelTypeNotAnIndividualTarget() {
        val rich = format.copy(id = "rich", channelType = Telegram.id, pattern = "||{{value}}||")
        val simple = rich.copy(id = "simple", name = "Other", pattern = "{{value}}")
        val chat = telegram.copy(templateIds = mapOf(FakeSource.id to rich.id))
        val work =
            chat.copy(
                id = "work",
                name = "Work",
                config = TelegramConfig("123456789:" + "A".repeat(35), "123450001"),
            )
        val archive =
            SavedChannel(
                "archive",
                "Archive",
                FakeConfig("local"),
                templateIds = mapOf(FakeSource.id to format.id),
            )
        val shared =
            store
                .settings()
                .save(rich, modules)
                .save(simple, modules)
                .save(chat)
                .save(work)
                .save(archive)
                .accept(FakeSource.id, true)
        fun draft(state: Settings) =
            ChannelDraft(work.id, Telegram.id, state, modules, context::getString)
        val referenced =
            shared
                .save(dev.binwalker.anyhato.forward.Rule("a", "Same", setOf(work.id)))
                .save(FakeRule("a", "Same", setOf(work.id)))
        assertEquals(
            listOf(SmsSource, FakeSource).map { resource(it.title) + " · Same" },
            draft(referenced).usedBy,
        )
        val choice = draft(shared)
        assertEquals(listOf(FakeSource), choice.sources)
        val sms = MessageTemplate("sms", SmsSource.id, Telegram.id, rich.name, "{{body}}")
        assertEquals(listOf(SmsSource, FakeSource), draft(shared.save(sms, modules)).sources)
        assertEquals(listOf(rich, simple), choice.choices(FakeSource))
        assertEquals(
            listOf(chat.name, work.name),
            TemplateDraft(FakeSource, Telegram, rich.id, shared, context::getString).usedBy,
        )
        assertThrows(IllegalArgumentException::class.java) { choice.select(FakeSource, format.id) }
        choice.select(FakeSource, simple.id)
        val updated = work.copy(templateIds = choice.templateIds)
        val separate = shared.save(updated)
        assertEquals(rich.pattern, separate.patternFor(chat, FakeSource))
        assertEquals(simple.pattern, separate.patternFor(updated, FakeSource))
        assertEquals(format.pattern, separate.patternFor(archive, FakeSource))
        val invalid = work.copy(templateIds = archive.templateIds)
        assertThrows(IllegalArgumentException::class.java) { shared.save(invalid) }
        assertThrows(IllegalArgumentException::class.java) {
            shared.save(format.copy(channelType = Telegram.id, name = "Moved"), modules)
        }
        assertTrue(draft(shared.copy(channels = listOf(invalid))).missingTemplate)
        assertEquals("", shared.patternFor(invalid, FakeSource))
    }

    @Test
    fun templateGroupsFollowTheSourceAndOpenTheMatchingChannelEditor() {
        val local =
            SavedChannel(
                "archive",
                "Archive",
                FakeConfig("local"),
                templateIds = mapOf(FakeSource.id to format.id),
            )
        store.update { it.save(telegram).save(local).accept(FakeSource.id, true) }
        show()
        val settings = resource(CoreR.string.settings)
        compose.waitUntil(6000) {
            compose.onAllNodesWithContentDescription(settings).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(settings).performClick()
        compose.onNodeWithText(resource(R.string.templates)).performScrollTo().performClick()
        val topic = resource(FakeSource.title)
        val sms = resource(SmsSource.title)
        val channel = resource(FakeChannel.title)
        compose.onNodeWithText("$topic → $channel").assertExists()
        compose.onNodeWithText(resource(R.string.template_usage, local.name)).assertExists()
        compose.onNodeWithText(resource(R.string.template_usage, telegram.name)).assertExists()
        compose.onNodeWithText(sms).performClick()
        compose.onNodeWithText(format.name).assertDoesNotExist()
        compose.onNodeWithText("$sms → $channel").assertExists()
        compose.onNodeWithText(topic).performClick()
        compose.onNodeWithText(format.name).performScrollTo().performClick()
        awaitText(resource(R.string.template_edit))
        compose.onNodeWithText("$topic → $channel").assertExists()
        compose.onNodeWithText(resource(R.string.template_plain_hint)).assertExists()
        compose.onNodeWithText("Event sample").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sameSmsUsesEachChannelsFormattingForPreviewAndDelivery() {
        val archive = SavedChannel("archive", "Archive", FakeConfig("local"))
        val settings =
            Settings().save(telegram).save(archive).accept(SmsSource.id, true, startIfFirst = true)
        val sms = IncomingSms("10010", Sim(1, "Test"), 100, "Sample")
        val profile = SmsProfile()
        val event = profile.prepare(sms, context::getString)
        val targets = settings.deliveryTargets(context, sms)
        assertEquals(listOf(telegram.id, archive.id), targets.map { it.route.id })
        for (target in targets) {
            val rich = target.route.id == telegram.id
            val pattern = SmsSource.defaultTemplate(target.format, context::getString)
            val preview =
                profile.preview(
                    SmsSource.examples.first(),
                    pattern,
                    target.format,
                    context::getString,
                )
            val actual = event.render(200, target.pattern, target.format)
            for (parts in listOf(preview, actual)) {
                assertEquals(rich, parts.any { it.bold })
                assertEquals(rich, parts.last().spoiler)
                assertTrue(parts.none { '*' in it.value || "||" in it.value })
            }
            assertEquals("Sample", actual.last().value)
        }
    }

    @Test
    fun smsAndAnotherSourceUseDifferentTemplatesForOneTarget() = runBlocking {
        val permission =
            object : ContextWrapper(context) {
                override fun checkSelfPermission(permission: String): Int =
                    if (permission == Manifest.permission.RECEIVE_SMS)
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    else super.checkSelfPermission(permission)
            }
        val sms = MessageTemplate("text", SmsSource.id, FakeChannel.id, "Short", "SMS {{body}}")
        val out =
            SavedChannel(
                "out",
                "Out",
                FakeConfig("shared"),
                templateIds = mapOf(SmsSource.id to sms.id, FakeSource.id to format.id),
            )
        store.update {
            it.save(sms, modules)
                .save(out)
                .save(FakeRule("event", "Events", setOf(out.id)))
                .accept(SmsSource.id, true)
                .accept(FakeSource.id, true)
                .copy(enabled = true)
        }
        val host = Forwarder(permission, store, scope) { delivery, _ -> delivery.send(3000) }
        host.submit(SmsSource.id) { IncomingSms("10010", Sim(2, "Test"), 100, "{{value}}") }
        FakeSource.emit(host, "{{body}}")
        assertEquals(
            listOf("shared" to "SMS {{value}}", "shared" to "Event {{body}}"),
            FakeChannel.sent.toList(),
        )
        assertEquals(
            setOf(SmsSource.id, FakeSource.id),
            store.history.snapshot().entries.map { it.receipt.details.sourceId }.toSet(),
        )
    }

    @Test
    fun unknownLogRowsAndSourceFailuresDoNotBreakOtherDeliveries() = runBlocking {
        val dest = SavedChannel("local", "Local", FakeConfig("local"))
        store.update {
            it.save(dest)
                .save(FakeRule("one", "Test", setOf(dest.id)))
                .accept(FakeSource.id, true)
                .copy(enabled = true)
        }
        val host = host()
        host.submit(FakeSource.id) { error("private payload") }
        assertEquals(R.string.event_error, withTimeout(3000) { store.problems.first() })
        try {
            host.submit(FakeSource.id) { throw CancellationException("cancelled") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {}
        FakeSource.emit(host, "first")
        val db = store.history.writableDatabase
        db.execSQL("UPDATE delivery SET metadata = ?", arrayOf("""{"type":"removed"}"""))
        val unknown = store.history.snapshot()
        assertTrue(unknown.incomplete && unknown.entries.isEmpty())
        assertEquals(R.string.history_error, withTimeout(3000) { store.problems.first() })
        FakeSource.emit(host, "second")
        val history = store.history.snapshot()
        assertTrue(history.incomplete)
        assertEquals(FakeDetails("test"), history.entries.single().receipt.details)
        db.rawQuery("SELECT COUNT(*) FROM delivery", null).use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        store.history.deleteLogs()
        assertEquals(HistorySnapshot(emptyList(), false), store.history.snapshot())
    }

    @Test
    fun sharedPermissionsAreMergedAndDenialAffectsOnlyOneChannel() = runBlocking {
        val phone =
            PermissionUse(
                Manifest.permission.READ_PHONE_STATE,
                android.R.string.ok,
                CoreR.string.missing_access,
            )
        val internet =
            PermissionUse(
                Manifest.permission.INTERNET,
                android.R.string.ok,
                CoreR.string.forwarding,
                PermissionKind.AUTOMATIC,
            )
        val restricted =
            object : Channel by FakeChannel {
                override val permissions = listOf(internet, phone)

                override fun granted(context: Context) = permissions.granted(context)
            }
        for (channels in listOf(listOf(Telegram, restricted), listOf(restricted, Telegram))) {
            val groups = permissionGroups(Registry(listOf(SmsSource, FakeSource), channels)).toMap()
            val onDemand =
                groups.getValue(R.string.on_demand_permissions).single { it.name == phone.name }
            assertEquals(2, onDemand.purposes.size)
            val automatic =
                groups.getValue(R.string.automatic_permissions).single { it.name == internet.name }
            assertEquals(3, automatic.purposes.size)
            assertTrue(R.string.update_network_purpose in automatic.purposes)
            assertEquals(1, groups.values.flatten().count { it.name == phone.name })
        }
        val blocked =
            object : ChannelConfig by FakeConfig("blocked") {
                override val channel = restricted

                override fun open(context: Context): ForwardChannel =
                    throw AssertionError("Missing permission")
            }
        val targets =
            listOf(SavedChannel("a", "One", blocked), SavedChannel("b", "Two", FakeConfig("ok")))
        val settings =
            Settings(
                channels = targets,
                acceptedSources = setOf(FakeSource.id),
                enabled = true,
                rules = listOf(FakeRule("one", "Test", setOf("a", "b"))),
            )
        assertTrue(settings.summary(context, modules, emptySet()).running)
        val onlyDenied =
            settings.copy(channels = targets.take(1)).summary(context, modules, emptySet())
        assertFalse(onlyDenied.canToggle)
        assertEquals(CoreR.string.missing_channel_permission, onlyDenied.detail)
        val event = FakeEvent("content")
        val delivery =
            Delivery(
                store.history,
                FakeProfile().prepare(context, event),
                settings.deliveryTargets(context, event),
            )
        assertFalse(delivery.requiresNetwork)
        delivery.send(3000)
        assertEquals("ok" to "content", FakeChannel.sent.single())
        val logs = store.history.snapshot().entries.associateBy { it.receipt.channelId }
        assertEquals(Failure.Permission, logs.getValue("a").failure)
        assertNull(logs.getValue("b").failure)
    }

    @Test
    fun acceptingOneSourceNeverEnablesAnother() {
        val settings = Settings().accept(SmsSource.id, true, startIfFirst = true)
        assertEquals(FakeSource.defaultProfile, settings.profile(FakeSource))
        val paused = settings.copy(enabled = false).accept(FakeSource.id, true, startIfFirst = true)
        assertFalse(paused.enabled)
        assertEquals(setOf(SmsSource.id, FakeSource.id), paused.acceptedSources)
        assertTrue(
            settings
                .save(telegram)
                .save(FakeRule("event", "event", setOf(telegram.id)))
                .targetsFor(FakeEvent("skip"))
                .isEmpty(),
        )
        assertThrows(IllegalArgumentException::class.java) {
            Registry(listOf(SmsSource, SmsSource), listOf(Telegram))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Registry(listOf(SmsSource), listOf(Telegram, Telegram))
        }
    }
}
