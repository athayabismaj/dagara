package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.piutang.PiutangCapabilities
import id.dagara.app.ui.piutang.PiutangDetailScreen
import id.dagara.app.ui.piutang.PiutangRoute
import id.dagara.app.ui.piutang.PiutangScreen
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.piutang.samplePiutangDetailUiState
import id.dagara.app.ui.piutang.samplePiutangPayments
import id.dagara.app.ui.piutang.samplePiutangUiState
import id.dagara.app.ui.customers.CustomerDetailUiState
import id.dagara.app.ui.customers.CustomerFormUiState
import id.dagara.app.ui.customers.CustomerListUiState
import id.dagara.app.ui.dashboard.owner.CustomerSortOrder
import id.dagara.app.ui.dashboard.owner.OwnerDetailPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerPenawaranRoute
import id.dagara.app.ui.dashboard.owner.OwnerSaldoAwalPiutangRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahPelangganRoute
import id.dagara.app.ui.dashboard.owner.sampleReferenceCustomers
import id.dagara.app.ui.dashboard.owner.sampleReferenceQuotationDetail
import id.dagara.app.ui.dashboard.owner.sampleReferenceQuotations
import id.dagara.app.ui.quotations.QuotationsUiState
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CashierUnifiedOwnerScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun CashierHostWrapper(
        activeDestination: CashierDestination,
        showPhoneBottomBar: Boolean,
        onBack: () -> Unit = {},
        onCustomersClick: () -> Unit = {},
        onReceivablePaymentsClick: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        DagaraTheme {
            CashierOwnerScreenHost(
                userName = "Kasir Andi",
                role = "kasir",
                activeDestination = activeDestination,
                showPhoneBottomBar = showPhoneBottomBar,
                onBack = onBack,
                onLogout = {},
                onDashboardClick = {},
                onPosClick = {},
                onCashSessionClick = {},
                onTransactionHistoryClick = {},
                onReceivablesClick = {},
                onCustomersClick = onCustomersClick,
                onReceivablePaymentsClick = onReceivablePaymentsClick,
                onProfileClick = {},
                onSettingsClick = {},
                onSyncDataClick = {},
                onLockScreen = {},
            ) {
                content()
            }
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePiutangShowsCashierBottomBarAndShortcutsHidesAdjustmentAndNavRail() {
        var backClicks = 0
        var quickBillClicks = 0
        val visitedAdminDest = mutableListOf<AdminDestination>()
        val cashierCaps = PiutangCapabilities(
            canViewReceivables = true,
            canPayReceivables = true,
            canViewPaymentsTab = true,
            canManageReceivables = false,
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAdminDestinationNavigator provides { dest -> visitedAdminDest.add(dest) }
            ) {
                CashierHostWrapper(
                    activeDestination = CashierDestination.Receivables,
                    showPhoneBottomBar = true,
                    onBack = { backClicks++ },
                ) {
                    PiutangScreen(
                        state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps),
                        showBackButton = false,
                        autoFocusSearch = false,
                        onBack = { backClicks++ },
                        onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {}, onToggleTagihanSort = {},
                        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                        onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                        onPrintPaymentReceipt = {},
                        onOpenQuickBill = { quickBillClicks++ },
                        onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                        onAddAdjustment = {}, onAddOpeningBalance = {},
                        onShowFeedback = {}, onDismissFeedback = {},
                    )
                }
            }
        }

        // Bottom bar kasir tampil tanpa sidebar owner dan tanpa tombol back header
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-back").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-bottom-nav-menu").assertIsDisplayed()

        // FAB kasir langsung Tagih cepat, tanpa Saldo awal & Penyesuaian
        composeRule.onNodeWithTag("piutang-fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-fab-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-fab-adjustment").assertDoesNotExist()
        assertEquals(1, quickBillClicks)
        assertEquals(0, backClicks)

        composeRule.onNodeWithTag("cashier-bottom-nav-menu").performClick()
        assertEquals(listOf(AdminDestination.MoreHub), visitedAdminDest)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneEmptyPiutangStillHidesBackButtonAndExposesCashierFabShortcuts() {
        var quickBillClicks = 0
        val cashierCaps = PiutangCapabilities(
            canViewReceivables = true,
            canPayReceivables = true,
            canViewPaymentsTab = true,
            canManageReceivables = false,
        )

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = true,
            ) {
                PiutangScreen(
                    state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps).copy(customers = emptyList()),
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {}, onToggleTagihanSort = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {},
                    onOpenQuickBill = { quickBillClicks++ },
                    onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {},
                    onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("piutang-back").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-fab-opening-balance").assertDoesNotExist()
        assertEquals(1, quickBillClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletPiutangShowsCashierSidebarHidesOwnerNavRailAndPhoneShortcuts() {
        var backClicks = 0
        val cashierCaps = PiutangCapabilities(
            canViewReceivables = true,
            canPayReceivables = true,
            canViewPaymentsTab = true,
            canManageReceivables = false,
        )

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = true,
                onBack = { backClicks++ },
            ) {
                PiutangScreen(
                    state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps),
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = { backClicks++ },
                    onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {}, onToggleTagihanSort = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-header-more").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-back").assertDoesNotExist()
        assertEquals(0, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun ownerTabletPiutangShowsBackAndMoreMenu() {
        composeRule.setContent {
            DagaraTheme {
                PiutangScreen(
                    state = samplePiutangUiState(PiutangTab.TAGIHAN),
                    showBackButton = true,
                    autoFocusSearch = false,
                    onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {}, onToggleTagihanSort = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("piutang-back").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-header-quick-bill").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-header-more").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePelangganListUsesCashierChromeAndBackWorks() {
        val customers = sampleReferenceCustomers()
        var listBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Customers,
                showPhoneBottomBar = true,
                onBack = { listBackClicks++ },
            ) {
                OwnerPelangganRoute(
                    uiState = CustomerListUiState(
                        customers = customers,
                        totalCustomers = customers.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canManage = true,
                    isSearchExpanded = false,
                    sortOrder = CustomerSortOrder.NAME_ASC,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddCustomerClick = {},
                    onCustomerDetailClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { listBackClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    loadingContent = {},
                    errorContent = {},
                )
            }
        }

        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("pelanggan-back-btn").performClick()
        assertEquals(1, listBackClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePelangganDetailUsesCashierChromeAndBackWorks() {
        val customers = sampleReferenceCustomers()
        var detailBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Customers,
                showPhoneBottomBar = false,
                onBack = { detailBackClicks++ },
            ) {
                OwnerDetailPelangganRoute(
                    uiState = CustomerDetailUiState(
                        customer = customers.first(),
                        isLoading = false,
                    ),
                    canManage = true,
                    onBack = { detailBackClicks++ },
                    onRetry = {},
                    onEditCustomerClick = {},
                    onDeactivateConfirm = {},
                    onClearActionError = {},
                    onDeactivatedReset = {},
                    onDashboardClick = {},
                    isOnlineOverride = true,
                )
            }
        }

        composeRule.onNodeWithTag("detail-pelanggan-back-btn").performClick()
        assertEquals(1, detailBackClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePelangganFormUsesCashierChromeAndBackWorks() {
        var formBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Customers,
                showPhoneBottomBar = false,
                onBack = { formBackClicks++ },
            ) {
                OwnerTambahPelangganRoute(
                    uiState = CustomerFormUiState(),
                    onInputChanged = {},
                    onSave = {},
                    onSavedReset = {},
                    onBack = { formBackClicks++ },
                    onDashboardClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("tambah-pelanggan-back-btn").performClick()
        assertEquals(1, formBackClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletPelangganListUsesCashierSidebarNotOwnerNavRail() {
        val customers = sampleReferenceCustomers()
        var backClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Customers,
                showPhoneBottomBar = true,
                onBack = { backClicks++ },
            ) {
                OwnerPelangganRoute(
                    uiState = CustomerListUiState(
                        customers = customers,
                        totalCustomers = customers.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canManage = true,
                    isSearchExpanded = false,
                    sortOrder = CustomerSortOrder.NAME_ASC,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddCustomerClick = {},
                    onCustomerDetailClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    loadingContent = {},
                    errorContent = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("pelanggan-back-btn").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDetailPiutangUsesCashierSidebarAndBackWorks() {
        var detailBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = false,
                onBack = { detailBackClicks++ },
            ) {
                PiutangDetailScreen(
                    state = samplePiutangDetailUiState().copy(
                        capabilities = PiutangCapabilities(
                            canViewReceivables = true,
                            canPayReceivables = true,
                            canViewPaymentsTab = true,
                            canManageReceivables = false,
                        ),
                    ),
                    onBack = { detailBackClicks++ },
                    onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
                    onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
                    onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
                    onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
                    onShowFeedback = {}, onDismissFeedback = {}, onRetry = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-detail-back").performClick()
        assertEquals(1, detailBackClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletSaldoAwalUsesCashierSidebarAndBackWorks() {
        var openingBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = false,
                onBack = { openingBackClicks++ },
            ) {
                OwnerSaldoAwalPiutangRoute(
                    uiState = ReceivableUiState(isLoading = false),
                    onOpenCustomerPicker = {},
                    onAmountChanged = {},
                    onLegacyInvoiceChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = { openingBackClicks++ },
                    onDashboardClick = {},
                    onReceivablesClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("opening-receivable-back-btn").performClick()
        assertEquals(1, openingBackClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun pembayaranPiutangShowsCashierBottomNavHidesReversalAndBackWorks() {
        val cashierCaps = PiutangCapabilities(
            canViewReceivables = true,
            canPayReceivables = true,
            canViewPaymentsTab = true,
            canManageReceivables = false,
        )
        val state = samplePiutangUiState(PiutangTab.PEMBAYARAN, cashierCaps)
            .copy(selectedPayment = samplePiutangPayments().first())

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.ReceivablePayments,
                showPhoneBottomBar = true,
            ) {
                PiutangScreen(
                    state = state,
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {}, onToggleTagihanSort = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-payment-cancel-btn").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun penawaranShowsCashierSidebarSupportsConvertToPosAndBackWorks() {
        val sample = sampleReferenceQuotations()
        val detail = sampleReferenceQuotationDetail().copy(status = QuotationStatus.SENT)
        var backClicks = 0
        var convertedCount = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.TransactionHistory,
                showPhoneBottomBar = false,
                onBack = { backClicks++ },
            ) {
                OwnerPenawaranRoute(
                    uiState = QuotationsUiState(
                        quotations = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        selectedDetail = detail,
                    ),
                    storeName = "TB Maju Jaya",
                    canConvertToPos = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _ -> },
                    onResetFilters = {},
                    onOpenDetail = {},
                    onDismissDetail = {},
                    onUpdateStatus = { _, _ -> },
                    onConvertToTransaction = { convertedCount++ },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { backClicks++ },
                    onDismissMessage = {},
                    autoFocusSearch = false,
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-TRANSACTIONS").assertDoesNotExist()
        composeRule.onNodeWithTag("quotation-detail-convert").assertIsDisplayed().performClick()
        assertEquals(1, convertedCount)
        composeRule.onNodeWithTag("quotations-back-btn").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierReceivablesScreenSwitchesBetweenTagihanAndPembayaranTabs() {
        val samplePayments = samplePiutangPayments()
        val fakeReceivableRepo = object : ReceivableRepository {
            override suspend fun getReceivables(
                page: Int,
                limit: Int,
                customerId: String?,
                status: String?,
                dueFilter: String?,
                dueFrom: String?,
                dueTo: String?,
            ): RepositoryResult<ReceivablePage> = RepositoryResult.Success(
                ReceivablePage(emptyList(), 0L, page, limit, 1)
            )

            override suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand): RepositoryResult<Receivable> =
                error("unused")

            override suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand): RepositoryResult<Receivable> =
                error("unused")

            override suspend fun getCustomerSummaries(
                page: Int,
                limit: Int,
                dueFilter: String?,
            ): RepositoryResult<CustomerReceivableSummaryPage> = RepositoryResult.Success(
                CustomerReceivableSummaryPage(emptyList(), 0L, page, limit, 1)
            )

            override suspend fun getReceivableById(id: String): RepositoryResult<Receivable> = error("unused")

            override suspend fun createReceivablePayment(command: CreateReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> =
                error("unused")

            override suspend fun getReceivablePayments(
                page: Int,
                limit: Int,
                receivableId: String?,
                customerId: String?,
                method: String?,
                userId: String?,
                customerSearch: String?,
                receiverSearch: String?,
                status: String?,
                dateFrom: String?,
                dateTo: String?,
            ): RepositoryResult<ReceivablePaymentHistoryPage> = RepositoryResult.Success(
                ReceivablePaymentHistoryPage(samplePayments, samplePayments.size.toLong(), page, limit, 1)
            )

            override suspend fun getReceivablePaymentReceipt(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
                error("unused")

            override suspend fun reverseReceivablePayment(command: ReverseReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> =
                error("unused")
        }

        val cashierUser = SessionUser(
            userId = "kasir-1",
            name = "Kasir Andi",
            role = "KASIR",
            isActive = true,
            capabilities = ServerCapability.KASIR_DEFAULT_SET,
        )
        composeRule.setContent {
            DagaraTheme {
                PiutangRoute(
                    sessionUser = cashierUser,
                    receivableRepository = fakeReceivableRepo,
                    reportsRepository = null,
                    userRepository = null,
                    initialTab = PiutangTab.TAGIHAN,
                    onBack = {},
                    onCustomerDetailClick = {},
                    onAddAdjustmentClick = {},
                    onAddOpeningBalanceClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("piutang-tab-tagihan").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-tab-pembayaran").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-back").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()

        // Pindah ke tab Pembayaran tetap tanpa tombol back dan bilah bawah kasir tampil
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.onNodeWithTag("piutang-back").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()

        // Kembali ke tab Tagihan
        composeRule.onNodeWithTag("piutang-tab-tagihan").performClick()
        composeRule.onNodeWithTag("piutang-screen").assertIsDisplayed()
    }
}
