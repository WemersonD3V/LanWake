package io.github.lanwake.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.lanwake.R

enum class PresetOs(@StringRes val label: Int) {
    WINDOWS(R.string.preset_os_windows),
    LINUX(R.string.preset_os_linux),
    MACOS(R.string.preset_os_macos),
    DOCKER(R.string.preset_os_docker),
}

data class SshPreset(
    val os: PresetOs,
    @StringRes val title: Int,
    val command: String,
    @StringRes val note: Int? = null,
)

/**
 * Modelos de comandos. Os comandos rodam sem shell interativo:
 * no Windows o OpenSSH usa o cmd.exe; no Linux/macOS, ações de energia precisam de
 * sudo sem senha (NOPASSWD) para o comando específico, por isso usam `sudo -n`.
 */
val sshPresets = listOf(
    // Windows (OpenSSH Server)
    SshPreset(PresetOs.WINDOWS, R.string.preset_shutdown, "shutdown /s /t 0"),
    SshPreset(PresetOs.WINDOWS, R.string.preset_restart, "shutdown /r /t 0"),
    SshPreset(PresetOs.WINDOWS, R.string.preset_shutdown_1min, "shutdown /s /t 60 /c \"Desligando pelo LanWake\"", R.string.preset_note_cancel),
    SshPreset(PresetOs.WINDOWS, R.string.preset_cancel_shutdown, "shutdown /a"),
    SshPreset(PresetOs.WINDOWS, R.string.preset_hibernate, "shutdown /h", R.string.preset_note_hibernate),
    SshPreset(PresetOs.WINDOWS, R.string.preset_sleep, "rundll32.exe powrprof.dll,SetSuspendState 0,1,0", R.string.preset_note_win_sleep),
    SshPreset(PresetOs.WINDOWS, R.string.preset_restart_uefi, "shutdown /r /fw /t 0", R.string.preset_note_uefi),
    SshPreset(PresetOs.WINDOWS, R.string.preset_uptime, "powershell -NoProfile -Command \"\$u=(Get-Date)-(Get-CimInstance Win32_OperatingSystem).LastBootUpTime; '{0}d {1}h {2}min' -f \$u.Days,\$u.Hours,\$u.Minutes\""),
    SshPreset(PresetOs.WINDOWS, R.string.preset_disk, "powershell -NoProfile -Command \"Get-PSDrive -PSProvider FileSystem | ForEach-Object { '{0}: {1:N0} GB livres de {2:N0} GB' -f \$_.Name,(\$_.Free/1GB),((\$_.Used+\$_.Free)/1GB) }\""),
    SshPreset(PresetOs.WINDOWS, R.string.preset_top_processes, "powershell -NoProfile -Command \"Get-Process | Sort-Object WS -Descending | Select-Object -First 5 | ForEach-Object { '{0}: {1:N0} MB' -f \$_.ProcessName,(\$_.WS/1MB) }\""),
    SshPreset(PresetOs.WINDOWS, R.string.preset_kill_app, "taskkill /IM nome_do_programa.exe /F", R.string.preset_note_edit_name),

    // Linux
    SshPreset(PresetOs.LINUX, R.string.preset_shutdown, "sudo -n /sbin/shutdown -h now", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_restart, "sudo -n /sbin/reboot", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_shutdown_1min, "sudo -n /sbin/shutdown -h +1", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_cancel_shutdown, "sudo -n /sbin/shutdown -c", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_sleep, "sudo -n /usr/bin/systemctl suspend", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_hibernate, "sudo -n /usr/bin/systemctl hibernate", R.string.preset_note_sudo),
    SshPreset(PresetOs.LINUX, R.string.preset_uptime, "uptime -p"),
    SshPreset(PresetOs.LINUX, R.string.preset_disk, "df -h -x tmpfs -x devtmpfs"),
    SshPreset(PresetOs.LINUX, R.string.preset_memory, "free -h"),
    SshPreset(PresetOs.LINUX, R.string.preset_temperature, "cat /sys/class/thermal/thermal_zone0/temp | awk '{printf \"%.1f °C\\n\", \$1/1000}'"),
    SshPreset(PresetOs.LINUX, R.string.preset_restart_service, "sudo -n /usr/bin/systemctl restart nome_do_servico", R.string.preset_note_edit_name),
    SshPreset(PresetOs.LINUX, R.string.preset_update, "sudo -n /usr/bin/apt-get update && sudo -n /usr/bin/apt-get -y upgrade", R.string.preset_note_sudo),

    // macOS
    SshPreset(PresetOs.MACOS, R.string.preset_shutdown, "sudo -n /sbin/shutdown -h now", R.string.preset_note_sudo),
    SshPreset(PresetOs.MACOS, R.string.preset_restart, "sudo -n /sbin/shutdown -r now", R.string.preset_note_sudo),
    SshPreset(PresetOs.MACOS, R.string.preset_sleep, "pmset sleepnow"),
    SshPreset(PresetOs.MACOS, R.string.preset_display_sleep, "pmset displaysleepnow"),
    SshPreset(PresetOs.MACOS, R.string.preset_uptime, "uptime"),
    SshPreset(PresetOs.MACOS, R.string.preset_disk, "df -h /"),
    SshPreset(PresetOs.MACOS, R.string.preset_battery, "pmset -g batt"),

    // Docker (em servidor Linux/NAS)
    SshPreset(PresetOs.DOCKER, R.string.preset_docker_ps, "docker ps --format '{{.Names}}: {{.Status}}'"),
    SshPreset(PresetOs.DOCKER, R.string.preset_docker_restart, "docker restart nome_do_container", R.string.preset_note_edit_name),
    SshPreset(PresetOs.DOCKER, R.string.preset_docker_stop_all, "docker stop \$(docker ps -q)"),
    SshPreset(PresetOs.DOCKER, R.string.preset_docker_prune, "docker system prune -f"),
)

/** Diálogo para escolher um modelo de comando, separado por sistema. */
@Composable
fun SshPresetDialog(onDismiss: () -> Unit, onPick: (SshPreset) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val os = PresetOs.entries[tab]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ssh_presets)) },
        text = {
            Column {
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    PresetOs.entries.forEachIndexed { i, o ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(o.label)) })
                    }
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(sshPresets.filter { it.os == os }) { p ->
                        ListItem(
                            headlineContent = { Text(stringResource(p.title)) },
                            supportingContent = {
                                Column {
                                    Text(p.command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    p.note?.let {
                                        Text(stringResource(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                            },
                            modifier = Modifier.clickable { onPick(p) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
