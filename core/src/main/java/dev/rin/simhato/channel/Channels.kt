package dev.rin.simhato.channel

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Failure
import dev.rin.simhato.forward.ForwardChannel
import dev.rin.simhato.forward.Route
import kotlinx.serialization.Polymorphic
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder

interface Channel {
    val id: String
    val title: String
    @get:DrawableRes val icon: Int
    val failures: List<Failure>

    fun register(builder: SerializersModuleBuilder)

    fun form(config: ChannelConfig?): ChannelForm
}

interface ChannelForm {
    @Composable fun HelpButton()

    @Composable fun Fields(submit: () -> Unit)

    fun read(focus: Boolean, duplicate: (ChannelConfig) -> Boolean): ChannelConfig?
}

interface ChannelConfig {
    val channel: Channel
    val destination: Destination

    fun open(): ForwardChannel

    fun sameTarget(other: ChannelConfig): Boolean
}

@Serializable
data class SavedChannel(
    val id: String,
    val name: String,
    @Polymorphic val config: ChannelConfig,
    val enabled: Boolean = true,
    val templateIds: Map<String, String> = emptyMap(),
) {
    val route
        get() =
            Route(
                id,
                config.destination.copy(name = name),
                enabled,
                config.channel.icon,
                templateIds,
            )
}
