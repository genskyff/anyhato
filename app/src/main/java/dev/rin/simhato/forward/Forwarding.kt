package dev.rin.simhato.forward

import dev.rin.simhato.R
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal data class Destination(val name: String, val maskedTarget: String)

internal data class Route(
    val id: String,
    val destination: Destination,
    val enabled: Boolean = true,
)

internal class IncomingSms(
    val sender: String,
    val sim: Sim,
    val receivedAt: Long,
    val body: String,
    val smsAt: Long? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
)

internal data class Failure(
    val code: String,
    @androidx.annotation.StringRes val title: Int,
    @androidx.annotation.StringRes val explanation: Int,
    val checkConfig: Boolean = false,
) {
    companion object {
        val Unavailable =
            Failure("unavailable", R.string.send_error, R.string.send_error_hint, true)
        val Timeout = Failure("timeout", R.string.timeout, R.string.timeout_hint)
    }
}

internal data class Receipt(
    val sender: String,
    val sim: Sim,
    val receivedAt: Long,
    val destination: Destination,
    val channelId: String? = null,
    val smsAt: Long? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val receiver: String? = null,
    val senderSlot: Int? = null,
)

internal data class LogEntry(
    val id: Long,
    val receipt: Receipt,
    val finishedAt: Long,
    val failure: Failure?,
    val startedAt: Long? = null,
)

internal fun interface ForwardChannel {
    suspend fun send(message: ForwardMessage): Failure?
}

internal interface DeliveryLog {
    fun begin(receipts: List<Receipt>): List<Long>?

    fun finish(id: Long, finishedAt: Long, failure: Failure?, startedAt: Long? = null)
}

@Serializable
internal enum class ReceiverDisplay {
    HIDDEN,
    @SerialName("LAST_FOUR") MASKED,
    FULL;

    fun format(number: String?): String? {
        if (this == HIDDEN || number == null || number.none(Char::isDigit)) return null
        return if (this == FULL) number else number.maskedNumber()
    }
}

private val numberInName = Regex("""\+?\d(?:[\d() .-]*\d)?""")

internal fun String.maskedNumber(): String {
    val digits = filter(Char::isDigit)
    if (digits.length <= 7) return this
    if (any(Char::isLetter)) return numberInName.replace(this) { it.value.maskedNumber() }
    // 仅显式带 + 的号码分离国家码，未列出的国家码按三位处理。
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

// 避免自动生成的 toString 暴露短信正文。
internal class ForwardMessage(
    sender: String,
    val sim: Sim,
    val smsAt: Long?,
    val receivedAt: Long,
    val forwardedAt: Long,
    val body: String,
    val zone: ZoneId = ZoneId.systemDefault(),
    showFullSender: Boolean = false,
    val receiver: String? = null,
    val senderSlot: Int? = null,
) {
    val sender = if (showFullSender) sender else sender.maskedNumber()
}

internal const val SEND_TIMEOUT_MS = 30_000L
