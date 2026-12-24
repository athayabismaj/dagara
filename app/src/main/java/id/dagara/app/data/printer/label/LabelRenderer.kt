package id.dagara.app.data.printer.label

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import id.dagara.app.R
import id.dagara.app.data.printer.RasterMonoImage

/** Satu baris tulisan label dalam satuan [LabelLayout]; [x] adalah tepi kiri, atau tepi kanan bila [alignRight]. */
data class LabelText(
    val text: String,
    val x: Float,
    val top: Float,
    val bottom: Float,
    val baseline: Float,
    val size: Float,
    val style: LabelTextStyle,
    val alignRight: Boolean = false,
    val isStruck: Boolean = false,
)

enum class LabelTextStyle(val weight: Int?) { REGULAR(600), BOLD(800), CODE(null) }

/**
 * Letak semua isi label pada bidang 384 x 272. Dihitung sekali lalu diperbesar atau diperkecil, jadi pratinjau,
 * thermal, dan PDF punya baris dan ukuran yang sama.
 */
class LabelLayout(
    val content: LabelContent,
    val texts: List<LabelText>,
    val barcodeTop: Float,
    val barcodeBottom: Float,
    val barcode: LabelBarcode?,
) {
    companion object {
        const val WIDTH = 384f
        const val HEIGHT = 272f
    }
}

