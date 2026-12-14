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
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.components.HistoryDatePickerDialog
import id.dagara.app.ui.receivablepayments.ReceivablePaymentHistoryUiState
import id.dagara.app.ui.receivablepayments.ReceivablePaymentMethodFilter
import id.dagara.app.ui.receivablepayments.ReceivablePaymentStatusFilter
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberInk
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val PAYMENT_FILTER_TABLET_BREAKPOINT = 840.dp
private val PaymentFilterWibZone = ZoneId.of("Asia/Jakarta")
internal const val ALL_PAYMENT_RECEIVERS = "Semua penerima"
private val PaymentReversalDotColor = Color(0xFFE11D48)

internal enum class PembayaranPiutangSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST_AMOUNT("Nominal terbesar"),
    CUSTOMER_NAME_ASC("Pelanggan (A\u2013Z)")
}

@Immutable
internal data class OwnerPembayaranPiutangFilterDraftState(
    val preset: String = "Semua",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val methodFilter: ReceivablePaymentMethodFilter = ReceivablePaymentMethodFilter.All,
    val statusFilter: ReceivablePaymentStatusFilter = ReceivablePaymentStatusFilter.All,
    val receiverFilter: String = ALL_PAYMENT_RECEIVERS,
    val sortOrder: PembayaranPiutangSortOrder = PembayaranPiutangSortOrder.NEWEST
)

@Immutable
internal data class PaymentRowStatusSpec(
    val label: String,
    val textColor: Color,
    val dotColor: Color,
    val isReversalEntry: Boolean
)

internal fun normalizePaymentPeriodPreset(
    selectedPreset: String?,
    dateFrom: String,
    dateTo: String
): String {
    val trimmed = selectedPreset?.trim().orEmpty()
    if (trimmed.isNotEmpty()) {
        return when {
            trimmed.equals("Semua", ignoreCase = true) -> "Semua"
            trimmed.equals("Hari ini", ignoreCase = true) -> "Hari ini"
            trimmed.equals("Minggu ini", ignoreCase = true) -> "Minggu ini"
            trimmed.equals("Bulan ini", ignoreCase = true) -> "Bulan ini"
            else -> "Kustom"
        }
    }
    if (dateFrom.isBlank() && dateTo.isBlank()) return "Semua"
    return "Kustom"
}

internal fun ReceivablePaymentHistoryUiState.toOwnerPaymentFilterDraft(
    receiverFilter: String,
    sortOrder: PembayaranPiutangSortOrder,
    today: LocalDate = LocalDate.now(PaymentFilterWibZone)
): OwnerPembayaranPiutangFilterDraftState {
    val activePreset = normalizePaymentPeriodPreset(selectedPreset, dateFrom, dateTo)
    val start = if (activePreset == "Semua") {
        null
    } else {
        dateFrom.take(10).let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
    }
    val end = if (activePreset == "Semua") {
        null
    } else {
        dateTo.take(10).let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start ?: today
    }
    return OwnerPembayaranPiutangFilterDraftState(
        preset = activePreset,
        startDate = start,
        endDate = end,
        methodFilter = methodFilter,
        statusFilter = statusFilter,
        receiverFilter = receiverFilter,
        sortOrder = sortOrder
    )
}

internal fun resolvePaymentReceiverLabel(payment: ReceivablePaymentHistory): String {
    val name = payment.receivedByName.trim()
    if (name.isNotEmpty()) return name
    val shortId = payment.receivedBy.trim().take(8)
    return if (shortId.isNotEmpty()) "Petugas $shortId" else "Kasir"
}

internal fun formatPaymentMethodDisplay(rawMethod: String): String = when (rawMethod.trim().lowercase(Locale.ROOT)) {
    "tunai", "cash" -> "Tunai"
    "transfer", "bank_transfer" -> "Transfer"
    "qris" -> "QRIS"
    else -> rawMethod.trim().ifEmpty { "-" }
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
}

