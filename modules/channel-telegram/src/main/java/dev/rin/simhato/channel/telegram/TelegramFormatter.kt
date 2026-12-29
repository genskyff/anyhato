package dev.rin.simhato.channel.telegram

import dev.rin.simhato.forward.MessagePart

object TelegramFormatter {
    private const val LIMIT = 4096
    private const val reserved = "_*[]()~`>#+-=|{}.!\\"

    private fun StringBuilder.literal(value: String, start: Int = 0, end: Int = value.length) {
        for (i in start until end) {
            if (value[i] in reserved) append('\\')
            append(value[i])
        }
    }

    fun parts(message: List<MessagePart>): Sequence<String> = sequence {
        val output = StringBuilder()
        var length = 0
        var bold = false
        for (part in message) {
            var offset = 0
            while (offset < part.value.length) {
                // Telegram 按解析后的长度限制消息，先分段再转义，每段独立闭合加粗标记。
                var end = minOf(part.value.length, offset + LIMIT - length)
                if (
                    end < part.value.length && end > offset && part.value[end - 1].isHighSurrogate()
                )
                    end--
                if (end == offset) {
                    if (bold) output.append('*')
                    yield(output.toString())
                    bold = false
                    output.clear()
                    length = 0
                    continue
                }
                if (bold != part.bold) output.append('*')
                bold = part.bold
                output.literal(part.value, offset, end)
                length += end - offset
                offset = end
            }
        }
        if (bold) output.append('*')
        if (output.isNotEmpty()) yield(output.toString())
    }
}
