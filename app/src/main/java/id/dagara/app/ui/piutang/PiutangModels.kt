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
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.AgingCardBuckets
import id.dagara.app.ui.keuangan.shared.FifoNoteInput
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.TagihanDueBadge
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.TagihanDueTone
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
import id.dagara.app.ui.keuangan.shared.TagihanSort
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.piutang.batal.InstallmentCancelState
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import id.dagara.app.ui.keuangan.shared.computeFifoAllocationPreview as sharedComputeFifoAllocationPreview
import id.dagara.app.ui.keuangan.shared.daysOverdue as sharedDaysOverdue
import id.dagara.app.ui.keuangan.shared.formatBlockingItemsMessage as sharedFormatBlockingItemsMessage
import id.dagara.app.ui.keuangan.shared.invoiceDueBadge as sharedInvoiceDueBadge
import id.dagara.app.ui.keuangan.shared.partyDueBadge as sharedPartyDueBadge
import id.dagara.app.ui.keuangan.shared.paymentMethodDisplay as sharedPaymentMethodDisplay
import id.dagara.app.ui.keuangan.shared.toAgingCardBuckets as sharedToAgingCardBuckets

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
    val isCashier: Boolean = false,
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
                isCashier = user != null && !isOwnerPersona(user.role),
            )
        }
    }
}

typealias PiutangStatusFilter = TagihanStatusFilter
typealias PiutangDueFilter = TagihanDueFilter
typealias PiutangTagihanSort = TagihanSort
typealias PiutangPaymentMethodFilter = TagihanPaymentMethodFilter
typealias PiutangPaymentStatusFilter = TagihanPaymentStatusFilter
typealias PiutangPaymentSort = TagihanPaymentSort
typealias PiutangPaymentMethod = TagihanPaymentMethod
typealias PiutangReceiverOption = TagihanPersonOption
typealias PiutangDueTone = TagihanDueTone
typealias PiutangDueBadge = TagihanDueBadge
typealias FifoNotePreviewStatus = id.dagara.app.ui.keuangan.shared.FifoNotePreviewStatus
typealias FifoAllocationPreview = id.dagara.app.ui.keuangan.shared.FifoAllocationPreview

enum class WhatsAppMessageFormat(val label: String) {
    RINGKAS("Ringkas"),
    RINCIAN_NOTA("Rincian nota"),
}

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
data class PiutangServerTotal(val totalOutstanding: Long, val noteCount: Long)

/** Pelanggan yang nomor notanya cocok menurut pencarian server untuk [query]. */
@Immutable
data class PiutangNoteMatches(val query: String = "", val customerIds: Set<String> = emptySet())

/** Angka kartu "Total piutang" di atas daftar. */
@Immutable
internal data class PiutangTagihanSummary(val totalRemaining: Long, val noteCount: Long, val customerCount: Long)

/**
 * Tanpa filter dan pencarian, angkanya diambil dari server. Server belum menghitung total untuk hasil filter, jadi selain itu
 * dijumlahkan dari [visible], yang berasal dari daftar lengkap.
 */
internal fun PiutangUiState.tagihanSummary(visible: List<CustomerReceivableSummary>): PiutangTagihanSummary {
    val isWholeList = !tagihanFilter.hasActiveChips() && query.isBlank()
    val total = serverTotal.takeIf { isWholeList }
    return PiutangTagihanSummary(
        totalRemaining = total?.totalOutstanding ?: visible.sumOf { it.totalRemaining.toLong().coerceAtLeast(0L) },
        noteCount = total?.noteCount ?: visible.sumOf { it.unpaidCount },
        customerCount = customerCount?.takeIf { isWholeList } ?: visible.size.toLong(),
    )
}

