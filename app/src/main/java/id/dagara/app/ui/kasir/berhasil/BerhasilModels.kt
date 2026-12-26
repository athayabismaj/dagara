package id.dagara.app.ui.kasir.berhasil

import androidx.compose.runtime.Immutable
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.ui.checkout.CompletedPayment
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.common.toRupiahText
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Angka terbesar di "Pembayaran berhasil": yang harus dilakukan atau diingat kasir sekarang. */
@Immutable
internal data class BerhasilHero(val label: String, val amount: Long, val caption: String, val badge: String)

internal fun CompletedSale.hero(): BerhasilHero {
    val hasCash = payments.any { it.method == CheckoutV1PaymentMapper.CASH }
    return when {
        paymentType == CheckoutV1PaymentMapper.CREDIT -> BerhasilHero("Sisa piutang", remaining, "Total ${total.rupiah()}", "Tempo")
        paymentType == CheckoutV1PaymentMapper.DOWN_PAYMENT ->
            BerhasilHero("Sisa piutang", remaining, "DP ${received.rupiah()} dari total ${total.rupiah()}", "DP")
        hasCash -> BerhasilHero("Kembalian", change, "Diterima ${received.rupiah()} dari total ${total.rupiah()}", "Lunas")
        payments.firstOrNull()?.method == CheckoutV1PaymentMapper.QRIS -> BerhasilHero("Total dibayar", total, "Masuk lewat QRIS toko", "Lunas")
        payments.firstOrNull()?.method == CheckoutV1PaymentMapper.TRANSFER -> BerhasilHero("Total dibayar", total, "Transfer ke rekening toko", "Lunas")
        else -> BerhasilHero("Total dibayar", total, "Total ${total.rupiah()}", "Lunas")
    }
}

/** Tunai ditulis bersih, setelah kembaliannya diberikan, jadi jumlahnya sama dengan total. */
internal fun CompletedSale.methodText(): String = when {
    paymentType == CheckoutV1PaymentMapper.CREDIT -> "Tempo"
    paymentType == CheckoutV1PaymentMapper.DOWN_PAYMENT -> "DP ${payments.joinToString(" + ") { it.inline }}".trim()
    payments.size > 1 -> payments.withIndex().joinToString(" + ") { (index, payment) ->
        val net = if (payment.method == CheckoutV1PaymentMapper.CASH) payment.amount - change else payment.amount
        "${if (index == 0) payment.name else payment.inline} ${net.rupiah()}"
    }
    else -> payments.firstOrNull()?.name ?: "Tunai"
}

internal fun CompletedSale.dueText(): String? =
    dueDate?.let { raw -> runCatching { LocalDate.parse(raw).format(DueFormat) }.getOrNull() }

internal fun Long.rupiah(): String = toBigDecimal().toRupiahText()

private val CompletedPayment.name: String
    get() = when (method) {
        CheckoutV1PaymentMapper.TRANSFER -> "Transfer"
        CheckoutV1PaymentMapper.QRIS -> "QRIS"
        else -> "Tunai"
    }

/** Di tengah kalimat; QRIS tetap huruf besar. */
private val CompletedPayment.inline: String get() = if (method == CheckoutV1PaymentMapper.QRIS) name else name.lowercase(Indonesia)

private val Indonesia: Locale = Locale.forLanguageTag("id-ID")
private val DueFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Indonesia)
