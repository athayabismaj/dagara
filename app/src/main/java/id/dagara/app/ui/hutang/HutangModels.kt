package id.dagara.app.ui.hutang

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.hutang.batal.SupplierCancelState
import id.dagara.app.ui.keuangan.shared.AgingCardBuckets
import id.dagara.app.ui.keuangan.shared.FifoNoteInput
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.TagihanDetailSegment
import id.dagara.app.ui.keuangan.shared.TagihanDueBadge
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.TagihanInvoiceRowModel
import id.dagara.app.ui.keuangan.shared.TagihanNoteDetailModel
import id.dagara.app.ui.keuangan.shared.TagihanPartyRowModel
import id.dagara.app.ui.keuangan.shared.TagihanPaymentAllocationRow
import id.dagara.app.ui.keuangan.shared.TagihanPaymentDetailModel
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethod
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentRowModel
import id.dagara.app.ui.keuangan.shared.TagihanPaymentSort
import id.dagara.app.ui.keuangan.shared.TagihanPaymentStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanPersonOption
import id.dagara.app.ui.keuangan.shared.TagihanPrintableReceipt
import id.dagara.app.ui.keuangan.shared.TagihanSort
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.daysOverdue
import id.dagara.app.ui.keuangan.shared.invoiceDueBadge
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.keuangan.shared.partyDueBadge
import id.dagara.app.ui.keuangan.shared.paymentMethodDisplay
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class HutangTab(val key: String, val label: String) {
    TAGIHAN("tagihan", "Tagihan"),
    PEMBAYARAN("pembayaran", "Pembayaran"),
    ;

    val other: HutangTab
        get() = if (this == TAGIHAN) PEMBAYARAN else TAGIHAN

    companion object {
        fun fromKey(raw: String?): HutangTab? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "tagihan", "bills", "tag" -> TAGIHAN
            "pembayaran", "payments", "bayar", "bay" -> PEMBAYARAN
            else -> null
        }
    }
}

/** Mengingat tab terakhir selama aplikasi terbuka (sesuai SPESIFIKASI Perilaku). */
internal object HutangTabMemory {
    var lastTab: HutangTab = HutangTab.TAGIHAN
}

/** Satu sumber izin efektif halaman Hutang supplier (selaras dengan AppRouteAccessPolicy). */
@Immutable
data class HutangCapabilities(
    val canManagePayables: Boolean = false,
    val canLoadMembers: Boolean = false,
) {
    companion object {
        fun fromUser(user: SessionUser?): HutangCapabilities {
            val caps = AppAccessPolicy.effectiveCapabilities(user)
            return HutangCapabilities(
                canManagePayables = AppAccessPolicy.can(caps, AppCapability.PAYABLES),
                canLoadMembers = AppAccessPolicy.can(caps, AppCapability.USER_MANAGEMENT),
            )
        }
    }
}

@Immutable
data class HutangTagihanFilterState(
    val status: TagihanStatusFilter = TagihanStatusFilter.SEMUA,
    val due: TagihanDueFilter = TagihanDueFilter.SEMUA,
    val sort: TagihanSort = TagihanSort.TEMPO_TERDEKAT,
) {
    fun isDirty(): Boolean =
        status != TagihanStatusFilter.SEMUA ||
            due != TagihanDueFilter.SEMUA ||
            sort != TagihanSort.TEMPO_TERDEKAT

    fun hasActiveChips(): Boolean =
        status != TagihanStatusFilter.SEMUA || due != TagihanDueFilter.SEMUA
}

@Immutable
data class HutangPaymentFilterState(
    val period: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI,
    val startDate: LocalDate = LocalDate.now().withDayOfMonth(1),
    val endDate: LocalDate = LocalDate.now(),
    val method: TagihanPaymentMethodFilter = TagihanPaymentMethodFilter.SEMUA,
    val status: TagihanPaymentStatusFilter = TagihanPaymentStatusFilter.SEMUA,
    val actorUserId: String? = null,
    val actorName: String? = null,
    val sort: TagihanPaymentSort = TagihanPaymentSort.TERBARU,
) {
    fun isDirty(defaultPeriod: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI): Boolean =
        period != defaultPeriod ||
            method != TagihanPaymentMethodFilter.SEMUA ||
            status != TagihanPaymentStatusFilter.SEMUA ||
            actorUserId != null ||
            sort != TagihanPaymentSort.TERBARU

    fun hasActiveChips(): Boolean =
        period != KeuanganPeriodPreset.BULAN_INI ||
            method != TagihanPaymentMethodFilter.SEMUA ||
            status != TagihanPaymentStatusFilter.SEMUA ||
            actorUserId != null
}

