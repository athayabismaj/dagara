package id.dagara.app.ui.salestransactions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.PaymentReference
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.printer.DELIVERY_FEE_LABEL
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_NOTE
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.REPRINT_MARK
import id.dagara.app.data.printer.androidPrintJobName
import id.dagara.app.data.printer.receiptAdjustments
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.ui.common.displayContactLine
import id.dagara.app.ui.common.displayReceiptSubtitle
import id.dagara.app.ui.common.displayReceiptTitle
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.kasir.berhasil.WAITING_FOR_LABELS_TEXT
import id.dagara.app.ui.dashboard.owner.formatIndonesianDateShort
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Helper aksi struk lama (bagikan teks, cetak thermal, dan faktur PDF A5) yang diekstrak dari
 * `AdminReceiptDetailScreen.kt`. Dipakai ulang oleh Detail struk baru sampai T3.
 */
internal fun BigDecimal?.formatReceiptMoney(): String {
    val value = this ?: BigDecimal.ZERO
    return "Rp " + DecimalFormat("#,##0", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))).format(value)
}

internal fun copyReceiptNumberToClipboard(
    context: Context,
    receiptNumber: String,
    notifier: AppNotifier? = null,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = ClipData.newPlainText("Nomor Struk", receiptNumber)
    clipboard?.setPrimaryClip(clip)
    notifier?.success("Nomor struk disalin: $receiptNumber", key = "copy_receipt")
}

internal fun shareReceiptText(
    context: Context,
    transaction: CashTransactionDetail,
    storeName: String = "",
    bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
) {
    val text = buildReceiptShareText(transaction, storeName, bankAccounts)
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, "Bagikan Struk Transaksi")
    context.startActivity(shareIntent)
}

internal fun formatReceiptPaymentMethod(method: String): String = when (method.lowercase()) {
    "tunai", "cash" -> "Tunai"
    "qris" -> "QRIS"
    "transfer", "bank_transfer" -> "Transfer Bank"
    "hutang", "credit" -> "Hutang"
    "dp", "down_payment" -> "DP"
    else -> method.replaceFirstChar { it.uppercase() }
}

internal fun CashTransactionDetail.activeCheckoutPayments() = payments.filter {
    it.amount > BigDecimal.ZERO &&
        !it.paymentSource.equals("VOID_REVERSAL", ignoreCase = true) &&
        !it.paymentSource.equals("REFUND_REVERSAL", ignoreCase = true)
}

internal fun CashTransactionDetail.hasVisibleTax(): Boolean =
    taxEnabled && (taxAmount > BigDecimal.ZERO || taxableBase > BigDecimal.ZERO)

internal fun CashTransactionDetail.taxRateLabel(): String {
    val label = taxLabel?.takeIf { it.isNotBlank() } ?: "PPN"
    return "$label ${taxRate.stripTrailingZeros().toPlainString()}%"
}

