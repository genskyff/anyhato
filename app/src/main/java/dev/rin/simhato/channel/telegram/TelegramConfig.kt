package dev.rin.simhato.channel.telegram

import dev.rin.simhato.R
import dev.rin.simhato.channel.ChannelConfig
import dev.rin.simhato.forward.Destination
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val TELEGRAM_NAME = "Telegram Bot"

@Serializable
@SerialName("telegram")
internal class TelegramConfig(val token: String, val chatId: String) : ChannelConfig {
    override val destination
        get() = Destination(TELEGRAM_NAME, "••••" + chatId.takeLast(4))

    override fun open(text: (Int) -> String) = TelegramChannel(this, text)

    override fun sameTarget(other: ChannelConfig) =
        other is TelegramConfig &&
            token.substringBefore(':').trimStart('0') ==
                other.token.substringBefore(':').trimStart('0') &&
            chatId.toLongOrNull() == other.chatId.toLongOrNull()
}

private val tokenPrefix = Regex("""^\d+:""")
private val tokenFormat = Regex("""\d{6,12}:[A-Za-z0-9_-]{30,}""")
private val chatFormat = Regex("""-?\d+""")

internal fun tokenError(value: String): Int? {
    val token = value.trim()
    return when {
        token.isEmpty() -> R.string.token_required
        !tokenPrefix.containsMatchIn(token) -> R.string.token_start
        !tokenFormat.matches(token) -> R.string.token_bad
        else -> null
    }
}

internal fun chatError(value: String): Int? {
    val chat = value.trim()
    return when {
        chat.isEmpty() -> R.string.chat_required
        !chatFormat.matches(chat) -> R.string.chat_bad
        chat.removePrefix("-").length !in 5..16 -> R.string.chat_size
        else -> null
    }
}