@Immutable
data class HutangUiState(
    val activeTab: HutangTab = HutangTab.TAGIHAN,
    val capabilities: HutangCapabilities = HutangCapabilities(),
    val searchOpen: Boolean = false,
    val query: String = "",
    val today: LocalDate = LocalDate.now(),

    /** Terisi hanya bila ada pembayaran yang jawabannya belum pasti, yang tertua dulu. */
    val uncertainPayments: List<UncertainPaymentNotice> = emptyList(),
    val uncertainCancellations: List<UncertainInstallmentCancellation> = emptyList(),

    // Tab Tagihan
    val tagihanFilter: HutangTagihanFilterState = HutangTagihanFilterState(),
    val suppliers: List<SupplierPayableSummary> = emptyList(),
    val tagihanLoading: Boolean = false,
    val tagihanError: String? = null,
    val agingBuckets: AgingCardBuckets = AgingCardBuckets(),
    val agingLoading: Boolean = false,
    val agingError: String? = null,
    val agingLoaded: Boolean = false,

    // Tab Pembayaran
    val paymentFilter: HutangPaymentFilterState = HutangPaymentFilterState(
        startDate = LocalDate.now().withDayOfMonth(1),
        endDate = LocalDate.now(),
    ),
    val allPeriodPayments: List<SupplierPaymentEntry> = emptyList(),
    val paymentsTotalFromServer: Long = 0L,
    val paymentsFullyLoaded: Boolean = false,
    val paymentsLoading: Boolean = false,
    val paymentsError: String? = null,
    val actors: List<TagihanPersonOption> = emptyList(),

    // Detail pembayaran & Batalkan pembayaran
    val selectedPayment: SupplierPaymentEntry? = null,
    val detailLoading: Boolean = false,
    val cancel: SupplierCancelState? = null,

    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
) {
    val activeHasFilterDot: Boolean
        get() = when (activeTab) {
            HutangTab.TAGIHAN -> tagihanFilter.hasActiveChips()
            HutangTab.PEMBAYARAN -> paymentFilter.hasActiveChips()
        }
}

internal fun supplierDueBadge(summary: SupplierPayableSummary, today: LocalDate): TagihanDueBadge =
    partyDueBadge(summary.outstandingAmount, summary.earliestDueDate, today)

internal fun supplierDueBucket(summary: SupplierPayableSummary, today: LocalDate): TagihanDueFilter {
    if (summary.outstandingAmount <= BigDecimal.ZERO) return TagihanDueFilter.SEMUA
    val due = parseLocalDate(summary.earliestDueDate)
    val diff = due?.let { ChronoUnit.DAYS.between(it, today) }
    return when {
        summary.overdueCount > 0 || (diff != null && diff > 0L) -> TagihanDueFilter.LEWAT_TEMPO
        diff == 0L -> TagihanDueFilter.TEMPO_HARI_INI
        else -> TagihanDueFilter.AKAN_DATANG
    }
}

internal fun supplierStatusMatches(summary: SupplierPayableSummary, status: TagihanStatusFilter): Boolean = when (status) {
    TagihanStatusFilter.SEMUA -> true
    TagihanStatusFilter.LUNAS -> summary.outstandingAmount <= BigDecimal.ZERO
    TagihanStatusFilter.SEBAGIAN -> summary.outstandingAmount > BigDecimal.ZERO && summary.totalPaid > BigDecimal.ZERO
    TagihanStatusFilter.BELUM_LUNAS -> summary.outstandingAmount > BigDecimal.ZERO && summary.totalPaid <= BigDecimal.ZERO
}

