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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
    data object Devices : Page
    data class Edit(val id: String?, val list: DeviceList) : Page
    data object Settings : Page
}

@Composable
fun LanWakeIosApp() {
    val state by IosStore.state.collectAsState()
    val dark = when (state.theme) {
        IosTheme.SYSTEM -> isSystemInDarkTheme()
        IosTheme.LIGHT -> false
        IosTheme.DARK -> true
    }
    val colors = if (dark) darkColorScheme(primary = Color(0xFFA8C8FF)) else lightColorScheme(primary = Color(0xFF2B5EA7))
    var page by remember { mutableStateOf<Page>(Page.Devices) }
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (val p = page) {
                Page.Devices -> DevicesPage(onEdit = { id, l -> page = Page.Edit(id, l) }, onSettings = { page = Page.Settings })
                is Page.Edit -> EditPage(p.id, p.list, onBack = { page = Page.Devices })
                Page.Settings -> SettingsPage(onBack = { page = Page.Devices })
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
private fun DevicesPage(onEdit: (String?, DeviceList) -> Unit, onSettings: () -> Unit) {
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

    fun wake(d: Device) {
        scope.launch {
            val err = IosNet.wake(d)
            val msg = when {
                err == null -> tr("Wake-on-LAN enviado para ${d.name}", "Wake-on-LAN sent to ${d.name}")
                d.list == DeviceList.LAN && d.broadcast.endsWith(".255") -> tr(
                    "Falhou ($err). O iOS bloqueia broadcast sem permissão da Apple: use o IP do dispositivo no campo de destino, ou a lista WAN.",
                    "Failed ($err). iOS blocks broadcast without an Apple entitlement: use the device IP as target, or the WAN list.",
                )
                else -> tr("Falha ao enviar: $err", "Send failed: $err")
            }
            snackbar.showSnackbar(msg)
            if (err == null && d.host.isNotBlank()) {
                delay(IosStore.state.value.pingDelaySec * 1000L)
                IosStatus.set(d.id, IosNet.isOnline(d))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LanWake") },
                actions = {
                    IconButton(onClick = { refreshAll() }) { Icon(Icons.Filled.Refresh, tr("Atualizar", "Refresh")) }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, tr("Configurações", "Settings")) }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(null, tab) }) { Icon(Icons.Filled.Add, tr("Adicionar", "Add")) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab.ordinal) {
                Tab(tab == DeviceList.LAN, { tab = DeviceList.LAN }, text = { Text("LAN") })
                Tab(tab == DeviceList.WAN, { tab = DeviceList.WAN }, text = { Text("WAN") })
            }
            val devices = state.devices.filter { it.list == tab }
            if (devices.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        tr("Adicione seus dispositivos para começar.", "Add your devices to get started."),
                        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(devices, key = { it.id }) { d ->
                        val online = status[d.id]
                        Card(Modifier.fillMaxWidth().clickable { onEdit(d.id, d.list) }) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Dot(if (d.host.isBlank()) null else online)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(d.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        listOfNotNull(d.mac, d.host.ifBlank { null }).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (d.host.isNotBlank() && online != null) {
                                        Text(if (online) "Online" else "Offline", color = if (online) Online else Offline,
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                FilledTonalButton(onClick = {
                                    if (IosStore.state.value.confirmWake) confirmFor = d else wake(d)
                                }) { Text(tr("Ligar", "Wake")) }
                            }
                        }
                    }
                }
            }
        }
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
private fun EditPage(id: String?, initialList: DeviceList, onBack: () -> Unit) {
    val existing = remember { IosStore.state.value.devices.firstOrNull { it.id == id } }
    val defaultBroadcast = remember { IosNet.wifiBroadcast() ?: "255.255.255.255" }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var mac by remember { mutableStateOf(existing?.mac ?: "") }
    var list by remember { mutableStateOf(existing?.list ?: initialList) }
    var broadcast by remember { mutableStateOf(existing?.broadcast ?: defaultBroadcast) }
    var wolPort by remember { mutableStateOf((existing?.wolPort ?: 9).toString()) }
    var routerHost by remember { mutableStateOf(existing?.routerHost ?: "") }
    var routerPort by remember { mutableStateOf((existing?.routerPort ?: 9).toString()) }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var pingPort by remember { mutableStateOf(existing?.pingPort?.toString() ?: "") }
    var secureOn by remember { mutableStateOf(existing?.secureOn ?: "") }
    var burst by remember { mutableStateOf((existing?.burst ?: 3).toFloat()) }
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
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Voltar", "Back")) } },
                actions = {
                    if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, tr("Excluir", "Delete")) }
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
private fun SettingsPage(onBack: () -> Unit) {
    val state by IosStore.state.collectAsState()
    var delayValue by remember(state.pingDelaySec) { mutableStateOf(state.pingDelaySec.toFloat()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Configurações", "Settings")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Voltar", "Back")) } },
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
                    "LanWake para iOS 1.0.0 — livre e de código aberto (MIT). Esta versão tem dispositivos, Wake-on-LAN e status. " +
                        "SSH, agendador, monitor, widgets e automações existem só na versão Android por enquanto.",
                    "LanWake for iOS 1.0.0 — free and open source (MIT). This version has devices, Wake-on-LAN and status. " +
                        "SSH, scheduler, monitor, widgets and automations are Android-only for now.",
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
