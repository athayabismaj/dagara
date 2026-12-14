package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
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
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

/**
 * Route Owner untuk halaman Saldo Awal Piutang:
 * mengikuti tata letak standar formulir Owner (header hijau 160dp di ponsel, panel kiri hijau 400dp
 * + NavRail di tablet, input tanpa kartu bertumpuk, ringkasan pencatatan, dan tombol simpan lengket).
 */
@Composable
internal fun OwnerSaldoAwalPiutangRoute(
    uiState: ReceivableUiState,
    onOpenCustomerPicker: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onLegacyInvoiceChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onNotesChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismissError: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val cashierChrome = LocalCashierScreenChrome.current
    val navigateBack: () -> Unit = pageBack ?: cashierChrome?.onBack ?: onBack ?: onReceivablesClick
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                onReceivablesClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    val selectedCustomer = remember(uiState.customers, uiState.openingCustomerId) {
        uiState.customers.firstOrNull { it.id == uiState.openingCustomerId }
    }
    val customerSummary = remember(uiState.customerSummaries, uiState.openingCustomerId) {
        uiState.customerSummaries.firstOrNull { it.customerId == uiState.openingCustomerId }
    }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerSaldoAwalPiutangScreen(
            selectedCustomer = selectedCustomer,
            currentRemaining = customerSummary?.totalRemaining ?: BigDecimal.ZERO,
            amountDigits = uiState.openingAmountInput,
            legacyInvoiceInput = uiState.openingLegacyInvoiceInput,
            debtDate = uiState.openingDebtDateInput,
            dueDate = uiState.openingDueDateInput,
            notesInput = uiState.openingNotesInput,
            isSaving = uiState.isSubmittingOpeningBalance,
            onBack = navigateBack,
            onOpenCustomerPicker = onOpenCustomerPicker,
            onAmountChanged = onAmountChanged,
            onLegacyInvoiceChanged = onLegacyInvoiceChanged,
            onPickDebtDate = onPickDebtDate,
            onPickDueDate = onPickDueDate,
            onNotesChanged = onNotesChanged,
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
                    .testTag("opening-receivable-error-toast")
            )
        }
    }
}

