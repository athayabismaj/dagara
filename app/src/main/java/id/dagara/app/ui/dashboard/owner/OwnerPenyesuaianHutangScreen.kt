package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.ui.common.parseWholeRupiahOrExactRemainingInput
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.util.Locale

internal fun resolveSupplierPayableDisplayTitle(payable: SupplierPayable): String {
    payable.payableNumber?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    payable.purchaseNumber?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    val purchaseRef = payable.purchaseId.trim()
    if (purchaseRef.isNotEmpty() && !purchaseRef.matches(Regex("[0-9a-fA-F-]{32,}"))) return purchaseRef
    val shortId = payable.id.trim().takeLast(6).uppercase(Locale.ROOT)
    return if (shortId.isNotEmpty()) "NOTA-$shortId" else "Nota hutang"
}

/**
 * Route Owner untuk halaman Penyesuaian Hutang Supplier:
 * selaras dengan Penyesuaian Piutang (pemilih supplier, faktur aktif terkait opsional,
 * nominal koreksi, referensi, alasan audit, tanggal efektif/jatuh tempo, dan ringkasan).
 */
@Composable
internal fun OwnerPenyesuaianHutangRoute(
    uiState: SupplierDebtUiState,
    onOpenSupplierPicker: () -> Unit,
    onOpenDebtPicker: () -> Unit,
    onClearSelectedDebt: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onReasonChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onSubmit: () -> Unit,
    onDismissError: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: onSupplierDebtsClick
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                onSupplierDebtsClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    val selectedSupplier = remember(uiState.suppliers, uiState.adjustmentSupplierId) {
        uiState.suppliers.firstOrNull { it.id == uiState.adjustmentSupplierId }
    }
    val currentRemaining = remember(uiState.payables, uiState.supplierActiveDebts, uiState.adjustmentSupplierId) {
        val fromActive = uiState.supplierActiveDebts.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO))
        }
        if (fromActive > BigDecimal.ZERO) {
            fromActive
        } else {
            uiState.payables
                .filter { it.supplierId == uiState.adjustmentSupplierId }
                .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO)) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerPenyesuaianHutangScreen(
            selectedSupplier = selectedSupplier,
            currentRemaining = currentRemaining,
            activeDebts = uiState.supplierActiveDebts,
            isLoadingDebts = uiState.isLoadingSupplierDebts,
            amountDigits = uiState.adjustmentAmountInput,
            prefilledRemaining = uiState.adjustmentPrefilledRemaining,
            referenceInput = uiState.adjustmentReferenceInput,
            reasonInput = uiState.adjustmentReasonInput,
            debtDate = uiState.adjustmentDebtDateInput,
            dueDate = uiState.adjustmentDueDateInput,
            isSaving = uiState.isSubmittingAdjustment,
            onBack = navigateBack,
            onOpenSupplierPicker = onOpenSupplierPicker,
            onOpenDebtPicker = onOpenDebtPicker,
            onClearSelectedDebt = onClearSelectedDebt,
            onAmountChanged = onAmountChanged,
            onReferenceChanged = onReferenceChanged,
            onReasonChanged = onReasonChanged,
            onPickDebtDate = onPickDebtDate,
            onPickDueDate = onPickDueDate,
            onSubmit = onSubmit,
            onNavSelect = handleNavSelect
        )

        if (uiState.errorMessage != null) {
            TopFloatingCapsule(
                message = null,
                error = uiState.errorMessage,
                onDismiss = onDismissError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f)
                    .testTag("adjustment-supplier-debt-error-toast")
            )
        }
    }
}

