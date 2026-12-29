package dev.rin.simhato.data

import android.content.Context
import dev.rin.simhato.R
import dev.rin.simhato.forward.EventHost
import dev.rin.simhato.forward.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal inline fun <T> AppStore.sourceCall(error: Int = R.string.event_error, block: () -> T): T? =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // 单个来源故障不能终止其他投递，异常原文可能包含私密消息。
        report(error)
        null
    }

internal fun AppStore.startListeners(
    context: Context,
    host: EventHost,
    publish: suspend () -> Unit,
) {
    for (source in registry.sources.values) {
        val listener = source.listener ?: continue
        host.scope.launch {
            suspend fun failed(value: Boolean) {
                if ((source.id in listenerFailures.value) == value) return
                listenerFailures.update { if (value) it + source.id else it - source.id }
                publish()
            }
            settingsChanges
                .map {
                    val saved = settings()
                    sourceCall {
                        if (!saved.enabled || source.id !in saved.acceptedSources)
                            return@sourceCall null
                        val state = saved.snapshot(context, source)
                        state.profile.takeIf {
                            state.granted &&
                                source.backgroundSummary(context, state).status == Status.RUNNING
                        }
                    }
                }
                // 监听器异常退出时等待下一次刷新重试，避免后台循环重启。
                .distinctUntilChanged { old, new ->
                    old == new && source.id !in listenerFailures.value
                }
                .collectLatest { profile ->
                    failed(false)
                    if (profile != null) {
                        sourceCall(R.string.listener_unavailable) {
                            listener.listen(context, host, profile)
                        }
                        currentCoroutineContext().ensureActive()
                        failed(true)
                    }
                }
        }
    }
}
