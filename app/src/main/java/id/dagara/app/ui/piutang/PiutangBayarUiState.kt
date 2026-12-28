package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.time.LocalDate

/** Shift yang menampung cicilan tunai. */
enum class ReceivingShift {
    /** Pemilik: tunainya dicatat server di luar laci, jadi tidak butuh shift. */
    NOT_USED,
    CHECKING,
    OPEN,
    CLOSED,

    /** Terbuka di HP ini, tetapi server belum mengenalnya. */
    NOT_SENT,
    UNKNOWN,
}

internal fun CashierShift.toReceivingShift(): ReceivingShift = when (this) {
    is CashierShift.Open -> if (serverId == null) ReceivingShift.NOT_SENT else ReceivingShift.OPEN
    CashierShift.None -> ReceivingShift.CLOSED
    CashierShift.Unknown -> ReceivingShift.UNKNOWN
}

/** Sisa piutang pelanggan berubah di server selama isian terbuka. */
@Immutable
data class RemainingChange(val before: Long, val after: Long)

@Immutable
data class PiutangBayarUiState(
    val customerId: String = "",
    val customerName: String = "",
    val totalCustomerRemaining: Long = 0L,
    val invoices: List<Receivable> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val amountDigits: String = "",
    val isFullAmountPinned: Boolean = true,
    val method: PiutangPaymentMethod = PiutangPaymentMethod.TUNAI,
    val reference: String = "",
    val notes: String = "",
    val isOnline: Boolean = true,
    val loading: Boolean = true,
    val loadError: String? = null,
    val isSubmitting: Boolean = false,
    /** Pembayaran yang tampil sudah dikirim dan hasilnya belum pasti, jadi isinya terkunci. */
    val isUncertain: Boolean = false,
    /** Server menolak kiriman ini karena shiftnya sudah lama ditutup: pasti belum tersimpan, dan kasir memilih kelanjutannya. */
    val needsShiftChoice: Boolean = false,
    val isConfirmingNotToRecord: Boolean = false,
    val submitError: String? = null,
    /** Pembayaran sebelumnya tidak bisa dipastikan dari sini, jadi riwayatnya harus dilihat sebelum mencatat lagi. */
    val historyNotice: String? = null,
    val lastReceipt: ReceivablePaymentReceipt? = null,
    /** Pembayaran kasir yang sudah tersimpan; bertahan saat Android mematikan aplikasi, supaya tidak dicatat lagi. */
    val recordedPaymentId: String? = null,
    val today: LocalDate = LocalDate.now(),
    val shift: ReceivingShift = ReceivingShift.NOT_USED,
    val isCheckingShift: Boolean = false,
    val remainingChange: RemainingChange? = null,
) {
    val enteredAmount: Long
        get() = amountDigits.toLongOrNull() ?: 0L

    val preview: FifoAllocationPreview
        get() = computeFifoAllocationPreview(invoices, selectedIds, enteredAmount, today)

    val validationError: String?
        get() = when {
            isUncertain -> null
            selectedIds.isEmpty() -> "Pilih minimal satu nota."
            enteredAmount <= 0L -> "Isi jumlah yang dibayar."
            enteredAmount > preview.totalSelectedRemaining ->
                "Jumlah lebih besar dari total nota terpilih, ${formatRupiahFull(preview.totalSelectedRemaining)}."
            else -> null
        }

    /** Tunai kasir harus masuk ke shift yang dikenal server; transfer dan QRIS tidak lewat laci. */
    internal val isWaitingForShift: Boolean
        get() = (!isUncertain || needsShiftChoice) && method == PiutangPaymentMethod.TUNAI &&
            shift in setOf(ReceivingShift.CLOSED, ReceivingShift.NOT_SENT, ReceivingShift.UNKNOWN)

    val canSubmit: Boolean
        get() = !isSubmitting && isOnline && !isRecorded && !needsShiftChoice && (isUncertain || (!loading && validationError == null && !isWaitingForShift))

    internal val canRecordInOpenShift: Boolean
        get() = needsShiftChoice && !isSubmitting && isOnline && !isWaitingForShift

    internal val isLocked: Boolean
        get() = isUncertain || isSubmitting || isRecorded

    internal val isRecorded: Boolean get() = lastReceipt != null || recordedPaymentId != null

    internal val isForCashier: Boolean get() = shift != ReceivingShift.NOT_USED
}

/** Nota yang dilunasi dan sisa nota yang baru terbayar sebagian; kosong selama isiannya belum sah. */
internal fun PiutangBayarUiState.outcomeText(): String? {
    if (isUncertain || validationError != null) return null
    val preview = preview
    val counts = preview.statusById.values.groupingBy { it }.eachCount()
    val partial = invoices.firstOrNull { preview.statusById[it.id] == FifoNotePreviewStatus.SEBAGIAN }
    return listOfNotNull(
        counts[FifoNotePreviewStatus.LUNAS]?.let { "Melunasi $it nota." },
        partial?.let { "${receivableDisplayNumber(it)} masih sisa ${formatRupiahFull(it.remainingAmount.toLong() - (preview.allocatedById[it.id] ?: 0L))}." },
        counts[FifoNotePreviewStatus.BELUM_TERBAYAR]?.let { "$it nota lain belum terbayar." },
    ).joinToString(" ").takeIf(String::isNotEmpty)
}

/** Ke mana uangnya dicatat, dibaca kasir sebelum menyimpan. */
internal fun PiutangBayarUiState.destinationText(): String? = when {
    !isForCashier || isUncertain || validationError != null -> null
    method != PiutangPaymentMethod.TUNAI -> "Tidak masuk laci."
    shift == ReceivingShift.OPEN -> "${formatRupiahFull(enteredAmount)} masuk ke laci shiftmu."
    else -> null
}
