package io.github.lanwake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Topo em gradiente das abas principais (mesmo estilo da tela inicial). */
@Composable
fun TabHeader(title: String, subtitle: String? = null, actions: @Composable () -> Unit = {}) {
    LightStatusBarIcons()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(LocalBrandGradient.current)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            }
        }
        actions()
    }
}

/** Quadrado arredondado com gradiente e ícone branco. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).background(deviceGradient(color), RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size * 0.52f), tint = Color.White)
    }
}

/** Grupo de linhas dentro de um card arredondado. */
@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (LocalDarkTheme.current) 0.dp else 1.dp,
    ) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
fun GroupDivider() {
    HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

val TransparentListColors @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Linha de configuração com ícone colorido; mostra uma seta quando é clicável e não tem outro controle. */
@Composable
fun SettingRow(
    icon: ImageVector,
    color: Color,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        leadingContent = { IconTile(icon, color, 38.dp) },
        headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
        supportingContent = if (subtitle == null && below == null) null else {
            {
                Column {
                    subtitle?.let { Text(it) }
                    below?.invoke()
                }
            }
        },
        trailingContent = trailing ?: if (onClick != null) {
            { Icon(Lucide.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else null,
        colors = TransparentListColors,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}


/** Card de item de lista (agendamentos, monitores, comandos, chaves). */
@Composable
fun ListCard(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.large
    val color = MaterialTheme.colorScheme.surfaceContainer
    val elevation = if (LocalDarkTheme.current) 0.dp else 1.dp
    val m = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = m, shape = shape, color = color, shadowElevation = elevation) {
            Column(content = content)
        }
    } else {
        Surface(modifier = m, shape = shape, color = color, shadowElevation = elevation) { Column(content = content) }
    }
}

/** Cores fixas de cada ferramenta/configuração (índices de DevicePalette). */
object Tint {
    val Orange get() = DevicePalette[0]
    val Green get() = DevicePalette[1]
    val Pink get() = DevicePalette[2]
    val Cyan get() = DevicePalette[3]
    val Amber get() = DevicePalette[4]
    val Red get() = DevicePalette[5]
    val Violet get() = DevicePalette[6]
    val Blue get() = DevicePalette[7]
}

