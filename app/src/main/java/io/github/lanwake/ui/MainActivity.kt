package io.github.lanwake.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.DeviceList
import io.github.lanwake.data.Store
import io.github.lanwake.net.ScanHit
import io.github.lanwake.security.AppLock
import io.github.lanwake.work.Scheduling

sealed interface Screen {
    data object Home : Screen
    data class DeviceEdit(val id: String?, val prefill: ScanHit? = null, val list: DeviceList = DeviceList.LAN) : Screen
    data object Scan : Screen
    data object Schedules : Screen
    data class ScheduleEdit(val id: String?) : Screen
    data object Monitors : Screen
    data class MonitorEdit(val id: String?) : Screen
    data object SshCommands : Screen
    data class SshCommandEdit(val id: String?) : Screen
    data object SshKeys : Screen
    data class SshKeyEdit(val id: String?) : Screen
    data object Automations : Screen
    data object LockSettings : Screen
    data object About : Screen
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    var homeTab by mutableIntStateOf(0)
    val current: Screen get() = stack.last()
    fun go(screen: Screen) { stack.add(screen) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
}

class MainActivity : FragmentActivity() {
    private val nav = Navigator()
    private var credentialCallback: (() -> Unit)? = null

    private val credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) credentialCallback?.invoke()
        credentialCallback = null
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Scheduling.rescheduleAll(this)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            LanWakeTheme {
                val state by Store.state.collectAsStateWithLifecycle()
                val locked by AppLock.locked.collectAsStateWithLifecycle()
                // Mantém atalhos do ícone, widgets e bloco rápido em dia com os dispositivos
                androidx.compose.runtime.LaunchedEffect(state.devices, state.sshCommands, state.settings.tileDeviceId) {
                    io.github.lanwake.work.Shortcuts.update(this@MainActivity)
                    io.github.lanwake.work.DeviceControl.notifySurfaces(this@MainActivity)
                }
                val lockOn = state.settings.lockEnabled && state.settings.pinHash != null
                if (lockOn && locked) LockScreen(this) else AppRoot(nav, this)
            }
        }
    }

    override fun onStart() { super.onStart(); AppLock.onAppStart() }
    override fun onStop() { super.onStop(); AppLock.onAppStop() }

    fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun biometricEnrolledState(): Int = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK)

    fun promptBiometric(onSuccess: () -> Unit) {
        if (!biometricAvailable()) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_biometric_title))
                .setNegativeButtonText(getString(R.string.lock_use_pin))
                .setAllowedAuthenticators(BIOMETRIC_WEAK)
                .build()
        )
    }

    fun deviceSecure(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** Pede o bloqueio de tela do aparelho (PIN/padrão/senha) para redefinir o PIN do app. */
    @Suppress("DEPRECATION")
    fun confirmDeviceCredential(onSuccess: () -> Unit) {
        val km = getSystemService(KeyguardManager::class.java)
        val intent = km.createConfirmDeviceCredentialIntent(
            getString(R.string.lock_confirm_title), getString(R.string.lock_confirm_subtitle),
        ) ?: return
        credentialCallback = onSuccess
        AppLock.externalFlow = true
        credentialLauncher.launch(intent)
    }
}

@Composable
fun AppRoot(nav: Navigator, activity: MainActivity) {
    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    when (val s = nav.current) {
        Screen.Home -> HomeScreen(nav)
        is Screen.DeviceEdit -> DeviceEditScreen(nav, s)
        Screen.Scan -> ScanScreen(nav)
        Screen.Schedules -> SchedulesScreen(nav)
        is Screen.ScheduleEdit -> ScheduleEditScreen(nav, s.id)
        Screen.Monitors -> MonitorsScreen(nav)
        is Screen.MonitorEdit -> MonitorEditScreen(nav, s.id)
        Screen.SshCommands -> SshCommandsScreen(nav)
        is Screen.SshCommandEdit -> SshCommandEditScreen(nav, s.id)
        Screen.SshKeys -> SshKeysScreen(nav)
        is Screen.SshKeyEdit -> SshKeyEditScreen(nav, s.id)
        Screen.Automations -> AutomationsScreen(nav)
        Screen.LockSettings -> LockSettingsScreen(nav, activity)
        Screen.About -> AboutScreen(nav)
    }
}

@Composable
fun HomeScreen(nav: Navigator) {
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                val itemColors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                )
                NavigationBarItem(
                    selected = nav.homeTab == 0, onClick = { nav.homeTab = 0 }, colors = itemColors,
                    icon = { Icon(Lucide.Monitor, null) }, label = { Text(stringResource(R.string.tab_devices)) },
                )
                NavigationBarItem(
                    selected = nav.homeTab == 1, onClick = { nav.homeTab = 1 }, colors = itemColors,
                    icon = { Icon(Lucide.Wrench, null) }, label = { Text(stringResource(R.string.tab_tools)) },
                )
                NavigationBarItem(
                    selected = nav.homeTab == 2, onClick = { nav.homeTab = 2 }, colors = itemColors,
                    icon = { Icon(Lucide.Settings, null) }, label = { Text(stringResource(R.string.tab_settings)) },
                )
            }
        },
    ) { padding ->
        val m = Modifier.padding(bottom = padding.calculateBottomPadding())
        when (nav.homeTab) {
            0 -> DevicesTab(nav, m)
            1 -> ToolsTab(nav, m)
            else -> SettingsTab(nav, m)
        }
    }
}
