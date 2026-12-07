package io.github.lanwake.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import io.github.lanwake.data.DeviceIcon
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceList
import io.github.lanwake.net.Mac
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

/** Ponto de entrada chamado pelo Swift (MainViewControllerKt.MainViewController()). */
fun MainViewController(): UIViewController = ComposeUIViewController { LanWakeIosApp() }

private val Online = Color(0xFF2E7D32)
private val Offline = Color(0xFFC62828)

private sealed interface Page {
    data object Home : Page
    data class Edit(val id: String?, val list: DeviceList, val prefillHost: String? = null) : Page
    data object Scan : Page
    data class SshEdit(val id: String?) : Page
    data object SshKey : Page
}

@Composable
fun LanWakeIosApp() {
    val state by IosStore.state.collectAsState()
    val dark = when (state.theme) {
        IosTheme.SYSTEM -> isSystemInDarkTheme()
        IosTheme.LIGHT -> false
        IosTheme.DARK -> true
    }
    val colors = if (dark) IosDarkColors else IosLightColors
    var page by remember { mutableStateOf<Page>(Page.Home) }
    var tab by remember { mutableStateOf(0) }
    MaterialTheme(colorScheme = colors, typography = IosTypography, shapes = IosShapes) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (val p = page) {
                Page.Home -> Scaffold(
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                            val itemColors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                            )
                            listOf(
                                Triple(Lucide.Monitor, tr("Dispositivos", "Devices"), 0),
                                Triple(Lucide.Terminal, "SSH", 1),
                                Triple(Lucide.Settings, tr("Ajustes", "Settings"), 2),
                            ).forEach { (ic, label, i) ->
                                NavigationBarItem(
                                    selected = tab == i, onClick = { tab = i }, colors = itemColors,
                                    icon = { Icon(ic, null) }, label = { Text(label) },
                                )
                            }
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { padding ->
                    Box(Modifier.padding(bottom = padding.calculateBottomPadding())) {
                        when (tab) {
                            0 -> DevicesPage(dark, onEdit = { id, l -> page = Page.Edit(id, l) }, onScan = { page = Page.Scan })
                            1 -> SshListPage(dark, onEdit = { page = Page.SshEdit(it) }, onKey = { page = Page.SshKey })
                            else -> SettingsPage(onBack = null)
                        }
                    }
                }
                is Page.Edit -> EditPage(p.id, p.list, p.prefillHost, onBack = { page = Page.Home })
                Page.Scan -> ScanPage(dark, onBack = { page = Page.Home }, onAdd = { ip -> page = Page.Edit(null, DeviceList.LAN, ip) })
                is Page.SshEdit -> SshEditPage(p.id, onBack = { page = Page.Home }, onKey = { page = Page.SshKey })
                Page.SshKey -> SshKeyPage(onBack = { page = Page.Home })
            }
        }
    }
}

