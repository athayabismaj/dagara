package id.dagara.app.ui.kasharian

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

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

enum class KasPeriodPreset(val label: String) {
    HARI_INI("Hari ini"),
    MINGGU_INI("Minggu ini"),
    BULAN_INI("Bulan ini"),
    SEMUA("Semua tanggal"),
    PILIH_TANGGAL("Pilih tanggal"),
}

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
) {
    fun isDirty(defaultPeriod: KasPeriodPreset = KasPeriodPreset.BULAN_INI): Boolean =
        period != defaultPeriod ||
            status != ShiftStatusFilter.SEMUA ||
            cashierUserId != null ||
            sort != ShiftSortOrder.TERBARU

    fun hasActiveChips(): Boolean =
        period != KasPeriodPreset.BULAN_INI ||
            status != ShiftStatusFilter.SEMUA ||
            cashierUserId != null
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
    val selectedExpense: CashExpense? = null,
    val forceCloseTarget: CashSession? = null,
    val isForceClosing: Boolean = false,
    val forceCloseError: String? = null,
    val isPrintingShift: Boolean = false,
    val feedbackMessage: String? = null,
) {
    val activeHasFilterDot: Boolean
        get() = when (activeTab) {
            KasHarianTab.SHIFT -> shiftFilter.hasActiveChips()
            KasHarianTab.PENGELUARAN -> expenseFilter.hasActiveChips()
        }
}

internal val DEFAULT_EXPENSE_CATEGORIES = listOf("Perlengkapan", "Konsumsi", "Transport")

internal fun resolvePeriodRange(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): Pair<LocalDate?, LocalDate?> = when (period) {
    KasPeriodPreset.HARI_INI -> today to today
    KasPeriodPreset.MINGGU_INI -> today.with(DayOfWeek.MONDAY) to today
    KasPeriodPreset.BULAN_INI -> today.withDayOfMonth(1) to today
    KasPeriodPreset.SEMUA -> null to null
    KasPeriodPreset.PILIH_TANGGAL -> {
        val a = if (customStart <= customEnd) customStart else customEnd
        val b = if (customStart <= customEnd) customEnd else customStart
        a to b
    }
}

private val monthShortId = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
private val dayNamesId = arrayOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

internal fun formatDateShort(date: LocalDate): String =
    "${date.dayOfMonth} ${monthShortId[date.monthValue - 1]}"

internal fun formatDateWithYear(date: LocalDate): String =
    "${date.dayOfMonth} ${monthShortId[date.monthValue - 1]} ${date.year}"

internal fun formatDateRangeLabel(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): String {
    val (start, end) = resolvePeriodRange(period, customStart, customEnd, today)
    if (start == null || end == null) return "Semua tanggal"
    return when {
        start == end -> formatDateWithYear(start)
        start.year == end.year && start.month == end.month ->
            "${start.dayOfMonth}–${end.dayOfMonth} ${monthShortId[end.monthValue - 1]} ${end.year}"
        start.year == end.year ->
            "${formatDateShort(start)}–${formatDateShort(end)} ${end.year}"
        else -> "${formatDateWithYear(start)}–${formatDateWithYear(end)}"
    }
}

internal fun formatPeriodChipLabel(
    period: KasPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
): String = when (period) {
    KasPeriodPreset.PILIH_TANGGAL -> {
        val a = if (customStart <= customEnd) customStart else customEnd
        val b = if (customStart <= customEnd) customEnd else customStart
        if (a == b) formatDateShort(a) else "${formatDateShort(a)}–${formatDateShort(b)}"
    }
    else -> period.label
}

internal fun formatDayHeading(date: LocalDate, today: LocalDate): String {
    val diff = ChronoUnit.DAYS.between(date, today)
    return when (diff) {
        0L -> "Hari ini"
        1L -> "Kemarin"
        else -> "${dayNamesId[date.dayOfWeek.value - 1]}, ${formatDateShort(date)}"
    }
}

