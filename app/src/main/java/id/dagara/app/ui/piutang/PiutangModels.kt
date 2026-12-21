package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.AgingCardBuckets
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.formatDateShort
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class PiutangTab(val key: String, val label: String) {
    TAGIHAN("tagihan", "Tagihan"),
    PEMBAYARAN("pembayaran", "Pembayaran"),
    ;

    val other: PiutangTab
        get() = if (this == TAGIHAN) PEMBAYARAN else TAGIHAN

    companion object {
        fun fromKey(raw: String?): PiutangTab? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "tagihan", "bills", "tag" -> TAGIHAN
            "pembayaran", "payments", "bayar", "bay" -> PEMBAYARAN
            else -> null
        }
    }
}

/** Mengingat tab terakhir selama aplikasi terbuka (sesuai SPESIFIKASI Perilaku). */
internal object PiutangTabMemory {
    var lastTab: PiutangTab = PiutangTab.TAGIHAN
}

/** Satu sumber izin efektif halaman Piutang pelanggan (selaras dengan AppRouteAccessPolicy). */
@Immutable
data class PiutangCapabilities(
    val canViewReceivables: Boolean = true,
    val canPayReceivables: Boolean = true,
    val canViewPaymentsTab: Boolean = true,
    val canManageReceivables: Boolean = false,
    val canLoadMembers: Boolean = false,
) {
    companion object {
        fun fromUser(user: SessionUser?): PiutangCapabilities {
            val caps = AppAccessPolicy.effectiveCapabilities(user)
            return PiutangCapabilities(
                canViewReceivables = AppAccessPolicy.can(caps, AppCapability.RECEIVABLES),
                canPayReceivables = AppAccessPolicy.can(caps, AppCapability.RECEIVABLE_PAYMENTS),
                canViewPaymentsTab = AppAccessPolicy.can(caps, AppCapability.RECEIVABLE_PAYMENTS),
                canManageReceivables = AppAccessPolicy.can(caps, AppCapability.ADJUST_RECEIVABLES),
                canLoadMembers = AppAccessPolicy.can(caps, AppCapability.USER_MANAGEMENT),
            )
        }
    }
}

enum class PiutangStatusFilter(val label: String) {
    SEMUA("Semua"),
    BELUM_LUNAS("Belum lunas"),
    SEBAGIAN("Sebagian"),
    LUNAS("Lunas"),
}

enum class PiutangDueFilter(val label: String) {
    SEMUA("Semua"),
    LEWAT_TEMPO("Lewat tempo"),
    TEMPO_HARI_INI("Tempo hari ini"),
    AKAN_DATANG("Akan datang"),
}

enum class PiutangTagihanSort(val label: String) {
    TEMPO_TERDEKAT("Tempo terdekat"),
    SISA_TERBESAR("Sisa terbesar"),
    NAMA_AZ("Nama A–Z"),
}

enum class PiutangPaymentMethodFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    TUNAI("Tunai", "tunai"),
    TRANSFER("Transfer", "transfer"),
    QRIS("QRIS", "qris"),
}

enum class PiutangPaymentStatusFilter(val label: String) {
    SEMUA("Semua"),
    LUNAS("Lunas"),
    SEBAGIAN("Sebagian"),
    DIBATALKAN("Dibatalkan"),
}

enum class PiutangPaymentSort(val label: String) {
    TERBARU("Terbaru"),
    NOMINAL_TERBESAR("Nominal terbesar"),
}

enum class PiutangPaymentMethod(val label: String, val apiValue: String) {
    TUNAI("Tunai", "tunai"),
    TRANSFER("Transfer", "transfer"),
    QRIS("QRIS", "qris"),
}

enum class WhatsAppMessageFormat(val label: String) {
    RINGKAS("Ringkas"),
    RINCIAN_NOTA("Rincian nota"),
}

@Immutable
data class PiutangReceiverOption(
    val userId: String,
    val name: String,
    val isActive: Boolean,
)

@Immutable
data class PiutangTagihanFilterState(
    val status: PiutangStatusFilter = PiutangStatusFilter.SEMUA,
    val due: PiutangDueFilter = PiutangDueFilter.SEMUA,
    val sort: PiutangTagihanSort = PiutangTagihanSort.TEMPO_TERDEKAT,
) {
    fun isDirty(): Boolean =
        status != PiutangStatusFilter.SEMUA ||
            due != PiutangDueFilter.SEMUA ||
            sort != PiutangTagihanSort.TEMPO_TERDEKAT

    fun hasActiveChips(): Boolean =
        status != PiutangStatusFilter.SEMUA || due != PiutangDueFilter.SEMUA
}

