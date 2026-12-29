package dev.rin.simhato.data

import android.content.Context
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.*

internal fun Settings.snapshots(
    context: Context,
    registry: Registry,
    logs: List<LogEntry> = emptyList(),
): List<SourceState> {
    val routes = channels.map { it.route }
    val history =
        if (registry.sources.size > 1) logs.groupBy { it.receipt.details.sourceId } else null
    return registry.sources.values.map { source ->
        snapshot(
            context,
            source,
            routes,
            if (history == null) logs else history[source.id].orEmpty(),
        )
    }
}

internal fun Settings.snapshot(
    context: Context,
    source: Source,
    routes: List<Route> = channels.map { it.route },
    logs: List<LogEntry> = emptyList(),
) =
    SourceState(
        source,
        profile(source),
        routes,
        rules.filter { it.source.id == source.id },
        logs,
        source.granted(context),
        source.id in acceptedSources,
        enabled,
    )

internal fun ForwardingSummary.forSource(id: String, failures: Set<String>): ForwardingSummary =
    if (status == Status.RUNNING && id in failures)
        copy(
            status = Status.STOPPED,
            title = CoreR.string.paused,
            detail = R.string.listener_unavailable,
        )
    else this

internal fun <T> List<T>.overall(
    state: (T) -> SourceState,
    summary: (T) -> ForwardingSummary,
): ForwardingSummary {
    val allowed = filter { state(it).agreed }
    val candidates = allowed.ifEmpty { this }
    val results = candidates.map(summary)
    val active = results.filter { it.status == Status.RUNNING }
    if (active.isNotEmpty()) {
        if (allowed.size <= 1) return active.first()
        val detail =
            if (active.size == allowed.size) CoreR.string.forwarding_active
            else R.string.some_sources_paused
        return active.first().copy(detail = detail)
    }
    results
        .firstOrNull { it.status == Status.INTERRUPTED }
        ?.let {
            return it
        }
    val ready = candidates.indexOfFirst { state(it).granted }
    return results.getOrElse(ready) { results.first() }
}
