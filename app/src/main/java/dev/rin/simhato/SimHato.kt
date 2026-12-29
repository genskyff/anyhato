package dev.rin.simhato

import android.app.Application
import dev.rin.simhato.control.Controls
import dev.rin.simhato.data.AppStore
import dev.rin.simhato.forward.Delivery
import dev.rin.simhato.forward.DispatchQueue
import dev.rin.simhato.forward.EventHost
import dev.rin.simhato.forward.SourceEvent
import dev.rin.simhato.forward.sources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SimHato : Application(), EventHost {
    override val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val store by lazy { AppStore(this) }
    internal val controls by lazy { Controls(this) }
    internal val queue by lazy { DispatchQueue(this) }

    override suspend fun submit(deadline: Long, receive: () -> SourceEvent?) {
        val settings = store.settings()
        if (!settings.enabled || !settings.agreed) return
        val event = receive() ?: return
        val targets = settings.deliveryTargets(event)
        if (targets.isEmpty()) return
        val profile = sources.getValue(event.source)(settings)
        val prepared = profile.prepare(this, event)
        queue.enqueue(Delivery(store.history, prepared, targets), deadline)
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { store.open() }
    }
}
