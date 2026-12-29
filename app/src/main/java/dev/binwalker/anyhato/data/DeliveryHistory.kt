package dev.binwalker.anyhato.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import dev.binwalker.anyhato.forward.DeliveryLog
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.LogDetails
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Registry
import dev.binwalker.anyhato.forward.SEND_TIMEOUT_MS
import java.time.DateTimeException
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.PolymorphicSerializer

internal data class HistorySnapshot(val entries: List<LogEntry>, val incomplete: Boolean)

private val detailsSerializer = PolymorphicSerializer(LogDetails::class)

internal class DeliveryHistory(
    context: Context,
    path: String,
    private val registry: Registry,
    private val onError: () -> Unit,
) : SQLiteOpenHelper(context, path, null, 5), DeliveryLog {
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
                            registry.json.encodeToString(detailsSerializer, receipt.details),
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

    fun snapshot(): HistorySnapshot =
        attempt {
            readableDatabase
                .rawQuery(
                    """SELECT id, metadata, received, channel, target, finished, reason, channel_id, zone, started
        FROM delivery WHERE finished IS NOT NULL ORDER BY received DESC, id DESC""",
                    null,
                )
                .use { rows ->
                    val entries = buildList {
                        while (rows.moveToNext()) {
                            // 未知来源的旧记录留在原表中，不能阻断其余来源的日志。
                            val entry =
                                try {
                                    rows.entry()
                                } catch (_: IllegalArgumentException) {
                                    continue
                                } catch (_: DateTimeException) {
                                    continue
                                }
                            add(entry)
                        }
                    }
                    val incomplete = entries.size != rows.count
                    if (incomplete) onError()
                    HistorySnapshot(entries, incomplete)
                }
        } ?: HistorySnapshot(emptyList(), false)

    private fun Cursor.entry(): LogEntry {
        val receipt =
            Receipt(
                registry.json.decodeFromString(detailsSerializer, getString(1)),
                getLong(2),
                Destination(getString(3), getString(4)),
                getString(7),
                getString(8)?.let(ZoneId::of) ?: ZoneId.systemDefault(),
            )
        val failure = getString(6)?.let { registry.failures[it] ?: Failure.Unavailable }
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
        // 上个进程的消息内容已丢失，未完成的投递只能记为超时。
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
        upgradeLegacyHistory(db, oldVersion, ::onCreate) {
            registry.json.encodeToString(detailsSerializer, it)
        }
    }
}

private fun result(finishedAt: Long, failure: Failure?) =
    ContentValues().apply {
        put("finished", finishedAt)
        put("reason", failure?.code)
    }
