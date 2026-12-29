package dev.binwalker.anyhato.channel

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.ForwardChannel
import dev.binwalker.anyhato.forward.PermissionUse
import dev.binwalker.anyhato.forward.Route
import dev.binwalker.anyhato.forward.TemplateFormat
import dev.binwalker.anyhato.forward.granted
import kotlinx.serialization.Polymorphic
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder

interface Channel {
    val id: String
    @get:StringRes val title: Int
    val templateFormat: TemplateFormat
        get() = TemplateFormat.Plain

    val permissions: List<PermissionUse>
        get() = emptyList()

    val requiresNetwork: Boolean
        get() = permissions.any { it.name == android.Manifest.permission.INTERNET }

    fun granted(context: Context): Boolean = permissions.granted(context)

    @Composable fun Permissions() {}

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

    fun open(context: Context): ForwardChannel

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
                config.channel.id,
            )
}
