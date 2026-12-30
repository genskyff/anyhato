package dev.binwalker.anyhato.data

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramConfig
import dev.binwalker.anyhato.forward.Delivery
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.ForwardChannel
import dev.binwalker.anyhato.forward.IncomingSms
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.MessageTemplate
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails
import dev.binwalker.anyhato.forward.SmsProfile
import dev.binwalker.anyhato.forward.SmsSource
import dev.binwalker.anyhato.forward.Target
import dev.binwalker.anyhato.testRoute
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreTest {
    private fun smsContext(allowed: () -> Boolean = { true }) =
        object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationContext(): Context = this

            override fun checkSelfPermission(permission: String): Int =
                when (permission) {
                    Manifest.permission.RECEIVE_SMS ->
                        if (allowed()) PackageManager.PERMISSION_GRANTED
                        else PackageManager.PERMISSION_DENIED
                    Manifest.permission.READ_PHONE_STATE -> PackageManager.PERMISSION_DENIED
                    else -> super.checkSelfPermission(permission)
                }
        }

    @Test
    fun statusChecksAvailabilityOncePerReadAndRechecksOnRevocation() {
        var checks = 0
        var granted = true
        val context = smsContext {
            checks++
            granted
        }
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val store = AppStore(context, root)
        try {
            val target =
                SavedChannel("id", "Test", TelegramConfig("123456:" + "A".repeat(35), "12345678"))
            store.update { it.save(target).accept(SmsSource.id, true, startIfFirst = true) }
            checks = 0
            assertTrue(store.status().first.running)
            assertEquals(1, checks)
            granted = false
            assertFalse(store.status().first.running)
            assertEquals(2, checks)
            granted = true
            assertFalse(store.status().first.running)
            assertEquals(3, checks)
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun aColdStartAfterRevocationStopsOnceAndRestoringAccessDoesNotRestart() {
        var granted = true
        val context = smsContext { granted }
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val target =
            SavedChannel("id", "Test", TelegramConfig("123456:" + "A".repeat(35), "12345678"))
        var store = AppStore(context, root)
        try {
            store.update { it.save(target).accept(SmsSource.id, true, startIfFirst = true) }
            assertTrue(store.settings().enabled)
            store.close()
            granted = false
            store = AppStore(context, root)
            assertFalse(store.settings().enabled)
            val revision = store.settingsChanges.value
            assertFalse(store.settings().enabled)
            assertEquals(revision, store.settingsChanges.value)
            store.close()
            granted = true
            store = AppStore(context, root)
            val restored = store.settings()
            assertFalse(restored.enabled)
            assertTrue(restored.agreed)
            assertEquals(target.id, restored.channels.single().id)
            store.update { it.copy(enabled = true) }
            assertTrue(store.settings().enabled)
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun failedAutomaticStopKeepsSettingsAndRetriesWithoutRestarting() = runBlocking {
        var granted = true
        val context = smsContext { granted }
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val target =
            SavedChannel("id", "Test", TelegramConfig("123456:" + "A".repeat(35), "12345678"))
        val store = AppStore(context, root)
        try {
            store.update {
                it.save(target)
                    .save(Rule("one", "Test", setOf(target.id)))
                    .accept(SmsSource.id, true, startIfFirst = true)
            }
            val running = store.settings()
            assertTrue(running.enabled)
            val stopped = running.copy(enabled = false)
            // Block AtomicFile's staging path while keeping the original file readable
            val blocked = File(root, "channel.json.new")
            assertTrue(blocked.mkdir())
            granted = false
            assertEquals(stopped, store.settings())
            assertEquals(R.string.save_error, withTimeout(3000) { store.problems.first() })
            val revision = store.settingsChanges.value
            granted = true
            assertEquals(stopped, store.settings())
            assertEquals(revision, store.settingsChanges.value)
            assertThrows(SettingsFailure::class.java) { store.update { it.copy(enabled = true) } }
            assertTrue(blocked.delete())
            assertEquals(stopped, store.settings())
            val reopened = AppStore(context, root)
            try {
                val restored = reopened.settings()
                assertFalse(restored.enabled)
                assertEquals(target.id, restored.channels.single().id)
                assertEquals(stopped.rules, restored.rules)
            } finally {
                reopened.close()
            }
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun firstReleaseSettingsAndHistorySurviveAnUpdate() {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val file = File(root, "channel.json")
        val cipher = SettingsCipher()
        val token = "123456:" + "A".repeat(35)
        // Keep this first-release sample independent of the current serializer
        val baseline =
            """{"schemaVersion":2,"acceptedSources":["sms"],"enabled":true,
            "channels":[{"id":"t","name":"Sample","templateIds":{"sms":"m"},
              "config":{"type":"telegram","token":"$token","chatId":"55500123"}}],
            "rules":[{"type":"sms","id":"r","name":"SIM 1","targets":["t"],"slots":[1]}],
            "profiles":[{"type":"sms","recordReceiver":true}],
            "templates":[{"id":"m","sourceId":"sms","channelType":"telegram",
              "name":"Text","pattern":"{{body}}"}]}"""
        val store = AppStore(context, root)
        try {
            file.writeText(cipher.encrypt(baseline, create = true))
            SQLiteDatabase.openOrCreateDatabase(File(root, "history.db"), null).use { db ->
                db.execSQL(
                    """CREATE TABLE delivery(
                    id INTEGER PRIMARY KEY, metadata TEXT NOT NULL, received INTEGER NOT NULL,
                    channel TEXT NOT NULL, target TEXT NOT NULL, finished INTEGER, reason TEXT,
                    channel_id TEXT NOT NULL, zone TEXT NOT NULL, started INTEGER)""",
                )
                db.execSQL(
                    """INSERT INTO delivery VALUES (1,
                    '{"type":"sms","sender":"5550123","sim":{"number":1,"carrier":"Sample"}}',
                    1000,'Sample','••••0123',1200,NULL,'telegram','UTC',1100)""",
                )
                db.version = 5
            }
            val current = store.settings()
            assertTrue(current.enabled)
            assertTrue((current.profile(SmsSource) as SmsProfile).recordReceiver)
            assertEquals(setOf(1), (current.rules.single() as Rule).slots)
            assertEquals("{{body}}", current.patternFor(current.channels.single(), SmsSource))
            assertEquals(
                "5550123",
                (store.history.snapshot().entries.single().receipt.details as SmsDetails).sender,
            )
            store.update { it.copy(noticeMode = NoticeMode.OFF) }
            assertFalse(file.readText().contains(token))
            assertFalse(file.readText().contains("55500123"))
            val restored = store.registry.decodeSettings(cipher.decrypt(file.readText()))
            assertEquals(NoticeMode.OFF, restored.noticeMode)
            assertTrue((restored.channels.single().config as TelegramConfig).token == token)
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun missingKeyAndModifiedCiphertextNeverResetSettings() {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val file = File(root, "channel.json")
        val cipher = SettingsCipher()
        val original = """{"schemaVersion":2,"noticeMode":"OFF"}"""
        fun blocked(content: String, reader: SettingsCipher, reason: Int) {
            file.writeText(content)
            val store = AppStore(context, root, cipher = reader)
            try {
                assertFalse(store.settings().enabled)
                val error = assertThrows(SettingsFailure::class.java) { store.update { it } }
                assertEquals(reason, error.reason)
                assertEquals(content, file.readText())
            } finally {
                store.close()
            }
        }
        try {
            val sealed = cipher.encrypt(original, create = true)
            assertFalse(sealed == cipher.encrypt(original, create = false))
            blocked(
                sealed,
                SettingsCipher("missing-" + UUID.randomUUID()),
                R.string.settings_locked,
            )
            val start = sealed.indexOf("\"ciphertext\":\"") + "\"ciphertext\":\"".length
            val changed =
                sealed.replaceRange(start, start + 1, if (sealed[start] == 'A') "B" else "A")
            blocked(changed, cipher, R.string.settings_locked)
            blocked(original, cipher, R.string.settings_corrupt)
            blocked(
                cipher.encrypt("""{"schemaVersion":999}""", false),
                cipher,
                R.string.settings_corrupt,
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun unreadableSettingsStayDisabledAndCannotBeOverwritten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val config = File(root, "channel.json")
        val store = AppStore(context, root)
        try {
            val broken = """{"enabled":true,"channels":["""
            config.writeText(broken)
            assertFalse(store.settings().enabled)
            val error =
                assertThrows(SettingsFailure::class.java) {
                    store.update { it.copy(enabled = true) }
                }
            assertEquals(R.string.settings_corrupt, error.reason)
            assertEquals(broken, config.readText())
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun distinguishesReadErrorsFromWriteErrors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        File(root, "channel.json").mkdir()
        val reader = AppStore(context, root)
        val writer = AppStore(context, File.createTempFile("blocked", ".tmp", root))
        try {
            val read = assertThrows(SettingsFailure::class.java) { reader.update { it } }
            val write = assertThrows(SettingsFailure::class.java) { writer.update { it } }
            assertEquals(R.string.settings_error, read.reason)
            assertEquals(R.string.save_error, write.reason)
        } finally {
            reader.close()
            writer.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun historyFailuresDoNotCancelDeliveryToOtherTargets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val store = AppStore(context, root)
        val db = store.history.writableDatabase
        try {
            val sent = mutableListOf<String>()
            val sms = IncomingSms("Test", Sim(1, "test"), 100L, "test")
            val prepared = SmsProfile().prepare(sms, context::getString)
            val targets =
                listOf("a", "b").map { id ->
                    val route = testRoute(id, Destination(id, "••••1234"))
                    Target(
                        route,
                        ForwardChannel {
                            sent.add(id)
                            null
                        },
                    )
                }
            db.execSQL(
                "CREATE TRIGGER fail_start BEFORE INSERT ON delivery BEGIN SELECT RAISE(ABORT, 'full'); END",
            )
            val delivery = Delivery(store.history, prepared, targets)
            db.execSQL("DROP TRIGGER fail_start")
            delivery.send(1000)
            assertEquals(listOf("a", "b"), sent.sorted())
            assertEquals(2, store.history.snapshot().entries.size)

            sent.clear()
            db.execSQL(
                "CREATE TRIGGER fail_end BEFORE UPDATE ON delivery WHEN OLD.channel_id = 'a' BEGIN SELECT RAISE(ABORT, 'full'); END",
            )
            Delivery(store.history, prepared, targets).send(1000)
            assertEquals(listOf("a", "b"), sent.sorted())
            assertEquals(
                listOf("a", "b", "b"),
                store.history.snapshot().entries.map { it.receipt.channelId }.sortedBy { it },
            )
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun liveHistoryHandlesOutOfOrderCompletionBurstsAndReusedIds() = runBlocking {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val store = AppStore(context, root)
        val history = store.history
        val receipt =
            Receipt(SmsDetails("A", Sim(1, "Test")), 100L, Destination("Test", "••••1234"), "id")
        val snapshots = history.snapshots.produceIn(this)
        try {
            withTimeout(5000) {
                assertTrue(snapshots.receive().entries.isEmpty())
                val (a, b, c) =
                    checkNotNull(
                        history.begin(listOf(receipt, receipt, receipt.copy(receivedAt = 90))),
                    )
                history.finish(b, 110, null)
                val first = snapshots.receive().entries.single()
                assertEquals(b, first.id)
                history.finish(c, 120, Failure.Timeout)
                val second = snapshots.receive().entries
                assertEquals(listOf(b, c), second.map { it.id })
                assertSame(first, second.first())
                history.finish(a, 130, null)
                assertEquals(listOf(b, a, c), snapshots.receive().entries.map { it.id })
                history.deleteLogs()
                val ids =
                    checkNotNull(history.begin(listOf(receipt.copy(receivedAt = 200), receipt)))
                assertEquals(a, ids.first())
                ids.forEach { history.finish(it, 210, Failure.Timeout) }
                var latest = snapshots.receive()
                while (latest.entries.size != 2) latest = snapshots.receive()
                assertEquals(history.snapshot(), latest)
                assertEquals(200L, latest.entries.first().receipt.receivedAt)
            }
        } finally {
            snapshots.cancel()
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun historyHidesPendingAndRecoversItOnlyOnNextProcessOpen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val config = TelegramConfig("123456:" + "a".repeat(35), "-100012344444")
        val receipt =
            Receipt(
                SmsDetails(
                    "Puffin Express",
                    Sim(2, "Test", true),
                    90L,
                    "+1 555 0111",
                    senderSlot = 1,
                ),
                100L,
                Destination("Test", config.maskedTarget),
                "id",
                java.time.ZoneId.of("Asia/Tokyo"),
            )
        val store = AppStore(context, root)
        val next = AppStore(context, root)
        try {
            val historyVersion = store.history.changes.value
            store.update {
                it.save(SavedChannel("id", "Test", config))
                    .copy(acceptedSources = setOf(SmsSource.id), enabled = true)
            }
            assertEquals(historyVersion, store.history.changes.value)
            val settingsVersion = store.settingsChanges.value
            val (a, b) =
                checkNotNull(store.history.begin(listOf(receipt, receipt.copy(receivedAt = 120L))))
            store.open()
            assertTrue(store.history.snapshot().entries.isEmpty())
            store.history.finish(a, 145L, null, 110L)
            val finishedVersion = store.history.changes.value
            assertTrue(finishedVersion.version > historyVersion.version)
            store.history.finish(a, 150L, Failure.Timeout)
            assertEquals(finishedVersion, store.history.changes.value)
            assertEquals(settingsVersion, store.settingsChanges.value)
            val finished = LogEntry(a, receipt, 145L, null, 110L)
            assertEquals(listOf(finished), store.history.snapshot().entries)
            store.close()
            assertEquals(
                config.token,
                (next.settings().channels.single().config as TelegramConfig).token,
            )
            next.update { it.removeChannel("id") }
            val records = next.history.snapshot().entries
            assertEquals(listOf(b, a), records.map { it.id })
            assertEquals(Failure.Timeout, records.first().failure)
            assertEquals(30120L, records.first().finishedAt)
            assertEquals(finished, records.last())
            assertFalse(records.toString().contains(config.chatId))
            assertFalse(records.toString().contains(config.token))

            val pending = checkNotNull(next.history.begin(listOf(receipt))).single()
            val version = next.history.changes.value
            next.history.deleteLogs()
            assertTrue(next.history.changes.value.version > version.version)
            assertTrue(next.history.snapshot().entries.isEmpty())
            next.history.finish(pending, 200L, null)
            assertEquals(
                listOf(LogEntry(pending, receipt, 200L, null)),
                next.history.snapshot().entries,
            )
        } finally {
            store.close()
            next.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun savedTemplatesAreIsolatedPerTargetAndContentIsNeverLogged() = runBlocking {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val template =
            MessageTemplate(
                "short",
                "sms",
                Telegram.id,
                "Metadata",
                "{{sender_number}} → {{receiver_sim}}",
            )
        val token = "123456789:" + "A".repeat(35)
        val first =
            SavedChannel(
                "one",
                "First",
                TelegramConfig(token, "12345000"),
                templateIds = mapOf("sms" to "short"),
            )
        val second = SavedChannel("two", "Second", TelegramConfig(token, "12345001"))
        val sms =
            IncomingSms(
                "13812345678",
                Sim(2, "Test", subscriptionId = 16),
                100L,
                "SMS_PAYLOAD_{{from}}",
            )
        val writer = AppStore(context, root)
        val reader = AppStore(context, root)
        try {
            writer.update {
                it.save(template)
                    .save(first)
                    .save(second)
                    .save(Rule("both", "Both", setOf("one", "two")))
                    .save(Rule("extra", "Extra", setOf("one")))
                    .copy(acceptedSources = setOf(SmsSource.id), enabled = true)
            }
            writer.close()
            val settings = reader.settings()
            val sent = mutableMapOf<String, String>()
            val targets =
                settings.deliveryTargets(context, sms).map { plan ->
                    val fake = ForwardChannel { parts ->
                        sent[plan.route.id] = parts.joinToString("") { it.value }
                        null
                    }
                    Target(plan.route, fake, plan.pattern, format = plan.format)
                }
            val event = settings.profile(sms.source).prepare(context, sms)
            Delivery(reader.history, event, targets).send(2000)
            assertEquals("138••••5678 → SIM 2", sent["one"])
            assertTrue(sent.getValue("two").endsWith(sms.body))
            assertEquals(2, reader.history.snapshot().entries.size)
            val content = SettingsCipher().decrypt(File(root, "channel.json").readText())
            assertFalse(content.contains(sms.body))
            reader.history.readableDatabase.rawQuery("SELECT metadata FROM delivery", null).use {
                rows ->
                while (rows.moveToNext()) {
                    val value = rows.getString(0)
                    assertFalse(value.contains("subscriptionId"))
                    assertFalse(value.contains(sms.body))
                    assertFalse(value.contains(token))
                    assertFalse(value.contains("12345000"))
                }
            }
        } finally {
            writer.close()
            reader.close()
            root.deleteRecursively()
        }
        Unit
    }

    @Test
    fun unsupportedHistoryIsReportedWithoutRewritingTheDatabase() = runBlocking {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val file = File(root, "history.db")
        val store = AppStore(context, root)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { it.version = 1 }
            store.open()
            assertEquals(R.string.history_error, withTimeout(3000) { store.problems.first() })
            SQLiteDatabase.openOrCreateDatabase(file, null).use { assertEquals(1, it.version) }
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }
}
