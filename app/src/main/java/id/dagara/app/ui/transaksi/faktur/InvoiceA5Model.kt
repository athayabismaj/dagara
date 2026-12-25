package id.dagara.app.ui.transaksi.faktur

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.printer.DELIVERY_FEE_LABEL
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.data.printer.receiptAdjustments
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.ui.common.IndonesianNumberWords
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.transaksi.detail.ReceiptDocumentStatus
import id.dagara.app.ui.transaksi.detail.ReceiptPaymentSummary
import id.dagara.app.ui.transaksi.detail.ReceiptTaxSnapshot
import id.dagara.app.ui.transaksi.detail.formatReceiptTimestamp
import id.dagara.app.ui.transaksi.detail.resolveReceiptDocumentStatus
import id.dagara.app.ui.transaksi.detail.resolveReceiptPaymentSummary
import id.dagara.app.ui.transaksi.detail.resolveReceiptTaxSnapshot
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ID_LOCALE = Locale.forLanguageTag("id-ID")
private val QTY_FMT = DecimalFormat("0.##", DecimalFormatSymbols(ID_LOCALE))

data class InvoiceA5LineItem(
    val number: Int,
    val name: String,
    val note: String?,
    val qtyText: String,
    val unitText: String,
    val unitPriceText: String,
    val subtotalText: String,
)

data class InvoiceA5AmountRow(
    val label: String,
    val value: String,
    val isGrandTotal: Boolean = false,
    val isBold: Boolean = false,
)

data class InvoiceA5Arithmetic(
    val grossSubtotal: Long,
    val itemDiscount: Long,
    val noteDiscount: Long,
    val totalDiscount: Long,
    val taxableBase: Long,
    val taxAmount: Long,
    val isTaxInclude: Boolean,
    val roundingAmount: Long,
    val total: Long,
) {
    /**
     * Invarian:
     * - Pajak nonaktif / INCLUDE: Subtotal - diskon + pembulatan == Total
     * - Pajak EXCLUDE: Subtotal - diskon + pajak + pembulatan == Total
     */
    fun expectedTotal(): Long = if (isTaxInclude || taxAmount == 0L) {
        grossSubtotal - totalDiscount + roundingAmount
    } else {
        grossSubtotal - totalDiscount + taxAmount + roundingAmount
    }
}

data class InvoiceA5Data(
    val storeName: String,
    val branchLabel: String?,
    val address: String?,
    val phone: String?,
    val status: ReceiptDocumentStatus,
    val printedAtText: String,
    val invoiceNumber: String,
    val dateText: String,
    val cashierName: String,
    val customerName: String,
    val paymentMethodText: String,
    val noteText: String,
    val items: List<InvoiceA5LineItem>,
    val terbilangText: String,
    val terms: List<String>,
    val bankAccounts: List<ReceiptBankAccountDto>,
    val arithmetic: InvoiceA5Arithmetic,
    val taxSnapshot: ReceiptTaxSnapshot?,
    val amountRows: List<InvoiceA5AmountRow>,
    val paymentRows: List<InvoiceA5AmountRow>,
    val paymentNoticeText: String?,
    val footerText: String?,
    val customerSignatureName: String,
    val cashierSignatureName: String,
) {
    val isVoidedOrRefunded: Boolean
        get() = status == ReceiptDocumentStatus.DIBATALKAN || status == ReceiptDocumentStatus.DIREFUND
}

fun computeInvoiceArithmetic(tx: CashTransactionDetail): InvoiceA5Arithmetic {
    val grossFromItems = tx.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.priceAtTransaction.multiply(item.quantity))
    }.toLongSafe()
    val grossSubtotal = if (tx.grossSubtotal > BigDecimal.ZERO) {
        tx.grossSubtotal.toLongSafe()
    } else {
        grossFromItems
    }
    val itemSubtotalSum = tx.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.subtotal)
    }.toLongSafe()
    val computedItemDiscount = (grossSubtotal - itemSubtotalSum).coerceAtLeast(0L)
    val itemDiscount = if (tx.itemDiscountTotal > BigDecimal.ZERO) {
        tx.itemDiscountTotal.toLongSafe()
    } else {
        computedItemDiscount
    }
    val noteDiscount = when {
        tx.transactionDiscountAmount > BigDecimal.ZERO -> tx.transactionDiscountAmount.toLongSafe()
        tx.totalDiscountAmount > BigDecimal.ZERO ->
            (tx.totalDiscountAmount.toLongSafe() - itemDiscount).coerceAtLeast(0L)
        else -> 0L
    }
    val totalDiscount = itemDiscount + noteDiscount
    val taxActive = tx.taxEnabled && tx.taxAmount > BigDecimal.ZERO
    val taxAmount = if (taxActive) tx.taxAmount.toLongSafe() else 0L
    val isTaxInclude = taxActive && tx.taxMode.equals("INCLUDE", ignoreCase = true)
    val taxableBase = if (taxActive) tx.taxableBase.toLongSafe() else 0L
    val rounding = tx.roundingAmount.toLongSafe()
    val total = tx.total.toLongSafe()
    return InvoiceA5Arithmetic(
        grossSubtotal = grossSubtotal,
        itemDiscount = itemDiscount,
        noteDiscount = noteDiscount,
        totalDiscount = totalDiscount,
        taxableBase = taxableBase,
        taxAmount = taxAmount,
        isTaxInclude = isTaxInclude,
        roundingAmount = rounding,
        total = total,
    )
}