/** Menyusun dan menggambar label; dipakai pratinjau, cetak thermal, dan PDF. Tidak aman dipakai bersamaan. */
class LabelRenderer(typeface: Typeface) {
    // Satu Paint per gaya: ketebalan huruf variabel hilang bila Typeface sebuah Paint diganti-ganti.
    private val paints: Map<LabelTextStyle, Paint> = LabelTextStyle.entries.associateWith { style ->
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            color = Color.BLACK
            this.typeface = if (style == LabelTextStyle.CODE) Typeface.MONOSPACE else typeface
            style.weight?.let { fontVariationSettings = "'wght' $it" }
        }
    }
    private val barPaint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
    }

    fun layout(content: LabelContent): LabelLayout {
        val texts = mutableListOf<LabelText>()
        var top = 0f
        fun line(text: String, size: Float, height: Float, style: LabelTextStyle, isStruck: Boolean = false) {
            texts += textAt(text, 0f, top, height, size, style, isStruck = isStruck)
            top += height
        }

        if (content.storeName.isNotBlank()) {
            line(fitted(content.storeName, STORE_SIZE, LabelTextStyle.REGULAR), STORE_SIZE, 22f, LabelTextStyle.REGULAR)
        }
        wrapLabelText(content.productName.trim(), LabelLayout.WIDTH, MAX_NAME_LINES) { measure(it, NAME_SIZE, LabelTextStyle.BOLD) }
            .forEach { line(it, NAME_SIZE, 31f, LabelTextStyle.BOLD) }
        content.price?.let { price ->
            price.originalAmount?.let { line(labelRupiah(it), SMALL_SIZE, 22f, LabelTextStyle.REGULAR, isStruck = true) }
            texts += priceLine(labelRupiah(price.amount), content.perUnit, top)
            top += PRICE_HEIGHT
            price.taxNote?.let { line(fitted(it, SMALL_SIZE, LabelTextStyle.REGULAR), SMALL_SIZE, 20f, LabelTextStyle.REGULAR) }
        }

        val codeTop = LabelLayout.HEIGHT - CODE_HEIGHT
        texts += codeLine(content, codeTop)
        return LabelLayout(
            content = content,
            texts = texts,
            barcodeTop = minOf(top + BARCODE_GAP, codeTop - MIN_BARCODE_HEIGHT).coerceAtLeast(codeTop - MAX_BARCODE_HEIGHT),
            barcodeBottom = codeTop - 2f,
            barcode = if (content.withBarcode) LabelBarcode.of(content.sku) else null,
        )
    }

    /**
     * Menggambar label dengan sudut kiri atas di (0, 0). [zoom] memperbesar hasil cetak [paper] tanpa mengubah
     * susunannya; 1 = persis seperti yang dikirim ke printer.
     */
    fun draw(canvas: Canvas, layout: LabelLayout, paper: LabelPaper, zoom: Float = 1f) {
        val scale = paper.scale * zoom
        canvas.save()
        canvas.scale(scale, scale)
        layout.texts.forEach { drawText(canvas, it) }
        canvas.restore()
        val barcode = layout.barcode ?: return
        val module = paper.moduleFor(barcode) ?: return
        drawBars(canvas, barcode, paper, module, zoom, layout.barcodeTop * scale, layout.barcodeBottom * scale)
    }

    private fun drawBars(
        canvas: Canvas,
        barcode: LabelBarcode,
        paper: LabelPaper,
        module: Float,
        zoom: Float,
        top: Float,
        bottom: Float,
    ) {
        val margin = (paper.width - barcode.bars.size * module) / 2
        // Kertas thermal: mulai dari titik utuh, supaya tepi garis tidak jatuh di antara dua titik.
        val left = if (paper.wholeModules) kotlin.math.floor(margin) else margin
        var index = 0
        while (index < barcode.bars.size) {
            val start = index
            while (index < barcode.bars.size && barcode.bars[index] == barcode.bars[start]) index++
            if (barcode.bars[start]) {
                canvas.drawRect((left + start * module) * zoom, top, (left + index * module) * zoom, bottom, barPaint)
            }
        }
    }

    private fun drawText(canvas: Canvas, line: LabelText) {
        val textPaint = paint(line.size, line.style)
        val width = textPaint.measureText(line.text)
        val x = if (line.alignRight) line.x - width else line.x
        canvas.drawText(line.text, x, line.baseline, textPaint)
        if (line.isStruck) {
            val middle = line.baseline - line.size * 0.33f
            canvas.drawRect(x, middle - 1f, x + width, middle + 1f, barPaint)
        }
    }

    /** Harga mengecil sampai muat satu baris bersama satuannya; satuan tidak pernah dibuang. */
    private fun priceLine(amount: String, perUnit: String, top: Float): List<LabelText> {
        val unit = fitted(perUnit, UNIT_SIZE, LabelTextStyle.REGULAR, LabelLayout.WIDTH / 2)
        val gap = if (unit.isEmpty()) 0f else 8f
        val room = LabelLayout.WIDTH - gap - measure(unit, UNIT_SIZE, LabelTextStyle.REGULAR)
        val size = minOf(PRICE_SIZE, PRICE_SIZE * room / measure(amount, PRICE_SIZE, LabelTextStyle.BOLD))
        val price = textAt(amount, 0f, top, PRICE_HEIGHT, size, LabelTextStyle.BOLD)
        if (unit.isEmpty()) return listOf(price)
        val unitX = measure(amount, size, LabelTextStyle.BOLD) + gap
        return listOf(price, price.copy(text = unit, x = unitX, size = UNIT_SIZE, style = LabelTextStyle.REGULAR))
    }

    /** SKU di bawah barcode; label tanpa harga menyebut satuannya di kanan. */
    private fun codeLine(content: LabelContent, top: Float): List<LabelText> {
        val unit = if (content.price == null) fitted(content.unitName.trim(), SMALL_SIZE, LabelTextStyle.REGULAR, LabelLayout.WIDTH / 3) else ""
        val room = LabelLayout.WIDTH - if (unit.isEmpty()) 0f else measure(unit, SMALL_SIZE, LabelTextStyle.REGULAR) + 12f
        val size = minOf(CODE_SIZE, CODE_SIZE * room / measure(content.sku, CODE_SIZE, LabelTextStyle.CODE).coerceAtLeast(1f))
        val code = textAt(content.sku, 0f, top, CODE_HEIGHT, size, LabelTextStyle.CODE)
        if (unit.isEmpty()) return listOf(code)
        return listOf(
            code,
            textAt(unit, LabelLayout.WIDTH, top, CODE_HEIGHT, SMALL_SIZE, LabelTextStyle.REGULAR).copy(alignRight = true),
        )
    }

    private fun textAt(
        text: String,
        x: Float,
        top: Float,
        height: Float,
        size: Float,
        style: LabelTextStyle,
        isStruck: Boolean = false,
    ): LabelText {
        val metrics = paint(size, style).fontMetrics
        val baseline = top + (height - (metrics.descent - metrics.ascent)) / 2 - metrics.ascent
        return LabelText(text, x, top, top + height, baseline, size, style, isStruck = isStruck)
    }

    private fun fitted(text: String, size: Float, style: LabelTextStyle, width: Float = LabelLayout.WIDTH): String =
        wrapLabelText(text.trim(), width, maxLines = 1) { measure(it, size, style) }.firstOrNull().orEmpty()

    private fun measure(text: String, size: Float, style: LabelTextStyle): Float = paint(size, style).measureText(text)

    private fun paint(size: Float, style: LabelTextStyle): Paint = paints.getValue(style).apply { textSize = size }

    companion object {
        private const val STORE_SIZE = 17f
        private const val NAME_SIZE = 25f
        private const val MAX_NAME_LINES = 2
        private const val PRICE_SIZE = 44f
        private const val PRICE_HEIGHT = 50f
        private const val UNIT_SIZE = 22f
        private const val SMALL_SIZE = 17f
        private const val CODE_SIZE = 20f
        private const val CODE_HEIGHT = 24f
        private const val BARCODE_GAP = 6f
        private const val MIN_BARCODE_HEIGHT = 56f
        private const val MAX_BARCODE_HEIGHT = 120f

        fun create(context: Context): LabelRenderer = LabelRenderer(
            runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull() ?: Typeface.SANS_SERIF,
        )
    }
}

