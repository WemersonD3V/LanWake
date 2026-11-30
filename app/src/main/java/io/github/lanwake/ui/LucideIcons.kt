package io.github.lanwake.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Ícones de linha do Lucide (https://lucide.dev, licença ISC; veja licenses/Lucide-ISC.txt).
 * Gerado a partir de lucide-static 0.460.0. Traço de 2px com pontas arredondadas.
 */
private fun lucide(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

object Lucide {
    val ArrowDown: ImageVector by lazy {
        lucide("ArrowDown",
        "M12 5v14",
        "m19 12-7 7-7-7",
        )
    }

    val ArrowLeft: ImageVector by lazy {
        lucide("ArrowLeft",
        "m12 19-7-7 7-7",
        "M19 12H5",
        )
    }

    val ArrowUp: ImageVector by lazy {
        lucide("ArrowUp",
        "m5 12 7-7 7 7",
        "M12 19V5",
        )
    }

    val Check: ImageVector by lazy {
        lucide("Check",
        "M20 6 9 17l-5-5",
        )
    }

    val CircleCheck: ImageVector by lazy {
        lucide("CircleCheck",
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
        "m9 12 2 2 4-4",
        )
    }

    val Cpu: ImageVector by lazy {
        lucide("Cpu",
        "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z",
        "M10 9h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1Z",
        "M15 2v2",
        "M15 20v2",
        "M2 15h2",
        "M2 9h2",
        "M20 15h2",
        "M20 9h2",
        "M9 2v2",
        "M9 20v2",
        )
    }

    val EllipsisVertical: ImageVector by lazy {
        lucide("EllipsisVertical",
        "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M11 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M11 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    val Gamepad2: ImageVector by lazy {
        lucide("Gamepad2",
        "M6 11L10 11",
        "M8 9L8 13",
        "M15 12L15.01 12",
        "M18 10L18.01 10",
        "M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.017.152C2.604 9.416 2 14.456 2 16a3 3 0 0 0 3 3c1 0 1.5-.5 2-1l1.414-1.414A2 2 0 0 1 9.828 16h4.344a2 2 0 0 1 1.414.586L17 18c.5.5 1 1 2 1a3 3 0 0 0 3-3c0-1.545-.604-6.584-.685-7.258-.007-.05-.011-.1-.017-.151A4 4 0 0 0 17.32 5z",
        )
    }

    val HardDrive: ImageVector by lazy {
        lucide("HardDrive",
        "M22 12L2 12",
        "M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z",
        "M6 16L6.01 16",
        "M10 16L10.01 16",
        )
    }

    val Laptop: ImageVector by lazy {
        lucide("Laptop",
        "M20 16V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v9m16 0H4m16 0 1.28 2.55a1 1 0 0 1-.9 1.45H3.62a1 1 0 0 1-.9-1.45L4 16",
        )
    }

    val MonitorSmartphone: ImageVector by lazy {
        lucide("MonitorSmartphone",
        "M18 8V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h8",
        "M10 19v-3.96 3.15",
        "M7 19h5",
        "M18 12h2a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2Z",
        )
    }

    val Monitor: ImageVector by lazy {
        lucide("Monitor",
        "M4 3h16a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2Z",
        "M8 21L16 21",
        "M12 17L12 21",
        )
    }

    val Pencil: ImageVector by lazy {
        lucide("Pencil",
        "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
        "m15 5 4 4",
        )
    }

    val Plus: ImageVector by lazy {
        lucide("Plus",
        "M5 12h14",
        "M12 5v14",
        )
    }

    val Power: ImageVector by lazy {
        lucide("Power",
        "M12 2v10",
        "M18.4 6.6a9 9 0 1 1-12.77.04",
        )
    }

    val Radar: ImageVector by lazy {
        lucide("Radar",
        "M19.07 4.93A10 10 0 0 0 6.99 3.34",
        "M4 6h.01",
        "M2.29 9.62A10 10 0 1 0 21.31 8.35",
        "M16.24 7.76A6 6 0 1 0 8.23 16.67",
        "M12 18h.01",
        "M17.99 11.66A6 6 0 0 1 15.77 16.67",
        "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        "m13.41 10.59 5.66-5.66",
        )
    }

    val RefreshCw: ImageVector by lazy {
        lucide("RefreshCw",
        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
        "M21 3v5h-5",
        "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
        "M8 16H3v5",
        )
    }

    val Server: ImageVector by lazy {
        lucide("Server",
        "M4 2h16a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2Z",
        "M4 14h16a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2Z",
        "M6 6L6.01 6",
        "M6 18L6.01 18",
        )
    }

    val Settings: ImageVector by lazy {
        lucide("Settings",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }

    val Trash2: ImageVector by lazy {
        lucide("Trash2",
        "M3 6h18",
        "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
        "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
        "M10 11L10 17",
        "M14 11L14 17",
        )
    }

    val Tv: ImageVector by lazy {
        lucide("Tv",
        "M4 7h16a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2Z",
        "M17 2L12 7L7 2",
        )
    }

    val Wrench: ImageVector by lazy {
        lucide("Wrench",
        "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z",
        )
    }
}
