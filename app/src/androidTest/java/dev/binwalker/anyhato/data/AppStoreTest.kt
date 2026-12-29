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
import dev.binwalker.anyhato.forward.NumberDisplay
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Route
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails
import dev.binwalker.anyhato.forward.SmsProfile
import dev.binwalker.anyhato.forward.SmsSource
import dev.binwalker.anyhato.forward.Target
import dev.binwalker.anyhato.forward.sms
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            // 阻止 AtomicFile 创建临时文件，保留原配置可读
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
                    val route = Route(id, Destination(id, "••••1234"))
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
    fun historyHidesPendingAndRecoversItOnlyOnNextProcessOpen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val config = TelegramConfig("123456:" + "a".repeat(35), "-100012344444")
        val receipt =
            Receipt(
                SmsDetails("海雀快递", Sim(2, "测试", true), receiver = "+1 555 0111"),
                100L,
                config.destination,
            )
        val store = AppStore(context, root)
        val next = AppStore(context, root)
        try {
            val historyVersion = store.history.changes.value
            store.update {
                it.save(SavedChannel("id", "测试", config))
                    .copy(acceptedSources = setOf(SmsSource.id), enabled = true)
            }
            assertEquals(historyVersion, store.history.changes.value)
            val settingsVersion = store.settingsChanges.value
            val (a, b) =
                checkNotNull(store.history.begin(listOf(receipt, receipt.copy(receivedAt = 120L))))
            store.open()
            assertTrue(store.history.snapshot().entries.isEmpty())
            store.history.finish(a, 145L, null)
            val finishedVersion = store.history.changes.value
            assertTrue(finishedVersion > historyVersion)
            store.history.finish(a, 150L, Failure.Timeout)
            assertEquals(finishedVersion, store.history.changes.value)
            assertEquals(settingsVersion, store.settingsChanges.value)
            assertEquals(listOf(LogEntry(a, receipt, 145L, null)), store.history.snapshot().entries)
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
            assertEquals(LogEntry(a, receipt, 145L, null), records.last())
            assertFalse(records.toString().contains(config.chatId))
            assertFalse(records.toString().contains(config.token))

            val pending = checkNotNull(next.history.begin(listOf(receipt))).single()
            val version = next.history.changes.value
            next.history.deleteLogs()
            assertTrue(next.history.changes.value > version)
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
            assertFalse(File(root, "channel.json").readText().contains(sms.body))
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
    fun v4UpgradeKeepsBothCardsTimesAndPendingIds() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val file = File(root, "history.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """CREATE TABLE delivery(
                id INTEGER PRIMARY KEY, sender TEXT NOT NULL, received INTEGER NOT NULL,
                sim INTEGER, carrier TEXT NOT NULL, embedded INTEGER NOT NULL,
                channel TEXT NOT NULL, target TEXT NOT NULL, finished INTEGER, reason TEXT,
                channel_id TEXT, sms_time INTEGER, zone TEXT, started INTEGER, receiver TEXT, sender_slot INTEGER)""",
            )
            db.execSQL(
                """INSERT INTO delivery VALUES
                (42,'10010',300,2,'A "Net"',1,'Home','••••1234',320,NULL,'a',290,'Asia/Tokyo',310,'+15550101',1),
                (50,'Service',350,NULL,'',0,'Work','••••1111',NULL,NULL,'b',NULL,NULL,NULL,NULL,NULL)""",
            )
            db.version = 4
        }
        val store = AppStore(context, root)
        try {
            val (pending, complete) = store.history.snapshot().entries
            assertEquals(50L, pending.id)
            assertEquals(Failure.Timeout, pending.failure)
            assertEquals(SmsDetails("Service", Sim(null, "")), pending.receipt.sms)
            val details = SmsDetails("10010", Sim(2, "A \"Net\"", true), 290, "+15550101", 1)
            val receipt =
                Receipt(
                    details,
                    300,
                    Destination("Home", "••••1234"),
                    "a",
                    java.time.ZoneId.of("Asia/Tokyo"),
                )
            assertEquals(LogEntry(42, receipt, 320, null, 310), complete)
            assertEquals(51L, store.history.begin(listOf(receipt))?.single())
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun upgradePreservesExistingLogAndMigratesOldConfigurationOnce() {
        val context = smsContext()
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val file = File(root, "channel.json")
        val token = "123456:" + "T".repeat(35)
        val chat = "-10001234567"
        file.writeText(
            """{"telegram":{"token":"$token","chatId":"$chat"},"agreed":true,"enabled":true}""",
        )
        SQLiteDatabase.openOrCreateDatabase(File(root, "history.db"), null).use { db ->
            db.execSQL(
                """CREATE TABLE delivery(
            id INTEGER PRIMARY KEY, sender TEXT NOT NULL, received INTEGER NOT NULL,
            sim INTEGER, carrier TEXT NOT NULL, embedded INTEGER NOT NULL,
            channel TEXT NOT NULL, target TEXT NOT NULL,
            finished INTEGER, reason TEXT, detail TEXT, fix INTEGER)""",
            )
            db.execSQL(
                "INSERT INTO delivery VALUES (1,'原记录',100,1,'旧卡',0,'原目标','会话 ••••4567',120,'Bot Token 无效','旧提示',1)",
            )
            db.version = 1
        }
        val store = AppStore(context, root)
        try {
            store.open()
            val cfg = store.settings()
            assertTrue(cfg.enabled && cfg.agreed)
            assertTrue(file.readText().contains("\"channels\""))
            assertEquals(NumberDisplay.MASKED, (cfg.profile(SmsSource) as SmsProfile).senderDisplay)
            val original = store.history.snapshot().entries.single()
            assertEquals("原记录", original.receipt.sms.sender)
            assertEquals(null, original.receipt.sms.receiver)
            assertEquals(null, original.receipt.sms.senderSlot)
            assertFalse((cfg.profile(SmsSource) as SmsProfile).recordReceiver)
            assertEquals("••••4567", original.receipt.destination.maskedTarget)
            assertEquals("telegram.token", original.failure?.code)
            assertEquals(NoticeMode.WITH_ICON, cfg.noticeMode)
            val dest = cfg.channels.single().route
            val row =
                Receipt(
                    SmsDetails("测试", Sim(2, "A", true), 450, "+815550303", senderSlot = 1),
                    500,
                    dest.destination,
                    dest.id,
                    java.time.ZoneId.of("Asia/Tokyo"),
                )
            val id = checkNotNull(store.history.begin(listOf(row))).single()
            store.history.finish(id, 600, null, 510)
            assertEquals(
                LogEntry(id, row, 600, null, 510),
                store.history.snapshot().entries.first(),
            )
            assertEquals(2, store.history.snapshot().entries.size)
            assertFalse(store.history.snapshot().entries.toString().contains(token))
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }
}
