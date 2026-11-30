package io.github.lanwake.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lanwake.R
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceIcon
import io.github.lanwake.data.Store
import io.github.lanwake.data.ThemeMode
import kotlin.math.abs

// ---------- Paleta da marca ----------

val BrandPurple = Color(0xFF7C4DFF)
val BrandBlue = Color(0xFF2979FF)
val BrandPink = Color(0xFFE040FB)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6A3DF5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E0FF),
    onPrimaryContainer = Color(0xFF22005D),
    secondary = Color(0xFF2266E8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6FF),
    onSecondaryContainer = Color(0xFF001A45),
    tertiary = Color(0xFFE2551F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCCD),
    onTertiaryContainer = Color(0xFF3A0B00),
    background = Color(0xFFF5F3FC),
    onBackground = Color(0xFF1B1A24),
    surface = Color(0xFFF5F3FC),
    onSurface = Color(0xFF1B1A24),
    surfaceVariant = Color(0xFFE6E2F2),
    onSurfaceVariant = Color(0xFF5B5870),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAFF),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEFECF8),
    surfaceContainerHighest = Color(0xFFE8E4F4),
    outline = Color(0xFF8C889F),
    outlineVariant = Color(0xFFD6D2E4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB9A5FF),
    onPrimary = Color(0xFF2A0F78),
    primaryContainer = Color(0xFF4F2FD0),
    onPrimaryContainer = Color(0xFFE8E0FF),
    secondary = Color(0xFF9DBEFF),
    onSecondary = Color(0xFF002E6E),
    secondaryContainer = Color(0xFF1F4FB0),
    onSecondaryContainer = Color(0xFFDCE6FF),
    tertiary = Color(0xFFFFA27A),
    onTertiary = Color(0xFF581D00),
    tertiaryContainer = Color(0xFF8A3510),
    onTertiaryContainer = Color(0xFFFFDCCD),
    background = Color(0xFF0E0D16),
    onBackground = Color(0xFFE7E4F2),
    surface = Color(0xFF0E0D16),
    onSurface = Color(0xFFE7E4F2),
    surfaceVariant = Color(0xFF2B2938),
    onSurfaceVariant = Color(0xFFC3BFD6),
    surfaceContainerLowest = Color(0xFF09080F),
    surfaceContainerLow = Color(0xFF15141F),
    surfaceContainer = Color(0xFF1B1A27),
    surfaceContainerHigh = Color(0xFF242332),
    surfaceContainerHighest = Color(0xFF2E2C3D),
    outline = Color(0xFF8E8AA3),
    outlineVariant = Color(0xFF3A3849),
)

/** Cores que o usuário escolhe para cada dispositivo. */
val DevicePalette = listOf(
    Color(0xFFFF7A3D), // laranja
    Color(0xFF22C55E), // verde
    Color(0xFFEC4899), // rosa
    Color(0xFF06B6D4), // ciano
    Color(0xFFF59E0B), // âmbar
    Color(0xFFEF4444), // vermelho
    Color(0xFF8B5CF6), // violeta
    Color(0xFF3B82F6), // azul
)

fun deviceColorIndex(d: Device): Int =
    if (d.color in DevicePalette.indices) d.color else abs(d.id.hashCode()) % DevicePalette.size

fun deviceColor(d: Device): Color = DevicePalette[deviceColorIndex(d)]

/** Versão mais escura de uma cor, para o fim dos gradientes. */
fun Color.deeper(f: Float = 0.72f) = Color(red * f, green * f, blue * f, alpha)

fun deviceGradient(c: Color) = Brush.linearGradient(listOf(c, c.deeper()))

val DeviceIcon.vector: ImageVector
    get() = when (this) {
        DeviceIcon.PC -> Icons.Filled.DesktopWindows
        DeviceIcon.LAPTOP -> Icons.Filled.Laptop
        DeviceIcon.SERVER -> Icons.Filled.Dns
        DeviceIcon.NAS -> Icons.Filled.Storage
        DeviceIcon.TV -> Icons.Filled.Tv
        DeviceIcon.CONSOLE -> Icons.Filled.SportsEsports
        DeviceIcon.RASPBERRY -> Icons.Filled.DeveloperBoard
        DeviceIcon.OTHER -> Icons.Filled.Devices
    }

