package io.github.lanwake.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.KeyType
import io.github.lanwake.data.SshCommand
import io.github.lanwake.data.SshKey
import io.github.lanwake.data.Store
import io.github.lanwake.security.SecretBox
import io.github.lanwake.ssh.Ssh
import io.github.lanwake.ssh.SshKeys
import io.github.lanwake.ssh.SshResult
import io.github.lanwake.widget.SshWidgetProvider
import io.github.lanwake.work.Actions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun copyToClipboard(context: Context, text: String, toast: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ssh", text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}

private fun describeResult(context: Context, cmd: SshCommand, r: SshResult): String = when (r) {
    is SshResult.Success ->
        if (r.exitCode == 0) context.getString(R.string.ssh_run_ok, cmd.title) + (r.output.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: "")
        else context.getString(R.string.ssh_run_failed, cmd.title, context.getString(R.string.ssh_exit_code, r.exitCode)) +
            (r.output.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: "")
    is SshResult.HostKeyChanged -> context.getString(R.string.ssh_host_key_changed_short, r.hostLabel)
    is SshResult.Failure -> context.getString(R.string.ssh_run_failed, cmd.title, Actions.describe(context, r))
}

@Composable
fun SshCommandsScreen(nav: Navigator) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val running = remember { mutableStateListOf<String>() }
    var hostKeyChange by remember { mutableStateOf<Pair<SshCommand, SshResult.HostKeyChanged>?>(null) }
    var output by remember { mutableStateOf<Pair<SshCommand, SshResult.Success>?>(null) }

    fun run(cmd: SshCommand, trust: Boolean = false) {
        if (cmd.id in running) return
        running.add(cmd.id)
        scope.launch {
            val r = Ssh.run(cmd, trustNewHostKey = trust)
            running.remove(cmd.id)
            when {
                r is SshResult.HostKeyChanged -> hostKeyChange = cmd to r
                // Comandos de consulta (uptime, disco...) mostram a saída numa janela
                r is SshResult.Success && r.output.isNotBlank() -> output = cmd to r
                else -> snackbar.showSnackbar(describeResult(context, cmd, r))
            }
        }
    }

    SubScreen(
        title = stringResource(R.string.ssh_commands_title),
        onBack = { nav.back() },
        actions = { TextButton(onClick = { nav.go(Screen.SshKeys) }) { Text(stringResource(R.string.ssh_manage_keys)) } },
        fab = {
            FloatingActionButton(onClick = { nav.go(Screen.SshCommandEdit(null)) }) {
                Icon(Lucide.Plus, stringResource(R.string.ssh_add_command))
            }
        },
        snackbar = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (state.sshCommands.isEmpty()) EmptyState(stringResource(R.string.ssh_empty))
            else LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
                items(state.sshCommands, key = { it.id }) { c ->
                    val keyMissing = c.keyId != null && state.sshKeys.none { it.id == c.keyId }
                    val (icon, color) = commandLook(c.command)
                    ListCard(onClick = { nav.go(Screen.SshCommandEdit(c.id)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconTile(icon, color, 44.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${c.username}@${c.host}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    c.command,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                                if (keyMissing) Text(stringResource(R.string.ssh_needs_attention), color = MaterialTheme.colorScheme.error)
                            }
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (keyMissing) MaterialTheme.colorScheme.surfaceContainerHighest else color.copy(alpha = 0.16f))
                                    .clickable(enabled = !keyMissing && c.id !in running) { run(c) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (c.id in running) CircularProgressIndicator(Modifier.size(20.dp), color = color, strokeWidth = 2.dp)
                                else Icon(Lucide.Play, stringResource(R.string.ssh_run), tint = color, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    output?.let { (cmd, r) ->
        AlertDialog(
            onDismissRequest = { output = null },
            title = { Text(cmd.title) },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(TerminalBg, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Text(
                        "${cmd.username}@${cmd.host} \$ ${cmd.command}",
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        color = TerminalDim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            r.output, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                            color = TerminalFg,
                            modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        )
                    }
                    if (r.exitCode != 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.ssh_exit_code, r.exitCode),
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF7B72),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { output = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = {
                TextButton(onClick = { copyToClipboard(context, r.output, context.getString(R.string.ssh_output_copied)) }) {
                    Text(stringResource(R.string.ssh_copy_output))
                }
            },
        )
    }

    hostKeyChange?.let { (cmd, r) ->
        ConfirmDialog(
            title = stringResource(R.string.ssh_host_key_changed_title),
            text = stringResource(R.string.ssh_host_key_changed_message, r.hostLabel, r.expected, r.received),
            confirm = stringResource(R.string.ssh_host_key_accept),
            onConfirm = { run(cmd, trust = true) },
            onDismiss = { hostKeyChange = null },
        )
    }
}

private val TerminalBg = Color(0xFF0D1117)
private val TerminalFg = Color(0xFFB8F5C9)
private val TerminalDim = Color(0xFF7D8590)

/** Ícone e cor do card conforme o tipo de comando (energia, Windows, Docker, macOS, Linux). */
private fun commandLook(command: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> {
    val c = command.lowercase()
    val power = listOf("shutdown", "reboot", "poweroff", "suspend", "hibernate", "sleepnow", "setsuspendstate").any { it in c }
    val color = when {
        "docker" in c -> Tint.Cyan
        "pmset" in c -> Tint.Pink
        listOf("powershell", "shutdown /", "taskkill", "rundll32", ".exe").any { it in c } -> Tint.Blue
        else -> Tint.Orange
    }
    return (if (power) Lucide.Power else Lucide.Terminal) to color
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SshCommandEditScreen(nav: Navigator, id: String?) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val existing = remember { Store.sshCommand(id) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 22).toString()) }
    var user by remember { mutableStateOf(existing?.username ?: "") }
    var keyId by remember { mutableStateOf(existing?.keyId) }
    var password by remember { mutableStateOf("") }
    var command by remember { mutableStateOf(existing?.command ?: "") }
    var authMenu by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }

    val required = stringResource(R.string.error_required)
    val badPort = stringResource(R.string.error_port)
    val badHost = stringResource(R.string.ssh_err_invalid_host)
    val titleErr = if (title.isBlank()) required else null
    val hostErr = if (host.isBlank()) required else if (host.contains(' ')) badHost else null
    val portErr = if (port.toPortOrNull() == null) badPort else null
    val userErr = if (user.isBlank()) required else null
    val cmdErr = if (command.isBlank()) required else null
    val pwErr = if (keyId == null && password.isBlank() && existing?.encPassword == null) required else null
    val valid = listOf(titleErr, hostErr, portErr, userErr, cmdErr, pwErr).all { it == null }
    fun err(e: String?) = if (showErrors) e else null

    fun build(): SshCommand {
        val encPw = when {
            keyId != null -> null
            password.isNotBlank() -> SecretBox.encrypt(password)
            else -> existing?.encPassword
        }
        return (existing ?: SshCommand(title = "", host = "", username = "", command = "")).copy(
            title = title.trim(), host = host.trim(), port = port.toPortOrNull() ?: 22,
            username = user.trim(), keyId = keyId, encPassword = encPw, command = command.trim(),
        )
    }

    SubScreen(
        title = stringResource(if (existing == null) R.string.ssh_add_command else R.string.ssh_edit_command),
        onBack = { nav.back() },
        actions = {
            if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, stringResource(R.string.delete)) }
            TextButton(onClick = {
                showErrors = true
                if (!valid) return@TextButton
                val c = build()
                Store.update { st ->
                    if (existing == null) st.copy(sshCommands = st.sshCommands + c)
                    else st.copy(sshCommands = st.sshCommands.map { if (it.id == c.id) c else it })
                }
                SshWidgetProvider.updateAll(context)
                nav.back()
            }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        FormColumn(padding) {
            TextInput(title, { title = it }, stringResource(R.string.ssh_title_label), error = err(titleErr))
            TextInput(host, { host = it }, stringResource(R.string.ssh_host_label), error = err(hostErr))
            TextInput(port, { port = it }, stringResource(R.string.ssh_port_label), number = true, error = err(portErr))
            TextInput(user, { user = it }, stringResource(R.string.ssh_user_label), error = err(userErr))
            ExposedDropdownMenuBox(expanded = authMenu, onExpandedChange = { authMenu = it }) {
                OutlinedTextField(
                    value = state.sshKeys.firstOrNull { it.id == keyId }?.name ?: stringResource(R.string.ssh_password_auth),
                    onValueChange = {}, readOnly = true,
                    label = { Text(stringResource(R.string.ssh_auth_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(authMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = authMenu, onDismissRequest = { authMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.ssh_password_auth)) }, onClick = { keyId = null; authMenu = false })
                    state.sshKeys.forEach { k ->
                        DropdownMenuItem(text = { Text(k.name) }, onClick = { keyId = k.id; authMenu = false })
                    }
                }
            }
            if (keyId == null) {
                PasswordInput(password, { password = it }, stringResource(R.string.ssh_password_label), error = err(pwErr))
                if (existing?.encPassword != null) InfoText(stringResource(R.string.ssh_password_keep_hint))
            }
            TextInput(
                command, { command = it }, stringResource(R.string.ssh_command_label),
                singleLine = false, minLines = 3, error = err(cmdErr),
            )
            OutlinedButton(onClick = { showPresets = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Lucide.List, null)
                Text(stringResource(R.string.ssh_presets_button), Modifier.padding(start = 8.dp))
            }
            InfoText(stringResource(R.string.ssh_info))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !testing, onClick = {
                    showErrors = true
                    if (listOf(hostErr, portErr, userErr, pwErr).any { it != null }) return@OutlinedButton
                    testing = true; testResult = null
                    scope.launch {
                        val c = build().copy(command = "true")
                        val r = Ssh.run(c, trustNewHostKey = true, testOnly = true)
                        testResult = when (r) {
                            is SshResult.Success -> context.getString(R.string.ssh_connection_ok)
                            is SshResult.Failure -> context.getString(R.string.ssh_connection_failed, Actions.describe(context, r))
                            is SshResult.HostKeyChanged -> context.getString(R.string.ssh_host_key_changed_short, r.hostLabel)
                        }
                        testing = false
                    }
                }) { Text(stringResource(R.string.ssh_test_connection)) }
                if (testing) CircularProgressIndicator(Modifier.padding(start = 12.dp))
            }
            testResult?.let { Text(it) }
        }
    }

    if (showPresets) {
        SshPresetDialog(onDismiss = { showPresets = false }) { p ->
            command = p.command
            if (title.isBlank()) title = context.getString(p.title)
            showPresets = false
        }
    }

    if (askDelete && existing != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_title, existing.title),
            text = existing.command,
            confirm = stringResource(R.string.delete),
            onConfirm = {
                Store.update { st ->
                    st.copy(
                        sshCommands = st.sshCommands.filter { it.id != existing.id },
                        sshWidgets = st.sshWidgets.filterValues { it != existing.id },
                    )
                }
                SshWidgetProvider.updateAll(context)
                nav.back()
            },
            onDismiss = { askDelete = false },
        )
    }
}

@Composable
fun SshKeysScreen(nav: Navigator) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val copied = stringResource(R.string.ssh_key_copied)
    SubScreen(
        title = stringResource(R.string.ssh_keys_title),
        onBack = { nav.back() },
        fab = {
            FloatingActionButton(onClick = { nav.go(Screen.SshKeyEdit(null)) }) {
                Icon(Lucide.Plus, stringResource(R.string.ssh_add_key))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (state.sshKeys.isEmpty()) EmptyState(stringResource(R.string.ssh_keys_empty), stringResource(R.string.ssh_keys_empty_hint))
            else LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
                items(state.sshKeys, key = { it.id }) { k ->
                    ListCard(onClick = { nav.go(Screen.SshKeyEdit(k.id)) }) {
                        ListItem(
                            leadingContent = { IconTile(Lucide.KeyRound, Tint.Pink, 44.dp) },
                            headlineContent = { Text(k.name, style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text(k.type.name) },
                            trailingContent = {
                                IconButton(onClick = { copyToClipboard(context, k.publicKey, copied) }) {
                                    Icon(Lucide.Copy, stringResource(R.string.ssh_key_copy))
                                }
                            },
                            colors = TransparentListColors,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SshKeyEditScreen(nav: Navigator, id: String?) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val existing = remember { Store.sshKey(id) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var importMode by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(KeyType.ECDSA) }
    var bits by remember { mutableStateOf(256) }
    var pasted by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    val required = stringResource(R.string.error_required)
    val duplicate = stringResource(R.string.ssh_err_duplicate_alias)
    val needPass = stringResource(R.string.ssh_err_key_passphrase)
    val wrongPass = stringResource(R.string.ssh_err_key_passphrase_wrong)
    val invalid = stringResource(R.string.ssh_err_key_invalid)
    val copied = stringResource(R.string.ssh_key_copied)

    fun save() {
        error = when {
            name.isBlank() -> required
            state.sshKeys.any { it.name.equals(name.trim(), true) && it.id != existing?.id } -> duplicate
            else -> null
        }
        if (error != null) return
        if (existing != null) {
            Store.update { st -> st.copy(sshKeys = st.sshKeys.map { if (it.id == existing.id) it.copy(name = name.trim()) else it }) }
            nav.back(); return
        }
        working = true
        scope.launch {
            val result: Result<SshKey> = withContext(Dispatchers.Default) {
                runCatching {
                    if (importMode) {
                        when (val r = SshKeys.inspect(pasted, passphrase.ifBlank { null }, name.trim())) {
                            is SshKeys.ImportResult.Ok -> SshKey(
                                name = name.trim(), type = r.type, publicKey = r.publicKey,
                                encPrivateKey = SecretBox.encrypt(pasted.trim()),
                                encPassphrase = passphrase.ifBlank { null }?.let { SecretBox.encrypt(it) },
                            )
                            SshKeys.ImportResult.NeedsPassphrase -> error(needPass)
                            SshKeys.ImportResult.WrongPassphrase -> error(wrongPass)
                            is SshKeys.ImportResult.Invalid -> error(invalid.format(r.reason ?: "?"))
                        }
                    } else {
                        val g = SshKeys.generate(type, bits, name.trim())
                        SshKey(name = name.trim(), type = type, publicKey = g.publicKey, encPrivateKey = SecretBox.encrypt(g.privateKey))
                    }
                }
            }
            working = false
            result.onSuccess { k ->
                Store.update { st -> st.copy(sshKeys = st.sshKeys + k) }
                nav.back()
                nav.go(Screen.SshKeyEdit(k.id))
            }.onFailure { error = it.message }
        }
    }

    SubScreen(
        title = stringResource(if (existing == null) R.string.ssh_add_key else R.string.ssh_edit_key),
        onBack = { nav.back() },
        actions = {
            if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, stringResource(R.string.delete)) }
            TextButton(onClick = { save() }, enabled = !working) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        FormColumn(padding) {
            TextInput(name, { name = it }, stringResource(R.string.ssh_key_alias))
            if (existing == null) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!importMode, { importMode = false }, SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text(stringResource(R.string.ssh_key_generate))
                    }
                    SegmentedButton(importMode, { importMode = true }, SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text(stringResource(R.string.ssh_key_import))
                    }
                }
                if (!importMode) {
                    Text(stringResource(R.string.ssh_key_type), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(type == KeyType.ECDSA, { type = KeyType.ECDSA; bits = 256 }, { Text("ECDSA") })
                        FilterChip(type == KeyType.RSA, { type = KeyType.RSA; bits = 3072 }, { Text("RSA") })
                    }
                    Text(stringResource(R.string.ssh_key_size), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (if (type == KeyType.RSA) listOf(2048, 3072, 4096) else listOf(256, 384, 521)).forEach { b ->
                            FilterChip(bits == b, { bits = b }, { Text("$b") })
                        }
                    }
                } else {
                    TextInput(pasted, { pasted = it }, stringResource(R.string.ssh_key_paste), singleLine = false, minLines = 5)
                    PasswordInput(passphrase, { passphrase = it }, stringResource(R.string.ssh_key_passphrase))
                    InfoText(stringResource(R.string.ssh_key_remember_hint))
                }
            } else {
                Text(stringResource(R.string.ssh_public_key), style = MaterialTheme.typography.labelLarge)
                Card(Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Text(existing.publicKey, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp))
                    }
                }
                OutlinedButton(onClick = { copyToClipboard(context, existing.publicKey, copied) }) {
                    Icon(Lucide.Copy, null)
                    Text(stringResource(R.string.ssh_key_copy), Modifier.padding(start = 8.dp))
                }
                InfoText(stringResource(R.string.ssh_key_authorized_hint))
            }
            if (working) CircularProgressIndicator()
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (askDelete && existing != null) {
        val users = state.sshCommands.filter { it.keyId == existing.id }
        ConfirmDialog(
            title = stringResource(if (users.isEmpty()) R.string.delete_title else R.string.ssh_key_delete_in_use_title, existing.name),
            text = if (users.isEmpty()) existing.type.name
            else stringResource(R.string.ssh_key_delete_in_use_message, users.joinToString { it.title }),
            confirm = stringResource(R.string.delete),
            onConfirm = {
                Store.update { st -> st.copy(sshKeys = st.sshKeys.filter { it.id != existing.id }) }
                nav.back()
            },
            onDismiss = { askDelete = false },
        )
    }
}
