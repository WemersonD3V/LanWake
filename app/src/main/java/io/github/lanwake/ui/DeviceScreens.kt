package io.github.lanwake.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import io.github.lanwake.data.DeviceIcon
import io.github.lanwake.work.DeviceControl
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
    var shutdownFor by remember { mutableStateOf<Device?>(null) }
    val shuttingDown = remember { mutableStateMapOf<String, Boolean>() }
    fun doShutdown(d: Device) {
        scope.launch {
            shuttingDown[d.id] = true
            val r = DeviceControl.shutdown(context, d, toast = false)
            shuttingDown.remove(d.id)
            if (r != null) snackbar.showSnackbar(DeviceControl.describe(context, d, r))
        }
    }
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
    val phases = remember { mutableStateMapOf<String, WakePhase>() }
    fun doWake(d: Device) {
        scope.launch {
            phases[d.id] = WakePhase.SENDING
            val err = Actions.wake(context, d)
            if (err != null) {
                phases.remove(d.id)
                snackbar.showSnackbar("$failMsg: $err")
                return@launch
            }
            if (d.host.isBlank()) {
                phases.remove(d.id)
                snackbar.showSnackbar(sentMsg.format(d.name))
                return@launch
            }
            phases[d.id] = WakePhase.WAITING
            launch { snackbar.showSnackbar(sentMsg.format(d.name)) }
            kotlinx.coroutines.delay(Store.current.settings.pingDelaySec * 1000L)
            Actions.refreshStatus(context, d)
            phases.remove(d.id)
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

    LightStatusBarIcons()
    val devices = state.devices.filter { it.list == tab }
    val withStatus = devices.filter { it.host.isNotBlank() }
    val onlineCount = withStatus.count { status[it.id] == true }
    val subnet = remember(refreshing) { NetInfo.localSubnet(context) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (devices.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.go(Screen.DeviceEdit(null, list = tab)) },
                    icon = { Icon(Lucide.Plus, null) },
                    text = { Text(stringResource(R.string.add_short)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            HomeHeader(
                subtitle = when {
                    subnet != null -> stringResource(R.string.home_network, subnet.cidr)
                    else -> stringResource(R.string.home_off_lan)
                },
                onlineText = if (withStatus.isEmpty()) null
                else if (withStatus.any { status[it.id] == null }) stringResource(R.string.status_unknown)
                else stringResource(R.string.home_online_count, onlineCount, withStatus.size),
                anyOnline = onlineCount > 0,
                refreshing = refreshing,
                tab = tab,
                onTab = { tab = it },
                onRefresh = { refreshAll() },
                onScan = { nav.go(Screen.Scan) },
            )
            if (devices.isEmpty()) {
                HomeEmpty(
                    onAdd = { nav.go(Screen.DeviceEdit(null, list = tab)) },
                    onScan = { nav.go(Screen.Scan) },
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(devices, key = { it.id }) { d ->
                        DeviceCard(
                            device = d,
                            online = status[d.id],
                            phase = phases[d.id] ?: WakePhase.IDLE,
                            onWake = { requestWake(d) },
                            onEdit = { nav.go(Screen.DeviceEdit(d.id)) },
                            onMove = { dir -> moveDevice(d, dir) },
                            onDelete = { deleteFor = d },
                            canShutdown = DeviceControl.shutdownCommand(d) != null,
                            shuttingDown = shuttingDown[d.id] == true,
                            onShutdown = { shutdownFor = d },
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
    shutdownFor?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.shutdown_confirm_title, d.name),
            text = stringResource(R.string.shutdown_confirm_message, DeviceControl.shutdownCommand(d)?.command ?: ""),
            confirm = stringResource(R.string.shutdown_button),
            onConfirm = { doShutdown(d) },
            onDismiss = { shutdownFor = null },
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

enum class WakePhase { IDLE, SENDING, WAITING }

/** Prévia do card com seletores de cor e de ícone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearancePicker(
    name: String,
    colorIdx: Int, onColor: (Int) -> Unit,
    icon: DeviceIcon, onIcon: (DeviceIcon) -> Unit,
) {
    val color = DevicePalette[colorIdx]
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (LocalDarkTheme.current) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeviceBadge(icon, color, 60.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(icon.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.device_color), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DevicePalette.forEachIndexed { i, c ->
                    val selected = i == colorIdx
                    Box(
                        Modifier
                            .size(34.dp)
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .padding(if (selected) 4.dp else 0.dp)
                            .background(deviceGradient(c), CircleShape)
                            .clip(CircleShape)
                            .clickable { onColor(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.device_icon), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 4,
            ) {
                DeviceIcon.entries.forEach { ic ->
                    val selected = ic == icon
                    Column(
                        Modifier
                            .width(72.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(if (selected) color.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { onIcon(ic) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(ic.vector, null, tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(ic.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Topo com gradiente: título, rede atual, contagem de online e a chave LAN/WAN. */
@Composable
private fun HomeHeader(
    subtitle: String,
    onlineText: String?,
    anyOnline: Boolean,
    refreshing: Boolean,
    tab: DeviceList,
    onTab: (DeviceList) -> Unit,
    onRefresh: () -> Unit,
    onScan: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(LocalBrandGradient.current)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            }
            IconButton(onClick = onRefresh) {
                if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Lucide.RefreshCw, stringResource(R.string.refresh), tint = Color.White)
            }
            IconButton(onClick = onScan) { Icon(Lucide.Radar, stringResource(R.string.scan), tint = Color.White) }
        }
        Row(
            Modifier.padding(top = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanWanSwitch(tab, onTab, Modifier.weight(1f))
            onlineText?.let {
                Row(
                    Modifier
                        .background(Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(8.dp).background(if (anyOnline) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.5f), CircleShape),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(it, style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun LanWanSwitch(tab: DeviceList, onTab: (DeviceList) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(4.dp),
    ) {
        DeviceList.entries.forEach { l ->
            val selected = l == tab
            val bg by animateColorAsState(if (selected) Color.White else Color.Transparent, label = "tab")
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onTab(l) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (l == DeviceList.LAN) R.string.lan else R.string.wan),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) LocalBrandAccent.current else Color.White,
                )
            }
        }
    }
}

@Composable
private fun HomeEmpty(onAdd: () -> Unit, onScan: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(112.dp).background(LocalBrandGradient.current, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.Power, null, Modifier.size(56.dp), tint = Color.White)
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.no_devices),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAdd, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)) {
            Icon(Lucide.Plus, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.device_add))
        }
        TextButton(onClick = onScan) {
            Icon(Lucide.Radar, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.scan))
        }
    }
}

