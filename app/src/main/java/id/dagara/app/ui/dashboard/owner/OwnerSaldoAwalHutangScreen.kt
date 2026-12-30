package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Route Owner untuk halaman Saldo Awal Hutang Supplier:
 * mengikuti tata letak standar formulir Owner (selaras dengan Saldo Awal Piutang).
 */
@Composable
internal fun OwnerSaldoAwalHutangRoute(
    uiState: SupplierDebtUiState,
    onOpenSupplierPicker: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onLegacyInvoiceChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onNotesChanged: (String) -> Unit,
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

    val selectedSupplier = remember(uiState.suppliers, uiState.openingSupplierId) {
        uiState.suppliers.firstOrNull { it.id == uiState.openingSupplierId }
    }
    val currentRemaining = remember(uiState.payables, uiState.openingSupplierId) {
        uiState.payables
            .filter { it.supplierId == uiState.openingSupplierId }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.remainingAmount.coerceAtLeast(BigDecimal.ZERO)) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerSaldoAwalHutangScreen(
            selectedSupplier = selectedSupplier,
            currentRemaining = currentRemaining,
            amountDigits = uiState.openingAmountInput,
            legacyInvoiceInput = uiState.openingLegacyInvoiceInput,
            debtDate = uiState.openingDebtDateInput,
            dueDate = uiState.openingDueDateInput,
            notesInput = uiState.openingNotesInput,
            isSaving = uiState.isSubmittingOpeningBalance,
            onBack = navigateBack,
            onOpenSupplierPicker = onOpenSupplierPicker,
            onAmountChanged = onAmountChanged,
            onLegacyInvoiceChanged = onLegacyInvoiceChanged,
            onPickDebtDate = onPickDebtDate,
            onPickDueDate = onPickDueDate,
            onNotesChanged = onNotesChanged,
            onSubmit = onSubmit,
            onNavSelect = handleNavSelect
        )

        if (uiState.errorMessage != null) {
            FailureBox(
                message = uiState.errorMessage.orEmpty(),
                colors = rememberDagaraColors(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f),
                testTag = "opening-supplier-debt-error-toast",
                onClose = onDismissError,
            )
        }
    }
}