@Immutable
data class PiutangUiState(
    val activeTab: PiutangTab = PiutangTab.TAGIHAN,
    val capabilities: PiutangCapabilities = PiutangCapabilities(),
    val searchOpen: Boolean = false,
    val query: String = "",
    val today: LocalDate = LocalDate.now(),

    /** Terisi hanya bila ada pembayaran yang jawabannya belum pasti, yang tertua dulu. */
    val uncertainPayments: List<UncertainPaymentNotice> = emptyList(),
    val uncertainCancellations: List<UncertainInstallmentCancellation> = emptyList(),

    // Tab Tagihan
    val tagihanFilter: PiutangTagihanFilterState = PiutangTagihanFilterState(),
    val customers: List<CustomerReceivableSummary> = emptyList(),
    /** Jumlah pelanggan menurut server; null bila belum dimuat. */
    val customerCount: Long? = null,
    val customersLoadedAt: Long? = null,
    /** Total piutang seluruh pelanggan dari server; null bila belum dimuat. */
    val serverTotal: PiutangServerTotal? = null,
    val noteMatches: PiutangNoteMatches = PiutangNoteMatches(),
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
    val cancel: InstallmentCancelState? = null,
    /** Pembayaran batal yang uangnya dikembalikan bukan dari laci. */
    val outsideDrawerIds: Set<String> = emptySet(),

    // Lembar Tagih cepat (WhatsApp)
    val quickBillOpen: Boolean = false,
    val quickBillInvoicesByCustomer: Map<String, List<Receivable>> = emptyMap(),
    val quickBillLoadingCustomerId: String? = null,
    val quickBillFailedCustomerId: String? = null,

    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Akibat pembatalan pada kas, menetap sampai ditutup. */
    val cashNote: String? = null,
) {
    val activeHasFilterDot: Boolean
        get() = when (activeTab) {
            PiutangTab.TAGIHAN -> tagihanFilter.hasActiveChips()
            PiutangTab.PEMBAYARAN -> paymentFilter.hasActiveChips()
        }
}

internal fun AgingReport.toAgingCardBuckets(): AgingCardBuckets = sharedToAgingCardBuckets()

internal fun daysOverdue(dueDateRaw: String?, today: LocalDate): Long =
    sharedDaysOverdue(dueDateRaw, today)

internal fun customerDueBadge(summary: CustomerReceivableSummary, today: LocalDate): PiutangDueBadge =
    sharedPartyDueBadge(summary.totalRemaining, summary.nearestDueDate, today)

internal fun invoiceDueBadge(receivable: Receivable, today: LocalDate, showDot: Boolean = true): PiutangDueBadge =
    sharedInvoiceDueBadge(receivable.remainingAmount, receivable.dueDate, today, showDot)

internal fun CustomerReceivableSummary.toPartyRowModel(today: LocalDate): TagihanPartyRowModel =
    TagihanPartyRowModel(
        id = customerId,
        name = customerName,
        unpaidCount = unpaidCount,
        totalRemaining = totalRemaining,
        badge = customerDueBadge(this, today),
    )

internal fun ReceivablePaymentHistory.toPaymentRowModel(): TagihanPaymentRowModel =
    TagihanPaymentRowModel(
        id = id,
        partyName = customerName,
        paidAt = paidAt,
        methodLabel = paymentMethodDisplay(method),
        allocationCount = allocationCount,
        amount = amount.toLong(),
        isReversed = isReversed,
        isPaidFull = paymentIsPaidFull(this),
    )

internal fun Receivable.toInvoiceRowModel(today: LocalDate): TagihanInvoiceRowModel =
    TagihanInvoiceRowModel(
        id = id,
        debtDate = debtDate,
        dueDate = dueDate,
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        paidAmount = paidAmount.toLong().coerceAtLeast(0L),
        displayNumber = receivableDisplayNumber(this),
        badge = invoiceDueBadge(this, today, showDot = true),
        createdAt = createdAt,
    )

internal fun Receivable.toFifoNoteInput(): FifoNoteInput =
    FifoNoteInput(
        id = id,
        debtDate = debtDate,
        dueDate = dueDate,
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        displayNumber = receivableDisplayNumber(this),
        createdAt = createdAt,
    )

internal fun Receivable.toNoteDetailModel(customerName: String, today: LocalDate): TagihanNoteDetailModel =
    TagihanNoteDetailModel(
        debtDate = debtDate,
        dueDate = dueDate,
        partyName = customerName,
        debtLabel = "piutang",
        remainingAmount = remainingAmount.toLong().coerceAtLeast(0L),
        paidAmount = paidAmount.toLong().coerceAtLeast(0L),
        totalAmount = amount.toLong().coerceAtLeast(0L),
        documentNumber = receivableDisplayNumber(this),
        badge = invoiceDueBadge(this, today, showDot = true),
        createdAt = createdAt,
    )

