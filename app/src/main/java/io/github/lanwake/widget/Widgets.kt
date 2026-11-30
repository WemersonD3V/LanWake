package io.github.lanwake.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.lanwake.LanWakeApp
import io.github.lanwake.R
import io.github.lanwake.data.DeviceStatus
import io.github.lanwake.data.Store
import io.github.lanwake.ssh.SshResult
import io.github.lanwake.ui.LanWakeTheme
import io.github.lanwake.ui.PickerScreen
import io.github.lanwake.work.Actions
import io.github.lanwake.work.ControlReceiver
import io.github.lanwake.work.DeviceControl
import io.github.lanwake.data.DeviceIcon
import io.github.lanwake.ui.deviceColorIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val COLOR_ONLINE = 0xFF2E7D32.toInt()
private const val COLOR_OFFLINE = 0xFFC62828.toInt()
private const val COLOR_UNKNOWN = 0xFF9E9E9E.toInt()

private suspend fun toast(context: Context, text: String) = withContext(Dispatchers.Main) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

class WolWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        Store.update { it.copy(wolWidgets = it.wolWidgets - ids.toSet()) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_WAKE) return
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val device = Store.device(Store.current.wolWidgets[widgetId]) ?: return
        LanWakeApp.scope.launch {
            val error = Actions.wake(context, device)
            toast(
                context,
                if (error == null) context.getString(R.string.wake_sent, device.name)
                else context.getString(R.string.err_wol_failed) + ": " + error,
            )
            if (error == null && device.host.isNotBlank()) {
                kotlinx.coroutines.delay(Store.current.settings.pingDelaySec * 1000L)
                Actions.refreshStatus(context, device)
            }
        }
    }

    companion object {
        const val ACTION_WAKE = "io.github.lanwake.action.WIDGET_WAKE"

        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            m.getAppWidgetIds(ComponentName(context, WolWidgetProvider::class.java)).forEach { render(context, m, it) }
        }

        fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val device = Store.device(Store.current.wolWidgets[widgetId])
            val views = RemoteViews(context.packageName, R.layout.widget_item)
            views.setImageViewResource(R.id.widget_icon, R.drawable.ic_dot)
            views.setTextViewText(R.id.widget_title, device?.name ?: context.getString(R.string.widget_pick_device))
            val color = when (device?.let { DeviceStatus.status.value[it.id] }) {
                true -> COLOR_ONLINE
                false -> COLOR_OFFLINE
                null -> COLOR_UNKNOWN
            }
            views.setInt(R.id.widget_icon, "setColorFilter", color)
            val intent = Intent(context, WolWidgetProvider::class.java)
                .setAction(ACTION_WAKE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getBroadcast(context, widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class SshWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        Store.update { it.copy(sshWidgets = it.sshWidgets - ids.toSet()) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_RUN) return
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val cmd = Store.sshCommand(Store.current.sshWidgets[widgetId]) ?: return
        LanWakeApp.scope.launch {
            toast(context, context.getString(R.string.ssh_running, cmd.title))
            val r = Actions.runSsh(context, cmd)
            if (r is SshResult.Success && r.exitCode == 0) toast(context, context.getString(R.string.ssh_run_ok, cmd.title))
        }
    }

    companion object {
        const val ACTION_RUN = "io.github.lanwake.action.WIDGET_SSH"

        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            m.getAppWidgetIds(ComponentName(context, SshWidgetProvider::class.java)).forEach { render(context, m, it) }
        }

        fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val cmd = Store.sshCommand(Store.current.sshWidgets[widgetId])
            val views = RemoteViews(context.packageName, R.layout.widget_item)
            views.setImageViewResource(R.id.widget_icon, R.drawable.ic_terminal)
            views.setTextViewText(R.id.widget_title, cmd?.title ?: context.getString(R.string.widget_pick_ssh))
            val intent = Intent(context, SshWidgetProvider::class.java)
                .setAction(ACTION_RUN)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getBroadcast(context, widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}

abstract class BaseWidgetConfigureActivity : ComponentActivity() {
    protected var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    abstract fun titleRes(): Int
    abstract fun emptyRes(): Int
    abstract fun items(): List<Pair<String, String>>
    abstract fun bind(itemId: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContent {
            LanWakeTheme {
                PickerScreen(
                    title = getString(titleRes()),
                    empty = getString(emptyRes()),
                    items = items(),
                    onBack = { finish() },
                ) { id ->
                    bind(id)
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                }
            }
        }
    }
}

class WolWidgetConfigureActivity : BaseWidgetConfigureActivity() {
    override fun titleRes() = R.string.widget_pick_device
    override fun emptyRes() = R.string.no_devices
    override fun items() = Store.current.devices.map { it.id to it.name }
    override fun bind(itemId: String) {
        Store.update { it.copy(wolWidgets = it.wolWidgets + (widgetId to itemId)) }
        WolWidgetProvider.render(this, AppWidgetManager.getInstance(this), widgetId)
    }
}

class SshWidgetConfigureActivity : BaseWidgetConfigureActivity() {
    override fun titleRes() = R.string.widget_pick_ssh
    override fun emptyRes() = R.string.ssh_empty
    override fun items() = Store.current.sshCommands.map { it.id to it.title }
    override fun bind(itemId: String) {
        Store.update { it.copy(sshWidgets = it.sshWidgets + (widgetId to itemId)) }
        SshWidgetProvider.render(this, AppWidgetManager.getInstance(this), widgetId)
    }
}

/** Widget grande: cor e ícone do dispositivo, status e botões Ligar/Desligar. */
class DeviceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        // Atualiza o status ao adicionar o widget e a cada 30 min (updatePeriodMillis)
        ids.toList().mapNotNull { Store.device(Store.current.deviceWidgets[it]) }.distinctBy { it.id }
            .filter { it.host.isNotBlank() }
            .forEach { d -> context.sendBroadcast(DeviceControl.intent(context, ControlReceiver.ACTION_REFRESH, d.id)) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        Store.update { it.copy(deviceWidgets = it.deviceWidgets - ids.toSet()) }
    }

    companion object {
        private val ICONS = mapOf(
            DeviceIcon.PC to R.drawable.ic_w_pc,
            DeviceIcon.LAPTOP to R.drawable.ic_w_laptop,
            DeviceIcon.SERVER to R.drawable.ic_w_server,
            DeviceIcon.NAS to R.drawable.ic_w_nas,
            DeviceIcon.TV to R.drawable.ic_w_tv,
            DeviceIcon.CONSOLE to R.drawable.ic_w_console,
            DeviceIcon.RASPBERRY to R.drawable.ic_w_raspberry,
            DeviceIcon.OTHER to R.drawable.ic_w_other,
        )
        private val BACKGROUNDS = intArrayOf(
            R.drawable.widget_dev_bg_0, R.drawable.widget_dev_bg_1, R.drawable.widget_dev_bg_2, R.drawable.widget_dev_bg_3,
            R.drawable.widget_dev_bg_4, R.drawable.widget_dev_bg_5, R.drawable.widget_dev_bg_6, R.drawable.widget_dev_bg_7,
        )

        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            m.getAppWidgetIds(ComponentName(context, DeviceWidgetProvider::class.java)).forEach { render(context, m, it) }
        }

        private fun pending(context: Context, widgetId: Int, slot: Int, intent: Intent) =
            PendingIntent.getBroadcast(
                context, widgetId * 10 + slot, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val d = Store.device(Store.current.deviceWidgets[widgetId])
            val v = RemoteViews(context.packageName, R.layout.widget_device)
            if (d == null) {
                v.setTextViewText(R.id.wd_name, context.getString(R.string.widget_pick_device))
                v.setTextViewText(R.id.wd_status, "")
                v.setViewVisibility(R.id.wd_shutdown, android.view.View.GONE)
                v.setViewVisibility(R.id.wd_wake, android.view.View.GONE)
                v.setViewVisibility(R.id.wd_refresh, android.view.View.GONE)
                // Sem dispositivo: tocar abre a escolha (alguns launchers não abrem a configuração ao fixar)
                val pick = Intent(context, DeviceWidgetConfigureActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .setData(android.net.Uri.parse("lanwake-widget://" + widgetId))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                v.setOnClickPendingIntent(
                    R.id.wd_root,
                    PendingIntent.getActivity(context, widgetId * 10 + 5, pick, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
                manager.updateAppWidget(widgetId, v)
                return
            }
            v.setViewVisibility(R.id.wd_wake, android.view.View.VISIBLE)
            v.setInt(R.id.wd_root, "setBackgroundResource", BACKGROUNDS[deviceColorIndex(d)])
            v.setImageViewResource(R.id.wd_icon, ICONS.getValue(d.icon))
            v.setTextViewText(R.id.wd_name, d.name)
            val online = if (d.host.isBlank()) null else DeviceStatus.status.value[d.id]
            v.setTextViewText(
                R.id.wd_status,
                when (online) {
                    true -> "● " + context.getString(R.string.status_on)
                    false -> "○ " + context.getString(R.string.status_off)
                    null -> if (d.host.isBlank()) d.mac else context.getString(R.string.widget_status_unknown)
                },
            )
            val hasShutdown = DeviceControl.shutdownCommand(d) != null
            v.setViewVisibility(R.id.wd_shutdown, if (hasShutdown) android.view.View.VISIBLE else android.view.View.GONE)
            v.setViewVisibility(R.id.wd_refresh, if (d.host.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)

            v.setOnClickPendingIntent(R.id.wd_wake, pending(context, widgetId, 1, DeviceControl.intent(context, ControlReceiver.ACTION_WAKE, d.id)))
            v.setOnClickPendingIntent(
                R.id.wd_shutdown,
                PendingIntent.getActivity(
                    context, widgetId * 10 + 2,
                    Intent(context, io.github.lanwake.work.ShutdownConfirmActivity::class.java)
                        .putExtra(ControlReceiver.EXTRA_ID, d.id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            v.setOnClickPendingIntent(R.id.wd_refresh, pending(context, widgetId, 3, DeviceControl.intent(context, ControlReceiver.ACTION_REFRESH, d.id)))
            v.setOnClickPendingIntent(
                R.id.wd_header,
                PendingIntent.getActivity(
                    context, widgetId * 10 + 4,
                    Intent(context, io.github.lanwake.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            manager.updateAppWidget(widgetId, v)
        }
    }
}

class DeviceWidgetConfigureActivity : BaseWidgetConfigureActivity() {
    override fun titleRes() = R.string.widget_pick_device
    override fun emptyRes() = R.string.no_devices
    override fun items() = Store.current.devices.map { it.id to it.name }
    override fun bind(itemId: String) {
        Store.update { it.copy(deviceWidgets = it.deviceWidgets + (widgetId to itemId)) }
        DeviceWidgetProvider.render(this, AppWidgetManager.getInstance(this), widgetId)
        sendBroadcast(DeviceControl.intent(this, ControlReceiver.ACTION_REFRESH, itemId))
    }
}
