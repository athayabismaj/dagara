package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutSubmitCommand
import java.time.LocalDate
import java.time.OffsetDateTime

/** Berlaku untuk pelanggan yang terminnya tidak diatur. */
private const val DEFAULT_TERM_DAYS = 14

internal val CheckoutUiState.termDays: Int
    get() = selectedCustomer?.paymentTermDays?.takeIf { it > 0 } ?: DEFAULT_TERM_DAYS

/** Sebagian atau seluruh tagihan menjadi piutang, jadi perlu pelanggan dan jatuh tempo. */
internal val CheckoutUiState.isOnCredit: Boolean
    get() = if (isSplitPaymentEnabled) isSplitDpMode else selectedPaymentMethod.requiresRegisteredCustomer()

/**
 * Jatuh tempo yang dilihat kasir; tanggal inilah yang tersimpan, juga bila layar dibiarkan terbuka melewati tengah malam.
 * Tanggalnya menurut zona waktu usaha, bukan zona HP.
 */
internal val CheckoutUiState.dueDate: LocalDate?
    get() = if (isOnCredit) chosenDueDate ?: businessToday?.plusDays(termDays.toLong()) else null

/** Catatan dari versi lama tidak menyimpan tanggalnya; dihitung dari hari notanya, yang tertulis dengan zona usaha. */
internal fun CheckoutSubmitCommand.issuedDueDate(): LocalDate? {
    val days = dueDays ?: return null
    val issuedOn = runCatching { OffsetDateTime.parse(receiptIssuedAt.orEmpty()).toLocalDate() }.getOrNull() ?: return null
    return issuedOn.plusDays(days.toLong())
}
