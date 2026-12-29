package dev.rin.simhato.control

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.rin.simhato.R
import dev.rin.simhato.SimHato
import dev.rin.simhato.data.SettingsFailure
import dev.rin.simhato.forward.QuickAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ForwardTile : TileService() {
    private val app
        get() = application as SimHato

    private var listener: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listener?.cancel()
        listener =
            app.scope.launch(Dispatchers.Main.immediate) {
                app.store.settingsChanges.collect {
                    val summary = app.controls.current()
                    qsTile?.apply {
                        label = getString(R.string.app_name)
                        subtitle = getString(summary.title)
                        state =
                            if (summary.action == QuickAction.STOP) Tile.STATE_ACTIVE
                            else Tile.STATE_INACTIVE
                        contentDescription = "$label · $subtitle"
                        stateDescription = subtitle
                        updateTile()
                    }
                }
            }
    }

    override fun onStopListening() {
        listener?.cancel()
        listener = null
        super.onStopListening()
    }

    override fun onDestroy() {
        listener?.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::toggle) else toggle()
    }

    private fun toggle() {
        app.scope.launch(Dispatchers.Main.immediate) {
            try {
                if (app.controls.quickToggle() == QuickAction.OPEN)
                    startActivityAndCollapse(openApp())
            } catch (e: SettingsFailure) {
                Toast.makeText(app, e.reason, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
