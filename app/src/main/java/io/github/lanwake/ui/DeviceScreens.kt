package io.github.lanwake.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceList
import io.github.lanwake.data.DeviceStatus
import io.github.lanwake.data.Store
import io.github.lanwake.net.Mac
import io.github.lanwake.net.NetInfo
import io.github.lanwake.net.NetworkScanner
import io.github.lanwake.net.ScanHit
import io.github.lanwake.widget.WolWidgetProvider
import io.github.lanwake.work.Actions
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesTab(nav: Navigator, modifier: Modifier) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val status by DeviceStatus.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableStateOf(DeviceList.LAN) }
    var confirmFor by remember { mutableStateOf<Device?>(null) }
    var lanWarningFor by remember { mutableStateOf<Device?>(null) }
    var deleteFor by remember { mutableStateOf<Device?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            Store.current.devices.filter { it.host.isNotBlank() }
                .map { d -> launch { Actions.refreshStatus(context, d) } }
                .forEach { it.join() }
            refreshing = false
        }
    }
    LaunchedEffect(Unit) { refreshAll() }

    val sentMsg = stringResource(R.string.wake_sent)
    val failMsg = stringResource(R.string.err_wol_failed)
    fun doWake(d: Device) {
        scope.launch {
            val err = Actions.wake(context, d)
            snackbar.showSnackbar(if (err == null) sentMsg.format(d.name) else "$failMsg: $err")
            if (err == null && d.host.isNotBlank()) {
                kotlinx.coroutines.delay(Store.current.settings.pingDelaySec * 1000L)
                Actions.refreshStatus(context, d)
            }
        }
    }
    fun requestWake(d: Device) {
        val vpnOk = d.viaVpn && NetInfo.isVpnActive(context)
        when {
            d.list == DeviceList.LAN && !NetInfo.isOnLan(context) && !vpnOk -> lanWarningFor = d
            Store.current.settings.confirmWake -> confirmFor = d
            else -> doWake(d)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { refreshAll() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
                    IconButton(onClick = { nav.go(Screen.Scan) }) { Icon(Icons.Filled.Radar, stringResource(R.string.scan)) }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.go(Screen.DeviceEdit(null, list = tab)) }) {
                Icon(Icons.Filled.Add, stringResource(R.string.device_add))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab.ordinal) {
                Tab(selected = tab == DeviceList.LAN, onClick = { tab = DeviceList.LAN }, text = { Text(stringResource(R.string.lan)) })
                Tab(selected = tab == DeviceList.WAN, onClick = { tab = DeviceList.WAN }, text = { Text(stringResource(R.string.wan)) })
            }
            val devices = state.devices.filter { it.list == tab }
            if (devices.isEmpty()) {
                EmptyState(stringResource(R.string.no_devices))
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(devices, key = { it.id }) { d ->
                        DeviceCard(
                            device = d,
                            online = status[d.id],
                            onWake = { requestWake(d) },
                            onEdit = { nav.go(Screen.DeviceEdit(d.id)) },
                            onMove = { dir -> moveDevice(d, dir) },
                            onDelete = { deleteFor = d },
                        )
                    }
                }
            }
        }
    }

    confirmFor?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.wake_confirm_title),
            text = stringResource(R.string.wake_confirm_message, d.name),
            confirm = stringResource(R.string.wake_action),
            onConfirm = { doWake(d) },
            onDismiss = { confirmFor = null },
        )
    }
    lanWarningFor?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.lan_warning_title),
            text = stringResource(if (d.viaVpn) R.string.lan_warning_vpn_message else R.string.lan_warning_message),
            confirm = stringResource(R.string.send_anyway),
            onConfirm = { doWake(d) },
            onDismiss = { lanWarningFor = null },
        )
    }
    deleteFor?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.delete_title, d.name),
            text = stringResource(R.string.device_delete_message),
            confirm = stringResource(R.string.delete),
            onConfirm = { deleteDevice(context, d) },
            onDismiss = { deleteFor = null },
        )
    }
}

private fun moveDevice(d: Device, dir: Int) {
    Store.update { st ->
        val same = st.devices.filter { it.list == d.list }.toMutableList()
        val i = same.indexOfFirst { it.id == d.id }
        val j = i + dir
        if (i < 0 || j !in same.indices) return@update st
        same[i] = same[j].also { same[j] = same[i] }
        st.copy(devices = st.devices.filter { it.list != d.list } + same)
    }
}

private fun deleteDevice(context: android.content.Context, d: Device) {
    Store.update { st ->
        st.copy(
            devices = st.devices.filter { it.id != d.id },
            schedules = st.schedules.map { s -> s.copy(deviceIds = s.deviceIds - d.id) },
            monitors = st.monitors.filter { it.deviceId != d.id },
            wolWidgets = st.wolWidgets.filterValues { it != d.id },
        )
    }
    WolWidgetProvider.updateAll(context)
}

