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
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.cashhistory.CashSessionHistoryUiState
import id.dagara.app.ui.components.HistoryDatePickerDialog
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val SESSION_FILTER_TABLET_BREAKPOINT = 840.dp
private val SessionFilterWibZone = ZoneId.of("Asia/Jakarta")
internal const val ALL_SESSION_CASHIERS = "Semua kasir"

internal enum class CashSessionSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST_CASH("Kas terbesar"),
    LARGEST_DIFF("Selisih terbesar")
}

@Immutable
internal data class OwnerKasHarianFilterDraftState(
    val preset: String = "Hari ini",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val statusFilter: String = "Semua",
    val cashierFilter: String = ALL_SESSION_CASHIERS,
    val sortOrder: CashSessionSortOrder = CashSessionSortOrder.NEWEST
)

internal fun normalizeSessionStatusFilter(rawStatus: String): String = when (rawStatus.trim().uppercase(Locale.ROOT)) {
    "OPEN", "TERBUKA", "SESI AKTIF", "AKTIF", "MASIH BUKA" -> "OPEN"
    "CLOSED", "DITUTUP", "SESI SELESAI", "SELESAI", "SUDAH TUTUP" -> "CLOSED"
    else -> "Semua"
}

internal fun CashSessionHistoryUiState.toOwnerSessionFilterDraft(
    cashierFilter: String,
    sortOrder: CashSessionSortOrder,
    today: LocalDate = LocalDate.now(SessionFilterWibZone)
): OwnerKasHarianFilterDraftState {
    val activePreset = normalizeExpensePreset(selectedPreset, startDate, endDate)
    val start = if (activePreset == "Semua") {
        null
    } else {
        (startDate ?: selectedDate)?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
    }
    val end = if (activePreset == "Semua") {
        null
    } else {
        (endDate ?: selectedDate)?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start ?: today
    }
    return OwnerKasHarianFilterDraftState(
        preset = activePreset,
        startDate = start,
        endDate = end,
        statusFilter = normalizeSessionStatusFilter(statusFilter),
        cashierFilter = cashierFilter,
        sortOrder = sortOrder
    )
}

internal fun resolveSessionCashierLabel(session: CashSession): String {
    val name = session.userName?.trim().orEmpty()
    if (name.isNotEmpty()) return name
    val shortId = session.userId.trim().take(8)
    return if (shortId.isNotEmpty()) "Kasir $shortId" else "Kasir"
}

internal fun resolveSessionStatusText(status: String): String = when (status.trim().uppercase(Locale.ROOT)) {
    "OPEN" -> "Masih buka"
    "CLOSED" -> "Sudah tutup"
    else -> status.ifBlank { "-" }
}

internal fun filterAndSortOwnerCashSessions(
    sessions: List<CashSession>,
    searchQuery: String,
    statusFilter: String,
    cashierFilter: String,
    sortOrder: CashSessionSortOrder
): List<CashSession> {
    val normalizedStatus = normalizeSessionStatusFilter(statusFilter)
    val trimmedQuery = searchQuery.trim()
    val filtered = sessions
        .asSequence()
        .filter { session ->
            normalizedStatus == "Semua" || session.status.equals(normalizedStatus, ignoreCase = true)
        }
        .filter { session ->
            cashierFilter == ALL_SESSION_CASHIERS ||
                resolveSessionCashierLabel(session).equals(cashierFilter, ignoreCase = true)
        }
        .filter { session ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                val shortCode = formatShortSessionCode(session.id)
                val statusLabel = resolveSessionStatusText(session.status)
                resolveSessionCashierLabel(session).contains(trimmedQuery, ignoreCase = true) ||
                    session.userId.contains(trimmedQuery, ignoreCase = true) ||
                    session.id.contains(trimmedQuery, ignoreCase = true) ||
                    shortCode.contains(trimmedQuery, ignoreCase = true) ||
                    statusLabel.contains(trimmedQuery, ignoreCase = true) ||
                    session.notes.orEmpty().contains(trimmedQuery, ignoreCase = true)
            }
        }
        .toList()

    return when (sortOrder) {
        CashSessionSortOrder.NEWEST -> filtered.sortedWith(
            compareByDescending<CashSession> { parseSessionEpochMillis(it.openedAt) }
                .thenBy { resolveSessionCashierLabel(it).lowercase(Locale.ROOT) }
        )
        CashSessionSortOrder.OLDEST -> filtered.sortedWith(
            compareBy<CashSession> { parseSessionEpochMillis(it.openedAt) }
                .thenBy { resolveSessionCashierLabel(it).lowercase(Locale.ROOT) }
        )
        CashSessionSortOrder.HIGHEST_CASH -> filtered.sortedWith(
            compareByDescending<CashSession> { it.systemCash ?: it.openingCash }
                .thenByDescending { parseSessionEpochMillis(it.openedAt) }
        )
        CashSessionSortOrder.LARGEST_DIFF -> filtered.sortedWith(
            compareByDescending<CashSession> { (it.difference ?: BigDecimal.ZERO).abs() }
                .thenByDescending { parseSessionEpochMillis(it.openedAt) }
        )
    }
}

