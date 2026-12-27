package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirMenu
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
class KasirPiutangScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun CashierHostWrapper(content: @Composable () -> Unit) {
        DagaraTheme {
            KasirShell(userName = "Kasir Andi", role = "kasir", activeMenu = KasirMenu.LAPORAN, onLogout = {}) { content() }
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePiutangHasBackButtonAndCashierShortcutsWithoutAdjustment() {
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
                CashierHostWrapper {
                    PiutangScreen(
                        state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps),
                        showBackButton = true,
                        autoFocusSearch = false,
                        onBack = { backClicks++ },
                        onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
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

        // Tanpa sidebar owner; pulang lewat tombol kembali.
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()

        // FAB kasir langsung Tagih cepat, tanpa Saldo awal & Penyesuaian
        composeRule.onNodeWithTag("piutang-fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("piutang-fab-opening-balance").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-fab-adjustment").assertDoesNotExist()
        assertEquals(1, quickBillClicks)
        assertEquals(0, backClicks)

        composeRule.onNodeWithTag("piutang-back").performClick()
        assertEquals(1, backClicks)
        assertEquals(emptyList<AdminDestination>(), visitedAdminDest)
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
            CashierHostWrapper {
                PiutangScreen(
                    state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps).copy(customers = emptyList()),
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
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
            CashierHostWrapper {
                PiutangScreen(
                    state = samplePiutangUiState(PiutangTab.TAGIHAN, cashierCaps),
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = { backClicks++ },
                    onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("kasir-sidebar-full").assertIsDisplayed()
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
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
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
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDetailPiutangUsesCashierSidebarAndBackWorks() {
        var detailBackClicks = 0

        composeRule.setContent {
            CashierHostWrapper {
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

        composeRule.onNodeWithTag("kasir-sidebar-full").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-detail-back").performClick()
        assertEquals(1, detailBackClicks)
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
            CashierHostWrapper {
                PiutangScreen(
                    state = state,
                    showBackButton = false,
                    autoFocusSearch = false,
                    onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                    onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                    onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                    onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                    onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                    onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-payment-cancel-btn").assertDoesNotExist()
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

            override suspend fun getReceivablePaymentReceipt(paymentId: String) = error("unused")
            override suspend fun getReceivablePaymentDetail(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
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
                    today = { java.time.LocalDate.of(2026, 12, 27) },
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
        composeRule.onNodeWithTag("piutang-back").assertIsDisplayed()

        // Pindah ke tab Pembayaran: tombol kembali tetap ada.
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.onNodeWithTag("piutang-back").assertIsDisplayed()

        // Kembali ke tab Tagihan
        composeRule.onNodeWithTag("piutang-tab-tagihan").performClick()
        composeRule.onNodeWithTag("piutang-screen").assertIsDisplayed()
    }
}