internal fun buildReceiptShareText(
    transaction: CashTransactionDetail,
    storeName: String = "",
    bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
): String {
    val isVoided = transaction.status.equals("voided", true)
    val isRefunded = transaction.status.equals("refunded", true)
    val remaining = transaction.remainingAmount()
    val isSettled = !isVoided && !isRefunded && remaining <= BigDecimal.ZERO
    val statusText = when {
        isVoided -> "BATAL / VOID"
        isRefunded -> "REFUND"
        isSettled -> "LUNAS"
        transaction.paymentMethods.any { it.lowercase() in setOf("dp", "partial") } -> "DP / UANG MUKA"
        transaction.paymentMethods.any { it.lowercase() in setOf("hutang", "credit") } -> "HUTANG"
        else -> transaction.status.uppercase()
    }

    val sb = StringBuilder()
    if (storeName.isNotBlank()) {
        sb.appendLine("*${storeName.trim()}*")
    }
    sb.appendLine("Bukti Transaksi Pembayaran")
    sb.appendLine("================================")
    sb.appendLine("No. Struk : ${transaction.receiptNumber()}")
    transaction.oldReceiptNumber()?.let { sb.appendLine("No. lama  : $it") }
    sb.appendLine("Tanggal   : ${formatOwnerReceiptDateTime(transaction.createdAt)}")
    sb.appendLine("Kasir     : ${transaction.cashierName ?: "-"}")
    sb.appendLine("Pelanggan : ${transaction.customerName ?: "Pelanggan umum"}")
    sb.appendLine("Status    : $statusText")
    sb.appendLine("--------------------------------")
    sb.appendLine("RINCIAN BARANG:")
    transaction.items.forEach { item ->
        val qtyUnitText = formatTransactionQtyWithOptionalUnit(item.quantity, item.unitName)
        sb.appendLine("• ${item.productName.ifBlank { "Barang" }}")
        sb.appendLine("  $qtyUnitText x ${item.priceAtTransaction.formatReceiptMoney()} = ${item.subtotal.formatReceiptMoney()}")
        item.note?.trim()?.takeIf { it.isNotBlank() }?.let { note ->
            sb.appendLine("  Catatan: $note")
        }
    }
    sb.appendLine("--------------------------------")
    val grossSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.priceAtTransaction.multiply(item.quantity))
    }
    val totalItemSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.subtotal)
    }
    val itemDiscount = grossSubtotal.subtract(totalItemSubtotal).coerceAtLeast(BigDecimal.ZERO)
    val adjustments = transaction.receiptAdjustments()
    val diskonNota = adjustments.noteDiscount
    val deliveryFee = adjustments.deliveryFeeInTotal
    val hasTax = transaction.hasVisibleTax()
    val hasRounding = transaction.roundingAmount.compareTo(BigDecimal.ZERO) != 0

    if (itemDiscount > BigDecimal.ZERO || diskonNota > BigDecimal.ZERO || deliveryFee > BigDecimal.ZERO || hasTax || hasRounding) {
        sb.appendLine("Subtotal  : ${grossSubtotal.formatReceiptMoney()}")
        if (itemDiscount > BigDecimal.ZERO) {
            sb.appendLine("Diskon Item: -${itemDiscount.formatReceiptMoney()}")
        }
        if (diskonNota > BigDecimal.ZERO) {
            sb.appendLine("Diskon Nota: -${diskonNota.formatReceiptMoney()}")
        }
        if (deliveryFee > BigDecimal.ZERO) {
            sb.appendLine("Ongkos Kirim: +${deliveryFee.formatReceiptMoney()}")
        }
        if (hasTax) {
            if (transaction.taxableBase > BigDecimal.ZERO) {
                sb.appendLine("DPP       : ${transaction.taxableBase.formatReceiptMoney()}")
            }
            if (transaction.taxMode.equals("INCLUDE", ignoreCase = true)) {
                sb.appendLine("${transaction.taxRateLabel()} (Incl.): ${transaction.taxAmount.formatReceiptMoney()}")
            } else {
                sb.appendLine("${transaction.taxRateLabel()} : +${transaction.taxAmount.formatReceiptMoney()}")
            }
        }
        if (hasRounding) {
            val sign = if (transaction.roundingAmount > BigDecimal.ZERO) "+" else "-"
            sb.appendLine("Pembulatan: $sign${transaction.roundingAmount.abs().formatReceiptMoney()}")
        }
    }
    sb.appendLine("TOTAL     : ${transaction.total.formatReceiptMoney()}")
    if (adjustments.deliveryFeeOutsideTotal > BigDecimal.ZERO) {
        sb.appendLine("$DELIVERY_FEE_LABEL: ${adjustments.deliveryFeeOutsideTotal.formatReceiptMoney()} $DELIVERY_FEE_OUTSIDE_TOTAL_NOTE")
    }
    val checkoutPayments = transaction.activeCheckoutPayments()
    val methods = if (checkoutPayments.isNotEmpty()) {
        checkoutPayments.map { formatReceiptPaymentMethod(it.method) }.distinct().joinToString(" + ")
    } else {
        transaction.paymentMethods.joinToString(" + ") { formatReceiptPaymentMethod(it) }.ifBlank { "Tunai" }
    }
    sb.appendLine("Metode    : $methods")
    if (checkoutPayments.size > 1 || checkoutPayments.any { !it.reference.isNullOrBlank() }) {
        checkoutPayments.forEach { p ->
            val refSuffix = PaymentReference.parse(p.reference)?.parts?.joinToString(", ", " (", ")").orEmpty()
            sb.appendLine("  • ${formatReceiptPaymentMethod(p.method)}: ${p.amount.formatReceiptMoney()}$refSuffix")
        }
    }
    val tenderedAmount = if (transaction.amountTendered > BigDecimal.ZERO) transaction.amountTendered else transaction.paidAmount
    val isCash = checkoutPayments.any { it.method.lowercase() in setOf("tunai", "cash") } ||
        transaction.paymentMethods.any { it.lowercase() in setOf("tunai", "cash") } ||
        (checkoutPayments.isEmpty() && transaction.paymentMethods.isEmpty())
    if (isCash || transaction.amountTendered > BigDecimal.ZERO) {
        sb.appendLine("Uang Diterima : ${tenderedAmount.formatReceiptMoney()}")
        if (transaction.changeAmount > BigDecimal.ZERO || isCash) {
            sb.appendLine("Kembalian : ${transaction.changeAmount.formatReceiptMoney()}")
        }
    } else {
        sb.appendLine("Dibayar   : ${transaction.paidAmount.formatReceiptMoney()}")
    }
    if (remaining > BigDecimal.ZERO) {
        sb.appendLine("Sisa      : ${remaining.formatReceiptMoney()}")
    }
    if (isVoided && !transaction.voidReason.isNullOrBlank()) {
        sb.appendLine("Alasan Batal: ${transaction.voidReason}")
    }
    sb.appendLine("================================")
    if (bankAccounts.isNotEmpty()) {
        sb.appendLine("Pembayaran transfer:")
        bankAccounts.forEach { acc ->
            sb.appendLine("• ${acc.bankName} ${acc.accountNumber} (a.n. ${acc.accountHolder})")
        }
        sb.appendLine("--------------------------------")
    }
    if (storeName.isNotBlank()) {
        sb.appendLine("Terima kasih telah berbelanja di ${storeName.trim()}.")
    } else {
        sb.appendLine("Terima kasih telah berbelanja.")
    }
    return sb.toString()
}