@Composable
private fun DeviceCard(
    device: Device,
    online: Boolean?,
    onWake: () -> Unit,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { menu = true }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusDot(if (device.host.isBlank()) null else online)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(device.mac, device.host.ifBlank { null }).filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (device.host.isNotBlank() && online != null) {
                    Text(
                        stringResource(if (online) R.string.status_online else R.string.status_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (online) OnlineColor else OfflineColor,
                    )
                }
            }
            FilledIconButton(onClick = onWake) {
                Icon(Icons.Filled.PowerSettingsNew, stringResource(R.string.wake_action))
            }
            Box {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) },
                        onClick = { menu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) },
                        onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceEditScreen(nav: Navigator, screen: Screen.DeviceEdit) {
    val context = LocalContext.current
    val existing = remember { Store.device(screen.id) }
    val prefill = screen.prefill
    val defaultBroadcast = remember { NetworkScanner.broadcastFor(context) ?: "255.255.255.255" }

    var name by remember { mutableStateOf(existing?.name ?: prefill?.hostname ?: prefill?.ip ?: "") }
    var mac by remember { mutableStateOf(existing?.mac ?: prefill?.mac ?: "") }
    var list by remember { mutableStateOf(existing?.list ?: screen.list) }
    var broadcast by remember { mutableStateOf(existing?.broadcast ?: defaultBroadcast) }
    var wolPort by remember { mutableStateOf((existing?.wolPort ?: 9).toString()) }
    var routerHost by remember { mutableStateOf(existing?.routerHost ?: "") }
    var routerPort by remember { mutableStateOf((existing?.routerPort ?: 9).toString()) }
    var host by remember { mutableStateOf(existing?.host ?: prefill?.ip ?: "") }
    var pingPort by remember { mutableStateOf(existing?.pingPort?.toString() ?: "") }
    var secureOn by remember { mutableStateOf(existing?.secureOn ?: "") }
    var viaVpn by remember { mutableStateOf(existing?.viaVpn ?: false) }
    var burst by remember { mutableStateOf((existing?.burst ?: 3).toFloat()) }
    var showErrors by remember { mutableStateOf(false) }

    val required = stringResource(R.string.error_required)
    val badMac = stringResource(R.string.error_mac)
    val badPort = stringResource(R.string.error_port)
    val nameErr = if (name.isBlank()) required else null
    val macErr = if (Mac.parse(mac) == null) badMac else null
    val wolPortErr = if (list == DeviceList.LAN && wolPort.toPortOrNull() == null) badPort else null
    val routerHostErr = if (list == DeviceList.WAN && routerHost.isBlank()) required else null
    val routerPortErr = if (list == DeviceList.WAN && routerPort.toPortOrNull() == null) badPort else null
    val pingPortErr = if (pingPort.isNotBlank() && pingPort.toPortOrNull() == null) badPort else null
    val secureErr = if (secureOn.isNotBlank() && Mac.parse(secureOn) == null) badMac else null
    val valid = listOf(nameErr, macErr, wolPortErr, routerHostErr, routerPortErr, pingPortErr, secureErr).all { it == null }

    fun err(e: String?) = if (showErrors) e else null

    SubScreen(
        title = stringResource(if (existing == null) R.string.device_add else R.string.device_edit),
        onBack = { nav.back() },
        actions = {
            androidx.compose.material3.TextButton(onClick = {
                showErrors = true
                if (!valid) return@TextButton
                val d = (existing ?: Device(name = "", mac = "")).copy(
                    name = name.trim(),
                    mac = Mac.format(mac)!!,
                    list = list,
                    broadcast = broadcast.trim().ifBlank { "255.255.255.255" },
                    wolPort = wolPort.toPortOrNull() ?: 9,
                    routerHost = routerHost.trim(),
                    routerPort = routerPort.toPortOrNull() ?: 9,
                    host = host.trim(),
                    pingPort = pingPort.toPortOrNull(),
                    secureOn = secureOn.takeIf { it.isNotBlank() }?.let { Mac.format(it) } ?: "",
                    viaVpn = viaVpn,
                    burst = burst.toInt(),
                )
                Store.update { st ->
                    if (existing == null) st.copy(devices = st.devices + d)
                    else st.copy(devices = st.devices.map { if (it.id == d.id) d else it })
                }
                WolWidgetProvider.updateAll(context)
                nav.back()
            }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        FormColumn(padding) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = list == DeviceList.LAN, onClick = { list = DeviceList.LAN },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text(stringResource(R.string.lan)) }
                SegmentedButton(
                    selected = list == DeviceList.WAN, onClick = { list = DeviceList.WAN },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text(stringResource(R.string.wan)) }
            }
            TextInput(name, { name = it }, stringResource(R.string.device_name), error = err(nameErr))
            TextInput(
                mac, { mac = it }, stringResource(R.string.device_mac),
                placeholder = "00:11:22:33:44:55", error = err(macErr),
            )
            if (list == DeviceList.LAN) {
                TextInput(broadcast, { broadcast = it }, stringResource(R.string.device_broadcast), placeholder = defaultBroadcast)
                TextInput(wolPort, { wolPort = it }, stringResource(R.string.device_wol_port), number = true, error = err(wolPortErr))
            } else {
                TextInput(
                    routerHost, { routerHost = it }, stringResource(R.string.device_router_host),
                    placeholder = stringResource(R.string.hostname_or_ip), error = err(routerHostErr),
                )
                TextInput(routerPort, { routerPort = it }, stringResource(R.string.device_router_port), number = true, error = err(routerPortErr))
                InfoText(stringResource(R.string.device_wan_info))
            }
            SectionTitle(stringResource(R.string.device_status_section))
            TextInput(host, { host = it }, stringResource(R.string.device_ping_host), placeholder = "192.168.1.10")
            TextInput(
                pingPort, { pingPort = it }, stringResource(R.string.device_ping_port),
                number = true, placeholder = stringResource(R.string.device_ping_port_hint), error = err(pingPortErr),
            )
            SectionTitle(stringResource(R.string.device_advanced_section))
            PasswordInput(secureOn, { secureOn = it }, stringResource(R.string.device_secure_on), error = err(secureErr))
            SwitchRow(stringResource(R.string.device_via_vpn), viaVpn, subtitle = stringResource(R.string.device_via_vpn_desc)) { viaVpn = it }
            Text(stringResource(R.string.device_burst, burst.toInt()))
            Slider(value = burst, onValueChange = { burst = it }, valueRange = 1f..10f, steps = 8)
        }
    }
}