@Composable
internal fun OwnerSaldoAwalPiutangScreen(
    selectedCustomer: Customer?,
    currentRemaining: BigDecimal,
    amountDigits: String,
    legacyInvoiceInput: String,
    debtDate: String,
    dueDate: String,
    notesInput: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenCustomerPicker: () -> Unit,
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
    val isSaveEnabled = selectedCustomer != null && parsedAmount > BigDecimal.ZERO && !isSaving
    val projectedTotal = remember(currentRemaining, parsedAmount) { currentRemaining.add(parsedAmount) }

    OwnerCatalogFormScaffold(
        pageTitle = "Saldo awal piutang",
        buttonLabel = "Simpan saldo awal",
        heroIcon = OwnerIcons.Wallet,
        heroTitle = "Catat saldo awal piutang",
        heroSubtitle = "Pindahkan sisa tagihan pelanggan dari catatan lama ke pembukuan toko.",
        heroChecks = listOf(
            "Pilih pelanggan dan isi nominal saldo awal",
            "Atur tanggal pencatatan dan jatuh tempo",
            "Tambahkan nomor nota lama bila diperlukan"
        ),
        isSaveEnabled = isSaveEnabled,
        isSaving = isSaving,
        backTestTag = "opening-receivable-back-btn",
        saveButtonTestTag = "opening-receivable-submit-btn",
        loadingTestTag = "opening-receivable-loading",
        onBack = onBack,
        onSubmit = onSubmit,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-saldo-awal-screen")
    ) { isTablet ->
        val fieldGap = if (isTablet) 16.dp else 20.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            SelectField(
                label = "Pelanggan",
                value = selectedCustomer?.name,
                placeholder = "Pilih pelanggan",
                onClick = onOpenCustomerPicker,
                testTag = "opening-receivable-customer-field"
            )
            if (selectedCustomer != null) {
                Text(
                    text = buildString {
                        append(selectedCustomer.phone?.takeIf(String::isNotBlank) ?: "Tanpa no. telepon")
                        if (currentRemaining > BigDecimal.ZERO) {
                            append(" \u00B7 Piutang saat ini ${formatRupiahWhole(currentRemaining)}")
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
                testTag = "opening-receivable-amount-field"
            )

            Spacer(modifier = Modifier.height(10.dp))

            ReceivableQuickAmountRow(
                currentDigits = amountDigits,
                onDigitsChanged = onAmountChanged,
                testTagPrefix = "opening-receivable-quick"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Nomor nota lama",
                optional = true,
                value = legacyInvoiceInput,
                onValueChange = onLegacyInvoiceChanged,
                placeholder = "Contoh: INV-2025-018",
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
                testTag = "opening-receivable-invoice-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            ReceivableDatePairFields(
                debtDateLabel = "Tanggal catat",
                debtDate = debtDate,
                dueDate = dueDate,
                tenorDays = tenorDays,
                onPickDebtDate = onPickDebtDate,
                onPickDueDate = onPickDueDate,
                debtDateTestTag = "opening-receivable-debt-date",
                dueDateTestTag = "opening-receivable-due-date"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Catatan",
                optional = true,
                value = notesInput,
                onValueChange = onNotesChanged,
                placeholder = "Keterangan tambahan piutang lama...",
                singleLine = false,
                fieldHeight = 96.dp,
                testTag = "opening-receivable-notes-field"
            )

            Spacer(modifier = Modifier.height(24.dp))

            ReceivableFormLedgerSummary(
                title = "Ringkasan pencatatan",
                lines = listOf(
                    ReceivableSummaryLedgerLine(
                        label = "Pelanggan",
                        value = selectedCustomer?.name ?: "Belum dipilih",
                        valueColor = if (selectedCustomer != null) Ink else Muted,
                        testTag = "opening-receivable-summary-customer"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Piutang saat ini",
                        value = formatRupiahWhole(currentRemaining),
                        testTag = "opening-receivable-summary-current"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Saldo awal baru",
                        value = "+${formatRupiahWhole(parsedAmount)}",
                        valueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Muted,
                        testTag = "opening-receivable-summary-added"
                    )
                ),
                finalLabel = "Total piutang baru",
                finalValue = formatRupiahWhole(projectedTotal),
                finalValueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Ink,
                finalTestTag = "opening-receivable-summary-total"
            )
        }
    }
}

@Preview(
    name = "Owner Saldo Awal Piutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerSaldoAwalPiutangPhonePreview() {
    TbterminalappTheme {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        OwnerSaldoAwalPiutangRoute(
            uiState = ReceivableUiState(
                customers = listOf(sampleCustomer),
                customerSummaries = listOf(
                    CustomerReceivableSummary(
                        customerId = "cust-1",
                        customerName = "TB Sumber Rejeki",
                        totalAmount = BigDecimal("2500000"),
                        totalPaid = BigDecimal("750000"),
                        totalRemaining = BigDecimal("1750000"),
                        unpaidCount = 1,
                        overdueCount = 1,
                        nearestDueDate = "2026-11-28"
                    )
                ),
                openingCustomerId = "cust-1",
                openingAmountInput = "500000",
                openingLegacyInvoiceInput = "INV-2025-018",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2026-12-16"
            ),
            onOpenCustomerPicker = {},
            onAmountChanged = {},
            onLegacyInvoiceChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onNotesChanged = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {}
        )
    }
}

@Preview(
    name = "Owner Saldo Awal Piutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerSaldoAwalPiutangTabletPreview() {
    TbterminalappTheme {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        OwnerSaldoAwalPiutangRoute(
            uiState = ReceivableUiState(
                customers = listOf(sampleCustomer),
                openingCustomerId = "cust-1",
                openingAmountInput = "500000",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2026-12-16"
            ),
            onOpenCustomerPicker = {},
            onAmountChanged = {},
            onLegacyInvoiceChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onNotesChanged = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {}
        )
    }
}
