package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.isDueDateAllowed
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal

/**
 * Sebab pesanan ini belum bisa diselesaikan, ditulis di atas tombolnya; `null` bila sudah lengkap. Penjaga yang sama
 * diperiksa lagi saat tombol ditekan.
 */
internal fun CheckoutUiState.paymentProblem(): String? = when (selectedPaymentMethod) {
    PaymentMethod.TUNAI -> cashProblem()
    PaymentMethod.TRANSFER -> null
    PaymentMethod.QRIS -> qrisProblem()
    PaymentMethod.HUTANG -> creditProblem { if (finalTotal.signum() == 0) "Total Rp 0 tidak bisa dibayar tempo" else null }
    PaymentMethod.DP -> creditProblem(::downPaymentProblem)
    PaymentMethod.CAMPUR -> mixedProblem() ?: if (usesQris) qrisProblem() else null
} ?: "Isi alamat kirim".takeIf { isDeliveryEnabled && deliveryAddress.isBlank() }

/** Kembalian bila pembayarannya sudah cukup. */
internal val CheckoutUiState.changeAmount: BigDecimal
    get() = (amountTendered() - finalTotal).coerceAtLeast(BigDecimal.ZERO)

private fun CheckoutUiState.cashProblem(): String? {
    val short = finalTotal - amountTendered()
    return when {
        finalTotal.signum() == 0 && amountTendered().signum() > 0 -> "Totalnya Rp 0, jadi uang diterima juga Rp 0"
        short.signum() <= 0 -> null
        amountTendered().signum() == 0 -> "Isi uang yang diterima"
        else -> "Uang kurang ${short.toRupiahText()}"
    }
}

private fun CheckoutUiState.qrisProblem(): String? = "Gambar QRIS belum terunduh".takeIf { storeQris != StoreQrisStatus.READY }

private fun CheckoutUiState.mixedProblem(): String? {
    val other = if (mixedPayment.otherMethod == PaymentMethod.QRIS) "QRIS" else "Transfer"
    val short = finalTotal - amountTendered()
    return when {
        mixedPayment.cash.signum() == 0 || mixedPayment.other.signum() == 0 -> "Isi jumlah tunai dan ${if (other == "QRIS") other else "transfer"}"
        mixedPayment.other > finalTotal -> "$other melebihi total"
        // Server menolak baris tunai yang tidak diperlukan.
        mixedPayment.other.compareTo(finalTotal) == 0 -> "$other harus di bawah total"
        short.signum() > 0 -> "Kurang ${short.toRupiahText()}"
        else -> null
    }
}

private fun CheckoutUiState.downPaymentProblem(): String? = when {
    amountTendered().signum() == 0 -> "Isi jumlah DP"
    amountTendered() >= finalTotal -> "DP harus di bawah total"
    else -> null
}

private fun CheckoutUiState.creditProblem(amountProblem: () -> String?): String? {
    val due = dueDate
    val today = businessToday
    return when {
        selectedCustomer == null -> "Pilih pelanggan dulu"
        else -> amountProblem() ?: when {
            due != null && today != null && !isDueDateAllowed(due, issuedOn = today) -> "Jatuh tempo harus setelah hari ini"
            creditStatus == CreditStatus.REFUSED -> "Melewati sisa batas kredit"
            else -> null
        }
    }
}
