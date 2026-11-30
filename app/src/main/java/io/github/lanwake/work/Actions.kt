package io.github.lanwake.work

import android.content.Context
import io.github.lanwake.R
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceStatus
import io.github.lanwake.data.SshCommand
import io.github.lanwake.data.Store
import io.github.lanwake.net.Reachability
import io.github.lanwake.net.Wol
import io.github.lanwake.ssh.Ssh
import io.github.lanwake.ssh.SshResult
import io.github.lanwake.widget.SshWidgetProvider
import io.github.lanwake.widget.WolWidgetProvider
import kotlinx.coroutines.delay

/** Ações reutilizadas pela UI, widgets, plug-in de automação, agendador e monitor. */
object Actions {

    /** Envia o WOL; retorna a mensagem de erro, ou null em caso de sucesso. */
    suspend fun wake(context: Context, device: Device): String? = try {
        Wol.send(context, device)
        null
    } catch (e: Exception) {
        e.message ?: e.javaClass.simpleName
    }

    /** Envia o WOL e, após o atraso configurado, verifica se o dispositivo ligou. */
    suspend fun wakeAndVerify(context: Context, device: Device): String? {
        val error = wake(context, device)
        if (error == null && device.host.isNotBlank()) {
            delay(Store.current.settings.pingDelaySec * 1000L)
            refreshStatus(context, device)
        }
        return error
    }

    suspend fun refreshStatus(context: Context, device: Device): Boolean {
        val online = Reachability.check(device)
        DeviceStatus.set(device.id, online)
        WolWidgetProvider.updateAll(context)
        DeviceControl.notifySurfaces(context)
        return online
    }

    /** Executa o comando SSH e publica o resultado numa notificação. */
    suspend fun runSsh(context: Context, cmd: SshCommand, notify: Boolean = true): SshResult {
        val result = Ssh.run(cmd)
        if (notify) {
            val text = when (result) {
                is SshResult.Success ->
                    if (result.exitCode == 0) context.getString(R.string.ssh_run_ok, cmd.title)
                    else context.getString(R.string.ssh_run_failed, cmd.title, context.getString(R.string.ssh_exit_code, result.exitCode))
                is SshResult.HostKeyChanged -> context.getString(R.string.ssh_host_key_changed_short, result.hostLabel)
                is SshResult.Failure -> context.getString(R.string.ssh_run_failed, cmd.title, describe(context, result))
            }
            Notifier.show(context, context.getString(R.string.app_name), text, alert = result !is SshResult.Success)
        }
        SshWidgetProvider.updateAll(context)
        return result
    }

    fun describe(context: Context, f: SshResult.Failure): String = context.getString(
        when (f.kind) {
            SshResult.Kind.AUTH -> R.string.ssh_err_auth
            SshResult.Kind.UNREACHABLE -> R.string.ssh_err_unreachable
            SshResult.Kind.TIMEOUT -> R.string.ssh_err_timeout
            SshResult.Kind.KEY_MISSING -> R.string.ssh_err_key_missing
            SshResult.Kind.KEY_UNREADABLE -> R.string.ssh_err_key_unreadable
            SshResult.Kind.VAULT -> R.string.ssh_err_vault
            SshResult.Kind.ALREADY_RUNNING -> R.string.ssh_err_running
            SshResult.Kind.UNKNOWN -> R.string.ssh_err_unknown
        }
    ) + (f.detail?.takeIf { f.kind == SshResult.Kind.UNKNOWN }?.let { " ($it)" } ?: "")
}
