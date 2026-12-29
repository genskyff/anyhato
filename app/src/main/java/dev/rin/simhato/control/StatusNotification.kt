package dev.rin.simhato.control

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import dev.rin.simhato.R
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.ForwardingSummary
import dev.rin.simhato.forward.QuickAction

private const val LEGACY_STATUS_CHANNEL = "status"
private const val LEGACY_SHADE_CHANNEL = "status_shade"
private const val STATUS_CHANNEL = "status_icon"
private const val SHADE_CHANNEL = "status_quiet"
private const val STATUS_ID = 2

internal val statusChannelIds =
    setOf(STATUS_CHANNEL, SHADE_CHANNEL, LEGACY_STATUS_CHANNEL, LEGACY_SHADE_CHANNEL)

private fun NotificationManager.savedStatusChannel(showIcon: Boolean): NotificationChannel? =
    if (showIcon)
        getNotificationChannel(STATUS_CHANNEL) ?: getNotificationChannel(LEGACY_STATUS_CHANNEL)
    else getNotificationChannel(SHADE_CHANNEL) ?: getNotificationChannel(LEGACY_SHADE_CHANNEL)

internal fun Context.statusChannel(showIcon: Boolean): NotificationChannel {
    val manager = checkNotNull(getSystemService(NotificationManager::class.java))
    val label = getString(if (showIcon) R.string.notice_channel else R.string.notice_shade_channel)
    manager.savedStatusChannel(showIcon)?.let {
        return it.apply { name = label }
    }
    return NotificationChannel(
            if (showIcon) STATUS_CHANNEL else SHADE_CHANNEL,
            label,
            if (showIcon) NotificationManager.IMPORTANCE_DEFAULT
            else NotificationManager.IMPORTANCE_MIN,
        )
        .apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
}

internal enum class NoticeAccess {
    ALLOWED,
    PERMISSION,
    APP_BLOCKED,
    CHANNEL_BLOCKED,
}

internal fun Context.noticeAccess(mode: NoticeMode): NoticeAccess {
    val manager = checkNotNull(getSystemService(NotificationManager::class.java))
    return when {
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PERMISSION_GRANTED ->
            NoticeAccess.PERMISSION
        !manager.areNotificationsEnabled() -> NoticeAccess.APP_BLOCKED
        mode != NoticeMode.OFF &&
            manager.savedStatusChannel(mode.showIcon)?.importance ==
                NotificationManager.IMPORTANCE_NONE -> NoticeAccess.CHANNEL_BLOCKED
        else -> NoticeAccess.ALLOWED
    }
}

internal fun Context.updateStatusNotification(
    summary: ForwardingSummary,
    mode: NoticeMode,
) {
    val manager = checkNotNull(getSystemService(NotificationManager::class.java))
    if (
        mode == NoticeMode.OFF ||
            summary.action != QuickAction.STOP ||
            noticeAccess(mode) != NoticeAccess.ALLOWED
    ) {
        manager.cancel(STATUS_ID)
        return
    }
    val channel = statusChannel(mode.showIcon)
    manager.createNotificationChannel(channel)
    val notice =
        Notification.Builder(this, channel.id)
            .setSmallIcon(R.drawable.ic_dove)
            .setContentTitle(getString(R.string.notice_title, getString(summary.title)))
            .setContentText(getString(summary.detail))
            .setContentIntent(openApp())
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PERMISSION_GRANTED) {
        manager.notify(STATUS_ID, notice)
    }
}
