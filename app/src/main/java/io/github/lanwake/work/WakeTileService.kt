package io.github.lanwake.work

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.lanwake.R
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceStatus
import io.github.lanwake.data.Store
import io.github.lanwake.ui.MainActivity

/** Bloco das Configurações rápidas: toque liga o dispositivo escolhido nas configurações. */
class WakeTileService : TileService() {

    private fun device(): Device? {
        val s = Store.current
        return Store.device(s.settings.tileDeviceId) ?: s.devices.firstOrNull()
    }

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val d = device()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_w_power)
        if (d == null) {
            tile.label = getString(R.string.app_name)
            tile.state = Tile.STATE_UNAVAILABLE
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(R.string.tile_no_device)
        } else {
            val online = DeviceStatus.status.value[d.id]
            tile.label = d.name
            tile.state = if (online == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = getString(
                    when (online) {
                        true -> R.string.status_on
                        false -> R.string.status_off
                        null -> R.string.tile_tap_to_wake
                    }
                )
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val d = device()
        if (d == null) {
            openApp()
            return
        }
        sendBroadcast(DeviceControl.intent(this, ControlReceiver.ACTION_WAKE, d.id))
        qsTile?.apply {
            if (Build.VERSION.SDK_INT >= 29) subtitle = getString(R.string.tile_sending)
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
