package io.github.lanwake.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceIcon
import kotlin.math.abs

// Mesma identidade visual da versão Android (ui/Theme.kt).

internal val BrandPurple = Color(0xFF7C4DFF)
internal val BrandBlue = Color(0xFF2979FF)
internal val OnlineGreen = Color(0xFF16A34A)

internal val IosLightColors = lightColorScheme(
    primary = Color(0xFF6A3DF5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E0FF), onPrimaryContainer = Color(0xFF22005D),
    secondary = Color(0xFF2266E8), onSecondary = Color.White,
    background = Color(0xFFF5F3FC), onBackground = Color(0xFF1B1A24),
    surface = Color(0xFFF5F3FC), onSurface = Color(0xFF1B1A24),
    surfaceVariant = Color(0xFFE6E2F2), onSurfaceVariant = Color(0xFF5B5870),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEFECF8), surfaceContainerHighest = Color(0xFFE8E4F4),
    outline = Color(0xFF8C889F), outlineVariant = Color(0xFFD6D2E4),
)

internal val IosDarkColors = darkColorScheme(
    primary = Color(0xFFB9A5FF), onPrimary = Color(0xFF2A0F78),
    primaryContainer = Color(0xFF4F2FD0), onPrimaryContainer = Color(0xFFE8E0FF),
    secondary = Color(0xFF9DBEFF), onSecondary = Color(0xFF002E6E),
    background = Color(0xFF0E0D16), onBackground = Color(0xFFE7E4F2),
    surface = Color(0xFF0E0D16), onSurface = Color(0xFFE7E4F2),
    surfaceVariant = Color(0xFF2B2938), onSurfaceVariant = Color(0xFFC3BFD6),
    surfaceContainer = Color(0xFF1B1A27), surfaceContainerHigh = Color(0xFF242332), surfaceContainerHighest = Color(0xFF2E2C3D),
    outline = Color(0xFF8E8AA3), outlineVariant = Color(0xFF3A3849),
)

internal fun brandGradient(dark: Boolean) =
    if (dark) Brush.linearGradient(listOf(Color(0xFF5B2DE0), Color(0xFF1C5BD8)))
    else Brush.linearGradient(listOf(BrandPurple, BrandBlue))

internal val IosShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

internal val IosTypography: Typography = Typography().let { t ->
    fun TextStyle.w(w: Int) = copy(fontWeight = FontWeight(w))
    t.copy(
        headlineMedium = t.headlineMedium.w(800), titleLarge = t.titleLarge.w(700),
        titleMedium = t.titleMedium.w(700), labelLarge = t.labelLarge.w(700),
    )
}

internal val DevicePalette = listOf(
    Color(0xFFFF7A3D), Color(0xFF22C55E), Color(0xFFEC4899), Color(0xFF06B6D4),
    Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFF8B5CF6), Color(0xFF3B82F6),
)

internal fun deviceColorIndex(d: Device): Int =
    if (d.color in DevicePalette.indices) d.color else abs(d.id.hashCode()) % DevicePalette.size

internal fun deviceColor(d: Device) = DevicePalette[deviceColorIndex(d)]

internal fun Color.deeper(f: Float = 0.72f) = Color(red * f, green * f, blue * f, alpha)

internal fun deviceGradient(c: Color) = Brush.linearGradient(listOf(c, c.deeper()))

internal val DeviceIcon.vector: ImageVector
    get() = when (this) {
        DeviceIcon.PC -> Lucide.Monitor
        DeviceIcon.LAPTOP -> Lucide.Laptop
        DeviceIcon.SERVER -> Lucide.Server
        DeviceIcon.NAS -> Lucide.HardDrive
        DeviceIcon.TV -> Lucide.Tv
        DeviceIcon.CONSOLE -> Lucide.Gamepad2
        DeviceIcon.RASPBERRY -> Lucide.Cpu
        DeviceIcon.OTHER -> Lucide.MonitorSmartphone
    }

internal val DeviceIcon.label: String
    get() = when (this) {
        DeviceIcon.PC -> "PC"
        DeviceIcon.LAPTOP -> tr("Notebook", "Laptop")
        DeviceIcon.SERVER -> tr("Servidor", "Server")
        DeviceIcon.NAS -> "NAS"
        DeviceIcon.TV -> "TV"
        DeviceIcon.CONSOLE -> "Console"
        DeviceIcon.RASPBERRY -> "Raspberry"
        DeviceIcon.OTHER -> tr("Outro", "Other")
    }

@Composable
internal fun DeviceBadge(icon: DeviceIcon, color: Color, size: Dp = 52.dp) {
    Box(
        Modifier.size(size).background(deviceGradient(color), RoundedCornerShape(size * 0.34f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.vector, null, Modifier.size(size * 0.52f), tint = Color.White)
    }
}
