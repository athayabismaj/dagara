package id.dagara.app.ui.piutang.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DateInputBox
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.PersonRadioRow
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.piutang.PiutangDueFilter
import id.dagara.app.ui.piutang.PiutangPaymentFilterState
import id.dagara.app.ui.piutang.PiutangPaymentMethodFilter
import id.dagara.app.ui.piutang.PiutangPaymentSort
import id.dagara.app.ui.piutang.PiutangPaymentStatusFilter
import id.dagara.app.ui.piutang.PiutangReceiverOption
import id.dagara.app.ui.piutang.PiutangStatusFilter
import id.dagara.app.ui.piutang.PiutangTagihanFilterState
import id.dagara.app.ui.piutang.PiutangTagihanSort
import id.dagara.app.ui.piutang.filterPayments
import id.dagara.app.ui.piutang.filterTagihanCustomers
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PiutangTagihanFilterSheet(
    isTablet: Boolean,
    today: LocalDate,
    initialFilter: PiutangTagihanFilterState,
    customers: List<CustomerReceivableSummary>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (PiutangTagihanFilterState) -> Unit,
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    val previewCount = remember(customers, draft, today) {
        filterTagihanCustomers(customers, draft, "", today).size
    }
    val isDirty = draft.isDirty()

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "piutang-filter-sheet",
    ) {
        FilterSheetHeader(
            title = "Filter piutang",
            isDirty = isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = { draft = PiutangTagihanFilterState() },
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            FilterSectionHeader("Status pelunasan", colors = colors, topPadding = 0.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangStatusFilter.entries.forEach { st ->
                    val count = filterTagihanCustomers(customers, draft.copy(status = st), "", today).size
                    FilterChipPill(
                        label = st.label,
                        count = count,
                        selected = draft.status == st,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(status = st) },
                        testTag = "filter-status-${st.name}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Jatuh tempo", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangDueFilter.entries.forEach { due ->
                    val count = filterTagihanCustomers(customers, draft.copy(due = due), "", today).size
                    FilterChipPill(
                        label = due.label,
                        count = count,
                        selected = draft.due == due,
                        leadingDotColor = if (due == PiutangDueFilter.LEWAT_TEMPO) colors.merah else null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(due = due) },
                        testTag = "filter-due-${due.name}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Urutkan", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangTagihanSort.entries.forEach { sort ->
                    FilterChipPill(
                        label = sort.label,
                        count = null,
                        selected = draft.sort == sort,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(sort = sort) },
                        testTag = "filter-sort-${sort.name}",
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = if (previewCount > 0) "Tampilkan $previewCount pelanggan" else "Tidak ada yang cocok",
                enabled = previewCount > 0,
                colors = colors,
                onClick = { onApply(draft) },
                testTag = "filter-apply-btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PiutangPaymentFilterSheet(
    isTablet: Boolean,
    today: LocalDate,
    initialFilter: PiutangPaymentFilterState,
    allPayments: List<ReceivablePaymentHistory>,
    paymentsFullyLoaded: Boolean,
    receivers: List<PiutangReceiverOption>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (PiutangPaymentFilterState) -> Unit,
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) }

    val periodMatchesLoaded = paymentsFullyLoaded &&
        draft.period == initialFilter.period &&
        draft.startDate == initialFilter.startDate &&
        draft.endDate == initialFilter.endDate

    val previewCount: Int? = if (!periodMatchesLoaded) null else {
        filterPayments(allPayments, draft, "").size
    }

    val effectiveReceivers = remember(receivers, allPayments) {
        val byId = LinkedHashMap<String, PiutangReceiverOption>()
        receivers.forEach { byId[it.userId] = it }
        allPayments.forEach { p ->
            if (p.receivedBy.isNotBlank() && !byId.containsKey(p.receivedBy)) {
                byId[p.receivedBy] = PiutangReceiverOption(
                    userId = p.receivedBy,
                    name = p.receivedByName.ifBlank { p.receivedBy.take(8) },
                    isActive = true,
                )
            }
        }
        byId.values.sortedBy { it.name.lowercase() }
    }

    val isDirty = draft.isDirty()

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "piutang-payment-filter-sheet",
    ) {
        FilterSheetHeader(
            title = "Filter pembayaran",
            isDirty = isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = {
                draft = PiutangPaymentFilterState(
                    startDate = today.withDayOfMonth(1),
                    endDate = today,
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            FilterSectionHeader("Periode", colors = colors, topPadding = 0.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeuanganPeriodPreset.entries.forEach { preset ->
                    FilterChipPill(
                        label = preset.label,
                        count = null,
                        selected = draft.period == preset,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(period = preset) },
                        testTag = "filter-period-${preset.name}",
                    )
                }
            }
            if (draft.period == KeuanganPeriodPreset.PILIH_TANGGAL) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateInputBox(
                        label = "Dari",
                        date = draft.startDate,
                        colors = colors,
                        onClick = { datePickerTarget = "start" },
                        modifier = Modifier.weight(1f).testTag("filter-date-start"),
                    )
                    DateInputBox(
                        label = "Sampai",
                        date = draft.endDate,
                        colors = colors,
                        onClick = { datePickerTarget = "end" },
                        modifier = Modifier.weight(1f).testTag("filter-date-end"),
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Metode pembayaran", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangPaymentMethodFilter.entries.forEach { method ->
                    val count = if (periodMatchesLoaded) {
                        filterPayments(allPayments, draft.copy(method = method), "").size
                    } else null
                    FilterChipPill(
                        label = method.label,
                        count = count,
                        selected = draft.method == method,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(method = method) },
                        testTag = "filter-method-${method.name}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Status", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangPaymentStatusFilter.entries.forEach { status ->
                    val count = if (periodMatchesLoaded) {
                        filterPayments(allPayments, draft.copy(status = status), "").size
                    } else null
                    FilterChipPill(
                        label = status.label,
                        count = count,
                        selected = draft.status == status,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(status = status) },
                        testTag = "filter-pay-status-${status.name}",
                    )
                }
            }

            if (effectiveReceivers.isNotEmpty()) {
                FilterDivider(colors)
                FilterSectionHeader("Diterima oleh", colors = colors)
                val countsByReceiver = if (periodMatchesLoaded) {
                    filterPayments(allPayments, draft.copy(receiverUserId = null, receiverName = null), "")
                        .groupingBy { it.receivedBy }
                        .eachCount()
                } else null
                Surface(
                    color = colors.permukaan,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.garis),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        PersonRadioRow(
                            title = "Semua",
                            subtitle = "${effectiveReceivers.size} orang",
                            initials = null,
                            isInactive = false,
                            count = countsByReceiver?.values?.sum(),
                            selected = draft.receiverUserId == null,
                            colors = colors,
                            onClick = { draft = draft.copy(receiverUserId = null, receiverName = null) },
                            testTag = "filter-receiver-semua",
                        )
                        effectiveReceivers.forEach { receiver ->
                            HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            PersonRadioRow(
                                title = receiver.name,
                                subtitle = null,
                                initials = nameInitials(receiver.name),
                                isInactive = !receiver.isActive,
                                count = countsByReceiver?.get(receiver.userId),
                                selected = draft.receiverUserId == receiver.userId,
                                colors = colors,
                                onClick = {
                                    draft = draft.copy(receiverUserId = receiver.userId, receiverName = receiver.name)
                                },
                                testTag = "filter-receiver-${receiver.userId}",
                            )
                        }
                    }
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Urutkan", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiutangPaymentSort.entries.forEach { sort ->
                    FilterChipPill(
                        label = sort.label,
                        count = null,
                        selected = draft.sort == sort,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { draft = draft.copy(sort = sort) },
                        testTag = "filter-pay-sort-${sort.name}",
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        val buttonLabel = when {
            previewCount == null -> "Terapkan filter"
            previewCount == 0 -> "Tidak ada yang cocok"
            else -> "Tampilkan $previewCount pembayaran"
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = buttonLabel,
                enabled = previewCount != 0,
                colors = colors,
                onClick = { onApply(draft) },
                testTag = "filter-apply-btn",
            )
        }
    }

    if (datePickerTarget != null) {
        val current = if (datePickerTarget == "start") draft.startDate else draft.endDate
        DatePickModal(
            initialDate = current,
            maxDate = today,
            onDismiss = { datePickerTarget = null },
            onConfirm = { picked ->
                draft = if (datePickerTarget == "start") draft.copy(startDate = picked)
                else draft.copy(endDate = picked)
                datePickerTarget = null
            },
        )
    }
}

@Composable
private fun FilterSheetHeader(
    title: String,
    isDirty: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SheetIconButton(
            icon = KeuanganIcons.Close,
            description = "Tutup",
            tint = colors.teks,
            colors = colors,
            onClick = onDismiss,
            testTag = "filter-close-btn",
        )
        Text(
            text = title,
            style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(
            onClick = onReset,
            enabled = isDirty,
            modifier = Modifier.heightIn(min = 44.dp).testTag("filter-reset-btn"),
        ) {
            Text(
                text = "Reset",
                style = keuanganTextStyle(
                    15.sp,
                    22.sp,
                    FontWeight.SemiBold,
                    color = if (isDirty) colors.tautan else colors.teksKedua.copy(alpha = 0.6f),
                ),
            )
        }
    }
}
