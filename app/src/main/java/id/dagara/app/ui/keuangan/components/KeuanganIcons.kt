package id.dagara.app.ui.keuangan.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Ikon garis 1.75dp Keuangan & Kas harian, disalin langsung dari SVG `keuangan-dagara.html`.
 */
internal object KeuanganIcons {
    val ClipCheck: ImageVector by lazy {
        strokeIcon("KeuanganClipCheck", "M9 3.5h6v3H9zM15 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3M9 13.5l2 2 4-4.5")
    }
    val ChartUp: ImageVector by lazy {
        strokeIcon("KeuanganChartUp", "M3 20h18M5 16l4.5-5 3.5 3 6-7M15 7h4v4")
    }
    val Inbox: ImageVector by lazy {
        strokeIcon("KeuanganInbox", "M4 13h4l1.5 3h5l1.5-3h4M4 13l2-8h12l2 8v6a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM12 4v7M9 8.5l3 3 3-3")
    }
    val Outbox: ImageVector by lazy {
        strokeIcon("KeuanganOutbox", "M4 13h4l1.5 3h5l1.5-3h4M4 13l2-8h3M15 5h3l2 8v6a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-6M12 11V3M9 5.5l3-3 3 3")
    }
    val ChevronRight: ImageVector by lazy {
        strokeIcon("KeuanganChevronRight", "M9 6l6 6-6 6")
    }
    val ChevronLeft: ImageVector by lazy {
        strokeIcon("KeuanganChevronLeft", "M15 6l-6 6 6 6")
    }
    val ChevronDown: ImageVector by lazy {
        strokeIcon("KeuanganChevronDown", "M6 9l6 6 6-6")
    }
    val Search: ImageVector by lazy {
        strokeIcon("KeuanganSearch", "M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM20 20l-4-4")
    }
    val Close: ImageVector by lazy {
        strokeIcon("KeuanganClose", "M6 6l12 12M18 6L6 18")
    }
    val Sliders: ImageVector by lazy {
        strokeIcon("KeuanganSliders", "M4 8h10M18 8h2M16 6v4M4 16h3M11 16h9M9 14v4")
    }
    val Calendar: ImageVector by lazy {
        strokeIcon("KeuanganCalendar", "M4 6h16v14H4zM4 10h16M8 3.5v4M16 3.5v4")
    }
    val Users: ImageVector by lazy {
        strokeIcon("KeuanganUsers", "M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 20a6.5 6.5 0 0 1 13 0M16 4.3a3.5 3.5 0 0 1 0 6.4M18 14.2a6.5 6.5 0 0 1 3.5 5.8")
    }
    val Check: ImageVector by lazy {
        strokeIcon("KeuanganCheck", "M5 12.5l4.5 4.5L19 7")
    }
    val Info: ImageVector by lazy {
        strokeIcon("KeuanganInfo", "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v5M12 8h.01")
    }
    val Printer: ImageVector by lazy {
        strokeIcon("KeuanganPrinter", "M7 9V3.5h10V9M7 17H4.5V9h15v8H17M7 14h10v6.5H7z")
    }
    val Wallet: ImageVector by lazy {
        strokeIcon("KeuanganWallet", "M19 7V5a1 1 0 0 0-1-1H6a2 2 0 0 0 0 4h13a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H6a2 2 0 0 1-2-2V6M16.5 14h.01")
    }
    val Box: ImageVector by lazy {
        strokeIcon("KeuanganBox", "M3 4h18v5H3zM5 9v11h14V9M10 13h4")
    }
    val Cup: ImageVector by lazy {
        strokeIcon("KeuanganCup", "M5 8h11v5.5A4.5 4.5 0 0 1 11.5 18h-2A4.5 4.5 0 0 1 5 13.5zM16 10h1.5a2.5 2.5 0 0 1 0 5H16M8.5 3.5v2M12 3.5v2")
    }
    val Truck: ImageVector by lazy {
        strokeIcon("KeuanganTruck", "M2.5 6.5h11v10h-11zM13.5 9.5h4l3 3.5v3.5h-7M5 18.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0M15 18.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0")
    }
    val Camera: ImageVector by lazy {
        strokeIcon("KeuanganCamera", "M4 8.5h3.2l1.8-2.5h6l1.8 2.5H20V19H4zM12 16.5a3 3 0 1 0 0-6 3 3 0 0 0 0 6z")
    }
    val Lock: ImageVector by lazy {
        strokeIcon("KeuanganLock", "M5 11h14v10H5zM8 11V8a4 4 0 0 1 8 0v3")
    }
    val Alert: ImageVector by lazy {
        strokeIcon("KeuanganAlert", "M12 4 21.5 20h-19zM12 10v4.5M12 17.2h.01")
    }
    val Plus: ImageVector by lazy {
        strokeIcon("KeuanganPlus", "M12 5v14M5 12h14")
    }
    val Dots: ImageVector by lazy {
        strokeIcon("KeuanganDots", "M5 12h.01M12 12h.01M19 12h.01")
    }
    val Bill: ImageVector by lazy {
        strokeIcon("KeuanganBill", "M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6")
    }
    val Flag: ImageVector by lazy {
        strokeIcon("KeuanganFlag", "M5 21V4M5 4h12l-2 4 2 4H5")
    }
    val Chat: ImageVector by lazy {
        strokeIcon("KeuanganChat", "M12 4a8 8 0 0 1 0 16c-1.3 0-2.6-.3-3.7-.9L4 20l1-4.1A8 8 0 0 1 12 4zM9 9.5c.3 2 1.8 3.9 4.2 4.8l1.3-1.2 1.6.8")
    }
    val Copy: ImageVector by lazy {
        strokeIcon("KeuanganCopy", "M9 9h10v11H9zM5 15V4h10")
    }
    val Undo: ImageVector by lazy {
        strokeIcon("KeuanganUndo", "M9 14 4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3")
    }
    val Receipt: ImageVector by lazy {
        strokeIcon("KeuanganReceipt", "M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6M9 16h3")
    }
    val Swap: ImageVector by lazy {
        strokeIcon("KeuanganSwap", "M7 4 3 8l4 4M3 8h14M17 20l4-4-4-4M21 16H7")
    }

    private fun strokeIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
}