fun buildInvoiceA5Data(
    tx: CashTransactionDetail,
    profile: DocumentBusinessProfile,
    isLocalUnsynced: Boolean = false,
    cachedAtMillis: Long? = null,
    offlineDataLabel: String? = null,
    printedAtText: String? = null,
): InvoiceA5Data {
    val status = resolveReceiptDocumentStatus(tx)
    val isVoidedOrRefunded = status == ReceiptDocumentStatus.DIBATALKAN ||
        status == ReceiptDocumentStatus.DIREFUND
    val arithmetic = computeInvoiceArithmetic(tx)
    val taxSnapshot = resolveReceiptTaxSnapshot(tx)
    val nowLabel = printedAtText?.trim()?.takeIf(String::isNotEmpty)
        ?: SimpleDateFormat("d MMM yyyy, HH.mm", ID_LOCALE).format(Date())

    val lines = tx.items.mapIndexed { idx, item ->
        InvoiceA5LineItem(
            number = idx + 1,
            name = item.productName.ifBlank { "Barang" },
            note = item.note?.trim()?.takeIf(String::isNotEmpty),
            qtyText = QTY_FMT.format(item.quantity),
            unitText = item.unitName?.trim()?.takeIf(String::isNotEmpty) ?: "-",
            unitPriceText = formatRupiahFull(item.priceAtTransaction.toLongSafe()),
            subtotalText = formatRupiahFull(item.subtotal.toLongSafe()),
        )
    }

    val amountRows = buildList {
        add(InvoiceA5AmountRow("Subtotal", formatRupiahFull(arithmetic.grossSubtotal)))
        if (arithmetic.itemDiscount > 0L) {
            add(InvoiceA5AmountRow("Diskon item", "−${formatRupiahFull(arithmetic.itemDiscount)}"))
        }
        if (arithmetic.noteDiscount > 0L) {
            add(InvoiceA5AmountRow("Diskon nota", "−${formatRupiahFull(arithmetic.noteDiscount)}"))
        }
        if (taxSnapshot != null) {
            if (taxSnapshot.taxableBase > 0L) {
                add(InvoiceA5AmountRow("DPP", formatRupiahFull(taxSnapshot.taxableBase)))
            }
            val label = "${taxSnapshot.label} ${taxSnapshot.rateText}%".trim()
            if (taxSnapshot.isInclude) {
                add(InvoiceA5AmountRow("$label (termasuk)", formatRupiahFull(taxSnapshot.taxAmount)))
            } else {
                add(InvoiceA5AmountRow(label, "+${formatRupiahFull(taxSnapshot.taxAmount)}"))
            }
        }
        if (arithmetic.roundingAmount != 0L) {
            val sign = if (arithmetic.roundingAmount < 0L) "−" else "+"
            add(InvoiceA5AmountRow("Pembulatan tunai", "$sign${formatRupiahFull(kotlin.math.abs(arithmetic.roundingAmount))}"))
        }
        val adjustments = tx.receiptAdjustments()
        if (adjustments.deliveryFeeInTotal > BigDecimal.ZERO) {
            add(InvoiceA5AmountRow(DELIVERY_FEE_LABEL, "+${formatRupiahFull(adjustments.deliveryFeeInTotal.toLongSafe())}"))
        }
        add(InvoiceA5AmountRow("Total tagihan", formatRupiahFull(arithmetic.total), isGrandTotal = true, isBold = true))
        if (adjustments.deliveryFeeOutsideTotal > BigDecimal.ZERO) {
            add(InvoiceA5AmountRow(DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, formatRupiahFull(adjustments.deliveryFeeOutsideTotal.toLongSafe())))
        }
    }

    val paymentRows = mutableListOf<InvoiceA5AmountRow>()
    var paymentNotice: String? = null
    if (!isVoidedOrRefunded) {
        when (val summary = resolveReceiptPaymentSummary(
            tx = tx,
            fallbackDataAsOf = offlineDataLabel,
            isLocalUnsynced = isLocalUnsynced,
            cachedAtMillis = cachedAtMillis,
        )) {
            is ReceiptPaymentSummary.SettledCash -> {
                paymentRows += InvoiceA5AmountRow("Uang diterima", formatRupiahFull(summary.tendered))
                paymentRows += InvoiceA5AmountRow("Kembalian", formatRupiahFull(summary.change), isBold = true)
            }
            is ReceiptPaymentSummary.SettledNonCash -> {
                paymentRows += InvoiceA5AmountRow(
                    "Dibayar (${summary.methodLabel})",
                    formatRupiahFull(summary.paid),
                    isBold = true,
                )
            }
            is ReceiptPaymentSummary.UnsettledKnown -> {
                paymentRows += InvoiceA5AmountRow("Dibayar", formatRupiahFull(summary.paid))
                paymentRows += InvoiceA5AmountRow("Sisa piutang", formatRupiahFull(summary.remaining), isBold = true)
            }
            is ReceiptPaymentSummary.UnsettledUnknownBalance -> {
                paymentNotice = summary.dataAsOfLabel
            }
            ReceiptPaymentSummary.VoidedOrRefunded -> Unit
        }
    }

    val customerName = tx.customerName?.trim()?.takeIf(String::isNotEmpty) ?: "Pelanggan umum"
    val cashierName = tx.cashierName?.trim()?.takeIf(String::isNotEmpty) ?: "Kasir"
    val methodText = formatInvoiceMethods(tx.paymentMethods)
    val noteDisplay = when {
        status == ReceiptDocumentStatus.DIBATALKAN ->
            tx.voidReason?.trim()?.takeIf(String::isNotEmpty)?.let { "Batal: $it" } ?: "Transaksi dibatalkan"
        status == ReceiptDocumentStatus.DIREFUND ->
            tx.refundReason?.trim()?.takeIf(String::isNotEmpty)?.let { "Refund: $it" } ?: "Transaksi direfund"
        else ->
            tx.notes
                ?.replace(Regex("""\[PENGIRIMAN\].*"""), "")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: "-"
    }

    // DIBATALKAN dan DIREFUND tidak boleh menampilkan rekening transfer.
    val visibleBankAccounts = if (isVoidedOrRefunded) {
        emptyList()
    } else {
        profile.bankAccounts
            .sortedBy { it.sortOrder }
            .filter { it.bankName.isNotBlank() && it.accountNumber.isNotBlank() }
    }

    return InvoiceA5Data(
        storeName = profile.cleanStoreName,
        branchLabel = profile.cleanBranchLabel,
        address = profile.cleanAddress,
        phone = profile.cleanPhone,
        status = status,
        printedAtText = nowLabel,
        invoiceNumber = tx.receiptNumber(),
        dateText = formatReceiptTimestamp(tx.createdAt),
        cashierName = cashierName,
        customerName = customerName,
        paymentMethodText = methodText,
        noteText = noteDisplay,
        items = lines,
        terbilangText = IndonesianNumberWords.terbilangRupiah(arithmetic.total),
        terms = profile.cleanInvoiceTerms,
        bankAccounts = visibleBankAccounts,
        arithmetic = arithmetic,
        taxSnapshot = taxSnapshot,
        amountRows = amountRows,
        paymentRows = paymentRows,
        paymentNoticeText = paymentNotice,
        footerText = profile.cleanInvoiceFooter,
        customerSignatureName = if (customerName == "Pelanggan umum") "........................" else customerName,
        cashierSignatureName = cashierName,
    )
}

private fun formatInvoiceMethods(methods: List<String>): String {
    if (methods.isEmpty()) return "Tunai"
    return methods.map { raw ->
        when (raw.trim().uppercase()) {
            "CASH", "TUNAI" -> "Tunai"
            "TRANSFER", "BANK_TRANSFER" -> "Transfer"
            "QRIS" -> "QRIS"
            "DEBIT", "CARD" -> "Kartu"
            "TEMPO", "CREDIT", "HUTANG" -> "Tempo"
            "DP", "DOWN_PAYMENT" -> "DP"
            else -> raw.trim()
        }
    }.distinct().joinToString(" + ")
}

private fun BigDecimal.toLongSafe(): Long = setScale(0, RoundingMode.HALF_UP).toLong()
