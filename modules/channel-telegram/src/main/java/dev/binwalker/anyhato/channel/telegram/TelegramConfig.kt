package dev.binwalker.anyhato.channel.telegram

import android.Manifest
import android.content.Context
import dev.binwalker.anyhato.channel.Channel
import dev.binwalker.anyhato.channel.ChannelConfig
import dev.binwalker.anyhato.channel.ChannelForm
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.ForwardChannel
import dev.binwalker.anyhato.forward.PermissionKind
import dev.binwalker.anyhato.forward.PermissionUse
import dev.binwalker.anyhato.forward.TemplateFormat
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

object Telegram : Channel {
    override val id = "telegram"
    override val title = R.string.telegram_title
    override val templateFormat = TemplateFormat(supportsBold = true, supportsSpoilers = true)
    override val permissions =
        listOf(
            PermissionUse(
                Manifest.permission.INTERNET,
                R.string.network_access,
                R.string.network_purpose,
                PermissionKind.AUTOMATIC,
            ),
        )
    override val icon = R.drawable.ic_smart_toy
    override val failures = telegramFailures

    override fun register(builder: SerializersModuleBuilder) {
        builder.polymorphic(ChannelConfig::class) { subclass(TelegramConfig::class) }
    }

    override fun form(config: ChannelConfig?): ChannelForm =
        TelegramDraft(config as TelegramConfig?)
}

@Serializable
@SerialName("telegram")
class TelegramConfig(val token: String, val chatId: String) : ChannelConfig {
    override val channel
        get() = Telegram

    override val destination
        get() = Destination("Telegram Bot", "••••" + chatId.takeLast(4))

    override fun open(context: Context): ForwardChannel = TelegramChannel(this)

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
