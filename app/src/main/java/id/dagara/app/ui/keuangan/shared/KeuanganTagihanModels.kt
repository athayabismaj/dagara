package id.dagara.app.ui.keuangan.shared

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.repository.v1.AgingReport
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class TagihanDueTone { RED, AMBER, MUTED, OK }

@Immutable
data class TagihanDueBadge(
    val text: String,
    val showDot: Boolean,
    val tone: TagihanDueTone,
)

enum class TagihanDetailSegment(val label: String) {
    NOTA("Nota"),
    PEMBAYARAN("Pembayaran"),
}

enum class TagihanPaymentMethod(val label: String, val apiValue: String) {
    TUNAI("Tunai", "tunai"),
    TRANSFER("Transfer", "transfer"),
    QRIS("QRIS", "qris"),
}

enum class TagihanStatusFilter(val label: String) {
    SEMUA("Semua"),
    BELUM_LUNAS("Belum lunas"),
    SEBAGIAN("Sebagian"),
    LUNAS("Lunas"),
}

enum class TagihanDueFilter(val label: String) {
    SEMUA("Semua"),
    LEWAT_TEMPO("Lewat tempo"),
    TEMPO_HARI_INI("Tempo hari ini"),
    AKAN_DATANG("Akan datang"),
}

enum class TagihanSort(val label: String) {
    TEMPO_TERDEKAT("Tempo terdekat"),
    SISA_TERBESAR("Sisa terbesar"),
    NAMA_AZ("Nama A–Z"),
}

enum class TagihanPaymentMethodFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    TUNAI("Tunai", "tunai"),
    TRANSFER("Transfer", "transfer"),
    QRIS("QRIS", "qris"),
}

enum class TagihanPaymentStatusFilter(val label: String) {
    SEMUA("Semua"),
    LUNAS("Lunas"),
    SEBAGIAN("Sebagian"),
    DIBATALKAN("Dibatalkan"),
}

enum class TagihanPaymentSort(val label: String) {
    TERBARU("Terbaru"),
    NOMINAL_TERBESAR("Nominal terbesar"),
}

@Immutable
data class TagihanPersonOption(
    val userId: String,
    val name: String,
    val isActive: Boolean,
)

enum class FifoNotePreviewStatus { LUNAS, SEBAGIAN, BELUM_TERBAYAR, TIDAK_DIBAYAR }

@Immutable
data class FifoNoteInput(
    val id: String,
    val debtDate: String,
    val dueDate: String,
    val remainingAmount: Long,
    val displayNumber: String,
    val createdAt: String = "",
)

@Immutable
data class FifoAllocationPreview(
    val allocatedById: Map<String, Long>,
    val statusById: Map<String, FifoNotePreviewStatus>,
    val totalSelectedRemaining: Long,
    val overdueSelectedRemaining: Long,
    val remainingAfterPayment: Long,
)

@Immutable
data class TagihanPartyRowModel(
    val id: String,
    val name: String,
    val unpaidCount: Long,
    val totalRemaining: BigDecimal,
    val badge: TagihanDueBadge,
)

@Immutable
data class TagihanPaymentRowModel(
    val id: String,
    val partyName: String,
    val paidAt: String,
    val methodLabel: String,
    val allocationCount: Int,
    val amount: Long,
    val isReversed: Boolean,
    val isPaidFull: Boolean,
    /** Peringatan pembayaran batal, misalnya uangnya tidak kembali dari laci. */
    val reversalWarning: String? = null,
)

@Immutable
data class TagihanInvoiceRowModel(
    val id: String,
    val debtDate: String,
    val dueDate: String,
    val remainingAmount: Long,
    val paidAmount: Long,
    val displayNumber: String,
    val badge: TagihanDueBadge,
    val createdAt: String = "",
)

@Immutable
data class TagihanPaymentAllocationRow(
    val label: String,
    val amount: Long,
)

@Immutable
data class TagihanPaymentDetailModel(
    val id: String,
    val paymentNumber: String,
    val partyName: String,
    val subtitlePrefix: String,
    val actorVerb: String,
    val actorName: String,
    val debtLabel: String,
    val paidAt: String,
    val methodLabel: String,
    val amount: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val documentLabel: String,
    val reference: String? = null,
    val notes: String? = null,
    val isReversed: Boolean = false,
    val reversedAt: String? = null,
    val reversedByName: String? = null,
    val reversalReason: String? = null,
    val isReversalEntry: Boolean = false,
    val allocations: List<TagihanPaymentAllocationRow> = emptyList(),
    val cancelSentencePreposition: String = "dari",
    val returnedFrom: String? = null,
)

@Immutable
data class TagihanNoteDetailModel(
    val debtDate: String,
    val dueDate: String,
    val partyName: String,
    val debtLabel: String,
    val remainingAmount: Long,
    val paidAmount: Long,
    val totalAmount: Long,
    val documentNumber: String,
    val badge: TagihanDueBadge,
    val createdAt: String = "",
)

/** Konversi respons aging report ke 4 kelompok UI (gabungkan days61To90 + over90). */
internal fun AgingReport.toAgingCardBuckets(): AgingCardBuckets = AgingCardBuckets(
    current = totals.current.coerceAtLeast(0L),
    days1To30 = totals.days1To30.coerceAtLeast(0L),
    days31To60 = totals.days31To60.coerceAtLeast(0L),
    over60 = (totals.days61To90 + totals.over90).coerceAtLeast(0L),
)

internal fun daysOverdue(dueDateRaw: String?, today: LocalDate): Long {
    val due = parseLocalDate(dueDateRaw) ?: return 0L
    return ChronoUnit.DAYS.between(due, today)
}