internal fun resolvePaymentRowStatusSpec(payment: ReceivablePaymentHistory): PaymentRowStatusSpec {
    if (payment.entryType.equals("REVERSAL", ignoreCase = true)) {
        return PaymentRowStatusSpec(
            label = "Reversal",
            textColor = FieldErrorColor,
            dotColor = PaymentReversalDotColor,
            isReversalEntry = true
        )
    }
    if (payment.isReversed) {
        return PaymentRowStatusSpec(
            label = "Dibatalkan",
            textColor = Muted,
            dotColor = OwnerHistoryVoidedDotColor,
            isReversalEntry = false
        )
    }
    return when (payment.receivableStatus.trim().uppercase(Locale.ROOT)) {
        "PAID", "LUNAS" -> PaymentRowStatusSpec(
            label = "Lunas",
            textColor = Brand,
            dotColor = OwnerHistoryLunasDotColor,
            isReversalEntry = false
        )
        "PARTIAL", "SEBAGIAN" -> PaymentRowStatusSpec(
            label = "Sebagian",
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            isReversalEntry = false
        )
        else -> PaymentRowStatusSpec(
            label = "Belum lunas",
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            isReversalEntry = false
        )
    }
}

internal fun filterAndSortOwnerReceivablePayments(
    payments: List<ReceivablePaymentHistory>,
    searchQuery: String,
    methodFilter: ReceivablePaymentMethodFilter,
    statusFilter: ReceivablePaymentStatusFilter,
    receiverFilter: String,
    sortOrder: PembayaranPiutangSortOrder
): List<ReceivablePaymentHistory> {
    val trimmedQuery = searchQuery.trim()
    val filtered = payments
        .asSequence()
        .filter { methodFilter.matches(it.method) }
        .filter { payment ->
            val apiStatus = statusFilter.apiValue
            apiStatus == null || payment.receivableStatus.equals(apiStatus, ignoreCase = true)
        }
        .filter { payment ->
            receiverFilter == ALL_PAYMENT_RECEIVERS ||
                resolvePaymentReceiverLabel(payment).equals(receiverFilter, ignoreCase = true)
        }
        .filter { payment ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                val statusLabel = resolvePaymentRowStatusSpec(payment).label
                val methodLabel = formatPaymentMethodDisplay(payment.method)
                payment.customerName.contains(trimmedQuery, ignoreCase = true) ||
                    payment.paymentNumber.contains(trimmedQuery, ignoreCase = true) ||
                    payment.receivableId.contains(trimmedQuery, ignoreCase = true) ||
                    payment.transactionId.orEmpty().contains(trimmedQuery, ignoreCase = true) ||
                    resolvePaymentReceiverLabel(payment).contains(trimmedQuery, ignoreCase = true) ||
                    payment.reference.orEmpty().contains(trimmedQuery, ignoreCase = true) ||
                    methodLabel.contains(trimmedQuery, ignoreCase = true) ||
                    statusLabel.contains(trimmedQuery, ignoreCase = true)
            }
        }
        .toList()

    return when (sortOrder) {
        PembayaranPiutangSortOrder.NEWEST -> filtered.sortedWith(
            compareByDescending<ReceivablePaymentHistory> { parsePaymentEpochMillis(it) }
                .thenByDescending { it.paymentNumber }
        )
        PembayaranPiutangSortOrder.OLDEST -> filtered.sortedWith(
            compareBy<ReceivablePaymentHistory> { parsePaymentEpochMillis(it) }
                .thenBy { it.paymentNumber }
        )
        PembayaranPiutangSortOrder.HIGHEST_AMOUNT -> filtered.sortedWith(
            compareByDescending<ReceivablePaymentHistory> { it.amount }
                .thenByDescending { parsePaymentEpochMillis(it) }
        )
        PembayaranPiutangSortOrder.CUSTOMER_NAME_ASC -> filtered.sortedWith(
            compareBy<ReceivablePaymentHistory> { it.customerName.lowercase(Locale.ROOT) }
                .thenByDescending { parsePaymentEpochMillis(it) }
        )
    }
}

private fun parsePaymentEpochMillis(payment: ReceivablePaymentHistory): Long {
    val raw = payment.paidAt.ifBlank { payment.paymentDate }.trim()
    if (raw.isEmpty()) return 0L
    return runCatching { Instant.parse(raw).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(raw).atZone(PaymentFilterWibZone).toInstant().toEpochMilli() }
        .recoverCatching { LocalDate.parse(raw.take(10)).atStartOfDay(PaymentFilterWibZone).toInstant().toEpochMilli() }
        .getOrDefault(0L)
}