internal fun ReceivablePaymentHistory.toPaymentDetailModel(): TagihanPaymentDetailModel =
    TagihanPaymentDetailModel(
        id = id,
        paymentNumber = paymentNumber,
        partyName = customerName,
        subtitlePrefix = "Pembayaran piutang",
        actorVerb = "diterima oleh",
        actorName = receivedByName,
        debtLabel = "piutang",
        paidAt = paidAt,
        methodLabel = paymentMethodDisplay(method),
        amount = amount.toLong(),
        balanceBefore = balanceBefore.toLong(),
        balanceAfter = balanceAfter.toLong(),
        documentLabel = paymentDocumentLabel(this),
        reference = reference,
        notes = notes,
        isReversed = isReversed,
        reversedAt = reversedAt,
        reversedByName = reversedByName,
        reversalReason = reversalReason,
        isReversalEntry = entryType.equals("REVERSAL", ignoreCase = true),
        allocations = allocations.map { alloc ->
            val label = alloc.receivableNumber
                ?: alloc.transactionReceiptNumber
                ?: "Nota ${alloc.allocationOrder}"
            TagihanPaymentAllocationRow(label = label, amount = alloc.amount.toLong())
        },
        cancelSentencePreposition = "dari",
    )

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
    noteMatches: PiutangNoteMatches = PiutangNoteMatches(),
): List<CustomerReceivableSummary> {
    val q = query.trim().lowercase(Locale.ROOT)
    val matchedByNote = noteMatches.customerIds.takeIf { noteMatches.query == query.trim() }.orEmpty()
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
            item.customerPhone.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            item.customerId in matchedByNote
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

internal fun paymentMethodDisplay(raw: String): String = sharedPaymentMethodDisplay(raw)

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
    val count = payment.allocationCount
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

/**
 * Menghitung pratinjau alokasi FIFO di klien (hanya untuk tampilan).
 * Hasil akhir tetap berasal dari respons server `POST /api/v1/receivable-payments/batch`.
 */
internal fun computeFifoAllocationPreview(
    unpaidSorted: List<Receivable>,
    selectedIds: Set<String>,
    enteredAmount: Long,
    today: LocalDate,
): FifoAllocationPreview = sharedComputeFifoAllocationPreview(
    unpaidSorted = unpaidSorted.map { it.toFifoNoteInput() },
    selectedIds = selectedIds,
    enteredAmount = enteredAmount,
    today = today,
)

/** Format pesan pengingat WhatsApp sesuai `keuangan-dagara.html` & `docs/ISTILAH.md`. */
internal fun buildPiutangWhatsAppMessage(
    customerName: String,
    storeName: String,
    totalRemaining: Long,
    unpaidInvoices: List<Receivable>,
    nearestDueDate: String?,
    format: WhatsAppMessageFormat,
    bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
    /** Menurut ringkasan pelanggan bila rincian notanya belum dimuat. */
    unpaidCount: Long = unpaidInvoices.size.toLong(),
): String {
    val cleanStore = storeName.trim().ifBlank { "Toko" }
    val nearestLabel = parseLocalDate(nearestDueDate)?.let(::formatDateWithYear) ?: "-"
    val totalLabel = formatRupiahFull(totalRemaining)
    val sortedBanks = bankAccounts.sortedBy { it.sortOrder }.filter {
        it.bankName.isNotBlank() && it.accountNumber.isNotBlank()
    }
    val transferLine = if (sortedBanks.isEmpty()) {
        "Pembayaran bisa langsung di kasir atau lewat transfer."
    } else {
        buildString {
            appendLine("Pembayaran bisa langsung di kasir atau lewat transfer ke:")
            sortedBanks.forEachIndexed { idx, bank ->
                val holder = bank.accountHolder.trim().takeIf(String::isNotEmpty)?.let { " a.n. $it" }.orEmpty()
                append("${bank.bankName.trim()} ${bank.accountNumber.trim()}$holder")
                if (idx < sortedBanks.lastIndex) appendLine()
            }
        }
    }

    return when (format) {
        WhatsAppMessageFormat.RINGKAS -> buildString {
            appendLine("Halo Bapak/Ibu $customerName,")
            appendLine()
            appendLine("Kami informasikan rekap tagihanmu di $cleanStore:")
            appendLine()
            appendLine("• Total sisa tagihan: $totalLabel")
            appendLine("• Jumlah nota: $unpaidCount nota belum lunas")
            appendLine("• Jatuh tempo terdekat: $nearestLabel")
            appendLine()
            appendLine(transferLine)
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
                appendLine(transferLine)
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
internal fun formatBlockingItemsMessage(items: List<BatchReversalBlockerItem>): String =
    sharedFormatBlockingItemsMessage(items)