internal fun partyDueBadge(
    totalRemaining: BigDecimal,
    nearestDueDate: String?,
    today: LocalDate,
): TagihanDueBadge {
    if (totalRemaining <= BigDecimal.ZERO) {
        return TagihanDueBadge("Lunas", showDot = false, tone = TagihanDueTone.OK)
    }
    val overdueDays = daysOverdue(nearestDueDate, today)
    return when {
        overdueDays > 0L -> TagihanDueBadge("Lewat $overdueDays hari", showDot = false, tone = TagihanDueTone.RED)
        nearestDueDate != null && overdueDays == 0L ->
            TagihanDueBadge("Tempo hari ini", showDot = false, tone = TagihanDueTone.AMBER)
        nearestDueDate != null -> {
            val due = parseLocalDate(nearestDueDate)
            val label = due?.let { "Tempo ${formatDateShort(it)}" } ?: "Dalam tempo"
            TagihanDueBadge(label, showDot = false, tone = TagihanDueTone.MUTED)
        }
        else -> TagihanDueBadge("Dalam tempo", showDot = false, tone = TagihanDueTone.MUTED)
    }
}

internal fun invoiceDueBadge(
    remainingAmount: BigDecimal,
    dueDate: String?,
    today: LocalDate,
    showDot: Boolean = true,
): TagihanDueBadge {
    if (remainingAmount <= BigDecimal.ZERO) {
        return TagihanDueBadge("Lunas", showDot = false, tone = TagihanDueTone.OK)
    }
    val overdueDays = daysOverdue(dueDate, today)
    return when {
        overdueDays > 0L -> TagihanDueBadge("Lewat $overdueDays hari", showDot = showDot, tone = TagihanDueTone.RED)
        parseLocalDate(dueDate) != null && overdueDays == 0L ->
            TagihanDueBadge("Tempo hari ini", showDot = showDot, tone = TagihanDueTone.AMBER)
        else -> TagihanDueBadge("Dalam tempo", showDot = false, tone = TagihanDueTone.MUTED)
    }
}

internal fun paymentMethodDisplay(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "tunai", "cash" -> "Tunai"
    "transfer" -> "Transfer"
    "qris" -> "QRIS"
    else -> raw.trim().replaceFirstChar { it.uppercaseChar() }.ifBlank { "-" }
}

internal fun formatAmountInputWithDots(digitsOnly: String): String {
    val clean = digitsOnly.filter { it.isDigit() }.trimStart('0')
    if (clean.isEmpty()) return ""
    val value = clean.toLongOrNull() ?: return clean
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
        groupingSeparator = '.'
    }
    return DecimalFormat("#,##0", symbols).format(value)
}

/**
 * Menghitung pratinjau alokasi FIFO di klien (hanya untuk tampilan).
 * Hasil akhir tetap berasal dari respons server.
 */
internal fun computeFifoAllocationPreview(
    unpaidSorted: List<FifoNoteInput>,
    selectedIds: Set<String>,
    enteredAmount: Long,
    today: LocalDate,
): FifoAllocationPreview {
    val selected = unpaidSorted.filter { it.id in selectedIds }
    val totalSelected = selected.sumOf { it.remainingAmount.coerceAtLeast(0L) }
    val overdueSelected = selected
        .filter { daysOverdue(it.dueDate, today) > 0L }
        .sumOf { it.remainingAmount.coerceAtLeast(0L) }

    var remainingBudget = enteredAmount.coerceAtLeast(0L).coerceAtMost(totalSelected)
    val allocated = LinkedHashMap<String, Long>()
    val statuses = LinkedHashMap<String, FifoNotePreviewStatus>()

    unpaidSorted.forEach { invoice ->
        val sisa = invoice.remainingAmount.coerceAtLeast(0L)
        if (invoice.id !in selectedIds) {
            allocated[invoice.id] = 0L
            statuses[invoice.id] = FifoNotePreviewStatus.TIDAK_DIBAYAR
        } else {
            val applied = minOf(remainingBudget, sisa)
            allocated[invoice.id] = applied
            remainingBudget -= applied
            statuses[invoice.id] = when {
                applied >= sisa && sisa > 0L -> FifoNotePreviewStatus.LUNAS
                applied > 0L -> FifoNotePreviewStatus.SEBAGIAN
                else -> FifoNotePreviewStatus.BELUM_TERBAYAR
            }
        }
    }

    return FifoAllocationPreview(
        allocatedById = allocated,
        statusById = statuses,
        totalSelectedRemaining = totalSelected,
        overdueSelectedRemaining = overdueSelected,
        remainingAfterPayment = (totalSelected - enteredAmount.coerceAtLeast(0L)).coerceAtLeast(0L),
    )
}

/** Pesan bahasa sederhana untuk error `*_PAYMENT_NOT_LATEST` dari `details.blockingItems`. */
internal fun formatBlockingItemsMessage(items: List<BatchReversalBlockerItem>): String {
    if (items.isEmpty()) {
        return "Pembayaran ini belum bisa dibatalkan karena ada pembayaran yang lebih baru. Batalkan pembayaran lebih baru dulu."
    }
    if (items.size == 1) {
        val item = items.first()
        val doc = item.documentNumber.ifBlank { "terkait" }
        val latest = item.latestPaymentNumber.ifBlank { "lebih baru" }
        return "Belum bisa dibatalkan karena nota $doc punya pembayaran lebih baru ($latest). Batalkan pembayaran yang lebih baru dulu."
    }
    return "Belum bisa dibatalkan karena ${items.size} nota punya pembayaran lebih baru. Batalkan pembayaran yang lebih baru dulu:"
}
