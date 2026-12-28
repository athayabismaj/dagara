package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.printer.DELIVERY_FEE_LABEL
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_NOTE
import id.dagara.app.data.printer.receiptTotals
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ID_LOCALE = Locale.forLanguageTag("id-ID")
private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", ID_LOCALE)
private val QTY_FMT = DecimalFormat("0.##", DecimalFormatSymbols(ID_LOCALE))

enum class ReceiptDocumentStatus(val badgeLabel: String) {
    LUNAS("LUNAS"),
    SEBAGIAN("DIBAYAR SEBAGIAN"),
    BELUM_LUNAS("BELUM LUNAS"),
    DIBATALKAN("DIBATALKAN"),
    DIREFUND("DIREFUND"),
}

sealed interface ReceiptPaymentSummary {
    data object VoidedOrRefunded : ReceiptPaymentSummary
    data class SettledCash(val tendered: Long, val change: Long) : ReceiptPaymentSummary
    data class SettledNonCash(val methodLabel: String, val paid: Long) : ReceiptPaymentSummary
    data class UnsettledKnown(val paid: Long, val remaining: Long) : ReceiptPaymentSummary
    /**
     * Koreksi 6: `receivableRemainingAmount` tidak tersedia dan transaksi belum lunas.
     * Jangan menebak dari `paidAmount` awal — tampilkan label `"Data per <waktu>"`.
     */
    data class UnsettledUnknownBalance(val dataAsOfLabel: String) : ReceiptPaymentSummary
}

data class ReceiptTaxSnapshot(
    val label: String,
    val rateText: String,
    val taxableBase: Long,
    val taxAmount: Long,
    val isInclude: Boolean,
)

fun resolveReceiptDocumentStatus(tx: CashTransactionDetail): ReceiptDocumentStatus {
    val status = tx.status.trim().uppercase()
    return when {
        status == "VOIDED" || status == "VOID" -> ReceiptDocumentStatus.DIBATALKAN
        status == "REFUNDED" -> ReceiptDocumentStatus.DIREFUND
        tx.receivableRemainingAmount != null -> {
            val remaining = tx.receivableRemainingAmount.coerceAtLeast(BigDecimal.ZERO)
            val paid = tx.total.subtract(remaining).coerceAtLeast(BigDecimal.ZERO)
            when {
                remaining <= BigDecimal.ZERO -> ReceiptDocumentStatus.LUNAS
                paid > BigDecimal.ZERO -> ReceiptDocumentStatus.SEBAGIAN
                else -> ReceiptDocumentStatus.BELUM_LUNAS
            }
        }
        tx.receivableStatus?.equals("PAID", ignoreCase = true) == true -> ReceiptDocumentStatus.LUNAS
        tx.receivableStatus?.equals("PARTIAL", ignoreCase = true) == true -> ReceiptDocumentStatus.SEBAGIAN
        tx.receivableStatus?.equals("UNPAID", ignoreCase = true) == true -> ReceiptDocumentStatus.BELUM_LUNAS
        tx.paidAmount >= tx.total && tx.total > BigDecimal.ZERO -> ReceiptDocumentStatus.LUNAS
        tx.paidAmount > BigDecimal.ZERO && tx.paidAmount < tx.total -> ReceiptDocumentStatus.SEBAGIAN
        tx.total <= BigDecimal.ZERO -> ReceiptDocumentStatus.LUNAS
        else -> ReceiptDocumentStatus.BELUM_LUNAS
    }
}

fun resolveReceiptTaxSnapshot(tx: CashTransactionDetail): ReceiptTaxSnapshot? {
    if (!tx.taxEnabled || tx.taxAmount <= BigDecimal.ZERO) return null
    val label = tx.taxLabel?.trim()?.takeIf(String::isNotEmpty) ?: "Pajak"
    val rateStr = formatTaxRate(tx.taxRate)
    return ReceiptTaxSnapshot(
        label = label,
        rateText = rateStr,
        taxableBase = tx.taxableBase.toLongExactSafe(),
        taxAmount = tx.taxAmount.toLongExactSafe(),
        isInclude = tx.taxMode.equals("INCLUDE", ignoreCase = true),
    )
}