@Composable
fun ScanScreen(nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hits = remember { mutableStateListOf<ScanHit>() }
    var job by remember { mutableStateOf<Job?>(null) }
    var started by remember { mutableStateOf(false) }
    var saveFor by remember { mutableStateOf<ScanHit?>(null) }
    val onLan = remember { NetInfo.isOnLan(context) }

    fun start() {
        hits.clear()
        started = true
        job = scope.launch {
            NetworkScanner.scan(context).collect { h -> if (hits.none { it.ip == h.ip }) hits.add(h) }
            job = null
        }
    }

    SubScreen(title = stringResource(R.string.scan), onBack = { job?.cancel(); nav.back() }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!onLan) {
                EmptyState(stringResource(R.string.scan_no_lan))
                return@Column
            }
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (job == null) Button(onClick = { start() }) { Text(stringResource(R.string.scan_start)) }
                else OutlinedButton(onClick = { job?.cancel(); job = null }) { Text(stringResource(R.string.scan_stop)) }
                if (job != null) CircularProgressIndicator(Modifier.padding(start = 16.dp))
            }
            Box(Modifier.padding(horizontal = 16.dp)) { InfoText(stringResource(R.string.scan_mac_note)) }
            when {
                !started -> EmptyState(stringResource(R.string.scan_empty))
                hits.isEmpty() && job == null -> EmptyState(stringResource(R.string.scan_no_devices))
                else -> LazyColumn {
                    items(hits.sortedBy { ipKey(it.ip) }, key = { it.ip }) { h ->
                        ListItem(
                            headlineContent = { Text(h.hostname ?: h.ip) },
                            supportingContent = listOfNotNull(h.ip.takeIf { h.hostname != null }, h.mac)
                                .joinToString(" · ").takeIf { it.isNotBlank() }?.let { { Text(it) } },
                            trailingContent = { Icon(Icons.Filled.Add, stringResource(R.string.scan_save_to)) },
                            modifier = Modifier.clickable { saveFor = h },
                        )
                    }
                }
            }
        }
    }

    saveFor?.let { h ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { saveFor = null },
            title = { Text(stringResource(R.string.scan_save_to)) },
            text = { Text(h.hostname ?: h.ip) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    saveFor = null; job?.cancel(); nav.go(Screen.DeviceEdit(null, h, DeviceList.LAN))
                }) { Text(stringResource(R.string.scan_save_lan)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    saveFor = null; job?.cancel(); nav.go(Screen.DeviceEdit(null, h, DeviceList.WAN))
                }) { Text(stringResource(R.string.scan_save_wan)) }
            },
        )
    }
}

private fun ipKey(ip: String) = ip.split(".").fold(0L) { acc, p -> acc * 256 + (p.toLongOrNull() ?: 0) }
