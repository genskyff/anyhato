package dev.rin.simhato.channel.telegram

import dev.rin.simhato.R
import dev.rin.simhato.forward.ForwardMessage
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object TelegramFormatter {
    private const val LIMIT = 4096
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'xxx", Locale.ROOT)
    private const val reserved = "_*[]()~`>#+-=|{}.!\\"

    private fun StringBuilder.literal(value: String, start: Int = 0, end: Int = value.length) {
        for (i in start until end) {
            if (value[i] in reserved) append('\\')
            append(value[i])
        }
    }

    fun parts(message: ForwardMessage, text: (Int) -> String): Sequence<String> = sequence {
        fun time(ms: Long) = stamp.format(Instant.ofEpochMilli(ms).atZone(message.zone))
        val header = buildString {
            fun line(label: Int, value: String) {
                append("*")
                literal(text(label))
                append("*  ")
                literal(value)
                appendLine()
            }
            val sender = message.sender.ifEmpty { text(R.string.unknown_sender) }
            line(
                R.string.sender,
                message.senderSlot?.let {
                    text(R.string.number_with_sim).format(Locale.ROOT, sender, it)
                } ?: sender,
            )
            line(
                R.string.sim,
                (message.sim.label ?: text(R.string.unknown_sim)) +
                    " · " +
                    message.sim.carrier.ifEmpty { text(R.string.unknown_carrier) } +
                    (message.receiver?.let { " · $it" } ?: ""),
            )
            appendLine()
            message.smsAt?.let { line(R.string.sms_time, time(it)) }
            line(R.string.received_time, time(message.receivedAt))
            line(R.string.forward_time, time(message.forwardedAt))
            appendLine()
        }
        val body = message.body
        var offset = 0
        do {
            val prefix = if (offset == 0) header else ""
            // 先分段再转义，避免拆开代理对和转义序列。
            var end = minOf(offset + LIMIT - prefix.length, body.length)
            if (end > offset && end < body.length && body[end - 1].isHighSurrogate()) end--
            require(end > offset || body.isEmpty())
            yield(
                buildString {
                    append(prefix)
                    literal(body, offset, end)
                },
            )
            offset = end
        } while (offset < body.length)
    }
}