@Composable
private fun StatusPill(online: Boolean?, color: Color) {
    val (text, c) = when (online) {
        true -> stringResource(R.string.status_on) to OnlineColor
        false -> stringResource(R.string.status_off) to MaterialTheme.colorScheme.onSurfaceVariant
        null -> stringResource(R.string.status_unknown) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.background(c.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(if (online == true) OnlineColor else c.copy(alpha = 0.6f), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = c)
    }
}

@Composable
private fun WakeButton(color: Color, online: Boolean?, phase: WakePhase, onClick: () -> Unit) {
    val busy = phase != WakePhase.IDLE
    val pulse = rememberInfiniteTransition(label = "pulse")
    val alpha by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "alpha",
    )
    val isOn = online == true && !busy
    val shape = CircleShape
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .then(
                if (isOn) Modifier.background(OnlineColor.copy(alpha = 0.14f))
                else Modifier.background(deviceGradient(color), alpha = if (busy) alpha else 1f)
            )
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val fg = if (isOn) OnlineColor else Color.White
            when {
                busy -> CircularProgressIndicator(Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
                isOn -> Icon(Lucide.CircleCheck, null, tint = fg, modifier = Modifier.size(20.dp))
                else -> Icon(Lucide.Power, null, tint = fg, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(
                    when {
                        phase == WakePhase.SENDING -> R.string.wake_sending
                        phase == WakePhase.WAITING -> R.string.wake_waiting
                        isOn -> R.string.wake_is_on
                        else -> R.string.wake_button
                    }
                ),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp),
                color = fg,
            )
        }
    }
}

