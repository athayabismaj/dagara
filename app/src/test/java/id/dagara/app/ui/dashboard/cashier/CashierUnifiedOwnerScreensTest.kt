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
import id.dagara.app.ui.receivables.AdminReceivableScreen
import id.dagara.app.ui.customers.CustomerDetailUiState
import id.dagara.app.ui.customers.CustomerFormUiState
import id.dagara.app.ui.customers.CustomerListUiState
import id.dagara.app.ui.dashboard.owner.CustomerSortOrder
import id.dagara.app.ui.dashboard.owner.OwnerDetailPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerDetailPiutangRoute
import id.dagara.app.ui.dashboard.owner.OwnerPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerPembayaranPiutangRoute
import id.dagara.app.ui.dashboard.owner.OwnerPenawaranRoute
import id.dagara.app.ui.dashboard.owner.OwnerPiutangPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerSaldoAwalPiutangRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahPelangganRoute
import id.dagara.app.ui.dashboard.owner.sampleReferenceCustomers
import id.dagara.app.ui.dashboard.owner.sampleReferenceOwnerPembayaranPiutangState
import id.dagara.app.ui.dashboard.owner.sampleReferenceOwnerReceivables
import id.dagara.app.ui.dashboard.owner.sampleReferenceQuotationDetail
import id.dagara.app.ui.dashboard.owner.sampleReferenceQuotations
import id.dagara.app.ui.quotations.QuotationsUiState
import id.dagara.app.ui.receivables.ReceivableCustomerDetailUiState
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.TbterminalappTheme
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
        TbterminalappTheme {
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
        val sample = sampleReferenceOwnerReceivables()
        var backClicks = 0
        var customersClicks = 0
        var paymentsClicks = 0
        val visitedAdminDest = mutableListOf<AdminDestination>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAdminDestinationNavigator provides { dest -> visitedAdminDest.add(dest) }
            ) {
                CashierHostWrapper(
                    activeDestination = CashierDestination.Receivables,
                    showPhoneBottomBar = true,
                    onBack = { backClicks++ },
                    onCustomersClick = { customersClicks++ },
                    onReceivablePaymentsClick = { paymentsClicks++ },
                ) {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canAdjust = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    canAddOpeningBalance = false,
                    autoFocusSearch = false,
                )
                }
            }
        }

        // Bottom bar kasir tampil tanpa sidebar owner dan tanpa tombol back topbar (halaman utama kasir)
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-back-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-bottom-nav-menu").assertIsDisplayed()

        // Tombol pintasan top-of-list dihapus (dipindahkan ke FAB)
        composeRule.onNodeWithTag("cashier-receivables-shortcut-customers").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-receivables-shortcut-payments").assertDoesNotExist()

        // Buka FAB Speed Dial: Pelanggan & Riwayat pembayaran tersedia, Saldo awal & Penyesuaian tersembunyi
        composeRule.onNodeWithTag("receivable-speed-dial-fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-adjustment").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-customers").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-payments").assertIsDisplayed().performClick()

        assertEquals(1, customersClicks)
        assertEquals(1, paymentsClicks)
        assertEquals(0, backClicks)

        composeRule.onNodeWithTag("cashier-bottom-nav-menu").performClick()
        assertEquals(listOf(AdminDestination.MoreHub), visitedAdminDest)
        composeRule.onNodeWithText("Cek Stok").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneEmptyPiutangStillHidesBackButtonAndExposesCashierFabShortcuts() {
        var customersClicks = 0
        var paymentsClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = true,
                onCustomersClick = { customersClicks++ },
                onReceivablePaymentsClick = { paymentsClicks++ },
            ) {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = emptyList(),
                        total = 0L,
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canAdjust = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissMessage = {},
                    canAddOpeningBalance = false,
                    autoFocusSearch = false,
                )
            }
        }

        composeRule.onNodeWithTag("receivable-back-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-empty-action").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-customers").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-fab").performClick()
        composeRule.onNodeWithTag("receivable-speed-dial-payments").assertIsDisplayed().performClick()

        assertEquals(1, customersClicks)
        assertEquals(1, paymentsClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletPiutangShowsCashierSidebarHidesOwnerNavRailAndPhoneShortcuts() {
        val sample = sampleReferenceOwnerReceivables()
        var backClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = true,
                onBack = { backClicks++ },
            ) {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canAdjust = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false,
                )
            }
        }

        // Rail 4 menu kasir menggantikan OwnerTabletNavRail
        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()

        // Pintasan HP tidak muncul di tablet
        composeRule.onNodeWithTag("cashier-receivables-shortcut-customers").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-receivables-shortcut-payments").assertDoesNotExist()

        // Aksi adjustment disembunyikan untuk kasir, tombol back dihilangkan (halaman utama kasir)
        composeRule.onNodeWithTag("receivable-btn-adjustment").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-back-btn").assertDoesNotExist()
        assertEquals(0, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun ownerTabletPiutangStillShowsOwnerNavRailAndHidesCashierShortcuts() {
        val sample = sampleReferenceOwnerReceivables()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganRoute(
                    uiState = ReceivableUiState(
                        receivables = sample,
                        total = sample.size.toLong(),
                        page = 1,
                        totalPages = 1,
                        isLoading = false,
                    ),
                    canAdjust = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onQuickBillClick = {},
                    onCustomerDetailClick = {},
                    onBack = null,
                    onDashboardClick = {},
                    onDismissMessage = {},
                    autoFocusSearch = false,
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-back-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-btn-adjustment").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-receivables-shortcut-customers").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-speed-dial-customers").assertDoesNotExist()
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
        val sample = sampleReferenceOwnerReceivables()
        var detailBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.Receivables,
                showPhoneBottomBar = false,
                onBack = { detailBackClicks++ },
            ) {
                OwnerDetailPiutangRoute(
                    uiState = ReceivableCustomerDetailUiState(
                        isLoading = false,
                        receivables = sample.take(1),
                    ),
                    onRetry = {},
                    onPayAllClick = {},
                    onPayReceivable = {},
                    onQuickBillClick = {},
                    onDismissMessage = {},
                    onBack = { detailBackClicks++ },
                    onDashboardClick = {},
                    onReceivablesClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("receivable-detail-back-btn").performClick()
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
        val state = sampleReferenceOwnerPembayaranPiutangState()
        val withDetailOpen = state.copy(selectedPayment = state.payments.first())
        var backClicks = 0

        composeRule.setContent {
            CashierHostWrapper(
                activeDestination = CashierDestination.ReceivablePayments,
                showPhoneBottomBar = true,
                onBack = { backClicks++ },
            ) {
                OwnerPembayaranPiutangRoute(
                    uiState = withDetailOpen,
                    canReverse = false,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onDismissDetail = {},
                    onOpenReversal = {},
                    onReversalReasonChanged = {},
                    onDismissReversal = {},
                    onSubmitReversal = {},
                    onDismissReversalReceipt = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false,
                )
            }
        }

        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("payment-detail-reversal-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("payment-history-back-btn").performClick()
        assertEquals(1, backClicks)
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
    fun cashierReceivablesScreenSwitchesBetweenTagihanAndRiwayatBayarSubTabs() {
        val sampleReceivables = sampleReferenceOwnerReceivables()
        val samplePayments = sampleReferenceOwnerPembayaranPiutangState().payments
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
                ReceivablePage(sampleReceivables, sampleReceivables.size.toLong(), page, limit, 1)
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
        val fakeCustomerRepo = object : CustomerRepository {
            override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> =
                RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))
            override suspend fun getCustomerById(id: String): RepositoryResult<Customer> = error("unused")
            override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> = error("unused")
            override suspend fun updateCustomer(id: String, command: CustomerCommand): RepositoryResult<Customer> = error("unused")
            override suspend fun deactivateCustomer(id: String): RepositoryResult<Unit> = error("unused")
            override suspend fun activateCustomer(id: String): RepositoryResult<Customer> = error("unused")
        }

        composeRule.setContent {
            TbterminalappTheme {
                AdminReceivableScreen(
                    name = "Kasir Andi",
                    role = "KASIR",
                    receivableRepository = fakeReceivableRepo,
                    customerRepository = fakeCustomerRepo,
                    onDashboardClick = {},
                    onProductsClick = {},
                    onAddProductClick = {},
                    onProductCategoriesClick = {},
                    onProductUnitsClick = {},
                    onStockOpnameClick = {},
                    onStockOpnameFormClick = {},
                    onIncomingGoodsClick = {},
                    onIncomingGoodsFormClick = {},
                    onSupplierDebtsClick = {},
                    onReceivablesClick = {},
                    onLogout = {},
                )
            }
        }

        composeRule.onNodeWithTag("cashier-receivable-tab-bills").assertIsDisplayed()
        composeRule.onNodeWithTag("cashier-receivable-tab-payments").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-piutang-pelanggan-screen").assertIsDisplayed()

        // Pindah ke sub-tab Riwayat Bayar tetap berada di tab Piutang tanpa tombol back topbar
        composeRule.onNodeWithTag("cashier-receivable-tab-payments").performClick()
        composeRule.onNodeWithTag("owner-pembayaran-piutang-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("payment-history-back-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()

        // Kembali ke sub-tab Tagihan
        composeRule.onNodeWithTag("cashier-receivable-tab-bills").performClick()
        composeRule.onNodeWithTag("owner-piutang-pelanggan-screen").assertIsDisplayed()
    }
}
