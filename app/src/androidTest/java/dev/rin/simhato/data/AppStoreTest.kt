package dev.rin.simhato.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import dev.rin.simhato.R
import dev.rin.simhato.channel.SavedChannel
import dev.rin.simhato.channel.telegram.TelegramConfig
import dev.rin.simhato.forward.Delivery
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Failure
import dev.rin.simhato.forward.ForwardChannel
import dev.rin.simhato.forward.IncomingSms
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.Receipt
import dev.rin.simhato.forward.Route
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.Target
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreTest {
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
            val delivery = Delivery(store.history, sms, targets)
            db.execSQL("DROP TRIGGER fail_start")
            delivery.send(1000)
            assertEquals(listOf("a", "b"), sent.sorted())
            assertEquals(2, store.history.logs().size)

            sent.clear()
            db.execSQL(
                "CREATE TRIGGER fail_end BEFORE UPDATE ON delivery WHEN OLD.channel_id = 'a' BEGIN SELECT RAISE(ABORT, 'full'); END",
            )
            Delivery(store.history, sms, targets).send(1000)
            assertEquals(listOf("a", "b"), sent.sorted())
            assertEquals(
                listOf("a", "b", "b"),
                store.history.logs().map { it.receipt.channelId }.sortedBy { it },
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
            Receipt("海雀快递", Sim(2, "测试", true), 100L, config.destination, receiver = "+1 555 0111")
        val store = AppStore(context, root)
        val next = AppStore(context, root)
        try {
            val historyVersion = store.history.changes.value
            store.update {
                it.save(SavedChannel("id", "测试", config)).copy(agreed = true, enabled = true)
            }
            assertEquals(historyVersion, store.history.changes.value)
            val settingsVersion = store.settingsChanges.value
            val (a, b) =
                checkNotNull(store.history.begin(listOf(receipt, receipt.copy(receivedAt = 120L))))
            store.open()
            assertTrue(store.history.logs().isEmpty())
            store.history.finish(a, 145L, null)
            val finishedVersion = store.history.changes.value
            assertTrue(finishedVersion > historyVersion)
            store.history.finish(a, 150L, Failure.Timeout)
            assertEquals(finishedVersion, store.history.changes.value)
            assertEquals(settingsVersion, store.settingsChanges.value)
            assertEquals(listOf(LogEntry(a, receipt, 145L, null)), store.history.logs())
            store.close()
            assertEquals(
                config.token,
                (next.settings().channels.single().config as TelegramConfig).token,
            )
            next.update { it.removeChannel("id") }
            val records = next.history.logs()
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
            assertTrue(next.history.logs().isEmpty())
            next.history.finish(pending, 200L, null)
            assertEquals(listOf(LogEntry(pending, receipt, 200L, null)), next.history.logs())
        } finally {
            store.close()
            next.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun upgradePreservesExistingLogAndMigratesOldConfigurationOnce() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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
            assertFalse(cfg.showFullSender)
            val original = store.history.logs().single()
            assertEquals("原记录", original.receipt.sender)
            assertEquals(null, original.receipt.receiver)
            assertEquals(null, original.receipt.senderSlot)
            assertFalse(cfg.recordReceiver)
            assertEquals("••••4567", original.receipt.destination.maskedTarget)
            assertEquals("telegram.token", original.failure?.code)
            assertTrue(cfg.showStatus)
            val dest = cfg.channels.single().route
            val row =
                Receipt(
                    "测试",
                    Sim(2, "A", true),
                    500,
                    dest.destination,
                    dest.id,
                    450,
                    java.time.ZoneId.of("Asia/Tokyo"),
                    "+815550303",
                    senderSlot = 1,
                )
            val id = checkNotNull(store.history.begin(listOf(row))).single()
            store.history.finish(id, 600, null, 510)
            assertEquals(LogEntry(id, row, 600, null, 510), store.history.logs().first())
            assertEquals(2, store.history.logs().size)
            assertFalse(store.history.logs().toString().contains(token))
        } finally {
            store.close()
            root.deleteRecursively()
        }
    }
}
