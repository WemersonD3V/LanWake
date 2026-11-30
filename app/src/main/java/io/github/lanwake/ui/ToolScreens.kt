package io.github.lanwake.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.Monitor
import io.github.lanwake.data.Recurrence
import io.github.lanwake.data.Schedule
import io.github.lanwake.data.Store
import io.github.lanwake.work.Scheduling
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTab(nav: Navigator, modifier: Modifier) {
    val state by Store.state.collectAsStateWithLifecycle()
    val tools = listOf(
        ToolItem(Lucide.Clock, Tint.Amber, R.string.scheduler_title, R.string.tile_scheduler, state.schedules.size) { nav.go(Screen.Schedules) },
        ToolItem(Lucide.Activity, Tint.Green, R.string.monitor_title, R.string.tile_monitor, state.monitors.size) { nav.go(Screen.Monitors) },
        ToolItem(Lucide.Terminal, Tint.Violet, R.string.ssh_commands_title, R.string.tile_ssh, state.sshCommands.size) { nav.go(Screen.SshCommands) },
        ToolItem(Lucide.KeyRound, Tint.Pink, R.string.ssh_keys_title, R.string.tile_keys, state.sshKeys.size) { nav.go(Screen.SshKeys) },
        ToolItem(Lucide.Workflow, Tint.Cyan, R.string.tile_automations_title, R.string.tile_automations, null) { nav.go(Screen.Automations) },
    )
    Column(modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_tools), stringResource(R.string.tools_subtitle))
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tools.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                    row.forEach { ToolTile(it, Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private class ToolItem(
    val icon: ImageVector,
    val color: Color,
    val title: Int,
    val desc: Int,
    val count: Int?,
    val onClick: () -> Unit,
)

@Composable
private fun ToolTile(t: ToolItem, modifier: Modifier) {
    Surface(
        onClick = t.onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(deviceGradient(t.color))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(44.dp).background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, null, tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (t.count != null && t.count > 0) {
                    Text(
                        t.count.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.background(Color.White.copy(alpha = 0.22f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(t.desc),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ExactAlarmWarning() {
    val context = LocalContext.current
    if (Scheduling.canScheduleExact(context) || Build.VERSION.SDK_INT < 31) return
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().padding(12.dp).clickable {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            )
        },
    ) {
        ListItem(
            leadingContent = { Icon(Lucide.TriangleAlert, null) },
            headlineContent = { Text(stringResource(R.string.exact_alarm_warning)) },
        )
    }
}

// ---------- Agendador ----------

@Composable
fun scheduleDescription(s: Schedule): String {
    val time = "%02d:%02d".format(s.hour, s.minute)
    return when (s.recurrence) {
        Recurrence.ONCE -> stringResource(
            R.string.schedule_desc_once,
            s.dateEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: "?", time,
        )
        Recurrence.EVERY_MINUTES -> stringResource(R.string.schedule_desc_every, s.everyMinutes)
        Recurrence.HOURLY -> stringResource(R.string.schedule_desc_hourly, "%02d".format(s.minute))
        Recurrence.DAILY -> stringResource(R.string.schedule_desc_daily, time)
        Recurrence.WEEKLY -> stringResource(
            R.string.schedule_desc_weekly,
            s.weekdays.sorted().joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
            time,
        )
        Recurrence.MONTHLY -> stringResource(R.string.schedule_desc_monthly, s.dayOfMonth, time)
    }
}

@Composable
fun SchedulesScreen(nav: Navigator) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    SubScreen(
        title = stringResource(R.string.scheduler_title),
        onBack = { nav.back() },
        fab = {
            FloatingActionButton(onClick = { nav.go(Screen.ScheduleEdit(null)) }) {
                Icon(Lucide.Plus, stringResource(R.string.scheduler_add))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            ExactAlarmWarning()
            if (state.schedules.isEmpty()) {
                EmptyState(stringResource(R.string.scheduler_empty), stringResource(R.string.scheduler_empty_hint))
            } else LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
                items(state.schedules, key = { it.id }) { s ->
                    val names = s.deviceIds.mapNotNull { Store.device(it)?.name }.joinToString()
                    ListCard(onClick = { nav.go(Screen.ScheduleEdit(s.id)) }) {
                    ListItem(
                        leadingContent = { IconTile(Lucide.Clock, if (s.enabled) Tint.Amber else Color.Gray, 44.dp) },
                        headlineContent = { Text(names.ifBlank { stringResource(R.string.scheduler_no_devices) }, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = {
                            Column {
                                Text(scheduleDescription(s))
                                s.nextRun?.let { Text(stringResource(R.string.scheduler_next_run, Scheduling.formatInstant(it))) }
                                s.lastRun?.let { Text(stringResource(R.string.scheduler_last_run, Scheduling.formatInstant(it))) }
                            }
                        },
                        trailingContent = {
                            Switch(checked = s.enabled, onCheckedChange = { on ->
                                val u = s.copy(enabled = on)
                                Store.update { st -> st.copy(schedules = st.schedules.map { if (it.id == s.id) u else it }) }
                                Scheduling.arm(context, u)
                            })
                        },
                        colors = TransparentListColors,
                    )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditScreen(nav: Navigator, id: String?) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val existing = remember { state.schedules.firstOrNull { it.id == id } }
    var s by remember {
        mutableStateOf(existing ?: Schedule(deviceIds = emptyList(), recurrence = Recurrence.DAILY, dateEpochDay = LocalDate.now().toEpochDay()))
    }
    var showTime by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var recurrenceMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    val errDevice = stringResource(R.string.scheduler_err_device)
    val errPast = stringResource(R.string.scheduler_err_past)
    val errDays = stringResource(R.string.scheduler_err_weekdays)
    val errZone = stringResource(R.string.scheduler_err_zone)

    SubScreen(
        title = stringResource(if (existing == null) R.string.scheduler_new else R.string.scheduler_edit),
        onBack = { nav.back() },
        actions = {
            if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, stringResource(R.string.delete)) }
            TextButton(onClick = {
                error = when {
                    s.deviceIds.isEmpty() -> errDevice
                    runCatching { ZoneId.of(s.zoneId) }.isFailure -> errZone
                    s.recurrence == Recurrence.WEEKLY && s.weekdays.isEmpty() -> errDays
                    s.recurrence == Recurrence.ONCE && Scheduling.nextRun(s) == null -> errPast
                    else -> null
                }
                if (error != null) return@TextButton
                val saved = s.copy(enabled = true)
                Store.update { st ->
                    if (existing == null) st.copy(schedules = st.schedules + saved)
                    else st.copy(schedules = st.schedules.map { if (it.id == saved.id) saved else it })
                }
                Scheduling.arm(context, saved)
                nav.back()
            }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        FormColumn(padding) {
            ExactAlarmWarning()
            SectionTitle(stringResource(R.string.scheduler_devices))
            if (state.devices.isEmpty()) InfoText(stringResource(R.string.no_devices))
            state.devices.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                    s = s.copy(deviceIds = if (d.id in s.deviceIds) s.deviceIds - d.id else s.deviceIds + d.id)
                }) {
                    Checkbox(checked = d.id in s.deviceIds, onCheckedChange = null)
                    Text(d.name, Modifier.padding(start = 8.dp))
                }
            }
            ExposedDropdownMenuBox(expanded = recurrenceMenu, onExpandedChange = { recurrenceMenu = it }) {
                OutlinedTextField(
                    value = recurrenceLabel(s.recurrence), onValueChange = {}, readOnly = true,
                    label = { Text(stringResource(R.string.scheduler_recurrence)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(recurrenceMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = recurrenceMenu, onDismissRequest = { recurrenceMenu = false }) {
                    Recurrence.entries.forEach { r ->
                        DropdownMenuItem(text = { Text(recurrenceLabel(r)) }, onClick = { s = s.copy(recurrence = r); recurrenceMenu = false })
                    }
                }
            }
            when (s.recurrence) {
                Recurrence.EVERY_MINUTES -> TextInput(
                    s.everyMinutes.toString(), { v -> v.toIntOrNull()?.let { s = s.copy(everyMinutes = it.coerceIn(1, 1440)) } },
                    stringResource(R.string.scheduler_repeat_every), number = true,
                )
                Recurrence.HOURLY -> TextInput(
                    s.minute.toString(), { v -> v.toIntOrNull()?.let { s = s.copy(minute = it.coerceIn(0, 59)) } },
                    stringResource(R.string.scheduler_minute_past_hour), number = true,
                )
                else -> {
                    if (s.recurrence == Recurrence.ONCE) {
                        OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.scheduler_date) + ": " + (s.dateEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: "-"))
                        }
                    }
                    OutlinedButton(onClick = { showTime = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.scheduler_time) + ": %02d:%02d".format(s.hour, s.minute))
                    }
                    if (s.recurrence == Recurrence.WEEKLY) {
                        SectionTitle(stringResource(R.string.scheduler_weekdays))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..7).forEach { d ->
                                FilterChip(
                                    selected = d in s.weekdays,
                                    onClick = { s = s.copy(weekdays = if (d in s.weekdays) s.weekdays - d else s.weekdays + d) },
                                    label = { Text(DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                                )
                            }
                        }
                    }
                    if (s.recurrence == Recurrence.MONTHLY) {
                        TextInput(
                            s.dayOfMonth.toString(), { v -> v.toIntOrNull()?.let { s = s.copy(dayOfMonth = it.coerceIn(1, 31)) } },
                            stringResource(R.string.scheduler_day_of_month), number = true,
                        )
                    }
                }
            }
            TextInput(s.zoneId, { s = s.copy(zoneId = it.trim()) }, stringResource(R.string.scheduler_timezone))
            SwitchRow(stringResource(R.string.scheduler_notify), s.notify) { s = s.copy(notify = it) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showTime) {
        val tp = rememberTimePickerState(s.hour, s.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = { TextButton(onClick = { s = s.copy(hour = tp.hour, minute = tp.minute); showTime = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(tp) },
        )
    }
    if (showDate) {
        val dp = rememberDatePickerState(
            initialSelectedDateMillis = (s.dateEpochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    dp.selectedDateMillis?.let {
                        s = s.copy(dateEpochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay())
                    }
                    showDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(dp) }
    }
    if (askDelete && existing != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_title, stringResource(R.string.scheduler_title)),
            text = scheduleDescription(existing),
            confirm = stringResource(R.string.delete),
            onConfirm = {
                Scheduling.cancelSchedule(context, existing.id)
                Store.update { st -> st.copy(schedules = st.schedules.filter { it.id != existing.id }) }
                nav.back()
            },
            onDismiss = { askDelete = false },
        )
    }
}

@Composable
private fun recurrenceLabel(r: Recurrence) = stringResource(
    when (r) {
        Recurrence.ONCE -> R.string.recurrence_once
        Recurrence.EVERY_MINUTES -> R.string.recurrence_every_minutes
        Recurrence.HOURLY -> R.string.recurrence_hourly
        Recurrence.DAILY -> R.string.recurrence_daily
        Recurrence.WEEKLY -> R.string.recurrence_weekly
        Recurrence.MONTHLY -> R.string.recurrence_monthly
    }
)

// ---------- Monitor ----------

@Composable
fun MonitorsScreen(nav: Navigator) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    SubScreen(
        title = stringResource(R.string.monitor_title),
        onBack = { nav.back() },
        fab = {
            FloatingActionButton(onClick = { nav.go(Screen.MonitorEdit(null)) }) {
                Icon(Lucide.Plus, stringResource(R.string.monitor_add))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            ExactAlarmWarning()
            if (state.monitors.isEmpty()) EmptyState(stringResource(R.string.monitor_empty))
            else LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
                items(state.monitors, key = { it.id }) { m ->
                    val d = Store.device(m.deviceId)
                    ListCard(onClick = { nav.go(Screen.MonitorEdit(m.id)) }) {
                    ListItem(
                        leadingContent = {
                            IconTile(
                                Lucide.Activity,
                                when (m.online) { true -> Tint.Green; false -> Tint.Red; null -> Color.Gray },
                                44.dp,
                            )
                        },
                        headlineContent = { Text(d?.name ?: "?", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = {
                            Column {
                                Text(intervalLabel(m.intervalMinutes))
                                m.since?.let {
                                    Text(
                                        stringResource(
                                            if (m.online == true) R.string.monitor_online_since else R.string.monitor_offline_since,
                                            Scheduling.formatInstant(it),
                                        )
                                    )
                                }
                            }
                        },
                        trailingContent = {
                            Switch(checked = m.enabled, onCheckedChange = { on ->
                                val u = m.copy(enabled = on)
                                Store.update { st -> st.copy(monitors = st.monitors.map { if (it.id == m.id) u else it }) }
                                Scheduling.armMonitor(context, u, immediately = true)
                            })
                        },
                        colors = TransparentListColors,
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun intervalLabel(min: Int) =
    if (min >= 60) stringResource(R.string.monitor_interval_hours, min / 60)
    else stringResource(R.string.monitor_interval_minutes, min)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonitorEditScreen(nav: Navigator, id: String?) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val existing = remember { state.monitors.firstOrNull { it.id == id } }
    val candidates = state.devices.filter { d -> d.id == existing?.deviceId || state.monitors.none { it.deviceId == d.id } }
    var m by remember { mutableStateOf(existing ?: Monitor(deviceId = candidates.firstOrNull()?.id ?: "")) }
    var deviceMenu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val needsIp = stringResource(R.string.monitor_needs_ip)
    val needDevice = stringResource(R.string.scheduler_err_device)
    val intervals = listOf(1, 5, 15, 30, 60, 180, 360)

    SubScreen(
        title = stringResource(if (existing == null) R.string.monitor_add else R.string.monitor_edit),
        onBack = { nav.back() },
        actions = {
            if (existing != null) IconButton(onClick = { askDelete = true }) { Icon(Lucide.Trash2, stringResource(R.string.delete)) }
            TextButton(onClick = {
                val d = Store.device(m.deviceId)
                error = when {
                    d == null -> needDevice
                    d.host.isBlank() -> needsIp
                    else -> null
                }
                if (error != null) return@TextButton
                val saved = if (existing != null && existing.deviceId != m.deviceId)
                    m.copy(online = null, since = null, failures = 0, alerted = false) else m
                Store.update { st ->
                    if (existing == null) st.copy(monitors = st.monitors + saved)
                    else st.copy(monitors = st.monitors.map { if (it.id == saved.id) saved else it })
                }
                Scheduling.armMonitor(context, saved, immediately = true)
                nav.back()
            }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        FormColumn(padding) {
            ExposedDropdownMenuBox(expanded = deviceMenu, onExpandedChange = { deviceMenu = it }) {
                OutlinedTextField(
                    value = Store.device(m.deviceId)?.name ?: "", onValueChange = {}, readOnly = true,
                    label = { Text(stringResource(R.string.select_device)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(deviceMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = deviceMenu, onDismissRequest = { deviceMenu = false }) {
                    candidates.forEach { d ->
                        DropdownMenuItem(text = { Text(d.name) }, onClick = { m = m.copy(deviceId = d.id); deviceMenu = false })
                    }
                }
            }
            SectionTitle(stringResource(R.string.monitor_check_interval))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                intervals.forEach { i ->
                    FilterChip(selected = m.intervalMinutes == i, onClick = { m = m.copy(intervalMinutes = i) }, label = { Text(intervalLabel(i)) })
                }
            }
            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.monitor_threshold, m.threshold, m.threshold))
            Slider(
                value = m.threshold.toFloat(), onValueChange = { m = m.copy(threshold = it.toInt()) },
                valueRange = 1f..10f, steps = 8,
            )
            SwitchRow(stringResource(R.string.monitor_notify_down), m.notifyDown) { m = m.copy(notifyDown = it) }
            SwitchRow(stringResource(R.string.monitor_wake_down), m.wakeDown) { m = m.copy(wakeDown = it) }
            InfoText(stringResource(R.string.monitor_info))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (askDelete && existing != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_title, stringResource(R.string.monitor_title)),
            text = Store.device(existing.deviceId)?.name ?: "",
            confirm = stringResource(R.string.delete),
            onConfirm = {
                Scheduling.cancelMonitor(context, existing.id)
                Store.update { st -> st.copy(monitors = st.monitors.filter { it.id != existing.id }) }
                nav.back()
            },
            onDismiss = { askDelete = false },
        )
    }
}
