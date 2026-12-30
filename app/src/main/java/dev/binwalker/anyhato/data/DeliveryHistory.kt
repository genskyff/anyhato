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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.PolymorphicSerializer

internal data class HistorySnapshot(val entries: List<LogEntry>, val incomplete: Boolean)

private val emptyHistory = HistorySnapshot(emptyList(), false)
private val detailsSerializer = PolymorphicSerializer(LogDetails::class)
private val newestFirst =
    compareByDescending<LogEntry> { it.receipt.receivedAt }.thenByDescending { it.id }

internal class DeliveryHistory(
    context: Context,
    path: String,
    private val registry: Registry,
    private val onError: () -> Unit,
) : SQLiteOpenHelper(context, path, null, 5), DeliveryLog {
    data class Change(val version: Long, val completedId: Long? = null)

    private val revision = MutableStateFlow(Change(0))
    val changes = revision.asStateFlow()

    private inline fun <T> attempt(action: () -> T): T? =
        try {
            action()
        } catch (_: SQLiteException) {
            // Log failures must not interrupt other deliveries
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
            if (changed > 0) revision.update { Change(it.version + 1, id) }
        }
    }

    fun deleteLogs() {
        // Pending deliveries still need their rows to record the outcome
        if (writableDatabase.delete("delivery", "finished IS NOT NULL", null) > 0)
            revision.update { Change(it.version + 1) }
    }

    val snapshots = flow {
        var version = -1L
        var current = emptyHistory
        changes.collect { change ->
            val id = change.completedId
            // A missed revision can hide a deletion or a reused row ID
            current =
                if (id == null || current.entries.isEmpty() || change.version != version + 1)
                    snapshot()
                else current.withCompleted(id) ?: emptyHistory
            version = change.version
            emit(current)
        }
    }

    private fun HistorySnapshot.withCompleted(id: Long): HistorySnapshot? {
        val result = query(id) ?: return null
        val entry =
            result.entries.singleOrNull()
                ?: return copy(incomplete = incomplete || result.incomplete)
        val index = entries.binarySearch(entry, newestFirst)
        if (index >= 0) return this
        return copy(entries = entries.toMutableList().apply { add(index.inv(), entry) })
    }

    fun snapshot(): HistorySnapshot = query(null) ?: emptyHistory

    private fun query(id: Long?): HistorySnapshot? = attempt {
        val filter = if (id == null) "ORDER BY received DESC, id DESC" else "AND id = ?"
        readableDatabase
            .rawQuery(
                """SELECT id, metadata, received, channel, target, finished, reason, channel_id, zone, started
        FROM delivery WHERE finished IS NOT NULL $filter""",
                id?.let { arrayOf(it.toString()) },
            )
            .use { rows ->
                val entries = buildList {
                    while (rows.moveToNext()) {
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
    }

    private fun Cursor.entry(): LogEntry {
        val receipt =
            Receipt(
                registry.json.decodeFromString(detailsSerializer, getString(1)),
                getLong(2),
                Destination(getString(3), getString(4)),
                requireNotNull(getString(7)),
                ZoneId.of(requireNotNull(getString(8))),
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
            channel_id TEXT NOT NULL, zone TEXT NOT NULL, started INTEGER)""",
        )
    }

    override fun onOpen(db: SQLiteDatabase) {
        // Message bodies are lost with the process, so pending deliveries cannot be retried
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
        throw SQLiteException("Unsupported history schema $oldVersion")
    }
}

private fun result(finishedAt: Long, failure: Failure?) =
    ContentValues().apply {
        put("finished", finishedAt)
        put("reason", failure?.code)
    }