@Composable
private fun ShutdownButton(online: Boolean?, busy: Boolean, onClick: () -> Unit) {
    val red = Color(0xFFEF4444)
    val active = online != false
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) red.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = red, strokeWidth = 2.dp)
        else Icon(
            Lucide.PowerOff, stringResource(R.string.shutdown_button),
            tint = if (active) red else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DeviceCard(
    device: Device,
    online: Boolean?,
    phase: WakePhase,
    onWake: () -> Unit,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    canShutdown: Boolean = false,
    shuttingDown: Boolean = false,
    onShutdown: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    val color = deviceColor(device)
    val st = if (device.host.isBlank()) null else online
    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (LocalDarkTheme.current) 0.dp else 2.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            DeviceBadge(device.icon, color)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    device.host.ifBlank { device.mac },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (device.host.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(st, color)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Lucide.EllipsisVertical, stringResource(R.string.more_options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = { Icon(Lucide.Pencil, null) },
                        onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, leadingIcon = { Icon(Lucide.ArrowUp, null) },
                        onClick = { menu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, leadingIcon = { Icon(Lucide.ArrowDown, null) },
                        onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Lucide.Trash2, null) },
                        onClick = { menu = false; onDelete() })
                }
            }
          }
          Spacer(Modifier.height(14.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
              Box(Modifier.weight(1f)) { WakeButton(color, st, phase, onWake) }
              if (canShutdown) {
                  Spacer(Modifier.width(10.dp))
                  ShutdownButton(online = st, busy = shuttingDown, onClick = onShutdown)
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
    var colorIdx by remember {
        mutableIntStateOf(existing?.let { deviceColorIndex(it) } ?: (Store.current.devices.size % DevicePalette.size))
    }
    var icon by remember { mutableStateOf(existing?.icon ?: DeviceIcon.PC) }
    var shutdownId by remember { mutableStateOf(existing?.shutdownCommandId) }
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
                    color = colorIdx,
                    icon = icon,
                    shutdownCommandId = shutdownId,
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
            AppearancePicker(
                name = name.ifBlank { stringResource(R.string.device_name) },
                colorIdx = colorIdx, onColor = { colorIdx = it },
                icon = icon, onIcon = { icon = it },
            )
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
            SectionTitle(stringResource(R.string.device_shutdown_section))
            ShutdownCommandPicker(host, shutdownId) { shutdownId = it }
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

    val state by Store.state.collectAsStateWithLifecycle()
    val subnet = remember { NetInfo.localSubnet(context) }
    val scanning = job != null
    val known = state.devices.map { it.host.trim() }.toSet()

    SubScreen(title = stringResource(R.string.scan), onBack = { job?.cancel(); nav.back() }) { padding ->
        if (!onLan) {
            Box(Modifier.padding(padding)) { EmptyState(stringResource(R.string.scan_no_lan)) }
            return@SubScreen
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                ScanHero(
                    scanning = scanning,
                    started = started,
                    subtitle = when {
                        scanning -> stringResource(R.string.scan_searching, hits.size)
                        started -> stringResource(R.string.scan_found, hits.size)
                        else -> subnet?.let { stringResource(R.string.home_network, it.cidr) } ?: ""
                    },
                    onToggle = { if (scanning) { job?.cancel(); job = null } else start() },
                )
            }
            item {
                Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { InfoText(stringResource(R.string.scan_mac_note)) }
            }
            if (started && hits.isEmpty() && !scanning) {
                item { Box(Modifier.height(240.dp)) { EmptyState(stringResource(R.string.scan_no_devices)) } }
            }
            items(hits.sortedBy { ipKey(it.ip) }, key = { it.ip }) { h ->
                val already = h.ip in known
                val color = DevicePalette[(ipKey(h.ip) % DevicePalette.size).toInt()]
                ListCard(onClick = { saveFor = h }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(if (h.ip.endsWith(".1")) Lucide.Server else Lucide.Monitor, color, 44.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(h.hostname ?: h.ip, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(h.ip.takeIf { h.hostname != null }, h.mac).joinToString(" · ").ifBlank {
                                    stringResource(if (h.ip.endsWith(".1")) R.string.scan_probably_router else R.string.scan_mac_unknown)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (already) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    Modifier.background(OnlineColor.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Lucide.Check, null, Modifier.size(14.dp), tint = OnlineColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.scan_already_added), style = MaterialTheme.typography.labelMedium, color = OnlineColor)
                                }
                            }
                        }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Lucide.Plus, stringResource(R.string.scan_save_to), tint = color) }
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

/** Radar em gradiente com anéis animados enquanto a varredura roda. */
@Composable
private fun ScanHero(scanning: Boolean, started: Boolean, subtitle: String, onToggle: () -> Unit) {
    val t = rememberInfiniteTransition(label = "radar")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600)), label = "ring")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            val brand = MaterialTheme.colorScheme.primary
            if (scanning) {
                listOf(0f, 0.5f).forEach { offset ->
                    val f = (ring + offset) % 1f
                    Box(
                        Modifier
                            .size(120.dp + 100.dp * f)
                            .border(2.dp, brand.copy(alpha = (1f - f) * 0.6f), CircleShape),
                    )
                }
            }
            Box(
                Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(LocalBrandGradient.current)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Lucide.Radar, null,
                    Modifier.size(56.dp).then(if (scanning) Modifier.graphicsLayer { rotationZ = spin } else Modifier),
                    tint = Color.White,
                )
            }
        }
        Text(
            stringResource(when { scanning -> R.string.scan_stop; started -> R.string.scan_again; else -> R.string.scan_start }),
            style = MaterialTheme.typography.titleLarge,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun ipKey(ip: String) = ip.split(".").fold(0L) { acc, p -> acc * 256 + (p.toLongOrNull() ?: 0) }

/** Escolhe qual comando SSH o botão "Desligar" executa. Comandos do mesmo host aparecem primeiro. */
@Composable
private fun ShutdownCommandPicker(host: String, selected: String?, onPick: (String?) -> Unit) {
    val state by Store.state.collectAsStateWithLifecycle()
    val commands = state.sshCommands.sortedByDescending { host.isNotBlank() && it.host == host.trim() }
    if (commands.isEmpty()) {
        InfoText(stringResource(R.string.device_shutdown_empty))
        return
    }
    var open by remember { mutableStateOf(false) }
    val current = commands.firstOrNull { it.id == selected }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Lucide.PowerOff, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(current?.title ?: stringResource(R.string.device_shutdown_none), Modifier.weight(1f))
            Icon(Lucide.ChevronRight, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.device_shutdown_none)) }, onClick = { open = false; onPick(null) })
            commands.forEach { c ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(c.title)
                            Text(
                                "${c.username}@${c.host} · ${c.command}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onClick = { open = false; onPick(c.id) },
                )
            }
        }
    }
    InfoText(stringResource(R.string.device_shutdown_hint))
}
