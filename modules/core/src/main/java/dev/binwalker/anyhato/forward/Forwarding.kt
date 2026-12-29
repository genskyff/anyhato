package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.core.R
import java.time.ZoneId

data class Destination(val name: String, val maskedTarget: String)

data class Route(
    val id: String,
    val destination: Destination,
    val enabled: Boolean = true,
    @androidx.annotation.DrawableRes val icon: Int? = null,
    val templateIds: Map<String, String> = emptyMap(),
    val channelType: String? = null,
    val granted: Boolean = true,
)

data class Failure(
    val code: String,
    @androidx.annotation.StringRes val title: Int,
    @androidx.annotation.StringRes val explanation: Int,
    val checkConfig: Boolean = false,
) {
    companion object {
        val Permission =
            Failure(
                "channel.permission",
                R.string.missing_channel_permission,
                R.string.missing_channel_permission_hint,
                true,
            )
        val Unavailable =
            Failure("unavailable", R.string.send_error, R.string.send_error_hint, true)
        val Template =
            Failure(
                "template",
                R.string.template_unavailable,
                R.string.template_unavailable_hint,
                true,
            )
        val Timeout = Failure("timeout", R.string.timeout, R.string.timeout_hint)
    }
}

interface LogDetails {
    val sourceId: String
}

data class Receipt(
    val details: LogDetails,
    val receivedAt: Long,
    val destination: Destination,
    val channelId: String? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
)

data class LogEntry(
    val id: Long,
    val receipt: Receipt,
    val finishedAt: Long,
    val failure: Failure?,
    val startedAt: Long? = null,
)

fun interface ForwardChannel {
    suspend fun send(message: List<MessagePart>): Failure?
}

interface DeliveryLog {
    fun begin(receipts: List<Receipt>): List<Long>?

    fun finish(id: Long, finishedAt: Long, failure: Failure?, startedAt: Long? = null)
}

const val SEND_TIMEOUT_MS = 30_000L
