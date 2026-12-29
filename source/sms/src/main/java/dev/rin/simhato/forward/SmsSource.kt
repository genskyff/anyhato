package dev.rin.simhato.forward

import android.content.Context
import dev.rin.simhato.source.sms.R
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

object SmsSource : Source {
    override val id = "sms"
    override val title = R.string.sms_source
    override val sendAllWithoutRules = true
    override val variables: List<TemplateVariable> = SmsVariable.entries
    override val examples = listOf(R.string.sample_sms, R.string.sample_local_sms)

    override fun defaultTemplate(text: (Int) -> String) = defaultSmsTemplate(text)

    override fun register(builder: SerializersModuleBuilder) {
        builder.polymorphic(LogDetails::class) { subclass(SmsDetails::class) }
        builder.polymorphic(SourceRule::class) {
            subclass(Rule::class)
            // 首版规则没有类型标识，只接受明确缺省的旧记录。
            defaultDeserializer { if (it == null) Rule.serializer() else null }
        }
    }
}

class IncomingSms(
    val sender: String,
    val sim: Sim,
    val receivedAt: Long,
    val body: String,
    val smsAt: Long? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val cards: List<Subscription> = emptyList(),
) : SourceEvent {
    override val source
        get() = SmsSource
}

@Serializable
@SerialName("sms")
data class SmsDetails(
    val sender: String,
    val sim: Sim,
    val smsAt: Long? = null,
    val receiver: String? = null,
    val senderSlot: Int? = null,
) : LogDetails

val Receipt.sms
    get() = details as SmsDetails

class SmsProfile(
    private val showFullSender: Boolean = false,
    private val receiverDisplay: ReceiverDisplay = ReceiverDisplay.HIDDEN,
    private val recordReceiver: Boolean = false,
) : SourceProfile {
    override fun preview(example: Int, pattern: String, text: (Int) -> String): List<MessagePart> {
        val local = example == R.string.sample_local_sms
        val now = java.time.Instant.parse("2026-12-27T06:32:06Z").toEpochMilli()
        val sample =
            IncomingSms(
                if (local) "+1 202-555-0123" else "10010",
                if (local) Sim(2, "Nagi Mobile", embedded = true) else Sim(1, "Sora"),
                now,
                text(if (local) R.string.sample_local_body else R.string.sample_body),
                now - 3000,
                java.time.ZoneOffset.ofHours(8),
            )
        return prepare(sample, text, "+1 202-555-0198", if (local) Sim(1, "Sora") else null)
            .render(now + 1000, pattern)
    }

    override fun prepare(context: Context, event: SourceEvent): PreparedEvent {
        val sms = event as IncomingSms
        val receiver = sms.sim.subscriptionId?.let(context::phoneNumber)
        val sender =
            localSenderCard(sms.sender, sms.cards) { id ->
                if (id == sms.sim.subscriptionId) receiver else context.phoneNumber(id)
            }
        return prepare(sms, context::getString, receiver, sender)
    }

    fun prepare(
        sms: IncomingSms,
        text: (Int) -> String,
        receiver: String? = null,
        senderCard: Sim? = null,
    ): PreparedEvent {
        val sim = sms.sim.copy(subscriptionId = null)
        val senderSim = senderCard?.copy(subscriptionId = null)
        // 转发与日志对本机号码的授权相互独立。
        val details =
            SmsDetails(
                sms.sender,
                sim,
                sms.smsAt,
                receiver.takeIf { recordReceiver },
                senderSim?.number,
            )
        val number = receiverDisplay.format(receiver)
        return PreparedEvent(details, sms.receivedAt, sms.zone) { now, pattern ->
            formatSms(
                ForwardMessage(
                    sms.sender,
                    sim,
                    sms.smsAt,
                    sms.receivedAt,
                    now,
                    sms.body,
                    sms.zone,
                    showFullSender,
                    number,
                    senderSim,
                ),
                text,
                pattern,
            )
        }
    }
}
