package dev.binwalker.anyhato.channel.telegram

import dev.binwalker.anyhato.forward.MessagePart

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
        var spoiler = false

        // 剧透始终包在加粗外面，样式交界和分段处都按相反顺序闭合。
        fun style(part: MessagePart? = null) {
            val nextSpoiler = part?.spoiler == true
            val nextBold = part?.bold == true
            if (bold && (!nextBold || spoiler != nextSpoiler)) output.append('*')
            if (spoiler != nextSpoiler) output.append("||")
            if (nextBold && (!bold || spoiler != nextSpoiler)) output.append('*')
            spoiler = nextSpoiler
            bold = nextBold
        }

        for (part in message) {
            var offset = 0
            while (offset < part.value.length) {
                // Telegram 按解析后的长度限制消息，先分段再转义。
                var end = minOf(part.value.length, offset + LIMIT - length)
                if (
                    end < part.value.length && end > offset && part.value[end - 1].isHighSurrogate()
                )
                    end--
                if (end == offset) {
                    style()
                    yield(output.toString())
                    output.clear()
                    length = 0
                    continue
                }
                style(part)
                output.literal(part.value, offset, end)
                length += end - offset
                offset = end
            }
        }
        style()
        if (output.isNotEmpty()) yield(output.toString())
    }
}
