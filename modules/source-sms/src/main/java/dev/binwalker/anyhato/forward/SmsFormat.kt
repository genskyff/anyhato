package dev.binwalker.anyhato.forward

import androidx.annotation.StringRes
import dev.binwalker.anyhato.source.sms.R
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class SmsVariable(@StringRes override val title: Int) : TemplateVariable {
    FROM(R.string.sender),
    TO(R.string.sim),
    BODY(R.string.message_body),
    SENDER_NUMBER(R.string.sender_number),
    SENDER_SIM(R.string.sender_slot),
    SENDER_CARRIER(R.string.sender_carrier),
    RECEIVER_NUMBER(R.string.receiving_number),
    RECEIVER_SIM(R.string.receiver_slot),
    RECEIVER_CARRIER(R.string.receiver_carrier),
    SMS_TIME(R.string.sms_time),
    RECEIVED_TIME(R.string.received_time),
    FORWARDED_TIME(R.string.forward_time);

    override val token = "{{" + name.lowercase(Locale.ROOT) + "}}"
}

private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'xxx", Locale.ROOT)
private val variables = SmsVariable.entries.associateBy { it.token }

internal fun defaultSmsTemplate(format: TemplateFormat, text: (Int) -> String): String =
    buildString {
        fun line(label: Int, variable: SmsVariable) {
            append(format.bold(text(label))).append("  ").appendLine(variable.token)
        }
        line(R.string.log_from, SmsVariable.FROM)
        line(R.string.log_to, SmsVariable.TO)
        appendLine()
        line(R.string.sms_time, SmsVariable.SMS_TIME)
        line(R.string.received_time, SmsVariable.RECEIVED_TIME)
        line(R.string.forward_time, SmsVariable.FORWARDED_TIME)
        appendLine()
        append(format.spoiler(SmsVariable.BODY.token))
    }

private class SmsValues(private val sms: ForwardMessage, private val text: (Int) -> String) {
    private fun time(ms: Long) = stamp.format(Instant.ofEpochMilli(ms).atZone(sms.zone))

    private fun party(sim: Sim?, number: String?, unknown: Int): String? {
        if (sim == null && number == null) return null
        val carrier =
            when {
                sim == null -> null
                !sim.embedded -> sim.carrier.ifBlank { null }
                sim.carrier.isBlank() -> "eSIM"
                else -> text(R.string.carrier_esim).format(Locale.ROOT, sim.carrier)
            }
        return listOfNotNull(sim?.label, carrier, number?.ifBlank { null })
            .joinToString(" · ")
            .ifEmpty { text(unknown) }
    }

    fun get(variable: SmsVariable): String? =
        when (variable) {
            SmsVariable.FROM -> party(sms.senderSim, sms.sender, R.string.unknown_sender)
            SmsVariable.TO -> party(sms.sim, sms.receiver, R.string.unknown_sim)
            SmsVariable.SENDER_NUMBER -> sms.sender?.ifBlank { null }
            SmsVariable.SENDER_SIM -> sms.senderSim?.label
            SmsVariable.SENDER_CARRIER -> sms.senderSim?.carrier?.ifBlank { null }
            SmsVariable.RECEIVER_NUMBER -> sms.receiver
            SmsVariable.RECEIVER_SIM -> sms.sim.label
            SmsVariable.RECEIVER_CARRIER -> sms.sim.carrier.ifBlank { null }
            SmsVariable.SMS_TIME -> sms.smsAt?.let(::time)
            SmsVariable.RECEIVED_TIME -> time(sms.receivedAt)
            SmsVariable.FORWARDED_TIME -> time(sms.forwardedAt)
            SmsVariable.BODY -> sms.body
        }
}

fun formatSms(
    message: ForwardMessage,
    text: (Int) -> String,
    format: TemplateFormat,
    pattern: String? = null,
): List<MessagePart> {
    val values = SmsValues(message, text)
    return format.renderTemplate(pattern ?: defaultSmsTemplate(format, text)) { token ->
        values.get(variables.getValue(token))
    }
}
