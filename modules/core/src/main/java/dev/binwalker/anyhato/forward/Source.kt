package dev.binwalker.anyhato.forward

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.modules.SerializersModuleBuilder

interface Source {
    val id: String
    @get:StringRes val title: Int
    @get:DrawableRes val icon: Int
    val defaultProfile: SourceProfile
    val listener: SourceListener?
        get() = null

    val guide: SetupGuide?
        get() = null

    val permissions: List<PermissionUse>
        get() = emptyList()

    fun granted(context: Context): Boolean = permissions.granted(context)

    fun backgroundSummary(context: Context, state: SourceState): ForwardingSummary = state.summary()

    fun ui(context: Context, state: SourceState): SourceUi

    val variables: List<TemplateVariable>
    val examples: List<Int>

    fun defaultTemplate(format: TemplateFormat, text: (Int) -> String): String

    val sendAllWithoutRules: Boolean
        get() = false

    fun register(builder: SerializersModuleBuilder)
}

fun interface SourceListener {
    // 仅在进程存活且来源启用时监听。取消协程时由模块释放系统回调
    suspend fun listen(context: Context, host: EventHost, profile: SourceProfile)
}

interface SourceEvent {
    val source: Source
}

interface SourceProfile {
    val sourceId: String

    fun prepare(context: Context, event: SourceEvent): PreparedEvent

    fun preview(
        example: Int,
        pattern: String,
        format: TemplateFormat,
        text: (Int) -> String,
    ): List<MessagePart>
}

interface EventHost {
    interface Owner {
        val eventHost: EventHost
    }

    val scope: CoroutineScope

    suspend fun submit(
        sourceId: String,
        deadline: Long = android.os.SystemClock.elapsedRealtime() + SEND_TIMEOUT_MS,
        receive: () -> SourceEvent?,
    )
}

// 只有 details 可以进入日志，渲染所需的内容仅保留在本次投递中
class PreparedEvent(
    val details: LogDetails,
    val receivedAt: Long,
    val zone: ZoneId,
    val render: (forwardedAt: Long, pattern: String?, format: TemplateFormat) -> List<MessagePart>,
)

class MessagePart(val value: String, val bold: Boolean = false, val spoiler: Boolean = false)

interface SourceRule {
    val id: String
    val name: String
    val source: Source
    val targets: Set<String>
    val enabled: Boolean

    fun matches(event: SourceEvent): Boolean

    fun isValid(): Boolean = true

    fun withEnabled(enabled: Boolean): SourceRule
}

fun Source.sendsAll(rules: List<SourceRule>) =
    sendAllWithoutRules && rules.none { it.enabled && it.source.id == id }

fun String.isValidName() = isNotBlank() && length <= 24

fun matchingTargets(
    event: SourceEvent,
    routes: List<Route>,
    rules: List<SourceRule>,
    source: Source = event.source,
): Set<String> {
    val selected =
        if (source.sendsAll(rules)) null
        else
            rules
                .asSequence()
                .filter { it.enabled && it.source.id == source.id && it.matches(event) }
                .flatMap { it.targets }
                .toSet()
    return routes
        .filter { it.enabled && (selected == null || it.id in selected) }
        .mapTo(linkedSetOf()) { it.id }
}
