package id.dagara.app.data.repository.v1

import java.math.BigDecimal
import java.time.LocalDate

data class SyncReviewPriceDiffLine(
    val label: String,
    val clientValue: String,
    val serverValue: String,
)

data class SyncReviewPayloadSummaryLine(
    val label: String,
    val value: String,
)

/** Waktu yang akan dipakai server bila data ini diterima. */
data class SyncReviewRecordedTime(
    val date: LocalDate,
    val text: String,
    /** Waktu dari HP kasir bila tidak dipakai, supaya pemilik tahu kenapa tanggalnya berbeda. */
    val replacedPhoneTime: String? = null,
    val isServerReceiveTime: Boolean = false,
)

data class SyncReviewPayment(val method: String, val amount: Long, val reference: String?)

data class SyncReviewSaleItem(
    val productId: String,
    val name: String?,
    /** `false`: barang ini tidak ada di server, jadi notanya tidak bisa diterima. */
    val foundOnServer: Boolean,
    val unitId: String?,
    val unitSymbol: String,
    val quantity: BigDecimal?,
    val discountAmount: Long,
    val subtotal: Long,
    val note: String?,
)

data class SyncReviewSale(
    val receiptNumber: String?,
    val paymentType: String?,
    val customerName: String?,
    val total: Long,
    val paidAmount: Long,
    val changeAmount: Long,
    val remainingAmount: Long,
    val notes: String?,
    val payments: List<SyncReviewPayment>,
    val items: List<SyncReviewSaleItem>,
) {
    /** Hanya uang tunai yang tinggal di laci; transfer, QRIS, dan tempo tidak menyentuh kas shift. */
    val cashIntoDrawer: Long
        get() = (payments.filter { it.method.equals("CASH", ignoreCase = true) }.sumOf { it.amount } - changeAmount)
            .coerceAtLeast(0L)
}

data class SyncReviewParsedSummary(
    val reasonLabel: String,
    val explanation: String?,
    val payloadSummary: List<SyncReviewPayloadSummaryLine>,
    val priceDiffs: List<SyncReviewPriceDiffLine>,
    val canAcceptClientValues: Boolean,
    val canAcceptAdjustedTime: Boolean,
    /** Nilai rupiah utama data ini, untuk konfirmasi keputusan pemilik. */
    val amountText: String? = null,
    val reason: SyncReviewReason = SyncReviewReason(reasonLabel),
    val problems: List<String> = emptyList(),
    /** `null` bila waktu terima pun tidak terbaca. */
    val recordedTime: SyncReviewRecordedTime? = null,
    val sale: SyncReviewSale? = null,
    /** Perubahan kas shift bila diterima; `null` bila jenis ini tidak mengubah kas atau nilainya tidak terbaca. */
    val cashChange: Long? = null,
)
