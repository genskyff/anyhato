package dev.binwalker.anyhato.ui.screens

import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails
import dev.binwalker.anyhato.forward.sms
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LogQueryTest {
    private val midnight = Instant.parse("2026-12-27T15:00:00Z").toEpochMilli()
    private val day = LocalDate.of(2026, 12, 28)
    private val receipt =
        Receipt(
            SmsDetails("+1 (555) 0101", Sim(2, "Nagi", true), receiver = "+81 555-0123"),
            midnight,
            Destination("Personal", "••••1234"),
            "a",
            zone = ZoneId.of("Asia/Tokyo"),
        )
    private val history =
        listOf(
            LogEntry(
                3,
                receipt.copy(
                    details = SmsDetails("Shop", Sim(null, "")),
                    receivedAt = midnight + 86_400_000L,
                ),
                midnight + 86_401_000L,
                null,
            ),
            LogEntry(2, receipt, midnight + 1, Failure.Timeout),
            LogEntry(
                1,
                receipt.copy(
                    details = SmsDetails(receipt.sms.sender, Sim(1, "A")),
                    zone = ZoneId.of("America/New_York"),
                ),
                midnight + 4,
                null,
            ),
        )

    private fun results(query: LogQuery, today: LocalDate = day) =
        groupLogs(history, query, today) { "Connection timed out" }.values.flatten().map { it.id }

    @Test
    fun contentResultsIntersectOtherFiltersAndStayOutOfSavedState() {
        val body = BodyMatch("secret term", setOf(2L, 3L))
        val query = LogQuery(slots = setOf(2), body = body)
        assertEquals(listOf(2L), results(query))
        assertEquals(emptyList<Long>(), results(query.copy(status = LogFilter.SUCCESS)))
        assertEquals(emptyList<Long>(), results(query.copy(body = BodyMatch("none", emptySet()))))
        val bytes =
            ByteArrayOutputStream()
                .apply { ObjectOutputStream(this).use { it.writeObject(query) } }
                .toByteArray()
        assertFalse(bytes.decodeToString().contains(body.term))
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
        assertEquals(query.copy(body = null), restored)
    }

    @Test
    fun relativeDaysRollOverAndIntersectTheUnionOfSelectedSlots() {
        val today = LogQuery(from = day.minusDays(3)).withPeriod(LogPeriod.TODAY)
        assertEquals(listOf(2L), results(today))
        assertEquals(listOf(3L), results(today, day.plusDays(1)))
        assertEquals(listOf(1L), results(today.withPeriod(LogPeriod.YESTERDAY)))
        val week = today.withPeriod(LogPeriod.LAST_SEVEN)
        assertEquals(listOf(2L, 1L), results(week))
        assertEquals(listOf(3L, 2L), results(week, day.plusDays(6)))
        assertEquals(listOf(3L), results(week, day.plusDays(7)))
        val both = week.toggleSlot(1).toggleSlot(2)
        assertEquals(listOf(2L, 1L), results(both, day.plusDays(1)))
        assertEquals(listOf(1L), results(both.toggleSlot(2)))
        assertEquals(listOf(3L, 2L, 1L), results(both.toggleSlot(1).toggleSlot(2).withPeriod(null)))
    }

    @Test
    fun selectsOneDayOrAnInclusiveRangeInEachReceiptTimeZone() {
        assertEquals(listOf(2L), results(LogQuery(from = day)))
        assertEquals(listOf(3L, 2L), results(LogQuery(from = day, through = day.plusDays(1))))
        assertEquals(listOf(1L), results(LogQuery(from = day.minusDays(1))))
        assertEquals(listOf(3L, 2L, 1L), results(LogQuery()))
    }

    @Test
    fun combinesStatusMetadataNumbersAndHistoricalSlotWithoutGuessingMissingNumbers() {
        val query = LogQuery(LogFilter.FAILED, "nAgI", "555-010", "81 (555)", setOf(2), day)
        assertEquals(listOf(2L), results(query))
        assertEquals(emptyList<Long>(), results(query.copy(status = LogFilter.SUCCESS)))
        assertEquals(emptyList<Long>(), results(query.copy(slots = setOf(1))))
        assertEquals(listOf(2L), results(LogQuery(receiver = "0123")))
        assertEquals(listOf(1L), results(LogQuery(slots = setOf(1))))
        assertEquals(listOf(3L), results(LogQuery(slots = setOf(UNKNOWN_SLOT), keyword = "Shop")))
        assertEquals(listOf(3L, 1L), results(LogQuery(LogFilter.SUCCESS, "Personal")))
        assertEquals(listOf(2L), results(LogQuery(keyword = "timed out")))
        assertEquals(listOf(2L, 1L), results(LogQuery(sender = "+1 55", keyword = "1234")))
        assertEquals(emptyList<Long>(), results(LogQuery(keyword = "message body")))
    }
}
