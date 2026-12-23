package id.dagara.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import id.dagara.app.R
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.repository.v1.BankAccountRepository
import id.dagara.app.data.repository.v1.DocumentSettingsRepository
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.repository.v1.TerminalRepository
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination

@Composable
fun AdminSettingsScreen(
    name: String,
    role: String,
    storeSettingsRepository: StoreSettingsRepository,
    localAppSettingsDataSource: LocalAppSettingsDataSource,
    onDashboardClick: () -> Unit = {},
    onProductsClick: () -> Unit = {},
    onAddProductClick: () -> Unit = {},
    onProductCategoriesClick: () -> Unit = {},
    onProductUnitsClick: () -> Unit = {},
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit = {},
    onStockOpnameFormClick: () -> Unit = {},
    onIncomingGoodsClick: () -> Unit = {},
    onIncomingGoodsFormClick: () -> Unit = {},
    onSuppliersClick: () -> Unit = onIncomingGoodsClick,
    onPurchaseHistoryClick: () -> Unit = onIncomingGoodsClick,
    onStockReportClick: () -> Unit = onReportsClick,
    onSupplierDebtsClick: () -> Unit = {},
    onCashSessionHistoryClick: () -> Unit = onCashReconciliationClick,
    onCashReconciliationDetailClick: () -> Unit = onCashReconciliationClick,
    onCashExpensesClick: () -> Unit = onCashReconciliationClick,
    onReceivablesClick: () -> Unit = {},
    onReceivablePaymentsClick: () -> Unit = onReceivablesClick,
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onUserManagementClick: () -> Unit = {},
    onSecurityLogClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    initialPage: SettingsPage? = null,
    onBackToPrevious: (() -> Unit)? = null,
    onLogout: () -> Unit = {},
    terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    terminalRepository: TerminalRepository? = null,
    receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    tenantIdProvider: () -> String? = { null },
    bankAccountRepository: BankAccountRepository? = null,
    documentSettingsRepository: DocumentSettingsRepository? = null,
    pinLockDeps: SettingsPinLockDeps = SettingsPinLockDeps(),
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            storeSettingsRepository = storeSettingsRepository,
            localAppSettingsDataSource = localAppSettingsDataSource,
            terminalReceiptSequenceManager = terminalReceiptSequenceManager,
            userRole = role,
            pinUnlockService = pinLockDeps.pinUnlockService,
            authRepository = pinLockDeps.authRepository,
            idleLockTracker = pinLockDeps.idleLockTracker,
            isPinConfirmedProvider = pinLockDeps.isPinConfirmedProvider,
            markPinConfirmedAction = pinLockDeps.markPinConfirmedAction,
            terminalRepository = terminalRepository,
            receiptMediaLocalCache = receiptMediaLocalCache,
            tenantIdProvider = tenantIdProvider,
            bankAccountRepository = bankAccountRepository,
        )
    )
) {
    val context = LocalContext.current
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
    val documentSettingsViewModel: DocumentSettingsViewModel? = documentSettingsRepository?.let { repo ->
        viewModel(factory = DocumentSettingsViewModel.factory(repo))
    }
    val documentSettingsActions = documentSettingsViewModel?.let { docVm ->
        val docState by docVm.uiState.collectAsStateWithLifecycle()
        DocumentSettingsActions(
            state = docState,
            onRetry = docVm::load,
            onInvoiceFooterChanged = docVm::onInvoiceFooterChanged,
            onAddTerm = docVm::addInvoiceTerm,
            onUpdateTerm = docVm::updateInvoiceTerm,
            onRemoveTerm = docVm::removeInvoiceTerm,
            onAddFleet = docVm::addFleetOption,
            onUpdateFleet = docVm::updateFleetOption,
            onRemoveFleet = docVm::removeFleetOption,
            onAddInstruction = docVm::addDriverInstruction,
            onUpdateInstruction = docVm::updateDriverInstruction,
            onRemoveInstruction = docVm::removeDriverInstruction,
            onSave = docVm::save,
        )
    }
    var selectedPage by rememberSaveable(initialPage) { mutableStateOf(initialPage ?: SettingsPage.STORE) }
    val activeDestination = when (selectedPage) {
        SettingsPage.STORE -> AdminDestination.StoreSettings
        SettingsPage.DEVICE -> AdminDestination.DeviceSettings
        SettingsPage.RECEIPT -> AdminDestination.ReceiptSettings
    }

    AdminDashboardShell(
        userName = name,
        role = role,
        activeDestination = activeDestination,
        pageTitle = selectedPage.title,
        onBack = onBackToPrevious,
        showBottomBar = false,
        onDashboardClick = onDashboardClick,
        onProductsClick = onProductsClick,
        onAddProductClick = onAddProductClick,
        onProductCategoriesClick = onProductCategoriesClick,
        onProductUnitsClick = onProductUnitsClick,
        onCashReconciliationClick = onCashReconciliationClick,
        onSalesTransactionsClick = onSalesTransactionsClick,
        onReportsClick = onReportsClick,
        onPriceManagementClick = onPriceManagementClick,
        onStockOpnameClick = onStockOpnameClick,
        onStockOpnameFormClick = onStockOpnameFormClick,
        onIncomingGoodsClick = onIncomingGoodsClick,
        onIncomingGoodsFormClick = onIncomingGoodsFormClick,
        onSuppliersClick = onSuppliersClick,
        onPurchaseHistoryClick = onPurchaseHistoryClick,
        onStockReportClick = onStockReportClick,
        onSupplierDebtsClick = onSupplierDebtsClick,
        onCashSessionHistoryClick = onCashSessionHistoryClick,
        onCashReconciliationDetailClick = onCashReconciliationDetailClick,
        onCashExpensesClick = onCashExpensesClick,
        onReceivablesClick = onReceivablesClick,
        onReceivablePaymentsClick = onReceivablePaymentsClick,
        onCustomersClick = onCustomersClick,
        onOperationalAuditClick = onOperationalAuditClick,
        onUserManagementClick = onUserManagementClick,
        onSecurityLogClick = onSecurityLogClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
        onLogout = onLogout
    ) { contentModifier ->
        SharedSettingsScreen(
            role = role,
            selectedPage = selectedPage,
            onPageSelected = { selectedPage = it },
            onPageBack = { onBackToPrevious?.invoke() },
            uiState = uiState,
            onReload = viewModel::reload,
            onSaveStoreSettings = viewModel::saveStoreSettings,
            onSaveLocalPreferences = viewModel::saveLocalPreferences,
            onStoreNameChanged = viewModel::onStoreNameChanged,
            onBranchLabelChanged = viewModel::onBranchLabelChanged,
            onAddressChanged = viewModel::onAddressChanged,
            onPhoneChanged = viewModel::onPhoneChanged,
            onReceiptHeaderChanged = viewModel::onReceiptHeaderChanged,
            onReceiptFooterChanged = viewModel::onReceiptFooterChanged,
            onTaxEnabledChanged = viewModel::onTaxEnabledChanged,
            onTaxRateChanged = viewModel::onTaxRateChanged,
            onTaxModeChanged = viewModel::onTaxModeChanged,
            onTaxLabelChanged = viewModel::onTaxLabelChanged,
            onStoreNpwpChanged = viewModel::onStoreNpwpChanged,
            onCashierDiscountLimitChanged = viewModel::onCashierDiscountLimitChanged,
            onCashRoundingUnitChanged = viewModel::onCashRoundingUnitChanged,
            onCashRoundingRuleChanged = viewModel::onCashRoundingRuleChanged,
            onOfflinePinValidDaysChanged = viewModel::onOfflinePinValidDaysChanged,
            onManagerApprovalTtlChanged = viewModel::onManagerApprovalTtlChanged,
            onUpdateTenantName = viewModel::updateTenantName,
            onPrinterSizeChanged = viewModel::onPrinterSizeChanged,
            onCashToleranceChanged = viewModel::onCashToleranceChanged,
            onAutoLockMinutesChanged = viewModel::onAutoLockMinutesChanged,
            onOwnerBiometricUnlockChanged = viewModel::onOwnerBiometricUnlockChanged,
            onDismissPinSetupDialog = viewModel::dismissPinSetupDialog,
            onSubmitCreatePinForLock = viewModel::submitCreatePinForScreenLock,
            onSubmitVerifyExistingPinForLock = viewModel::submitVerifyExistingPinForScreenLock,
            onAutoPrintReceiptChanged = viewModel::onAutoPrintReceiptChanged,
            onSelectPrinter = {
                if (launchAndroidPrintDialog(context, uiState.printerSize)) {
                    viewModel.onPrinterFrameworkOpened()
                } else {
                    viewModel.onPrinterFrameworkFailed()
                }
            },
            onPrinterConnectionTypeChanged = viewModel::onPrinterConnectionTypeChanged,
            onPrinterDeviceSelected = viewModel::onPrinterDeviceSelected,
            onAutoCutPaperChanged = viewModel::onAutoCutPaperChanged,
            onOpenCashDrawerChanged = viewModel::onOpenCashDrawerChanged,
            onScannerSoundFeedbackChanged = viewModel::onScannerSoundFeedbackChanged,
            onScannerVibrateFeedbackChanged = viewModel::onScannerVibrateFeedbackChanged,
            onScanPrinters = { viewModel.scanPrinters(context) },
            onTestPrint = { viewModel.testPrint(context) },
            onTestCashDrawer = { viewModel.testCashDrawer(context) },
            onDismissMessage = viewModel::clearMessage,
            terminalActions = TerminalCardActions(
                onSyncTerminalStatus = viewModel::syncTerminalStatus,
                onTerminalCodeInputChanged = viewModel::onTerminalCodeInputChanged,
                onTerminalLabelInputChanged = viewModel::onTerminalLabelInputChanged,
                onRegisterTerminal = viewModel::registerTerminal,
                onReassignTerminal = viewModel::reassignTerminal,
                onDismissReassignWarning = viewModel::dismissReassignWarning,
                onCreateTerminal = viewModel::createTerminal,
                onRenameTerminal = viewModel::renameTerminal,
                onSetTerminalActive = viewModel::setTerminalActive,
                onOpenDeviceHistory = viewModel::openTerminalDeviceHistory,
                onLoadMoreDeviceHistory = viewModel::loadMoreTerminalDeviceHistory,
                onDismissDeviceHistory = viewModel::dismissTerminalDeviceHistory,
            ),
            receiptMediaActions = ReceiptMediaActions(
                onUploadLogo = { uri -> viewModel.uploadReceiptLogo(context, uri) },
                onDeleteLogo = viewModel::deleteReceiptLogo,
                onToggleShowLogoOnReceipt = viewModel::onToggleShowLogoOnReceipt,
                onUploadQris = { uri -> viewModel.uploadQris(context, uri) },
                onDeleteQris = viewModel::deleteQris,
                onDismissQrisWarning = viewModel::dismissQrisWarning,
            ),
            bankAccountActions = BankAccountActions(
                onRefresh = viewModel::loadBankAccounts,
                onCreate = viewModel::createBankAccount,
                onUpdate = viewModel::updateBankAccount,
                onDelete = viewModel::deleteBankAccount,
                onToggleShowOnReceipt = viewModel::toggleBankAccountShowOnReceipt,
                onMoveUp = { index -> viewModel.moveBankAccount(index, -1) },
                onMoveDown = { index -> viewModel.moveBankAccount(index, +1) },
            ),
            documentSettingsActions = documentSettingsActions,
            modifier = contentModifier
        )
    }
}
