package id.dagara.app.ui.transaksi.faktur

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import id.dagara.app.R
import kotlin.math.max
import kotlin.math.min

/**
 * Ukuran kertas A5 standar (148 x 210 mm) dalam satuan PostScript points (72 pt/in).
 */
object InvoiceA5PageSpec {
    const val PAGE_WIDTH_PT = 420f
    const val PAGE_HEIGHT_PT = 595f
    const val MARGIN_X = 24f
    const val MARGIN_TOP = 24f
    const val MARGIN_BOTTOM = 24f
    const val PRINTABLE_WIDTH = PAGE_WIDTH_PT - (MARGIN_X * 2f)
    const val PAGE_FOOTER_RESERVE = 14f
    const val CONTENT_BOTTOM = PAGE_HEIGHT_PT - MARGIN_BOTTOM - PAGE_FOOTER_RESERVE
}

data class InvoiceA5Fonts(
    val regular: Typeface,
    val bold: Typeface,
    val italic: Typeface,
    val boldItalic: Typeface,
) {
    companion object {
        fun default(): InvoiceA5Fonts = InvoiceA5Fonts(
            regular = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL),
            bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
            italic = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC),
            boldItalic = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC),
        )

        fun loadFrom(context: Context): InvoiceA5Fonts {
            val base = runCatching {
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            }.getOrNull() ?: return default()
            return InvoiceA5Fonts(
                regular = Typeface.create(base, Typeface.NORMAL),
                bold = Typeface.create(base, Typeface.BOLD),
                italic = Typeface.create(base, Typeface.ITALIC),
                boldItalic = Typeface.create(base, Typeface.BOLD_ITALIC),
            )
        }
    }
}

enum class InvoiceA5Section {
    HEADER,
    META,
    TABLE_HEADER,
    ITEM_ROW,
    BOTTOM_LEFT,
    SUMMARY_TOTAL,
    SUMMARY_PAYMENT,
    SIGNATURE,
    FOOTER,
    PAGE_NUMBER,
}

data class InvoiceA5TextRecord(
    val pageIndex: Int,
    val section: InvoiceA5Section,
    val itemNumber: Int?,
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

fun interface InvoiceA5DrawObserver {
    fun onTextDrawn(record: InvoiceA5TextRecord)
}

internal interface InvoiceA5VectorSink {
    fun onLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, strokeWidth: Float)
    fun onRect(left: Float, top: Float, right: Float, bottom: Float, color: Int, fill: Boolean, strokeWidth: Float)
    fun onText(text: String, x: Float, baselineY: Float, fontSize: Float, isBold: Boolean, isItalic: Boolean, color: Int, align: Paint.Align)
}

internal data class InvoiceA5ColumnWidths(
    val no: Float,
    val name: Float,
    val qty: Float,
    val unit: Float,
    val price: Float,
    val subtotal: Float,
)

internal data class InvoiceA5MeasuredItem(
    val item: InvoiceA5LineItem,
    val nameLines: List<String>,
    val noteLines: List<String>,
    val unitLines: List<String>,
    val height: Float,
)

internal data class InvoiceA5WrappedRow(
    val labelLines: List<String>,
    val valueText: String,
    val isGrandTotal: Boolean,
    val isBold: Boolean,
    val height: Float,
)

internal data class InvoiceA5PagePlan(
    val pageIndex: Int,
    val items: List<InvoiceA5MeasuredItem>,
    val includeBottomBlock: Boolean,
)

@ConsistentCopyVisibility
data class InvoiceA5DocumentPlan internal constructor(
    val data: InvoiceA5Data,
    internal val columns: InvoiceA5ColumnWidths,
    internal val headerHeight: Float,
    internal val metaHeight: Float,
    internal val tableHeaderHeight: Float,
    internal val bottomLeftHeight: Float,
    internal val bottomRightHeight: Float,
    internal val signatureHeight: Float,
    internal val footerHeight: Float,
    internal val storeNameLines: List<String>,
    internal val branchLines: List<String>,
    internal val addressLines: List<String>,
    internal val phoneLines: List<String>,
    internal val leftMetaLines: List<Pair<String, List<String>>>,
    internal val rightMetaLines: List<Pair<String, List<String>>>,
    internal val terbilangLines: List<String>,
    internal val termLines: List<List<String>>,
    internal val bankLines: List<String>,
    internal val amountRows: List<InvoiceA5WrappedRow>,
    internal val paymentRows: List<InvoiceA5WrappedRow>,
    internal val paymentNoticeLines: List<String>,
    internal val customerSigLines: List<String>,
    internal val cashierSigLines: List<String>,
    internal val footerLines: List<String>,
    internal val numericFontSize: Float,
    internal val pages: List<InvoiceA5PagePlan>,
) {
    val pageCount: Int get() = pages.size
    val totalBottomBlockHeight: Float
        get() = max(bottomLeftHeight, bottomRightHeight) + SIGNATURE_GAP + signatureHeight +
            (if (footerHeight > 0f) FOOTER_GAP + footerHeight else 0f)

    internal companion object {
        const val SIGNATURE_GAP = 14f
        const val FOOTER_GAP = 10f
    }
}

/**
 * Mesin tunggal tata letak & gambar Faktur Penjualan A5.
 * Dipakai langsung oleh pratinjau layar Compose DAN pembuatan PDF / PrintManager.
 */
object InvoiceA5Renderer {
    private val COLOR_INK = Color.rgb(17, 17, 17)
    private val COLOR_MUTED = Color.rgb(85, 85, 85)
    private val COLOR_RULE = Color.rgb(190, 190, 190)
    private val COLOR_RULE_DARK = Color.rgb(34, 34, 34)
    private val COLOR_HEADER_BG = Color.rgb(245, 245, 245)
    private val COLOR_ALT_ROW = Color.rgb(250, 250, 250)

