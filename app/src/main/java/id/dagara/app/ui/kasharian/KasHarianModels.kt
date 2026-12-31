package id.dagara.app.ui.kasharian

import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashEntryCategories
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.data.model.validTotal
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel as sharedFormatDateRangeLabel
import id.dagara.app.ui.keuangan.shared.formatDateShort as sharedFormatDateShort
import id.dagara.app.ui.keuangan.shared.formatDateWithYear as sharedFormatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatDayHeading as sharedFormatDayHeading
import id.dagara.app.ui.keuangan.shared.formatDurationId as sharedFormatDurationId
import id.dagara.app.ui.keuangan.shared.formatPeriodChipLabel as sharedFormatPeriodChipLabel
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime as sharedFormatRelativeDateTime
import id.dagara.app.ui.keuangan.shared.formatTimeDot as sharedFormatTimeDot
import id.dagara.app.ui.keuangan.shared.nameInitials as sharedNameInitials
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime as sharedParseLocalDateTime
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange as sharedResolvePeriodRange

enum class KasHarianTab(val key: String, val label: String) {
    SHIFT("shift", "Shift"),
    PENGELUARAN("pengeluaran", "Pengeluaran"),
    ;

    val other: KasHarianTab
        get() = if (this == SHIFT) PENGELUARAN else SHIFT

    companion object {
        fun fromKey(raw: String?): KasHarianTab? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "shift", "sesi" -> SHIFT
            "pengeluaran", "expenses", "expense" -> PENGELUARAN
            else -> null
        }
    }
}

/** Mengingat tab terakhir selama aplikasi terbuka (sesuai SPESIFIKASI Perilaku). */
internal object KasHarianTabMemory {
    var lastTab: KasHarianTab = KasHarianTab.SHIFT
}

typealias KasPeriodPreset = KeuanganPeriodPreset

enum class ShiftStatusFilter(val label: String) {
    SEMUA("Semua"),
    BUKA("Masih buka"),
    SELISIH("Ada selisih"),
    COCOK("Kas cocok"),
}

enum class ShiftSortOrder(val label: String) {
    TERBARU("Terbaru"),
    KAS_TERBESAR("Kas terbesar"),
    SELISIH_TERBESAR("Selisih terbesar"),
}

enum class ExpenseSortOrder(val label: String) {
    TERBARU("Terbaru"),
    NOMINAL_TERBESAR("Nominal terbesar"),
}

@Immutable
data class KasirOption(
    val userId: String,
    val name: String,
    val isActive: Boolean,
)

@Immutable
data class ShiftFilterState(
    val period: KasPeriodPreset = KasPeriodPreset.BULAN_INI,
    val startDate: LocalDate = LocalDate.now().withDayOfMonth(1),
    val endDate: LocalDate = LocalDate.now(),
    val status: ShiftStatusFilter = ShiftStatusFilter.SEMUA,
    val cashierUserId: String? = null,
    val cashierName: String? = null,
    val sort: ShiftSortOrder = ShiftSortOrder.TERBARU,
    val hours: ShiftHoursFilter = ShiftHoursFilter.SEMUA,
) {
    val hasListFilter: Boolean
        get() = status != ShiftStatusFilter.SEMUA || cashierUserId != null || hours != ShiftHoursFilter.SEMUA

    fun isDirty(defaultPeriod: KasPeriodPreset = KasPeriodPreset.BULAN_INI): Boolean =
        period != defaultPeriod ||
            hasListFilter ||
            sort != ShiftSortOrder.TERBARU

    fun hasActiveChips(): Boolean =
        period != KasPeriodPreset.BULAN_INI || hasListFilter
}

@Immutable
data class ExpenseFilterState(
    val period: KasPeriodPreset = KasPeriodPreset.BULAN_INI,
    val startDate: LocalDate = LocalDate.now().withDayOfMonth(1),
    val endDate: LocalDate = LocalDate.now(),
    val category: String? = null,
    val cashierUserId: String? = null,
    val cashierName: String? = null,
    val sessionId: String? = null,
    val sessionLabel: String? = null,
    val sort: ExpenseSortOrder = ExpenseSortOrder.TERBARU,
) {
    fun isDirty(defaultPeriod: KasPeriodPreset = KasPeriodPreset.BULAN_INI): Boolean =
        period != defaultPeriod ||
            category != null ||
            cashierUserId != null ||
            sessionId != null ||
            sort != ExpenseSortOrder.TERBARU

    fun hasActiveChips(): Boolean =
        period != KasPeriodPreset.BULAN_INI ||
            category != null ||
            cashierUserId != null ||
            sessionId != null
}

@Immutable
data class DayGroup<T>(
    val dateKey: LocalDate,
    val label: String,
    val trailingLabel: String,
    val items: List<T>,
)

