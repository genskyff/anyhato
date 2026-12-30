package dev.binwalker.anyhato

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.control.statusChannelId
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.ui.Confirm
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
    val automatic = state.needsNotificationPrompt
    var review by rememberSaveable(automatic) { mutableStateOf(automatic) }
    fun dismissReview() {
        review = false
        if (state.firstNotificationReview) model.dismissNotificationReview()
    }
    val ask =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            // Swiping away the first system prompt leaves the permission undecided
            if (granted || activity.shouldShowRequestPermissionRationale(permission)) {
                model.askedNotifications()
            } else dismissReview()
        }
    fun request() {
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
    if (review && state.noticeAccess == NoticeAccess.PERMISSION) {
        Confirm(
            stringResource(R.string.notice_permission),
            stringResource(R.string.notice_review),
            stringResource(CoreR.string.ok),
            ::dismissReview,
        ) {
            review = false
            request()
        }
    }
    return {
        if (state.noticeAccess == NoticeAccess.PERMISSION) review = true else request()
    }
}