internal fun filterTagihanSuppliers(
    suppliers: List<SupplierPayableSummary>,
    filter: HutangTagihanFilterState,
    query: String,
    today: LocalDate,
): List<SupplierPayableSummary> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = suppliers.filter { item ->
        val statusOk = supplierStatusMatches(item, filter.status)
        val dueOk = when (filter.due) {
            TagihanDueFilter.SEMUA -> true
            TagihanDueFilter.LEWAT_TEMPO -> item.outstandingAmount > BigDecimal.ZERO && supplierDueBucket(item, today) == TagihanDueFilter.LEWAT_TEMPO
            TagihanDueFilter.TEMPO_HARI_INI -> item.outstandingAmount > BigDecimal.ZERO && supplierDueBucket(item, today) == TagihanDueFilter.TEMPO_HARI_INI
            TagihanDueFilter.AKAN_DATANG -> item.outstandingAmount > BigDecimal.ZERO && supplierDueBucket(item, today) == TagihanDueFilter.AKAN_DATANG
        }
        val queryOk = q.isEmpty() ||
            item.supplierName.lowercase(Locale.ROOT).contains(q) ||
            item.supplierCode.lowercase(Locale.ROOT).contains(q) ||
            item.supplierPhone.orEmpty().lowercase(Locale.ROOT).contains(q)
        statusOk && dueOk && queryOk
    }
    return when (filter.sort) {
        TagihanSort.TEMPO_TERDEKAT -> filtered.sortedWith(
            compareBy<SupplierPayableSummary> { if (it.outstandingAmount <= BigDecimal.ZERO) 1 else 0 }
                .thenBy { parseLocalDate(it.earliestDueDate) ?: LocalDate.MAX }
                .thenByDescending { it.outstandingAmount }
        )
        TagihanSort.SISA_TERBESAR -> filtered.sortedWith(
            compareByDescending<SupplierPayableSummary> { it.outstandingAmount }
                .thenBy { it.supplierName.lowercase(Locale.ROOT) }
        )
        TagihanSort.NAMA_AZ -> filtered.sortedBy { it.supplierName.lowercase(Locale.ROOT) }
    }
}

internal fun supplierPaymentIsPaidFull(payment: SupplierPaymentEntry): Boolean =
    payment.statusAfter.equals("PAID", ignoreCase = true) ||
        payment.statusAfter.equals("LUNAS", ignoreCase = true)

internal fun supplierPaymentDocumentLabel(payment: SupplierPaymentEntry): String {
    if (payment.allocationCount > 1) return "${payment.allocationCount} nota"
    return payment.purchaseNumber?.takeIf(String::isNotBlank)
        ?: payment.payableNumber?.takeIf(String::isNotBlank)
        ?: payment.paymentNumber
}

internal fun filterSupplierPayments(
    payments: List<SupplierPaymentEntry>,
    filter: HutangPaymentFilterState,
    query: String,
): List<SupplierPaymentEntry> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = payments
        .filter { !it.entryType.equals("REVERSAL", ignoreCase = true) }
        .filter { p ->
            val methodOk = filter.method == TagihanPaymentMethodFilter.SEMUA ||
                paymentMethodDisplay(p.method).equals(filter.method.label, ignoreCase = true)
            val statusOk = when (filter.status) {
                TagihanPaymentStatusFilter.SEMUA -> true
                TagihanPaymentStatusFilter.DIBATALKAN -> p.isReversed
                TagihanPaymentStatusFilter.LUNAS -> !p.isReversed && supplierPaymentIsPaidFull(p)
                TagihanPaymentStatusFilter.SEBAGIAN -> !p.isReversed && !supplierPaymentIsPaidFull(p)
            }
            val actorOk = filter.actorUserId == null || p.createdBy == filter.actorUserId
            val queryOk = q.isEmpty() ||
                p.supplierName.lowercase(Locale.ROOT).contains(q) ||
                p.paymentNumber.lowercase(Locale.ROOT).contains(q) ||
                p.payableNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                p.purchaseNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                p.createdByName.lowercase(Locale.ROOT).contains(q)
            methodOk && statusOk && actorOk && queryOk
        }
    return when (filter.sort) {
        TagihanPaymentSort.TERBARU -> filtered.sortedByDescending {
            parseLocalDateTime(it.paidAt) ?: LocalDateTime.MIN
        }
        TagihanPaymentSort.NOMINAL_TERBESAR -> filtered.sortedByDescending { it.amount.toLong() }
    }
}

internal fun payableDisplayNumber(payable: SupplierPayable): String =
    payable.purchaseNumber?.takeIf(String::isNotBlank)
        ?: payable.payableNumber?.takeIf(String::isNotBlank)
        ?: payable.reference?.takeIf(String::isNotBlank)
        ?: payable.id.take(8).uppercase(Locale.ROOT)

/** Urutan FIFO sama persis dengan backend: (due_date ASC, debt_date ASC, id ASC). */
internal fun sortPayablesFifo(payables: List<SupplierPayable>): List<SupplierPayable> =
    payables
        .filter { it.remainingAmount > BigDecimal.ZERO }
        .sortedWith(
            compareBy<SupplierPayable>(
                { it.dueDate.take(10) },
                { it.debtDate.take(10) },
                { it.id },
            )
        )

internal fun SupplierPayableSummary.toPartyRowModel(today: LocalDate): TagihanPartyRowModel =
    TagihanPartyRowModel(
        id = supplierId,
        name = supplierName,
        unpaidCount = unpaidCount.toLong(),
        totalRemaining = outstandingAmount,
        badge = supplierDueBadge(this, today),
    )

