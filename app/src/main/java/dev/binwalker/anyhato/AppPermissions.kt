package dev.binwalker.anyhato

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.control.statusChannel
import dev.binwalker.anyhato.ui.screens.openAppSettings
import dev.binwalker.anyhato.viewmodel.HomeState
import dev.binwalker.anyhato.viewmodel.HomeViewModel

@Composable
internal fun ObserveClock(activity: ComponentActivity, model: HomeViewModel) {
    LifecycleResumeEffect(model) {
        model.refresh()
        val calendar =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = model.refresh()
            }
        val changes =
            IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        activity.registerReceiver(calendar, changes, Context.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { activity.unregisterReceiver(calendar) }
    }
}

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
                            activity.statusChannel(state.noticeMode.showIcon).id,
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
