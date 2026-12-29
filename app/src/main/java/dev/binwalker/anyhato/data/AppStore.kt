package dev.binwalker.anyhato.data

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.StringRes
import androidx.core.util.readText
import androidx.core.util.writeText
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.forward.Registry
import dev.binwalker.anyhato.forward.installed
import java.io.File
import java.io.IOException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

internal class SettingsFailure(@StringRes val reason: Int) : IOException()

internal class AppStore(
    context: Context,
    root: File = context.noBackupFilesDir,
    val registry: Registry = installed,
) {
    private val app = context.applicationContext
    private val errors = Channel<Int>(Channel.CONFLATED)
    val problems = errors.receiveAsFlow()
    val history =
        DeliveryHistory(context, File(root, "history.db").absolutePath, registry) {
            report(R.string.history_error)
        }
    private val file = AtomicFile(File(root, "channel.json"))
    private val revision = MutableStateFlow(0L)
    val settingsChanges = revision.asStateFlow()
    val listenerFailures = MutableStateFlow<Set<String>>(emptySet())

    private var cached: Settings? = null
    private var pendingStop = false

    fun report(@StringRes message: Int) {
        errors.trySend(message)
    }

    @Synchronized
    fun settings(): Settings {
        val current =
            try {
                currentSettings()
            } catch (e: SettingsFailure) {
                report(e.reason)
                return Settings()
            }
        if (pendingStop) {
            try {
                write(current)
            } catch (e: SettingsFailure) {
                report(e.reason)
            }
        }
        return current
    }

    private fun currentSettings(): Settings {
        val saved = read()
        val current = saved.stopIfUnavailable()
        if (current !== saved) {
            // 自动停用先在内存生效，写入失败时下次读写再试，避免恢复权限后自行重启。
            cached = current
            pendingStop = true
            refresh()
        }
        return current
    }

    private fun read(): Settings {
        cached?.let {
            return it
        }
        if (!file.baseFile.exists()) return Settings()
        val content =
            try {
                file.readText()
            } catch (_: IOException) {
                throw SettingsFailure(R.string.settings_error)
            }
        return try {
            decodeSettings(content, registry, ::write).also { cached = it }
        } catch (_: IllegalArgumentException) {
            // 解析异常可能包含凭据，不能把原文带出存储层。
            throw SettingsFailure(R.string.settings_corrupt)
        }
    }

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        // 读取失败时禁止用默认值覆盖现有配置。
        val changed = transform(currentSettings()).stopIfUnavailable()
        write(changed)
        cached = changed
        refresh()
    }

    // 撤权可能结束进程。首次读取和配置变更都要关掉失效的总开关，恢复条件不能重新开启。
    private fun Settings.stopIfUnavailable(): Settings =
        if (enabled && !summary(app, registry, listenerFailures.value).running)
            copy(enabled = false)
        else this

    fun refresh() = revision.update { it + 1 }

    private fun write(settings: Settings) {
        try {
            file.writeText(registry.json.encodeToString(settings))
            pendingStop = false
        } catch (_: IOException) {
            throw SettingsFailure(R.string.save_error)
        }
    }

    fun open() = history.open()

    fun close() = history.close()
}
