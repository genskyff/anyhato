package dev.rin.simhato.forward

import java.io.IOException
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class Target(val route: Route, val channel: ForwardChannel)

internal class Delivery(
    private val log: DeliveryLog,
    private val sms: IncomingSms,
    private val targets: List<Target>,
    private val showFullSender: Boolean = false,
    receiver: String? = null,
    recordReceiver: Boolean = false,
    receiverDisplay: ReceiverDisplay = ReceiverDisplay.HIDDEN,
    private val senderSlot: Int? = null,
) {
    // 转发和日志的号码显示设置相互独立。
    private val forwardedReceiver = receiverDisplay.format(receiver)
    private val card = sms.sim.copy(subscriptionId = null)
    private val receipts = targets.map {
        Receipt(
            sms.sender,
            card,
            sms.receivedAt,
            it.route.destination,
            it.route.id,
            sms.smsAt,
            sms.zone,
            receiver.takeIf { recordReceiver },
            senderSlot,
        )
    }
    private val ids = log.begin(receipts)

    suspend fun send(remainingMs: Long) = coroutineScope {
        val start = TimeSource.Monotonic.markNow()
        targets.forEachIndexed { i, target ->
            launch {
                val remaining = remainingMs - start.elapsedNow().inWholeMilliseconds
                sendTo(target.channel, i, remaining)
            }
        }
    }

    private suspend fun sendTo(channel: ForwardChannel, index: Int, remainingMs: Long) {
        var failure: Failure? = Failure.Timeout
        var startedAt: Long? = null
        try {
            withTimeoutOrNull(remainingMs) {
                val now = System.currentTimeMillis()
                startedAt = now
                failure =
                    channel.send(
                        ForwardMessage(
                            sms.sender,
                            card,
                            sms.smsAt,
                            sms.receivedAt,
                            now,
                            sms.body,
                            sms.zone,
                            showFullSender,
                            forwardedReceiver,
                            senderSlot,
                        ),
                    )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            failure = Failure.Timeout
        } catch (_: Exception) {
            // 隔离渠道故障，异常原文可能包含凭据。
            failure = Failure.Unavailable
        } finally {
            val finishedAt = System.currentTimeMillis()
            val id = ids?.get(index) ?: log.begin(listOf(receipts[index]))?.single()
            if (id != null) log.finish(id, finishedAt, failure, startedAt)
        }
    }
}
