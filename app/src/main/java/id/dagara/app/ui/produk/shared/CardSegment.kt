package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.produk.ProdukDimens

/** Potongan kartu: tepi kiri/kanan selalu, sudut dan tepi atas/bawah hanya di ujung, garis pemisah di antaranya. */
internal fun Modifier.cardSegment(isFirst: Boolean, isLast: Boolean, background: Color, line: Color): Modifier {
    val radius = ProdukDimens.sudutKartu
    val top = if (isFirst) radius else 0.dp
    val bottom = if (isLast) radius else 0.dp
    return clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
        .background(background)
        .drawWithContent {
            drawContent()
            val stroke = 1.dp.toPx()
            val r = radius.toPx()
            // Tepi atas/bawah baris tengah digeser ke luar bidang gambar sehingga tidak terlihat.
            val y0 = if (isFirst) stroke / 2 else -2 * r
            val y1 = if (isLast) size.height - stroke / 2 else size.height + 2 * r
            drawRoundRect(
                color = line,
                topLeft = Offset(stroke / 2, y0),
                size = Size(size.width - stroke, y1 - y0),
                cornerRadius = CornerRadius(r - stroke / 2),
                style = Stroke(stroke),
            )
            if (!isFirst) drawLine(line, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
        }
}
