package io.github.lanwake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.Store
import io.github.lanwake.security.AppLock
import kotlinx.coroutines.delay

@Composable
fun PinDots(count: Int, onGradient: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(AppLock.PIN_LENGTH) { i ->
            Box(
                Modifier.size(16.dp).clip(CircleShape).background(
                    when {
                        onGradient && i < count -> Color.White
                        onGradient -> Color.White.copy(alpha = 0.3f)
                        i < count -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            )
        }
    }
}

@Composable
fun PinPad(
    enabled: Boolean = true,
    onGradient: Boolean = false,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    val rows = listOf("123", "456", "789")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                r.forEach { c -> Key(c.toString(), enabled, onGradient) { onDigit(c) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { extra?.invoke() }
            Key("0", enabled, onGradient) { onDigit('0') }
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(Lucide.Delete, stringResource(R.string.lock_delete_digit), tint = if (onGradient) Color.White else LocalContentColor.current)
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, enabled: Boolean, onGradient: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick, enabled = enabled, modifier = Modifier.size(76.dp), shape = CircleShape,
        colors = if (onGradient) ButtonDefaults.filledTonalButtonColors(
            containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White,
            disabledContainerColor = Color.White.copy(alpha = 0.06f), disabledContentColor = Color.White.copy(alpha = 0.4f),
        ) else ButtonDefaults.filledTonalButtonColors(),
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun LockScreen(activity: MainActivity) {
    val state by Store.state.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var remaining by remember { mutableLongStateOf(AppLock.lockoutRemaining()) }
    var showNoDeviceLock by remember { mutableStateOf(false) }
    val wrong = stringResource(R.string.lock_wrong_pin)
    val wrongAttempts = stringResource(R.string.lock_wrong_attempts)

    LaunchedEffect(Unit) {
        if (state.settings.biometric) activity.promptBiometric { AppLock.unlock() }
    }
    LaunchedEffect(state.settings.lockoutUntil) {
        while (true) {
            remaining = AppLock.lockoutRemaining()
            if (remaining <= 0) break
            delay(500)
        }
    }

    LightStatusBarIcons()
    Column(
        Modifier.fillMaxSize().background(LocalBrandGradient.current).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(80.dp).background(Color.White.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Lock, null, Modifier.size(36.dp), tint = Color.White) }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lock_enter_pin), style = MaterialTheme.typography.titleLarge, color = Color.White)
        Spacer(Modifier.height(24.dp))
        PinDots(pin.length, onGradient = true)
        Spacer(Modifier.height(12.dp))
        val info = if (remaining > 0) stringResource(R.string.lock_locked_out, (remaining + 999) / 1000) else message
        Text(info ?: " ", color = Color(0xFFFFD1D1), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        PinPad(
            enabled = remaining <= 0,
            onGradient = true,
            onDigit = { d ->
                if (pin.length < AppLock.PIN_LENGTH) pin += d
                if (pin.length == AppLock.PIN_LENGTH) {
                    when (val r = AppLock.verify(pin)) {
                        AppLock.Result.Ok -> message = null
                        is AppLock.Result.Wrong -> message =
                            if (r.remainingBeforePause <= 2) wrongAttempts.format(r.remainingBeforePause) else wrong
                        is AppLock.Result.LockedOut -> { message = null; remaining = AppLock.lockoutRemaining() }
                    }
                    pin = ""
                }
            },
            onDelete = { pin = pin.dropLast(1) },
            extra = if (state.settings.biometric && activity.biometricAvailable()) {
                {
                    IconButton(onClick = { activity.promptBiometric { AppLock.unlock() } }) {
                        Icon(Lucide.Fingerprint, stringResource(R.string.lock_use_biometric), Modifier.size(36.dp), tint = Color.White)
                    }
                }
            } else null,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = {
            if (activity.deviceSecure()) activity.confirmDeviceCredential { AppLock.disable() }
            else showNoDeviceLock = true
        }) { Text(stringResource(R.string.lock_forgot_pin), color = Color.White) }
    }

    if (showNoDeviceLock) {
        AlertDialog(
            onDismissRequest = { showNoDeviceLock = false },
            title = { Text(stringResource(R.string.lock_no_device_lock_title)) },
            text = { Text(stringResource(R.string.lock_no_device_lock_message)) },
            confirmButton = { TextButton(onClick = { showNoDeviceLock = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** Fluxo para definir um PIN novo: digitar e confirmar. */
@Composable
fun SetPinFlow(title: String, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    SubScreen(title = title, onBack = onCancel) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(if (first == null) R.string.lock_choose_pin else R.string.lock_confirm_pin),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(20.dp))
            PinDots(pin.length)
            Spacer(Modifier.height(12.dp))
            Text(if (error) stringResource(R.string.lock_pin_mismatch) else " ", color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(20.dp))
            PinPad(
                onDigit = { d ->
                    if (pin.length < AppLock.PIN_LENGTH) pin += d
                    if (pin.length == AppLock.PIN_LENGTH) {
                        val f = first
                        if (f == null) { first = pin; error = false }
                        else if (f == pin) onDone(pin)
                        else { first = null; error = true }
                        pin = ""
                    }
                },
                onDelete = { pin = pin.dropLast(1) },
            )
        }
    }
}

@Composable
fun LockSettingsScreen(nav: Navigator, activity: MainActivity) {
    val state by Store.state.collectAsStateWithLifecycle()
    val s = state.settings
    var settingPin by remember { mutableStateOf(false) }
    var showNeedDeviceLock by remember { mutableStateOf(false) }
    var showRelock by remember { mutableStateOf(false) }

    if (settingPin) {
        SetPinFlow(
            title = stringResource(if (s.lockEnabled) R.string.lock_change_pin else R.string.lock_toggle),
            onDone = { AppLock.enable(it); settingPin = false },
            onCancel = { settingPin = false },
        )
        return
    }

    SubScreen(title = stringResource(R.string.lock_title), onBack = { nav.back() }) { padding ->
        Column(Modifier.padding(padding)) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.lock_explainer_title)) },
                supportingContent = { Text(stringResource(R.string.lock_explainer)) },
            )
            SwitchRow(stringResource(R.string.lock_toggle), s.lockEnabled) { on ->
                if (on) { if (activity.deviceSecure()) settingPin = true else showNeedDeviceLock = true }
                else AppLock.disable()
            }
            if (s.lockEnabled) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.lock_change_pin)) },
                    modifier = Modifier.clickable { settingPin = true },
                )
                SwitchRow(
                    stringResource(R.string.lock_biometric_toggle), s.biometric,
                    subtitle = if (!activity.biometricAvailable()) stringResource(R.string.lock_biometric_not_enrolled) else null,
                    enabled = activity.biometricAvailable() || s.biometric,
                ) { on ->
                    if (on) activity.promptBiometric {
                        Store.update { it.copy(settings = it.settings.copy(biometric = true)) }
                    } else Store.update { it.copy(settings = it.settings.copy(biometric = false)) }
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.lock_relock_title)) },
                    supportingContent = { Text(relockLabel(s.relockSeconds)) },
                    modifier = Modifier.clickable { showRelock = true },
                )
            }
            ListItem(supportingContent = { Text(stringResource(R.string.lock_background_note)) }, headlineContent = {})
        }
    }

    if (showNeedDeviceLock) {
        AlertDialog(
            onDismissRequest = { showNeedDeviceLock = false },
            title = { Text(stringResource(R.string.lock_device_not_secure_title)) },
            text = { Text(stringResource(R.string.lock_device_not_secure_message)) },
            confirmButton = { TextButton(onClick = { showNeedDeviceLock = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
    if (showRelock) {
        val options = listOf(0, 30, 60, 300, 900)
        AlertDialog(
            onDismissRequest = { showRelock = false },
            title = { Text(stringResource(R.string.lock_relock_title)) },
            text = {
                Column {
                    options.forEach { sec ->
                        ListItem(
                            headlineContent = { Text(relockLabel(sec)) },
                            leadingContent = { RadioButton(selected = s.relockSeconds == sec, onClick = null) },
                            modifier = Modifier.clickable {
                                Store.update { it.copy(settings = it.settings.copy(relockSeconds = sec)) }
                                showRelock = false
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
private fun relockLabel(sec: Int) = when (sec) {
    0 -> stringResource(R.string.lock_relock_immediately)
    30 -> stringResource(R.string.lock_relock_30s)
    60 -> stringResource(R.string.lock_relock_1m)
    300 -> stringResource(R.string.lock_relock_5m)
    else -> stringResource(R.string.lock_relock_15m)
}
