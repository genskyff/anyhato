package dev.binwalker.anyhato

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.control.statusChannelId
import dev.binwalker.anyhato.ui.screens.openAppSettings
import dev.binwalker.anyhato.viewmodel.HomeState
import dev.binwalker.anyhato.viewmodel.HomeViewModel

@Composable
internal fun notificationPermission(
    activity: ComponentActivity,
    state: HomeState,
    model: HomeViewModel,
): () -> Unit {
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val ask = rememberLauncherForActivityResult(RequestPermission()) { model.askedNotifications() }
    LaunchedEffect(state.needsNotificationPrompt) {
        if (state.needsNotificationPrompt) ask.launch(permission)
    }
    return {
        if (
            state.noticeAccess == NoticeAccess.PERMISSION &&
                (!state.askedNotifications ||
                    activity.shouldShowRequestPermissionRationale(permission))
        ) {
            ask.launch(permission)
        } else {
            val target =
                if (state.noticeAccess == NoticeAccess.CHANNEL_BLOCKED)
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(
                            Settings.EXTRA_CHANNEL_ID,
                            statusChannelId(state.noticeMode.showIcon),
                        )
                else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            try {
                activity.startActivity(
                    target.putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
                )
            } catch (_: ActivityNotFoundException) {
                activity.openAppSettings()
            }
        }
    }
}
