package dev.binwalker.anyhato.data

import android.content.Context
import android.content.pm.PackageManager
import dev.binwalker.anyhato.BuildConfig
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*

// Dev defers to the release app to prevent duplicate forwarding
internal fun Context.reservedForRelease(source: Source): Boolean {
    if (!BuildConfig.DEBUG) return false
    val required = source.permissions.filter { it.kind == PermissionKind.REQUIRED }
    val release = BuildConfig.APPLICATION_ID.removeSuffix(".debug")
    return required.isNotEmpty() &&
        required.all {
            packageManager.checkPermission(it.name, release) == PackageManager.PERMISSION_GRANTED
        }
}

private fun Settings.routes(context: Context) = channels.map {
    if (it.config.channel.granted(context)) it.route else it.route.copy(granted = false)
}

internal fun Settings.snapshots(
    context: Context,
    registry: Registry,
    logs: List<LogEntry> = emptyList(),
): List<SourceState> {
    val routes = routes(context)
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
    routes: List<Route> = routes(context),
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
        if (context.reservedForRelease(source)) R.string.dev_conflict else null,
    )

internal fun ForwardingSummary.forSource(id: String, failures: Set<String>): ForwardingSummary =
    if (running && id in failures)
        ForwardingSummary(QuickAction.OPEN, R.string.listener_unavailable)
    else this

internal fun <T> List<T>.overall(
    state: (T) -> SourceState,
    summary: (T) -> ForwardingSummary,
): ForwardingSummary {
    val results = filter { state(it).agreed }.ifEmpty { this }.map(summary)
    val active = results.firstOrNull { it.running }
    if (active != null)
        return if (results.all { it.running }) active
        else active.copy(issue = R.string.some_sources_paused)
    return results.firstOrNull { it.canToggle }
        ?: results.firstOrNull { it.issue == CoreR.string.missing_access }
        ?: results.first()
}

internal fun Settings.summary(context: Context, registry: Registry, failures: Set<String>) =
    snapshots(context, registry).overall({ it }) {
        it.source.backgroundSummary(context, it).forSource(it.source.id, failures)
    }
