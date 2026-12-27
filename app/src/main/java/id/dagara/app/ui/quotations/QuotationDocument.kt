package id.dagara.app.ui.quotations

import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.ui.checkout.toQuantityText
import java.math.BigDecimal

/**
 * Isi dokumen penawaran. PDF, pesan WhatsApp, dan Detail penawaran kasir dibuat dari sini, jadi barang dan angkanya selalu
 * sama di ketiganya.
 */
internal data class QuotationDocument(
    val storeName: String,
    val number: String,
    val header: List<QuotationDocumentField>,
    val lines: List<QuotationDocumentLine>,
    val amounts: List<QuotationDocumentField>,
    val total: String,
    val notes: String?,
    val validUntil: String,
)

internal data class QuotationDocumentField(val label: String, val value: String)

internal data class QuotationDocumentLine(
    val number: Int,
    val name: String,
    /** Jumlah beserta satuannya, "2,5 palet". */
    val quantity: String,
    val unitPrice: String,
    val discount: String?,
    val note: String?,
    /** Setelah potongan barang ini. */
    val amount: String,
)

internal const val QUOTATION_DOCUMENT_TITLE = "PENAWARAN HARGA (RAB)"
internal const val QUOTATION_DOCUMENT_DISCLAIMER = "Dokumen ini penawaran harga, bukan nota lunas atau bukti pembayaran."

internal fun QuotationDetail.toDocument(storeName: String): QuotationDocument = QuotationDocument(
    storeName = storeName.trim(),
    number = quotationNumber,
    header = listOf(
        QuotationDocumentField("No. penawaran", quotationNumber),
        QuotationDocumentField("Tanggal", formatQuotationDate(createdAt)),
        QuotationDocumentField("Berlaku sampai", formatQuotationDate(validUntil)),
        QuotationDocumentField("Pelanggan", customerName?.trim()?.ifEmpty { null } ?: "Pelanggan umum"),
        QuotationDocumentField("Dibuat oleh", cashierName?.trim()?.ifEmpty { null } ?: "-"),
        QuotationDocumentField("Status", statusForCustomer()),
    ),
    lines = items.mapIndexed { index, item -> item.toDocumentLine(index + 1) },
    amounts = documentAmounts(),
    total = formatQuotationMoney(total),
    notes = notes?.trim()?.ifEmpty { null },
    validUntil = formatQuotationDate(validUntil),
)

private fun QuotationItemDetail.toDocumentLine(number: Int) = QuotationDocumentLine(
    number = number,
    name = productName.trim(),
    quantity = "${quantity.toQuantityText()} ${unitName.orEmpty()}".trim(),
    unitPrice = formatQuotationMoney(unitPrice),
    discount = discountAmount.takeIf { it.signum() > 0 }?.let(::asDeduction),
    note = note?.trim()?.ifEmpty { null },
    amount = formatQuotationMoney(subtotal),
)

/** Rincian di atas total. Subtotal dikurangi diskon barang sama dengan jumlah semua baris. */
internal fun QuotationDetail.documentAmounts(): List<QuotationDocumentField> = buildList {
    add(QuotationDocumentField("Subtotal", formatQuotationMoney(grossSubtotal)))
    if (itemDiscountTotal.signum() > 0) add(QuotationDocumentField("Diskon barang", asDeduction(itemDiscountTotal)))
    if (transactionDiscountAmount.signum() > 0) add(QuotationDocumentField("Diskon nota", asDeduction(transactionDiscountAmount)))
    if (taxEnabled && (taxAmount.signum() > 0 || taxableBase.signum() > 0)) {
        val rate = "${taxLabel?.trim()?.ifEmpty { null } ?: "PPN"} ${taxRate.toQuantityText()}%"
        val isIncluded = taxMode.equals("INCLUDE", ignoreCase = true)
        add(QuotationDocumentField("DPP", formatQuotationMoney(taxableBase)))
        add(QuotationDocumentField(if (isIncluded) "$rate (sudah termasuk)" else rate, formatQuotationMoney(taxAmount)))
    }
}

/** Draf dan Terkirim adalah catatan toko; bagi pelanggan keduanya berarti harganya masih berlaku. */
private fun QuotationDetail.statusForCustomer(): String = when {
    status == QuotationStatus.CONVERTED -> "Sudah jadi penjualan"
    status == QuotationStatus.CANCELLED -> "Dibatalkan"
    isExpired -> "Kedaluwarsa"
    else -> "Masih berlaku"
}

private fun asDeduction(amount: BigDecimal): String = "-${formatQuotationMoney(amount)}"

internal fun QuotationDocument.toWhatsAppText(): String = buildString {
    if (storeName.isNotEmpty()) appendLine("*$storeName*")
    appendLine("*$QUOTATION_DOCUMENT_TITLE*")
    header.forEach { appendLine("${it.label}: ${it.value}") }
    appendLine()
    appendLine("*Barang (${lines.size})*")
    lines.forEach { line ->
        appendLine("${line.number}. ${line.name}")
        appendLine("   ${line.quantity} × ${line.unitPrice}")
        line.discount?.let { appendLine("   Potongan: $it") }
        line.note?.let { appendLine("   Catatan: $it") }
        appendLine("   Jumlah: ${line.amount}")
    }
    appendLine()
    amounts.forEach { appendLine("${it.label}: ${it.value}") }
    appendLine("*Total: $total*")
    notes?.let {
        appendLine()
        appendLine("Catatan: $it")
    }
    appendLine()
    append("_${QUOTATION_DOCUMENT_DISCLAIMER}_")
}
