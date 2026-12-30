package dev.binwalker.anyhato.ui.screens

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
import dev.binwalker.anyhato.data.phoneKey
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.source.sms.R
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

internal enum class LogFilter(@StringRes val title: Int) {
    ALL(R.string.filter_all),
    SUCCESS(R.string.success),
    FAILED(R.string.failed),
}

internal enum class LogPeriod(@StringRes val title: Int) {
    TODAY(R.string.today),
    YESTERDAY(R.string.yesterday),
    LAST_SEVEN(R.string.last_seven_days),
}

internal const val UNKNOWN_SLOT = 0

internal class BodyMatch(
    val term: String,
    val ids: Set<Long>? = null,
    @StringRes val error: Int? = null,
)

internal data class LogQuery(
    val status: LogFilter = LogFilter.ALL,
    val keyword: String = "",
    val sender: String = "",
    val receiver: String = "",
    val slots: Set<Int> = emptySet(),
    val from: LocalDate? = null,
    val through: LocalDate? = null,
    val period: LogPeriod? = null,
    @Transient val body: BodyMatch? = null,
) : Serializable {
    fun toggleSlot(slot: Int) = copy(slots = if (slot in slots) slots - slot else slots + slot)

    fun withPeriod(next: LogPeriod?) = copy(period = next, from = null, through = null)

    fun dates(today: LocalDate): Pair<LocalDate?, LocalDate?> =
        when (period) {
            LogPeriod.TODAY -> today to today
            LogPeriod.LAST_SEVEN -> today.minusDays(6) to today
            LogPeriod.YESTERDAY -> today.minusDays(1).let { it to it }
            null -> from to (through ?: from)
        }
}

// Keep body search terms and matching row IDs out of persistent storage
internal fun SharedPreferences.readQuery() =
    LogQuery(
        status = LogFilter.entries.find { it.name == getString("status", null) } ?: LogFilter.ALL,
        keyword = getString("keyword", null).orEmpty(),
        sender = getString("sender", null).orEmpty(),
        receiver = getString("receiver", null).orEmpty(),
        slots = getStringSet("slots", null).orEmpty().mapTo(mutableSetOf(), String::toInt),
        period = LogPeriod.entries.find { it.name == getString("period", null) },
        from = getString("from", null)?.let(LocalDate::parse),
        through = getString("through", null)?.let(LocalDate::parse),
    )

internal fun SharedPreferences.writeQuery(query: LogQuery) = edit {
    putString("status", query.status.name)
    putString("keyword", query.keyword)
    putString("sender", query.sender)
    putString("receiver", query.receiver)
    putStringSet("slots", query.slots.mapTo(mutableSetOf(), Int::toString))
    putString("period", query.period?.name)
    putString("from", query.from?.toString())
    putString("through", query.through?.toString())
}

internal fun groupLogs(
    logs: List<LogEntry>,
    query: LogQuery,
    today: LocalDate = LocalDate.now(),
    label: (Int) -> String,
): Map<LocalDate, List<LogEntry>> {
    val sender = query.sender.trim().phoneKey()
    val receiver = query.receiver.trim().phoneKey()
    val term = query.keyword.trim()
    val (start, end) = query.dates(today)
    if (query.body != null && query.body.ids == null) return emptyMap()
    val result = linkedMapOf<LocalDate, MutableList<LogEntry>>()
    for (entry in logs) {
        if (query.body?.ids?.contains(entry.id) == false) continue
        val receipt = entry.receipt
        if (
            query.status != LogFilter.ALL &&
                (entry.failure == null) != (query.status == LogFilter.SUCCESS)
        )
            continue
        if (query.slots.isNotEmpty() && (receipt.sms.sim.number ?: UNKNOWN_SLOT) !in query.slots)
            continue
        if (
            sender.isNotEmpty() &&
                !receipt.sms.sender.phoneKey().contains(sender, ignoreCase = true)
        )
            continue
        if (receiver.isNotEmpty() && receipt.sms.receiver?.phoneKey()?.contains(receiver) != true)
            continue
        // Keep messages on their original local date when the device changes time zones
        val day = Instant.ofEpochMilli(receipt.receivedAt).atZone(receipt.zone).toLocalDate()
        if (start != null && day < start || end != null && day > end) continue
        if (
            term.isNotEmpty() &&
                !receipt.sms.sender.contains(term, true) &&
                receipt.sms.receiver?.contains(term, true) != true &&
                !receipt.sms.sim.carrier.contains(term, true) &&
                receipt.sms.sim.label?.contains(term, true) != true &&
                !receipt.destination.name.contains(term, true) &&
                !receipt.destination.maskedTarget.contains(term, true) &&
                entry.failure?.let { label(it.title).contains(term, true) } != true
        )
            continue
        result.getOrPut(day) { mutableListOf() } += entry
    }
    return result
}
