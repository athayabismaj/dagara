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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.ui.quotations.ALL_QUOTATION_STATUSES
import id.dagara.app.ui.quotations.QuotationsUiState
import id.dagara.app.ui.components.HistoryDatePickerDialog
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val QUOTATION_FILTER_TABLET_BREAKPOINT = 840.dp
private val QuotationWibZone = ZoneId.of("Asia/Jakarta")
private val QuotationSentColor = Color(0xFF1D4ED8)
private val QuotationSentDotColor = Color(0xFF3B82F6)
private val QuotationOverdueDotColor = Color(0xFFE11D48)

internal enum class QuotationSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST_AMOUNT("Terbesar")
}

@Immutable
internal data class OwnerQuotationFilterDraftState(
    val preset: String = "Semua",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val statusFilter: String = ALL_QUOTATION_STATUSES,
    val sortOrder: QuotationSortOrder = QuotationSortOrder.NEWEST
)

@Immutable
internal data class OwnerQuotationSummaryUiState(
    val totalAmount: BigDecimal = BigDecimal.ZERO,
    val totalDocuments: Long = 0L,
    val activeCount: Int = 0,
    val convertedCount: Int = 0
)

@Immutable
internal data class OwnerQuotationRowStyle(
    val statusLabel: String,
    val textColor: Color,
    val dotColor: Color,
    val iconTint: Color,
    val isOverdue: Boolean
)

@Immutable
internal data class OwnerQuotationEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

internal fun isQuotationExpiredWib(
    validUntilIso: String?,
    status: QuotationStatus,
    today: LocalDate = LocalDate.now(QuotationWibZone)
): Boolean {
    if (status == QuotationStatus.CONVERTED || status == QuotationStatus.CANCELLED) return false
    if (validUntilIso.isNullOrBlank()) return false
    val expiryDate = runCatching {
        OffsetDateTime.parse(validUntilIso).atZoneSameInstant(QuotationWibZone).toLocalDate()
    }.recoverCatching {
        Instant.parse(validUntilIso).atZone(QuotationWibZone).toLocalDate()
    }.recoverCatching {
        LocalDate.parse(validUntilIso.take(10))
    }.getOrNull() ?: return false
    return today.isAfter(expiryDate)
}

internal fun resolveOwnerQuotationRowStyle(
    status: QuotationStatus,
    validUntilIso: String?,
    today: LocalDate = LocalDate.now(QuotationWibZone)
): OwnerQuotationRowStyle {
    val isOverdue = isQuotationExpiredWib(validUntilIso, status, today)
    return when {
        isOverdue -> OwnerQuotationRowStyle(
            statusLabel = "${status.displayLabel} \u00B7 Kadaluarsa",
            textColor = FieldErrorColor,
            dotColor = QuotationOverdueDotColor,
            iconTint = FieldErrorColor,
            isOverdue = true
        )
        status == QuotationStatus.DRAFT -> OwnerQuotationRowStyle(
            statusLabel = status.displayLabel,
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            iconTint = Brand,
            isOverdue = false
        )
        status == QuotationStatus.SENT -> OwnerQuotationRowStyle(
            statusLabel = status.displayLabel,
            textColor = QuotationSentColor,
            dotColor = QuotationSentDotColor,
            iconTint = Brand,
            isOverdue = false
        )
        status == QuotationStatus.CONVERTED -> OwnerQuotationRowStyle(
            statusLabel = status.displayLabel,
            textColor = Brand,
            dotColor = OwnerHistoryLunasDotColor,
            iconTint = Brand,
            isOverdue = false
        )
        else -> OwnerQuotationRowStyle(
            statusLabel = status.displayLabel,
            textColor = Muted,
            dotColor = OwnerHistoryVoidedDotColor,
            iconTint = Muted,
            isOverdue = false
        )
    }
}

