package dev.binwalker.anyhato.viewmodel

import android.content.Context
import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.control.noticeAccess
import dev.binwalker.anyhato.data.NoticeMode
import dev.binwalker.anyhato.data.Settings
import dev.binwalker.anyhato.data.forSource
import dev.binwalker.anyhato.data.overall
import dev.binwalker.anyhato.data.snapshots
import dev.binwalker.anyhato.forward.*

internal fun Settings.sourceStates(
    context: Context,
    registry: Registry,
    logs: List<LogEntry> = emptyList(),
) = snapshots(context, registry, logs).map { it.source.ui(context, it) }

internal data class HomeState(
    val registry: Registry,
    val sources: List<SourceUi>,
    val templates: List<MessageTemplate> = emptyList(),
    val noticeMode: NoticeMode = NoticeMode.SHADE_ONLY,
    val askedNotifications: Boolean = false,
    val dismissedNotificationReview: Boolean = false,
    val noticeAccess: NoticeAccess = NoticeAccess.ALLOWED,
    val incompleteHistory: Boolean = false,
    val listenerFailures: Set<String> = emptySet(),
) {
    val routes = sources.first().state.routes
    val agreed = sources.any { it.state.agreed }
    val hasLogs = incompleteHistory || sources.any { it.state.logs.isNotEmpty() }

    fun summaryFor(ui: SourceUi) = ui.summary.forSource(ui.state.source.id, listenerFailures)

    val summary = sources.overall({ it.state }, ::summaryFor)
    val enabled
        get() = summary.running

    fun source(id: String) = sources.single { it.state.source.id == id }

    val multi
        get() = sources.size > 1

    val configuredSources = if (multi && agreed) sources.filter { it.state.agreed } else sources

    val firstNotificationReview = !askedNotifications && !dismissedNotificationReview

    val needsNotificationPrompt
        get() =
            enabled &&
                agreed &&
                noticeMode != NoticeMode.OFF &&
                firstNotificationReview &&
                noticeAccess == NoticeAccess.PERMISSION

    fun setupStep(ui: SourceUi) =
        when {
            routes.isEmpty() -> 1
            ui.state.blockedReason != null -> null
            ui.state.agreed -> null
            !ui.state.granted -> 2
            else -> 3
        }
}