    private const val CELL_PAD_X = 4f
    private const val CELL_PAD_Y = 3.5f
    private const val META_PAD = 7f
    private const val META_LABEL_W = 50f
    private const val HEADER_GAP = 8f
    private const val META_GAP = 8f
    private const val SUMMARY_GAP = 10f
    private const val SUMMARY_COL_GAP = 12f
    private const val SUMMARY_LEFT_RATIO = 0.50f
    private const val SIG_SPACE = 28f

    fun planDocument(
        data: InvoiceA5Data,
        fonts: InvoiceA5Fonts = InvoiceA5Fonts.default(),
    ): InvoiceA5DocumentPlan {
        val p = InvoicePaints(fonts, numericFontSize = 7f)
        val leftX = InvoiceA5PageSpec.MARGIN_X
        val printableW = InvoiceA5PageSpec.PRINTABLE_WIDTH
        val rightColRatio = 0.42f
        val leftHeaderMaxW = printableW * (1f - rightColRatio) - 8f
        val rightHeaderMaxW = printableW * rightColRatio

        // Header kiri (nama toko, cabang di baris sendiri, alamat, telepon).
        val storeNameLines = if (data.storeName.isNotBlank()) wrapText(data.storeName, p.storeTitle, leftHeaderMaxW) else emptyList()
        val branchLines = data.branchLabel?.let { wrapText(it, p.storeBranch, leftHeaderMaxW) }.orEmpty()
        val addressLines = data.address?.let { wrapText(it, p.storeSub, leftHeaderMaxW) }.orEmpty()
        val phoneLines = data.phone?.let { wrapText("Telp. $it", p.storeSub, leftHeaderMaxW) }.orEmpty()

        val leftHeaderH = linesHeight(storeNameLines, p.storeTitle, 1.5f) +
            linesHeight(branchLines, p.storeBranch, 1.5f) +
            linesHeight(addressLines, p.storeSub, 1.2f) +
            linesHeight(phoneLines, p.storeSub, 1.2f)

        val badgeText = data.status.badgeLabel
        val badgeW = min(rightHeaderMaxW, p.badge.measureText(badgeText) + 14f)
        val badgeH = p.lineHeight(p.badge) + 5f
        val rightHeaderH = p.lineHeight(p.docTitle) + 4f + badgeH + 4f + p.lineHeight(p.rightMuted)
        val headerHeight = max(leftHeaderH, rightHeaderH) + 7f // termasuk ruang garis pemisah header

        // Kotak info 2 kolom.
        val metaColW = (printableW * 0.5f)
        val metaValMaxW = metaColW - (META_PAD * 2f) - META_LABEL_W - 6f
        val leftMeta = listOf(
            "No. faktur" to wrapText(data.invoiceNumber, p.metaVal, metaValMaxW),
            "Tanggal" to wrapText(data.dateText, p.metaVal, metaValMaxW),
            "Kasir" to wrapText(data.cashierName, p.metaVal, metaValMaxW),
        )
        val rightMeta = listOf(
            "Kepada" to wrapText(data.customerName, p.metaVal, metaValMaxW),
            "Pembayaran" to wrapText(data.paymentMethodText, p.metaVal, metaValMaxW),
            "Keterangan" to wrapText(data.noteText, p.metaVal, metaValMaxW),
        )
        val metaLineH = p.lineHeight(p.metaVal)
        val metaLeftH = META_PAD * 2f + leftMeta.sumOf { (it.second.size.coerceAtLeast(1) * metaLineH + 2f).toDouble() }.toFloat()
        val metaRightH = META_PAD * 2f + rightMeta.sumOf { (it.second.size.coerceAtLeast(1) * metaLineH + 2f).toDouble() }.toFloat()
        val metaHeight = max(metaLeftH, metaRightH)

        // Hitung lebar kolom tabel dari ukuran teks angka sebenarnya (aman untuk miliaran/triliunan).
        val numericFontSize = chooseNumericFontSize(data, fonts, printableW)
        val tp = InvoicePaints(fonts, numericFontSize = numericFontSize)
        val columns = computeColumns(data, tp, printableW)
        val tableHeaderHeight = tp.lineHeight(tp.tableHeader) + 7f

        // Ukur setiap baris barang dengan Paint yang sebenarnya.
        val measuredItems = data.items.map { item ->
            val nameLines = wrapText(item.name, tp.cellBold, columns.name - CELL_PAD_X * 2f)
            val noteLines = item.note?.let { wrapText("Cat: $it", tp.itemNote, columns.name - CELL_PAD_X * 2f) }.orEmpty()
            val unitLines = wrapText(item.unitText, tp.cellNumeric, columns.unit - CELL_PAD_X * 2f)
            val mainTextLines = max(max(nameLines.size, unitLines.size), 1)
            val h = CELL_PAD_Y * 2f +
                (mainTextLines * tp.lineHeight(tp.cellBold)) +
                (if (noteLines.isNotEmpty()) 1.5f + noteLines.size * tp.lineHeight(tp.itemNote) else 0f)
            InvoiceA5MeasuredItem(item, nameLines, noteLines, unitLines, max(h, 14f))
        }

        // Ukur blok bawah (Kiri: terbilang, ketentuan, rekening | Kanan: total + pembayaran).
        val summaryLeftW = printableW * SUMMARY_LEFT_RATIO - (SUMMARY_COL_GAP * 0.5f)
        val summaryRightW = printableW - (printableW * SUMMARY_LEFT_RATIO) - (SUMMARY_COL_GAP * 0.5f)

        val terbilangLines = wrapText("Terbilang: ${data.terbilangText}", p.terbilang, summaryLeftW)
        val termLines = data.terms.mapIndexed { idx, term ->
            wrapText("${idx + 1}. $term", p.policy, summaryLeftW)
        }
        val bankLines = if (data.isVoidedOrRefunded || data.bankAccounts.isEmpty()) {
            emptyList()
        } else {
            data.bankAccounts.flatMap { bank ->
                val holder = bank.accountHolder.trim().takeIf(String::isNotEmpty)?.let { " a.n. $it" }.orEmpty()
                wrapText("${bank.bankName.trim()} ${bank.accountNumber.trim()}$holder", p.policy, summaryLeftW)
            }
        }

        var bottomLeftH = linesHeight(terbilangLines, p.terbilang, 1.5f) + 6f
        if (termLines.isNotEmpty()) {
            bottomLeftH += p.lineHeight(p.policyHeader) + 2f
            termLines.forEach { lines -> bottomLeftH += linesHeight(lines, p.policy, 1f) + 1.5f }
            bottomLeftH += 4f
        }
        if (bankLines.isNotEmpty()) {
            bottomLeftH += p.lineHeight(p.policyHeader) + 2f
            bottomLeftH += linesHeight(bankLines, p.policy, 1.2f)
        }

        val amountRows = measureSummaryRows(data.amountRows, p, summaryRightW)
        val paymentRows = measureSummaryRows(data.paymentRows, p, summaryRightW)
        val paymentNoticeLines = data.paymentNoticeText?.let { wrapText(it, p.policyBold, summaryRightW) }.orEmpty()

        var bottomRightH = amountRows.sumOf { it.height.toDouble() }.toFloat()
        if (paymentRows.isNotEmpty()) {
            bottomRightH += 4f + paymentRows.sumOf { it.height.toDouble() }.toFloat()
        }
        if (paymentNoticeLines.isNotEmpty()) {
            bottomRightH += 5f + linesHeight(paymentNoticeLines, p.policyBold, 1.5f)
        }

        // Ukur blok tanda tangan + catatan kaki.
        val sigColW = printableW * 0.44f
        val custSigLines = wrapText("( ${data.customerSignatureName} )", p.sigName, sigColW)
        val cashierSigLines = wrapText("( ${data.cashierSignatureName} )", p.sigName, sigColW)
        val signatureHeight = p.lineHeight(p.sigHeader) + SIG_SPACE +
            max(linesHeight(custSigLines, p.sigName, 1f), linesHeight(cashierSigLines, p.sigName, 1f)) + 2f

        val footerLines = data.footerText?.let { wrapText(it, p.footer, printableW) }.orEmpty()
        val footerHeight = if (footerLines.isNotEmpty()) linesHeight(footerLines, p.footer, 1.2f) else 0f

        val totalBottomH = max(bottomLeftH, bottomRightH) +
            InvoiceA5DocumentPlan.SIGNATURE_GAP + signatureHeight +
            (if (footerHeight > 0f) InvoiceA5DocumentPlan.FOOTER_GAP + footerHeight else 0f)

        // Bagi item & blok bawah ke halaman A5.
        val pages = mutableListOf<InvoiceA5PagePlan>()
        val contentBottom = InvoiceA5PageSpec.CONTENT_BOTTOM
        val firstPageStartY = InvoiceA5PageSpec.MARGIN_TOP + headerHeight + HEADER_GAP + metaHeight + META_GAP
        val contPageStartY = InvoiceA5PageSpec.MARGIN_TOP + headerHeight + HEADER_GAP

        var cursor = 0
        var pageIndex = 0
        if (measuredItems.isEmpty()) {
            pages += InvoiceA5PagePlan(pageIndex = 0, items = emptyList(), includeBottomBlock = true)
        } else {
            while (cursor < measuredItems.size) {
                val startY = if (pageIndex == 0) firstPageStartY else contPageStartY
                var y = startY + tableHeaderHeight
                val pageItems = mutableListOf<InvoiceA5MeasuredItem>()
                while (cursor < measuredItems.size) {
                    val item = measuredItems[cursor]
                    if (y + item.height <= contentBottom || pageItems.isEmpty()) {
                        pageItems += item
                        y += item.height
                        cursor++
                    } else {
                        break
                    }
                }
                val isLastItemsPage = cursor >= measuredItems.size
                if (isLastItemsPage) {
                    val spaceLeft = contentBottom - (y + SUMMARY_GAP)
                    if (spaceLeft >= totalBottomH) {
                        pages += InvoiceA5PagePlan(pageIndex, pageItems, includeBottomBlock = true)
                    } else {
                        pages += InvoiceA5PagePlan(pageIndex, pageItems, includeBottomBlock = false)
                        pages += InvoiceA5PagePlan(pageIndex + 1, emptyList(), includeBottomBlock = true)
                    }
                } else {
                    pages += InvoiceA5PagePlan(pageIndex, pageItems, includeBottomBlock = false)
                }
                pageIndex++
            }
        }

        // Guard jika halaman pertama hanya berisi sedikit item & totalBottomH melebihi ruang 1 halaman (sangat jarang).
        val _unusedLeft = leftX
        return InvoiceA5DocumentPlan(
            data = data,
            columns = columns,
            headerHeight = headerHeight,
            metaHeight = metaHeight,
            tableHeaderHeight = tableHeaderHeight,
            bottomLeftHeight = bottomLeftH,
            bottomRightHeight = bottomRightH,
            signatureHeight = signatureHeight,
            footerHeight = footerHeight,
            storeNameLines = storeNameLines,
            branchLines = branchLines,
            addressLines = addressLines,
            phoneLines = phoneLines,
            leftMetaLines = leftMeta,
            rightMetaLines = rightMeta,
            terbilangLines = terbilangLines,
            termLines = termLines,
            bankLines = bankLines,
            amountRows = amountRows,
            paymentRows = paymentRows,
            paymentNoticeLines = paymentNoticeLines,
            customerSigLines = custSigLines,
            cashierSigLines = cashierSigLines,
            footerLines = footerLines,
            numericFontSize = numericFontSize,
            pages = pages,
        )
    }

