package id.dagara.app.ui.produk

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Ikon garis halaman Produk, path persis dari `docs/design/produk-dagara`, garis 1,75. */
internal object ProdukIcons {
    val Package: ImageVector by lazy {
        lineIcon("ProdukPackage", "M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9")
    }
    val PriceTag: ImageVector by lazy {
        lineIcon(
            "ProdukPriceTag",
            "M3 12.2V4a1 1 0 0 1 1-1h8.2a1 1 0 0 1 .7.3l7.8 7.8a1 1 0 0 1 0 1.4l-8.2 8.2a1 1 0 0 1-1.4 0L3.3 12.9a1 1 0 0 1-.3-.7zM8 8h.01",
        )
    }
    val Folder: ImageVector by lazy {
        lineIcon(
            "ProdukFolder",
            "M3 7.5A1.5 1.5 0 0 1 4.5 6h4l2 2h9A1.5 1.5 0 0 1 21 9.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18.5z",
        )
    }
    val Clipboard: ImageVector by lazy {
        lineIcon(
            "ProdukClipboard",
            "M9 3.5h6v3H9zM15 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3M8.5 11h7M8.5 15h5",
        )
    }
    val Plus: ImageVector by lazy { lineIcon("ProdukPlus", "M12 5v14M5 12h14") }
    val Minus: ImageVector by lazy { lineIcon("ProdukMinus", "M5 12h14") }
    val Document: ImageVector by lazy {
        lineIcon("ProdukDocument", "M6 3h8l4 4v14H6zM14 3v4h4M9 11h6M9 14.5h6M9 18h4")
    }
    val ChevronRight: ImageVector by lazy { lineIcon("ProdukChevronRight", "M9 6l6 6-6 6") }

    val Barcode: ImageVector by lazy {
        lineIcon("ProdukBarcode", "M4 6v12M7 6v12M10.5 6v12M13 6v12M16.5 6v12M20 6v12")
    }
    val Pencil: ImageVector by lazy {
        lineIcon("ProdukPencil", "M4 20h4l10.5-10.5a2.1 2.1 0 0 0-3-3L5 17v3zM14 7.5l3 3")
    }

    /** Kotak arsip untuk produk tanpa foto. */
    val Box: ImageVector by lazy { lineIcon("ProdukBox", "M3 4h18v5H3zM5 9v11h14V9M10 13h4") }
    val PlusMinus: ImageVector by lazy {
        lineIcon("ProdukPlusMinus", "M7.5 4.5v6M4.5 7.5h6M13.5 16.5h6M18 6L6 18")
    }

    private fun lineIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
