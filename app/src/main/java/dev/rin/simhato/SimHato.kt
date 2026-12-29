package dev.rin.simhato

import android.app.Application
import dev.rin.simhato.control.Controls
import dev.rin.simhato.data.AppStore
import dev.rin.simhato.forward.DispatchQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SimHato : Application() {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val store by lazy { AppStore(this) }
    internal val controls by lazy { Controls(this) }
    internal val queue by lazy { DispatchQueue(this) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { store.open() }
    }
}
