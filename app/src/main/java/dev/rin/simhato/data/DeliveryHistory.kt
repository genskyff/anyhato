package dev.rin.simhato.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import dev.rin.simhato.forward.DeliveryLog
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Failure
import dev.rin.simhato.forward.LogDetails
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.Receipt
import dev.rin.simhato.forward.SEND_TIMEOUT_MS
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.SmsDetails
import dev.rin.simhato.forward.failuresByCode
import dev.rin.simhato.forward.settingsJson
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.PolymorphicSerializer

private val detailsSerializer = PolymorphicSerializer(LogDetails::class)

internal class DeliveryHistory(context: Context, path: String, private val onError: () -> Unit) :
    SQLiteOpenHelper(context, path, null, 5), DeliveryLog {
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
                        put(
                            "metadata",
                            settingsJson.encodeToString(detailsSerializer, receipt.details),
                        )
                        put("received", receipt.receivedAt)
                        put("channel", receipt.destination.name)
                        put("target", receipt.destination.maskedTarget)
                        put("channel_id", receipt.channelId)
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
                """SELECT id, metadata, received, channel, target, finished, reason, channel_id, zone, started
        FROM delivery WHERE finished IS NOT NULL ORDER BY received DESC, id DESC""",
                null,
            )
            .use { rows -> buildList { while (rows.moveToNext()) add(rows.entry()) } }
    }
        .orEmpty()

    private fun Cursor.entry(): LogEntry {
        val receipt =
            Receipt(
                settingsJson.decodeFromString(detailsSerializer, getString(1)),
                getLong(2),
                Destination(getString(3), getString(4)),
                getString(7),
                getString(8)?.let(ZoneId::of) ?: ZoneId.systemDefault(),
            )
        val failure = getString(6)?.let { failuresByCode[it] ?: Failure.Unavailable }
        return LogEntry(
            getLong(0),
            receipt,
            getLong(5),
            failure,
            if (isNull(9)) null else getLong(9),
        )
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE delivery(
            id INTEGER PRIMARY KEY, metadata TEXT NOT NULL, received INTEGER NOT NULL,
            channel TEXT NOT NULL, target TEXT NOT NULL, finished INTEGER, reason TEXT,
            channel_id TEXT, zone TEXT, started INTEGER)""",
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
        if (oldVersion < 5) migrateSmsDetails(db)
    }

    private fun migrateSmsDetails(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE delivery RENAME TO sms_delivery")
        onCreate(db)
        db.compileStatement(
                """INSERT INTO delivery (id, metadata, received, channel, target, finished, reason, channel_id, zone, started)
            SELECT id, ?, received, channel, target, finished, reason, channel_id, zone, started
            FROM sms_delivery WHERE id = ?""",
            )
            .use { insert ->
                db.rawQuery(
                        "SELECT id, sender, sim, carrier, embedded, sms_time, receiver, sender_slot FROM sms_delivery",
                        null,
                    )
                    .use { rows ->
                        while (rows.moveToNext()) {
                            val details =
                                SmsDetails(
                                    rows.getString(1),
                                    Sim(
                                        if (rows.isNull(2)) null else rows.getInt(2),
                                        rows.getString(3),
                                        rows.getInt(4) == 1,
                                    ),
                                    if (rows.isNull(5)) null else rows.getLong(5),
                                    rows.getString(6),
                                    if (rows.isNull(7)) null else rows.getInt(7),
                                )
                            insert.bindString(
                                1,
                                settingsJson.encodeToString(detailsSerializer, details),
                            )
                            insert.bindLong(2, rows.getLong(0))
                            check(insert.executeInsert() == rows.getLong(0))
                        }
                    }
            }
        db.execSQL("DROP TABLE sms_delivery")
    }
}

private fun result(finishedAt: Long, failure: Failure?) =
    ContentValues().apply {
        put("finished", finishedAt)
        put("reason", failure?.code)
    }
