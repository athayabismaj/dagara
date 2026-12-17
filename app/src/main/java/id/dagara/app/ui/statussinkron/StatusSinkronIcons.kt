package id.dagara.app.ui.statussinkron

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Ikon strip Offline dan tombol bundar sinkron, path persis dari `docs/design/produk/produk-dagara.html`. */
internal object StatusSinkronIcons {
    /** Awan dicoret strip Offline (garis 2). */
    val CloudOff: ImageVector by lazy {
        lineIcon(
            "StatusCloudOff",
            "M3 3l18 18M8.5 6.3A6 6 0 0 1 17.7 10H18a4 4 0 0 1 2.5 7.1M16 18H7a5 5 0 0 1-1.6-9.7",
            strokeWidth = 2f,
        )
    }

    /** Centang strip Online (garis 2). */
    val CheckStrip: ImageVector by lazy { lineIcon("StatusCheckStrip", CHECK, strokeWidth = 2f) }

    /** Centang tombol Selesai (garis 1,75). */
    val Check: ImageVector by lazy { lineIcon("StatusCheck", CHECK) }

    val Sync: ImageVector by lazy {
        lineIcon("StatusSync", "M20 11a8 8 0 0 0-14.6-4.5M4 4v3.5h3.5M4 13a8 8 0 0 0 14.6 4.5M20 20v-3.5h-3.5")
    }

    val Alert: ImageVector by lazy { lineIcon("StatusAlert", "M12 4 21.5 20h-19zM12 10v4.5M12 17.2h.01") }

    private const val CHECK = "M5 12.5l4.5 4.5L19 7"

    private fun lineIcon(name: String, pathData: String, strokeWidth: Float = 1.75f): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
