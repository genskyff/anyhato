package dev.rin.simhato.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import dev.rin.simhato.channel.failuresByCode
import dev.rin.simhato.forward.DeliveryLog
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Failure
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.Receipt
import dev.rin.simhato.forward.SEND_TIMEOUT_MS
import dev.rin.simhato.forward.Sim
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class DeliveryHistory(context: Context, path: String, private val onError: () -> Unit) :
    SQLiteOpenHelper(context, path, null, 4), DeliveryLog {
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()

    private inline fun <T> attempt(action: () -> T): T? =
        try {
            action()
        } catch (_: SQLiteException) {
            // 日志存储故障不能取消其他目标的投递。
            onError()
            null
        }

    fun open() {
        attempt { writableDatabase }
    }

    override fun begin(receipts: List<Receipt>): List<Long>? = attempt {
        writableDatabase.transaction {
            receipts.map { receipt ->
                val fields =
                    ContentValues().apply {
                        put("sender", receipt.sender)
                        put("sender_slot", receipt.senderSlot)
                        put("receiver", receipt.receiver)
                        put("received", receipt.receivedAt)
                        put("sim", receipt.sim.number)
                        put("carrier", receipt.sim.carrier)
                        put("embedded", receipt.sim.embedded)
                        put("channel", receipt.destination.name)
                        put("target", receipt.destination.maskedTarget)
                        put("channel_id", receipt.channelId)
                        put("sms_time", receipt.smsAt)
                        put("zone", receipt.zone.id)
                    }
                insertOrThrow("delivery", null, fields)
            }
        }
    }

    override fun finish(id: Long, finishedAt: Long, failure: Failure?, startedAt: Long?) {
        attempt {
            val changed =
                writableDatabase.update(
                    "delivery",
                    result(finishedAt, failure).apply { put("started", startedAt) },
                    "id = ? AND finished IS NULL",
                    arrayOf(id.toString()),
                )
            if (changed > 0) revision.update { it + 1 }
        }
    }

    fun deleteLogs() {
        // 保留发送中的记录，供投递任务写回结果。
        if (writableDatabase.delete("delivery", "finished IS NOT NULL", null) > 0)
            revision.update { it + 1 }
    }

    fun logs(): List<LogEntry> = attempt {
        readableDatabase
            .rawQuery(
                """SELECT id, sender, received, sim, carrier, embedded, channel, target, finished, reason,
        channel_id, sms_time, zone, started, receiver, sender_slot
        FROM delivery WHERE finished IS NOT NULL ORDER BY received DESC, id DESC""",
                null,
            )
            .use { rows -> buildList { while (rows.moveToNext()) add(rows.entry()) } }
    }
        .orEmpty()

    private fun Cursor.entry(): LogEntry {
        val sim = Sim(if (isNull(3)) null else getInt(3), getString(4), getInt(5) == 1)
        val receipt =
            Receipt(
                getString(1),
                sim,
                getLong(2),
                Destination(getString(6), getString(7)),
                getString(10),
                if (isNull(11)) null else getLong(11),
                getString(12)?.let(ZoneId::of) ?: ZoneId.systemDefault(),
                getString(14),
                if (isNull(15)) null else getInt(15),
            )
        val failure = getString(9)?.let { failuresByCode[it] ?: Failure.Unavailable }
        return LogEntry(
            getLong(0),
            receipt,
            getLong(8),
            failure,
            if (isNull(13)) null else getLong(13),
        )
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE delivery(
            id INTEGER PRIMARY KEY, sender TEXT NOT NULL, received INTEGER NOT NULL,
            sim INTEGER, carrier TEXT NOT NULL, embedded INTEGER NOT NULL,
            channel TEXT NOT NULL, target TEXT NOT NULL,
            finished INTEGER, reason TEXT,
            channel_id TEXT, sms_time INTEGER, zone TEXT, started INTEGER, receiver TEXT,
            sender_slot INTEGER)""",
        )
    }

    override fun onOpen(db: SQLiteDatabase) {
        // 上个进程的短信正文已丢失，未完成的投递只能记为超时。
        db.execSQL(
            "UPDATE delivery SET finished = MIN(received + ?, ?), reason = ? WHERE finished IS NULL",
            arrayOf<Any>(
                SEND_TIMEOUT_MS,
                System.currentTimeMillis(),
                Failure.Timeout.code,
            ),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE delivery ADD COLUMN channel_id TEXT")
            db.execSQL("ALTER TABLE delivery ADD COLUMN sms_time INTEGER")
            db.execSQL("ALTER TABLE delivery ADD COLUMN zone TEXT")
            db.execSQL("ALTER TABLE delivery ADD COLUMN started INTEGER")
            db.execSQL("ALTER TABLE delivery DROP COLUMN detail")
            db.execSQL("ALTER TABLE delivery DROP COLUMN fix")
            // 将旧版中文错误转为可本地化的错误码。
            db.execSQL(
                """UPDATE delivery SET reason = CASE reason
                WHEN '网络连接超时' THEN 'timeout'
                WHEN 'Bot Token 无效' THEN 'telegram.token'
                WHEN '无法访问目标会话' THEN 'telegram.chat'
                WHEN 'Telegram 服务暂时不可用' THEN 'telegram.service'
                ELSE 'unavailable' END WHERE reason IS NOT NULL""",
            )
            db.execSQL("UPDATE delivery SET carrier = '' WHERE carrier = '未知运营商'")
            db.execSQL("UPDATE delivery SET sender = '' WHERE sender = '未知发送方'")
            db.execSQL(
                "UPDATE delivery SET target = substr(target, 4) WHERE target LIKE '会话 ••••%'",
            )
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE delivery ADD COLUMN receiver TEXT")
        if (oldVersion < 4) db.execSQL("ALTER TABLE delivery ADD COLUMN sender_slot INTEGER")
    }
}

private fun result(finishedAt: Long, failure: Failure?) =
    ContentValues().apply {
        put("finished", finishedAt)
        put("reason", failure?.code)
    }