/** Memenggal per kata sampai [maxLines]; sisanya diganti "…". Kata yang lebih lebar dari label dipenggal per huruf. */
internal fun wrapLabelText(text: String, width: Float, maxLines: Int, measure: (String) -> Float): List<String> {
    val lines = mutableListOf<String>()
    var rest = text.split(Regex("\\s+")).joinToString(" ").trim()
    while (rest.isNotEmpty() && lines.size < maxLines) {
        if (measure(rest) <= width) {
            lines += rest
            return lines
        }
        val isLast = lines.size == maxLines - 1
        val ending = if (isLast) "…" else ""
        var end = rest.length
        // Mencari potongan terpanjang yang muat tanpa mengukur satu per satu.
        var low = 1
        while (low < end) {
            val middle = (low + end + 1) / 2
            if (measure(rest.take(middle).trimEnd() + ending) <= width) low = middle else end = middle - 1
        }
        end = low
        if (rest[end - 1].isHighSurrogate() && end > 1) end--
        val space = rest.lastIndexOf(' ', end)
        if (!isLast && space > 0) end = space
        lines += rest.take(end).trimEnd() + ending
        rest = rest.drop(end).trimStart()
    }
    return lines
}

/** Mengubah label menjadi gambar hitam putih untuk printer thermal. Satu bidang gambar dipakai ulang untuk semua label. */
class LabelRasterizer(private val renderer: LabelRenderer, private val paper: LabelPaper) {
    private val width = paper.width.toInt()
    private val height = paper.height.toInt()
    private val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val row = IntArray(width)

    fun rasterize(layout: LabelLayout): RasterMonoImage {
        canvas.drawColor(Color.WHITE)
        renderer.draw(canvas, layout, paper)
        val rowBytes = (width + 7) / 8
        val packed = ByteArray(rowBytes * height)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if (Color.green(row[x]) < BLACK_BELOW) {
                    val index = y * rowBytes + (x shr 3)
                    packed[index] = (packed[index].toInt() or (0x80 shr (x and 7))).toByte()
                }
            }
        }
        return RasterMonoImage(width, height, packed)
    }

    private companion object {
        const val BLACK_BELOW = 140
    }
}
