package io.github.lanwake.work

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.lanwake.R
import io.github.lanwake.data.Device
import io.github.lanwake.data.Store
import io.github.lanwake.ssh.SshResult
import io.github.lanwake.widget.DeviceWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ligar e desligar um dispositivo, usado pelo card, widget, bloco rápido e atalhos. */
object DeviceControl {

    fun shutdownCommand(d: Device) = Store.sshCommand(d.shutdownCommandId)

    /** Envia o WOL, avisa com um toast e confere o status depois do atraso configurado. */
    suspend fun wake(context: Context, d: Device, toast: Boolean = true) {
        val error = Actions.wake(context, d)
        if (toast) toast(
            context,
            if (error == null) context.getString(R.string.wake_sent, d.name)
            else context.getString(R.string.err_wol_failed) + ": " + error,
        )
        if (error == null && d.host.isNotBlank()) {
            delay(Store.current.settings.pingDelaySec * 1000L)
            Actions.refreshStatus(context, d)
        }
    }

    /** Executa o comando SSH de desligar. Retorna null quando o dispositivo não tem um. */
    suspend fun shutdown(context: Context, d: Device, toast: Boolean = true): SshResult? {
        val cmd = shutdownCommand(d) ?: return null
        val r = Actions.runSsh(context, cmd, notify = false)
        if (toast) toast(context, describe(context, d, r))
        // Confere o status depois, sem segurar quem chamou
        if (r is SshResult.Success && r.exitCode == 0 && d.host.isNotBlank()) {
            io.github.lanwake.LanWakeApp.scope.launch {
                delay(20_000)
                Actions.refreshStatus(context, d)
            }
        }
        return r
    }

    fun describe(context: Context, d: Device, r: SshResult): String = when (r) {
        is SshResult.Success ->
            if (r.exitCode == 0) context.getString(R.string.shutdown_sent, d.name)
            else context.getString(R.string.shutdown_failed, d.name, context.getString(R.string.ssh_exit_code, r.exitCode))
        is SshResult.HostKeyChanged -> context.getString(R.string.ssh_host_key_changed_short, r.hostLabel)
        is SshResult.Failure -> context.getString(R.string.shutdown_failed, d.name, Actions.describe(context, r))
    }

    private suspend fun toast(context: Context, text: String) = withContext(Dispatchers.Main) {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
    }

    /** Avisa widgets e o bloco rápido que o status mudou. */
    fun notifySurfaces(context: Context) {
        DeviceWidgetProvider.updateAll(context)
        runCatching { TileService.requestListeningState(context, ComponentName(context, WakeTileService::class.java)) }
    }

    fun intent(context: Context, action: String, deviceId: String): Intent =
        Intent(context, ControlReceiver::class.java).setAction(action).putExtra(ControlReceiver.EXTRA_ID, deviceId)
}

/** Recebe pedidos de ligar/desligar vindos do widget, bloco rápido e atalhos. */
class ControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val d = Store.device(intent.getStringExtra(EXTRA_ID)) ?: return
        runAsync {
            when (intent.action) {
                ACTION_WAKE -> DeviceControl.wake(context, d)
                ACTION_SHUTDOWN -> DeviceControl.shutdown(context, d)
                ACTION_REFRESH -> if (d.host.isNotBlank()) Actions.refreshStatus(context, d)
            }
        }
    }

    companion object {
        const val ACTION_WAKE = "io.github.lanwake.action.WAKE"
        const val ACTION_SHUTDOWN = "io.github.lanwake.action.SHUTDOWN"
        const val ACTION_REFRESH = "io.github.lanwake.action.REFRESH"
        const val EXTRA_ID = "device_id"
    }
}

/** Atividade invisível aberta pelos atalhos do ícone: liga o dispositivo e fecha. */
class WakeShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.getStringExtra(ControlReceiver.EXTRA_ID)?.let { id ->
            sendBroadcast(DeviceControl.intent(this, ControlReceiver.ACTION_WAKE, id))
        }
        finish()
    }
}

/** Confirmação aberta pelo botão "Desligar" do widget, para evitar toques acidentais. */
class ShutdownConfirmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = Store.device(intent?.getStringExtra(ControlReceiver.EXTRA_ID))
        val cmd = d?.let { DeviceControl.shutdownCommand(it) }
        if (d == null || cmd == null) { finish(); return }
        android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.shutdown_confirm_title, d.name))
            .setMessage(getString(R.string.shutdown_confirm_message, cmd.command))
            .setPositiveButton(R.string.shutdown_button) { _, _ ->
                sendBroadcast(DeviceControl.intent(this, ControlReceiver.ACTION_SHUTDOWN, d.id))
            }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { finish() }
            .show()
    }
}

/** Atalhos ao segurar o ícone do app ("Ligar PC"). */
object Shortcuts {
    fun update(context: Context) {
        val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
        val list = Store.current.devices.take(max).mapIndexed { i, d ->
            ShortcutInfoCompat.Builder(context, "wake_${d.id}")
                .setShortLabel(context.getString(R.string.shortcut_wake, d.name))
                .setLongLabel(context.getString(R.string.shortcut_wake, d.name))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_power))
                .setRank(i)
                .setIntent(
                    Intent(context, WakeShortcutActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(ControlReceiver.EXTRA_ID, d.id)
                )
                .build()
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, list) }
    }
}
