package dev.rin.simhato.forward

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Telephony.Sms.Intents
import android.telephony.SubscriptionManager
import dev.rin.simhato.SimHato
import kotlinx.coroutines.launch

private fun Intent.index(vararg names: String) = names.firstNotNullOfOrNull { name ->
    getIntExtra(name, -1).takeIf { it >= 0 }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intents.SMS_RECEIVED_ACTION || !context.access().sms) return
        val app = context.applicationContext as SimHato
        val deadline = SystemClock.elapsedRealtime() + SEND_TIMEOUT_MS
        val now = System.currentTimeMillis()
        val pending = goAsync()
        app.scope.launch {
            try {
                val settings = app.store.settings()
                if (!settings.agreed || !settings.enabled) return@launch
                val cards = app.subscriptions()
                val sms = intent.incomingSms(cards, now) ?: return@launch
                val targets =
                    settings.targetsFor(sms).map {
                        Target(it.route, it.config.open(app::getString))
                    }
                if (targets.isEmpty()) return@launch
                val receiver = sms.sim.subscriptionId?.let(app::phoneNumber)
                val senderCard =
                    localSenderCard(sms.sender, cards) { id ->
                        if (id == sms.sim.subscriptionId) receiver else app.phoneNumber(id)
                    }
                app.queue.enqueue(
                    Delivery(
                        app.store.history,
                        sms,
                        targets,
                        showFullSender = settings.showFullSender,
                        receiver = receiver,
                        senderSlot = senderCard?.number,
                        recordReceiver = settings.recordReceiver,
                        receiverDisplay = settings.receiverDisplay,
                    ),
                    deadline,
                )
            } finally {
                pending.finish()
            }
        }
    }
}

internal fun Intent.incomingSms(cards: List<Subscription>, now: Long): IncomingSms? {
    val parts = Intents.getMessagesFromIntent(this) ?: return null
    val first = parts.firstOrNull() ?: return null
    val sim =
        identifySim(
            cards,
            index(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, "subscription"),
            index(SubscriptionManager.EXTRA_SLOT_INDEX, "slot", "phone"),
        )
    return IncomingSms(
        first.originatingAddress.orEmpty(),
        sim,
        now,
        parts.joinToString("") { it.messageBody.orEmpty() },
        first.timestampMillis.takeIf { it > 0L },
    )
}