internal fun sortQuotations(
    quotations: List<QuotationSummary>,
    sortOrder: QuotationSortOrder
): List<QuotationSummary> = when (sortOrder) {
    QuotationSortOrder.NEWEST -> quotations.sortedWith(
        compareByDescending<QuotationSummary> { parseQuotationEpochMillis(it.createdAt) }
            .thenByDescending { it.quotationNumber }
    )
    QuotationSortOrder.OLDEST -> quotations.sortedWith(
        compareBy<QuotationSummary> { parseQuotationEpochMillis(it.createdAt) }
            .thenBy { it.quotationNumber }
    )
    QuotationSortOrder.HIGHEST_AMOUNT -> quotations.sortedWith(
        compareByDescending<QuotationSummary> { it.total }
            .thenByDescending { parseQuotationEpochMillis(it.createdAt) }
    )
}

internal fun computeOwnerQuotationSummary(
    displayedQuotations: List<QuotationSummary>,
    totalFromServer: Long
): OwnerQuotationSummaryUiState {
    val totalAmount = displayedQuotations
        .filterNot { it.status == QuotationStatus.CANCELLED }
        .fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.total.coerceAtLeast(BigDecimal.ZERO))
        }
    val activeCount = displayedQuotations.count {
        it.status == QuotationStatus.DRAFT || it.status == QuotationStatus.SENT
    }
    val convertedCount = displayedQuotations.count {
        it.status == QuotationStatus.CONVERTED
    }
    val totalDocs = if (displayedQuotations.isEmpty()) {
        0L
    } else {
        maxOf(totalFromServer, displayedQuotations.size.toLong())
    }
    return OwnerQuotationSummaryUiState(
        totalAmount = totalAmount,
        totalDocuments = totalDocs,
        activeCount = activeCount,
        convertedCount = convertedCount
    )
}

internal fun ownerQuotationPeriodPillLabel(
    preset: String,
    startDate: LocalDate?,
    endDate: LocalDate?
): String = when {
    preset.equals("Semua", ignoreCase = true) -> "Semua"
    preset.equals("Hari ini", ignoreCase = true) || preset.equals("Hari", ignoreCase = true) -> "Hari ini"
    preset.equals("Minggu ini", ignoreCase = true) || preset.equals("Minggu", ignoreCase = true) -> "Minggu ini"
    preset.equals("Bulan ini", ignoreCase = true) || preset.equals("Bulan", ignoreCase = true) -> "Bulan ini"
    startDate != null && endDate != null -> {
        if (startDate == endDate) {
            formatQuotationShortDate(startDate)
        } else {
            "${formatQuotationShortDate(startDate)} \u2013 ${formatQuotationShortDate(endDate)}"
        }
    }
    else -> "Kustom"
}

internal fun ownerQuotationPanelTitle(
    preset: String,
    startDate: LocalDate?,
    endDate: LocalDate?,
    statusFilter: String
): String {
    val parts = buildList {
        add(ownerQuotationPeriodPillLabel(preset, startDate, endDate))
        when (statusFilter) {
            QuotationStatus.DRAFT.name -> add("Draft")
            QuotationStatus.SENT.name -> add("Terkirim")
            QuotationStatus.CONVERTED.name -> add("Jadi transaksi")
            QuotationStatus.CANCELLED.name -> add("Dibatalkan")
        }
    }
    return parts.joinToString(separator = " \u00B7 ")
}

internal fun ownerQuotationEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerQuotationEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerQuotationEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nomor RAB atau nama pelanggan, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerQuotationEmptySpec(
            title = "Penawaran tidak ditemukan",
            description = "Tidak ada dokumen penawaran RAB yang cocok dengan filter periode atau status saat ini.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = "Reset filter"
        )
        else -> OwnerQuotationEmptySpec(
            title = "Belum ada penawaran RAB",
            description = "Buat penawaran harga resmi dari keranjang kasir dengan memilih Simpan RAB.",
            icon = OwnerIcons.DocumentReport,
            actionLabel = ""
        )
    }
}

private fun formatQuotationShortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID")))

