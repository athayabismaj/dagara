package id.dagara.app.ui.kasharian.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.kasharian.ExpenseFilterState
import id.dagara.app.ui.kasharian.ExpenseSortOrder
import id.dagara.app.ui.kasharian.KasPeriodPreset
import id.dagara.app.ui.kasharian.KasirOption
import id.dagara.app.ui.kasharian.ShiftFilterState
import id.dagara.app.ui.kasharian.ShiftSortOrder
import id.dagara.app.ui.kasharian.ShiftStatusFilter
import id.dagara.app.ui.kasharian.availableExpenseCategories
import id.dagara.app.ui.kasharian.filterExpenses
import id.dagara.app.ui.kasharian.filterShifts
import id.dagara.app.ui.kasharian.formatDateShort
import id.dagara.app.ui.kasharian.nameInitials
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KasHarianFilterSheet(
    isTablet: Boolean,
    isShiftTab: Boolean,
    today: LocalDate,
    initialShiftFilter: ShiftFilterState,
    initialExpenseFilter: ExpenseFilterState,
    allShifts: List<CashSession>,
    allExpenses: List<CashExpense>,
    shiftFullyLoaded: Boolean,
    expenseFullyLoaded: Boolean,
    cashiers: List<KasirOption>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApplyShift: (ShiftFilterState) -> Unit,
    onApplyExpense: (ExpenseFilterState) -> Unit,
) {
    var draftShift by remember(initialShiftFilter) { mutableStateOf(initialShiftFilter) }
    var draftExpense by remember(initialExpenseFilter) { mutableStateOf(initialExpenseFilter) }
    var pickingCashier by remember { mutableStateOf(false) }
    var cashierQuery by remember { mutableStateOf("") }
    var datePickerTarget by remember { mutableStateOf<String?>(null) } // "start" | "end"

    // Bila periode berubah dari nilai yang sudah dimuat, hitungan di klien tidak lagi valid untuk periode baru.
    val periodMatchesLoaded = if (isShiftTab) {
        shiftFullyLoaded &&
            draftShift.period == initialShiftFilter.period &&
            draftShift.startDate == initialShiftFilter.startDate &&
            draftShift.endDate == initialShiftFilter.endDate
    } else {
        expenseFullyLoaded &&
            draftExpense.period == initialExpenseFilter.period &&
            draftExpense.startDate == initialExpenseFilter.startDate &&
            draftExpense.endDate == initialExpenseFilter.endDate
    }

    val previewCount: Int? = if (!periodMatchesLoaded) {
        null
    } else if (isShiftTab) {
        filterShifts(allShifts, draftShift, "").size
    } else {
        filterExpenses(allExpenses, draftExpense, "").size
    }

    // Gabungkan daftar kasir dari server + kasir yang muncul di data periode (fallback bila endpoint members kosong).
    val effectiveCashiers = remember(cashiers, allShifts, allExpenses) {
        val byId = LinkedHashMap<String, KasirOption>()
        cashiers.forEach { byId[it.userId] = it }
        allShifts.forEach { s ->
            if (s.userId.isNotBlank() && !byId.containsKey(s.userId)) {
                byId[s.userId] = KasirOption(s.userId, s.userName ?: s.userId.take(8), isActive = true)
            }
        }
        allExpenses.forEach { e ->
            if (e.userId.isNotBlank() && !byId.containsKey(e.userId)) {
                byId[e.userId] = KasirOption(e.userId, e.userName ?: e.userId.take(8), isActive = true)
            }
        }
        byId.values.toList()
    }

    val isDirty = if (isShiftTab) draftShift.isDirty() else draftExpense.isDirty()
    val title = when {
        pickingCashier -> "Pilih kasir"
        isShiftTab -> "Filter shift"
        else -> "Filter pengeluaran"
    }

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = pickingCashier,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "kas-harian-filter-sheet",
    ) {
        // Kepala 3 kolom: × (atau kembali) | judul tengah | Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SheetIconButton(
                icon = if (pickingCashier) KeuanganIcons.ChevronLeft else KeuanganIcons.Close,
                description = if (pickingCashier) "Kembali ke filter" else "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = {
                    if (pickingCashier) {
                        pickingCashier = false
                        cashierQuery = ""
                    } else {
                        onDismiss()
                    }
                },
                testTag = "filter-close-btn",
            )
            Text(
                text = title,
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (pickingCashier) {
                Spacer(modifier = Modifier.width(44.dp))
            } else {
                TextButton(
                    onClick = {
                        if (isShiftTab) {
                            draftShift = ShiftFilterState(
                                startDate = today.withDayOfMonth(1),
                                endDate = today,
                            )
                        } else {
                            draftExpense = ExpenseFilterState(
                                startDate = today.withDayOfMonth(1),
                                endDate = today,
                            )
                        }
                    },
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

        Column(
            modifier = Modifier
                .weight(1f, fill = pickingCashier)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            if (pickingCashier) {
                CashierPickerStep(
                    cashiers = effectiveCashiers,
                    selectedId = if (isShiftTab) draftShift.cashierUserId else draftExpense.cashierUserId,
                    query = cashierQuery,
                    onQueryChange = { cashierQuery = it },
                    countsByCashier = if (periodMatchesLoaded) {
                        if (isShiftTab) {
                            allShifts.groupingBy { it.userId }.eachCount()
                        } else {
                            allExpenses.groupingBy { it.userId }.eachCount()
                        }
                    } else null,
                    colors = colors,
                    onPick = { picked ->
                        if (isShiftTab) {
                            draftShift = draftShift.copy(cashierUserId = picked?.userId, cashierName = picked?.name)
                        } else {
                            draftExpense = draftExpense.copy(cashierUserId = picked?.userId, cashierName = picked?.name)
                        }
                        pickingCashier = false
                        cashierQuery = ""
                    },
                )
            } else {
                // 1. Periode
                FilterSectionHeader("Periode", colors = colors, topPadding = 0.dp)
                val activePeriod = if (isShiftTab) draftShift.period else draftExpense.period
                val activeStart = if (isShiftTab) draftShift.startDate else draftExpense.startDate
                val activeEnd = if (isShiftTab) draftShift.endDate else draftExpense.endDate
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KasPeriodPreset.entries.forEach { preset ->
                        FilterChipPill(
                            label = preset.label,
                            count = null,
                            selected = activePeriod == preset,
                            leadingDotColor = null,
                            showCheckIcon = false,
                            colors = colors,
                            onClick = {
                                if (isShiftTab) {
                                    draftShift = draftShift.copy(period = preset)
                                } else {
                                    draftExpense = draftExpense.copy(period = preset)
                                }
                            },
                            testTag = "filter-period-${preset.name}",
                        )
                    }
                }
                if (activePeriod == KasPeriodPreset.PILIH_TANGGAL) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DateInputBox(
                            label = "Dari",
                            date = activeStart,
                            colors = colors,
                            onClick = { datePickerTarget = "start" },
                            modifier = Modifier.weight(1f).testTag("filter-date-start"),
                        )
                        DateInputBox(
                            label = "Sampai",
                            date = activeEnd,
                            colors = colors,
                            onClick = { datePickerTarget = "end" },
                            modifier = Modifier.weight(1f).testTag("filter-date-end"),
                        )
                    }
                }

                // 2. Status shift / Kategori
                FilterDivider(colors)
                if (isShiftTab) {
                    FilterSectionHeader("Status shift", colors = colors)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShiftStatusFilter.entries.forEach { status ->
                            val count = if (periodMatchesLoaded) {
                                filterShifts(allShifts, draftShift.copy(status = status), "").size
                            } else null
                            FilterChipPill(
                                label = status.label,
                                count = count,
                                selected = draftShift.status == status,
                                leadingDotColor = when (status) {
                                    ShiftStatusFilter.BUKA -> colors.titikHijauSesi
                                    ShiftStatusFilter.SELISIH -> colors.merah
                                    else -> null
                                },
                                showCheckIcon = status == ShiftStatusFilter.COCOK,
                                colors = colors,
                                onClick = { draftShift = draftShift.copy(status = status) },
                                testTag = "filter-status-${status.name}",
                            )
                        }
                    }
                } else {
                    FilterSectionHeader("Kategori", colors = colors)
                    val categories = remember(allExpenses) { availableExpenseCategories(allExpenses) }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChipPill(
                            label = "Semua",
                            count = if (periodMatchesLoaded) {
                                filterExpenses(allExpenses, draftExpense.copy(category = null), "").size
                            } else null,
                            selected = draftExpense.category == null,
                            leadingDotColor = null,
                            showCheckIcon = false,
                            colors = colors,
                            onClick = { draftExpense = draftExpense.copy(category = null) },
                            testTag = "filter-kat-SEMUA",
                        )
                        categories.forEach { cat ->
                            val count = if (periodMatchesLoaded) {
                                filterExpenses(allExpenses, draftExpense.copy(category = cat), "").size
                            } else null
                            FilterChipPill(
                                label = cat,
                                count = count,
                                selected = draftExpense.category.equals(cat, ignoreCase = true),
                                leadingDotColor = null,
                                showCheckIcon = false,
                                colors = colors,
                                onClick = { draftExpense = draftExpense.copy(category = cat) },
                                testTag = "filter-kat-$cat",
                            )
                        }
                    }
                }

                // 3. Kasir
                FilterDivider(colors)
                FilterSectionHeader("Kasir", colors = colors)
                val selectedCashierId = if (isShiftTab) draftShift.cashierUserId else draftExpense.cashierUserId
                val countsByCashier = if (periodMatchesLoaded) {
                    if (isShiftTab) {
                        allShifts.groupingBy { it.userId }.eachCount()
                    } else {
                        allExpenses.groupingBy { it.userId }.eachCount()
                    }
                } else null
                val withData = remember(effectiveCashiers, countsByCashier, selectedCashierId) {
                    val base = effectiveCashiers.filter { (countsByCashier?.get(it.userId) ?: 1) > 0 }
                        .sortedByDescending { countsByCashier?.get(it.userId) ?: 0 }
                        .toMutableList()
                    if (selectedCashierId != null && base.none { it.userId == selectedCashierId }) {
                        effectiveCashiers.firstOrNull { it.userId == selectedCashierId }?.let { base.add(0, it) }
                    }
                    base.take(4)
                }
                val activeCount = effectiveCashiers.count { it.isActive }
                val inactiveCount = effectiveCashiers.size - activeCount
                Surface(
                    color = colors.permukaan,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.garis),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        CashierRadioRow(
                            title = "Semua kasir",
                            subtitle = "$activeCount aktif · $inactiveCount nonaktif",
                            initials = null,
                            isInactive = false,
                            count = if (periodMatchesLoaded) {
                                if (isShiftTab) filterShifts(allShifts, draftShift.copy(cashierUserId = null), "").size
                                else filterExpenses(allExpenses, draftExpense.copy(cashierUserId = null), "").size
                            } else null,
                            selected = selectedCashierId == null,
                            colors = colors,
                            onClick = {
                                if (isShiftTab) {
                                    draftShift = draftShift.copy(cashierUserId = null, cashierName = null)
                                } else {
                                    draftExpense = draftExpense.copy(cashierUserId = null, cashierName = null)
                                }
                            },
                            testTag = "filter-kasir-semua",
                        )
                        withData.forEach { cashier ->
                            HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            CashierRadioRow(
                                title = cashier.name,
                                subtitle = null,
                                initials = nameInitials(cashier.name),
                                isInactive = !cashier.isActive,
                                count = countsByCashier?.get(cashier.userId),
                                selected = selectedCashierId == cashier.userId,
                                colors = colors,
                                onClick = {
                                    if (isShiftTab) {
                                        draftShift = draftShift.copy(cashierUserId = cashier.userId, cashierName = cashier.name)
                                    } else {
                                        draftExpense = draftExpense.copy(cashierUserId = cashier.userId, cashierName = cashier.name)
                                    }
                                },
                                testTag = "filter-kasir-${cashier.userId}",
                            )
                        }
                        if (effectiveCashiers.isNotEmpty()) {
                            HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable { pickingCashier = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("filter-kasir-lihat-semua"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(colors.disentuh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = KeuanganIcons.Search,
                                        contentDescription = null,
                                        tint = colors.teksKedua,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Lihat semua kasir",
                                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                                    )
                                    Text(
                                        text = "Termasuk kasir nonaktif",
                                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                                    )
                                }
                                Icon(
                                    imageVector = KeuanganIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.teksKedua,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                if (withData.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isShiftTab) "Belum ada kasir yang punya shift di periode ini."
                        else "Belum ada kasir yang punya catatan di periode ini.",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }

                // 4. Urutkan
                FilterDivider(colors)
                FilterSectionHeader("Urutkan", colors = colors)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isShiftTab) {
                        ShiftSortOrder.entries.forEach { order ->
                            FilterChipPill(
                                label = order.label,
                                count = null,
                                selected = draftShift.sort == order,
                                leadingDotColor = null,
                                showCheckIcon = false,
                                colors = colors,
                                onClick = { draftShift = draftShift.copy(sort = order) },
                                testTag = "filter-sort-${order.name}",
                            )
                        }
                    } else {
                        ExpenseSortOrder.entries.forEach { order ->
                            FilterChipPill(
                                label = order.label,
                                count = null,
                                selected = draftExpense.sort == order,
                                leadingDotColor = null,
                                showCheckIcon = false,
                                colors = colors,
                                onClick = { draftExpense = draftExpense.copy(sort = order) },
                                testTag = "filter-sort-${order.name}",
                            )
                        }
                    }
                }
            }
        }

        if (!pickingCashier) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            val buttonDisabled = previewCount == 0
            val buttonLabel = when {
                previewCount == null -> "Terapkan filter"
                previewCount == 0 -> "Tidak ada yang cocok"
                isShiftTab -> "Tampilkan $previewCount shift"
                else -> "Tampilkan $previewCount catatan"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        top = 12.dp,
                        bottom = if (isTablet) 20.dp else 28.dp,
                    ),
            ) {
                PrimarySheetButton(
                    label = buttonLabel,
                    enabled = !buttonDisabled,
                    colors = colors,
                    onClick = {
                        if (isShiftTab) onApplyShift(draftShift) else onApplyExpense(draftExpense)
                    },
                    testTag = "filter-apply-btn",
                )
            }
        }
    }

    if (datePickerTarget != null) {
        val current = if (isShiftTab) {
            if (datePickerTarget == "start") draftShift.startDate else draftShift.endDate
        } else {
            if (datePickerTarget == "start") draftExpense.startDate else draftExpense.endDate
        }
        DatePickModal(
            initialDate = current,
            maxDate = today,
            onDismiss = { datePickerTarget = null },
            onConfirm = { picked ->
                if (isShiftTab) {
                    draftShift = if (datePickerTarget == "start") draftShift.copy(startDate = picked)
                    else draftShift.copy(endDate = picked)
                } else {
                    draftExpense = if (datePickerTarget == "start") draftExpense.copy(startDate = picked)
                    else draftExpense.copy(endDate = picked)
                }
                datePickerTarget = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickModal(
    initialDate: LocalDate,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val maxMillis = maxDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            .coerceAtMost(maxMillis),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis ?: return@TextButton
                    val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onConfirm(if (picked > maxDate) maxDate else picked)
                },
            ) { Text("Pilih") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun CashierPickerStep(
    cashiers: List<KasirOption>,
    selectedId: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    countsByCashier: Map<String, Int>?,
    colors: DagaraColorTokens,
    onPick: (KasirOption?) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.disentuh)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) colors.fokus else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = KeuanganIcons.Search,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(16.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            interactionSource = interactionSource,
            textStyle = keuanganTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.weight(1f).testTag("filter-kasir-search"),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cari nama kasir",
                            style = keuanganTextStyle(15.sp, 22.sp, color = colors.teksContoh),
                        )
                    }
                    inner()
                }
            },
        )
    }

    val q = query.trim().lowercase()
    val matched = cashiers.filter { q.isEmpty() || it.name.lowercase().contains(q) }
    val active = matched.filter { it.isActive }
    val inactive = matched.filter { !it.isActive }

    Spacer(modifier = Modifier.height(12.dp))
    if (matched.isEmpty()) {
        Text(
            text = "Tidak ada kasir bernama “${query.trim()}”.",
            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        )
        return
    }
    if (q.isEmpty()) {
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            CashierRadioRow(
                title = "Semua kasir",
                subtitle = "${active.size} aktif · ${inactive.size} nonaktif",
                initials = null,
                isInactive = false,
                count = countsByCashier?.values?.sum(),
                selected = selectedId == null,
                colors = colors,
                onClick = { onPick(null) },
                testTag = "picker-kasir-semua",
            )
        }
    }
    if (active.isNotEmpty()) {
        FilterSectionHeader("Aktif ${active.size}", colors = colors, topPadding = 16.dp)
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                active.forEachIndexed { idx, cashier ->
                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    CashierRadioRow(
                        title = cashier.name,
                        subtitle = null,
                        initials = nameInitials(cashier.name),
                        isInactive = false,
                        count = countsByCashier?.get(cashier.userId),
                        selected = selectedId == cashier.userId,
                        colors = colors,
                        onClick = { onPick(cashier) },
                        testTag = "picker-kasir-${cashier.userId}",
                    )
                }
            }
        }
    }
    if (inactive.isNotEmpty()) {
        FilterSectionHeader("Nonaktif ${inactive.size}", colors = colors, topPadding = 16.dp)
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                inactive.forEachIndexed { idx, cashier ->
                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    CashierRadioRow(
                        title = cashier.name,
                        subtitle = null,
                        initials = nameInitials(cashier.name),
                        isInactive = true,
                        count = countsByCashier?.get(cashier.userId),
                        selected = selectedId == cashier.userId,
                        colors = colors,
                        onClick = { onPick(cashier) },
                        testTag = "picker-kasir-${cashier.userId}",
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Kasir nonaktif tidak bisa membuka shift lagi, tapi riwayatnya tetap bisa dilihat.",
            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        )
    }
}

