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
    var delay by remember(s.pingDelaySec) { mutableStateOf(s.pingDelaySec.toFloat()) }
    val ignoringBattery = remember {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    Scaffold(modifier = modifier, topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_settings)) }) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            SectionTitle(stringResource(R.string.settings_general))
            ListItem(
                leadingContent = { Icon(Icons.Filled.Palette, null) },
                headlineContent = { Text(stringResource(R.string.settings_theme)) },
                supportingContent = { Text(themeLabel(s.theme)) },
                modifier = Modifier.clickable { themeDialog = true },
            )
            if (Build.VERSION.SDK_INT >= 31) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Wallpaper, null) },
                    headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
                    supportingContent = { Text(stringResource(R.string.settings_dynamic_color_desc)) },
                    trailingContent = {
                        androidx.compose.material3.Switch(checked = s.dynamicColor, onCheckedChange = null)
                    },
                    modifier = Modifier.clickable {
                        Store.update { it.copy(settings = it.settings.copy(dynamicColor = !it.settings.dynamicColor)) }
                    },
                )
            }
            if (Build.VERSION.SDK_INT >= 33) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Language, null) },
                    headlineContent = { Text(stringResource(R.string.settings_language)) },
                    supportingContent = { Text(stringResource(R.string.settings_language_desc)) },
                    modifier = Modifier.clickable {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}"))
                        )
                    },
                )
            }
            SwitchRow(
                stringResource(R.string.settings_confirm_wake), s.confirmWake,
                subtitle = stringResource(R.string.settings_confirm_wake_desc),
            ) { on -> Store.update { it.copy(settings = it.settings.copy(confirmWake = on)) } }
            SwitchRow(
                stringResource(R.string.settings_notifications), s.notifications,
                subtitle = stringResource(R.string.settings_notifications_desc),
            ) { on -> Store.update { it.copy(settings = it.settings.copy(notifications = on)) } }
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_ping_delay, delay.toInt())) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.settings_ping_delay_desc))
                        Slider(
                            value = delay, onValueChange = { delay = it }, valueRange = 5f..80f,
                            onValueChangeFinished = {
                                Store.update { it.copy(settings = it.settings.copy(pingDelaySec = delay.toInt())) }
                            },
                        )
                    }
                },
            )

            SectionTitle(stringResource(R.string.settings_security))
            ListItem(
                leadingContent = { Icon(Icons.Filled.Lock, null) },
                headlineContent = { Text(stringResource(R.string.lock_title)) },
                supportingContent = {
                    Text(stringResource(if (s.lockEnabled) R.string.status_active else R.string.status_inactive))
                },
                modifier = Modifier.clickable { nav.go(Screen.LockSettings) },
            )

            SectionTitle(stringResource(R.string.settings_background))
            ListItem(
                leadingContent = { Icon(Icons.Filled.BatteryAlert, null) },
                headlineContent = { Text(stringResource(R.string.settings_battery)) },
                supportingContent = {
                    Text(stringResource(if (ignoringBattery) R.string.status_active else R.string.settings_battery_desc))
                },
                modifier = Modifier.clickable(enabled = !ignoringBattery) {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                    )
                },
            )
            if (Build.VERSION.SDK_INT >= 31) {
                val exact = Scheduling.canScheduleExact(context)
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Schedule, null) },
                    headlineContent = { Text(stringResource(R.string.settings_exact_alarms)) },
                    supportingContent = {
                        Text(stringResource(if (exact) R.string.status_active else R.string.exact_alarm_warning))
                    },
                    modifier = Modifier.clickable {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    },
                )
            }

            SectionTitle(stringResource(R.string.about))
            ListItem(
                leadingContent = { Icon(Icons.Filled.Info, null) },
                headlineContent = { Text(stringResource(R.string.about)) },
                supportingContent = { Text(stringResource(R.string.about_desc)) },
                modifier = Modifier.clickable { nav.go(Screen.About) },
            )
        }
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
                """.trimIndent(),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