internal fun printTransactionReceipt(
    context: Context,
    transaction: CashTransactionDetail,
    coroutineScope: CoroutineScope? = null,
    storeConfig: CachedStoreConfig = CachedStoreConfig(),
    notifier: AppNotifier? = null,
    onFeedback: ((String, Boolean) -> Unit)? = null,
) {
    val app = context.applicationContext as? id.dagara.app.DagaraApplication
    val printer = app?.appContainer?.receiptPrinter

    if (printer == null) {
        printTransactionReceiptPdf(context, transaction, storeConfig)
        return
    }

    val scope = coroutineScope ?: CoroutineScope(Dispatchers.Main)
    scope.launch {
        if (printer.isWaitingForLabels) {
            onFeedback?.invoke(WAITING_FOR_LABELS_TEXT, false) ?: notifier?.info(WAITING_FOR_LABELS_TEXT, key = "print_receipt")
        }
        val result = printer.print(transaction)
        when (result) {
            is PrinterResult.Success -> {
                if (onFeedback != null) {
                    onFeedback("Struk berhasil dicetak ke printer.", false)
                } else {
                    notifier?.success("Struk berhasil dicetak ke printer.", key = "print_receipt")
                }
            }
            is PrinterResult.Error -> {
                if (result.reason == PrinterErrorReason.SYSTEM_ONLY) {
                    printTransactionReceiptPdf(context, transaction, storeConfig, isReprint = printer.isReprint(transaction))
                } else if (onFeedback != null) {
                    onFeedback(result.message, true)
                } else {
                    notifier?.error(
                        title = result.message,
                        key = "print_receipt_error",
                        bypassServerDownSuppression = true,
                    )
                }
            }
        }
    }
}

internal fun printTransactionReceiptPdf(
    context: Context,
    transaction: CashTransactionDetail,
    storeConfig: CachedStoreConfig = CachedStoreConfig(),
    isReprint: Boolean = false,
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    printManager.print(
        androidPrintJobName(transaction),
        TransactionReceiptPrintAdapter(context, transaction, storeConfig, isReprint),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
    )
}