@Immutable
data class PiutangPaymentFilterState(
    val period: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI,
    val startDate: LocalDate = LocalDate.now().withDayOfMonth(1),
    val endDate: LocalDate = LocalDate.now(),
    val method: PiutangPaymentMethodFilter = PiutangPaymentMethodFilter.SEMUA,
    val status: PiutangPaymentStatusFilter = PiutangPaymentStatusFilter.SEMUA,
    val receiverUserId: String? = null,
    val receiverName: String? = null,
    val sort: PiutangPaymentSort = PiutangPaymentSort.TERBARU,
) {
    fun isDirty(defaultPeriod: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI): Boolean =
        period != defaultPeriod ||
            method != PiutangPaymentMethodFilter.SEMUA ||
            status != PiutangPaymentStatusFilter.SEMUA ||
            receiverUserId != null ||
            sort != PiutangPaymentSort.TERBARU

    fun hasActiveChips(): Boolean =
        period != KeuanganPeriodPreset.BULAN_INI ||
            method != PiutangPaymentMethodFilter.SEMUA ||
            status != PiutangPaymentStatusFilter.SEMUA ||
            receiverUserId != null
}

@Immutable
data class PiutangUiState(
    val activeTab: PiutangTab = PiutangTab.TAGIHAN,
    val capabilities: PiutangCapabilities = PiutangCapabilities(),
    val searchOpen: Boolean = false,
    val query: String = "",
    val today: LocalDate = LocalDate.now(),

    // Tab Tagihan
    val tagihanFilter: PiutangTagihanFilterState = PiutangTagihanFilterState(),
    val customers: List<CustomerReceivableSummary> = emptyList(),
    val tagihanLoading: Boolean = false,
    val tagihanError: String? = null,
    val agingBuckets: AgingCardBuckets = AgingCardBuckets(),
    val agingLoading: Boolean = false,
    val agingError: String? = null,
    val agingLoaded: Boolean = false,

    // Tab Pembayaran
    val paymentFilter: PiutangPaymentFilterState = PiutangPaymentFilterState(
        startDate = LocalDate.now().withDayOfMonth(1),
        endDate = LocalDate.now(),
    ),
    val allPeriodPayments: List<ReceivablePaymentHistory> = emptyList(),
    val paymentsTotalFromServer: Long = 0L,
    val paymentsFullyLoaded: Boolean = false,
    val paymentsLoading: Boolean = false,
    val paymentsError: String? = null,
    val receivers: List<PiutangReceiverOption> = emptyList(),

    // Detail pembayaran & Batalkan pembayaran
    val selectedPayment: ReceivablePaymentHistory? = null,
    val detailLoading: Boolean = false,
    val cancelTarget: ReceivablePaymentHistory? = null,
    val isCancelling: Boolean = false,
    val cancelError: String? = null,
    val cancelBlockers: List<BatchReversalBlockerItem> = emptyList(),

    // Lembar Tagih cepat (WhatsApp)
    val quickBillOpen: Boolean = false,
    val quickBillInvoicesByCustomer: Map<String, List<Receivable>> = emptyMap(),
    val quickBillLoadingCustomerId: String? = null,

    val feedbackMessage: String? = null,
) {
    val activeHasFilterDot: Boolean
        get() = when (activeTab) {
            PiutangTab.TAGIHAN -> tagihanFilter.hasActiveChips()
            PiutangTab.PEMBAYARAN -> paymentFilter.hasActiveChips()
        }
}

/** Konversi respons `GET /reports/receivables/aging` ke 4 kelompok UI (gabungkan days61To90 + over90). */
internal fun AgingReport.toAgingCardBuckets(): AgingCardBuckets = AgingCardBuckets(
    current = totals.current.coerceAtLeast(0L),
    days1To30 = totals.days1To30.coerceAtLeast(0L),
    days31To60 = totals.days31To60.coerceAtLeast(0L),
    over60 = (totals.days61To90 + totals.over90).coerceAtLeast(0L),
)

internal enum class PiutangDueTone { RED, AMBER, MUTED, OK }

internal data class PiutangDueBadge(
    val text: String,
    val showDot: Boolean,
    val tone: PiutangDueTone,
)

internal fun daysOverdue(dueDateRaw: String?, today: LocalDate): Long {
    val due = parseLocalDate(dueDateRaw) ?: return 0L
    return ChronoUnit.DAYS.between(due, today)
}

