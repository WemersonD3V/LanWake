package io.github.lanwake.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import platform.UIKit.UIPasteboard

// ---------------------------------------------------------------------------
// Utilidades
// ---------------------------------------------------------------------------

internal fun copyToClipboard(text: String) {
    UIPasteboard.generalPasteboard.string = text
}

private val TerminalBg = Color(0xFF0D1117)
private val TerminalFg = Color(0xFFB8F5C9)
private val TerminalDim = Color(0xFF7D8590)

/** Mensagem curta para o resultado de um comando (snackbar). */
internal fun sshResultMessage(cmd: IosSshCommand, r: SshRunResult, shutdownOf: String? = null): String = when {
    r.hostKeyChanged -> tr(
        "A chave do servidor ${hostLabel(cmd)} mudou. Abra o comando na aba SSH para confirmar.",
        "The server key for ${hostLabel(cmd)} changed. Open the command in the SSH tab to confirm.",
    )
    r.authFailed -> tr("Usuário, senha ou chave recusados por ${cmd.host}.", "User, password or key rejected by ${cmd.host}.")
    !r.ok -> tr("Não foi possível conectar: ${r.error ?: "erro desconhecido"}", "Could not connect: ${r.error ?: "unknown error"}")
    r.exitCode != 0 -> tr("${cmd.title}: código de saída ${r.exitCode}", "${cmd.title}: exit code ${r.exitCode}")
    shutdownOf != null -> tr("Comando de desligar enviado para $shutdownOf", "Shutdown command sent to $shutdownOf")
    else -> tr("${cmd.title}: concluído", "${cmd.title}: done")
}

/** Ícone e cor do card conforme o tipo de comando. */
private fun commandLook(command: String): Pair<ImageVector, Color> {
    val c = command.lowercase()
    val power = listOf("shutdown", "reboot", "poweroff", "suspend", "hibernate", "sleepnow", "setsuspendstate").any { it in c }
    val color = when {
        "docker" in c -> DevicePalette[3]
        "pmset" in c -> DevicePalette[2]
        listOf("powershell", "shutdown /", "taskkill", "rundll32", ".exe").any { it in c } -> DevicePalette[7]
        else -> DevicePalette[0]
    }
    return (if (power) Lucide.Power else Lucide.Terminal) to color
}

@Composable
private fun IconTile(icon: ImageVector, color: Color, size: androidx.compose.ui.unit.Dp = 44.dp) {
    Box(
        Modifier.size(size).background(deviceGradient(color), RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.52f), tint = Color.White) }
}

@Composable
private fun TerminalDialog(cmd: IosSshCommand, r: SshRunResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(cmd.title) },
        text = {
            Column(Modifier.fillMaxWidth().background(TerminalBg, RoundedCornerShape(16.dp)).padding(14.dp)) {
                Text(
                    "${cmd.username}@${cmd.host} \$ ${cmd.command}",
                    fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    color = TerminalDim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(
                        r.output, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        color = TerminalFg, modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    )
                }
                if (r.exitCode != 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("código de saída ${r.exitCode}", "exit code ${r.exitCode}"),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF7B72),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        dismissButton = { TextButton(onClick = { copyToClipboard(r.output) }) { Text(tr("Copiar", "Copy")) } },
    )
}

