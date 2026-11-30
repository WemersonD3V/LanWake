package io.github.lanwake.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.Store
import io.github.lanwake.data.ThemeMode
import io.github.lanwake.work.Scheduling

@SuppressLint("BatteryLife")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(nav: Navigator, modifier: Modifier) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    val s = state.settings
    var themeDialog by remember { mutableStateOf(false) }
    var tileDialog by remember { mutableStateOf(false) }
    val tileDevice = Store.device(s.tileDeviceId) ?: state.devices.firstOrNull()
    var delay by remember(s.pingDelaySec) { mutableStateOf(s.pingDelaySec.toFloat()) }
    val ignoringBattery = remember {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    Column(modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_settings))
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionTitle(stringResource(R.string.settings_general), 28.dp)
            GroupCard {
                SettingRow(Lucide.Palette, Tint.Violet, stringResource(R.string.settings_theme), themeLabel(s.theme)) {
                    themeDialog = true
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    GroupDivider()
                    SettingRow(
                        Lucide.Image, Tint.Pink, stringResource(R.string.settings_dynamic_color),
                        stringResource(R.string.settings_dynamic_color_desc),
                        trailing = { Switch(checked = s.dynamicColor, onCheckedChange = null) },
                    ) { Store.update { it.copy(settings = it.settings.copy(dynamicColor = !it.settings.dynamicColor)) } }
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    GroupDivider()
                    SettingRow(
                        Lucide.Languages, Tint.Blue, stringResource(R.string.settings_language),
                        stringResource(R.string.settings_language_desc),
                    ) {
                        context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}")))
                    }
                }
            }

            SectionTitle(stringResource(R.string.settings_wake_section), 28.dp)
            GroupCard {
                SettingRow(
                    Lucide.Zap, Tint.Amber, stringResource(R.string.settings_confirm_wake),
                    stringResource(R.string.settings_confirm_wake_desc),
                    trailing = { Switch(checked = s.confirmWake, onCheckedChange = null) },
                ) { Store.update { it.copy(settings = it.settings.copy(confirmWake = !it.settings.confirmWake)) } }
                GroupDivider()
                SettingRow(
                    Lucide.Bell, Tint.Orange, stringResource(R.string.settings_notifications),
                    stringResource(R.string.settings_notifications_desc),
                    trailing = { Switch(checked = s.notifications, onCheckedChange = null) },
                ) { Store.update { it.copy(settings = it.settings.copy(notifications = !it.settings.notifications)) } }
                GroupDivider()
                SettingRow(
                    Lucide.Timer, Tint.Cyan, stringResource(R.string.settings_ping_delay, delay.toInt()),
                    stringResource(R.string.settings_ping_delay_desc),
                    below = {
                        Slider(
                            value = delay, onValueChange = { delay = it }, valueRange = 5f..80f,
                            onValueChangeFinished = {
                                Store.update { it.copy(settings = it.settings.copy(pingDelaySec = delay.toInt())) }
                            },
                        )
                    },
                )
            }

            SectionTitle(stringResource(R.string.settings_shortcuts_section), 28.dp)
            GroupCard {
                SettingRow(
                    Lucide.Power, Tint.Blue, stringResource(R.string.settings_tile),
                    tileDevice?.let { stringResource(R.string.settings_tile_desc, it.name) } ?: stringResource(R.string.tile_no_device),
                ) { tileDialog = true }
                GroupDivider()
                SettingRow(
                    Lucide.Monitor, Tint.Violet, stringResource(R.string.settings_widget_add),
                    stringResource(R.string.settings_widget_add_desc),
                ) { requestPinWidget(context) }
                if (Build.VERSION.SDK_INT >= 33) {
                    GroupDivider()
                    SettingRow(
                        Lucide.Plus, Tint.Green, stringResource(R.string.settings_tile_add),
                        stringResource(R.string.settings_tile_add_desc),
                    ) { requestAddTile(context) }
                }
            }

            SectionTitle(stringResource(R.string.settings_security), 28.dp)
            GroupCard {
                SettingRow(
                    Lucide.Lock, Tint.Green, stringResource(R.string.lock_title),
                    stringResource(if (s.lockEnabled) R.string.status_active else R.string.status_inactive),
                ) { nav.go(Screen.LockSettings) }
            }

            SectionTitle(stringResource(R.string.settings_background), 28.dp)
            GroupCard {
                SettingRow(
                    Lucide.BatteryWarning, Tint.Red, stringResource(R.string.settings_battery),
                    stringResource(if (ignoringBattery) R.string.status_active else R.string.settings_battery_desc),
                    trailing = if (ignoringBattery) { { Icon(Lucide.CircleCheck, null, tint = OnlineColor) } } else null,
                    onClick = if (ignoringBattery) null else { {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                        )
                    } },
                )
                if (Build.VERSION.SDK_INT >= 31) {
                    val exact = Scheduling.canScheduleExact(context)
                    GroupDivider()
                    SettingRow(
                        Lucide.Clock, Tint.Blue, stringResource(R.string.settings_exact_alarms),
                        stringResource(if (exact) R.string.status_active else R.string.exact_alarm_warning),
                        trailing = if (exact) { { Icon(Lucide.CircleCheck, null, tint = OnlineColor) } } else null,
                    ) {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                }
            }

            SectionTitle(stringResource(R.string.about), 28.dp)
            GroupCard {
                SettingRow(Lucide.Info, Tint.Violet, stringResource(R.string.about), stringResource(R.string.about_desc)) {
                    nav.go(Screen.About)
                }
            }
        }
    }

    if (tileDialog) {
        AlertDialog(
            onDismissRequest = { tileDialog = false },
            title = { Text(stringResource(R.string.settings_tile)) },
            text = {
                Column {
                    state.devices.forEach { d ->
                        ListItem(
                            headlineContent = { Text(d.name) },
                            leadingContent = { RadioButton(selected = tileDevice?.id == d.id, onClick = null) },
                            colors = TransparentListColors,
                            modifier = Modifier.clickable {
                                Store.update { it.copy(settings = it.settings.copy(tileDeviceId = d.id)) }
                                tileDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }

    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text(stringResource(R.string.settings_theme)) },
            text = {
                Column {
                    ThemeMode.entries.forEach { t ->
                        ListItem(
                            headlineContent = { Text(themeLabel(t)) },
                            leadingContent = { RadioButton(selected = s.theme == t, onClick = null) },
                            modifier = Modifier.clickable {
                                Store.update { it.copy(settings = it.settings.copy(theme = t)) }
                                themeDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun themeLabel(t: ThemeMode) = stringResource(
    when (t) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
)

private val automationApps = listOf(
    "Tasker" to "net.dinglisch.android.taskerm",
    "MacroDroid" to "com.arlosoft.macrodroid",
    "Locale" to "com.twofortyfouram.locale.x",
    "Automate" to "com.llamalab.automate",
)

@Composable
fun AutomationsScreen(nav: Navigator) {
    val context = LocalContext.current
    SubScreen(title = stringResource(R.string.automations_title), onBack = { nav.back() }) { padding ->
        FormColumn(padding) {
            Text(stringResource(R.string.automations_info))
            SectionTitle(stringResource(R.string.automations_examples_title))
            listOf(
                R.string.automations_example_time, R.string.automations_example_wifi,
                R.string.automations_example_location, R.string.automations_example_message,
                R.string.automations_example_assistant,
            ).forEach { Text("• " + stringResource(it)) }
            SectionTitle(stringResource(R.string.automations_hosts_title))
            automationApps.forEach { (name, pkg) ->
                Card(Modifier.fillMaxWidth().clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { ListItem(headlineContent = { Text(name) }, supportingContent = { Text(pkg) }) }
            }
            InfoText(stringResource(R.string.automations_security))
        }
    }
}

@Composable
fun AboutScreen(nav: Navigator) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    SubScreen(title = stringResource(R.string.about), onBack = { nav.back() }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.about_version, version))
            Text(stringResource(R.string.about_text))
            SectionTitle(stringResource(R.string.about_licenses))
            Text(
                """
                LanWake — MIT License
                AndroidX / Jetpack Compose — Apache License 2.0
                Kotlin, kotlinx.coroutines, kotlinx.serialization — Apache License 2.0
                JSch (mwiede/jsch) — BSD-3-Clause / ISC
                Material Icons — Apache License 2.0
                Lucide Icons — ISC License
                Plus Jakarta Sans — SIL Open Font License 1.1
                """.trimIndent(),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Android 13+: pede ao sistema para adicionar o bloco do LanWake às Configurações rápidas. */
private fun requestAddTile(context: android.content.Context) {
    if (Build.VERSION.SDK_INT < 33) return
    val sbm = context.getSystemService(android.app.StatusBarManager::class.java) ?: return
    sbm.requestAddTileService(
        android.content.ComponentName(context, io.github.lanwake.work.WakeTileService::class.java),
        context.getString(R.string.tile_label),
        android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_w_power),
        context.mainExecutor,
    ) { }
}

/** Pede ao launcher para fixar o widget grande na tela inicial. */
private fun requestPinWidget(context: android.content.Context) {
    val m = android.appwidget.AppWidgetManager.getInstance(context)
    if (!m.isRequestPinAppWidgetSupported) {
        android.widget.Toast.makeText(context, R.string.settings_widget_unsupported, android.widget.Toast.LENGTH_LONG).show()
        return
    }
    m.requestPinAppWidget(
        android.content.ComponentName(context, io.github.lanwake.widget.DeviceWidgetProvider::class.java), null, null,
    )
}
