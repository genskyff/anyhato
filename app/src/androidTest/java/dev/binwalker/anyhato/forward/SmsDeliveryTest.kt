package dev.binwalker.anyhato.forward

import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.testRoute
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsDeliveryTest {
    @Test
    fun senderSlotRequiresAUniqueFullMatch() {
        val cards =
            listOf(
                Subscription(22, 0, "A", false, "cn"),
                Subscription(24, 1, "B", true, "cn"),
            )
        fun match(sender: String, other: String? = "13912345678") =
            localSenderCard(sender, cards) { if (it == 22) "+86 138-1234-5678" else other }
        assertEquals(cards[0].sim, match("13812345678"))
        assertEquals(cards[1].sim, match("+8613912345678"))
        assertEquals(cards[1].sim, match("8613912345678"))
        assertEquals(cards[0].sim, match("0086 138 1234 5678"))
        assertEquals(
            cards[0].sim,
            localSenderCard("13812345678", cards) { if (it == 22) "8613812345678" else null },
        )
        assertNull(match("13899995678"))
        assertNull(match("8613812345678", "13812345678"))
        assertNull(match("13912345678", "139****5678"))
        assertNull(match("5678"))
        assertNull(match("13812345678", "13812345678"))
        assertNull(match("13912345678", null))
        assertNull(match("Store13812345678"))
    }

    @Test
    fun incomingWithoutPhoneAccessUsesOnlyTheReportedSlot() {
        val intent =
            Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
                .putExtra("format", "3gpp")
                .putExtra("pdus", arrayOf(segment("测试")))
                .putExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, 24)
        val routes =
            listOf("all", "slot", "bound").map { testRoute(it, Destination(it, "••••1234")) }
        val slot = Rule("s", "slot", setOf("slot"), slots = setOf(2))
        val bound = Rule("b", "bound", setOf("bound"), subscriptions = mapOf(24 to "B"))
        val all = Rule("a", "all", setOf("all"))
        val restricted = listOf(slot, bound)
        val mixed = restricted + all
        val unknown = checkNotNull(intent.incomingSms(emptyList(), 100L))
        assertEquals(emptySet<String>(), matchingTargets(unknown, routes, restricted))
        assertEquals(setOf("all"), matchingTargets(unknown, routes, mixed))

        intent.putExtra(SubscriptionManager.EXTRA_SLOT_INDEX, 1)
        val second = checkNotNull(intent.incomingSms(emptyList(), 100L))
        assertEquals(setOf("slot"), matchingTargets(second, routes, restricted))
        assertEquals(setOf("slot", "all"), matchingTargets(second, routes, mixed))
        val known = checkNotNull(intent.incomingSms(listOf(Subscription(24, 1, "B", false)), 100L))
        assertEquals(setOf("slot", "bound", "all"), matchingTargets(known, routes, mixed))
    }

    @Test
    fun multipartBroadcastProducesOneMessageAndOneSimSnapshot() = runBlocking {
        val cards = listOf(Subscription(22, 0, "主卡", false), Subscription(24, 1, "测试卡", true))
        val intent = Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
        intent.putExtra("format", "3gpp")
        intent.putExtra("pdus", arrayOf(segment("第一段"), segment("第二段")))
        intent.putExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, 24)
        val posted = mutableListOf<String>()
        val saved = mutableListOf<Receipt>()
        val channel =
            object : ForwardChannel {

                override suspend fun send(message: List<MessagePart>): Failure? {
                    posted.add(message.joinToString("") { it.value })
                    return null
                }
            }
        val log =
            object : DeliveryLog {
                override fun begin(receipts: List<Receipt>): List<Long> {
                    saved.addAll(receipts)
                    return listOf(1L)
                }

                override fun finish(
                    id: Long,
                    finishedAt: Long,
                    failure: Failure?,
                    startedAt: Long?,
                ) {
                    assertNull(failure)
                }
            }
        val sms = checkNotNull(intent.incomingSms(cards, 100L))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prepared =
            SmsProfile(recordReceiver = true).prepare(sms, context::getString, "+15551230143")
        Delivery(
                log,
                prepared,
                listOf(Target(testRoute("one", Destination("测试渠道", "会话 ••••1133")), channel)),
            )
            .send(1000)
        val receipt = saved.single()
        assertEquals("+15551234567", receipt.sms.sender)
        assertEquals(Sim(2, "测试卡", true), receipt.sms.sim)
        assertEquals("+15551230143", receipt.sms.receiver)
        assertTrue(posted.single().contains("SIM 2 · 测试卡"))
        assertTrue(posted.single().endsWith("第一段第二段"))
        assertTrue(posted.single().contains("+1 555••••4567"))
        assertTrue(posted.single().contains("+1 555••••0143"))
        assertFalse(posted.single().contains("+15551230143"))
        assertEquals(100L, receipt.receivedAt)
        assertEquals(
            java.time.Instant.parse("2026-12-27T14:32:06Z").toEpochMilli(),
            receipt.sms.smsAt,
        )
    }

    // 测试头使用虚构的发件人号码和 UCS-2 编码
    private fun segment(text: String): ByteArray {
        val body = text.toByteArray(Charsets.UTF_16BE)
        val header =
            "00000b915155214365f7000862217241236000"
                .chunked(2)
                .map { it.toInt(16).toByte() }
                .toByteArray()
        return header + body.size.toByte() + body
    }
}
