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
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.Receivable
import id.dagara.app.ui.common.parseWholeRupiahOrExactRemainingInput
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

/**
 * Route Owner untuk halaman Penyesuaian Piutang:
 * menggunakan scaffold formulir Owner yang seragam, pemilih pelanggan, pemilih nota aktif
 * (atau referensi manual), nominal koreksi, alasan audit, serta simulasi saldo akhir.
 */
@Composable
internal fun OwnerPenyesuaianPiutangRoute(
    uiState: ReceivableUiState,
    onOpenCustomerPicker: () -> Unit,
    onOpenInvoicePicker: () -> Unit,
    onClearSelectedInvoice: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onReasonChanged: (String) -> Unit,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    onSubmit: () -> Unit,
    onDismissError: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: onReceivablesClick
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

    val selectedCustomer = remember(uiState.customers, uiState.adjustmentCustomerId) {
        uiState.customers.firstOrNull { it.id == uiState.adjustmentCustomerId }
    }
    val customerSummary = remember(uiState.customerSummaries, uiState.adjustmentCustomerId) {
        uiState.customerSummaries.firstOrNull { it.customerId == uiState.adjustmentCustomerId }
    }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerPenyesuaianPiutangScreen(
            selectedCustomer = selectedCustomer,
            currentRemaining = customerSummary?.totalRemaining ?: BigDecimal.ZERO,
            activeInvoices = uiState.customerActiveInvoices,
            isLoadingInvoices = uiState.isLoadingCustomerInvoices,
            amountDigits = uiState.adjustmentAmountInput,
            prefilledRemaining = uiState.adjustmentPrefilledRemaining,
            referenceInput = uiState.adjustmentReferenceInput,
            reasonInput = uiState.adjustmentReasonInput,
            debtDate = uiState.adjustmentDebtDateInput,
            dueDate = uiState.adjustmentDueDateInput,
            isSaving = uiState.isSubmittingAdjustment,
            onBack = navigateBack,
            onOpenCustomerPicker = onOpenCustomerPicker,
            onOpenInvoicePicker = onOpenInvoicePicker,
            onClearSelectedInvoice = onClearSelectedInvoice,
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
                    .testTag("adjustment-receivable-error-toast")
            )
        }
    }
}

