package id.dagara.app.ui.kategorisatuan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/** Ukuran dari `docs/design/kategori-satuan/` (px = dp). */
internal object KategoriSatuanDimens {
    val headerPhone = 56.dp
    val headerTablet = 64.dp
    val iconButton = 44.dp
    val iconButtonCorner = 12.dp
    val tabHeight = 48.dp
    val tabIndicator = 3.dp
    val tabGapTablet = 32.dp
    val countPill = 20.dp
    val searchField = 40.dp
    val searchClose = 36.dp
    val addButtonTablet = 44.dp
    val fab = 56.dp
    val cardCorner = 12.dp
    val rowPhoneMin = 64.dp
    val rowTabletMin = 56.dp
    val tableHeader = 40.dp
    val symbolColumn = 140.dp
    val usageColumn = 160.dp
    val chevron = 20.dp
    val phoneGutter = 16.dp
    val tabletGutterMin = 32.dp
    val tabletColumnMax = 960.dp
    val phoneListBottom = 120.dp
    val tabletListBottom = 48.dp
    val emptyIconBox = 56.dp
    val notFoundTopPhone = 64.dp
    val notFoundTopTablet = 96.dp
    val button = 48.dp
    val buttonCorner = 10.dp

    /** Tepi kiri/kanan kolom tablet: `max(32, (lebar − 960) / 2)`; header, tab, dan daftar memakainya. */
    fun tabletGutter(areaWidth: Dp): Dp = max(tabletGutterMin, (areaWidth - tabletColumnMax) / 2)
}

/** Ikon garis dari `kategori-satuan-dagara.html` (garis 1,8; tanda tambah 2). */
internal object KategoriSatuanIcons {
    val Back: ImageVector by lazy { line("KsBack", "M19 12H5M11 6l-6 6 6 6") }
    val Search: ImageVector by lazy {
        line("KsSearch", "M17.5 11a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0zM20 20l-4.4-4.4")
    }
    val Close: ImageVector by lazy { line("KsClose", "M6 6l12 12M18 6L6 18") }
    val Chevron: ImageVector by lazy { line("KsChevron", "M9 6l6 6-6 6") }
    val Plus: ImageVector by lazy { line("KsPlus", "M12 5v14M5 12h14", width = 2f) }
    val Folder: ImageVector by lazy {
        line(
            "KsFolder",
            "M4 7.5A1.5 1.5 0 0 1 5.5 6h4l2 2h7A1.5 1.5 0 0 1 20 9.5v8a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 17.5z",
        )
    }
    val Bag: ImageVector by lazy {
        line(
            "KsBag",
            "M5 8h14l-1.2 10.2a1.5 1.5 0 0 1-1.5 1.3H7.7a1.5 1.5 0 0 1-1.5-1.3zM9 8a3 3 0 0 1 6 0",
        )
    }
    val Trash: ImageVector by lazy {
        line(
            "KsTrash",
            "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2",
        )
    }
    val Alert: ImageVector by lazy {
        line("KsAlert", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0zM12 7.5v5M12 16.1v.01")
    }

    private fun line(name: String, pathData: String, width: Float = 1.8f): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
