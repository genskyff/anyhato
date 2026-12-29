package dev.binwalker.anyhato.forward.fake

import android.content.Context
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.forward.*
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

object FakeSource : Source {
    override val id = "fake-source"
    override val title = android.R.string.dialog_alert_title
    override val icon = R.drawable.ic_lock
    override val defaultProfile = FakeProfile()
    val events = MutableSharedFlow<String>()
    override val listener = SourceListener { _, host, _ ->
        events.collect { emit(host, it) }
    }
    override val examples = listOf(android.R.string.ok)
    override val variables =
        listOf(
            object : TemplateVariable {
                override val title = android.R.string.dialog_alert_title
                override val token = "{{value}}"
            },
        )

    override fun defaultTemplate(format: TemplateFormat, text: (Int) -> String) = "{{value}}"

    suspend fun emit(host: EventHost, value: String, topic: String = "test") {
        host.submit(id) { FakeEvent(value, topic) }
    }

    override fun register(builder: SerializersModuleBuilder) {
        builder.polymorphic(SourceProfile::class) { subclass(FakeProfile::class) }
        builder.polymorphic(SourceRule::class) { subclass(FakeRule::class) }
        builder.polymorphic(LogDetails::class) { subclass(FakeDetails::class) }
    }

    override fun ui(context: Context, state: SourceState): SourceUi = FakeUi(state)
}

class FakeEvent(val value: String, val topic: String = "test") : SourceEvent {
    override val source
        get() = FakeSource
}

@Serializable
@SerialName("fake-source")
data class FakeRule(
    override val id: String,
    override val name: String,
    override val targets: Set<String>,
    override val enabled: Boolean = true,
) : SourceRule {
    override val source
        get() = FakeSource

    override fun matches(event: SourceEvent) = event is FakeEvent && event.topic == "test"

    override fun isValid() = targets.isNotEmpty()

    override fun withEnabled(enabled: Boolean) = copy(enabled = enabled)
}

@Serializable
@SerialName("fake-source")
data class FakeDetails(val topic: String) : LogDetails {
    override val sourceId
        get() = FakeSource.id
}

@Serializable
@SerialName("fake-source")
data class FakeProfile(val upper: Boolean = false) : SourceProfile {
    override val sourceId
        get() = FakeSource.id

    private fun TemplateFormat.render(pattern: String, value: String) =
        renderTemplate(pattern) { if (upper) value.uppercase() else value }

    override fun preview(
        example: Int,
        pattern: String,
        format: TemplateFormat,
        text: (Int) -> String,
    ) = format.render(pattern, "sample")

    override fun prepare(context: Context, event: SourceEvent): PreparedEvent {
        val message = event as FakeEvent
        return PreparedEvent(
            FakeDetails(message.topic),
            System.currentTimeMillis(),
            ZoneOffset.UTC,
        ) { _, pattern, format ->
            format.render(
                pattern ?: FakeSource.defaultTemplate(format, context::getString),
                message.value,
            )
        }
    }
}
