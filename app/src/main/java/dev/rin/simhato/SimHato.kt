package dev.rin.simhato

import android.app.Application
import android.content.Context
import dev.rin.simhato.control.Controls
import dev.rin.simhato.data.AppStore
import dev.rin.simhato.data.sourceCall
import dev.rin.simhato.data.startListeners
import dev.rin.simhato.forward.Delivery
import dev.rin.simhato.forward.DispatchQueue
import dev.rin.simhato.forward.EventHost
import dev.rin.simhato.forward.SourceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SimHato : Application(), EventHost.Owner {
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
            store.startListeners(this@SimHato, eventHost, controls::publishStatus)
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
        if (!source.granted(context)) return
        val event = receive() ?: return
        require(event.source.id == sourceId)
        val targets = settings.deliveryTargets(context, event, source)
        if (targets.isEmpty()) return
        val prepared = settings.profile(source).prepare(context, event)
        require(prepared.details.sourceId == sourceId)
        enqueue(Delivery(store.history, prepared, targets), deadline)
    }
}