@Composable
internal fun OwnerPembayaranPiutangFilterModal(
    state: ReceivablePaymentHistoryUiState,
    availableReceivers: List<String>,
    selectedReceiver: String,
    selectedSort: PembayaranPiutangSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        methodFilter: ReceivablePaymentMethodFilter,
        statusFilter: ReceivablePaymentStatusFilter,
        preset: String,
        dateFrom: String?,
        dateTo: String?,
        receiverFilter: String,
        sortOrder: PembayaranPiutangSortOrder
    ) -> Unit
) {
    val today = remember { LocalDate.now(PaymentFilterWibZone) }
    var draft by remember(
        state.selectedPreset,
        state.dateFrom,
        state.dateTo,
        state.methodFilter,
        state.statusFilter,
        selectedReceiver,
        selectedSort
    ) {
        mutableStateOf(
            state.toOwnerPaymentFilterDraft(
                receiverFilter = selectedReceiver,
                sortOrder = selectedSort,
                today = today
            )
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PAYMENT_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter pembayaran piutang",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "payment-history-filter-modal",
            closeTestTag = "payment-history-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        draft = OwnerPembayaranPiutangFilterDraftState(
                            preset = "Semua",
                            startDate = null,
                            endDate = null,
                            methodFilter = ReceivablePaymentMethodFilter.All,
                            statusFilter = ReceivablePaymentStatusFilter.All,
                            receiverFilter = ALL_PAYMENT_RECEIVERS,
                            sortOrder = PembayaranPiutangSortOrder.NEWEST
                        )
                    },
                    onApply = {
                        val isAll = draft.preset.equals("Semua", ignoreCase = true)
                        onApplyFilter(
                            draft.methodFilter,
                            draft.statusFilter,
                            draft.preset,
                            if (isAll) null else (draft.startDate ?: today).toString(),
                            if (isAll) null else (draft.endDate ?: draft.startDate ?: today).toString(),
                            draft.receiverFilter,
                            draft.sortOrder
                        )
                    },
                    resetTestTag = "payment-history-filter-reset",
                    applyTestTag = "payment-history-filter-apply"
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
                        testTag = "payment-history-filter-period-all",
                        onClick = {
                            draft = draft.copy(preset = "Semua", startDate = null, endDate = null)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Hari ini",
                        label = "Hari ini",
                        selected = draft.preset.equals("Hari ini", ignoreCase = true),
                        testTag = "payment-history-filter-period-today",
                        onClick = {
                            draft = draft.copy(preset = "Hari ini", startDate = today, endDate = today)
                        }
                    ),
                    SalesFilterChipOption(
                        id = "Minggu ini",
                        label = "Minggu ini",
                        selected = draft.preset.equals("Minggu ini", ignoreCase = true),
                        testTag = "payment-history-filter-period-week",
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
                        testTag = "payment-history-filter-period-month",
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
                        testTag = "payment-history-filter-period-custom",
                        onClick = { showDatePicker = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Metode pembayaran",
                columns = 2,
                options = ReceivablePaymentMethodFilter.entries.map { method ->
                    SalesFilterChipOption(
                        id = method.name,
                        label = method.label,
                        selected = draft.methodFilter == method,
                        testTag = "payment-history-filter-method-${method.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(methodFilter = method) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Status piutang",
                columns = 2,
                options = ReceivablePaymentStatusFilter.entries.map { status ->
                    SalesFilterChipOption(
                        id = status.name,
                        label = status.label,
                        selected = draft.statusFilter == status,
                        testTag = "payment-history-filter-status-${status.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(statusFilter = status) }
                    )
                }
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Urutkan",
                columns = 2,
                options = PembayaranPiutangSortOrder.entries.map { order ->
                    SalesFilterChipOption(
                        id = order.name,
                        label = order.label,
                        selected = draft.sortOrder == order,
                        testTag = "payment-history-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                        onClick = { draft = draft.copy(sortOrder = order) }
                    )
                }
            )

            if (availableReceivers.size > 1) {
                Spacer(modifier = Modifier.height(sectionSpacing))

                FilterSection(
                    label = "Penerima / kasir",
                    columns = 2,
                    options = availableReceivers.map { receiver ->
                        SalesFilterChipOption(
                            id = receiver,
                            label = receiver,
                            selected = draft.receiverFilter == receiver,
                            testTag = if (receiver == ALL_PAYMENT_RECEIVERS) {
                                "payment-history-filter-receiver-all"
                            } else {
                                "payment-history-filter-receiver-$receiver"
                            },
                            onClick = { draft = draft.copy(receiverFilter = receiver) }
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