@Composable
internal fun OwnerPenyesuaianHutangScreen(
    selectedSupplier: Supplier?,
    currentRemaining: BigDecimal,
    activeDebts: List<SupplierPayable>,
    isLoadingDebts: Boolean,
    amountDigits: String,
    prefilledRemaining: BigDecimal?,
    referenceInput: String,
    reasonInput: String,
    debtDate: String,
    dueDate: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenSupplierPicker: () -> Unit,
    onOpenDebtPicker: () -> Unit,
    onClearSelectedDebt: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onReasonChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val parsedAmount = remember(amountDigits, prefilledRemaining) {
        parseWholeRupiahOrExactRemainingInput(amountDigits, prefilledRemaining) ?: BigDecimal.ZERO
    }
    val tenorDays = remember(debtDate, dueDate) { computeReceivableTenorDays(debtDate, dueDate) }
    val selectedDebt = remember(activeDebts, referenceInput) {
        activeDebts.firstOrNull { debt ->
            resolveSupplierPayableDisplayTitle(debt).equals(referenceInput.trim(), ignoreCase = true) ||
                debt.purchaseId.equals(referenceInput.trim(), ignoreCase = true)
        }
    }
    val isSaveEnabled = selectedSupplier != null &&
        parsedAmount > BigDecimal.ZERO &&
        referenceInput.isNotBlank() &&
        reasonInput.isNotBlank() &&
        !isSaving

    OwnerCatalogFormScaffold(
        pageTitle = "Penyesuaian hutang",
        buttonLabel = "Simpan penyesuaian",
        heroIcon = OwnerIcons.SlidersAdjust,
        heroTitle = "Sesuaikan saldo hutang",
        heroSubtitle = "Khusus Owner untuk koreksi saldo hutang supplier yang tercatat di log audit.",
        heroChecks = listOf(
            "Pilih supplier lalu tentukan faktur terkait bila ada",
            "Isi nominal koreksi dan alasan perubahan",
            "Periksa ringkasan saldo sebelum menyimpan"
        ),
        isSaveEnabled = isSaveEnabled,
        isSaving = isSaving,
        backTestTag = "adjustment-supplier-debt-back-btn",
        saveButtonTestTag = "adjustment-supplier-debt-submit-btn",
        loadingTestTag = "adjustment-supplier-debt-loading",
        onBack = onBack,
        onSubmit = onSubmit,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-penyesuaian-hutang-screen")
    ) { isTablet ->
        val fieldGap = if (isTablet) 16.dp else 20.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            SelectField(
                label = "Supplier",
                value = selectedSupplier?.name,
                placeholder = "Pilih supplier",
                onClick = onOpenSupplierPicker,
                testTag = "adjustment-supplier-debt-supplier-field"
            )
            if (selectedSupplier != null) {
                Text(
                    text = buildString {
                        append(selectedSupplier.phone?.takeIf(String::isNotBlank) ?: "Tanpa no. telepon")
                        if (currentRemaining > BigDecimal.ZERO) {
                            append(" \u00B7 Saldo aktif ${formatRupiahWhole(currentRemaining)}")
                        }
                    },
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (selectedSupplier != null && (isLoadingDebts || activeDebts.isNotEmpty())) {
                Spacer(modifier = Modifier.height(fieldGap))
                SelectField(
                    label = "Faktur aktif terkait (opsional)",
                    value = when {
                        isLoadingDebts -> "Memuat daftar faktur..."
                        selectedDebt != null -> "$referenceInput (${formatRupiahWhole(selectedDebt.remainingAmount)})"
                        else -> null
                    },
                    placeholder = "Pilih dari ${activeDebts.size} faktur berjalan",
                    onClick = { if (!isLoadingDebts) onOpenDebtPicker() },
                    testTag = "adjustment-supplier-debt-invoice-picker"
                )
                if (selectedDebt != null) {
                    Text(
                        text = "Hapus pilihan faktur",
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand
                        ),
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onClearSelectedDebt
                            )
                            .testTag("adjustment-supplier-debt-clear-invoice")
                    )
                }
            }

            Spacer(modifier = Modifier.height(fieldGap))

            MoneyField(
                label = "Nominal penyesuaian",
                digits = amountDigits,
                onDigitsChange = onAmountChanged,
                placeholder = "0",
                testTag = "adjustment-supplier-debt-amount-field"
            )

            Spacer(modifier = Modifier.height(10.dp))

            ReceivableQuickAmountRow(
                currentDigits = amountDigits,
                onDigitsChanged = onAmountChanged,
                testTagPrefix = "adjustment-supplier-debt-quick"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Referensi faktur / dokumen",
                value = referenceInput,
                onValueChange = onReferenceChanged,
                placeholder = "Contoh: KOREKSI-SUP-01 atau nomor faktur",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                testTag = "adjustment-supplier-debt-reference-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Alasan penyesuaian",
                value = reasonInput,
                onValueChange = onReasonChanged,
                placeholder = "Jelaskan alasan koreksi saldo hutang supplier...",
                singleLine = false,
                fieldHeight = 96.dp,
                testTag = "adjustment-supplier-debt-reason-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            ReceivableDatePairFields(
                debtDateLabel = "Tanggal efektif",
                debtDate = debtDate,
                dueDate = dueDate,
                tenorDays = tenorDays,
                onPickDebtDate = onPickDebtDate,
                onPickDueDate = onPickDueDate,
                debtDateTestTag = "adjustment-supplier-debt-date",
                dueDateTestTag = "adjustment-supplier-debt-due-date"
            )

            Spacer(modifier = Modifier.height(24.dp))

            ReceivableFormLedgerSummary(
                title = "Ringkasan penyesuaian",
                lines = listOf(
                    ReceivableSummaryLedgerLine(
                        label = "Supplier",
                        value = selectedSupplier?.name ?: "Belum dipilih",
                        valueColor = if (selectedSupplier != null) Ink else Muted,
                        testTag = "adjustment-supplier-debt-summary-supplier"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Saldo aktif saat ini",
                        value = formatRupiahWhole(currentRemaining),
                        testTag = "adjustment-supplier-debt-summary-current"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Referensi",
                        value = referenceInput.trim().ifEmpty { "-" },
                        valueColor = if (referenceInput.isNotBlank()) Ink else Muted,
                        testTag = "adjustment-supplier-debt-summary-reference"
                    )
                ),
                finalLabel = "Nominal penyesuaian",
                finalValue = formatRupiahWhole(parsedAmount),
                finalValueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Ink,
                finalTestTag = "adjustment-supplier-debt-summary-amount"
            )
        }
    }
}