@Composable
private fun Dot(online: Boolean?) {
    Box(
        Modifier.size(12.dp).clip(CircleShape).background(
            when (online) { true -> Online; false -> Offline; null -> MaterialTheme.colorScheme.outline }
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicesPage(dark: Boolean, onEdit: (String?, DeviceList) -> Unit, onScan: () -> Unit) {
    val state by IosStore.state.collectAsState()
    val status by IosStatus.status.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableStateOf(DeviceList.LAN) }
    var confirmFor by remember { mutableStateOf<Device?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            IosStore.state.value.devices.filter { it.host.isNotBlank() }
                .map { d -> launch { IosStatus.set(d.id, IosNet.isOnline(d)) } }
                .forEach { it.join() }
            refreshing = false
        }
    }
    LaunchedEffect(Unit) { refreshAll() }

    var busy by remember { mutableStateOf(setOf<String>()) }
    var shuttingDown by remember { mutableStateOf(setOf<String>()) }
    var shutdownFor by remember { mutableStateOf<Device?>(null) }
    fun shutdown(d: Device) {
        val cmd = IosStore.state.value.sshCommands.firstOrNull { it.id == d.shutdownCommandId } ?: return
        val bridge = IosBridges.ssh ?: return
        scope.launch {
            shuttingDown = shuttingDown + d.id
            val r = bridge.runCommand(cmd)
            shuttingDown = shuttingDown - d.id
            snackbar.showSnackbar(sshResultMessage(cmd, r, shutdownOf = d.name))
        }
    }
    fun wake(d: Device) {
        scope.launch {
            busy = busy + d.id
            val err = IosNet.wake(d)
            val msg = when {
                err == null -> tr("Wake-on-LAN enviado para ${d.name}", "Wake-on-LAN sent to ${d.name}")
                d.list == DeviceList.LAN && d.broadcast.endsWith(".255") -> tr(
                    "Falhou ($err). O iOS bloqueia broadcast sem permissão da Apple: use o IP do dispositivo no campo de destino, ou a lista WAN.",
                    "Failed ($err). iOS blocks broadcast without an Apple entitlement: use the device IP as target, or the WAN list.",
                )
                else -> tr("Falha ao enviar: $err", "Send failed: $err")
            }
            launch { snackbar.showSnackbar(msg) }
            if (err == null && d.host.isNotBlank()) {
                delay(IosStore.state.value.pingDelaySec * 1000L)
                IosStatus.set(d.id, IosNet.isOnline(d))
            }
            busy = busy - d.id
        }
    }

    val devices = state.devices.filter { it.list == tab }
    val withStatus = devices.filter { it.host.isNotBlank() }
    val onlineCount = withStatus.count { status[it.id] == true }
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(null, tab) },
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
            // Topo em gradiente
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(brandGradient(dark))
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LanWake", style = MaterialTheme.typography.headlineMedium, color = Color.White, modifier = Modifier.weight(1f))
                    IconButton(onClick = { refreshAll() }) {
                        if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Lucide.RefreshCw, tr("Atualizar", "Refresh"), tint = Color.White)
                    }
                    IconButton(onClick = onScan) { Icon(Lucide.Radar, tr("Varredura da rede", "Network scan"), tint = Color.White) }
                }
                Row(
                    Modifier.padding(top = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.weight(1f).background(Color.White.copy(alpha = 0.18f), CircleShape).padding(4.dp)) {
                        DeviceList.entries.forEach { l ->
                            val sel = l == tab
                            Box(
                                Modifier.weight(1f).clip(CircleShape)
                                    .background(if (sel) Color.White else Color.Transparent)
                                    .clickable { tab = l }.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(l.name, style = MaterialTheme.typography.labelLarge, color = if (sel) BrandPurple else Color.White)
                            }
                        }
                    }
                    if (withStatus.isNotEmpty()) {
                        Row(
                            Modifier.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).background(if (onlineCount > 0) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.5f), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                tr("$onlineCount de ${withStatus.size} ligados", "$onlineCount of ${withStatus.size} on"),
                                style = MaterialTheme.typography.labelLarge, color = Color.White,
                            )
                        }
                    }
                }
            }
            if (devices.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(112.dp).background(brandGradient(dark), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Lucide.Power, null, Modifier.size(56.dp), tint = Color.White)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(tr("Nada por aqui ainda", "Nothing here yet"), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Adicione seus dispositivos para começar.", "Add your devices to get started."),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(devices, key = { it.id }) { d ->
                        IosDeviceCard(
                            d = d,
                            online = if (d.host.isBlank()) null else status[d.id],
                            sending = d.id in busy,
                            dark = dark,
                            onEdit = { onEdit(d.id, d.list) },
                            onWake = { if (IosStore.state.value.confirmWake) confirmFor = d else wake(d) },
                            canShutdown = IosBridges.ssh != null && state.sshCommands.any { it.id == d.shutdownCommandId },
                            shuttingDown = d.id in shuttingDown,
                            onShutdown = { shutdownFor = d },
                        )
                    }
                }
            }
        }
    }

    shutdownFor?.let { d ->
        val cmd = state.sshCommands.firstOrNull { it.id == d.shutdownCommandId }
        AlertDialog(
            onDismissRequest = { shutdownFor = null },
            title = { Text(tr("Desligar ${d.name}?", "Shut down ${d.name}?")) },
            text = { Text(tr("Isso executa o comando SSH “${cmd?.command ?: ""}”.", "This runs the SSH command “${cmd?.command ?: ""}”.")) },
            confirmButton = { TextButton(onClick = { shutdownFor = null; shutdown(d) }) { Text(tr("Desligar", "Shut down")) } },
            dismissButton = { TextButton(onClick = { shutdownFor = null }) { Text(tr("Cancelar", "Cancel")) } },
        )
    }

    confirmFor?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmFor = null },
            title = { Text(tr("Ligar o dispositivo?", "Wake the device?")) },
            text = { Text(tr("Enviar um pacote Wake-on-LAN para ${d.name}?", "Send a Wake-on-LAN packet to ${d.name}?")) },
            confirmButton = { TextButton(onClick = { confirmFor = null; wake(d) }) { Text(tr("Ligar", "Wake")) } },
            dismissButton = { TextButton(onClick = { confirmFor = null }) { Text(tr("Cancelar", "Cancel")) } },
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, error: String? = null, number: Boolean = false, placeholder: String? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        isError = error != null, supportingText = error?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun String.port(): Int? = toIntOrNull()?.takeIf { it in 1..65535 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPage(id: String?, initialList: DeviceList, prefillHost: String?, onBack: () -> Unit) {
    val existing = remember { IosStore.state.value.devices.firstOrNull { it.id == id } }
    val defaultBroadcast = remember { IosNet.wifiBroadcast() ?: "255.255.255.255" }
    var name by remember { mutableStateOf(existing?.name ?: prefillHost ?: "") }
    var mac by remember { mutableStateOf(existing?.mac ?: "") }
    var list by remember { mutableStateOf(existing?.list ?: initialList) }
    var broadcast by remember { mutableStateOf(existing?.broadcast ?: defaultBroadcast) }
    var wolPort by remember { mutableStateOf((existing?.wolPort ?: 9).toString()) }
    var routerHost by remember { mutableStateOf(existing?.routerHost ?: "") }
    var routerPort by remember { mutableStateOf((existing?.routerPort ?: 9).toString()) }
    var host by remember { mutableStateOf(existing?.host ?: prefillHost ?: "") }
    var pingPort by remember { mutableStateOf(existing?.pingPort?.toString() ?: "") }
    var secureOn by remember { mutableStateOf(existing?.secureOn ?: "") }
    var burst by remember { mutableStateOf((existing?.burst ?: 3).toFloat()) }
    var colorIdx by remember { mutableStateOf(existing?.let { deviceColorIndex(it) } ?: (IosStore.state.value.devices.size % DevicePalette.size)) }
    var icon by remember { mutableStateOf(existing?.icon ?: DeviceIcon.PC) }
    var shutdownId by remember { mutableStateOf(existing?.shutdownCommandId) }
    var showErrors by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    val req = tr("Campo obrigatório", "Required")
    val badPort = tr("Porta entre 1 e 65535", "Port between 1 and 65535")
    val badMac = tr("MAC inválido (ex.: 00:11:22:33:44:55)", "Invalid MAC (e.g. 00:11:22:33:44:55)")
    val errs = mapOf(
        "name" to if (name.isBlank()) req else null,
        "mac" to if (Mac.parse(mac) == null) badMac else null,
        "wolPort" to if (list == DeviceList.LAN && wolPort.port() == null) badPort else null,
        "routerHost" to if (list == DeviceList.WAN && routerHost.isBlank()) req else null,
        "routerPort" to if (list == DeviceList.WAN && routerPort.port() == null) badPort else null,
        "pingPort" to if (pingPort.isNotBlank() && pingPort.port() == null) badPort else null,
        "secureOn" to if (secureOn.isNotBlank() && Mac.parse(secureOn) == null) badMac else null,
    )
    fun e(k: String) = if (showErrors) errs[k] else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) tr("Adicionar dispositivo", "Add device") else tr("Editar dispositivo", "Edit device")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Lucide.ArrowLeft, tr("Voltar", "Back")) } },
                actions = {
                    if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, tr("Excluir", "Delete")) }
                    TextButton(onClick = {
                        showErrors = true
                        if (errs.values.any { it != null }) return@TextButton
                        val d = (existing ?: Device(name = "", mac = "")).copy(
                            name = name.trim(), mac = Mac.format(mac)!!, list = list,
                            broadcast = broadcast.trim().ifBlank { "255.255.255.255" }, wolPort = wolPort.port() ?: 9,
                            routerHost = routerHost.trim(), routerPort = routerPort.port() ?: 9,
                            host = host.trim(), pingPort = pingPort.port(),
                            secureOn = secureOn.takeIf { it.isNotBlank() }?.let { Mac.format(it) } ?: "",
                            burst = burst.toInt(),
                            color = colorIdx,
                            icon = icon,
                            shutdownCommandId = shutdownId,
                        )
                        IosStore.update { s ->
                            if (existing == null) s.copy(devices = s.devices + d)
                            else s.copy(devices = s.devices.map { if (it.id == d.id) d else it })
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
            AppearancePicker(name, colorIdx, { colorIdx = it }, icon, { icon = it })
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(list == DeviceList.LAN, { list = DeviceList.LAN }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("LAN") }
                SegmentedButton(list == DeviceList.WAN, { list = DeviceList.WAN }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("WAN") }
            }
            Field(name, { name = it }, tr("Nome", "Name"), e("name"))
            Field(mac, { mac = it }, tr("Endereço MAC", "MAC address"), e("mac"), placeholder = "00:11:22:33:44:55")
            if (list == DeviceList.LAN) {
                Field(broadcast, { broadcast = it }, tr("Destino (broadcast ou IP do dispositivo)", "Target (broadcast or device IP)"), placeholder = defaultBroadcast)
                Text(
                    tr(
                        "No iOS, broadcast exige permissão especial da Apple. Se falhar, use o IP fixo do dispositivo aqui.",
                        "On iOS, broadcast needs a special Apple entitlement. If it fails, use the device's fixed IP here.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Field(wolPort, { wolPort = it }, tr("Porta WOL", "WOL port"), e("wolPort"), number = true)
            } else {
                Field(routerHost, { routerHost = it }, tr("Endereço do roteador", "Router address"), e("routerHost"), placeholder = tr("Hostname ou IP", "Hostname or IP"))
                Field(routerPort, { routerPort = it }, tr("Porta do roteador", "Router port"), e("routerPort"), number = true)
            }
            Field(host, { host = it }, tr("IP ou hostname (status)", "IP or hostname (status)"), placeholder = "192.168.1.10")
            Field(pingPort, { pingPort = it }, tr("Porta do ping (opcional)", "Ping port (optional)"), e("pingPort"), number = true)
            Field(secureOn, { secureOn = it }, tr("Senha SecureOn (opcional)", "SecureOn password (optional)"), e("secureOn"))
            Text(tr("Desligar pelo SSH", "Shut down via SSH"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            ShutdownCommandPicker(host, shutdownId) { shutdownId = it }
            Text(tr("Pacotes por comando: ${burst.toInt()}", "Packets per wake: ${burst.toInt()}"))
            Slider(value = burst, onValueChange = { burst = it }, valueRange = 1f..10f, steps = 8)
        }
    }

    if (askDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(tr("Excluir ${existing.name}?", "Delete ${existing.name}?")) },
            confirmButton = {
                TextButton(onClick = {
                    IosStore.update { s -> s.copy(devices = s.devices.filter { it.id != existing.id }) }
                    askDelete = false; onBack()
                }) { Text(tr("Excluir", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(tr("Cancelar", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(onBack: (() -> Unit)?) {
    val state by IosStore.state.collectAsState()
    var delayValue by remember(state.pingDelaySec) { mutableStateOf(state.pingDelaySec.toFloat()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Configurações", "Settings")) },
                navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Lucide.ArrowLeft, tr("Voltar", "Back")) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Text(tr("Tema", "Theme"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            IosTheme.entries.forEach { t ->
                ListItem(
                    headlineContent = {
                        Text(when (t) {
                            IosTheme.SYSTEM -> tr("Sistema", "System")
                            IosTheme.LIGHT -> tr("Claro", "Light")
                            IosTheme.DARK -> tr("Escuro", "Dark")
                        })
                    },
                    leadingContent = { RadioButton(selected = state.theme == t, onClick = null) },
                    modifier = Modifier.clickable { IosStore.update { it.copy(theme = t) } },
                )
            }
            ListItem(
                headlineContent = { Text(tr("Confirmar antes de ligar", "Confirm before waking")) },
                trailingContent = { Switch(state.confirmWake, { on -> IosStore.update { it.copy(confirmWake = on) } }) },
            )
            ListItem(
                headlineContent = { Text(tr("Atraso do ping: ${delayValue.toInt()} s", "Ping delay: ${delayValue.toInt()} s")) },
                supportingContent = {
                    Slider(
                        value = delayValue, onValueChange = { delayValue = it }, valueRange = 5f..80f,
                        onValueChangeFinished = { IosStore.update { it.copy(pingDelaySec = delayValue.toInt()) } },
                    )
                },
            )
            Text(tr("Sobre", "About"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            Text(
                tr(
                    "LanWake para iOS 1.1.0 — livre e de código aberto (MIT). Tem dispositivos, Wake-on-LAN, status, varredura da rede e comandos SSH. " +
                        "Agendador, monitor, widgets e automações existem só na versão Android por enquanto.",
                    "LanWake for iOS 1.1.0 — free and open source (MIT). It has devices, Wake-on-LAN, status, network scan and SSH commands. " +
                        "Scheduler, monitor, widgets and automations are Android-only for now.",
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