internal fun customerDueBadge(summary: CustomerReceivableSummary, today: LocalDate): PiutangDueBadge {
    if (summary.totalRemaining <= BigDecimal.ZERO) {
        return PiutangDueBadge("Lunas", showDot = false, tone = PiutangDueTone.OK)
    }
    val overdueDays = daysOverdue(summary.nearestDueDate, today)
    return when {
        overdueDays > 0L -> PiutangDueBadge("Lewat $overdueDays hari", showDot = false, tone = PiutangDueTone.RED)
        summary.nearestDueDate != null && overdueDays == 0L ->
            PiutangDueBadge("Tempo hari ini", showDot = false, tone = PiutangDueTone.AMBER)
        summary.nearestDueDate != null -> {
            val due = parseLocalDate(summary.nearestDueDate)
            val label = due?.let { "Tempo ${formatDateShort(it)}" } ?: "Dalam tempo"
            PiutangDueBadge(label, showDot = false, tone = PiutangDueTone.MUTED)
        }
        else -> PiutangDueBadge("Dalam tempo", showDot = false, tone = PiutangDueTone.MUTED)
    }
}

internal fun invoiceDueBadge(receivable: Receivable, today: LocalDate, showDot: Boolean = true): PiutangDueBadge {
    if (receivable.remainingAmount <= BigDecimal.ZERO) {
        return PiutangDueBadge("Lunas", showDot = false, tone = PiutangDueTone.OK)
    }
    val overdueDays = daysOverdue(receivable.dueDate, today)
    return when {
        overdueDays > 0L -> PiutangDueBadge("Lewat $overdueDays hari", showDot = showDot, tone = PiutangDueTone.RED)
        parseLocalDate(receivable.dueDate) != null && overdueDays == 0L ->
            PiutangDueBadge("Tempo hari ini", showDot = showDot, tone = PiutangDueTone.AMBER)
        else -> PiutangDueBadge("Dalam tempo", showDot = false, tone = PiutangDueTone.MUTED)
    }
}

internal fun customerDueBucket(summary: CustomerReceivableSummary, today: LocalDate): PiutangDueFilter {
    if (summary.totalRemaining <= BigDecimal.ZERO) return PiutangDueFilter.SEMUA
    val due = parseLocalDate(summary.nearestDueDate)
    val diff = due?.let { ChronoUnit.DAYS.between(it, today) }
    return when {
        summary.overdueCount > 0L || (diff != null && diff > 0L) -> PiutangDueFilter.LEWAT_TEMPO
        diff == 0L -> PiutangDueFilter.TEMPO_HARI_INI
        else -> PiutangDueFilter.AKAN_DATANG
    }
}

internal fun customerStatusMatches(summary: CustomerReceivableSummary, status: PiutangStatusFilter): Boolean = when (status) {
    PiutangStatusFilter.SEMUA -> true
    PiutangStatusFilter.LUNAS -> summary.totalRemaining <= BigDecimal.ZERO
    PiutangStatusFilter.SEBAGIAN -> summary.totalRemaining > BigDecimal.ZERO && summary.totalPaid > BigDecimal.ZERO
    PiutangStatusFilter.BELUM_LUNAS -> summary.totalRemaining > BigDecimal.ZERO && summary.totalPaid <= BigDecimal.ZERO
}

internal fun filterTagihanCustomers(
    customers: List<CustomerReceivableSummary>,
    filter: PiutangTagihanFilterState,
    query: String,
    today: LocalDate,
): List<CustomerReceivableSummary> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = customers.filter { item ->
        val statusOk = customerStatusMatches(item, filter.status)
        val dueOk = when (filter.due) {
            PiutangDueFilter.SEMUA -> true
            PiutangDueFilter.LEWAT_TEMPO -> item.totalRemaining > BigDecimal.ZERO && customerDueBucket(item, today) == PiutangDueFilter.LEWAT_TEMPO
            PiutangDueFilter.TEMPO_HARI_INI -> item.totalRemaining > BigDecimal.ZERO && customerDueBucket(item, today) == PiutangDueFilter.TEMPO_HARI_INI
            PiutangDueFilter.AKAN_DATANG -> item.totalRemaining > BigDecimal.ZERO && customerDueBucket(item, today) == PiutangDueFilter.AKAN_DATANG
        }
        val queryOk = q.isEmpty() ||
            item.customerName.lowercase(Locale.ROOT).contains(q) ||
            item.customerCode.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            item.customerPhone.orEmpty().lowercase(Locale.ROOT).contains(q)
        statusOk && dueOk && queryOk
    }
    return when (filter.sort) {
        PiutangTagihanSort.TEMPO_TERDEKAT -> filtered.sortedWith(
            compareBy<CustomerReceivableSummary> { if (it.totalRemaining <= BigDecimal.ZERO) 1 else 0 }
                .thenBy { parseLocalDate(it.nearestDueDate) ?: LocalDate.MAX }
                .thenByDescending { it.totalRemaining }
        )
        PiutangTagihanSort.SISA_TERBESAR -> filtered.sortedWith(
            compareByDescending<CustomerReceivableSummary> { it.totalRemaining }
                .thenBy { it.customerName.lowercase(Locale.ROOT) }
        )
        PiutangTagihanSort.NAMA_AZ -> filtered.sortedBy { it.customerName.lowercase(Locale.ROOT) }
    }
}