private fun parseQuotationEpochMillis(raw: String): Long {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return 0L
    return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(trimmed).atZone(QuotationWibZone).toInstant().toEpochMilli()
        }.getOrNull()
        ?: 0L
}

@Composable
internal fun OwnerPenawaranFilterModal(
    state: QuotationsUiState,
    selectedSort: QuotationSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        status: String,
        preset: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
        sort: QuotationSortOrder
    ) -> Unit
) {
    val today = remember { LocalDate.now(QuotationWibZone) }
    var draft by remember(
        state.selectedPeriodPreset,
        state.startDate,
        state.endDate,
        state.selectedStatus,
        selectedSort
    ) {
        mutableStateOf(
            OwnerQuotationFilterDraftState(
                preset = state.selectedPeriodPreset,
                startDate = state.startDate,
                endDate = state.endDate,
                statusFilter = state.selectedStatus,
                sortOrder = selectedSort
            )
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= QUOTATION_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter penawaran",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "quotation-filter-sheet",
            closeTestTag = "quotation-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    resetTestTag = "quotation-filter-reset",
                    applyTestTag = "quotation-filter-apply",
                    onReset = {
                        draft = OwnerQuotationFilterDraftState(
                            preset = "Semua",
                            startDate = null,
                            endDate = null,
                            statusFilter = ALL_QUOTATION_STATUSES,
                            sortOrder = QuotationSortOrder.NEWEST
                        )
                    },
                    onApply = {
                        val startOut = if (draft.preset == "Semua") null else draft.startDate
                        val endOut = if (draft.preset == "Semua") null else draft.endDate
                        onApplyFilter(
                            draft.statusFilter,
                            draft.preset,
                            startOut,
                            endOut,
                            draft.sortOrder
                        )
                    }
                )
            }
        ) {
            OwnerQuotationFilterFormBody(
                draft = draft,
                isTablet = isTablet,
                today = today,
                onDraftChange = { draft = it },
                onOpenDatePicker = { showDatePicker = true }
            )
        }
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = (draft.startDate ?: today).toString(),
            initialMode = when (draft.preset) {
                "Bulan ini", "Bulan" -> "Bulan"
                "Minggu ini", "Minggu" -> "Minggu"
                else -> "Hari"
            },
            onDismiss = { showDatePicker = false },
            onConfirmRange = { newStartStr, newEndStr, _ ->
                draft = draft.copy(
                    preset = "Kustom",
                    startDate = runCatching { LocalDate.parse(newStartStr) }.getOrNull(),
                    endDate = runCatching { LocalDate.parse(newEndStr) }.getOrNull()
                )
                showDatePicker = false
            },
            onConfirm = { singleDateStr ->
                val date = runCatching { LocalDate.parse(singleDateStr) }.getOrNull()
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

@Composable
private fun OwnerQuotationFilterFormBody(
    draft: OwnerQuotationFilterDraftState,
    isTablet: Boolean,
    today: LocalDate,
    onDraftChange: (OwnerQuotationFilterDraftState) -> Unit,
    onOpenDatePicker: () -> Unit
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
        options = listOf(
            SalesFilterChipOption(
                id = "Semua",
                label = "Semua",
                selected = draft.preset.equals("Semua", ignoreCase = true),
                testTag = "quotation-filter-period-Semua",
                onClick = {
                    onDraftChange(draft.copy(preset = "Semua", startDate = null, endDate = null))
                }
            ),
            SalesFilterChipOption(
                id = "Hari ini",
                label = "Hari ini",
                selected = draft.preset.equals("Hari ini", ignoreCase = true),
                testTag = "quotation-filter-period-Hari ini",
                onClick = {
                    onDraftChange(draft.copy(preset = "Hari ini", startDate = today, endDate = today))
                }
            ),
            SalesFilterChipOption(
                id = "Minggu ini",
                label = "Minggu ini",
                selected = draft.preset.equals("Minggu ini", ignoreCase = true),
                testTag = "quotation-filter-period-Minggu ini",
                onClick = {
                    onDraftChange(
                        draft.copy(
                            preset = "Minggu ini",
                            startDate = today.with(DayOfWeek.MONDAY),
                            endDate = today.with(DayOfWeek.SUNDAY)
                        )
                    )
                }
            ),
            SalesFilterChipOption(
                id = "Bulan ini",
                label = "Bulan ini",
                selected = draft.preset.equals("Bulan ini", ignoreCase = true),
                testTag = "quotation-filter-period-Bulan ini",
                onClick = {
                    onDraftChange(
                        draft.copy(
                            preset = "Bulan ini",
                            startDate = today.withDayOfMonth(1),
                            endDate = today.withDayOfMonth(today.lengthOfMonth())
                        )
                    )
                }
            ),
            SalesFilterChipOption(
                id = "Kustom",
                label = customDateLabel,
                selected = isCustomDate,
                span = 2,
                icon = OwnerIcons.CalendarRange,
                testTag = "quotation-filter-custom-date-btn",
                onClick = onOpenDatePicker
            )
        )
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Status dokumen",
        columns = 2,
        options = listOf(
            SalesFilterChipOption(
                id = ALL_QUOTATION_STATUSES,
                label = "Semua status",
                selected = draft.statusFilter == ALL_QUOTATION_STATUSES,
                testTag = "quotation-filter-option-$ALL_QUOTATION_STATUSES",
                onClick = { onDraftChange(draft.copy(statusFilter = ALL_QUOTATION_STATUSES)) }
            ),
            SalesFilterChipOption(
                id = QuotationStatus.DRAFT.name,
                label = "Draft",
                selected = draft.statusFilter == QuotationStatus.DRAFT.name,
                testTag = "quotation-filter-option-${QuotationStatus.DRAFT.name}",
                onClick = { onDraftChange(draft.copy(statusFilter = QuotationStatus.DRAFT.name)) }
            ),
            SalesFilterChipOption(
                id = QuotationStatus.SENT.name,
                label = "Terkirim",
                selected = draft.statusFilter == QuotationStatus.SENT.name,
                testTag = "quotation-filter-option-${QuotationStatus.SENT.name}",
                onClick = { onDraftChange(draft.copy(statusFilter = QuotationStatus.SENT.name)) }
            ),
            SalesFilterChipOption(
                id = QuotationStatus.CONVERTED.name,
                label = "Jadi transaksi",
                selected = draft.statusFilter == QuotationStatus.CONVERTED.name,
                testTag = "quotation-filter-option-${QuotationStatus.CONVERTED.name}",
                onClick = { onDraftChange(draft.copy(statusFilter = QuotationStatus.CONVERTED.name)) }
            ),
            SalesFilterChipOption(
                id = QuotationStatus.CANCELLED.name,
                label = "Dibatalkan",
                selected = draft.statusFilter == QuotationStatus.CANCELLED.name,
                span = 2,
                testTag = "quotation-filter-option-${QuotationStatus.CANCELLED.name}",
                onClick = { onDraftChange(draft.copy(statusFilter = QuotationStatus.CANCELLED.name)) }
            )
        )
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Urutkan",
        columns = 3,
        options = QuotationSortOrder.entries.map { order ->
            SalesFilterChipOption(
                id = order.name,
                label = order.label,
                selected = draft.sortOrder == order,
                testTag = "quotation-filter-sort-${order.name}",
                onClick = { onDraftChange(draft.copy(sortOrder = order)) }
            )
        }
    )
}

@Preview(
    name = "Filter Penawaran RAB - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenawaranFilterModalPhonePreview() {
    TbterminalappTheme {
        OwnerPenawaranFilterModal(
            state = QuotationsUiState(
                selectedPeriodPreset = "Minggu ini",
                selectedStatus = QuotationStatus.SENT.name
            ),
            selectedSort = QuotationSortOrder.NEWEST,
            onDismiss = {},
            onApplyFilter = { _, _, _, _, _ -> }
        )
    }
}
