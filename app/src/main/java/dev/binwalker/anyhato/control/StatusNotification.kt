package dev.binwalker.anyhato.control

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.data.NoticeMode
import dev.binwalker.anyhato.forward.ForwardingSummary

private const val STATUS_CHANNEL = "status_icon"
private const val SHADE_CHANNEL = "status_quiet"
private const val STATUS_ID = 2

internal val statusChannelIds = setOf(STATUS_CHANNEL, SHADE_CHANNEL)

internal fun statusChannelId(showIcon: Boolean) = if (showIcon) STATUS_CHANNEL else SHADE_CHANNEL

internal fun Context.statusChannel(showIcon: Boolean): NotificationChannel {
    val manager = checkNotNull(getSystemService(NotificationManager::class.java))
    val id = statusChannelId(showIcon)
    val label = getString(if (showIcon) R.string.notice_channel else R.string.notice_shade_channel)
    manager.getNotificationChannel(id)?.let {
        return it.apply { name = label }
    }
    return NotificationChannel(
            id,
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
            manager.getNotificationChannel(statusChannelId(mode.showIcon))?.importance ==
                NotificationManager.IMPORTANCE_NONE -> NoticeAccess.CHANNEL_BLOCKED
        else -> NoticeAccess.ALLOWED
    }
}

internal fun Context.updateStatusNotification(
    summary: ForwardingSummary,
    mode: NoticeMode,
) {
    val manager = checkNotNull(getSystemService(NotificationManager::class.java))
    if (mode == NoticeMode.OFF || !summary.running || noticeAccess(mode) != NoticeAccess.ALLOWED) {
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