const val UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL = "Sisa belum diketahui, sambungkan internet"

fun resolveReceiptPaymentSummary(
    tx: CashTransactionDetail,
    fallbackDataAsOf: String? = null,
    isLocalUnsynced: Boolean = false,
    cachedAtMillis: Long? = null,
): ReceiptPaymentSummary {
    val docStatus = resolveReceiptDocumentStatus(tx)
    if (docStatus == ReceiptDocumentStatus.DIBATALKAN || docStatus == ReceiptDocumentStatus.DIREFUND) {
        return ReceiptPaymentSummary.VoidedOrRefunded
    }
    val total = tx.total.toLongExactSafe()
    val hasTempoMethod = tx.paymentMethods.any { it.equals("TEMPO", ignoreCase = true) || it.equals("CREDIT", ignoreCase = true) }
    val isPureCash = tx.paymentMethods.size == 1 && tx.paymentMethods.first().equals("CASH", ignoreCase = true)

    // Bila sisa piutang tersedia dari server, gunakan selalu: Dibayar = Total - Sisa.
    tx.receivableRemainingAmount?.let { remBd ->
        val remaining = remBd.coerceAtLeast(BigDecimal.ZERO).toLongExactSafe()
        if (remaining > 0L) {
            val paid = (total - remaining).coerceAtLeast(0L)
            return ReceiptPaymentSummary.UnsettledKnown(paid = paid, remaining = remaining)
        }
        return if (isPureCash) {
            ReceiptPaymentSummary.SettledCash(
                tendered = tx.amountTendered.toLongExactSafe(),
                change = tx.changeAmount.toLongExactSafe(),
            )
        } else {
            ReceiptPaymentSummary.SettledNonCash(
                methodLabel = formatPrimaryMethodLabel(tx.paymentMethods),
                paid = total,
            )
        }
    }

    // Jika transaksi lunas menurut total/paidAmount tanpa sisa piutang.
    if (!hasTempoMethod && tx.paidAmount >= tx.total && tx.receivableId.isNullOrBlank()) {
        return if (isPureCash) {
            ReceiptPaymentSummary.SettledCash(
                tendered = tx.amountTendered.toLongExactSafe(),
                change = tx.changeAmount.toLongExactSafe(),
            )
        } else {
            ReceiptPaymentSummary.SettledNonCash(
                methodLabel = formatPrimaryMethodLabel(tx.paymentMethods),
                paid = total,
            )
        }
    }

    if (docStatus == ReceiptDocumentStatus.LUNAS) {
        return if (isPureCash) {
            ReceiptPaymentSummary.SettledCash(
                tendered = tx.amountTendered.toLongExactSafe(),
                change = tx.changeAmount.toLongExactSafe(),
            )
        } else {
            ReceiptPaymentSummary.SettledNonCash(
                methodLabel = formatPrimaryMethodLabel(tx.paymentMethods),
                paid = total,
            )
        }
    }

    // Struk tempo/DP lokal yang BELUM terkirim: sisa = total - pembayaran saat transaksi pasti benar
    // karena transaksi belum pernah sampai ke server sehingga belum mungkin dicicil.
    if (isLocalUnsynced) {
        val paid = tx.paidAmount.toLongExactSafe().coerceIn(0L, total)
        val remaining = (total - paid).coerceAtLeast(0L)
        return ReceiptPaymentSummary.UnsettledKnown(paid = paid, remaining = remaining)
    }

    // Transaksi server belum lunas tanpa `receivableRemainingAmount`:
    // tampilkan "Data per <waktu simpan cache>", bukan waktu struk dibuat.
    // Bila waktu simpan cache tidak diketahui, tulis "Sisa belum diketahui, sambungkan internet".
    if (cachedAtMillis != null && cachedAtMillis > 0L) {
        val savedAtText = formatReceiptTimestamp(Instant.ofEpochMilli(cachedAtMillis).toString())
        return ReceiptPaymentSummary.UnsettledUnknownBalance(dataAsOfLabel = "Data per $savedAtText")
    }
    val explicitAsOf = fallbackDataAsOf?.trim()?.takeIf(String::isNotEmpty)
    if (explicitAsOf != null) {
        return ReceiptPaymentSummary.UnsettledUnknownBalance(dataAsOfLabel = normalizeDataPerLabel(explicitAsOf))
    }
    return ReceiptPaymentSummary.UnsettledUnknownBalance(dataAsOfLabel = UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL)
}