internal fun SupplierPaymentEntry.toPaymentRowModel(): TagihanPaymentRowModel =
    TagihanPaymentRowModel(
        id = id,
        partyName = supplierName,
        paidAt = paidAt,
        methodLabel = paymentMethodDisplay(method),
        allocationCount = allocationCount,
        amount = amount.toLong(),
        isReversed = isReversed,
        isPaidFull = supplierPaymentIsPaidFull(this),
    )

internal fun SupplierPayable.toInvoiceRowModel(today: LocalDate): TagihanInvoiceRowModel =
    TagihanInvoiceRowModel(
        id = id,
        debtDate = debtDate.ifBlank { createdAt.take(10) },
        dueDate = dueDate,
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        paidAmount = paidAmount.toLong().coerceAtLeast(0L),
        displayNumber = payableDisplayNumber(this),
        badge = invoiceDueBadge(remainingAmount, dueDate, today, showDot = true),
        createdAt = createdAt,
    )

internal fun SupplierPayable.toFifoNoteInput(): FifoNoteInput =
    FifoNoteInput(
        id = id,
        debtDate = debtDate.ifBlank { createdAt.take(10) },
        dueDate = dueDate,
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        displayNumber = payableDisplayNumber(this),
        createdAt = createdAt,
    )

internal fun SupplierPayable.toNoteDetailModel(supplierName: String, today: LocalDate): TagihanNoteDetailModel =
    TagihanNoteDetailModel(
        debtDate = debtDate.ifBlank { createdAt.take(10) },
        dueDate = dueDate,
        partyName = supplierName,
        debtLabel = "hutang",
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        paidAmount = paidAmount.toLong().coerceAtLeast(0L),
        totalAmount = amount.toLong().coerceAtLeast(0L),
        documentNumber = payableDisplayNumber(this),
        badge = invoiceDueBadge(remainingAmount, dueDate, today, showDot = true),
        createdAt = createdAt,
    )

internal fun SupplierPaymentEntry.toPaymentDetailModel(): TagihanPaymentDetailModel =
    TagihanPaymentDetailModel(
        id = id,
        paymentNumber = paymentNumber,
        partyName = supplierName,
        subtitlePrefix = "Pembayaran hutang",
        actorVerb = "dibayar oleh",
        actorName = createdByName,
        debtLabel = "hutang",
        paidAt = paidAt,
        methodLabel = paymentMethodDisplay(method),
        amount = amount.toLong(),
        balanceBefore = balanceBefore.toLong(),
        balanceAfter = balanceAfter.toLong(),
        documentLabel = supplierPaymentDocumentLabel(this),
        reference = reference,
        notes = notes,
        isReversed = isReversed,
        reversedAt = reversedAt,
        reversedByName = reversedByName,
        reversalReason = reversalReason,
        isReversalEntry = entryType.equals("REVERSAL", ignoreCase = true),
        allocations = allocations.map { alloc ->
            val label = alloc.purchaseNumber
                ?: alloc.payableNumber
                ?: "Nota ${alloc.allocationOrder}"
            TagihanPaymentAllocationRow(label = label, amount = alloc.amount.toLong())
        },
        cancelSentencePreposition = "ke",
    )

internal fun SupplierPaymentEntry.toPrintableReceipt(zone: ZoneId): TagihanPrintableReceipt {
    val statusText = when {
        isReversed -> "Dibatalkan"
        supplierPaymentIsPaidFull(this) -> "Lunas"
        else -> "Sebagian"
    }
    return TagihanPrintableReceipt(
        title = "BUKTI PEMBAYARAN HUTANG",
        paymentNumber = paymentNumber,
        partyLabel = "Supplier",
        zone = zone,
        partyName = supplierName,
        paidAt = paidAt,
        methodLabel = paymentMethodDisplay(method),
        amount = amount.toLong(),
        statusLabel = statusText,
        actorLabel = "Dibayar oleh",
        actorName = createdByName,
        debtLabel = "hutang",
        balanceBefore = balanceBefore.toLong(),
        balanceAfter = balanceAfter.toLong(),
        documentLabel = supplierPaymentDocumentLabel(this),
        reference = reference,
        notes = notes,
        isReversed = isReversed,
        reversalReason = reversalReason,
    )
}

internal fun SupplierPayable.isOverdueOn(today: LocalDate): Boolean =
    remainingAmount > BigDecimal.ZERO && daysOverdue(dueDate, today) > 0L

typealias HutangDetailSegment = TagihanDetailSegment
typealias HutangPaymentMethod = TagihanPaymentMethod
