package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CashExpense
import id.dagara.app.ui.cashexpenses.CashExpenseHistoryUiState
import id.dagara.app.ui.components.HistoryDatePickerDialog
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val EXPENSE_FILTER_TABLET_BREAKPOINT = 840.dp
private val ExpenseFilterWibZone = ZoneId.of("Asia/Jakarta")
internal const val ALL_EXPENSE_CASHIERS = "Semua kasir"

internal enum class CashExpenseSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST_AMOUNT("Nominal terbesar"),
    CASHIER_ASC("Kasir A\u2013Z")
}

@Immutable
internal data class OwnerPengeluaranKasFilterDraftState(
    val preset: String = "Hari ini",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val cashierFilter: String = ALL_EXPENSE_CASHIERS,
    val sortOrder: CashExpenseSortOrder = CashExpenseSortOrder.NEWEST
)

internal fun CashExpenseHistoryUiState.toOwnerExpenseFilterDraft(
    cashierFilter: String,
    sortOrder: CashExpenseSortOrder,
    today: LocalDate = LocalDate.now(ExpenseFilterWibZone)
): OwnerPengeluaranKasFilterDraftState {
    val activePreset = normalizeExpensePreset(selectedPreset, startDate, endDate)
    val start = if (activePreset == "Semua") {
        null
    } else {
        startDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
    }
    val end = if (activePreset == "Semua") {
        null
    } else {
        endDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start ?: today
    }
    return OwnerPengeluaranKasFilterDraftState(
        preset = activePreset,
        startDate = start,
        endDate = end,
        cashierFilter = cashierFilter,
        sortOrder = sortOrder
    )
}

internal fun normalizeExpensePreset(
    rawPreset: String?,
    startDate: String?,
    endDate: String?
): String = when {
    rawPreset.equals("Semua", ignoreCase = true) || (startDate == null && endDate == null) -> "Semua"
    rawPreset.equals("Hari ini", ignoreCase = true) || rawPreset.equals("Hari", ignoreCase = true) -> "Hari ini"
    rawPreset.equals("Minggu ini", ignoreCase = true) || rawPreset.equals("Minggu", ignoreCase = true) -> "Minggu ini"
    rawPreset.equals("Bulan ini", ignoreCase = true) || rawPreset.equals("Bulan", ignoreCase = true) -> "Bulan ini"
    else -> "Kustom"
}

internal fun filterAndSortOwnerCashExpenses(
    expenses: List<CashExpense>,
    searchQuery: String,
    cashierFilter: String,
    sortOrder: CashExpenseSortOrder
): List<CashExpense> {
    val trimmedQuery = searchQuery.trim()
    val filtered = expenses
        .asSequence()
        .filter { expense ->
            if (cashierFilter == ALL_EXPENSE_CASHIERS) {
                true
            } else {
                resolveExpenseCashierLabel(expense).equals(cashierFilter, ignoreCase = true)
            }
        }
        .filter { expense ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                expense.description.contains(trimmedQuery, ignoreCase = true) ||
                    resolveExpenseCashierLabel(expense).contains(trimmedQuery, ignoreCase = true) ||
                    expense.sessionId.contains(trimmedQuery, ignoreCase = true) ||
                    expense.id.contains(trimmedQuery, ignoreCase = true)
            }
        }
        .toList()

    return when (sortOrder) {
        CashExpenseSortOrder.NEWEST -> filtered.sortedWith(
            compareByDescending<CashExpense> { parseExpenseEpochMillis(it.createdAt) }
                .thenBy { it.description.lowercase(Locale.ROOT) }
        )
        CashExpenseSortOrder.OLDEST -> filtered.sortedWith(
            compareBy<CashExpense> { parseExpenseEpochMillis(it.createdAt) }
                .thenBy { it.description.lowercase(Locale.ROOT) }
        )
        CashExpenseSortOrder.HIGHEST_AMOUNT -> filtered.sortedWith(
            compareByDescending<CashExpense> { it.amount }
                .thenByDescending { parseExpenseEpochMillis(it.createdAt) }
        )
        CashExpenseSortOrder.CASHIER_ASC -> filtered.sortedWith(
            compareBy<CashExpense> { resolveExpenseCashierLabel(it).lowercase(Locale.ROOT) }
                .thenByDescending { parseExpenseEpochMillis(it.createdAt) }
        )
    }
}

internal fun resolveExpenseCashierLabel(expense: CashExpense): String {
    val name = expense.userName?.trim().orEmpty()
    if (name.isNotEmpty()) return name
    val shortId = expense.userId.trim().take(8)
    return if (shortId.isNotEmpty()) "Kasir $shortId" else "Kasir"
}

private fun parseExpenseEpochMillis(raw: String): Long {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return 0L
    return runCatching { Instant.parse(trimmed).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(trimmed).atZone(ExpenseFilterWibZone).toInstant().toEpochMilli() }
        .recoverCatching { LocalDate.parse(trimmed.take(10)).atStartOfDay(ExpenseFilterWibZone).toInstant().toEpochMilli() }
        .getOrDefault(0L)
}