@Immutable
data class KasHarianUiState(
    val activeTab: KasHarianTab = KasHarianTab.SHIFT,
    val searchOpen: Boolean = false,
    val query: String = "",
    val today: LocalDate = LocalDate.now(),

    // Shift state
    val shiftFilter: ShiftFilterState = ShiftFilterState(
        startDate = LocalDate.now().withDayOfMonth(1),
        endDate = LocalDate.now(),
    ),
    val allPeriodShifts: List<CashSession> = emptyList(),
    val shiftTotalFromServer: Long = 0L,
    val shiftLoading: Boolean = false,
    val shiftError: String? = null,
    val shiftFullyLoaded: Boolean = false,
    val shiftLoadedPages: Int = 0,
    val shiftTotalPages: Int = 1,

    // Expense state
    val expenseFilter: ExpenseFilterState = ExpenseFilterState(
        startDate = LocalDate.now().withDayOfMonth(1),
        endDate = LocalDate.now(),
    ),
    val allPeriodExpenses: List<CashExpense> = emptyList(),
    val expenseTotalFromServer: Long = 0L,
    val expenseLoading: Boolean = false,
    val expenseError: String? = null,
    val expenseFullyLoaded: Boolean = false,
    val expenseLoadedPages: Int = 0,
    val expenseTotalPages: Int = 1,

    // Cashiers list (owner MEMBERS_MANAGE)
    val cashiers: List<KasirOption> = emptyList(),
    val cashiersLoaded: Boolean = false,

    // Detail sheets
    val selectedShift: CashSession? = null,
    /** Perubahan setelah tutup shift hanya ada di ringkasan server; `true` bila gagal dimuat. */
    val shiftChangesFailed: Boolean = false,
    val selectedExpense: CashExpense? = null,
    val forceCloseTarget: CashSession? = null,
    val isForceClosing: Boolean = false,
    val forceCloseError: String? = null,
    val isPrintingShift: Boolean = false,
    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Kegagalan yang menetap di halaman atau di lembar shift sampai ditutup. */
    val failure: String? = null,
) {
    val activeHasFilterDot: Boolean
        get() = when (activeTab) {
            KasHarianTab.SHIFT -> shiftFilter.hasActiveChips()
            KasHarianTab.PENGELUARAN -> expenseFilter.hasActiveChips()
        }
}

internal fun resolvePeriodRange(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): Pair<LocalDate?, LocalDate?> = sharedResolvePeriodRange(period, customStart, customEnd, today)

internal fun formatDateShort(date: LocalDate): String = sharedFormatDateShort(date)

internal fun formatDateWithYear(date: LocalDate): String = sharedFormatDateWithYear(date)

internal fun formatDateRangeLabel(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): String = sharedFormatDateRangeLabel(period, customStart, customEnd, today)

internal fun formatPeriodChipLabel(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
): String = sharedFormatPeriodChipLabel(period, customStart, customEnd)

internal fun formatDayHeading(date: LocalDate, today: LocalDate): String =
    sharedFormatDayHeading(date, today)

internal fun parseLocalDateTime(iso: String?): LocalDateTime? = sharedParseLocalDateTime(iso)

internal fun formatTimeDot(iso: String?): String = sharedFormatTimeDot(iso)

internal fun formatRelativeDateTime(iso: String?, today: LocalDate): String =
    sharedFormatRelativeDateTime(iso, today)

internal fun formatDurationId(startIso: String, endIso: String?): String =
    sharedFormatDurationId(startIso, endIso)

internal fun shiftShortNumber(session: CashSession): String {
    val num = session.sessionNumber.orEmpty()
    val parts = num.split('-')
    if (parts.size >= 3 && parts[2].isNotBlank()) return parts[2]
    val term = session.terminalCode?.takeIf(String::isNotBlank)
    return term ?: session.id.take(2).uppercase(Locale.ROOT)
}

internal fun shiftName(session: CashSession): String =
    (if (session.isRecovered) "Shift susulan " else "Shift ") + shiftShortNumber(session)

internal fun CashSession.isOpenShift(): Boolean = status.equals("OPEN", ignoreCase = true)

internal fun CashSession.displayCashAmount(): Long =
    (if (isOpenShift()) (systemCash ?: openingCash) else (closingCash ?: systemCash ?: openingCash)).toLong()

internal fun CashSession.expectedCashAmount(): Long =
    (expectedCash ?: openingCash).toLong()

internal fun CashSession.differenceAmount(): Long {
    if (isOpenShift()) return 0L
    return difference?.toLong() ?: (displayCashAmount() - expectedCashAmount())
}

internal fun nameInitials(name: String?): String = sharedNameInitials(name)

