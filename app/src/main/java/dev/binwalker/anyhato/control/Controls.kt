package dev.binwalker.anyhato.control

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import dev.binwalker.anyhato.AnyHato
import dev.binwalker.anyhato.MainActivity
import dev.binwalker.anyhato.data.AppStore
import dev.binwalker.anyhato.data.Settings
import dev.binwalker.anyhato.data.summary
import dev.binwalker.anyhato.forward.QuickAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Context.openApp(): PendingIntent =
    PendingIntent.getActivity(
        this,
        0,
        Intent.makeMainActivity(ComponentName(this, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )

internal class Controls(
    context: Context,
    val store: AppStore,
    val scope: kotlinx.coroutines.CoroutineScope,
) {
    val app: Context = context.applicationContext

    // 首页和磁贴串行写入，避免旧状态覆盖新设置。
    private val serial = Dispatchers.IO.limitedParallelism(1)

    suspend fun settings() = withContext(serial) { store.settings() }

    private fun summary(settings: Settings) =
        settings.summary(app, store.registry, store.listenerFailures.value)

    suspend fun current() = withContext(serial) { summary(store.settings()) }

    suspend fun update(transform: (Settings) -> Settings) =
        withContext(serial) { store.update(transform) }

    suspend fun publishStatus() =
        withContext(serial) {
            val settings = store.settings()
            app.updateStatusNotification(summary(settings), settings.noticeMode)
        }

    suspend fun quickToggle() =
        withContext(serial) {
            val action = summary(store.settings()).action
            // 首次开启需在应用内确认。
            if (
                action != QuickAction.OPEN &&
                    app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false
            ) {
                store.update { it.copy(enabled = action == QuickAction.START) }
            }
            action
        }
}

class StatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCALE_CHANGED,
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED -> Unit
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED -> {
                val id = intent.getStringExtra(NotificationManager.EXTRA_NOTIFICATION_CHANNEL_ID)
                if (id !in statusChannelIds) return
            }
            else -> return
        }
        val pending = goAsync()
        val app = context.applicationContext as AnyHato
        app.scope.launch {
            try {
                // 广播结束前完成通知更新，避免系统提前回收进程。
                app.controls.publishStatus()
            } finally {
                pending.finish()
            }
        }
    }
}
