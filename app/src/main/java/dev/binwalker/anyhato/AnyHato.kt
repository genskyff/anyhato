package dev.binwalker.anyhato

import android.app.Application
import android.content.Context
import dev.binwalker.anyhato.control.Controls
import dev.binwalker.anyhato.data.AppStore
import dev.binwalker.anyhato.data.reservedForRelease
import dev.binwalker.anyhato.data.sourceCall
import dev.binwalker.anyhato.data.startListeners
import dev.binwalker.anyhato.forward.Delivery
import dev.binwalker.anyhato.forward.DispatchQueue
import dev.binwalker.anyhato.forward.EventHost
import dev.binwalker.anyhato.forward.SourceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AnyHato : Application(), EventHost.Owner {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val store by lazy { AppStore(this) }
    internal val controls by lazy { Controls(this, store, scope) }
    internal val queue by lazy { DispatchQueue(this) }

    override val eventHost: EventHost by lazy {
        Forwarder(this, store, scope) { delivery, deadline -> queue.enqueue(delivery, deadline) }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            store.open()
            store.startListeners(this@AnyHato, eventHost, controls::publishStatus)
            store.settingsChanges.collect { controls.publishStatus() }
        }
    }
}

internal class Forwarder(
    private val context: Context,
    private val store: AppStore,
    override val scope: CoroutineScope,
    private val enqueue: suspend (Delivery, Long) -> Unit,
) : EventHost {
    override suspend fun submit(sourceId: String, deadline: Long, receive: () -> SourceEvent?) {
        store.sourceCall { forward(sourceId, deadline, receive) }
    }

    private suspend fun forward(sourceId: String, deadline: Long, receive: () -> SourceEvent?) {
        val settings = store.settings()
        if (!settings.enabled || sourceId !in settings.acceptedSources) return
        val source = store.registry.sources.getValue(sourceId)
        if (!source.granted(context) || context.reservedForRelease(source)) return
        val event = receive() ?: return
        require(event.source.id == sourceId)
        val targets = settings.deliveryTargets(context, event, source)
        if (targets.isEmpty()) return
        val prepared = settings.profile(source).prepare(context, event)
        require(prepared.details.sourceId == sourceId)
        enqueue(Delivery(store.history, prepared, targets), deadline)
    }
}
