package id.dagara.app.ui.keuangan.shared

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
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun TagihanFilterSheetHeader(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagihanFilterSheet(
    title: String,
    partyUnit: String,
    sheetTestTag: String,
    isTablet: Boolean,
    initialStatus: TagihanStatusFilter,
    initialDue: TagihanDueFilter,
    initialSort: TagihanSort,
    countFor: (TagihanStatusFilter, TagihanDueFilter) -> Int,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (TagihanStatusFilter, TagihanDueFilter, TagihanSort) -> Unit,
) {
    var status by remember(initialStatus) { mutableStateOf(initialStatus) }
    var due by remember(initialDue) { mutableStateOf(initialDue) }
    var sort by remember(initialSort) { mutableStateOf(initialSort) }
    val previewCount = countFor(status, due)
    val isDirty = status != TagihanStatusFilter.SEMUA ||
        due != TagihanDueFilter.SEMUA ||
        sort != TagihanSort.TEMPO_TERDEKAT

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = sheetTestTag,
    ) {
        TagihanFilterSheetHeader(
            title = title,
            isDirty = isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = {
                status = TagihanStatusFilter.SEMUA
                due = TagihanDueFilter.SEMUA
                sort = TagihanSort.TEMPO_TERDEKAT
            },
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
                TagihanStatusFilter.entries.forEach { st ->
                    FilterChipPill(
                        label = st.label,
                        count = countFor(st, due),
                        selected = status == st,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { status = st },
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
                TagihanDueFilter.entries.forEach { d ->
                    FilterChipPill(
                        label = d.label,
                        count = countFor(status, d),
                        selected = due == d,
                        leadingDotColor = if (d == TagihanDueFilter.LEWAT_TEMPO) colors.merah else null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { due = d },
                        testTag = "filter-due-${d.name}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Urutkan", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TagihanSort.entries.forEach { s ->
                    FilterChipPill(
                        label = s.label,
                        count = null,
                        selected = sort == s,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { sort = s },
                        testTag = "filter-sort-${s.name}",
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
                label = if (previewCount > 0) "Tampilkan $previewCount $partyUnit" else "Tidak ada yang cocok",
                enabled = previewCount > 0,
                colors = colors,
                onClick = { onApply(status, due, sort) },
                testTag = "filter-apply-btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagihanPaymentFilterSheet(
    actorSectionTitle: String,
    sheetTestTag: String,
    isTablet: Boolean,
    today: LocalDate,
    initialPeriod: KeuanganPeriodPreset,
    initialStartDate: LocalDate,
    initialEndDate: LocalDate,
    initialMethod: TagihanPaymentMethodFilter,
    initialStatus: TagihanPaymentStatusFilter,
    initialActorId: String?,
    initialActorName: String?,
    initialSort: TagihanPaymentSort,
    paymentsFullyLoaded: Boolean,
    actorOptions: List<TagihanPersonOption>,
    countFor: (TagihanPaymentMethodFilter, TagihanPaymentStatusFilter, String?) -> Int,
    actorCountsFor: (TagihanPaymentMethodFilter, TagihanPaymentStatusFilter) -> Map<String, Int>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (
        period: KeuanganPeriodPreset,
        startDate: LocalDate,
        endDate: LocalDate,
        method: TagihanPaymentMethodFilter,
        status: TagihanPaymentStatusFilter,
        actorId: String?,
        actorName: String?,
        sort: TagihanPaymentSort,
    ) -> Unit,
) {
    var period by remember(initialPeriod) { mutableStateOf(initialPeriod) }
    var startDate by remember(initialStartDate) { mutableStateOf(initialStartDate) }
    var endDate by remember(initialEndDate) { mutableStateOf(initialEndDate) }
    var method by remember(initialMethod) { mutableStateOf(initialMethod) }
    var status by remember(initialStatus) { mutableStateOf(initialStatus) }
    var actorId by remember(initialActorId) { mutableStateOf(initialActorId) }
    var actorName by remember(initialActorName) { mutableStateOf(initialActorName) }
    var sort by remember(initialSort) { mutableStateOf(initialSort) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) }

    val periodMatchesLoaded = paymentsFullyLoaded &&
        period == initialPeriod &&
        startDate == initialStartDate &&
        endDate == initialEndDate

    val previewCount: Int? = if (!periodMatchesLoaded) null else {
        countFor(method, status, actorId)
    }

    val isDirty = period != KeuanganPeriodPreset.BULAN_INI ||
        method != TagihanPaymentMethodFilter.SEMUA ||
        status != TagihanPaymentStatusFilter.SEMUA ||
        actorId != null ||
        sort != TagihanPaymentSort.TERBARU

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = sheetTestTag,
    ) {
        TagihanFilterSheetHeader(
            title = "Filter pembayaran",
            isDirty = isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = {
                period = KeuanganPeriodPreset.BULAN_INI
                startDate = today.withDayOfMonth(1)
                endDate = today
                method = TagihanPaymentMethodFilter.SEMUA
                status = TagihanPaymentStatusFilter.SEMUA
                actorId = null
                actorName = null
                sort = TagihanPaymentSort.TERBARU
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
                        selected = period == preset,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { period = preset },
                        testTag = "filter-period-${preset.name}",
                    )
                }
            }
            if (period == KeuanganPeriodPreset.PILIH_TANGGAL) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateInputBox(
                        label = "Dari",
                        date = startDate,
                        colors = colors,
                        onClick = { datePickerTarget = "start" },
                        modifier = Modifier.weight(1f).testTag("filter-date-start"),
                    )
                    DateInputBox(
                        label = "Sampai",
                        date = endDate,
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
                TagihanPaymentMethodFilter.entries.forEach { m ->
                    val count = if (periodMatchesLoaded) countFor(m, status, actorId) else null
                    FilterChipPill(
                        label = m.label,
                        count = count,
                        selected = method == m,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { method = m },
                        testTag = "filter-method-${m.name}",
                    )
                }
            }

            FilterDivider(colors)
            FilterSectionHeader("Status", colors = colors)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TagihanPaymentStatusFilter.entries.forEach { st ->
                    val count = if (periodMatchesLoaded) countFor(method, st, actorId) else null
                    FilterChipPill(
                        label = st.label,
                        count = count,
                        selected = status == st,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { status = st },
                        testTag = "filter-pay-status-${st.name}",
                    )
                }
            }

            if (actorOptions.isNotEmpty()) {
                FilterDivider(colors)
                FilterSectionHeader(actorSectionTitle, colors = colors)
                val countsByActor = if (periodMatchesLoaded) actorCountsFor(method, status) else null
                Surface(
                    color = colors.permukaan,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.garis),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        PersonRadioRow(
                            title = "Semua",
                            subtitle = "${actorOptions.size} orang",
                            initials = null,
                            isInactive = false,
                            count = countsByActor?.values?.sum(),
                            selected = actorId == null,
                            colors = colors,
                            onClick = {
                                actorId = null
                                actorName = null
                            },
                            testTag = "filter-receiver-semua",
                        )
                        actorOptions.forEach { actor ->
                            HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            PersonRadioRow(
                                title = actor.name,
                                subtitle = null,
                                initials = nameInitials(actor.name),
                                isInactive = !actor.isActive,
                                count = countsByActor?.get(actor.userId),
                                selected = actorId == actor.userId,
                                colors = colors,
                                onClick = {
                                    actorId = actor.userId
                                    actorName = actor.name
                                },
                                testTag = "filter-receiver-${actor.userId}",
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
                TagihanPaymentSort.entries.forEach { s ->
                    FilterChipPill(
                        label = s.label,
                        count = null,
                        selected = sort == s,
                        leadingDotColor = null,
                        showCheckIcon = false,
                        colors = colors,
                        onClick = { sort = s },
                        testTag = "filter-pay-sort-${s.name}",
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
                onClick = { onApply(period, startDate, endDate, method, status, actorId, actorName, sort) },
                testTag = "filter-apply-btn",
            )
        }
    }

    if (datePickerTarget != null) {
        val current = if (datePickerTarget == "start") startDate else endDate
        DatePickModal(
            initialDate = current,
            maxDate = today,
            onDismiss = { datePickerTarget = null },
            onConfirm = { picked ->
                if (datePickerTarget == "start") startDate = picked else endDate = picked
                datePickerTarget = null
            },
        )
    }
}