    /**
     * SATU fungsi gambar yang dipakai oleh pratinjau di layar Compose DAN PdfDocument / PrintManager.
     */
    fun drawPage(
        canvas: Canvas,
        plan: InvoiceA5DocumentPlan,
        pageIndex: Int,
        fonts: InvoiceA5Fonts = InvoiceA5Fonts.default(),
        observer: InvoiceA5DrawObserver? = null,
    ) {
        drawPageInternal(canvas, plan, pageIndex, fonts, observer, vectorSink = null)
    }

    internal fun drawPageInternal(
        canvas: Canvas,
        plan: InvoiceA5DocumentPlan,
        pageIndex: Int,
        fonts: InvoiceA5Fonts = InvoiceA5Fonts.default(),
        observer: InvoiceA5DrawObserver? = null,
        vectorSink: InvoiceA5VectorSink? = null,
    ) {
        val page = plan.pages[pageIndex]
        val data = plan.data
        val p = InvoicePaints(fonts, numericFontSize = plan.numericFontSize)
        val left = InvoiceA5PageSpec.MARGIN_X
        val right = InvoiceA5PageSpec.PAGE_WIDTH_PT - InvoiceA5PageSpec.MARGIN_X
        val printableW = InvoiceA5PageSpec.PRINTABLE_WIDTH

        // Latar kertas A5 selalu putih bersih.
        canvas.drawColor(Color.WHITE)

        // 1. Kepala faktur (tinta hitam dan garis).
        var y = InvoiceA5PageSpec.MARGIN_TOP
        val headerStartY = y
        val rightColRatio = 0.42f
        val leftHeaderMaxW = printableW * (1f - rightColRatio) - 8f

        var yLeftHead = headerStartY
        plan.storeNameLines.forEach { line ->
            yLeftHead += p.ascentOffset(p.storeTitle)
            drawMeasuredText(canvas, line, left, yLeftHead, p.storeTitle, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
            yLeftHead += p.descent(p.storeTitle) + 1.5f
        }
        plan.branchLines.forEach { line ->
            yLeftHead += p.ascentOffset(p.storeBranch)
            drawMeasuredText(canvas, line, left, yLeftHead, p.storeBranch, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
            yLeftHead += p.descent(p.storeBranch) + 1.5f
        }
        plan.addressLines.forEach { line ->
            yLeftHead += p.ascentOffset(p.storeSub)
            drawMeasuredText(canvas, line, left, yLeftHead, p.storeSub, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
            yLeftHead += p.descent(p.storeSub) + 1.2f
        }
        plan.phoneLines.forEach { line ->
            yLeftHead += p.ascentOffset(p.storeSub)
            drawMeasuredText(canvas, line, left, yLeftHead, p.storeSub, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
            yLeftHead += p.descent(p.storeSub) + 1.2f
        }

        // Kanan header: FAKTUR PENJUALAN, kotak status bergaris hitam, tanggal cetak.
        var yRightHead = headerStartY
        yRightHead += p.ascentOffset(p.docTitle)
        drawMeasuredText(canvas, "FAKTUR PENJUALAN", right, yRightHead, p.docTitle, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
        yRightHead += p.descent(p.docTitle) + 4f

        val badgeText = data.status.badgeLabel
        val badgeW = min(printableW * rightColRatio, p.badge.measureText(badgeText) + 14f)
        val badgeH = p.lineHeight(p.badge) + 5f
        val badgeRect = RectF(right - badgeW, yRightHead, right, yRightHead + badgeH)
        drawMeasuredRect(canvas, badgeRect, p.ruleDarkStroke, vectorSink)
        val badgeBaseline = badgeRect.top + (badgeH - p.lineHeight(p.badge)) / 2f + p.ascentOffset(p.badge)
        drawMeasuredText(canvas, badgeText, badgeRect.centerX(), badgeBaseline, p.badge, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
        yRightHead += badgeH + 4f

        yRightHead += p.ascentOffset(p.rightMuted)
        drawMeasuredText(canvas, "Dicetak: ${data.printedAtText}", right, yRightHead, p.rightMuted, pageIndex, InvoiceA5Section.HEADER, null, observer, vectorSink)
        yRightHead += p.descent(p.rightMuted)

        y = headerStartY + plan.headerHeight - 2f
        drawMeasuredLine(canvas, left, y, right, y, p.thickLine, vectorSink)
        y += HEADER_GAP

        // 2. Kotak info dua kolom (hanya di halaman pertama).
        if (pageIndex == 0) {
            val metaRect = RectF(left, y, right, y + plan.metaHeight)
            drawMeasuredRect(canvas, metaRect, p.ruleStroke, vectorSink)
            val splitX = left + printableW * 0.5f
            drawMeasuredLine(canvas, splitX, y, splitX, y + plan.metaHeight, p.ruleStroke, vectorSink)

            drawMetaColumn(canvas, plan.leftMetaLines, left + META_PAD, y + META_PAD, p, pageIndex, observer, vectorSink)
            drawMetaColumn(canvas, plan.rightMetaLines, splitX + META_PAD, y + META_PAD, p, pageIndex, observer, vectorSink)
            y += plan.metaHeight + META_GAP
        }

        // 3. Tabel barang (header diulang di setiap halaman yang memiliki barang).
        if (page.items.isNotEmpty()) {
            val cols = plan.columns
            val xNo = left
            val xName = xNo + cols.no
            val xQty = xName + cols.name
            val xUnit = xQty + cols.qty
            val xPrice = xUnit + cols.unit

            val thRect = RectF(left, y, right, y + plan.tableHeaderHeight)
            drawMeasuredRect(canvas, thRect, p.headerFill, vectorSink)
            drawMeasuredRect(canvas, thRect, p.ruleDarkStroke, vectorSink)
            val thBaseline = y + (plan.tableHeaderHeight - p.lineHeight(p.tableHeader)) / 2f + p.ascentOffset(p.tableHeader)

            drawMeasuredText(canvas, "NO", xNo + cols.no * 0.5f, thBaseline, p.tableHeaderCenter, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            drawMeasuredText(canvas, "NAMA BARANG", xName + CELL_PAD_X, thBaseline, p.tableHeaderLeft, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            drawMeasuredText(canvas, "QTY", xQty + cols.qty - CELL_PAD_X, thBaseline, p.tableHeaderRight, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            drawMeasuredText(canvas, "SATUAN", xUnit + CELL_PAD_X, thBaseline, p.tableHeaderLeft, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            drawMeasuredText(canvas, "HARGA", xPrice + cols.price - CELL_PAD_X, thBaseline, p.tableHeaderRight, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            drawMeasuredText(canvas, "SUBTOTAL", right - CELL_PAD_X, thBaseline, p.tableHeaderRight, pageIndex, InvoiceA5Section.TABLE_HEADER, null, observer, vectorSink)
            y += plan.tableHeaderHeight

            page.items.forEachIndexed { rowIdx, measured ->
                val item = measured.item
                val rowTop = y
                val rowBottom = y + measured.height
                if (rowIdx % 2 == 1) {
                    drawMeasuredRect(canvas, RectF(left, rowTop, right, rowBottom), p.altRowFill, vectorSink)
                }
                drawMeasuredLine(canvas, left, rowBottom, right, rowBottom, p.ruleStroke, vectorSink)

                val firstBaseline = rowTop + CELL_PAD_Y + p.ascentOffset(p.cellBold)
                drawMeasuredText(canvas, item.number.toString(), xNo + cols.no * 0.5f, firstBaseline, p.cellCenter, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)

                var nameY = rowTop + CELL_PAD_Y
                measured.nameLines.forEach { line ->
                    nameY += p.ascentOffset(p.cellBold)
                    drawMeasuredText(canvas, line, xName + CELL_PAD_X, nameY, p.cellBold, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)
                    nameY += p.descent(p.cellBold)
                }
                if (measured.noteLines.isNotEmpty()) {
                    nameY += 1.5f
                    measured.noteLines.forEach { line ->
                        nameY += p.ascentOffset(p.itemNote)
                        drawMeasuredText(canvas, line, xName + CELL_PAD_X, nameY, p.itemNote, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)
                        nameY += p.descent(p.itemNote)
                    }
                }

                drawMeasuredText(canvas, item.qtyText, xQty + cols.qty - CELL_PAD_X, firstBaseline, p.cellNumericBoldRight, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)

                var unitY = rowTop + CELL_PAD_Y
                measured.unitLines.forEach { line ->
                    unitY += p.ascentOffset(p.cellNumeric)
                    drawMeasuredText(canvas, line, xUnit + CELL_PAD_X, unitY, p.cellNumeric, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)
                    unitY += p.descent(p.cellNumeric)
                }

                drawMeasuredText(canvas, item.unitPriceText, xPrice + cols.price - CELL_PAD_X, firstBaseline, p.cellNumericRight, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)
                drawMeasuredText(canvas, item.subtotalText, right - CELL_PAD_X, firstBaseline, p.cellNumericBoldRight, pageIndex, InvoiceA5Section.ITEM_ROW, item.number, observer, vectorSink)

                y = rowBottom
            }
            drawMeasuredLine(canvas, left, y, right, y, p.thickLine, vectorSink)
            y += SUMMARY_GAP
        }

        // 4. Blok ringkasan + pembayaran + tanda tangan + catatan kaki (tidak pernah terpisah halaman!).
        if (page.includeBottomBlock) {
            val splitX = left + printableW * SUMMARY_LEFT_RATIO
            val rightStartX = splitX + SUMMARY_COL_GAP * 0.5f

            // Kiri bawah: Terbilang, Ketentuan (bila ada), Rekening (bila ada & bukan batal/refund).
            var yLeft = y
            plan.terbilangLines.forEach { line ->
                yLeft += p.ascentOffset(p.terbilang)
                drawMeasuredText(canvas, line, left, yLeft, p.terbilang, pageIndex, InvoiceA5Section.BOTTOM_LEFT, null, observer, vectorSink)
                yLeft += p.descent(p.terbilang) + 1.5f
            }
            yLeft += 6f
            if (plan.termLines.isNotEmpty()) {
                yLeft += p.ascentOffset(p.policyHeader)
                drawMeasuredText(canvas, "KETENTUAN:", left, yLeft, p.policyHeader, pageIndex, InvoiceA5Section.BOTTOM_LEFT, null, observer, vectorSink)
                yLeft += p.descent(p.policyHeader) + 2f
                plan.termLines.forEach { lines ->
                    lines.forEach { line ->
                        yLeft += p.ascentOffset(p.policy)
                        drawMeasuredText(canvas, line, left, yLeft, p.policy, pageIndex, InvoiceA5Section.BOTTOM_LEFT, null, observer, vectorSink)
                        yLeft += p.descent(p.policy) + 1f
                    }
                    yLeft += 1.5f
                }
                yLeft += 4f
            }
            if (plan.bankLines.isNotEmpty()) {
                yLeft += p.ascentOffset(p.policyHeader)
                drawMeasuredText(canvas, "REKENING TRANSFER:", left, yLeft, p.policyHeader, pageIndex, InvoiceA5Section.BOTTOM_LEFT, null, observer, vectorSink)
                yLeft += p.descent(p.policyHeader) + 2f
                plan.bankLines.forEach { line ->
                    yLeft += p.ascentOffset(p.policy)
                    drawMeasuredText(canvas, line, left, yLeft, p.policy, pageIndex, InvoiceA5Section.BOTTOM_LEFT, null, observer, vectorSink)
                    yLeft += p.descent(p.policy) + 1.2f
                }
            }

            // Kanan bawah: Subtotal, Diskon, DPP/Pajak, Pembulatan, Total bergaris atas bawah, Pembayaran.
            var yRight = y
            plan.amountRows.forEach { row ->
                yRight = drawSummaryRow(canvas, row, rightStartX, right, yRight, p, pageIndex, InvoiceA5Section.SUMMARY_TOTAL, observer, vectorSink)
            }
            if (plan.paymentRows.isNotEmpty()) {
                yRight += 4f
                plan.paymentRows.forEach { row ->
                    yRight = drawSummaryRow(canvas, row, rightStartX, right, yRight, p, pageIndex, InvoiceA5Section.SUMMARY_PAYMENT, observer, vectorSink)
                }
            }
            if (plan.paymentNoticeLines.isNotEmpty()) {
                yRight += 5f
                plan.paymentNoticeLines.forEach { line ->
                    yRight += p.ascentOffset(p.policyBold)
                    drawMeasuredText(canvas, line, rightStartX, yRight, p.policyBold, pageIndex, InvoiceA5Section.SUMMARY_PAYMENT, null, observer, vectorSink)
                    yRight += p.descent(p.policyBold) + 1.5f
                }
            }

            y = max(yLeft, yRight) + InvoiceA5DocumentPlan.SIGNATURE_GAP

            // Tanda tangan (2 kolom).
            val sigColW = printableW * 0.44f
            val xSigLeft = left + sigColW * 0.5f
            val xSigRight = right - sigColW * 0.5f
            val sigHeaderBaseline = y + p.ascentOffset(p.sigHeader)
            drawMeasuredText(canvas, "Pelanggan", xSigLeft, sigHeaderBaseline, p.sigHeader, pageIndex, InvoiceA5Section.SIGNATURE, null, observer, vectorSink)
            drawMeasuredText(canvas, "Kasir", xSigRight, sigHeaderBaseline, p.sigHeader, pageIndex, InvoiceA5Section.SIGNATURE, null, observer, vectorSink)

            val sigLineY = y + p.lineHeight(p.sigHeader) + SIG_SPACE - 4f
            val halfLine = min(sigColW * 0.42f, 64f)
            drawMeasuredLine(canvas, xSigLeft - halfLine, sigLineY, xSigLeft + halfLine, sigLineY, p.ruleStroke, vectorSink)
            drawMeasuredLine(canvas, xSigRight - halfLine, sigLineY, xSigRight + halfLine, sigLineY, p.ruleStroke, vectorSink)

            var ySigL = sigLineY + 4f
            plan.customerSigLines.forEach { line ->
                ySigL += p.ascentOffset(p.sigName)
                drawMeasuredText(canvas, line, xSigLeft, ySigL, p.sigName, pageIndex, InvoiceA5Section.SIGNATURE, null, observer, vectorSink)
                ySigL += p.descent(p.sigName) + 1f
            }
            var ySigR = sigLineY + 4f
            plan.cashierSigLines.forEach { line ->
                ySigR += p.ascentOffset(p.sigName)
                drawMeasuredText(canvas, line, xSigRight, ySigR, p.sigName, pageIndex, InvoiceA5Section.SIGNATURE, null, observer, vectorSink)
                ySigR += p.descent(p.sigName) + 1f
            }

            y = max(ySigL, ySigR)
            if (plan.footerLines.isNotEmpty()) {
                y += InvoiceA5DocumentPlan.FOOTER_GAP
                plan.footerLines.forEach { line ->
                    y += p.ascentOffset(p.footer)
                    drawMeasuredText(canvas, line, InvoiceA5PageSpec.PAGE_WIDTH_PT * 0.5f, y, p.footer, pageIndex, InvoiceA5Section.FOOTER, null, observer, vectorSink)
                    y += p.descent(p.footer) + 1.2f
                }
            }
        }

        // 5. Nomor halaman di footer bila lebih dari 1 halaman.
        if (plan.pageCount > 1) {
            val footerBaseline = InvoiceA5PageSpec.PAGE_HEIGHT_PT - InvoiceA5PageSpec.MARGIN_BOTTOM - p.descent(p.rightMuted)
            drawMeasuredText(
                canvas,
                "Halaman ${pageIndex + 1} dari ${plan.pageCount}",
                right,
                footerBaseline,
                p.rightMuted,
                pageIndex,
                InvoiceA5Section.PAGE_NUMBER,
                null,
                observer,
                vectorSink,
            )
        }
        val _unusedLeftHeaderMaxW = leftHeaderMaxW
    }

    private fun drawMetaColumn(
        canvas: Canvas,
        rows: List<Pair<String, List<String>>>,
        x: Float,
        startY: Float,
        p: InvoicePaints,
        pageIndex: Int,
        observer: InvoiceA5DrawObserver?,
        vectorSink: InvoiceA5VectorSink?,
    ) {
        var y = startY
        rows.forEach { (label, valueLines) ->
            val firstBaseline = y + p.ascentOffset(p.metaVal)
            drawMeasuredText(canvas, label, x, firstBaseline, p.metaLabel, pageIndex, InvoiceA5Section.META, null, observer, vectorSink)
            drawMeasuredText(canvas, ":", x + META_LABEL_W - 2f, firstBaseline, p.metaLabel, pageIndex, InvoiceA5Section.META, null, observer, vectorSink)
            var vy = y
            valueLines.ifEmpty { listOf("-") }.forEach { line ->
                vy += p.ascentOffset(p.metaVal)
                drawMeasuredText(canvas, line, x + META_LABEL_W + 4f, vy, p.metaVal, pageIndex, InvoiceA5Section.META, null, observer, vectorSink)
                vy += p.descent(p.metaVal)
            }
            y = vy + 2f
        }
    }

    private fun drawSummaryRow(
        canvas: Canvas,
        row: InvoiceA5WrappedRow,
        leftX: Float,
        rightX: Float,
        startY: Float,
        p: InvoicePaints,
        pageIndex: Int,
        section: InvoiceA5Section,
        observer: InvoiceA5DrawObserver?,
        vectorSink: InvoiceA5VectorSink?,
    ): Float {
        var y = startY
        val labelPaint = if (row.isGrandTotal) p.grandLabel else if (row.isBold) p.totalLabelBold else p.totalLabel
        val valuePaint = if (row.isGrandTotal) p.grandVal else if (row.isBold) p.totalValBold else p.totalVal
        if (row.isGrandTotal) {
            y += 3f
            drawMeasuredLine(canvas, leftX, y, rightX, y, p.thickLine, vectorSink)
            y += 3.5f
        }
        val firstBaseline = y + p.ascentOffset(valuePaint)
        drawMeasuredText(canvas, row.valueText, rightX, firstBaseline, valuePaint, pageIndex, section, null, observer, vectorSink)
        var ly = y
        row.labelLines.forEach { line ->
            ly += p.ascentOffset(labelPaint)
            drawMeasuredText(canvas, line, leftX, ly, labelPaint, pageIndex, section, null, observer, vectorSink)
            ly += p.descent(labelPaint)
        }
        y = max(ly, firstBaseline + p.descent(valuePaint))
        if (row.isGrandTotal) {
            y += 3.5f
            drawMeasuredLine(canvas, leftX, y, rightX, y, p.thickLine, vectorSink)
            y += 3.5f
        } else {
            y += 2.5f
        }
        return y
    }

    private fun measureSummaryRows(
        rows: List<InvoiceA5AmountRow>,
        p: InvoicePaints,
        maxWidth: Float,
    ): List<InvoiceA5WrappedRow> = rows.map { row ->
        val labelPaint = if (row.isGrandTotal) p.grandLabel else if (row.isBold) p.totalLabelBold else p.totalLabel
        val valuePaint = if (row.isGrandTotal) p.grandVal else if (row.isBold) p.totalValBold else p.totalVal
        val valueW = valuePaint.measureText(row.value)
        val labelMaxW = (maxWidth - valueW - 8f).coerceAtLeast(36f)
        val labelLines = wrapText(row.label, labelPaint, labelMaxW)
        val textH = max(
            labelLines.size * p.lineHeight(labelPaint),
            p.lineHeight(valuePaint),
        )
        val extra = if (row.isGrandTotal) 13.5f else 2.5f
        InvoiceA5WrappedRow(
            labelLines = labelLines,
            valueText = row.value,
            isGrandTotal = row.isGrandTotal,
            isBold = row.isBold,
            height = textH + extra,
        )
    }

    private fun chooseNumericFontSize(
        data: InvoiceA5Data,
        fonts: InvoiceA5Fonts,
        printableW: Float,
    ): Float {
        val candidates = listOf(7f, 6.5f, 6f, 5.5f)
        for (size in candidates) {
            val tp = InvoicePaints(fonts, numericFontSize = size)
            val cols = computeColumns(data, tp, printableW)
            if (cols.name >= 108f) return size
        }
        return 5.5f
    }

    private fun computeColumns(
        data: InvoiceA5Data,
        p: InvoicePaints,
        printableW: Float,
    ): InvoiceA5ColumnWidths {
        val maxNoText = maxOf("NO", data.items.size.toString()).let { "100" }
        val maxNo = max(18f, p.cellCenter.measureText(data.items.maxOfOrNull { it.number.toString() } ?: "1") + CELL_PAD_X * 2f)
        val noW = max(maxNo, p.tableHeaderCenter.measureText("NO") + CELL_PAD_X * 2f)
        val qtyW = max(
            p.tableHeaderRight.measureText("QTY") + CELL_PAD_X * 2f,
            (data.items.maxOfOrNull { p.cellNumericBoldRight.measureText(it.qtyText) } ?: 0f) + CELL_PAD_X * 2f,
        ).coerceAtLeast(28f)
        val unitW = max(
            p.tableHeaderLeft.measureText("SATUAN") + CELL_PAD_X * 2f,
            min(44f, (data.items.maxOfOrNull { p.cellNumeric.measureText(it.unitText) } ?: 0f) + CELL_PAD_X * 2f),
        ).coerceAtLeast(32f)
        val priceW = max(
            p.tableHeaderRight.measureText("HARGA") + CELL_PAD_X * 2f,
            (data.items.maxOfOrNull { p.cellNumericRight.measureText(it.unitPriceText) } ?: 0f) + CELL_PAD_X * 2f,
        ).coerceAtLeast(52f)
        val subtotalW = max(
            p.tableHeaderRight.measureText("SUBTOTAL") + CELL_PAD_X * 2f,
            (data.items.maxOfOrNull { p.cellNumericBoldRight.measureText(it.subtotalText) } ?: 0f) + CELL_PAD_X * 2f,
        ).coerceAtLeast(56f)

        val nameW = (printableW - (noW + qtyW + unitW + priceW + subtotalW)).coerceAtLeast(72f)
        val _unused = maxNoText
        return InvoiceA5ColumnWidths(
            no = noW,
            name = nameW,
            qty = qtyW,
            unit = unitW,
            price = priceW,
            subtotal = subtotalW,
        )
    }

    private fun drawMeasuredLine(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        paint: Paint,
        vectorSink: InvoiceA5VectorSink?,
    ) {
        canvas.drawLine(x1, y1, x2, y2, paint)
        vectorSink?.onLine(x1, y1, x2, y2, paint.color, paint.strokeWidth)
    }

    private fun drawMeasuredRect(
        canvas: Canvas,
        rect: RectF,
        paint: Paint,
        vectorSink: InvoiceA5VectorSink?,
    ) {
        canvas.drawRect(rect, paint)
        vectorSink?.onRect(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            paint.color,
            paint.style == Paint.Style.FILL,
            paint.strokeWidth,
        )
    }

    private fun drawMeasuredText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        paint: Paint,
        pageIndex: Int,
        section: InvoiceA5Section,
        itemNumber: Int?,
        observer: InvoiceA5DrawObserver?,
        vectorSink: InvoiceA5VectorSink?,
    ) {
        canvas.drawText(text, x, baselineY, paint)
        if (vectorSink != null && text.isNotEmpty()) {
            val tf = paint.typeface
            vectorSink.onText(
                text = text,
                x = x,
                baselineY = baselineY,
                fontSize = paint.textSize,
                isBold = tf?.isBold == true,
                isItalic = tf?.isItalic == true,
                color = paint.color,
                align = paint.textAlign,
            )
        }
        if (observer != null && text.isNotEmpty()) {
            val w = paint.measureText(text)
            val left = when (paint.textAlign) {
                Paint.Align.CENTER -> x - w * 0.5f
                Paint.Align.RIGHT -> x - w
                else -> x
            }
            val fm = paint.fontMetrics
            observer.onTextDrawn(
                InvoiceA5TextRecord(
                    pageIndex = pageIndex,
                    section = section,
                    itemNumber = itemNumber,
                    text = text,
                    left = left,
                    top = baselineY + fm.ascent,
                    right = left + w,
                    bottom = baselineY + fm.descent,
                ),
            )
        }
    }

    private fun linesHeight(lines: List<String>, paint: Paint, extraGap: Float): Float {
        if (lines.isEmpty()) return 0f
        val lh = paint.fontMetrics.let { it.descent - it.ascent }
        return lines.size * lh + (lines.size - 1) * extraGap
    }

    /**
     * Memecah teks berdasarkan lebar piksel sebenarnya dari [paint].
     * Mendukung baris baru eksplisit dan pemotongan karakter untuk kata panjang tanpa spasi (mis. 100 huruf).
     */
    fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val safeMax = maxWidth.coerceAtLeast(12f)
        val result = mutableListOf<String>()
        val paragraphs = text.replace("\r\n", "\n").split('\n')
        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) {
                result += ""
                continue
            }
            var current = ""
            val words = trimmed.split(Regex("\\s+"))
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= safeMax) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) {
                        result += current
                        current = ""
                    }
                    if (paint.measureText(word) <= safeMax) {
                        current = word
                    } else {
                        // Pecah kata yang lebih panjang dari lebar kolom (tanpa membuang huruf apa pun).
                        var idx = 0
                        while (idx < word.length) {
                            val count = paint.breakText(word, idx, word.length, true, safeMax, null).coerceAtLeast(1)
                            result += word.substring(idx, (idx + count).coerceAtMost(word.length))
                            idx += count
                        }
                    }
                }
            }
            if (current.isNotEmpty()) result += current
        }
        return result
    }

    private class InvoicePaints(fonts: InvoiceA5Fonts, numericFontSize: Float) {
        val storeTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 11.5f
            typeface = fonts.bold
        }
        val storeBranch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 8f
            typeface = fonts.bold
        }
        val storeSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.8f
            typeface = fonts.regular
        }
        val docTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 11.5f
            typeface = fonts.bold
            textAlign = Paint.Align.RIGHT
        }
        val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
        }
        val rightMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.5f
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val metaLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.8f
            typeface = fonts.regular
        }
        val metaVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.bold
        }
        val tableHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.5f
            typeface = fonts.bold
        }
        val tableHeaderLeft = Paint(tableHeader).apply { textAlign = Paint.Align.LEFT }
        val tableHeaderCenter = Paint(tableHeader).apply { textAlign = Paint.Align.CENTER }
        val tableHeaderRight = Paint(tableHeader).apply { textAlign = Paint.Align.RIGHT }

        val cellCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = numericFontSize
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7f
            typeface = fonts.bold
        }
        val cellNumeric = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = numericFontSize
            typeface = fonts.regular
        }
        val cellNumericRight = Paint(cellNumeric).apply { textAlign = Paint.Align.RIGHT }
        val cellNumericBoldRight = Paint(cellNumeric).apply {
            typeface = fonts.bold
            textAlign = Paint.Align.RIGHT
        }
        val itemNote = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6f
            typeface = fonts.italic
        }
        val terbilang = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.boldItalic
        }
        val policyHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.3f
            typeface = fonts.bold
        }
        val policy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.2f
            typeface = fonts.regular
        }
        val policyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.4f
            typeface = fonts.bold
        }
        val totalLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7f
            typeface = fonts.regular
        }
        val totalLabelBold = Paint(totalLabel).apply {
            color = COLOR_INK
            typeface = fonts.bold
        }
        val totalVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7f
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val totalValBold = Paint(totalVal).apply {
            typeface = fonts.bold
        }
        val grandLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.8f
            typeface = fonts.bold
        }
        val grandVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 8.2f
            typeface = fonts.bold
            textAlign = Paint.Align.RIGHT
        }
        val sigHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
        }
        val sigName = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.6f
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.2f
            typeface = fonts.italic
            textAlign = Paint.Align.CENTER
        }
        val ruleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_RULE
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }
        val ruleDarkStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_RULE_DARK
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }
        val thickLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        val headerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            style = Paint.Style.FILL
        }
        val altRowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ALT_ROW
            style = Paint.Style.FILL
        }

        fun lineHeight(paint: Paint): Float = paint.fontMetrics.let { it.descent - it.ascent }
        fun ascentOffset(paint: Paint): Float = -paint.fontMetrics.ascent
        fun descent(paint: Paint): Float = paint.fontMetrics.descent
    }
}
