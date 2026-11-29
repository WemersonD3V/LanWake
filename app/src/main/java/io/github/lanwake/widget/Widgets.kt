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