internal fun filterShifts(
    sessions: List<CashSession>,
    filter: ShiftFilterState,
    query: String,
): List<CashSession> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = sessions.filter { session ->
        val statusMatch = when (filter.status) {
            ShiftStatusFilter.SEMUA -> true
            ShiftStatusFilter.BUKA -> session.isOpenShift()
            ShiftStatusFilter.SELISIH -> !session.isOpenShift() && session.differenceAmount() != 0L
            ShiftStatusFilter.COCOK -> !session.isOpenShift() && !session.isCashUncounted && session.differenceAmount() == 0L
        }
        val cashierMatch = filter.cashierUserId == null || session.userId == filter.cashierUserId
        val queryMatch = q.isEmpty() ||
            session.userName.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            session.sessionNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            session.id.lowercase(Locale.ROOT).contains(q)
        statusMatch && cashierMatch && queryMatch && filter.hours.matches(session)
    }
    return when (filter.sort) {
        ShiftSortOrder.TERBARU -> filtered.sortedWith(
            compareBy<CashSession> { if (it.isOpenShift()) 0 else 1 }
                .thenByDescending { parseLocalDateTime(it.closedAt ?: it.openedAt) ?: LocalDateTime.MIN }
        )
        ShiftSortOrder.KAS_TERBESAR -> filtered.sortedByDescending { it.displayCashAmount() }
        ShiftSortOrder.SELISIH_TERBESAR -> filtered.sortedByDescending { abs(it.differenceAmount()) }
    }
}

internal fun filterExpenses(
    expenses: List<CashExpense>,
    filter: ExpenseFilterState,
    query: String,
): List<CashExpense> {
    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = expenses.filter { expense ->
        val catMatch = filter.category == null ||
            expense.category.orEmpty().equals(filter.category, ignoreCase = true)
        val cashierMatch = filter.cashierUserId == null || expense.userId == filter.cashierUserId
        val sessionMatch = filter.sessionId == null || expense.sessionId == filter.sessionId
        val queryMatch = q.isEmpty() ||
            expense.description.lowercase(Locale.ROOT).contains(q) ||
            expense.category.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            expense.userName.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            expense.expenseNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            expense.id.lowercase(Locale.ROOT).contains(q)
        catMatch && cashierMatch && sessionMatch && queryMatch
    }
    return when (filter.sort) {
        ExpenseSortOrder.TERBARU -> filtered.sortedByDescending {
            parseLocalDateTime(it.createdAt) ?: LocalDateTime.MIN
        }
        ExpenseSortOrder.NOMINAL_TERBESAR -> filtered.sortedByDescending { it.amount.toLong() }
    }
}

internal fun groupShiftsByDay(
    shifts: List<CashSession>,
    today: LocalDate,
): List<DayGroup<CashSession>> {
    val map = LinkedHashMap<LocalDate, MutableList<CashSession>>()
    shifts.forEach { session ->
        val date = parseLocalDateTime(session.openedAt)?.toLocalDate() ?: today
        map.getOrPut(date) { mutableListOf() }.add(session)
    }
    return map.entries.sortedByDescending { it.key }.map { (date, items) ->
        DayGroup(
            dateKey = date,
            label = formatDayHeading(date, today),
            trailingLabel = "${items.size} shift",
            items = items,
        )
    }
}

internal fun groupExpensesByDay(
    expenses: List<CashExpense>,
    today: LocalDate,
): List<DayGroup<CashExpense>> {
    val map = LinkedHashMap<LocalDate, MutableList<CashExpense>>()
    expenses.forEach { expense ->
        val date = parseLocalDateTime(expense.createdAt)?.toLocalDate() ?: today
        map.getOrPut(date) { mutableListOf() }.add(expense)
    }
    return map.entries.sortedByDescending { it.key }.map { (date, items) ->
        val total = items.validTotal().toLong()
        DayGroup(
            dateKey = date,
            label = formatDayHeading(date, today),
            trailingLabel = formatRupiahFull(total),
            items = items,
        )
    }
}

/** Daftar kategori kasir, ditambah kategori lain yang sudah telanjur dipakai. */
internal fun availableExpenseCategories(expenses: List<CashExpense>): List<String> {
    val extras = expenses.mapNotNull { it.category?.trim()?.takeIf(String::isNotEmpty) }
        .filter { cat -> CashEntryCategories.CASH_OUT.none { it.equals(cat, ignoreCase = true) } }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sorted()
    return CashEntryCategories.CASH_OUT + extras
}

internal fun shiftStatusBadge(session: CashSession): Triple<String, Boolean, ShiftStatusTone> = when {
    session.isOpenShift() -> Triple("Buka", true, ShiftStatusTone.OK)
    session.isCashUncounted -> Triple("Uang belum dihitung", true, ShiftStatusTone.AMBER)
    session.differenceAmount() == 0L -> Triple("Kas cocok", false, ShiftStatusTone.NEUTRAL)
    session.differenceAmount() < 0L -> Triple("Kurang ${formatRupiahFull(-session.differenceAmount())}", true, ShiftStatusTone.RED)
    else -> Triple("Lebih ${formatRupiahFull(session.differenceAmount())}", true, ShiftStatusTone.AMBER)
}

enum class ShiftStatusTone {
    OK,
    NEUTRAL,
    RED,
    AMBER,
}

internal fun expenseCountText(expenses: List<CashExpense>): String {
    val cancelled = expenses.count { it.cancellation != null }
    return listOfNotNull("${expenses.size - cancelled} catatan", "$cancelled dibatalkan".takeIf { cancelled > 0 }).joinToString(" · ")
}
