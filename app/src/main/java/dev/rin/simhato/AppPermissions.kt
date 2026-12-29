package dev.rin.simhato

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.control.statusChannel
import dev.rin.simhato.ui.screens.openAppSettings
import dev.rin.simhato.viewmodel.HomeState
import dev.rin.simhato.viewmodel.HomeViewModel

@Composable
internal fun permissions(
    activity: ComponentActivity,
    state: HomeState,
    model: HomeViewModel,
): (Boolean) -> Unit {
    val sms = rememberLauncherForActivityResult(RequestPermission()) { model.asked(true) }
    val phone = rememberLauncherForActivityResult(RequestPermission()) { model.asked(false) }

    LifecycleResumeEffect(state.access.phone) {
        model.refresh()
        val manager =
            if (
                activity.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
                    PackageManager.PERMISSION_GRANTED
            )
                activity.getSystemService(SubscriptionManager::class.java)
            else null
        val listener =
            object : SubscriptionManager.OnSubscriptionsChangedListener() {
                override fun onSubscriptionsChanged() = model.refresh()
            }
        manager?.addOnSubscriptionsChangedListener(activity.mainExecutor, listener)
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
        onPauseOrDispose {
            activity.unregisterReceiver(calendar)
            manager?.removeOnSubscriptionsChangedListener(listener)
        }
    }
    return { askSms ->
        val permission =
            if (askSms) Manifest.permission.RECEIVE_SMS else Manifest.permission.READ_PHONE_STATE
        val asked = if (askSms) state.askedSms else state.askedPhone
        if (asked && !activity.shouldShowRequestPermissionRationale(permission)) {
            activity.openAppSettings()
        } else {
            (if (askSms) sms else phone).launch(permission)
        }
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