private class TransactionReceiptPrintAdapter(
    private val context: Context,
    private val transaction: CashTransactionDetail,
    private val storeConfig: CachedStoreConfig = CachedStoreConfig(),
    private val isReprint: Boolean = false,
) : PrintDocumentAdapter() {
    private lateinit var attributes: PrintAttributes

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        signal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (signal.isCanceled) return callback.onLayoutCancelled()
        attributes = newAttributes
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder("faktur-${transaction.receiptNumber()}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build(),
            true
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        signal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        val document = PrintedPdfDocument(context, attributes)
        try {
            if (signal.isCanceled) return callback.onWriteCancelled()
            val page = document.startPage(0)
            drawInvoice(page)
            document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use(document::writeTo)
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Faktur gagal dicetak")
        } finally {
            document.close()
        }
    }

    private fun drawInvoice(page: PdfDocument.Page) {
        val canvas = page.canvas
        val pageWidth = page.info.pageWidth.toFloat()
        val pageHeight = page.info.pageHeight.toFloat()

        val left = 28f
        val right = pageWidth - 28f
        val printableWidth = right - left

        val isVoided = transaction.status.equals("voided", true)
        val isSettled = !isVoided && transaction.remainingAmount() <= BigDecimal.ZERO

        val colorBrand = android.graphics.Color.rgb(16, 83, 60)
        val colorDark = android.graphics.Color.rgb(15, 23, 42)
        val colorMuted = android.graphics.Color.rgb(100, 116, 139)
        val colorBorder = android.graphics.Color.rgb(203, 213, 225)
        val colorHeaderBg = android.graphics.Color.rgb(241, 245, 249)
        val colorAltRow = android.graphics.Color.rgb(248, 250, 252)
        val colorLunas = android.graphics.Color.rgb(21, 128, 61)
        val colorTempo = android.graphics.Color.rgb(194, 65, 12)
        val colorVoid = android.graphics.Color.rgb(185, 28, 28)

        val storeTitlePaint = Paint().apply {
            color = colorBrand
            textSize = 14f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val storeSubPaint = Paint().apply {
            color = colorMuted
            textSize = 7.5f
            typeface = android.graphics.Typeface.DEFAULT
            isAntiAlias = true
        }
        val docTitlePaint = Paint().apply {
            color = if (isVoided) colorVoid else colorDark
            textSize = 15f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val badgeTextPaint = Paint().apply {
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        val rightMutedPaint = Paint().apply {
            color = colorMuted
            textSize = 7.5f
            typeface = android.graphics.Typeface.DEFAULT
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = colorBorder
            strokeWidth = 0.75f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        val thickLinePaint = Paint().apply {
            color = colorBrand
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        val metaLabelPaint = Paint().apply {
            color = colorMuted
            textSize = 7.5f
            typeface = android.graphics.Typeface.DEFAULT
            isAntiAlias = true
        }
        val metaValPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val tableHeaderPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val tableCellPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.DEFAULT
            isAntiAlias = true
        }
        val tableCellBoldPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val fillPaint = Paint().apply {
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        var y = 28f

        val pdfMedia = loadPdfReceiptMediaSnapshot(context)
        val storeTitle = storeConfig.displayReceiptTitle()
        val storeHeader = storeConfig.displayReceiptSubtitle()
        val storeContact = storeConfig.displayContactLine()

        val headerTextLeft = left + drawPdfHeaderLogoIfPresent(canvas, pdfMedia.logoBitmap, left, y - 12f)
        if (storeTitle.isNotBlank()) {
            canvas.drawText(storeTitle, headerTextLeft, y, storeTitlePaint)
        }
        canvas.drawText(if (isVoided) "FAKTUR PENJUALAN (BATAL)" else "FAKTUR PENJUALAN", right, y, docTitlePaint)
        y += 11f

        if (storeHeader.isNotBlank()) {
            canvas.drawText(storeHeader, headerTextLeft, y, storeSubPaint)
        }

        val statusText: String
        val badgeBgColor: Int
        val badgeBorderColor: Int
        val badgeTextColor: Int

        when {
            isVoided -> {
                statusText = "BATAL / VOID"
                badgeBgColor = android.graphics.Color.rgb(254, 242, 242)
                badgeBorderColor = android.graphics.Color.rgb(254, 202, 202)
                badgeTextColor = colorVoid
            }
            isSettled -> {
                statusText = "LUNAS"
                badgeBgColor = android.graphics.Color.rgb(240, 253, 244)
                badgeBorderColor = android.graphics.Color.rgb(187, 247, 208)
                badgeTextColor = colorLunas
            }
            else -> {
                statusText = "TEMPO / BELUM LUNAS"
                badgeBgColor = android.graphics.Color.rgb(254, 243, 199)
                badgeBorderColor = android.graphics.Color.rgb(253, 230, 138)
                badgeTextColor = colorTempo
            }
        }

        val badgeWidth = 92f
        val badgeHeight = 13f
        val badgeRect = android.graphics.RectF(right - badgeWidth, y - 9f, right, y - 9f + badgeHeight)
        fillPaint.color = badgeBgColor
        canvas.drawRoundRect(badgeRect, 3f, 3f, fillPaint)
        val badgeStroke = Paint().apply {
            color = badgeBorderColor
            strokeWidth = 0.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        canvas.drawRoundRect(badgeRect, 3f, 3f, badgeStroke)
        badgeTextPaint.color = badgeTextColor
        canvas.drawText(statusText, badgeRect.centerX(), y + 1f, badgeTextPaint)
        y += 10f

        if (storeContact.isNotBlank()) {
            canvas.drawText(storeContact, headerTextLeft, y, storeSubPaint)
        }
        canvas.drawText("Dicetak: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(java.util.Date())}", right, y, rightMutedPaint)
        if (isReprint) canvas.drawText(REPRINT_MARK, badgeRect.left - 6f, badgeRect.bottom - 3f, rightMutedPaint)
        y += 8f

        canvas.drawLine(left, y, right, y, thickLinePaint)
        y += 8f

        val metaBoxHeight = 44f
        fillPaint.color = android.graphics.Color.rgb(250, 250, 250)
        canvas.drawRoundRect(android.graphics.RectF(left, y, right, y + metaBoxHeight), 4f, 4f, fillPaint)
        canvas.drawRoundRect(android.graphics.RectF(left, y, right, y + metaBoxHeight), 4f, 4f, linePaint)

        val splitX = left + (printableWidth * 0.52f)
        canvas.drawLine(splitX, y, splitX, y + metaBoxHeight, linePaint)

        val leftPad = left + 8f
        canvas.drawText("No. Faktur", leftPad, y + 12f, metaLabelPaint)
        val invoiceText = ": ${transaction.receiptNumber()}"
        val invoiceMaxWidth = (splitX - 6f) - (leftPad + 52f)
        val invoicePaint = if (invoiceMaxWidth > 0f && metaValPaint.measureText(invoiceText) > invoiceMaxWidth) {
            Paint(metaValPaint).apply {
                while (textSize > 5.5f && measureText(invoiceText) > invoiceMaxWidth) {
                    textSize -= 0.5f
                }
            }
        } else {
            metaValPaint
        }
        canvas.drawText(invoiceText, leftPad + 52f, y + 12f, invoicePaint)
        canvas.drawText("Tanggal", leftPad, y + 24f, metaLabelPaint)
        canvas.drawText(": ${formatOwnerReceiptDateTime(transaction.createdAt)}", leftPad + 52f, y + 24f, metaValPaint)
        canvas.drawText("Kasir", leftPad, y + 36f, metaLabelPaint)
        canvas.drawText(": ${transaction.cashierName ?: "Kasir Toko"}", leftPad + 52f, y + 36f, metaValPaint)

        val rightPad = splitX + 8f
        canvas.drawText("Kepada Yth", rightPad, y + 12f, metaLabelPaint)
        val customerName = transaction.customerName?.ifBlank { null } ?: "Pelanggan umum"
        canvas.drawText(": $customerName", rightPad + 58f, y + 12f, metaValPaint)
        canvas.drawText("Pembayaran", rightPad, y + 24f, metaLabelPaint)
        val paymentMethodStr = transaction.paymentMethods.joinToString(", ") { formatReceiptPaymentMethod(it) }.ifBlank { "Tunai" }
        canvas.drawText(": $paymentMethodStr", rightPad + 58f, y + 24f, metaValPaint)
        canvas.drawText("Keterangan", rightPad, y + 36f, metaLabelPaint)
        val noteDisplay = if (isVoided) {
            "Batal: " + (transaction.voidReason ?: "-")
        } else {
            transaction.notes?.replace(Regex("""\[PENGIRIMAN\].*"""), "")?.trim()?.take(30)?.ifBlank { null } ?: "Penjualan Toko"
        }
        canvas.drawText(": $noteDisplay", rightPad + 58f, y + 36f, metaValPaint)

        y += metaBoxHeight + 10f

        val colNoW = 20f
        val colQtyW = 34f
        val colUnitW = 38f
        val colPriceW = 68f
        val colTotalW = 74f
        val colNameW = printableWidth - (colNoW + colQtyW + colUnitW + colPriceW + colTotalW)

        val xNo = left
        val xName = xNo + colNoW
        val xQty = xName + colNameW
        val xUnit = xQty + colQtyW
        val xPrice = xUnit + colUnitW

        fillPaint.color = colorHeaderBg
        canvas.drawRect(left, y, right, y + 18f, fillPaint)
        canvas.drawRect(left, y, right, y + 18f, linePaint)

        canvas.drawText("NO", xNo + (colNoW / 2f), y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("NAMA BARANG / MATERIAL", xName + 4f, y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.LEFT })
        canvas.drawText("QTY", xQty + colQtyW - 4f, y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText("SATUAN", xUnit + 4f, y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.LEFT })
        canvas.drawText("HARGA", xPrice + colPriceW - 4f, y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText("SUBTOTAL", right - 4f, y + 12f, tableHeaderPaint.apply { textAlign = Paint.Align.RIGHT })

        y += 18f

        val itemNotePaint = Paint(tableCellPaint).apply {
            textSize = 6.5f
            color = colorMuted
            textAlign = Paint.Align.LEFT
        }
        transaction.items.forEachIndexed { index, item ->
            val cleanNote = item.note?.trim()?.takeIf { it.isNotBlank() }
            val currentRowHeight = if (cleanNote != null) 24f else 16f
            if (y < pageHeight - 145f) {
                if (index % 2 == 1) {
                    fillPaint.color = colorAltRow
                    canvas.drawRect(left, y, right, y + currentRowHeight, fillPaint)
                }
                canvas.drawLine(left, y + currentRowHeight, right, y + currentRowHeight, linePaint)

                canvas.drawText("${index + 1}", xNo + (colNoW / 2f), y + 11.5f, tableCellPaint.apply { textAlign = Paint.Align.CENTER })
                canvas.drawText(item.productName.take(36), xName + 4f, y + 11.5f, tableCellBoldPaint.apply { textAlign = Paint.Align.LEFT })
                if (cleanNote != null) {
                    canvas.drawText("Cat: ${cleanNote.take(40)}", xName + 4f, y + 20.5f, itemNotePaint)
                }
                val qtyStr = if (item.quantity.stripTrailingZeros().scale() <= 0) {
                    item.quantity.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
                } else {
                    item.quantity.stripTrailingZeros().toPlainString()
                }
                canvas.drawText(qtyStr, xQty + colQtyW - 4f, y + 11.5f, tableCellBoldPaint.apply { textAlign = Paint.Align.RIGHT })
                val unitStr = resolveInvoiceUnitLabel(item.unitName)
                canvas.drawText(unitStr, xUnit + 4f, y + 11.5f, tableCellPaint.apply { textAlign = Paint.Align.LEFT })
                canvas.drawText(item.priceAtTransaction.formatReceiptMoney(), xPrice + colPriceW - 4f, y + 11.5f, tableCellPaint.apply { textAlign = Paint.Align.RIGHT })
                canvas.drawText(item.subtotal.formatReceiptMoney(), right - 4f, y + 11.5f, tableCellBoldPaint.apply { textAlign = Paint.Align.RIGHT })

                y += currentRowHeight
            }
        }

        canvas.drawLine(left, y, right, y, thickLinePaint)
        y += 8f

        val summarySplitX = left + (printableWidth * 0.54f)

        var yLeft = y
        val terbilangText = "Terbilang: " + DeliveryOrderFormatter.numberToWordsIndonesian(transaction.total.toLong()) + " Rupiah"
        val terbilangPaint = Paint().apply {
            color = colorBrand
            textSize = 7.5f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD_ITALIC)
            isAntiAlias = true
        }
        canvas.drawText(terbilangText.take(55), left, yLeft + 8f, terbilangPaint)
        yLeft += 16f

        val policyHeaderPaint = Paint().apply {
            color = colorDark
            textSize = 7f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val policyTextPaint = Paint().apply {
            color = colorMuted
            textSize = 6.5f
            typeface = android.graphics.Typeface.DEFAULT
            isAntiAlias = true
        }
        canvas.drawText("KETENTUAN TRANSAKSI:", left, yLeft + 4f, policyHeaderPaint)
        yLeft += 10f
        canvas.drawText("1. Barang yang sudah dibeli tidak dapat ditukar/dikembalikan tanpa bukti faktur sah.", left, yLeft + 2f, policyTextPaint)
        yLeft += 9f
        canvas.drawText("2. Klaim kerusakan/kekurangan fisik maksimal 1x24 jam sejak barang diterima.", left, yLeft + 2f, policyTextPaint)
        yLeft += 9f
        val issuerSuffix = if (storeTitle.isNotBlank()) " dari $storeTitle" else ""
        canvas.drawText("3. Faktur ini merupakan bukti pembayaran resmi yang sah$issuerSuffix.", left, yLeft + 2f, policyTextPaint)
        yLeft += 12f
        yLeft = drawPdfPaymentTransferAndQris(
            canvas = canvas,
            snapshot = pdfMedia,
            left = left,
            startY = yLeft,
            maxWidth = (summarySplitX - left - 12f).coerceAtLeast(60f),
            maxY = pageHeight - 70f,
        )

        var yRight = y
        val totalLabelPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.DEFAULT
            isAntiAlias = true
        }
        val totalValPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }

        val pdfGrossSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.priceAtTransaction.multiply(item.quantity))
        }
        val pdfTotalItemSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.subtotal)
        }
        val pdfItemDiscount = pdfGrossSubtotal.subtract(pdfTotalItemSubtotal).coerceAtLeast(BigDecimal.ZERO)
        val pdfAdjustments = transaction.receiptAdjustments()
        val pdfDiskonNota = pdfAdjustments.noteDiscount
        val pdfDeliveryFee = pdfAdjustments.deliveryFeeInTotal
        val pdfHasTax = transaction.hasVisibleTax()
        val pdfHasRounding = transaction.roundingAmount.compareTo(BigDecimal.ZERO) != 0

        canvas.drawText("Subtotal", summarySplitX + 12f, yRight + 8f, totalLabelPaint)
        canvas.drawText(pdfGrossSubtotal.formatReceiptMoney(), right - 4f, yRight + 8f, totalValPaint)
        yRight += 12f

        if (pdfItemDiscount > BigDecimal.ZERO) {
            val discPaint = Paint(totalValPaint).apply { color = colorLunas }
            canvas.drawText("Diskon Item", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText("-${pdfItemDiscount.formatReceiptMoney()}", right - 4f, yRight + 4f, discPaint)
            yRight += 12f
        }

        if (pdfDiskonNota > BigDecimal.ZERO) {
            val discPaint = Paint(totalValPaint).apply { color = colorLunas }
            canvas.drawText("Diskon Nota", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText("-${pdfDiskonNota.formatReceiptMoney()}", right - 4f, yRight + 4f, discPaint)
            yRight += 12f
        }

        if (pdfDeliveryFee > BigDecimal.ZERO) {
            canvas.drawText("Ongkos Kirim", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText("+${pdfDeliveryFee.formatReceiptMoney()}", right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f
        }

        if (pdfHasTax) {
            if (transaction.taxableBase > BigDecimal.ZERO) {
                canvas.drawText("DPP", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
                canvas.drawText(transaction.taxableBase.formatReceiptMoney(), right - 4f, yRight + 4f, totalValPaint)
                yRight += 12f
            }
            val isIncludeTax = transaction.taxMode.equals("INCLUDE", ignoreCase = true)
            val taxLabelPdf = if (isIncludeTax) "Incl. ${transaction.taxRateLabel()}" else transaction.taxRateLabel()
            val taxValPdf = if (isIncludeTax) transaction.taxAmount.formatReceiptMoney() else "+${transaction.taxAmount.formatReceiptMoney()}"
            canvas.drawText(taxLabelPdf, summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText(taxValPdf, right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f
        }

        if (pdfHasRounding) {
            val sign = if (transaction.roundingAmount > BigDecimal.ZERO) "+" else "-"
            canvas.drawText("Pembulatan Tunai", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText("$sign${transaction.roundingAmount.abs().formatReceiptMoney()}", right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f
        }

        val totalBoxRect = android.graphics.RectF(summarySplitX + 8f, yRight, right, yRight + 16f)
        fillPaint.color = android.graphics.Color.rgb(241, 245, 249)
        canvas.drawRoundRect(totalBoxRect, 3f, 3f, fillPaint)
        canvas.drawRoundRect(totalBoxRect, 3f, 3f, linePaint)

        val grandLabelPaint = Paint().apply {
            color = colorBrand
            textSize = 8.5f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
        val grandValPaint = Paint().apply {
            color = colorBrand
            textSize = 9.5f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        canvas.drawText("TOTAL TAGIHAN", summarySplitX + 12f, yRight + 11.5f, grandLabelPaint)
        canvas.drawText(transaction.total.formatReceiptMoney(), right - 4f, yRight + 11.5f, grandValPaint)
        yRight += 21f
        if (pdfAdjustments.deliveryFeeOutsideTotal > BigDecimal.ZERO) {
            canvas.drawText(DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText(pdfAdjustments.deliveryFeeOutsideTotal.formatReceiptMoney(), right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f
        }

        val pdfCheckoutPayments = transaction.activeCheckoutPayments()
        if (pdfCheckoutPayments.size > 1 || pdfCheckoutPayments.any { !it.reference.isNullOrBlank() }) {
            pdfCheckoutPayments.forEach { p ->
                val refText = PaymentReference.parse(p.reference)?.parts?.joinToString(", ", " (", ")").orEmpty()
                canvas.drawText("Bayar ${formatReceiptPaymentMethod(p.method)}$refText", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
                canvas.drawText(p.amount.formatReceiptMoney(), right - 4f, yRight + 4f, totalValPaint)
                yRight += 11f
            }
        }

        val pdfTenderedAmount = if (transaction.amountTendered > BigDecimal.ZERO) transaction.amountTendered else transaction.paidAmount
        val pdfIsCash = pdfCheckoutPayments.any { it.method.lowercase() in setOf("tunai", "cash") } ||
            transaction.paymentMethods.any { it.lowercase() in setOf("tunai", "cash") } ||
            (pdfCheckoutPayments.isEmpty() && transaction.paymentMethods.isEmpty())
        if (pdfIsCash || transaction.amountTendered > BigDecimal.ZERO) {
            canvas.drawText("Uang Diterima", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText(pdfTenderedAmount.formatReceiptMoney(), right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f

            if (transaction.changeAmount > BigDecimal.ZERO || pdfIsCash) {
                val changePaint = Paint(totalValPaint).apply { color = colorLunas }
                canvas.drawText("Kembalian", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
                canvas.drawText(transaction.changeAmount.formatReceiptMoney(), right - 4f, yRight + 4f, changePaint)
                yRight += 12f
            }
        } else {
            canvas.drawText("Jumlah Dibayar", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText(transaction.paidAmount.formatReceiptMoney(), right - 4f, yRight + 4f, totalValPaint)
            yRight += 12f
        }

        if (transaction.remainingAmount() > BigDecimal.ZERO) {
            val tempoPaint = Paint(totalValPaint).apply { color = colorTempo }
            canvas.drawText("Sisa Piutang / Tempo", summarySplitX + 12f, yRight + 4f, totalLabelPaint)
            canvas.drawText(transaction.remainingAmount().formatReceiptMoney(), right - 4f, yRight + 4f, tempoPaint)
            yRight += 12f
        }

        y = maxOf(yLeft + 14f, yRight + 14f)

        val sigColW = printableWidth * 0.42f
        val xSigLeft = left + (sigColW * 0.5f)
        val xSigRight = right - (sigColW * 0.5f)

        val sigHeaderPaint = Paint().apply {
            color = colorDark
            textSize = 8f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        val sigLinePaint = Paint().apply {
            color = colorDark
            textSize = 7.5f
            typeface = android.graphics.Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }

        canvas.drawText("Tanda Terima Pelanggan,", xSigLeft, y, sigHeaderPaint)
        canvas.drawText("Hormat Kami / Kasir,", xSigRight, y, sigHeaderPaint)

        y += 32f

        val custSign = if (customerName != "Pelanggan umum") "( ${customerName.take(22)} )" else "( ................................... )"
        canvas.drawText(custSign, xSigLeft, y, sigLinePaint)
        val cashierSign = "( ${transaction.cashierName ?: "Kasir"} )"
        canvas.drawText(cashierSign, xSigRight, y, sigLinePaint)

        y += 14f

        val footerPaint = Paint().apply {
            color = colorMuted
            textSize = 7f
            typeface = android.graphics.Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        val footerText = storeConfig.receiptFooter?.trim().orEmpty().ifBlank {
            if (storeTitle.isNotBlank()) {
                "*** Terima Kasih Atas Kunjungan & Kepercayaan Berbelanja di $storeTitle ***"
            } else {
                "*** Terima Kasih Atas Kunjungan & Kepercayaan ***"
            }
        }
        canvas.drawText(footerText, pageWidth / 2f, y, footerPaint)
    }
}

private val RECEIPT_DETAIL_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

internal fun formatOwnerReceiptDateTime(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "-"
    runCatching {
        val zdt = OffsetDateTime.parse(trimmed).atZoneSameInstant(RECEIPT_DETAIL_WIB_ZONE)
        val dateText = formatIndonesianDateShort(zdt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zdt.hour, zdt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val zdt = Instant.parse(trimmed).atZone(RECEIPT_DETAIL_WIB_ZONE)
        val dateText = formatIndonesianDateShort(zdt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zdt.hour, zdt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val ldt = LocalDateTime.parse(trimmed)
        val dateText = formatIndonesianDateShort(ldt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", ldt.hour, ldt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val date = LocalDate.parse(trimmed.take(10))
        return formatIndonesianDateShort(date)
    }
    return trimmed
}
