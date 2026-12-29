package dev.binwalker.anyhato.channel.fake

import android.content.Context
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import dev.binwalker.anyhato.channel.*
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.ForwardChannel
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

object FakeChannel : Channel {
    override val id = "fake-channel"
    override val title = android.R.string.copy
    override val icon = R.drawable.ic_check
    val rejected = Failure("fake.rejected", R.string.send_error, R.string.send_error_hint, true)
    override val failures = listOf(rejected)
    val sent = ConcurrentLinkedQueue<Pair<String, String>>()

    override fun register(builder: SerializersModuleBuilder) {
        builder.polymorphic(ChannelConfig::class) { subclass(FakeConfig::class) }
    }

    override fun form(config: ChannelConfig?) =
        object : ChannelForm {
            var address by mutableStateOf((config as FakeConfig?)?.address.orEmpty())

            @Composable override fun HelpButton() {}

            @Composable
            override fun Fields(submit: () -> Unit) {
                OutlinedTextField(address, { address = it }, label = { Text("Fake address") })
            }

            override fun read(focus: Boolean, duplicate: (ChannelConfig) -> Boolean) =
                FakeConfig(address).takeUnless { address.isBlank() || duplicate(it) }
        }
}

@Serializable
@SerialName("fake-channel")
data class FakeConfig(val address: String) : ChannelConfig {
    override val channel
        get() = FakeChannel

    override val destination
        get() = Destination("Test", "••" + address.takeLast(2))

    override fun sameTarget(other: ChannelConfig) = this == other

    override fun open(context: Context) = ForwardChannel { parts ->
        if (address == "reject") FakeChannel.rejected
        else {
            FakeChannel.sent.add(address to parts.joinToString("") { it.value })
            null
        }
    }
}