@Composable
private fun HostKeyDialog(cmd: IosSshCommand, received: String?, onTrust: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("A chave do servidor mudou", "Server key changed")) },
        text = {
            Text(
                tr(
                    "${hostLabel(cmd)} apresentou uma chave diferente da confiada antes.\n\nRecebida: ${received ?: "?"}\n\nSó continue se você reinstalou o servidor SSH ou trocou de computador.",
                    "${hostLabel(cmd)} presented a different key than the trusted one.\n\nReceived: ${received ?: "?"}\n\nOnly continue if you reinstalled the SSH server or changed computers.",
                )
            )
        },
        confirmButton = { TextButton(onClick = { onDismiss(); onTrust() }) { Text(tr("Confiar na nova chave", "Trust new key")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar", "Cancel")) } },
    )
}

// ---------------------------------------------------------------------------
// Lista de comandos SSH
// ---------------------------------------------------------------------------

@Composable
internal fun SshListPage(dark: Boolean, onEdit: (String?) -> Unit, onKey: () -> Unit) {
    val state by IosStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var running by remember { mutableStateOf(setOf<String>()) }
    var output by remember { mutableStateOf<Pair<IosSshCommand, SshRunResult>?>(null) }
    var hostKey by remember { mutableStateOf<Pair<IosSshCommand, SshRunResult>?>(null) }
    val bridge = IosBridges.ssh

    fun run(cmd: IosSshCommand, trust: Boolean = false) {
        if (bridge == null || cmd.id in running) return
        scope.launch {
            running = running + cmd.id
            val r = bridge.runCommand(cmd, trustNew = trust)
            running = running - cmd.id
            when {
                r.hostKeyChanged -> hostKey = cmd to r
                r.ok && r.output.isNotBlank() -> output = cmd to r
                else -> snackbar.showSnackbar(sshResultMessage(cmd, r))
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(null) },
                icon = { Icon(Lucide.Plus, null) },
                text = { Text(tr("Adicionar", "Add")) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(brandGradient(dark))
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Comandos SSH", "SSH commands"), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(tr("Desligue e controle seus PCs", "Shut down and control your PCs"),
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                }
                IconButton(onClick = onKey) { Icon(Lucide.KeyRound, tr("Chave SSH", "SSH key"), tint = Color.White) }
            }
            if (bridge == null) {
                Text(
                    tr("O SSH não está disponível nesta compilação.", "SSH is not available in this build."),
                    Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.sshCommands.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IconTile(Lucide.Terminal, DevicePalette[6], 96.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(tr("Nenhum comando ainda", "No commands yet"), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr(
                            "Crie um comando para desligar, reiniciar ou consultar seu PC. Há modelos prontos para Windows, Linux, macOS e Docker.",
                            "Create a command to shut down, restart or query your PC. There are ready-made templates for Windows, Linux, macOS and Docker.",
                        ),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.sshCommands, key = { it.id }) { c ->
                        val (icon, color) = commandLook(c.command)
                        Surface(
                            onClick = { onEdit(c.id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shadowElevation = if (dark) 0.dp else 1.dp,
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(icon, color)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${c.username}@${c.host}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        c.command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.16f))
                                        .clickable(enabled = bridge != null && c.id !in running) { run(c) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (c.id in running) CircularProgressIndicator(Modifier.size(20.dp), color = color, strokeWidth = 2.dp)
                                    else Icon(Lucide.Play, tr("Executar", "Run"), tint = color, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    output?.let { (cmd, r) -> TerminalDialog(cmd, r) { output = null } }
    hostKey?.let { (cmd, r) -> HostKeyDialog(cmd, r.fingerprint, onTrust = { run(cmd, trust = true) }, onDismiss = { hostKey = null }) }
}

// ---------------------------------------------------------------------------
// Edição de comando SSH
// ---------------------------------------------------------------------------

private class Preset(val os: Int, val title: String, val command: String, val note: String? = null)

private val presetTabs = listOf("Windows", "Linux", "macOS", "Docker")

private val presets: List<Preset>
    get() {
        val sudo = tr("Precisa de sudo sem senha (NOPASSWD) para este comando.", "Needs passwordless sudo (NOPASSWD) for this command.")
        val edit = tr("Troque o nome antes de salvar.", "Change the name before saving.")
        return listOf(
            Preset(0, tr("Desligar", "Shut down"), "shutdown /s /t 0"),
            Preset(0, tr("Reiniciar", "Restart"), "shutdown /r /t 0"),
            Preset(0, tr("Desligar em 1 minuto", "Shut down in 1 minute"), "shutdown /s /t 60 /c \"Desligando pelo LanWake\""),
            Preset(0, tr("Cancelar desligamento", "Cancel shutdown"), "shutdown /a"),
            Preset(0, tr("Hibernar", "Hibernate"), "shutdown /h", tr("A hibernação precisa estar ativada (powercfg /h on).", "Hibernation must be enabled (powercfg /h on).")),
            Preset(0, tr("Suspender", "Sleep"), "rundll32.exe powrprof.dll,SetSuspendState 0,1,0"),
            Preset(0, tr("Tempo ligado", "Uptime"), "powershell -NoProfile -Command \"\$u=(Get-Date)-(Get-CimInstance Win32_OperatingSystem).LastBootUpTime; '{0}d {1}h {2}min' -f \$u.Days,\$u.Hours,\$u.Minutes\""),
            Preset(0, tr("Espaço em disco", "Disk space"), "powershell -NoProfile -Command \"Get-PSDrive -PSProvider FileSystem | ForEach-Object { '{0}: {1:N0} GB livres de {2:N0} GB' -f \$_.Name,(\$_.Free/1GB),((\$_.Used+\$_.Free)/1GB) }\""),
            Preset(0, tr("Fechar programa", "Close program"), "taskkill /IM nome_do_programa.exe /F", edit),
            Preset(1, tr("Desligar", "Shut down"), "sudo -n /sbin/shutdown -h now", sudo),
            Preset(1, tr("Reiniciar", "Restart"), "sudo -n /sbin/reboot", sudo),
            Preset(1, tr("Suspender", "Sleep"), "sudo -n /usr/bin/systemctl suspend", sudo),
            Preset(1, tr("Tempo ligado", "Uptime"), "uptime -p"),
            Preset(1, tr("Espaço em disco", "Disk space"), "df -h -x tmpfs -x devtmpfs"),
            Preset(1, tr("Memória", "Memory"), "free -h"),
            Preset(2, tr("Desligar", "Shut down"), "sudo -n /sbin/shutdown -h now", sudo),
            Preset(2, tr("Reiniciar", "Restart"), "sudo -n /sbin/shutdown -r now", sudo),
            Preset(2, tr("Suspender", "Sleep"), "pmset sleepnow"),
            Preset(2, tr("Tempo ligado", "Uptime"), "uptime"),
            Preset(3, tr("Containers rodando", "Running containers"), "docker ps --format '{{.Names}}: {{.Status}}'"),
            Preset(3, tr("Reiniciar container", "Restart container"), "docker restart nome_do_container", edit),
            Preset(3, tr("Limpar o Docker", "Clean up Docker"), "docker system prune -f"),
        )
    }

@Composable
private fun PresetDialog(onDismiss: () -> Unit, onPick: (Preset) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Modelos de comando", "Command templates")) },
        text = {
            Column {
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    presetTabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(presets.filter { it.os == tab }) { p ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 10.dp)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall)
                            Text(p.command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            p.note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar", "Cancel")) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SshEditPage(id: String?, onBack: () -> Unit, onKey: () -> Unit) {
    val existing = remember { IosStore.state.value.sshCommands.firstOrNull { it.id == id } }
    val bridge = IosBridges.ssh
    val scope = rememberCoroutineScope()
    val suggestedHost = remember { IosStore.state.value.devices.firstOrNull { it.host.isNotBlank() }?.host ?: "" }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: suggestedHost) }
    var port by remember { mutableStateOf((existing?.port ?: 22).toString()) }
    var user by remember { mutableStateOf(existing?.username ?: "") }
    var useKey by remember { mutableStateOf(existing?.useKey ?: (bridge?.publicKey() != null)) }
    var password by remember { mutableStateOf("") }
    var command by remember { mutableStateOf(existing?.command ?: "") }
    var showErrors by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var hostKey by remember { mutableStateOf<Pair<IosSshCommand, SshRunResult>?>(null) }
    val hasSavedPassword = remember { existing != null && bridge?.hasPassword(existing.id) == true }
    val cmdId = remember { existing?.id ?: io.github.lanwake.data.newId() }

    val req = tr("Campo obrigatório", "Required")
    val errs = mapOf(
        "title" to if (title.isBlank()) req else null,
        "host" to if (host.isBlank()) req else null,
        "port" to if (port.port() == null) tr("Porta entre 1 e 65535", "Port between 1 and 65535") else null,
        "user" to if (user.isBlank()) req else null,
        "password" to if (!useKey && password.isBlank() && !hasSavedPassword) req else null,
        "command" to if (command.isBlank()) req else null,
    )
    fun e(k: String) = if (showErrors) errs[k] else null

    fun current() = IosSshCommand(
        id = cmdId, title = title.trim(), host = host.trim(), port = port.port() ?: 22,
        username = user.trim(), useKey = useKey, command = command.trim(),
    )
    fun storeSecret() {
        if (!useKey && password.isNotBlank()) bridge?.savePassword(cmdId, password)
        if (useKey) bridge?.deletePassword(cmdId)
    }
    fun test(trust: Boolean = false) {
        val b = bridge ?: return
        showErrors = true
        if (listOf("host", "port", "user", "password").any { errs[it] != null }) return
        storeSecret()
        val cmd = current()
        testing = true; testResult = null
        scope.launch {
            val r = b.runCommand(cmd, command = "echo LanWake", trustNew = trust)
            testing = false
            if (r.hostKeyChanged) hostKey = cmd to r
            else testResult = if (r.ok) tr("Conexão bem-sucedida ✓", "Connection successful ✓") else sshResultMessage(cmd, r)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) tr("Novo comando", "New command") else tr("Editar comando", "Edit command")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Lucide.ArrowLeft, tr("Voltar", "Back")) } },
                actions = {
                    if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, tr("Excluir", "Delete")) }
                    TextButton(onClick = {
                        showErrors = true
                        if (errs.values.any { it != null }) return@TextButton
                        storeSecret()
                        val c = current()
                        IosStore.update { s ->
                            if (existing == null) s.copy(sshCommands = s.sshCommands + c)
                            else s.copy(sshCommands = s.sshCommands.map { if (it.id == c.id) c else it })
                        }
                        onBack()
                    }) { Text(tr("Salvar", "Save")) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { showPresets = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Lucide.List, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Escolher um modelo", "Pick a template"))
            }
            SshField(title, { title = it }, tr("Título", "Title"), e("title"))
            SshField(command, { command = it }, tr("Comando", "Command"), e("command"), mono = true, singleLine = false)
            SshField(host, { host = it }, tr("IP ou hostname", "IP or hostname"), e("host"))
            SshField(port, { port = it }, tr("Porta", "Port"), e("port"), number = true)
            SshField(user, { user = it }, tr("Usuário", "User"), e("user"))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!useKey, { useKey = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr("Senha", "Password")) }
                SegmentedButton(useKey, { useKey = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr("Chave do app", "App key")) }
            }
            if (useKey) {
                val pub = bridge?.publicKey()
                Text(
                    if (pub == null) tr("O app ainda não tem chave. Gere uma e autorize no PC.", "The app has no key yet. Generate one and authorize it on the PC.")
                    else tr("Usa a chave Ed25519 do app. Ela precisa estar autorizada no PC.", "Uses the app's Ed25519 key. It must be authorized on the PC."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onKey) {
                    Icon(Lucide.KeyRound, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Ver / gerar chave do app", "View / generate app key"))
                }
            } else {
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(if (hasSavedPassword) tr("Senha (deixe vazio para manter)", "Password (leave empty to keep)") else tr("Senha", "Password")) },
                    singleLine = true, isError = e("password") != null,
                    supportingText = e("password")?.let { { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                tr(
                    "Senhas e a chave ficam no Keychain do iPhone. No Windows, os comandos rodam no cmd.exe; no Linux/macOS, use caminhos completos e sudo sem senha.",
                    "Passwords and the key are stored in the iPhone Keychain. On Windows commands run in cmd.exe; on Linux/macOS use full paths and passwordless sudo.",
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { test() }, enabled = !testing && bridge != null) { Text(tr("Testar conexão", "Test connection")) }
                if (testing) CircularProgressIndicator(Modifier.padding(start = 16.dp).size(24.dp))
            }
            testResult?.let { Text(it) }
        }
    }

    if (showPresets) PresetDialog(onDismiss = { showPresets = false }) { p ->
        showPresets = false
        command = p.command
        if (title.isBlank()) title = p.title
    }
    hostKey?.let { (_, r) -> HostKeyDialog(current(), r.fingerprint, onTrust = { test(trust = true) }, onDismiss = { hostKey = null }) }
    if (askDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(tr("Excluir ${existing.title}?", "Delete ${existing.title}?")) },
            confirmButton = {
                TextButton(onClick = {
                    bridge?.deletePassword(existing.id)
                    IosStore.update { s ->
                        s.copy(
                            sshCommands = s.sshCommands.filter { it.id != existing.id },
                            devices = s.devices.map { if (it.shutdownCommandId == existing.id) it.copy(shutdownCommandId = null) else it },
                        )
                    }
                    askDelete = false; onBack()
                }) { Text(tr("Excluir", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(tr("Cancelar", "Cancel")) } },
        )
    }
}

@Composable
private fun SshField(
    value: String, onChange: (String) -> Unit, label: String, error: String?,
    number: Boolean = false, mono: Boolean = false, singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = singleLine, minLines = if (singleLine) 1 else 2,
        isError = error != null, supportingText = error?.let { { Text(it) } },
        textStyle = if (mono) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun String.port(): Int? = toIntOrNull()?.takeIf { it in 1..65535 }

// ---------------------------------------------------------------------------
// Chave do app
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SshKeyPage(onBack: () -> Unit) {
    val bridge = IosBridges.ssh
    var pub by remember { mutableStateOf(bridge?.publicKey()) }
    var askReplace by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Chave SSH do app", "App SSH key")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Lucide.ArrowLeft, tr("Voltar", "Back")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(Lucide.KeyRound, DevicePalette[2], 64.dp)
            Text(
                tr(
                    "Com uma chave, o iPhone entra no PC sem senha. A chave privada fica só no Keychain deste iPhone.",
                    "With a key, the iPhone logs into the PC without a password. The private key stays only in this iPhone's Keychain.",
                ),
            )
            if (bridge == null) {
                Text(tr("Indisponível nesta compilação.", "Not available in this build."), color = MaterialTheme.colorScheme.error)
                return@Column
            }
            val key = pub
            if (key == null) {
                Button(onClick = { pub = bridge.generateKey() }) { Text(tr("Gerar chave Ed25519", "Generate Ed25519 key")) }
            } else {
                Text(tr("Chave pública", "Public key"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                SelectionContainer {
                    Text(
                        key, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)).padding(12.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { copyToClipboard(key); copied = true }) {
                        Icon(Lucide.Copy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (copied) tr("Copiada ✓", "Copied ✓") else tr("Copiar", "Copy"))
                    }
                    OutlinedButton(onClick = { askReplace = true }) { Text(tr("Gerar outra", "Generate new")) }
                }
                Text(tr("Como autorizar no PC", "How to authorize on the PC"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    tr(
                        "Windows (usuário administrador): cole a chave numa linha nova de C:\\ProgramData\\ssh\\administrators_authorized_keys.\n" +
                            "Windows (usuário comum): em C:\\Users\\SEU_USUARIO\\.ssh\\authorized_keys.\n" +
                            "Linux/macOS: em ~/.ssh/authorized_keys.",
                        "Windows (administrator user): paste the key on a new line of C:\\ProgramData\\ssh\\administrators_authorized_keys.\n" +
                            "Windows (standard user): in C:\\Users\\YOUR_USER\\.ssh\\authorized_keys.\n" +
                            "Linux/macOS: in ~/.ssh/authorized_keys.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    if (askReplace) {
        AlertDialog(
            onDismissRequest = { askReplace = false },
            title = { Text(tr("Gerar outra chave?", "Generate a new key?")) },
            text = { Text(tr("A chave atual deixa de funcionar e você precisará autorizar a nova no PC.", "The current key stops working and you will need to authorize the new one on the PC.")) },
            confirmButton = { TextButton(onClick = { askReplace = false; pub = bridge?.generateKey(); copied = false }) { Text(tr("Gerar", "Generate")) } },
            dismissButton = { TextButton(onClick = { askReplace = false }) { Text(tr("Cancelar", "Cancel")) } },
        )
    }
}

// ---------------------------------------------------------------------------
// Comando de desligar na edição do dispositivo
// ---------------------------------------------------------------------------

@Composable
internal fun ShutdownCommandPicker(host: String, selected: String?, onPick: (String?) -> Unit) {
    val state by IosStore.state.collectAsState()
    val commands = state.sshCommands.sortedByDescending { host.isNotBlank() && it.host == host.trim() }
    if (commands.isEmpty()) {
        Text(
            tr("Crie primeiro um comando na aba SSH (ex.: shutdown /s /t 0).", "First create a command in the SSH tab (e.g. shutdown /s /t 0)."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    var open by remember { mutableStateOf(false) }
    val current = commands.firstOrNull { it.id == selected }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Lucide.PowerOff, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(current?.title ?: tr("Nenhum", "None"), Modifier.weight(1f))
            Icon(Lucide.ChevronRight, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(tr("Nenhum", "None")) }, onClick = { open = false; onPick(null) })
            commands.forEach { c ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(c.title)
                            Text("${c.username}@${c.host} · ${c.command}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    onClick = { open = false; onPick(c.id) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Varredura da rede
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScanPage(dark: Boolean, onBack: () -> Unit, onAdd: (String) -> Unit) {
    val state by IosStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val subnet = remember { IosNet.wifiSubnet() }
    val hits = remember { mutableStateListOf<String>() }
    var job by remember { mutableStateOf<Job?>(null) }
    var started by remember { mutableStateOf(false) }
    val scanning = job != null
    val known = state.devices.map { it.host.trim() }.toSet()

    fun start() {
        val sn = subnet ?: return
        hits.clear(); started = true
        job = scope.launch {
            val gate = Semaphore(24)
            sn.hosts.map { addr ->
                launch {
                    gate.withPermit {
                        val ok = withContext(Dispatchers.IO) { IosNet.probe(addr) }
                        if (ok) {
                            val ip = IosNet.addrToString(addr)
                            if (ip !in hits) hits.add(ip)
                        }
                    }
                }
            }.forEach { it.join() }
            job = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Varredura da rede", "Network scan")) },
                navigationIcon = { IconButton(onClick = { job?.cancel(); onBack() }) { Icon(Lucide.ArrowLeft, tr("Voltar", "Back")) } },
            )
        },
    ) { padding ->
        if (subnet == null) {
            Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(tr("Conecte o iPhone ao Wi-Fi para procurar dispositivos.", "Connect the iPhone to Wi-Fi to find devices."), textAlign = TextAlign.Center)
            }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(132.dp).clip(CircleShape).background(brandGradient(dark))
                            .then(if (scanning) Modifier.border(4.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape) else Modifier)
                            .clickable { if (scanning) { job?.cancel(); job = null } else start() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (scanning) CircularProgressIndicator(Modifier.size(64.dp), color = Color.White, strokeWidth = 3.dp)
                        else Icon(Lucide.Radar, null, Modifier.size(56.dp), tint = Color.White)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when { scanning -> tr("Parar varredura", "Stop scan"); started -> tr("Varrer novamente", "Scan again"); else -> tr("Iniciar varredura", "Start scan") },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        when {
                            scanning -> tr("Procurando… ${hits.size} encontrados", "Searching… ${hits.size} found")
                            started -> tr("${hits.size} aparelhos encontrados", "${hits.size} devices found")
                            else -> tr("Rede ${subnet.network}/${subnet.prefix}", "Network ${subnet.network}/${subnet.prefix}")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("O iOS não mostra o MAC dos aparelhos; digite-o ao cadastrar.", "iOS does not reveal device MACs; type it when adding."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp), textAlign = TextAlign.Center,
                    )
                }
            }
            items(hits.sortedBy { ip -> ip.split(".").fold(0L) { a, p -> a * 256 + (p.toLongOrNull() ?: 0) } }, key = { it }) { ip ->
                val already = ip in known
                val color = DevicePalette[(ip.substringAfterLast('.').toIntOrNull() ?: 0) % DevicePalette.size]
                Surface(
                    onClick = { onAdd(ip) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(if (ip.endsWith(".1")) Lucide.Server else Lucide.Monitor, color)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(ip, style = MaterialTheme.typography.titleMedium)
                            if (ip.endsWith(".1")) Text(tr("Provavelmente o roteador", "Probably your router"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (already) Text(tr("✓ Já cadastrado", "✓ Already added"), style = MaterialTheme.typography.labelMedium, color = OnlineGreen)
                        }
                        Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Lucide.Plus, tr("Adicionar", "Add"), tint = color)
                        }
                    }
                }
            }
        }
    }
}