internal fun parseLocalDateTime(iso: String?): LocalDateTime? {
    if (iso.isNullOrBlank()) return null
    val trimmed = iso.trim()
    return runCatching {
        OffsetDateTime.parse(trimmed).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    }.recoverCatching {
        Instant.parse(trimmed).atZone(ZoneId.systemDefault()).toLocalDateTime()
    }.recoverCatching {
        LocalDateTime.parse(trimmed.take(19), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    }.recoverCatching {
        LocalDate.parse(trimmed.take(10)).atStartOfDay()
    }.getOrNull()
}

internal fun formatTimeDot(iso: String?): String {
    val dt = parseLocalDateTime(iso) ?: return "-"
    return "%02d.%02d".format(dt.hour, dt.minute)
}

internal fun formatRelativeDateTime(iso: String?, today: LocalDate): String {
    val dt = parseLocalDateTime(iso) ?: return "-"
    val dateLabel = if (dt.toLocalDate() == today) "Hari ini" else formatDateShort(dt.toLocalDate())
    return "$dateLabel, ${"%02d.%02d".format(dt.hour, dt.minute)}"
}

internal fun formatDurationId(startIso: String, endIso: String?): String {
    val start = parseLocalDateTime(startIso) ?: return "-"
    val end = parseLocalDateTime(endIso) ?: LocalDateTime.now()
    val minutes = ChronoUnit.MINUTES.between(start, end).coerceAtLeast(0L)
    val hours = minutes / 60L
    val rem = minutes % 60L
    return buildString {
        if (hours > 0L) append("$hours jam")
        if (hours > 0L && rem > 0L) append(" ")
        if (rem > 0L || hours == 0L) append("$rem menit")
    }
}

internal fun shiftShortNumber(session: CashSession): String {
    val num = session.sessionNumber.orEmpty()
    val parts = num.split('-')
    if (parts.size >= 3 && parts[2].isNotBlank()) return parts[2]
    val term = session.terminalCode?.takeIf(String::isNotBlank)
    return term ?: session.id.take(2).uppercase(Locale.ROOT)
}

internal fun CashSession.isOpenShift(): Boolean = status.equals("OPEN", ignoreCase = true)

internal fun CashSession.displayCashAmount(): Long =
    (if (isOpenShift()) (systemCash ?: openingCash) else (closingCash ?: systemCash ?: openingCash)).toLong()

internal fun CashSession.expectedCashAmount(): Long =
    (systemCash ?: (openingCash + totalCashSales + totalCashIn - totalExpenses - totalCashOutReversal)).toLong()

internal fun CashSession.differenceAmount(): Long {
    if (isOpenShift()) return 0L
    return difference?.toLong() ?: (displayCashAmount() - expectedCashAmount())
}

internal fun nameInitials(name: String?): String {
    val parts = name.orEmpty().trim().split(Regex("\\s+")).filter(String::isNotBlank)
    if (parts.isEmpty()) return "?"
    return parts.take(2).joinToString("") { it.first().uppercaseChar().toString() }
}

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
            ShiftStatusFilter.COCOK -> !session.isOpenShift() && session.differenceAmount() == 0L
        }
        val cashierMatch = filter.cashierUserId == null || session.userId == filter.cashierUserId
        val queryMatch = q.isEmpty() ||
            session.userName.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            session.sessionNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
            session.id.lowercase(Locale.ROOT).contains(q)
        statusMatch && cashierMatch && queryMatch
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
        val total = items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }.toLong()
        DayGroup(
            dateKey = date,
            label = formatDayHeading(date, today),
            trailingLabel = formatRupiahFull(total),
            items = items,
        )
    }
}

internal fun availableExpenseCategories(expenses: List<CashExpense>): List<String> {
    val extras = expenses.mapNotNull { it.category?.trim()?.takeIf(String::isNotEmpty) }
        .filter { cat -> DEFAULT_EXPENSE_CATEGORIES.none { it.equals(cat, ignoreCase = true) } }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sorted()
    return DEFAULT_EXPENSE_CATEGORIES + extras
}

internal fun shiftStatusBadge(session: CashSession): Triple<String, Boolean, ShiftStatusTone> = when {
    session.isOpenShift() -> Triple("Buka", true, ShiftStatusTone.OK)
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