internal fun paymentIsPaidFull(payment: ReceivablePaymentHistory): Boolean =
    payment.receivableStatus.equals("PAID", ignoreCase = true) ||
        payment.receivableStatus.equals("LUNAS", ignoreCase = true)

internal fun paymentMethodDisplay(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "tunai", "cash" -> "Tunai"
    "transfer" -> "Transfer"
    "qris" -> "QRIS"
    else -> raw.trim().replaceFirstChar { it.uppercaseChar() }.ifBlank { "-" }
}

internal fun filterPayments(
    payments: List<ReceivablePaymentHistory>,
    filter: PiutangPaymentFilterState,
    query: String,
): List<ReceivablePaymentHistory> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = payments
        .filter { !it.entryType.equals("REVERSAL", ignoreCase = true) }
        .filter { p ->
            val methodOk = filter.method == PiutangPaymentMethodFilter.SEMUA ||
                paymentMethodDisplay(p.method).equals(filter.method.label, ignoreCase = true)
            val statusOk = when (filter.status) {
                PiutangPaymentStatusFilter.SEMUA -> true
                PiutangPaymentStatusFilter.DIBATALKAN -> p.isReversed
                PiutangPaymentStatusFilter.LUNAS -> !p.isReversed && paymentIsPaidFull(p)
                PiutangPaymentStatusFilter.SEBAGIAN -> !p.isReversed && !paymentIsPaidFull(p)
            }
            val receiverOk = filter.receiverUserId == null || p.receivedBy == filter.receiverUserId
            val queryOk = q.isEmpty() ||
                p.customerName.lowercase(Locale.ROOT).contains(q) ||
                p.paymentNumber.lowercase(Locale.ROOT).contains(q) ||
                p.transactionId.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                p.receivableNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                p.receivedByName.lowercase(Locale.ROOT).contains(q)
            methodOk && statusOk && receiverOk && queryOk
        }
    return when (filter.sort) {
        PiutangPaymentSort.TERBARU -> filtered.sortedByDescending {
            parseLocalDateTime(it.paidAt) ?: LocalDateTime.MIN
        }
        PiutangPaymentSort.NOMINAL_TERBESAR -> filtered.sortedByDescending { it.amount.toLong() }
    }
}

internal fun paymentDocumentLabel(payment: ReceivablePaymentHistory): String {
    val count = if (payment.isBatch && payment.allocationCount > 1) payment.allocationCount else payment.allocationCount
    if (count > 1) return "$count nota"
    return payment.transactionId?.takeIf(String::isNotBlank)
        ?: payment.receivableNumber?.takeIf(String::isNotBlank)
        ?: payment.paymentNumber
}

internal fun receivableDisplayNumber(receivable: Receivable): String =
    receivable.receivableNumber?.takeIf(String::isNotBlank)
        ?: receivable.legacyInvoiceNumber?.takeIf(String::isNotBlank)
        ?: receivable.transactionId?.take(12)?.uppercase(Locale.ROOT)
        ?: receivable.id.take(8).uppercase(Locale.ROOT)

/** Urutan FIFO sama persis dengan backend: (due_date ASC, debt_date ASC, id ASC). */
internal fun sortReceivablesFifo(receivables: List<Receivable>): List<Receivable> =
    receivables
        .filter { it.remainingAmount > BigDecimal.ZERO && it.isActive }
        .sortedWith(
            compareBy<Receivable>(
                { it.dueDate.take(10) },
                { it.debtDate.take(10) },
                { it.id },
            )
        )

enum class FifoNotePreviewStatus { LUNAS, SEBAGIAN, BELUM_TERBAYAR, TIDAK_DIBAYAR }

@Immutable
data class FifoAllocationPreview(
    val allocatedById: Map<String, Long>,
    val statusById: Map<String, FifoNotePreviewStatus>,
    val totalSelectedRemaining: Long,
    val overdueSelectedRemaining: Long,
    val remainingAfterPayment: Long,
)

/**
 * Menghitung pratinjau alokasi FIFO di klien (hanya untuk tampilan).
 * Hasil akhir tetap berasal dari respons server `POST /api/v1/receivable-payments/batch`.
 */
