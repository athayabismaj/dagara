package id.dagara.app.ui.transaksi.suratjalan

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5PageSpec
import id.dagara.app.ui.transaksi.dokumen.A5PaginatedPage
import id.dagara.app.ui.transaksi.dokumen.A5TextLayout
import id.dagara.app.ui.transaksi.dokumen.A5VectorSink
import id.dagara.app.ui.transaksi.dokumen.drawA5Line
import id.dagara.app.ui.transaksi.dokumen.drawA5Rect
import id.dagara.app.ui.transaksi.dokumen.emitA5VectorText
import id.dagara.app.ui.transaksi.dokumen.paginateA5Items
import kotlin.math.max
import kotlin.math.min

enum class SuratJalanSection {
    HEADER,
    META,
    RECIPIENT,
    FLEET,
    INSTRUCTION,
    TABLE_HEADER,
    ITEM_ROW,
    TOTAL_MUATAN,
    SIGNATURE,
    FOOTER,
    PAGE_NUMBER,
}

data class SuratJalanTextRecord(
    val pageIndex: Int,
    val section: SuratJalanSection,
    val itemNumber: Int?,
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

fun interface SuratJalanDrawObserver {
    fun onTextDrawn(record: SuratJalanTextRecord)
}

internal data class SuratJalanColumnWidths(
    val check: Float,
    val no: Float,
    val name: Float,
    val qty: Float,
    val unit: Float,
)

internal data class SuratJalanMeasuredItem(
    val item: SuratJalanLineItem,
    val isChecked: Boolean,
    val nameLines: List<String>,
    val noteLines: List<String>,
    val unitLines: List<String>,
    val height: Float,
)

internal data class SuratJalanInfoRow(
    val label: String,
    val valueLines: List<String>,
    val isMuted: Boolean,
)

@ConsistentCopyVisibility
data class SuratJalanDocumentPlan internal constructor(
    val data: SuratJalanData,
    internal val columns: SuratJalanColumnWidths,
    internal val headerHeight: Float,
    internal val metaBlockHeight: Float,
    internal val recipientBlockHeight: Float,
    internal val fleetBlockHeight: Float,
    internal val instructionBlockHeight: Float,
    internal val tableHeaderHeight: Float,
    internal val totalMuatanLines: List<String>,
    internal val totalMuatanHeight: Float,
    internal val signatureHeight: Float,
    internal val footerHeight: Float,
    internal val storeNameLines: List<String>,
    internal val branchLines: List<String>,
    internal val metaRows: List<SuratJalanInfoRow>,
    internal val recipientRows: List<SuratJalanInfoRow>,
    internal val fleetRows: List<SuratJalanInfoRow>,
    internal val instructionLines: List<String>,
    internal val cashierSigLines: List<String>,
    internal val driverSigLines: List<String>,
    internal val recipientSigLines: List<String>,
    internal val footerLines: List<String>,
    internal val pages: List<A5PaginatedPage<SuratJalanMeasuredItem>>,
) {
    val pageCount: Int get() = pages.size

    internal val totalBottomBlockHeight: Float
        get() = totalMuatanHeight + SIGNATURE_GAP + signatureHeight + FOOTER_GAP + footerHeight

    internal companion object {
        const val SIGNATURE_GAP = 14f
        const val FOOTER_GAP = 10f
    }
}

/**
 * Mesin tunggal tata letak & gambar Surat Jalan A5.
 * Memakai ulang [A5PageSpec], [A5DocumentFonts], [A5TextLayout], dan [paginateA5Items]
 * dari modul dokumen bersama tanpa menyalin utilitas faktur.
 */
object SuratJalanRenderer {
    private val COLOR_INK = Color.rgb(17, 17, 17)
    private val COLOR_MUTED = Color.rgb(102, 102, 102)
    private val COLOR_RULE = Color.rgb(190, 190, 190)
    private val COLOR_RULE_DARK = Color.rgb(34, 34, 34)
    private val COLOR_HEADER_BG = Color.rgb(245, 245, 245)
    private val COLOR_ALT_ROW = Color.rgb(250, 250, 250)

    private const val CELL_PAD_X = 4f
    private const val CELL_PAD_Y = 3.5f
    private const val LABEL_COL_W = 86f
    private const val SECTION_GAP = 8f
    private const val HEADER_GAP = 8f
    private const val SUMMARY_GAP = 8f
    private const val SIG_SPACE = 28f
    private const val CHECKBOX_SIZE = 7.5f

    fun planDocument(
        data: SuratJalanData,
        fonts: A5DocumentFonts = A5DocumentFonts.default(),
    ): SuratJalanDocumentPlan {
        val p = SjPaints(fonts)
        val printableW = A5PageSpec.PRINTABLE_WIDTH
        val valMaxW = printableW - LABEL_COL_W - 8f

        // 1. Kepala tengah: SURAT JALAN, nama toko (turun baris bila panjang), cabang, nomor SJ.
        val storeNameLines = if (data.storeName.isNotBlank()) {
            A5TextLayout.wrapText(data.storeName, p.storeTitle, printableW)
        } else {
            emptyList()
        }
        val branchLines = data.branchLabel?.let {
            A5TextLayout.wrapText(it, p.storeBranch, printableW)
        }.orEmpty()

        val headerHeight = A5TextLayout.lineHeight(p.docKicker) + 3f +
            A5TextLayout.linesHeight(storeNameLines, p.storeTitle, 1.5f) +
            (if (storeNameLines.isNotEmpty()) 2f else 0f) +
            A5TextLayout.linesHeight(branchLines, p.storeBranch, 1.2f) +
            (if (branchLines.isNotEmpty()) 2f else 0f) +
            A5TextLayout.lineHeight(p.sjNumber) + 7f

        // 2. Info terbit & no. faktur.
        val metaRows = listOf(
            SuratJalanInfoRow("Tanggal terbit", A5TextLayout.wrapText(data.issuedAtText, p.valBold, valMaxW), false),
            SuratJalanInfoRow("No. faktur", A5TextLayout.wrapText(data.invoiceNumber, p.valBold, valMaxW), false),
        )
        val metaBlockHeight = measureInfoRowsHeight(metaRows, p) + 2f

        // 3. Tujuan pengiriman.
        val recipientRows = buildList {
            add(
                SuratJalanInfoRow(
                    label = "Penerima",
                    valueLines = A5TextLayout.wrapText(data.displayRecipientName, p.valBold, valMaxW),
                    isMuted = data.isRecipientEmpty,
                ),
            )
            add(
                SuratJalanInfoRow(
                    label = "Nomor HP",
                    valueLines = A5TextLayout.wrapText(data.displayRecipientPhone, p.valBold, valMaxW),
                    isMuted = data.isRecipientPhoneEmpty,
                ),
            )
            if (!data.isSelfPickup) {
                add(
                    SuratJalanInfoRow(
                        label = "Alamat kirim",
                        valueLines = A5TextLayout.wrapText(data.displayAddress, p.valBold, valMaxW),
                        isMuted = data.isAddressEmpty,
                    ),
                )
            }
        }
        val recipientBlockHeight = A5TextLayout.lineHeight(p.sectionHeader) + 3f + measureInfoRowsHeight(recipientRows, p)

        // 4. Armada (tanpa sopir, nomor polisi, atau ongkos kirim bila Ambil sendiri).
        val fleetRows = buildList {
            add(
                SuratJalanInfoRow(
                    label = "Cara kirim",
                    valueLines = A5TextLayout.wrapText(data.fleetLabel, p.valBold, valMaxW),
                    isMuted = false,
                ),
            )
            if (!data.isSelfPickup) {
                add(
                    SuratJalanInfoRow(
                        label = "Sopir",
                        valueLines = A5TextLayout.wrapText(data.displayDriverName, p.valBold, valMaxW),
                        isMuted = data.isDriverEmpty,
                    ),
                )
                add(
                    SuratJalanInfoRow(
                        label = "Nomor polisi",
                        valueLines = A5TextLayout.wrapText(data.displayVehiclePlate, p.valBold, valMaxW),
                        isMuted = data.isVehiclePlateEmpty,
                    ),
                )
                data.deliveryFeeText?.let { fee ->
                    add(
                        SuratJalanInfoRow(
                            label = "Ongkos kirim",
                            valueLines = A5TextLayout.wrapText(fee, p.valBold, valMaxW),
                            isMuted = false,
                        ),
                    )
                }
            }
        }
        val fleetBlockHeight = A5TextLayout.lineHeight(p.sectionHeader) + 3f + measureInfoRowsHeight(fleetRows, p)

        // 5. Instruksi / catatan (bila ada).
        val instructionLines = data.instructions?.let {
            A5TextLayout.wrapText(it, p.valRegular, printableW)
        }.orEmpty()
        val instructionBlockHeight = if (instructionLines.isNotEmpty()) {
            A5TextLayout.lineHeight(p.sectionHeader) + 3f +
                A5TextLayout.linesHeight(instructionLines, p.valRegular, 1.5f)
        } else {
            0f
        }

        // 6. Tabel rincian barang (tanpa harga/subtotal rupiah).
        val columns = computeColumns(data, p, printableW)
        val tableHeaderHeight = A5TextLayout.lineHeight(p.tableHeader) + 7f
        val measuredItems = data.items.mapIndexed { idx, item ->
            val nameLines = A5TextLayout.wrapText(item.name, p.cellBold, columns.name - CELL_PAD_X * 2f)
            val noteLines = item.note?.let {
                A5TextLayout.wrapText("Cat: $it", p.itemNote, columns.name - CELL_PAD_X * 2f)
            }.orEmpty()
            val unitLines = A5TextLayout.wrapText(item.unitText, p.cellRegular, columns.unit - CELL_PAD_X * 2f)
            val mainTextLines = max(max(nameLines.size, unitLines.size), 1)
            val h = CELL_PAD_Y * 2f +
                (mainTextLines * A5TextLayout.lineHeight(p.cellBold)) +
                (if (noteLines.isNotEmpty()) 1.5f + noteLines.size * A5TextLayout.lineHeight(p.itemNote) else 0f)
            SuratJalanMeasuredItem(
                item = item,
                isChecked = idx in data.checkedItemIndices,
                nameLines = nameLines,
                noteLines = noteLines,
                unitLines = unitLines,
                height = max(h, 14f),
            )
        }

        // 7. Total muatan (tanpa menjumlahkan satuan berbeda).
        val totalMuatanLabelW = 68f
        val totalMuatanValMaxW = (printableW - totalMuatanLabelW - 8f).coerceAtLeast(80f)
        val totalMuatanLines = A5TextLayout.wrapText(data.totalMuatanText, p.totalVal, totalMuatanValMaxW)
        val totalMuatanHeight = max(
            A5TextLayout.lineHeight(p.totalLabel),
            A5TextLayout.linesHeight(totalMuatanLines, p.totalVal, 1.2f),
        ) + 10f

        // 8. Tiga kolom tanda tangan: Kasir, Sopir, Penerima.
        val sigColW = printableW / 3f
        val sigNameMaxW = sigColW - 8f
        val cashierSigLines = A5TextLayout.wrapText(data.cashierName, p.sigName, sigNameMaxW)
        val driverSigLines = if (data.driverSignatureName.isNotBlank()) {
            A5TextLayout.wrapText(data.driverSignatureName, p.sigName, sigNameMaxW)
        } else {
            emptyList()
        }
        val recipientSigLines = if (data.recipientSignatureName.isNotBlank()) {
            A5TextLayout.wrapText(data.recipientSignatureName, p.sigName, sigNameMaxW)
        } else {
            emptyList()
        }
        val maxSigNameH = max(
            A5TextLayout.linesHeight(cashierSigLines, p.sigName, 1f),
            max(
                A5TextLayout.linesHeight(driverSigLines, p.sigName, 1f),
                A5TextLayout.linesHeight(recipientSigLines, p.sigName, 1f),
            ),
        )
        val signatureHeight = A5TextLayout.lineHeight(p.sigHeader) + SIG_SPACE + maxSigNameH + 4f

        val footerLines = A5TextLayout.wrapText(SURAT_JALAN_FOOTER_NOTE, p.footer, printableW)
        val footerHeight = A5TextLayout.linesHeight(footerLines, p.footer, 1.2f)

        val totalBottomH = totalMuatanHeight +
            SuratJalanDocumentPlan.SIGNATURE_GAP + signatureHeight +
            SuratJalanDocumentPlan.FOOTER_GAP + footerHeight

        val firstPageIntroH = metaBlockHeight + SECTION_GAP +
            recipientBlockHeight + SECTION_GAP +
            fleetBlockHeight +
            (if (instructionBlockHeight > 0f) SECTION_GAP + instructionBlockHeight else 0f) +
            SECTION_GAP + A5TextLayout.lineHeight(p.sectionHeader) + 3f

        val firstPageStartY = A5PageSpec.MARGIN_TOP + headerHeight + HEADER_GAP + firstPageIntroH
        val contPageStartY = A5PageSpec.MARGIN_TOP + headerHeight + HEADER_GAP +
            A5TextLayout.lineHeight(p.sectionHeader) + 3f

        val pages = paginateA5Items(
            items = measuredItems,
            itemHeight = { it.height },
            firstPageStartY = firstPageStartY,
            continuationPageStartY = contPageStartY,
            tableHeaderHeight = tableHeaderHeight,
            contentBottom = A5PageSpec.CONTENT_BOTTOM,
            summaryGap = SUMMARY_GAP,
            totalBottomBlockHeight = totalBottomH,
        )

        return SuratJalanDocumentPlan(
            data = data,
            columns = columns,
            headerHeight = headerHeight,
            metaBlockHeight = metaBlockHeight,
            recipientBlockHeight = recipientBlockHeight,
            fleetBlockHeight = fleetBlockHeight,
            instructionBlockHeight = instructionBlockHeight,
            tableHeaderHeight = tableHeaderHeight,
            totalMuatanLines = totalMuatanLines,
            totalMuatanHeight = totalMuatanHeight,
            signatureHeight = signatureHeight,
            footerHeight = footerHeight,
            storeNameLines = storeNameLines,
            branchLines = branchLines,
            metaRows = metaRows,
            recipientRows = recipientRows,
            fleetRows = fleetRows,
            instructionLines = instructionLines,
            cashierSigLines = cashierSigLines,
            driverSigLines = driverSigLines,
            recipientSigLines = recipientSigLines,
            footerLines = footerLines,
            pages = pages,
        )
    }

    fun drawPage(
        canvas: Canvas,
        plan: SuratJalanDocumentPlan,
        pageIndex: Int,
        fonts: A5DocumentFonts = A5DocumentFonts.default(),
        observer: SuratJalanDrawObserver? = null,
    ) {
        drawPageInternal(canvas, plan, pageIndex, fonts, observer, vectorSink = null)
    }

    internal fun drawPageInternal(
        canvas: Canvas,
        plan: SuratJalanDocumentPlan,
        pageIndex: Int,
        fonts: A5DocumentFonts = A5DocumentFonts.default(),
        observer: SuratJalanDrawObserver? = null,
        vectorSink: A5VectorSink? = null,
    ) {
        val page = plan.pages[pageIndex]
        val data = plan.data
        val p = SjPaints(fonts)
        val left = A5PageSpec.MARGIN_X
        val right = A5PageSpec.PAGE_WIDTH_PT - A5PageSpec.MARGIN_X
        val centerX = A5PageSpec.PAGE_WIDTH_PT * 0.5f
        val printableW = A5PageSpec.PRINTABLE_WIDTH

        canvas.drawColor(Color.WHITE)

        // 1. Kepala tengah.
        var y = A5PageSpec.MARGIN_TOP
        y += A5TextLayout.ascentOffset(p.docKicker)
        drawText(canvas, "SURAT JALAN", centerX, y, p.docKicker, pageIndex, SuratJalanSection.HEADER, null, observer, vectorSink)
        y += A5TextLayout.descent(p.docKicker) + 3f

        plan.storeNameLines.forEach { line ->
            y += A5TextLayout.ascentOffset(p.storeTitle)
            drawText(canvas, line, centerX, y, p.storeTitle, pageIndex, SuratJalanSection.HEADER, null, observer, vectorSink)
            y += A5TextLayout.descent(p.storeTitle) + 1.5f
        }
        if (plan.storeNameLines.isNotEmpty()) y += 0.5f

        plan.branchLines.forEach { line ->
            y += A5TextLayout.ascentOffset(p.storeBranch)
            drawText(canvas, line, centerX, y, p.storeBranch, pageIndex, SuratJalanSection.HEADER, null, observer, vectorSink)
            y += A5TextLayout.descent(p.storeBranch) + 1.2f
        }
        if (plan.branchLines.isNotEmpty()) y += 0.8f

        y += A5TextLayout.ascentOffset(p.sjNumber)
        drawText(canvas, data.suratJalanNumber, centerX, y, p.sjNumber, pageIndex, SuratJalanSection.HEADER, null, observer, vectorSink)
        y += A5TextLayout.descent(p.sjNumber)

        val ruleY = A5PageSpec.MARGIN_TOP + plan.headerHeight - 2f
        drawA5Line(canvas, left, ruleY, right, ruleY, p.thickLine, vectorSink)
        y = ruleY + HEADER_GAP

        // 2..5. Blok info hanya di halaman pertama.
        if (pageIndex == 0) {
            y = drawInfoRows(canvas, plan.metaRows, left, right, y, p, pageIndex, SuratJalanSection.META, observer, vectorSink)
            y += 2f
            drawA5Line(canvas, left, y, right, y, p.ruleStroke, vectorSink)
            y += SECTION_GAP

            y = drawSectionHeading(canvas, "TUJUAN PENGIRIMAN", left, y, p, pageIndex, SuratJalanSection.RECIPIENT, observer, vectorSink)
            y = drawInfoRows(canvas, plan.recipientRows, left, right, y, p, pageIndex, SuratJalanSection.RECIPIENT, observer, vectorSink)
            y += SECTION_GAP

            y = drawSectionHeading(canvas, "ARMADA", left, y, p, pageIndex, SuratJalanSection.FLEET, observer, vectorSink)
            y = drawInfoRows(canvas, plan.fleetRows, left, right, y, p, pageIndex, SuratJalanSection.FLEET, observer, vectorSink)

            if (plan.instructionLines.isNotEmpty()) {
                y += SECTION_GAP
                val heading = if (data.isSelfPickup) "CATATAN" else "INSTRUKSI UNTUK SOPIR"
                y = drawSectionHeading(canvas, heading, left, y, p, pageIndex, SuratJalanSection.INSTRUCTION, observer, vectorSink)
                plan.instructionLines.forEach { line ->
                    y += A5TextLayout.ascentOffset(p.valRegular)
                    drawText(canvas, line, left, y, p.valRegular, pageIndex, SuratJalanSection.INSTRUCTION, null, observer, vectorSink)
                    y += A5TextLayout.descent(p.valRegular) + 1.5f
                }
            }
            y += SECTION_GAP
        }

        // 6. Tabel rincian barang (header diulang di setiap halaman yang memiliki barang).
        if (page.items.isNotEmpty()) {
            val cols = plan.columns
            y = drawSectionHeading(canvas, "RINCIAN BARANG", left, y, p, pageIndex, SuratJalanSection.TABLE_HEADER, observer, vectorSink)
            val xCheck = left
            val xNo = xCheck + cols.check
            val xName = xNo + cols.no
            val xQty = xName + cols.name
            val xUnit = xQty + cols.qty

            val thRect = RectF(left, y, right, y + plan.tableHeaderHeight)
            drawA5Rect(canvas, thRect, p.headerFill, vectorSink)
            drawA5Rect(canvas, thRect, p.ruleDarkStroke, vectorSink)
            val thBaseline = y + (plan.tableHeaderHeight - A5TextLayout.lineHeight(p.tableHeader)) / 2f +
                A5TextLayout.ascentOffset(p.tableHeader)

            drawText(canvas, "CEK", xCheck + cols.check * 0.5f, thBaseline, p.tableHeaderCenter, pageIndex, SuratJalanSection.TABLE_HEADER, null, observer, vectorSink)
            drawText(canvas, "NO", xNo + cols.no * 0.5f, thBaseline, p.tableHeaderCenter, pageIndex, SuratJalanSection.TABLE_HEADER, null, observer, vectorSink)
            drawText(canvas, "NAMA BARANG", xName + CELL_PAD_X, thBaseline, p.tableHeaderLeft, pageIndex, SuratJalanSection.TABLE_HEADER, null, observer, vectorSink)
            drawText(canvas, "QTY", xQty + cols.qty - CELL_PAD_X, thBaseline, p.tableHeaderRight, pageIndex, SuratJalanSection.TABLE_HEADER, null, observer, vectorSink)
            drawText(canvas, "SATUAN", xUnit + CELL_PAD_X, thBaseline, p.tableHeaderLeft, pageIndex, SuratJalanSection.TABLE_HEADER, null, observer, vectorSink)
            y += plan.tableHeaderHeight

            page.items.forEachIndexed { rowIdx, measured ->
                val item = measured.item
                val rowTop = y
                val rowBottom = y + measured.height
                if (rowIdx % 2 == 1) {
                    drawA5Rect(canvas, RectF(left, rowTop, right, rowBottom), p.altRowFill, vectorSink)
                }
                drawA5Line(canvas, left, rowBottom, right, rowBottom, p.ruleStroke, vectorSink)

                val cbLeft = xCheck + (cols.check - CHECKBOX_SIZE) * 0.5f
                val cbTop = rowTop + CELL_PAD_Y + 0.5f
                val cbRect = RectF(cbLeft, cbTop, cbLeft + CHECKBOX_SIZE, cbTop + CHECKBOX_SIZE)
                drawA5Rect(canvas, cbRect, p.ruleDarkStroke, vectorSink)
                if (measured.isChecked) {
                    drawA5Line(canvas, cbLeft + 1.5f, cbTop + 3.8f, cbLeft + 3.2f, cbTop + 5.8f, p.checkStroke, vectorSink)
                    drawA5Line(canvas, cbLeft + 3.2f, cbTop + 5.8f, cbLeft + 6.2f, cbTop + 1.8f, p.checkStroke, vectorSink)
                }

                val firstBaseline = rowTop + CELL_PAD_Y + A5TextLayout.ascentOffset(p.cellBold)
                drawText(canvas, item.number.toString(), xNo + cols.no * 0.5f, firstBaseline, p.cellCenter, pageIndex, SuratJalanSection.ITEM_ROW, item.number, observer, vectorSink)

                var nameY = rowTop + CELL_PAD_Y
                measured.nameLines.forEach { line ->
                    nameY += A5TextLayout.ascentOffset(p.cellBold)
                    drawText(canvas, line, xName + CELL_PAD_X, nameY, p.cellBold, pageIndex, SuratJalanSection.ITEM_ROW, item.number, observer, vectorSink)
                    nameY += A5TextLayout.descent(p.cellBold)
                }
                if (measured.noteLines.isNotEmpty()) {
                    nameY += 1.5f
                    measured.noteLines.forEach { line ->
                        nameY += A5TextLayout.ascentOffset(p.itemNote)
                        drawText(canvas, line, xName + CELL_PAD_X, nameY, p.itemNote, pageIndex, SuratJalanSection.ITEM_ROW, item.number, observer, vectorSink)
                        nameY += A5TextLayout.descent(p.itemNote)
                    }
                }

                drawText(canvas, item.qtyText, xQty + cols.qty - CELL_PAD_X, firstBaseline, p.cellBoldRight, pageIndex, SuratJalanSection.ITEM_ROW, item.number, observer, vectorSink)

                var unitY = rowTop + CELL_PAD_Y
                measured.unitLines.forEach { line ->
                    unitY += A5TextLayout.ascentOffset(p.cellRegular)
                    drawText(canvas, line, xUnit + CELL_PAD_X, unitY, p.cellRegular, pageIndex, SuratJalanSection.ITEM_ROW, item.number, observer, vectorSink)
                    unitY += A5TextLayout.descent(p.cellRegular)
                }

                y = rowBottom
            }
            drawA5Line(canvas, left, y, right, y, p.thickLine, vectorSink)
            y += SUMMARY_GAP
        }

        // 7..8. Total muatan + 3 tanda tangan + catatan (tidak pernah terpisah halaman).
        if (page.includeBottomBlock) {
            drawA5Line(canvas, left, y, right, y, p.ruleDarkStroke, vectorSink)
            y += 4f
            val labelBaseline = y + A5TextLayout.ascentOffset(p.totalLabel)
            drawText(canvas, "Total muatan", left, labelBaseline, p.totalLabel, pageIndex, SuratJalanSection.TOTAL_MUATAN, null, observer, vectorSink)

            var ty = y
            plan.totalMuatanLines.forEach { line ->
                ty += A5TextLayout.ascentOffset(p.totalVal)
                drawText(canvas, line, right, ty, p.totalVal, pageIndex, SuratJalanSection.TOTAL_MUATAN, null, observer, vectorSink)
                ty += A5TextLayout.descent(p.totalVal) + 1.2f
            }
            y = max(labelBaseline + A5TextLayout.descent(p.totalLabel), ty) + 3.5f
            drawA5Line(canvas, left, y, right, y, p.thickLine, vectorSink)

            y += SuratJalanDocumentPlan.SIGNATURE_GAP

            val sigColW = printableW / 3f
            val centers = listOf(
                left + sigColW * 0.5f,
                left + sigColW * 1.5f,
                left + sigColW * 2.5f,
            )
            val headers = listOf("Kasir", "Sopir", "Penerima")
            val sigLineY = y + A5TextLayout.lineHeight(p.sigHeader) + SIG_SPACE - 4f
            val halfLine = min(sigColW * 0.38f, 44f)
            val sigHeaderBaseline = y + A5TextLayout.ascentOffset(p.sigHeader)

            headers.forEachIndexed { i, title ->
                drawText(canvas, title, centers[i], sigHeaderBaseline, p.sigHeader, pageIndex, SuratJalanSection.SIGNATURE, null, observer, vectorSink)
                drawA5Line(canvas, centers[i] - halfLine, sigLineY, centers[i] + halfLine, sigLineY, p.ruleStroke, vectorSink)
            }

            val names = listOf(plan.cashierSigLines, plan.driverSigLines, plan.recipientSigLines)
            var maxSigBottom = sigLineY + 4f
            names.forEachIndexed { i, lines ->
                var sy = sigLineY + 4f
                lines.forEach { line ->
                    sy += A5TextLayout.ascentOffset(p.sigName)
                    drawText(canvas, line, centers[i], sy, p.sigName, pageIndex, SuratJalanSection.SIGNATURE, null, observer, vectorSink)
                    sy += A5TextLayout.descent(p.sigName) + 1f
                }
                if (sy > maxSigBottom) maxSigBottom = sy
            }

            y = maxSigBottom + SuratJalanDocumentPlan.FOOTER_GAP
            plan.footerLines.forEach { line ->
                y += A5TextLayout.ascentOffset(p.footer)
                drawText(canvas, line, centerX, y, p.footer, pageIndex, SuratJalanSection.FOOTER, null, observer, vectorSink)
                y += A5TextLayout.descent(p.footer) + 1.2f
            }
        }

        // Nomor halaman bila lebih dari 1 halaman.
        if (plan.pageCount > 1) {
            val footerBaseline = A5PageSpec.PAGE_HEIGHT_PT - A5PageSpec.MARGIN_BOTTOM - A5TextLayout.descent(p.rightMuted)
            drawText(
                canvas,
                "Halaman ${pageIndex + 1} dari ${plan.pageCount}",
                right,
                footerBaseline,
                p.rightMuted,
                pageIndex,
                SuratJalanSection.PAGE_NUMBER,
                null,
                observer,
                vectorSink,
            )
        }
    }

    private fun drawSectionHeading(
        canvas: Canvas,
        title: String,
        left: Float,
        startY: Float,
        p: SjPaints,
        pageIndex: Int,
        section: SuratJalanSection,
        observer: SuratJalanDrawObserver?,
        vectorSink: A5VectorSink?,
    ): Float {
        val baseline = startY + A5TextLayout.ascentOffset(p.sectionHeader)
        drawText(canvas, title, left, baseline, p.sectionHeader, pageIndex, section, null, observer, vectorSink)
        return startY + A5TextLayout.lineHeight(p.sectionHeader) + 3f
    }

    private fun drawInfoRows(
        canvas: Canvas,
        rows: List<SuratJalanInfoRow>,
        left: Float,
        right: Float,
        startY: Float,
        p: SjPaints,
        pageIndex: Int,
        section: SuratJalanSection,
        observer: SuratJalanDrawObserver?,
        vectorSink: A5VectorSink?,
    ): Float {
        var y = startY
        rows.forEach { row ->
            val valuePaint = if (row.isMuted) p.valMuted else p.valBold
            val firstBaseline = y + A5TextLayout.ascentOffset(valuePaint)
            drawText(canvas, row.label, left, firstBaseline, p.infoLabel, pageIndex, section, null, observer, vectorSink)
            var vy = y
            row.valueLines.ifEmpty { listOf(SURAT_JALAN_EMPTY_LABEL) }.forEach { line ->
                vy += A5TextLayout.ascentOffset(valuePaint)
                drawText(canvas, line, left + LABEL_COL_W + 4f, vy, valuePaint, pageIndex, section, null, observer, vectorSink)
                vy += A5TextLayout.descent(valuePaint)
            }
            y = max(firstBaseline + A5TextLayout.descent(p.infoLabel), vy) + 2.5f
        }
        val _unusedRight = right
        return y
    }

    private fun measureInfoRowsHeight(rows: List<SuratJalanInfoRow>, p: SjPaints): Float =
        rows.sumOf { row ->
            val paint = if (row.isMuted) p.valMuted else p.valBold
            (max(row.valueLines.size, 1) * A5TextLayout.lineHeight(paint) + 2.5f).toDouble()
        }.toFloat()

    private fun computeColumns(
        data: SuratJalanData,
        p: SjPaints,
        printableW: Float,
    ): SuratJalanColumnWidths {
        val checkW = 24f
        val maxNo = max(22f, p.cellCenter.measureText(data.items.maxOfOrNull { it.number.toString() } ?: "1") + CELL_PAD_X * 2f)
        val noW = max(maxNo, p.tableHeaderCenter.measureText("NO") + CELL_PAD_X * 2f)
        val qtyW = max(
            p.tableHeaderRight.measureText("QTY") + CELL_PAD_X * 2f,
            (data.items.maxOfOrNull { p.cellBoldRight.measureText(it.qtyText) } ?: 0f) + CELL_PAD_X * 2f,
        ).coerceIn(36f, 68f)
        val unitW = max(
            p.tableHeaderLeft.measureText("SATUAN") + CELL_PAD_X * 2f,
            min(62f, (data.items.maxOfOrNull { p.cellRegular.measureText(it.unitText) } ?: 0f) + CELL_PAD_X * 2f),
        ).coerceAtLeast(42f)
        val nameW = (printableW - (checkW + noW + qtyW + unitW)).coerceAtLeast(120f)
        return SuratJalanColumnWidths(checkW, noW, nameW, qtyW, unitW)
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        paint: Paint,
        pageIndex: Int,
        section: SuratJalanSection,
        itemNumber: Int?,
        observer: SuratJalanDrawObserver?,
        vectorSink: A5VectorSink?,
    ) {
        canvas.drawText(text, x, baselineY, paint)
        emitA5VectorText(vectorSink, text, x, baselineY, paint)
        if (observer != null && text.isNotEmpty()) {
            val w = paint.measureText(text)
            val left = when (paint.textAlign) {
                Paint.Align.CENTER -> x - w * 0.5f
                Paint.Align.RIGHT -> x - w
                else -> x
            }
            val fm = paint.fontMetrics
            observer.onTextDrawn(
                SuratJalanTextRecord(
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

    private class SjPaints(fonts: A5DocumentFonts) {
        val docKicker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.5f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val storeTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 12f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
        }
        val storeBranch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8f
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val sjNumber = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.5f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
        }
        val sectionHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.bold
            letterSpacing = 0.04f
        }
        val infoLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.2f
            typeface = fonts.regular
        }
        val valBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = fonts.bold
        }
        val valRegular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = fonts.regular
        }
        val valMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.2f
            typeface = fonts.italic
        }
        val tableHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.bold
        }
        val tableHeaderLeft = Paint(tableHeader).apply { textAlign = Paint.Align.LEFT }
        val tableHeaderCenter = Paint(tableHeader).apply { textAlign = Paint.Align.CENTER }
        val tableHeaderRight = Paint(tableHeader).apply { textAlign = Paint.Align.RIGHT }
        val cellCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = fonts.bold
        }
        val cellRegular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = fonts.regular
        }
        val cellBoldRight = Paint(cellBold).apply { textAlign = Paint.Align.RIGHT }
        val itemNote = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.2f
            typeface = fonts.italic
        }
        val totalLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.6f
            typeface = fonts.bold
        }
        val totalVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.6f
            typeface = fonts.bold
            textAlign = Paint.Align.RIGHT
        }
        val sigHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7f
            typeface = fonts.bold
            textAlign = Paint.Align.CENTER
        }
        val sigName = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.8f
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.6f
            typeface = fonts.italic
            textAlign = Paint.Align.CENTER
        }
        val rightMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.5f
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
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
        val checkStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            strokeWidth = 1.0f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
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
    }
}