private fun parseSessionEpochMillis(raw: String): Long {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return 0L
    return runCatching { Instant.parse(trimmed).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(trimmed).atZone(SessionFilterWibZone).toInstant().toEpochMilli() }
        .recoverCatching { LocalDate.parse(trimmed.take(10)).atStartOfDay(SessionFilterWibZone).toInstant().toEpochMilli() }
        .getOrDefault(0L)
}

@Composable
internal fun OwnerKasHarianFilterModal(
    state: CashSessionHistoryUiState,
    availableCashiers: List<String>,
    selectedCashier: String,
    selectedSort: CashSessionSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        status: String,
        preset: String,
        startDate: String?,
        endDate: String?,
        cashierFilter: String,
        sortOrder: CashSessionSortOrder
    ) -> Unit
) {
    val today = remember { LocalDate.now(SessionFilterWibZone) }
    var draft by remember(
        state.selectedPreset,
        state.startDate,
        state.endDate,
        state.statusFilter,
        selectedCashier,
        selectedSort
    ) {
        mutableStateOf(
            state.toOwnerSessionFilterDraft(
                cashierFilter = selectedCashier,
                sortOrder = selectedSort,
                today = today
            )
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= SESSION_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter kas harian",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "cash-session-filter-modal",
            closeTestTag = "cash-session-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        draft = OwnerKasHarianFilterDraftState(
                            preset = "Hari ini",
                            startDate = today,
                            endDate = today,
                            statusFilter = "Semua",
                            cashierFilter = ALL_SESSION_CASHIERS,
                            sortOrder = CashSessionSortOrder.NEWEST
                        )
                    },
                    onApply = {
                        val isAll = draft.preset.equals("Semua", ignoreCase = true)
                        onApplyFilter(
                            draft.statusFilter,
                            draft.preset,
                            if (isAll) null else (draft.startDate ?: today).toString(),
                            if (isAll) null else (draft.endDate ?: draft.startDate ?: today).toString(),
                            draft.cashierFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "cash-session-filter-reset",
                    applyTestTag = "cash-session-filter-apply"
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
                        testTag = "cash-session-filter-period-all",
                        onClick = {
                            draft = draft.copy(preset = "Semua", startDate = null, endDate = null)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Hari ini",
                        label = "Hari ini",
                        selected = draft.preset.equals("Hari ini", ignoreCase = true),
                        testTag = "cash-session-filter-period-today",
                        onClick = {
                            draft = draft.copy(preset = "Hari ini", startDate = today, endDate = today)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Minggu ini",
                        label = "Minggu ini",
                        selected = draft.preset.equals("Minggu ini", ignoreCase = true),
                        testTag = "cash-session-filter-period-week",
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
                        testTag = "cash-session-filter-period-month",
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
                        testTag = "cash-session-filter-period-custom",
                        onClick = { showDatePicker = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Status sesi",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = "Semua",
                        label = "Semua",
                        selected = draft.statusFilter == "Semua",
                        span = 2,
                        testTag = "cash-session-filter-status-all",
                        onClick = { draft = draft.copy(statusFilter = "Semua") }
                    ),
                    SalesFilterChipOption(
                        id = "OPEN",
                        label = "Masih buka",
                        selected = draft.statusFilter == "OPEN",
                        testTag = "cash-session-filter-status-open",
                        onClick = { draft = draft.copy(statusFilter = "OPEN") }
                    ),
                    SalesFilterChipOption(
                        id = "CLOSED",
                        label = "Sudah tutup",
                        selected = draft.statusFilter == "CLOSED",
                        testTag = "cash-session-filter-status-closed",
                        onClick = { draft = draft.copy(statusFilter = "CLOSED") }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = CashSessionSortOrder.entries.map { order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        testTag = "cash-session-filter-sort-${order.name.lowercase(Locale.ROOT)}",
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
                            testTag = if (cashier == ALL_SESSION_CASHIERS) {
                                "cash-session-filter-cashier-all"
                            } else {
                                "cash-session-filter-cashier-$cashier"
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
