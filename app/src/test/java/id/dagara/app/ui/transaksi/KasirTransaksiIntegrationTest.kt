package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryViewModel
import id.dagara.app.ui.offline.LocalPendingTransactionUi
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KasirTransaksiIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun cashierHistoryRendersPendingCardOfflineLabelAndTriggersSyncCallbacks() {
        var syncedId: Long? = null
        var syncAllClicked = false
        val pending = listOf(
            LocalPendingTransactionUi(
                localId = 42L,
                transactionCode = "LOK-2212-042",
                occurredAt = 1_766_373_300_000L,
                total = BigDecimal("150000"),
                paidAmount = BigDecimal("150000"),
                remainingAmount = BigDecimal.ZERO,
                syncStatus = SyncStatus.PENDING,
            )
        )

        composeRule.setContent {
            DagaraTheme {
                RiwayatPenjualanScreen(
                    state = RiwayatPenjualanUiState(
                        items = emptyList(),
                        localPendingTransactions = pending,
                        isLoading = false,
                        isOfflineData = true,
                        offlineDataLabel = "Data offline per 22 Des 10:15",
                        today = sampleToday,
                    ),
                    canViewReviewFlags = false,
                    showBackButton = false,
                    onBack = {},
                    onSearchQueryChange = {},
                    onApplyPeriod = { _, _, _ -> },
                    onSeeAllDates = {},
                    onApplyFilter = {},
                    onRemoveFilterChip = {},
                    onResetFilters = {},
                    onFilterDraftChanged = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onRefresh = null,
                    onDismissError = {},
                    onSaleClick = {},
                    onSyncLocalClick = { syncedId = it },
                    onSyncAllLocalClick = { syncAllClicked = true },
                    colors = LightDagaraColors,
                )
            }
        }

        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Data offline per 22 Des 10:15").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi Offline Belum Tersinkron").assertIsDisplayed()
        composeRule.onNodeWithText("LOK-2212-042").assertIsDisplayed()

        composeRule.onNodeWithText("Sinkronkan").performClick()
        assertEquals(42L, syncedId)

        composeRule.onNodeWithText("Sinkronkan Semua").performClick()
        assertTrue(syncAllClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierDetailStrukShowsOfflineLabelAndRequiresOwnerApprovalForVoidAndRefund() = runTest {
        val tx = CashTransactionDetail(
            id = "tx-kasir-1",
            receiptId = "STR-22122026-009",
            sessionId = "s-1",
            customerId = null,
            customerName = "Pelanggan umum",
            cashierName = "Rina",
            paymentMethods = listOf("CASH"),
            type = "SALE",
            status = "PAID",
            total = BigDecimal("125000"),
            paidAmount = BigDecimal("125000"),
            amountTendered = BigDecimal("150000"),
            changeAmount = BigDecimal("25000"),
            createdAt = "2026-12-22T09:15:00+07:00",
            items = listOf(
                CashTransactionItem(
                    productId = "p-1",
                    productName = "Beras 5 kg",
                    unitId = "u-1",
                    unitName = "sak",
                    quantity = BigDecimal.ONE,
                    priceAtTransaction = BigDecimal("125000"),
                    subtotal = BigDecimal("125000"),
                )
            ),
        )
        val proxy = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as CashReconciliationRepository
        val repo = object : CashReconciliationRepository by proxy {
            override suspend fun getActiveSession() = RepositoryResult.Success(null)
            override suspend fun getTransactions(
                page: Int,
                limit: Int,
                sessionId: String?,
                search: String?,
                receiptNumber: String?,
                cashierId: String?,
                customerId: String?,
                paymentMethod: String?,
                status: String?,
                startDate: String?,
                endDate: String?,
                flags: List<String>?,
                sort: String?,
                includeSummary: Boolean,
            ) = RepositoryResult.Success(
                id.dagara.app.data.model.CashTransactionPage(emptyList(), 0L, page, limit, 1)
            )
            override suspend fun getTransactions(
                page: Int,
                limit: Int,
                sessionId: String?,
                search: String?,
                receiptNumber: String?,
                cashierId: String?,
                customerId: String?,
                paymentMethod: String?,
                status: String?,
                startDate: String?,
                endDate: String?,
            ) = RepositoryResult.Success(
                id.dagara.app.data.model.CashTransactionPage(emptyList(), 0L, page, limit, 1)
            )
            override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> =
                RepositoryResult.Success(tx)
        }
        val approvalRepo = object : ManagerApprovalRepository {
            override suspend fun approvers(): NetworkResult<List<ApproverOption>> = NetworkResult.Success(emptyList())
            override suspend fun createApproval(
                command: CreateManagerApprovalCommand,
            ): NetworkResult<ApiResponse<ManagerApprovalGrant>> = error("unused")
        }
        val vm = CashierTransactionHistoryViewModel(
            repository = repo,
            actorRole = "KASIR",
        )
        vm.loadReceipt(tx.id)
        advanceUntilIdle()

        val kasirUser = SessionUser(userId = "u-kasir", name = "Rina", role = "KASIR", isActive = true)
        composeRule.setContent {
            DagaraTheme {
                val state by vm.uiState.collectAsState()
                DetailStrukRoute(
                    sessionUser = kasirUser,
                    uiState = state.copy(offlineDataLabel = "Data offline per 22 Des 10:15"),
                    managerApprovalRepository = approvalRepo,
                    onBack = {},
                    onRetry = {},
                    onShowVoid = vm::showVoidDialog,
                    onHideVoid = vm::hideVoidDialog,
                    onVoidReasonChanged = vm::onVoidReasonChanged,
                    onSubmitVoid = vm::submitVoid,
                    onShowRefund = vm::showRefundDialog,
                    onHideRefund = vm::hideRefundDialog,
                    onRefundReasonChanged = vm::onRefundReasonChanged,
                    onRefundDispositionChanged = vm::onRefundDispositionChanged,
                    onSubmitRefund = vm::submitRefund,
                    onApprovalGranted = vm::onManagerApprovalGranted,
                    onApprovalDismissed = vm::cancelManagerApproval,
                    onClearFeedback = vm::clearFeedback,
                )
            }
        }

        // Label offline tampil di Detail struk kasir
        composeRule.onNodeWithTag("detail-struk-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Data offline per 22 Des 10:15").assertIsDisplayed()

        // Alur Batalkan -> sheet alasan -> konfirmasi -> dialog Persetujuan pemilik diperlukan
        composeRule.onNodeWithTag("detail-struk-void-btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Void transaksi?").assertIsDisplayed()
        composeRule.onNodeWithText("Contoh: Salah input jumlah atau pelanggan batal beli", substring = true)
        vm.onVoidReasonChanged("Salah input harga barang")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Konfirmasi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Persetujuan pemilik diperlukan").assertIsDisplayed()
        composeRule.onNodeWithTag("approval-username-input").assertIsDisplayed()
        composeRule.onNodeWithTag("approval-pin-input").assertIsDisplayed()
        vm.cancelManagerApproval()
        vm.hideVoidDialog()
        composeRule.waitForIdle()

        // Alur Refund penuh -> sheet alasan -> konfirmasi -> dialog Persetujuan pemilik diperlukan
        composeRule.onNodeWithTag("detail-struk-refund-btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        vm.onRefundReasonChanged("Barang dikembalikan pelanggan")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Konfirmasi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Persetujuan pemilik diperlukan").assertIsDisplayed()
        composeRule.onNodeWithTag("approval-username-input").assertIsDisplayed()
        composeRule.onNodeWithTag("approval-pin-input").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierHistoryScreenDisplaysServerSummaryAndDailyTotalsOnlineAndHidesOffline() {
        val summary = HistoryListSummary(
            totalAmount = 650_000L,
            transactionCount = 4L,
            voidedCount = 1L,
            unpaidAmount = 150_000L,
            unpaidCount = 1L,
        )
        val dailyTotals = mapOf(
            "2026-12-22" to HistoryDailyTotal("2026-12-22", 650_000L, 4L, 1L),
        )
        var isOffline by androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            DagaraTheme {
                RiwayatPenjualanScreen(
                    state = RiwayatPenjualanUiState(
                        items = listOf(sampleSalesList().first()),
                        summary = if (isOffline) null else summary,
                        dailyTotals = if (isOffline) emptyMap() else dailyTotals,
                        totalCount = 4L,
                        isLoading = false,
                        isOfflineData = isOffline,
                        offlineDataLabel = if (isOffline) "Data offline per 22 Des 10:15" else null,
                        today = sampleToday,
                    ),
                    canViewReviewFlags = false,
                    showBackButton = false,
                    onBack = {},
                    onSearchQueryChange = {},
                    onApplyPeriod = { _, _, _ -> },
                    onSeeAllDates = {},
                    onApplyFilter = {},
                    onRemoveFilterChip = {},
                    onResetFilters = {},
                    onFilterDraftChanged = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onRefresh = null,
                    onDismissError = {},
                    onSaleClick = {},
                    colors = LightDagaraColors,
                )
            }
        }

        // Online: ringkasan server + voidedCount + total harian tampil.
        composeRule.onNodeWithText("Rp 650.000").assertIsDisplayed()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan · Rp 650.000").assertIsDisplayed()

        // Offline: nominal ringkasan & total harian disembunyikan, label offline tampil.
        isOffline = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 650.000").assertDoesNotExist()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan · Rp 650.000").assertDoesNotExist()
    }
}
