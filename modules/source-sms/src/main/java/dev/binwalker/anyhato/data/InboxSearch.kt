package dev.binwalker.anyhato.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.provider.Telephony.Sms
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.sms
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val ARRIVAL_WINDOW_MS = 10_000L

internal fun String.phoneKey() = filterNot { it.isWhitespace() || it in "+()-." }

private fun String.addressKey(): String {
    val phone = phoneKey()
    return if (phone.all(Char::isDigit)) phone else trim().lowercase()
}

internal class InboxIndex(logs: List<LogEntry>) {
    private val senders =
        logs
            .groupBy { it.receipt.sms.sender.addressKey() }
            .mapValues { (_, entries) -> entries.groupBy { it.receipt.sms.smsAt } }

    fun find(sender: String, sent: Long, received: Long): List<Long> {
        val key = sender.addressKey()
        if (key.isEmpty()) return emptyList()
        val entries = senders[key] ?: return emptyList()
        // Use arrival time only if either SMS service center timestamp is missing
        val matches =
            entries[sent]
                ?: run {
                    val candidates =
                        if (sent > 0) entries[null].orEmpty().asSequence()
                        else entries.values.asSequence().flatten()
                    candidates
                        .filter { abs(it.receipt.receivedAt - received) <= ARRIVAL_WINDOW_MS }
                        .toList()
                }
        val first = matches.firstOrNull()?.receipt ?: return emptyList()
        // Allow multiple deliveries of one SMS but reject ambiguous matches
        if (
            matches.any {
                it.receipt.receivedAt != first.receivedAt ||
                    it.receipt.sms.sim != first.sms.sim ||
                    it.receipt.sms.smsAt != first.sms.smsAt
            }
        )
            return emptyList()
        return matches.map { it.id }
    }
}

fun Context.canReadInbox() = checkSelfPermission(Manifest.permission.READ_SMS) == PERMISSION_GRANTED

suspend fun Context.searchInbox(logs: List<LogEntry>, term: String): Set<Long> =
    withContext(Dispatchers.IO) {
        require(term.isNotBlank())
        if (!canReadInbox()) throw SecurityException()
        if (logs.isEmpty()) return@withContext emptySet()
        val first = logs.minOf {
            minOf(it.receipt.receivedAt, it.receipt.sms.smsAt ?: Long.MAX_VALUE)
        }
        val last = logs.maxOf { it.receipt.receivedAt }
        val literal = term.replace("!", "!!").replace("%", "!%").replace("_", "!_")
        // Let the provider match message bodies without returning them to the app
        val cursor =
            contentResolver.query(
                Sms.Inbox.CONTENT_URI,
                arrayOf(Sms.ADDRESS, Sms.DATE_SENT, Sms.DATE),
                "${Sms.DATE} BETWEEN ? AND ? AND ${Sms.BODY} LIKE ? ESCAPE '!'",
                arrayOf(
                    (first - ARRIVAL_WINDOW_MS).toString(),
                    (last + ARRIVAL_WINDOW_MS).toString(),
                    "%$literal%",
                ),
                null,
            ) ?: throw IllegalStateException()
        cursor.use {
            val index = InboxIndex(logs)
            val ids = mutableSetOf<Long>()
            while (it.moveToNext()) {
                ensureActive()
                ids.addAll(index.find(it.getString(0).orEmpty(), it.getLong(1), it.getLong(2)))
            }
            ids
        }
    }