val DeviceIcon.label: Int
    get() = when (this) {
        DeviceIcon.PC -> R.string.icon_pc
        DeviceIcon.LAPTOP -> R.string.icon_laptop
        DeviceIcon.SERVER -> R.string.icon_server
        DeviceIcon.NAS -> R.string.icon_nas
        DeviceIcon.TV -> R.string.icon_tv
        DeviceIcon.CONSOLE -> R.string.icon_console
        DeviceIcon.RASPBERRY -> R.string.icon_raspberry
        DeviceIcon.OTHER -> R.string.icon_other
    }

/** Quadrado arredondado com gradiente na cor do dispositivo e o ícone em branco. */
@Composable
fun DeviceBadge(icon: DeviceIcon, color: Color, size: Dp = 52.dp) {
    Box(
        Modifier.size(size).background(deviceGradient(color), RoundedCornerShape(size * 0.34f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.vector, null, Modifier.size(size * 0.52f), tint = Color.White)
    }
}

// ---------- Gradiente da marca (segue o esquema dinâmico quando ativo) ----------

val LocalBrandGradient = staticCompositionLocalOf {
    Brush.linearGradient(listOf(BrandPurple, BrandBlue))
}

/** Cor de destaque sobre fundo branco (pílulas dentro do topo em gradiente). */
val LocalBrandAccent = staticCompositionLocalOf { BrandPurple }

/** true quando o tema atual é escuro. */
val LocalDarkTheme = compositionLocalOf { false }

// ---------- Tipografia ----------

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(
    R.font.plus_jakarta_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Jakarta = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))

private val LanWakeTypography: Typography = Typography().let { t ->
    fun TextStyle.j(w: Int? = null) = copy(fontFamily = Jakarta, fontWeight = w?.let { FontWeight(it) } ?: fontWeight)
    t.copy(
        displayLarge = t.displayLarge.j(700), displayMedium = t.displayMedium.j(700), displaySmall = t.displaySmall.j(700),
        headlineLarge = t.headlineLarge.j(800), headlineMedium = t.headlineMedium.j(800), headlineSmall = t.headlineSmall.j(700),
        titleLarge = t.titleLarge.j(700), titleMedium = t.titleMedium.j(700), titleSmall = t.titleSmall.j(600),
        bodyLarge = t.bodyLarge.j(), bodyMedium = t.bodyMedium.j(), bodySmall = t.bodySmall.j(),
        labelLarge = t.labelLarge.j(700), labelMedium = t.labelMedium.j(600), labelSmall = t.labelSmall.j(600),
    )
}

private val LanWakeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LanWakeTheme(content: @Composable () -> Unit) {
    val state by Store.state.collectAsStateWithLifecycle()
    val dark = when (state.settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val dynamic = state.settings.dynamicColor && Build.VERSION.SDK_INT >= 31
    val colors: ColorScheme = when {
        dynamic && dark -> dynamicDarkColorScheme(context)
        dynamic -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    val gradient = if (dynamic) {
        Brush.linearGradient(listOf(colors.primaryContainer.deeper(if (dark) 1f else 0.6f), colors.secondary.deeper(if (dark) 0.6f else 0.85f)))
    } else if (dark) {
        Brush.linearGradient(listOf(Color(0xFF5B2DE0), Color(0xFF1C5BD8)))
    } else {
        Brush.linearGradient(listOf(BrandPurple, BrandBlue))
    }

    // Ícones da barra de status conforme o tema
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(dark) {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = !dark
                WindowCompat.getInsetsController(w, view).isAppearanceLightNavigationBars = !dark
            }
            onDispose {}
        }
    }

    val accent = if (dynamic) dynamicLightColorScheme(context).primary else BrandPurple
    CompositionLocalProvider(LocalBrandGradient provides gradient, LocalDarkTheme provides dark, LocalBrandAccent provides accent) {
        MaterialTheme(colorScheme = colors, typography = LanWakeTypography, shapes = LanWakeShapes) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
        }
    }
}

/** Força ícones claros na barra de status enquanto a tela com topo em gradiente estiver visível. */
@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    val dark = LocalDarkTheme.current
    if (view.isInEditMode) return
    DisposableEffect(dark) {
        val ctrl = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        ctrl?.isAppearanceLightStatusBars = false
        onDispose { ctrl?.isAppearanceLightStatusBars = !dark }
    }
}