@Composable
internal fun OwnerPenyesuaianPiutangScreen(
    selectedCustomer: Customer?,
    currentRemaining: BigDecimal,
    activeInvoices: List<Receivable>,
    isLoadingInvoices: Boolean,
    amountDigits: String,
    prefilledRemaining: BigDecimal?,
    referenceInput: String,
    reasonInput: String,
    debtDate: String,
    dueDate: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenCustomerPicker: () -> Unit,
    onOpenInvoicePicker: () -> Unit,
    onClearSelectedInvoice: () -> Unit,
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
    val selectedInvoice = remember(activeInvoices, referenceInput) {
        activeInvoices.firstOrNull { inv ->
            resolveReceivableInvoiceDisplayTitle(inv).equals(referenceInput.trim(), ignoreCase = true) ||
                inv.legacyInvoiceNumber?.equals(referenceInput.trim(), ignoreCase = true) == true ||
                inv.transactionId?.equals(referenceInput.trim(), ignoreCase = true) == true
        }
    }
    val isSaveEnabled = selectedCustomer != null &&
        parsedAmount > BigDecimal.ZERO &&
        referenceInput.isNotBlank() &&
        reasonInput.isNotBlank() &&
        !isSaving

    OwnerCatalogFormScaffold(
        pageTitle = "Penyesuaian piutang",
        buttonLabel = "Simpan penyesuaian",
        heroIcon = OwnerIcons.SlidersAdjust,
        heroTitle = "Sesuaikan saldo piutang",
        heroSubtitle = "Khusus Owner untuk koreksi saldo piutang pelanggan yang tercatat di log audit.",
        heroChecks = listOf(
            "Pilih pelanggan lalu tentukan nota terkait bila ada",
            "Isi nominal koreksi dan alasan perubahan",
            "Periksa ringkasan saldo sebelum menyimpan"
        ),
        isSaveEnabled = isSaveEnabled,
        isSaving = isSaving,
        backTestTag = "adjustment-receivable-back-btn",
        saveButtonTestTag = "adjustment-receivable-submit-btn",
        loadingTestTag = "adjustment-receivable-loading",
        onBack = onBack,
        onSubmit = onSubmit,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-penyesuaian-piutang-screen")
    ) { isTablet ->
        val fieldGap = if (isTablet) 16.dp else 20.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            SelectField(
                label = "Pelanggan",
                value = selectedCustomer?.name,
                placeholder = "Pilih pelanggan",
                onClick = onOpenCustomerPicker,
                testTag = "adjustment-receivable-customer-field"
            )
            if (selectedCustomer != null) {
                Text(
                    text = buildString {
                        append(selectedCustomer.phone?.takeIf(String::isNotBlank) ?: "Tanpa no. telepon")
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

            if (selectedCustomer != null && (isLoadingInvoices || activeInvoices.isNotEmpty())) {
                Spacer(modifier = Modifier.height(fieldGap))
                SelectField(
                    label = "Nota aktif terkait (opsional)",
                    value = when {
                        isLoadingInvoices -> "Memuat daftar nota..."
                        selectedInvoice != null -> "$referenceInput (${formatRupiahWhole(selectedInvoice.remainingAmount)})"
                        else -> null
                    },
                    placeholder = "Pilih dari ${activeInvoices.size} nota berjalan",
                    onClick = { if (!isLoadingInvoices) onOpenInvoicePicker() },
                    testTag = "adjustment-receivable-invoice-picker"
                )
                if (selectedInvoice != null) {
                    Text(
                        text = "Hapus pilihan nota",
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
                                onClick = onClearSelectedInvoice
                            )
                            .testTag("adjustment-receivable-clear-invoice")
                    )
                }
            }

            Spacer(modifier = Modifier.height(fieldGap))

            MoneyField(
                label = "Nominal penyesuaian",
                digits = amountDigits,
                onDigitsChange = onAmountChanged,
                placeholder = "0",
                testTag = "adjustment-receivable-amount-field"
            )

            Spacer(modifier = Modifier.height(10.dp))

            ReceivableQuickAmountRow(
                currentDigits = amountDigits,
                onDigitsChanged = onAmountChanged,
                testTagPrefix = "adjustment-receivable-quick"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Referensi nota / dokumen",
                value = referenceInput,
                onValueChange = onReferenceChanged,
                placeholder = "Contoh: KOREKSI-01 atau nomor nota",
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
                testTag = "adjustment-receivable-reference-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            FormField(
                label = "Alasan penyesuaian",
                value = reasonInput,
                onValueChange = onReasonChanged,
                placeholder = "Jelaskan alasan koreksi saldo piutang...",
                singleLine = false,
                fieldHeight = 96.dp,
                testTag = "adjustment-receivable-reason-field"
            )

            Spacer(modifier = Modifier.height(fieldGap))

            ReceivableDatePairFields(
                debtDateLabel = "Tanggal efektif",
                debtDate = debtDate,
                dueDate = dueDate,
                tenorDays = tenorDays,
                onPickDebtDate = onPickDebtDate,
                onPickDueDate = onPickDueDate,
                debtDateTestTag = "adjustment-receivable-debt-date",
                dueDateTestTag = "adjustment-receivable-due-date"
            )

            Spacer(modifier = Modifier.height(24.dp))

            ReceivableFormLedgerSummary(
                title = "Ringkasan penyesuaian",
                lines = listOf(
                    ReceivableSummaryLedgerLine(
                        label = "Pelanggan",
                        value = selectedCustomer?.name ?: "Belum dipilih",
                        valueColor = if (selectedCustomer != null) Ink else Muted,
                        testTag = "adjustment-receivable-summary-customer"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Saldo aktif saat ini",
                        value = formatRupiahWhole(currentRemaining),
                        testTag = "adjustment-receivable-summary-current"
                    ),
                    ReceivableSummaryLedgerLine(
                        label = "Referensi",
                        value = referenceInput.trim().ifEmpty { "-" },
                        valueColor = if (referenceInput.isNotBlank()) Ink else Muted,
                        testTag = "adjustment-receivable-summary-reference"
                    )
                ),
                finalLabel = "Nominal penyesuaian",
                finalValue = formatRupiahWhole(parsedAmount),
                finalValueColor = if (parsedAmount > BigDecimal.ZERO) Brand else Ink,
                finalTestTag = "adjustment-receivable-summary-amount"
            )
        }
    }
}

@Preview(
    name = "Owner Penyesuaian Piutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenyesuaianPiutangPhonePreview() {
    TbterminalappTheme {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        OwnerPenyesuaianPiutangRoute(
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
                customerActiveInvoices = sampleReferenceOwnerReceivables().take(1),
                adjustmentCustomerId = "cust-1",
                adjustmentAmountInput = "250000",
                adjustmentReferenceInput = "TRX-20261120-001",
                adjustmentReasonInput = "Koreksi potongan harga transaksi proyek",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2026-12-16"
            ),
            onOpenCustomerPicker = {},
            onOpenInvoicePicker = {},
            onClearSelectedInvoice = {},
            onAmountChanged = {},
            onReferenceChanged = {},
            onReasonChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {}
        )
    }
}

@Preview(
    name = "Owner Penyesuaian Piutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPenyesuaianPiutangTabletPreview() {
    TbterminalappTheme {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        OwnerPenyesuaianPiutangRoute(
            uiState = ReceivableUiState(
                customers = listOf(sampleCustomer),
                adjustmentCustomerId = "cust-1",
                adjustmentAmountInput = "250000",
                adjustmentReferenceInput = "TRX-20261120-001",
                adjustmentReasonInput = "Koreksi potongan harga proyek",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2026-12-16"
            ),
            onOpenCustomerPicker = {},
            onOpenInvoicePicker = {},
            onClearSelectedInvoice = {},
            onAmountChanged = {},
            onReferenceChanged = {},
            onReasonChanged = {},
            onPickDebtDate = {},
            onPickDueDate = {},
            onSubmit = {},
            onDismissError = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {}
        )
    }
}
