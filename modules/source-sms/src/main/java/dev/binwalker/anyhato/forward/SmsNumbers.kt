package dev.binwalker.anyhato.forward

import java.time.ZoneId
import kotlinx.serialization.Serializable

@Serializable
enum class NumberDisplay {
    HIDDEN,
    MASKED,
    FULL;

    fun format(address: String): String? =
        when (this) {
            HIDDEN -> null
            MASKED -> address.maskedNumber()
            FULL -> address
        }

    fun formatReceiver(number: String?): String? =
        number?.takeIf { it.any(Char::isDigit) }?.let(::format)
}

private val numberInName = Regex("""\+?\d(?:[\d() .-]*\d)?""")

fun String.maskedNumber(): String {
    val digits = filter(Char::isDigit)
    if (digits.length <= 7) return this
    if (any(Char::isLetter)) return numberInName.replace(this) { it.value.maskedNumber() }
    val prefix =
        when {
            !trimStart().startsWith('+') -> 0
            digits.first() == '1' || digits.first() == '7' -> 1
            else ->
                when (digits.take(2).toInt()) {
                    20,
                    27,
                    in 30..34,
                    36,
                    in 39..41,
                    in 43..49,
                    in 51..58,
                    in 60..66,
                    81,
                    82,
                    84,
                    86,
                    in 90..95,
                    98 -> 2
                    else -> 3
                }
        }
    if (digits.length - prefix <= 7) return this
    val country = if (prefix == 0) "" else "+" + digits.take(prefix) + " "
    return country + digits.substring(prefix, prefix + 3) + "••••" + digits.takeLast(4)
}

// A data class would expose the message body through its generated toString()
class ForwardMessage(
    sender: String,
    val sim: Sim,
    val smsAt: Long?,
    val receivedAt: Long,
    val forwardedAt: Long,
    val body: String,
    val zone: ZoneId = ZoneId.systemDefault(),
    senderDisplay: NumberDisplay = NumberDisplay.MASKED,
    val receiver: String? = null,
    val senderSim: Sim? = null,
) {
    val sender = senderDisplay.format(sender)
}