fun buildReceiptWhatsAppMessage(
    tx: CashTransactionDetail,
    profile: DocumentBusinessProfile,
    offlineDataLabel: String? = null,
    isLocalUnsynced: Boolean = false,
    cachedAtMillis: Long? = null,
): String {
    val storeName = profile.cleanStoreName
    val branch = profile.cleanBranchLabel
    val docStatus = resolveReceiptDocumentStatus(tx)
    val isVoidedOrRefunded = docStatus == ReceiptDocumentStatus.DIBATALKAN ||
        docStatus == ReceiptDocumentStatus.DIREFUND
    val taxSnapshot = resolveReceiptTaxSnapshot(tx)
    val total = tx.total.toLongExactSafe()
    val rounding = tx.roundingAmount.toLongExactSafe()
    val totals = tx.receiptTotals()
    val feeInTotal = totals.deliveryFeeInTotal.toLongExactSafe()
    val feeOutsideTotal = totals.deliveryFeeOutsideTotal.toLongExactSafe()
    return buildString {
        if (storeName.isNotEmpty()) {
            appendLine("*$storeName*")
        }
        if (branch != null) {
            appendLine(branch)
        }
        appendLine("Struk ${tx.receiptNumber()}")
        tx.oldReceiptNumber()?.let { appendLine("No. lama: $it") }
        val cashierPart = tx.cashierName?.trim()?.takeIf(String::isNotEmpty)?.let { " · Kasir $it" }.orEmpty()
        appendLine("${formatReceiptTimestamp(tx.createdAt)}$cashierPart")
        appendLine()

        tx.items.forEach { item ->
            val qtyStr = QTY_FMT.format(item.quantity)
            val unitStr = item.unitName?.trim()?.takeIf(String::isNotEmpty)?.let { " $it" }.orEmpty()
            val unitPrice = formatRupiahFull(item.priceAtTransaction.toLongExactSafe())
            val lineTotal = formatRupiahFull(item.subtotal.toLongExactSafe())
            appendLine(item.productName)
            appendLine("$qtyStr$unitStr × $unitPrice = $lineTotal")
        }

        appendLine()
        if (isVoidedOrRefunded) {
            // Koreksi 5: DIBATALKAN dan DIREFUND tampilkan total dan status saja.
            appendLine("*Total ${formatRupiahFull(total)}*")
            append("Status: *${docStatus.badgeLabel}*")
        } else {
            appendLine("Subtotal ${formatRupiahFull(totals.subtotal.toLongExactSafe())}")
            if (totals.itemDiscount > BigDecimal.ZERO) {
                appendLine("Diskon item −${formatRupiahFull(totals.itemDiscount.toLongExactSafe())}")
            }
            if (totals.noteDiscount > BigDecimal.ZERO) {
                appendLine("Diskon nota −${formatRupiahFull(totals.noteDiscount.toLongExactSafe())}")
            }
            if (taxSnapshot != null) {
                val taxHeading = "${taxSnapshot.label} ${taxSnapshot.rateText}%".trim()
                val suffix = if (taxSnapshot.isInclude) " (termasuk)" else ""
                appendLine("$taxHeading ${formatRupiahFull(taxSnapshot.taxAmount)}$suffix")
            }
            if (rounding != 0L) {
                val sign = if (rounding < 0L) "−" else "+"
                appendLine("Pembulatan tunai $sign${formatRupiahFull(kotlin.math.abs(rounding))}")
            }
            if (feeInTotal > 0L) appendLine("$DELIVERY_FEE_LABEL +${formatRupiahFull(feeInTotal)}")
            appendLine("*Total ${formatRupiahFull(total)}*")
            if (feeOutsideTotal > 0L) {
                appendLine("$DELIVERY_FEE_LABEL ${formatRupiahFull(feeOutsideTotal)} $DELIVERY_FEE_OUTSIDE_TOTAL_NOTE")
            }

            when (val summary = resolveReceiptPaymentSummary(
                tx = tx,
                fallbackDataAsOf = offlineDataLabel,
                isLocalUnsynced = isLocalUnsynced,
                cachedAtMillis = cachedAtMillis,
            )) {
                is ReceiptPaymentSummary.SettledCash -> {
                    appendLine("Tunai ${formatRupiahFull(summary.tendered)} · Kembalian ${formatRupiahFull(summary.change)}")
                }
                is ReceiptPaymentSummary.SettledNonCash -> {
                    appendLine("Dibayar ${summary.methodLabel.lowercase(ID_LOCALE)} ${formatRupiahFull(summary.paid)}")
                }
                is ReceiptPaymentSummary.UnsettledKnown -> {
                    appendLine("Dibayar ${formatRupiahFull(summary.paid)} · Sisa ${formatRupiahFull(summary.remaining)}")
                }
                is ReceiptPaymentSummary.UnsettledUnknownBalance -> {
                    appendLine(summary.dataAsOfLabel)
                }
                ReceiptPaymentSummary.VoidedOrRefunded -> Unit
            }

            if (storeName.isNotEmpty()) {
                appendLine()
                append("Terima kasih sudah berbelanja di $storeName.")
            }
        }
    }.trimEnd()
}