@Composable
internal fun OwnerPengeluaranKasFilterModal(
    state: CashExpenseHistoryUiState,
    availableCashiers: List<String>,
    selectedCashier: String,
    selectedSort: CashExpenseSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        preset: String,
        startDate: String?,
        endDate: String?,
        cashierFilter: String,
        sortOrder: CashExpenseSortOrder
    ) -> Unit
) {
    val today = remember { LocalDate.now(ExpenseFilterWibZone) }
    var draft by remember(
        state.selectedPreset,
        state.startDate,
        state.endDate,
        selectedCashier,
        selectedSort
    ) {
        mutableStateOf(
            state.toOwnerExpenseFilterDraft(
                cashierFilter = selectedCashier,
                sortOrder = selectedSort,
                today = today
            )
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= EXPENSE_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter pengeluaran kas",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "expense-filter-modal",
            closeTestTag = "expense-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        draft = OwnerPengeluaranKasFilterDraftState(
                            preset = "Hari ini",
                            startDate = today,
                            endDate = today,
                            cashierFilter = ALL_EXPENSE_CASHIERS,
                            sortOrder = CashExpenseSortOrder.NEWEST
                        )
                    },
                    onApply = {
                        val isAll = draft.preset.equals("Semua", ignoreCase = true)
                        onApplyFilter(
                            draft.preset,
                            if (isAll) null else (draft.startDate ?: today).toString(),
                            if (isAll) null else (draft.endDate ?: draft.startDate ?: today).toString(),
                            draft.cashierFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "expense-filter-reset",
                    applyTestTag = "expense-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp
            val isCustomDate = draft.preset.equals("Kustom", ignoreCase = true)
            val customDateLabel = remember(isCustomDate, draft.startDate, draft.endDate) {
                if (isCustomDate) {
                    formatSalesFilterCustomDateLabel(draft.startDate, draft.endDate)
                } else {
                    "Pilih tanggal"
                }
            }

            FilterSection(
                label = "Periode",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = "Semua",
                        label = "Semua",
                        selected = draft.preset.equals("Semua", ignoreCase = true),
                        testTag = "expense-filter-period-all",
                        onClick = {
                            draft = draft.copy(preset = "Semua", startDate = null, endDate = null)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Hari ini",
                        label = "Hari ini",
                        selected = draft.preset.equals("Hari ini", ignoreCase = true),
                        testTag = "expense-filter-period-today",
                        onClick = {
                            draft = draft.copy(preset = "Hari ini", startDate = today, endDate = today)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Minggu ini",
                        label = "Minggu ini",
                        selected = draft.preset.equals("Minggu ini", ignoreCase = true),
                        testTag = "expense-filter-period-week",
                        onClick = {
                            draft = draft.copy(
                                preset = "Minggu ini",
                                startDate = today.with(DayOfWeek.MONDAY),
                                endDate = today.with(DayOfWeek.SUNDAY)
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Bulan ini",
                        label = "Bulan ini",
                        selected = draft.preset.equals("Bulan ini", ignoreCase = true),
                        testTag = "expense-filter-period-month",
                        onClick = {
                            draft = draft.copy(
                                preset = "Bulan ini",
                                startDate = today.withDayOfMonth(1),
                                endDate = today.withDayOfMonth(today.lengthOfMonth())
                            )
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Kustom",
                        label = customDateLabel,
                        selected = isCustomDate,
                        span = 2,
                        icon = OwnerIcons.CalendarRange,
                        testTag = "expense-filter-period-custom",
                        onClick = { showDatePicker = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = CashExpenseSortOrder.entries.map { order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        testTag = "expense-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )

            if (availableCashiers.size > 1) {
                Spacer(modifier = Modifier.height(sectionSpacing))

                FilterSection(
                    label = "Kasir",
                    columns = 2,
                    options = availableCashiers.map { cashier ->
                        SalesFilterChipOption(
                            id = cashier,
                            label = cashier,
                            selected = draft.cashierFilter == cashier,
                            testTag = if (cashier == ALL_EXPENSE_CASHIERS) {
                                "expense-filter-cashier-all"
                            } else {
                                "expense-filter-cashier-$cashier"
                            },
                            onClick = { draft = draft.copy(cashierFilter = cashier) }
                        )
                    }
                )
            }
        }
    }

    if (showDatePicker) {
        val initialIso = (draft.startDate ?: today).toString()
        val activeMode = when (draft.preset) {
            "Bulan ini" -> "Bulan"
            "Minggu ini" -> "Minggu"
            else -> "Hari"
        }
        HistoryDatePickerDialog(
            currentDate = initialIso,
            initialMode = activeMode,
            onDismiss = { showDatePicker = false },
            onConfirmRange = { startIso, endIso, _ ->
                draft = draft.copy(
                    preset = "Kustom",
                    startDate = LocalDate.parse(startIso),
                    endDate = LocalDate.parse(endIso)
                )
                showDatePicker = false
            },
            onConfirm = { singleIso ->
                val date = LocalDate.parse(singleIso)
                draft = draft.copy(
                    preset = "Kustom",
                    startDate = date,
                    endDate = date
                )
                showDatePicker = false
            }
        )
    }
}
