package dev.binwalker.anyhato.forward

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Telephony.Sms.Intents
import android.telephony.SubscriptionManager
import kotlinx.coroutines.launch

private fun Intent.index(vararg names: String) = names.firstNotNullOfOrNull { name ->
    getIntExtra(name, -1).takeIf { it >= 0 }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intents.SMS_RECEIVED_ACTION || !SmsSource.granted(context)) return
        val app = context.applicationContext
        val host = (app as EventHost.Owner).eventHost
        val deadline = SystemClock.elapsedRealtime() + SEND_TIMEOUT_MS
        val now = System.currentTimeMillis()
        val pending = goAsync()
        host.scope.launch {
            try {
                host.submit(SmsSource.id, deadline) { intent.incomingSms(app.subscriptions(), now) }
            } finally {
                pending.finish()
            }
        }
    }
}

fun Intent.incomingSms(cards: List<Subscription>, now: Long): IncomingSms? {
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
        cards = cards,
    )
}