private fun normalizeDataPerLabel(raw: String): String {
    val clean = raw.trim()
    return when {
        clean.startsWith("Data offline per ", ignoreCase = true) ->
            "Data per " + clean.substringAfter("Data offline per ", missingDelimiterValue = "").trim()
        clean.startsWith("Data per", ignoreCase = true) -> clean
        else -> "Data per $clean"
    }
}

private fun formatTaxRate(rate: BigDecimal): String {
    val stripped = rate.stripTrailingZeros()
    val plain = if (stripped.scale() <= 0) stripped.toPlainString() else stripped.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    return plain.replace('.', ',')
}

private fun formatPrimaryMethodLabel(methods: List<String>): String {
    if (methods.isEmpty()) return "non-tunai"
    val labels = methods.map { m ->
        when (m.trim().uppercase()) {
            "CASH" -> "Tunai"
            "TRANSFER", "BANK_TRANSFER" -> "Transfer"
            "QRIS" -> "QRIS"
            "DEBIT", "CARD" -> "Kartu"
            "TEMPO", "CREDIT" -> "Tempo"
            else -> m.trim()
        }
    }.distinct()
    return labels.joinToString(" + ")
}

private fun BigDecimal.toLongExactSafe(): Long =
    this.setScale(0, RoundingMode.HALF_UP).toLong()

internal fun formatReceiptTimestamp(rawIso: String): String {
    val trimmed = rawIso.trim()
    if (trimmed.isEmpty()) return "-"
    val zone = ZoneId.systemDefault()
    val localDateTime = runCatching { Instant.parse(trimmed).atZone(zone).toLocalDateTime() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDateTime() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed) }.getOrNull()
    return localDateTime?.format(DATE_TIME_FMT) ?: trimmed.take(16)
}
