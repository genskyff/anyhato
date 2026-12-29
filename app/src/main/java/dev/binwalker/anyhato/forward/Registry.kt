package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.channel.Channel
import dev.binwalker.anyhato.channel.telegram.Telegram
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule

internal val installed = Registry(listOf(SmsSource), listOf(Telegram))

internal class Registry(sources: List<Source>, channels: List<Channel>) {
    val sources = sources.indexedBy { it.id }
    val channels = channels.indexedBy { it.id }
    val failures =
        (listOf(Failure.Timeout, Failure.Unavailable, Failure.Template, Failure.Permission) +
                channels.flatMap { it.failures })
            .indexedBy { it.code }

    init {
        require(sources.isNotEmpty() && channels.isNotEmpty())
        require(
            sources.all {
                it.defaultProfile.sourceId == it.id &&
                    it.examples.isNotEmpty() &&
                    it.validVariables()
            },
        )
    }

    val json = Json {
        ignoreUnknownKeys = true
        serializersModule = SerializersModule {
            sources.forEach { it.register(this) }
            channels.forEach { it.register(this) }
        }
    }
}

private fun <T> List<T>.indexedBy(key: (T) -> String) =
    associateBy(key).also {
        require(it.size == size && it.keys.none(String::isBlank)) {
            "Duplicate or empty registration ID"
        }
    }
