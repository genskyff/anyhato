package dev.rin.simhato.forward

import dev.rin.simhato.R
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardingTest {
    private val cards =
        listOf(
            Subscription(11, 0, "Nagi Mobile", false),
            Subscription(34, 1, "澄湾通信", true),
            Subscription(29, 2, " ", true),
        )

    @Test
    fun subscriptionIdWinsOverConflictingSlotAndPreservesEsim() {
        assertEquals(Sim(2, "澄湾通信", true, 34), identifySim(cards, 34, 0))
        assertEquals(Sim(1, "Nagi Mobile", subscriptionId = 11), identifySim(cards, null, 0))
        assertEquals(Sim(3, UNKNOWN_CARRIER, true, 29), identifySim(cards, 29, null))
    }

    @Test
    fun missingSubscriptionDoesNotFabricateTheFirstCard() {
        assertEquals(Sim(2, "澄湾通信", true, 34), identifySim(listOf(cards[1]), null, null))
        assertEquals(Sim(null, UNKNOWN_CARRIER), identifySim(cards, null, null))
        assertEquals(Sim(null, UNKNOWN_CARRIER), identifySim(listOf(cards[1]), 77, null))
        assertEquals(Sim(2, UNKNOWN_CARRIER), identifySim(cards, 77, 1))
        assertEquals(Sim(4, UNKNOWN_CARRIER), identifySim(emptyList(), null, 3))
    }

    @Test
    fun senderMasksOnlyTheMiddleOfLongNumbersRegardlessOfServicePrefix() {
        fun sender(s: String) = ForwardMessage(s, cards[0].sim, null, 1L, 2L, "test").sender
        assertEquals("10010", sender("10010"))
        assertEquals("1234567", sender("1234567"))
        assertEquals("123••••5678", sender("12345678"))
        assertEquals("106••••5533", sender("106980095533"))
        assertEquals("138••••5678", sender("138 1234-5678"))
        assertEquals("+81 901••••4567", sender("+81 (90) 123-4567"))
        assertEquals("+1 555••••4567", sender("+15551234567"))
        assertEquals("+852 123••••5678", sender("+85212345678"))
        assertEquals("海雀快递", sender("海雀快递"))
        assertEquals("AB123••••5678", sender("AB12345678"))
        assertEquals("ID +1 555••••4567", sender("ID +1 555-123-4567"))
        assertEquals("123••••5678@example.org", sender("12345678@example.org"))
    }

    private val destination = Destination("测试渠道", "••••4821")
    private val sms = IncomingSms("+8613512345678", cards[1].sim, 100L, "only-in-memory", 80L)

    private class MemoryLog : DeliveryLog {
        var receipts = emptyList<Receipt>()
        val records = mutableListOf<Pair<Long, Failure?>>()

        override fun begin(receipts: List<Receipt>): List<Long> {
            this.receipts = receipts
            return receipts.indices.map { 42L + it }
        }

        override fun finish(id: Long, finishedAt: Long, failure: Failure?, startedAt: Long?) {
            records += id to failure
        }
    }

    private fun target(id: String = "a", send: suspend (ForwardMessage) -> Failure?) =
        Target(Route(id, destination), ForwardChannel { send(it) })

    @Test
    fun pendingComesBeforeSendingAndOnlyOutboundNumbersAreMasked() = runBlocking {
        for (full in listOf(false, true)) {
            val log = MemoryLog()
            val channel = target { message ->
                assertEquals(if (full) sms.sender else "+86 135••••5678", message.sender)
                assertEquals("only-in-memory", message.body)
                assertFalse(message.toString().contains(message.body))
                assertEquals(100L, message.receivedAt)
                assertEquals(80L, message.smsAt)
                assertTrue(message.forwardedAt > message.receivedAt)
                null
            }
            val job = Delivery(log, sms, listOf(channel), full)
            assertEquals(sms.sender, log.receipts.single().sender)
            assertFalse(log.receipts.toString().contains(sms.body))
            assertEquals(0, log.records.size)
            job.send(1000)
            assertEquals(1, log.records.size)
            assertNull(log.records.single().second)
        }
    }

    @Test
    fun recordingAndForwardingTheReceivingNumberAreIndependent() = runBlocking {
        val number = "+81 90-1234-5678"
        for (record in listOf(false, true)) {
            for ((display, expected) in
                listOf(
                    ReceiverDisplay.HIDDEN to null,
                    ReceiverDisplay.MASKED to "+81 901••••5678",
                    ReceiverDisplay.FULL to number,
                )) {
                val log = MemoryLog()
                var sent: ForwardMessage? = null
                val channel = target {
                    sent = it
                    null
                }
                Delivery(
                        log,
                        sms,
                        listOf(channel),
                        receiver = number,
                        recordReceiver = record,
                        receiverDisplay = display,
                        senderSlot = 1,
                    )
                    .send(1000)
                assertEquals(if (record) number else null, log.receipts.single().receiver)
                assertEquals(1, log.receipts.single().senderSlot)
                assertEquals(1, checkNotNull(sent).senderSlot)
                assertEquals(expected, checkNotNull(sent).receiver)
                assertEquals("+86 135••••5678", checkNotNull(sent).sender)
            }
        }
        assertNull(ReceiverDisplay.FULL.format(null))
        assertNull(ReceiverDisplay.MASKED.format(""))
        assertEquals("10010", ReceiverDisplay.MASKED.format("10010"))
        assertEquals("138••••5678", ReceiverDisplay.MASKED.format("13812345678"))
    }

    @Test
    fun timeoutAndNetworkExceptionsPersistOnlySafeFailures() = runBlocking {
        val log = MemoryLog()
        Delivery(log, sms, listOf(target { awaitCancellation() })).send(30)
        Delivery(log, sms, listOf(target { error("past deadline") })).send(0)
        Delivery(log, sms, listOf(target { throw IOException("private URL") })).send(1000)
        assertEquals(List(3) { 42L to Failure.Timeout }, log.records)
    }

    @Test
    fun targetsRunInParallelAndCannotCancelOneAnother() = runBlocking {
        val log = MemoryLog()
        val released = kotlinx.coroutines.CompletableDeferred<Unit>()
        val job =
            Delivery(
                log,
                sms,
                listOf(
                    target("a") {
                        released.await()
                        null
                    },
                    target("b") {
                        released.complete(Unit)
                        Failure("test", R.string.send_error, R.string.send_error_hint)
                    },
                    target("c") { error("do not store this") },
                    target("d") { awaitCancellation() },
                ),
            )
        assertEquals(listOf("a", "b", "c", "d"), log.receipts.map { it.channelId })
        job.send(300)
        assertEquals(4, log.records.size)
        assertEquals(
            mapOf(
                42L to null,
                43L to Failure("test", R.string.send_error, R.string.send_error_hint),
                44L to Failure.Unavailable,
                45L to Failure.Timeout,
            ),
            log.records.toMap(),
        )
    }
}
