package io.github.lanwake.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceIcon

@Composable
internal fun IosDeviceCard(
    d: Device,
    online: Boolean?,
    sending: Boolean,
    dark: Boolean,
    onEdit: () -> Unit,
    onWake: () -> Unit,
    canShutdown: Boolean = false,
    shuttingDown: Boolean = false,
    onShutdown: () -> Unit = {},
) {
    val color = deviceColor(d)
    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (dark) 0.dp else 2.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeviceBadge(d.icon, color)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        d.host.ifBlank { d.mac }, style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (d.host.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        val c = if (online == true) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            Modifier.background(c.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(7.dp).background(c, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (online) {
                                    true -> tr("Ligado", "On")
                                    false -> tr("Desligado", "Off")
                                    null -> tr("Verificando…", "Checking…")
                                },
                                style = MaterialTheme.typography.labelMedium, color = c,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val isOn = online == true && !sending
            Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(52.dp).clip(CircleShape)
                    .then(
                        if (isOn) Modifier.background(OnlineGreen.copy(alpha = 0.14f))
                        else Modifier.background(deviceGradient(color))
                    )
                    .clickable(enabled = !sending, onClick = onWake),
                contentAlignment = Alignment.Center,
            ) {
                val fg = if (isOn) OnlineGreen else Color.White
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        sending -> CircularProgressIndicator(Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
                        isOn -> Icon(Lucide.CircleCheck, null, tint = fg, modifier = Modifier.size(20.dp))
                        else -> Icon(Lucide.Power, null, tint = fg, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            sending -> tr("LIGANDO…", "WAKING UP…")
                            isOn -> tr("JÁ ESTÁ LIGADO", "ALREADY ON")
                            else -> tr("LIGAR", "WAKE UP")
                        },
                        style = MaterialTheme.typography.labelLarge, color = fg,
                    )
                }
            }
            if (canShutdown) {
                Spacer(Modifier.width(10.dp))
                val red = Color(0xFFEF4444)
                Box(
                    Modifier.size(52.dp).clip(CircleShape)
                        .background(if (online != false) red.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(enabled = !shuttingDown, onClick = onShutdown),
                    contentAlignment = Alignment.Center,
                ) {
                    if (shuttingDown) CircularProgressIndicator(Modifier.size(20.dp), color = red, strokeWidth = 2.dp)
                    else Icon(Lucide.PowerOff, tr("Desligar", "Shut down"), tint = if (online != false) red else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
        }
    }
}

@Composable
internal fun AppearancePicker(
    name: String,
    colorIdx: Int,
    onColor: (Int) -> Unit,
    icon: DeviceIcon,
    onIcon: (DeviceIcon) -> Unit,
) {
    val color = DevicePalette[colorIdx]
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeviceBadge(icon, color, 60.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(name.ifBlank { tr("Nome", "Name") }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(icon.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("Cor", "Color"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DevicePalette.forEachIndexed { i, c ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(deviceGradient(c)).clickable { onColor(i) },
                        contentAlignment = Alignment.Center,
                    ) { if (i == colorIdx) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Color.White) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("Ícone", "Icon"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            DeviceIcon.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { ic ->
                        val sel = ic == icon
                        Column(
                            Modifier.width(72.dp).clip(MaterialTheme.shapes.medium)
                                .background(if (sel) color.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable { onIcon(ic) }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(ic.vector, null, tint = if (sel) color else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                ic.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                color = if (sel) color else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
