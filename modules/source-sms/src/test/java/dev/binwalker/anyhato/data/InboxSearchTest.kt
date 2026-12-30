package dev.binwalker.anyhato.data

import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails
import dev.binwalker.anyhato.forward.sms
import org.junit.Assert.assertEquals
import org.junit.Test

class InboxSearchTest {
    private val first =
        Receipt(
            SmsDetails("+1 555-0111", Sim(1, "Test"), smsAt = 44_000L),
            51_000L,
            Destination("A", "••••4821"),
            "a",
        )
    private val a = LogEntry(1, first, 52_000L, null)
    private val b =
        LogEntry(
            2,
            first.copy(destination = Destination("B", "••••7777"), channelId = "b"),
            55_000L,
            Failure.Timeout,
        )
    private val later =
        a.copy(
            id = 3,
            receipt = first.copy(receivedAt = 55_000L, details = first.sms.copy(smsAt = 48_000L)),
        )
    private val index = InboxIndex(listOf(a, b, later))

    @Test
    fun matchesAllDestinationsBySenderAndSmsTimeEvenIfTheBroadcastWasDelayed() {
        assertEquals(listOf(1L, 2L), index.find("15550111", 44_000L, 1_000L))
        assertEquals(listOf(3L), index.find("+1 (555) 0111", 48_000L, 54_000L))
        assertEquals(emptyList<Long>(), index.find("15550111", 49_000L, 54_000L))
        assertEquals(emptyList<Long>(), index.find("15550112", 44_000L, 51_000L))
    }

    @Test
    fun skipsAmbiguousOrUnrelatedTextsAndCanUseNearbyArrivalWhenTheTimestampIsMissing() {
        val single = InboxIndex(listOf(a, b))
        assertEquals(listOf(1L, 2L), single.find(first.sms.sender, 0, 50_000L))
        assertEquals(emptyList<Long>(), single.find(first.sms.sender, 0, 5_000L))
        assertEquals(emptyList<Long>(), index.find(first.sms.sender, 0, 52_000L))
        val otherSim =
            later.copy(receipt = first.copy(details = first.sms.copy(sim = Sim(2, "Test"))))
        assertEquals(
            emptyList<Long>(),
            InboxIndex(listOf(a, otherSim)).find(first.sms.sender, 44_000L, 51_000L),
        )
        val old = a.copy(receipt = first.copy(details = first.sms.copy(smsAt = null)))
        assertEquals(listOf(1L), InboxIndex(listOf(old)).find(first.sms.sender, 40_000L, 50_000L))
    }
}