@Composable
internal fun OwnerSaldoAwalHutangScreen(
    selectedSupplier: Supplier?,
    currentRemaining: BigDecimal,
    amountDigits: String,
    legacyInvoiceInput: String,
    debtDate: String,
    dueDate: String,
    notesInput: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenSupplierPicker: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onLegacyInvoiceChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onNotesChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val parsedAmount = remember(amountDigits) { parseWholeRupiahInput(amountDigits) ?: BigDecimal.ZERO }
    val tenorDays = remember(debtDate, dueDate) { computeReceivableTenorDays(debtDate, dueDate) }
    val isSaveEnabled = selectedSupplier != null && parsedAmount > BigDecimal.ZERO && !isSaving
    val projectedTotal = remember(currentRemaining, parsedAmount) { currentRemaining.add(parsedAmount) }

    OwnerCatalogFormScaffold(
        pageTitle = "Saldo awal hutang",
        buttonLabel = "Simpan saldo awal",
        heroIcon = OwnerIcons.Wallet,
        heroTitle = "Catat saldo awal hutang",
        heroSubtitle = "Pindahkan sisa tagihan distributor atau supplier dari catatan lama ke pembukuan toko.",
        heroChecks = listOf(
            "Pilih supplier dan isi nominal saldo awal",
            "Atur tanggal pencatatan dan jatuh tempo",
            "Tambahkan nomor faktur lama bila diperlukan"
        ),
        isSaveEnabled = isSaveEnabled,
        isSaving = isSaving,
        backTestTag = "opening-supplier-debt-back-btn",
        saveButtonTestTag = "opening-supplier-debt-submit-btn",
        loadingTestTag = "opening-supplier-debt-loading",
        onBack = onBack,
        onSubmit = onSubmit,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-saldo-awal-hutang-screen")
    ) { isTablet ->
        val fieldGap = if (isTablet) 16.dp else 20.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            SelectField(
                label = "Supplier",
                value = selectedSupplier?.name,
                placeholder = "Pilih supplier",
                onClick = onOpenSupplierPicker,
                testTag = "opening-supplier-debt-supplier-field"
            )
            if (selectedSupplier != null) {
                Text(
                    text = buildString {
                        append(selectedSupplier.phone?.takeIf(String::isNotBlank) ?: "Tanpa no. telepon")
                        if (currentRemaining > BigDecimal.ZERO) {
                            append(" \u00B7 Hutang saat ini ${formatRupiahWhole(currentRemaining)}")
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

            Spacer(modifier = Modifier.height(fieldGap))

            MoneyField(
                label = "Nominal saldo awal",
                digits = amountDigits,
                onDigitsChange = onAmountChanged,
                placeholder = "0",
                testTag = "opening-supplier-debt-amount-field"
            )

            Spacer(modifier = Modifier.height(10.dp))

            ReceivableQuickAmountRow(
                currentDigits = amountDigits,
                onDigitsChanged = onAmountChanged,
                testTagPrefix = "opening-supplier-debt-quick"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Nomor faktur lama",
                optional = true,
                value = legacyInvoiceInput,
                onValueChange = onLegacyInvoiceChanged,
                placeholder = "Contoh: INV-SUP-2025-018",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                testTag = "opening-supplier-debt-invoice-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            ReceivableDatePairFields(
                debtDateLabel = "Tanggal catat",
                debtDate = debtDate,
                dueDate = dueDate,
                tenorDays = tenorDays,
                onPickDebtDate = onPickDebtDate,
                onPickDueDate = onPickDueDate,
                debtDateTestTag = "opening-supplier-debt-date",
                dueDateTestTag = "opening-supplier-debt-due-date"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Catatan",
                optional = true,
                value = notesInput,
                onValueChange = onNotesChanged,
                placeholder = "Keterangan tambahan saldo awal hutang...",
                singleLine = false,
                fieldHeight = 96.dp,
                testTag = "opening-supplier-debt-notes-field"
            )

            Spacer(modifier = Modifier.height(24.dp))

            ReceivableFormLedgerSummary(
                title = "Ringkasan pencatatan",
                lines = listOf(
                    ReceivableSummaryLedgerLine(
                        label = "Supplier",
                        value = selectedSupplier?.name ?: "Belum dipilih",
                        valueColor = if (selectedSupplier != null) Ink else Muted,
                        testTag = "opening-supplier-debt-summary-supplier"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Hutang saat ini",
                        value = formatRupiahWhole(currentRemaining),
                        testTag = "opening-supplier-debt-summary-current"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Saldo awal baru",
                        value = "+${formatRupiahWhole(parsedAmount)}",
                        valueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Muted,
                        testTag = "opening-supplier-debt-summary-added"
                    )
                ),
                finalLabel = "Total hutang baru",
                finalValue = formatRupiahWhole(projectedTotal),
                finalValueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Ink,
                finalTestTag = "opening-supplier-debt-summary-total"
            )
        }
    }
}

internal fun sampleReferenceOwnerDebtSupplier(): Supplier = Supplier(
    id = "sup-1",
    name = "PT Semen Nusantara",
    phone = "021-5550-8899",
    address = "Jl. Industri Raya No. 45",
    paymentTermDays = 30,
    isActive = true,
    createdAt = "2026-01-10T08:00:00Z",
    updatedAt = "2026-11-20T10:00:00Z"
)

internal fun sampleReferenceOwnerSupplierPayables(
    today: LocalDate = LocalDate.of(2026, 12, 2)
): List<SupplierPayable> = listOf(
    SupplierPayable(
        id = "sp-1",
        supplierId = "sup-1",
        supplierName = "PT Semen Nusantara",
        purchaseId = "PO-20261115-001",
        amount = BigDecimal("4500000"),
        paidAmount = BigDecimal("1500000"),
        remainingAmount = BigDecimal("3000000"),
        dueDate = today.minusDays(4).toString(),
        status = "sebagian",
        createdAt = "2026-11-15T09:00:00Z"
    ),
    SupplierPayable(
        id = "sp-2",
        supplierId = "sup-1",
        supplierName = "PT Semen Nusantara",
        purchaseId = "PO-20261124-004",
        amount = BigDecimal("1800000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1800000"),
        dueDate = today.plusDays(6).toString(),
        status = "belum_lunas",
        createdAt = "2026-11-24T11:30:00Z"
    ),
    SupplierPayable(
        id = "sp-3",
        supplierId = "sup-2",
        supplierName = "CV Baja Makmur",
        purchaseId = "PO-20261128-002",
        amount = BigDecimal("2250000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("2250000"),
        dueDate = today.toString(),
        status = "belum_lunas",
        createdAt = "2026-11-28T14:20:00Z"
    ),
    SupplierPayable(
        id = "sp-4",
        supplierId = "sup-3",
        supplierName = "UD Pipa Sejahtera",
        purchaseId = "PO-20261129-007",
        amount = BigDecimal("1150000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1150000"),
        dueDate = today.plusDays(12).toString(),
        status = "belum_lunas",
        createdAt = "2026-11-29T10:15:00Z"
    ),
    SupplierPayable(
        id = "sp-5",
        supplierId = "sup-4",
        supplierName = "PT Cat Warna Indah",
        purchaseId = "PO-20261110-003",
        amount = BigDecimal("1600000"),
        paidAmount = BigDecimal("1600000"),
        remainingAmount = BigDecimal.ZERO,
        dueDate = today.minusDays(10).toString(),
        status = "lunas",
        createdAt = "2026-11-10T08:45:00Z"
    )
)

@Preview(
    name = "Owner Saldo Awal Hutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerSaldoAwalHutangPhonePreview() {
    DagaraTheme {
        OwnerSaldoAwalHutangRoute(
            uiState = SupplierDebtUiState(
                suppliers = listOf(sampleReferenceOwnerDebtSupplier()),
                payables = sampleReferenceOwnerSupplierPayables().take(2),
                openingSupplierId = "sup-1",
                openingAmountInput = "750000",
                openingLegacyInvoiceInput = "INV-SUP-2025-018",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2027-01-01"
            ),
            onOpenSupplierPicker = {},
            onAmountChanged = {},
            onLegacyInvoiceChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onNotesChanged = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {}
        )
    }
}

@Preview(
    name = "Owner Saldo Awal Hutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerSaldoAwalHutangTabletPreview() {
    DagaraTheme {
        OwnerSaldoAwalHutangRoute(
            uiState = SupplierDebtUiState(
                suppliers = listOf(sampleReferenceOwnerDebtSupplier()),
                payables = sampleReferenceOwnerSupplierPayables().take(2),
                openingSupplierId = "sup-1",
                openingAmountInput = "750000",
                openingLegacyInvoiceInput = "INV-SUP-2025-018",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2027-01-01"
            ),
            onOpenSupplierPicker = {},
            onAmountChanged = {},
            onLegacyInvoiceChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onNotesChanged = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {}
        )
    }
}
