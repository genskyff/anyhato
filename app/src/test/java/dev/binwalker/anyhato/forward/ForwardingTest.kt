package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.source.sms.R as SmsR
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

    private fun label(id: Int) =
        when (id) {
            SmsR.string.log_from -> "发"
            SmsR.string.log_to -> "收"
            SmsR.string.carrier_esim -> "%1\$s（eSIM）"
            SmsR.string.unknown_sender -> "未知发件人"
            SmsR.string.unknown_sim -> "未知 SIM"
            SmsR.string.sms_time -> "短信中心时间"
            SmsR.string.received_time -> "接收时间"
            SmsR.string.forward_time -> "开始转发"
            else -> error("unexpected label")
        }

    private val event = SmsProfile().prepare(sms, ::label)

    private fun target(id: String = "a", send: suspend (List<MessagePart>) -> Failure?) =
        Target(Route(id, destination, 0, "test"), ForwardChannel { send(it) })

    @Test
    fun pendingComesBeforeSendingAndOnlyOutboundNumbersAreMasked() = runBlocking {
        for (display in NumberDisplay.entries) {
            val log = MemoryLog()
            val channel = target { message ->
                val text = message.joinToString("") { it.value }
                when (display) {
                    NumberDisplay.HIDDEN -> {
                        assertTrue(text.startsWith("收  SIM 2"))
                        assertFalse(text.contains("5678"))
                    }
                    NumberDisplay.MASKED -> assertTrue(text.contains("+86 135••••5678"))
                    NumberDisplay.FULL -> assertTrue(text.contains(sms.sender))
                }
                assertTrue(text.endsWith(sms.body))
                assertFalse(message.toString().contains(sms.body))
                null
            }
            val job =
                Delivery(
                    log,
                    SmsProfile(senderDisplay = display).prepare(sms, ::label),
                    listOf(channel),
                )
            assertEquals(sms.sender, log.receipts.single().sms.sender)
            assertFalse(log.receipts.toString().contains(sms.body))
            assertEquals(100L, log.receipts.single().receivedAt)
            assertEquals(80L, log.receipts.single().sms.smsAt)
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
                    NumberDisplay.HIDDEN to null,
                    NumberDisplay.MASKED to "+81 901••••5678",
                    NumberDisplay.FULL to number,
                )) {
                val log = MemoryLog()
                var sent = ""
                val channel = target {
                    sent = it.joinToString("") { part -> part.value }
                    null
                }
                val prepared =
                    SmsProfile(recordReceiver = record, receiverDisplay = display)
                        .prepare(sms, ::label, number, cards[0].sim)
                Delivery(log, prepared, listOf(channel)).send(1000)
                val details = log.receipts.single().sms
                assertEquals(if (record) number else null, details.receiver)
                assertEquals(1, details.senderSlot)
                assertEquals(Sim(2, "澄湾通信", true), details.sim)
                assertTrue(
                    sent.startsWith(
                        "发  SIM 1 · Nagi Mobile · +86 135••••5678\n收  SIM 2 · 澄湾通信（eSIM）" +
                            (expected?.let { " · $it" } ?: "") +
                            "\n",
                    ),
                )
                if (display != NumberDisplay.FULL) assertFalse(sent.contains(number))
            }
        }
        assertNull(NumberDisplay.FULL.formatReceiver(null))
        assertNull(NumberDisplay.MASKED.formatReceiver(""))
        assertEquals("10010", NumberDisplay.MASKED.formatReceiver("10010"))
        assertEquals("138••••5678", NumberDisplay.MASKED.formatReceiver("13812345678"))
    }

    @Test
    fun timeoutAndNetworkExceptionsPersistOnlySafeFailures() = runBlocking {
        val log = MemoryLog()
        Delivery(log, event, listOf(target { awaitCancellation() })).send(30)
        Delivery(log, event, listOf(target { error("past deadline") })).send(0)
        Delivery(log, event, listOf(target { throw IOException("private URL") })).send(1000)
        assertEquals(List(3) { 42L to Failure.Timeout }, log.records)
    }

    @Test
    fun targetsRunInParallelAndCannotCancelOneAnother() = runBlocking {
        val log = MemoryLog()
        val released = kotlinx.coroutines.CompletableDeferred<Unit>()
        val job =
            Delivery(
                log,
                event,
                listOf(
                    target("a") {
                        released.await()
                        null
                    },
                    target("b") {
                        released.complete(Unit)
                        Failure("test", CoreR.string.send_error, CoreR.string.send_error_hint)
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
                43L to Failure("test", CoreR.string.send_error, CoreR.string.send_error_hint),
                44L to Failure.Unavailable,
                45L to Failure.Timeout,
            ),
            log.records.toMap(),
        )
    }
}
