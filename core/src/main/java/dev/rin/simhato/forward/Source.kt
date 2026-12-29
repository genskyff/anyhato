package dev.rin.simhato.forward

import android.content.Context
import androidx.annotation.StringRes
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.modules.SerializersModuleBuilder

interface Source {
    val id: String
    @get:StringRes val title: Int
    val variables: List<TemplateVariable>
    val examples: List<Int>

    fun defaultTemplate(text: (Int) -> String): String

    val sendAllWithoutRules: Boolean
        get() = false

    fun register(builder: SerializersModuleBuilder)
}

interface SourceEvent {
    val source: Source
}

interface SourceProfile {
    fun prepare(context: Context, event: SourceEvent): PreparedEvent

    fun preview(example: Int, pattern: String, text: (Int) -> String): List<MessagePart>
}

interface EventHost {
    val scope: CoroutineScope

    suspend fun submit(deadline: Long, receive: () -> SourceEvent?)
}

// 只有 details 可以进入日志，渲染所需的内容仅保留在本次投递中。
class PreparedEvent(
    val details: LogDetails,
    val receivedAt: Long,
    val zone: ZoneId,
    val render: (forwardedAt: Long, pattern: String?) -> List<MessagePart>,
)

class MessagePart(val value: String, val bold: Boolean = false)

interface SourceRule {
    val id: String
    val name: String
    val source: Source
    val targets: Set<String>
    val enabled: Boolean

    fun matches(event: SourceEvent): Boolean

    fun isValid(): Boolean

    fun withEnabled(enabled: Boolean): SourceRule
}

fun matchingTargets(event: SourceEvent, routes: List<Route>, rules: List<SourceRule>): Set<String> {
    val active = rules.filter { it.enabled && it.source == event.source }
    val all = active.isEmpty() && event.source.sendAllWithoutRules
    val selected = active.filter { it.matches(event) }.flatMapTo(mutableSetOf()) { it.targets }
    return routes.filter { it.enabled && (all || it.id in selected) }.mapTo(linkedSetOf()) { it.id }
}
