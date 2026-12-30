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

    // Serialize home screen and tile actions to prevent stale writes
    private val serial = Dispatchers.IO.limitedParallelism(1)

    suspend fun settings() = withContext(serial) { store.settings() }

    suspend fun current() = withContext(serial) { store.status().first }

    suspend fun update(transform: (Settings) -> Settings) =
        withContext(serial) { store.update(transform) }

    suspend fun publishStatus() =
        withContext(serial) {
            val (summary, mode) = store.status()
            app.updateStatusNotification(summary, mode)
        }

    suspend fun quickToggle() =
        withContext(serial) {
            val action = store.status().first.action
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
                // Android may reclaim the process once the broadcast ends
                app.controls.publishStatus()
            } finally {
                pending.finish()
            }
        }
    }
}
