package dev.rin.simhato.control

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import dev.rin.simhato.MainActivity
import dev.rin.simhato.SimHato
import dev.rin.simhato.data.Settings
import dev.rin.simhato.forward.QuickAction
import dev.rin.simhato.forward.Routing
import dev.rin.simhato.forward.access
import dev.rin.simhato.forward.subscriptions
import dev.rin.simhato.forward.summary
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

internal class Controls(private val app: SimHato) {
    // 首页和磁贴串行写入，避免旧状态覆盖新设置。
    private val serial = Dispatchers.IO.limitedParallelism(1)

    suspend fun settings() = withContext(serial) { app.store.settings() }

    private fun summary(settings: Settings) =
        Routing(settings.channels.map { it.route }, settings.smsRules)
            .summary(
                app.access(),
                settings.agreed,
                settings.enabled,
                app.subscriptions().map { it.sim },
            )

    suspend fun current() = withContext(serial) { summary(app.store.settings()) }

    suspend fun update(transform: (Settings) -> Settings) =
        withContext(serial) {
            app.store.update(transform)
            publish()
        }

    suspend fun refresh() = withContext(serial) { publish() }

    suspend fun quickToggle() =
        withContext(serial) {
            val action = summary(app.store.settings()).action
            // 首次开启需在应用内确认。
            if (
                action != QuickAction.OPEN &&
                    app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false
            ) {
                app.store.update { it.copy(enabled = action == QuickAction.START) }
            }
            publish()
            action
        }

    private fun publish() {
        val settings = app.store.settings()
        app.updateStatusNotification(summary(settings), settings.noticeMode)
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
        val app = context.applicationContext as SimHato
        app.scope.launch {
            try {
                app.controls.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