internal fun computeFifoAllocationPreview(
    unpaidSorted: List<Receivable>,
    selectedIds: Set<String>,
    enteredAmount: Long,
    today: LocalDate,
): FifoAllocationPreview {
    val selected = unpaidSorted.filter { it.id in selectedIds }
    val totalSelected = selected.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
    val overdueSelected = selected
        .filter { daysOverdue(it.dueDate, today) > 0L }
        .sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

    var remainingBudget = enteredAmount.coerceAtLeast(0L).coerceAtMost(totalSelected)
    val allocated = LinkedHashMap<String, Long>()
    val statuses = LinkedHashMap<String, FifoNotePreviewStatus>()

    unpaidSorted.forEach { invoice ->
        val sisa = invoice.remainingAmount.toLong().coerceAtLeast(0L)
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

/** Format pesan pengingat WhatsApp sesuai `keuangan-dagara.html` & `docs/ISTILAH.md`. */
internal fun buildPiutangWhatsAppMessage(
    customerName: String,
    storeName: String,
    totalRemaining: Long,
    unpaidInvoices: List<Receivable>,
    nearestDueDate: String?,
    format: WhatsAppMessageFormat,
): String {
    val cleanStore = storeName.trim().ifBlank { "Toko" }
    val nearestLabel = parseLocalDate(nearestDueDate)?.let(::formatDateWithYear) ?: "-"
    val totalLabel = formatRupiahFull(totalRemaining)

    return when (format) {
        WhatsAppMessageFormat.RINGKAS -> buildString {
            appendLine("Halo Bapak/Ibu $customerName,")
            appendLine()
            appendLine("Kami informasikan rekap tagihanmu di $cleanStore:")
            appendLine()
            appendLine("• Total sisa tagihan: $totalLabel")
            appendLine("• Jumlah nota: ${unpaidInvoices.size} nota belum lunas")
            appendLine("• Jatuh tempo terdekat: $nearestLabel")
            appendLine()
            appendLine("Pembayaran bisa langsung di kasir toko atau lewat transfer.")
            appendLine()
            appendLine("Terima kasih atas kerja samanya.")
            append(cleanStore)
        }
        WhatsAppMessageFormat.RINCIAN_NOTA -> {
            val sorted = sortReceivablesFifo(unpaidInvoices)
            buildString {
                appendLine("*PENGINGAT TAGIHAN*")
                appendLine("*$cleanStore*")
                appendLine()
                appendLine("Yth. Bapak/Ibu $customerName,")
                appendLine()
                appendLine("Berikut rincian nota yang belum lunas:")
                appendLine()
                sorted.forEachIndexed { idx, inv ->
                    val docNo = receivableDisplayNumber(inv)
                    val debtDateLabel = parseLocalDate(inv.debtDate)?.let(::formatDateWithYear) ?: inv.debtDate.take(10)
                    val dueDateLabel = parseLocalDate(inv.dueDate)?.let(::formatDateWithYear) ?: inv.dueDate.take(10)
                    val sisa = formatRupiahFull(inv.remainingAmount.toLong().coerceAtLeast(0L))
                    appendLine("${idx + 1}. No. nota: *$docNo*")
                    appendLine("   Tanggal: $debtDateLabel")
                    appendLine("   Jatuh tempo: *$dueDateLabel*")
                    appendLine("   Sisa: *$sisa*")
                    if (idx < sorted.lastIndex) appendLine()
                }
                appendLine()
                appendLine("*Total tagihan: $totalLabel*")
                appendLine()
                appendLine("Pembayaran bisa langsung di kasir toko atau lewat transfer (hubungi kami untuk nomor rekening).")
                appendLine("Bila sudah membayar, mohon kirim bukti transfer atau abaikan pesan ini.")
                appendLine()
                appendLine("Terima kasih,")
                append(cleanStore)
            }
        }
    }
}

/** Ubah markup `*teks*` WhatsApp menjadi teks tebal tanpa menampilkan karakter `*`. */
internal fun parseWhatsAppFormattedText(raw: String): AnnotatedString = buildAnnotatedString {
    val pattern = Regex("""\*([^*\n]+)\*""")
    var lastIndex = 0
    pattern.findAll(raw).forEach { match ->
        if (match.range.first > lastIndex) {
            append(raw.substring(lastIndex, match.range.first))
        }
        val boldText = match.groupValues[1]
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(boldText)
        pop()
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        append(raw.substring(lastIndex))
    }
}

/** Pesan bahasa sederhana untuk error `RECEIVABLE_PAYMENT_NOT_LATEST` dari `details.blockingItems`. */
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
