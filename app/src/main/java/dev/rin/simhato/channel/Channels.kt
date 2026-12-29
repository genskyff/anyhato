package dev.rin.simhato.channel

import dev.rin.simhato.channel.telegram.TelegramConfig
import dev.rin.simhato.channel.telegram.telegramFailures
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Failure
import dev.rin.simhato.forward.ForwardChannel
import dev.rin.simhato.forward.Route
import kotlinx.serialization.Polymorphic
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal interface ChannelConfig {
    val destination: Destination

    fun open(text: (Int) -> String): ForwardChannel

    fun sameTarget(other: ChannelConfig): Boolean
}

@Serializable
internal data class SavedChannel(
    val id: String,
    val name: String,
    @Polymorphic val config: ChannelConfig,
    val enabled: Boolean = true,
) {
    val route
        get() = Route(id, config.destination.copy(name = name), enabled)
}

internal val failuresByCode =
    (listOf(Failure.Timeout, Failure.Unavailable) + telegramFailures).associateBy { it.code }

internal val settingsJson = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule {
        polymorphic(ChannelConfig::class) {
            subclass(TelegramConfig::class)
        }
    }
}

internal fun originalChannel(json: JsonElement): SavedChannel {
    val config = settingsJson.decodeFromJsonElement<TelegramConfig>(json)
    return SavedChannel("original", config.destination.name, config)
}
