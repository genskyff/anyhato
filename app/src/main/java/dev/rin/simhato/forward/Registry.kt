package dev.rin.simhato.forward

import dev.rin.simhato.channel.Channel
import dev.rin.simhato.channel.SavedChannel
import dev.rin.simhato.channel.telegram.Telegram
import dev.rin.simhato.channel.telegram.TelegramConfig
import dev.rin.simhato.data.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.modules.SerializersModule

internal val availableChannels: List<Channel> = listOf(Telegram)
internal val sources: Map<Source, (Settings) -> SourceProfile> =
    mapOf(
        SmsSource to
            { s: Settings ->
                SmsProfile(s.showFullSender, s.receiverDisplay, s.recordReceiver)
            },
    )

internal val failuresByCode =
    (listOf(Failure.Timeout, Failure.Unavailable, Failure.Template) +
            availableChannels.flatMap { it.failures })
        .associateBy { it.code }

internal val settingsJson = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule {
        sources.keys.forEach { it.register(this) }
        availableChannels.forEach { it.register(this) }
    }
}

internal fun originalChannel(json: JsonElement): SavedChannel {
    val config = settingsJson.decodeFromJsonElement<TelegramConfig>(json)
    return SavedChannel("original", config.destination.name, config)
}