@Composable
private fun FilterSectionHeader(
    title: String,
    colors: DagaraColorTokens,
    topPadding: androidx.compose.ui.unit.Dp = 14.dp,
) {
    Text(
        text = title,
        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        modifier = Modifier.padding(top = topPadding, bottom = 12.dp),
    )
}

@Composable
private fun FilterDivider(colors: DagaraColorTokens) {
    Spacer(modifier = Modifier.height(14.dp))
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
}

@Composable
private fun FilterChipPill(
    label: String,
    count: Int?,
    selected: Boolean,
    leadingDotColor: Color?,
    showCheckIcon: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(20.dp)
    val bg = when {
        selected -> colors.pilihanTerpilih
        pressed -> colors.disentuh
        else -> colors.permukaan
    }
    val borderColor = if (selected) colors.tautan else colors.garisHeader
    val borderWidth = if (selected) 1.5.dp else 1.dp
    val textColor = when {
        selected -> colors.tautan
        count == 0 -> colors.teksKedua
        else -> colors.teks
    }

    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(bg)
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            leadingDotColor != null -> Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(leadingDotColor)
            )
            showCheckIcon || selected -> Icon(
                imageVector = KeuanganIcons.Check,
                contentDescription = null,
                tint = colors.tautan,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = keuanganTextStyle(
                14.sp,
                20.sp,
                if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textColor,
            ),
            maxLines = 1,
        )
        if (count != null) {
            Box(
                modifier = Modifier
                    .widthIn(min = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) colors.permukaan else colors.disentuh)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = keuanganTextStyle(
                        12.sp,
                        16.sp,
                        FontWeight.SemiBold,
                        if (selected) colors.tautan else colors.teksKedua,
                        tabularNumbers = true,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CashierRadioRow(
    title: String,
    subtitle: String?,
    initials: String?,
    isInactive: Boolean,
    count: Int?,
    selected: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val circleBg = when {
            selected -> colors.pilihanTerpilih
            isInactive -> Color.Transparent
            else -> colors.disentuh
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(circleBg)
                .then(
                    if (isInactive && !selected) Modifier.border(1.dp, colors.garisHeader, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (initials == null) {
                Icon(
                    imageVector = KeuanganIcons.Users,
                    contentDescription = null,
                    tint = if (selected) colors.tautan else colors.teksKedua,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    text = initials,
                    style = keuanganTextStyle(
                        12.sp,
                        16.sp,
                        FontWeight.Bold,
                        when {
                            selected -> colors.tautan
                            isInactive -> colors.teksKedua
                            else -> colors.teks
                        },
                    ),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isInactive) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.labelNonaktif)
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = "Nonaktif",
                        style = keuanganTextStyle(12.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                    )
                }
            } else if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
        }
        if (count != null) {
            Text(
                text = count.toString(),
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(
                    width = if (selected) 6.dp else 2.dp,
                    color = if (selected) colors.tautan else colors.garisHeader,
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
private fun DateInputBox(
    label: String,
    date: LocalDate,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = formatDateShort(date) + " ${date.year}",
                style = keuanganTextStyle(15.sp, 20.sp, FontWeight.Medium, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
        }
    }
}

/** Wadah adaptif: lembar bawah di HP (sudut atas 24 + pegangan), jendela 440 di tengah di tablet (sudut 20). */
@Composable
internal fun AdaptiveSheetContainer(
    isTablet: Boolean,
    fillHeight: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    testTag: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.lapisanGelap)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = if (isTablet) Alignment.Center else Alignment.BottomCenter,
        ) {
            val maxSheetHeight = if (isTablet) maxHeight - 96.dp else maxHeight - 56.dp
            val shape = if (isTablet) RoundedCornerShape(20.dp)
            else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

            Surface(
                color = colors.permukaan,
                shape = shape,
                modifier = Modifier
                    .then(
                        if (isTablet) Modifier.width(440.dp)
                        else Modifier.fillMaxWidth()
                    )
                    .heightIn(max = maxSheetHeight)
                    .then(if (fillHeight) Modifier.height(maxSheetHeight) else Modifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag(testTag),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!isTablet) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.garisHeader)
                                .align(Alignment.CenterHorizontally),
                        )
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SheetIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun PrimarySheetButton(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg = when {
        !enabled -> colors.garis
        pressed -> colors.tombolHijauTekan
        else -> colors.tombolHijau
    }
    val fg = if (enabled) colors.teksTombolHijau else colors.teksKedua
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, fg),
            maxLines = 1,
        )
    }
}
