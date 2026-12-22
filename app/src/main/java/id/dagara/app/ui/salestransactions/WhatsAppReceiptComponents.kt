package id.dagara.app.ui.salestransactions

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.ui.common.toDisplayDateTime
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal
import java.net.URLEncoder

val WhatsAppGreen = Color(0xFF25D366)
val WhatsAppDarkGreen = Color(0xFF128C7E)

/**
 * Utilitas helper untuk membuat teks struk WhatsApp yang rapi dan memicu Intent pengiriman.
 */
object WhatsAppReceiptHelper {

    fun formatPhoneNumber(input: String): String {
        val digits = input.filter(Char::isDigit)
        return when {
            digits.startsWith("0") -> "62" + digits.substring(1)
            digits.startsWith("62") -> digits
            digits.isNotBlank() -> "62$digits"
            else -> ""
        }
    }

    fun buildWhatsAppReceiptText(
        transaction: CashTransactionDetail,
        storeName: String = "",
        bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
    ): String {
        val isVoided = transaction.status.equals("voided", true)
        val remaining = transaction.remainingAmount()
        val isSettled = !isVoided && remaining <= BigDecimal.ZERO
        val statusText = when {
            isVoided -> "BATAL / VOID"
            isSettled -> "LUNAS"
            transaction.paymentMethods.any { it.lowercase() in setOf("dp", "partial") } -> "DP / UANG MUKA"
            transaction.paymentMethods.any { it.lowercase() in setOf("hutang", "credit") } -> "HUTANG"
            else -> transaction.status.uppercase()
        }

        val sb = StringBuilder()
        if (storeName.isNotBlank()) {
            sb.appendLine("*${storeName.trim()}*")
        }
        sb.appendLine("Nota Transaksi Pembelian Digital")
        sb.appendLine("================================")
        sb.appendLine("No. Struk : ${transaction.receiptNumber()}")
        sb.appendLine("Waktu     : ${transaction.createdAt.toDisplayDateTime()}")
        sb.appendLine("Kasir     : ${transaction.cashierName ?: "-"}")
        sb.appendLine("Pelanggan : ${transaction.customerName ?: "Pelanggan Umum"}")
        sb.appendLine("Status    : $statusText")
        sb.appendLine("--------------------------------")
        sb.appendLine("*RINCIAN BELANJA:*")
        transaction.items.forEach { item ->
            val qtyUnitText = formatTransactionQtyWithOptionalUnit(item.quantity, item.unitName)
            sb.appendLine("• ${item.productName.ifBlank { "Barang" }}")
            sb.appendLine("  $qtyUnitText x ${item.priceAtTransaction.toRupiahText()} = ${item.subtotal.toRupiahText()}")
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
        val deliveryInfo = DeliveryOrderFormatter.parseDeliveryInfo(transaction.notes)
        val deliveryFee = deliveryInfo.deliveryFeeText
            ?.replace("Rp", "", ignoreCase = true)
            ?.replace(".", "")
            ?.replace(",", ".")
            ?.trim()
            ?.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val excludedTax = if (transaction.taxEnabled && transaction.taxMode.equals("EXCLUDE", ignoreCase = true)) {
            transaction.taxAmount
        } else {
            BigDecimal.ZERO
        }
        val diskonNota = if (transaction.transactionDiscountAmount > BigDecimal.ZERO) {
            transaction.transactionDiscountAmount
        } else {
            val baseForNoteDiscount = totalItemSubtotal.add(deliveryFee).add(excludedTax).add(transaction.roundingAmount)
            baseForNoteDiscount.subtract(transaction.total).coerceAtLeast(BigDecimal.ZERO)
        }
        val hasTaxInfo = transaction.taxEnabled &&
            (transaction.taxAmount > BigDecimal.ZERO || transaction.taxableBase > BigDecimal.ZERO)
        val hasRounding = transaction.roundingAmount.compareTo(BigDecimal.ZERO) != 0

        if (itemDiscount > BigDecimal.ZERO || diskonNota > BigDecimal.ZERO || deliveryFee > BigDecimal.ZERO || hasTaxInfo || hasRounding) {
            sb.appendLine("Subtotal      : ${grossSubtotal.toRupiahText()}")
            if (itemDiscount > BigDecimal.ZERO) {
                sb.appendLine("Diskon Item   : -${itemDiscount.toRupiahText()}")
            }
            if (diskonNota > BigDecimal.ZERO) {
                sb.appendLine("Diskon Nota   : -${diskonNota.toRupiahText()}")
            }
            if (deliveryFee > BigDecimal.ZERO) {
                sb.appendLine("Ongkos Kirim  : +${deliveryFee.toRupiahText()}")
            }
            if (hasTaxInfo) {
                val taxName = transaction.taxLabel?.takeIf { it.isNotBlank() } ?: "PPN"
                val rateLabel = "$taxName ${transaction.taxRate.stripTrailingZeros().toPlainString()}%"
                if (transaction.taxableBase > BigDecimal.ZERO) {
                    sb.appendLine("DPP           : ${transaction.taxableBase.toRupiahText()}")
                }
                if (transaction.taxMode.equals("INCLUDE", ignoreCase = true)) {
                    sb.appendLine("$rateLabel (Incl.): ${transaction.taxAmount.toRupiahText()}")
                } else {
                    sb.appendLine("$rateLabel       : +${transaction.taxAmount.toRupiahText()}")
                }
            }
            if (hasRounding) {
                val sign = if (transaction.roundingAmount > BigDecimal.ZERO) "+" else "-"
                sb.appendLine("Pembulatan    : $sign${transaction.roundingAmount.abs().toRupiahText()}")
            }
        }
        sb.appendLine("*TOTAL BELANJA : ${transaction.total.toRupiahText()}*")

        val checkoutPayments = transaction.payments.filter {
            it.amount > BigDecimal.ZERO &&
                !it.paymentSource.equals("VOID_REVERSAL", ignoreCase = true) &&
                !it.paymentSource.equals("REFUND_REVERSAL", ignoreCase = true)
        }
        fun formatWaMethod(m: String): String = when (m.lowercase()) {
            "tunai", "cash" -> "Tunai"
            "qris" -> "QRIS"
            "transfer", "bank_transfer" -> "Transfer"
            "hutang", "credit" -> "Hutang"
            "dp", "down_payment" -> "DP"
            else -> m.replaceFirstChar { it.uppercase() }
        }
        val methods = if (checkoutPayments.isNotEmpty()) {
            checkoutPayments.map { formatWaMethod(it.method) }.distinct().joinToString(" + ")
        } else {
            transaction.paymentMethods.joinToString(" + ") { formatWaMethod(it) }.ifBlank { "Tunai" }
        }

        sb.appendLine("Metode Bayar  : $methods")
        if (checkoutPayments.size > 1 || checkoutPayments.any { !it.reference.isNullOrBlank() }) {
            checkoutPayments.forEach { p ->
                val refSuffix = p.reference?.trim()?.takeIf { it.isNotBlank() }?.let { " (Ref: $it)" } ?: ""
                sb.appendLine("  • ${formatWaMethod(p.method)}: ${p.amount.toRupiahText()}$refSuffix")
            }
        }
        val isCash = checkoutPayments.any { it.method.lowercase() in setOf("tunai", "cash") } ||
            transaction.paymentMethods.any { it.lowercase() in setOf("tunai", "cash") } ||
            (checkoutPayments.isEmpty() && transaction.paymentMethods.isEmpty())
        val tenderedAmount = if (transaction.amountTendered > BigDecimal.ZERO) transaction.amountTendered else transaction.paidAmount
        if (isCash || transaction.amountTendered > BigDecimal.ZERO) {
            sb.appendLine("Uang Diterima : ${tenderedAmount.toRupiahText()}")
            if (transaction.changeAmount > BigDecimal.ZERO || isCash) {
                sb.appendLine("Kembalian     : ${transaction.changeAmount.toRupiahText()}")
            }
        } else {
            sb.appendLine("Jumlah Dibayar: ${transaction.paidAmount.toRupiahText()}")
        }
        if (remaining > BigDecimal.ZERO) {
            sb.appendLine("Sisa Tagihan  : ${remaining.toRupiahText()}")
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
            sb.appendLine("Terima kasih telah berbelanja di *${storeName.trim()}*!")
        } else {
            sb.appendLine("Terima kasih telah berbelanja!")
        }
        sb.appendLine("Simpan pesan ini sebagai bukti transaksi sah.")
        return sb.toString()
    }

    fun sendViaWhatsApp(
        context: Context,
        transaction: CashTransactionDetail,
        targetPhoneNumber: String? = null,
        storeName: String = "",
        bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
    ) {
        val text = buildWhatsAppReceiptText(transaction, storeName, bankAccounts)
        val formattedPhone = targetPhoneNumber?.let { formatPhoneNumber(it) }.orEmpty()

        try {
            val url = if (formattedPhone.isNotBlank()) {
                "https://api.whatsapp.com/send?phone=$formattedPhone&text=${URLEncoder.encode(text, "UTF-8")}"
            } else {
                "https://api.whatsapp.com/send?text=${URLEncoder.encode(text, "UTF-8")}"
            }

            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.whatsapp")
            }

            // Jika WhatsApp terpasang, buka langsung
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                // Fallback jika com.whatsapp tidak langsung match (misal WhatsApp Business / browser)
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(fallbackIntent)
            }
        } catch (_: Exception) {
            // Fallback kedua: Android share chooser
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, text)
                type = "text/plain"
            }
            val chooser = Intent.createChooser(sendIntent, "Kirim Struk via")
            context.startActivity(chooser)
        }
    }
}
