package dev.binwalker.anyhato.forward

import java.io.IOException
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class Target(
    val route: Route,
    val channel: ForwardChannel,
    val pattern: String? = null,
    val requiresNetwork: Boolean = true,
    val format: TemplateFormat = TemplateFormat.Plain,
)

class Delivery(
    private val log: DeliveryLog,
    private val event: PreparedEvent,
    private val targets: List<Target>,
) {
    val requiresNetwork = targets.all { it.requiresNetwork }
    private val receipts = targets.map {
        Receipt(event.details, event.receivedAt, it.route.destination, it.route.id, event.zone)
    }
    private val ids = log.begin(receipts)

    suspend fun send(remainingMs: Long) = coroutineScope {
        val start = TimeSource.Monotonic.markNow()
        targets.forEachIndexed { i, target ->
            launch {
                val remaining = remainingMs - start.elapsedNow().inWholeMilliseconds
                sendTo(target, i, remaining)
            }
        }
    }

    private suspend fun sendTo(target: Target, index: Int, remainingMs: Long) {
        var failure: Failure? = Failure.Timeout
        var startedAt: Long? = null
        try {
            withTimeoutOrNull(remainingMs) {
                val now = System.currentTimeMillis()
                startedAt = now
                if (target.pattern == "") {
                    failure = Failure.Template
                    return@withTimeoutOrNull
                }
                val parts = event.render(now, target.pattern, target.format)
                failure =
                    if (parts.all { it.value.isBlank() }) Failure.Template
                    else target.channel.send(parts)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            failure = if (target.requiresNetwork) Failure.Timeout else Failure.Unavailable
        } catch (_: Exception) {
            // Channel exceptions may include credentials in the request URL
            failure = Failure.Unavailable
        } finally {
            val finishedAt = System.currentTimeMillis()
            val id = ids?.get(index) ?: log.begin(listOf(receipts[index]))?.single()
            if (id != null) log.finish(id, finishedAt, failure, startedAt)
        }
    }
}
