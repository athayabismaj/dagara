package id.dagara.app.ui.payables

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.ui.components.AppDatePickerDialog
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OwnerPenyesuaianHutangRoute
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private fun formatRupiah(amount: BigDecimal): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"))
    return formatter.format(amount).replace("Rp", "Rp ")
}

private fun formatIndoDate(dateStr: String): String {
    return try {
        val date = LocalDate.parse(dateStr)
        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        String.format("%02d %s %d", date.dayOfMonth, months[date.monthValue - 1], date.year)
    } catch (e: Exception) {
        dateStr
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAdjustmentSupplierDebtScreen(
    name: String,
    role: String,
    supplierId: String? = null,
    viewModel: SupplierDebtViewModel,
    purchasingRepository: PurchasingRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit = onProductsClick,
    onProductCategoriesClick: () -> Unit = onProductsClick,
    onProductUnitsClick: () -> Unit = onProductsClick,
    onStockOpnameClick: () -> Unit = {},
    onStockOpnameFormClick: () -> Unit = onStockOpnameClick,
    onIncomingGoodsClick: () -> Unit = {},
    onIncomingGoodsFormClick: () -> Unit = onIncomingGoodsClick,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onAddSupplierClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onBackToSupplierDebts: () -> Unit,
    onLogout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 840

    LaunchedEffect(supplierId) {
        viewModel.initAdjustmentForSupplier(supplierId)
    }

    LaunchedEffect(uiState.isAdjustmentSaved) {
        if (uiState.isAdjustmentSaved) {
            viewModel.resetAdjustmentSaved()
            onBackToSupplierDebts()
        }
    }

    val selectedSupplier = uiState.suppliers.firstOrNull { it.id == uiState.adjustmentSupplierId }
    val currentRemaining = remember(uiState.payables, uiState.supplierActiveDebts, uiState.adjustmentSupplierId) {
        val fromActiveDebts = uiState.supplierActiveDebts.sumOf { it.remainingAmount }
        if (fromActiveDebts > BigDecimal.ZERO) {
            fromActiveDebts
        } else {
            uiState.payables
                .filter { it.supplierId == uiState.adjustmentSupplierId }
                .sumOf { it.remainingAmount }
        }
    }

    val debtDate = uiState.adjustmentDebtDateInput
    val dueDate = uiState.adjustmentDueDateInput
    val tenorDays = remember(debtDate, dueDate) {
        try {
            val start = LocalDate.parse(debtDate)
            val end = LocalDate.parse(dueDate)
            ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        } catch (e: Exception) {
            30L
        }
    }

    var showDebtDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showSupplierPickerDialog by remember { mutableStateOf(false) }

    if (showDebtDatePicker) {
        AppDatePickerDialog(
            initialDate = debtDate,
            title = "Pilih Tanggal Penyesuaian",
            subtitle = "Tentukan tanggal pencatatan penyesuaian hutang supplier",
            onDismiss = { showDebtDatePicker = false },
            onConfirm = { picked ->
                viewModel.onAdjustmentDebtDateChanged(picked)
                showDebtDatePicker = false
            }
        )
    }

    if (showDueDatePicker) {
        AppDatePickerDialog(
            initialDate = dueDate,
            title = "Pilih Tanggal Jatuh Tempo",
            subtitle = "Tentukan batas waktu jatuh tempo",
            onDismiss = { showDueDatePicker = false },
            onConfirm = { picked ->
                viewModel.onAdjustmentDueDateChanged(picked)
                showDueDatePicker = false
            }
        )
    }

    if (showSupplierPickerDialog) {
        SupplierSelectionDialog(
            purchasingRepository = purchasingRepository,
            selectedSupplierId = uiState.adjustmentSupplierId,
            onSupplierSelected = { supplier ->
                viewModel.onAdjustmentSupplierSelected(supplier)
                showSupplierPickerDialog = false
            },
            onAddSupplierClick = {
                showSupplierPickerDialog = false
                onAddSupplierClick()
            },
            onDismiss = { showSupplierPickerDialog = false }
        )
    }

    var showDebtPickerDialog by remember { mutableStateOf(false) }

    if (showDebtPickerDialog && selectedSupplier != null) {
        ActiveDebtSelectionDialog(
            supplierName = selectedSupplier.name,
            debts = uiState.supplierActiveDebts,
            selectedReference = uiState.adjustmentReferenceInput,
            onSelectDebt = viewModel::onSelectDebtForAdjustment,
            onDismiss = { showDebtPickerDialog = false }
        )
    }

    OwnerPenyesuaianHutangRoute(
        uiState = uiState,
        onOpenSupplierPicker = { showSupplierPickerDialog = true },
        onOpenDebtPicker = { showDebtPickerDialog = true },
        onClearSelectedDebt = { viewModel.onAdjustmentReferenceChanged("") },
        onAmountChanged = viewModel::onAdjustmentAmountChanged,
        onReferenceChanged = viewModel::onAdjustmentReferenceChanged,
        onReasonChanged = viewModel::onAdjustmentReasonChanged,
        onPickDebtDate = { showDebtDatePicker = true },
        onPickDueDate = { showDueDatePicker = true },
        onSubmit = viewModel::submitAdjustment,
        onDismissError = viewModel::clearMessage,
        onBack = onBackToSupplierDebts,
        onDashboardClick = onDashboardClick,
        onSupplierDebtsClick = onSupplierDebtsClick
    )
}


@Composable
private fun ActiveDebtSelectionDialog(
    supplierName: String,
    debts: List<SupplierPayable>,
    selectedReference: String,
    onSelectDebt: (SupplierPayable) -> Unit,
    onDismiss: () -> Unit
) {
    AppSheetModal(
        title = "Pilih faktur hutang aktif",
        subtitle = "Daftar tagihan berjalan supplier $supplierName",
        onDismiss = onDismiss,
        scrollable = false,
        maxPhoneHeightFraction = 0.75f
    ) { isTablet ->
        val horizontalPad = if (isTablet) 24.dp else 20.dp
        HorizontalDivider(color = OwnerDivider)

        LazyColumn(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(debts, key = { it.id }) { debt ->
                val debtRef = debt.purchaseId.takeIf(String::isNotBlank)
                    ?: "FAKTUR-${debt.id.takeLast(6).uppercase()}"
                val isSelected = selectedReference == debtRef

                Surface(
                    onClick = {
                        onSelectDebt(debt)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) Brand else OwnerBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(if (isSelected) BrandTint else ChipBg, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.AutoMirrored.Outlined.ReceiptLong,
                                    contentDescription = null,
                                    tint = if (isSelected) Brand else Muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = debtRef,
                                        style = ownerTextStyle(
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Brand else Ink
                                        )
                                    )
                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = BrandTint,
                                            border = BorderStroke(0.5.dp, Brand.copy(alpha = 0.35f))
                                        ) {
                                            Text(
                                                text = "Dipilih",
                                                style = ownerTextStyle(10.sp, 14.sp, FontWeight.SemiBold, Brand),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Tgl: ${formatIndoDate(debt.createdAt)} • Jth Tempo: ${formatIndoDate(debt.dueDate)}",
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted)
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = formatRupiah(debt.remainingAmount),
                                style = ownerTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Brand else Ink,
                                    tabularNumbers = true
                                )
                            )
                            Text(
                                text = "Sisa Hutang",
                                style = ownerTextStyle(11.sp, 14.sp, FontWeight.Normal, Muted)
                            )
                        }
                    }
                }
            }
        }
    }
}
