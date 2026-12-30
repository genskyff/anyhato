package dev.binwalker.anyhato.forward

import android.Manifest
import android.content.Context
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.viewmodel.SmsUi
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

object SmsSource : Source {
    override val id = "sms"
    override val title = R.string.sms_source
    override val icon = R.drawable.ic_sms
    override val defaultProfile = SmsProfile()
    override val guide =
        SetupGuide(
            R.string.guide_service,
            R.string.guide_service_hint,
            R.string.guide_service_path,
            R.string.guide_protection,
        )
    override val permissions =
        listOf(
            PermissionUse(Manifest.permission.RECEIVE_SMS, R.string.sms, R.string.sms_hint),
            PermissionUse(
                Manifest.permission.READ_PHONE_STATE,
                R.string.phone,
                R.string.phone_hint,
                PermissionKind.OPTIONAL,
            ),
            PermissionUse(
                Manifest.permission.READ_PHONE_NUMBERS,
                R.string.read_numbers,
                R.string.read_numbers_hint,
                PermissionKind.OPTIONAL,
            ),
            PermissionUse(
                Manifest.permission.READ_SMS,
                R.string.search_inbox,
                R.string.search_inbox_hint,
                PermissionKind.OPTIONAL,
            ),
        )

    override fun backgroundSummary(context: Context, state: SourceState): ForwardingSummary {
        val phoneAccess = context.canReadCards()
        val needsCards =
            state.granted &&
                phoneAccess &&
                state.rules.any { it.enabled && (it as Rule).restrictsCards }
        val cards = if (needsCards) context.subscriptions().map { it.sim } else emptyList()
        return state.smsSummary(phoneAccess, cards)
    }

    override fun ui(context: Context, state: SourceState) = SmsUi.load(context, state)

    override val sendAllWithoutRules = true
    override val variables: List<TemplateVariable> = SmsVariable.entries
    override val examples = listOf(R.string.sample_sms, R.string.sample_local_sms)

    override fun defaultTemplate(format: TemplateFormat, text: (Int) -> String) =
        defaultSmsTemplate(format, text)

    override fun register(builder: SerializersModuleBuilder) {
        builder.polymorphic(SourceProfile::class) { subclass(SmsProfile::class) }
        builder.polymorphic(LogDetails::class) { subclass(SmsDetails::class) }
        builder.polymorphic(SourceRule::class) { subclass(Rule::class) }
    }
}

internal fun SourceState.smsSummary(phoneAccess: Boolean, cards: List<Sim>) = summary { rule ->
    rule as Rule
    if (phoneAccess) !rule.waiting(cards) else rule.subscriptions.isEmpty()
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
) : LogDetails {
    override val sourceId
        get() = SmsSource.id
}

val Receipt.sms
    get() = details as SmsDetails

@Serializable
@SerialName("sms")
data class SmsProfile(
    val senderDisplay: NumberDisplay = NumberDisplay.MASKED,
    val receiverDisplay: NumberDisplay = NumberDisplay.MASKED,
    val recordReceiver: Boolean = false,
    val askedSms: Boolean = false,
    val askedPhone: Boolean = false,
) : SourceProfile {
    override val sourceId
        get() = SmsSource.id

    override fun preview(
        example: Int,
        pattern: String,
        format: TemplateFormat,
        text: (Int) -> String,
    ): List<MessagePart> {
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
            .render(now + 1000, pattern, format)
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
        // Logging and forwarding the SIM number are separate user choices
        val details =
            SmsDetails(
                sms.sender,
                sim,
                sms.smsAt,
                receiver.takeIf { recordReceiver },
                senderSim?.number,
            )
        val number = receiverDisplay.formatReceiver(receiver)
        return PreparedEvent(details, sms.receivedAt, sms.zone) { now, pattern, format ->
            formatSms(
                ForwardMessage(
                    sms.sender,
                    sim,
                    sms.smsAt,
                    sms.receivedAt,
                    now,
                    sms.body,
                    sms.zone,
                    senderDisplay,
                    number,
                    senderSim,
                ),
                text,
                format,
                pattern,
            )
        }
    }
}