@Preview(
    name = "Owner Penyesuaian Hutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenyesuaianHutangPhonePreview() {
    DagaraTheme {
        OwnerPenyesuaianHutangRoute(
            uiState = SupplierDebtUiState(
                suppliers = listOf(sampleReferenceOwnerDebtSupplier()),
                supplierActiveDebts = sampleReferenceOwnerSupplierPayables().take(1),
                adjustmentSupplierId = "sup-1",
                adjustmentAmountInput = "350000",
                adjustmentReferenceInput = "PO-20261115-001",
                adjustmentReasonInput = "Potongan retur barang rusak sesuai kesepakatan supplier",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2027-01-01"
            ),
            onOpenSupplierPicker = {},
            onOpenDebtPicker = {},
            onClearSelectedDebt = {},
            onAmountChanged = {},
            onReferenceChanged = {},
            onReasonChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {}
        )
    }
}

@Preview(
    name = "Owner Penyesuaian Hutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPenyesuaianHutangTabletPreview() {
    DagaraTheme {
        OwnerPenyesuaianHutangRoute(
            uiState = SupplierDebtUiState(
                suppliers = listOf(sampleReferenceOwnerDebtSupplier()),
                supplierActiveDebts = sampleReferenceOwnerSupplierPayables().take(1),
                adjustmentSupplierId = "sup-1",
                adjustmentAmountInput = "350000",
                adjustmentReferenceInput = "PO-20261115-001",
                adjustmentReasonInput = "Potongan retur barang rusak sesuai kesepakatan supplier",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2027-01-01"
            ),
            onOpenSupplierPicker = {},
            onOpenDebtPicker = {},
            onClearSelectedDebt = {},
            onAmountChanged = {},
            onReferenceChanged = {},
            onReasonChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {}
        )
    }
}
