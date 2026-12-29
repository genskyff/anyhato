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
import dev.rin.simhato.data.AppStore
import dev.rin.simhato.data.Settings
import dev.rin.simhato.data.forSource
import dev.rin.simhato.data.overall
import dev.rin.simhato.data.snapshots
import dev.rin.simhato.forward.QuickAction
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
        settings.snapshots(app, store.registry).overall({ it }) {
            it.source
                .backgroundSummary(app, it)
                .forSource(it.source.id, store.listenerFailures.value)
        }

    suspend fun current() = withContext(serial) { summary(store.settings()) }

    suspend fun update(transform: (Settings) -> Settings) =
        withContext(serial) {
            store.update(transform)
            publish()
        }

    suspend fun publishStatus() = withContext(serial) { publish() }

    suspend fun refresh() =
        withContext(serial) {
            store.refresh()
            publish()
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
            publish()
            action
        }

    private fun publish() {
        val settings = store.settings()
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
