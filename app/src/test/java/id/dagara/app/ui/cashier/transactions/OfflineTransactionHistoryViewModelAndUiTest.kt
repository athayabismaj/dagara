package id.dagara.app.ui.cashier.transactions

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.RoomTransactionHistoryCacheStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.mapper.toSettingEntity
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.decodeRoutePathSegment
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatSources
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatViewModel
import id.dagara.app.ui.kasir.riwayat.sort
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.detail.DetailStrukViewModel
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanViewModel
import java.io.IOException
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineTransactionHistoryViewModelAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: TbTerminalDatabase
    private lateinit var settingsDataSource: LocalAppSettingsDataSource
    private lateinit var cacheStore: RoomTransactionHistoryCacheStore
    private lateinit var offlineLoader: OfflineTransactionHistoryLoader
    private lateinit var networkConnectivity: FakeNetworkConnectivity
    private lateinit var backendHealthMonitor: BackendHealthMonitor
    private lateinit var offlineStatusRepository: OfflineStatusRepository
    private val viewModelStore = ViewModelStore()
    private val nowMillis = System.currentTimeMillis()
    private var activeUserId: String? = "kasir-1"
    private var vmCounter = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataSource = LocalAppSettingsDataSource(database.appSettingDao())
        cacheStore = RoomTransactionHistoryCacheStore(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            ownerUserIdProvider = { activeUserId },
            clockMillis = { nowMillis },
            ioDispatcher = Dispatchers.Unconfined,
        )
        offlineLoader = OfflineTransactionHistoryLoader(
            database = database,
            ownerUserIdProvider = { activeUserId },
            ownerNameProvider = { "Kasir Satu" },
            ioDispatcher = Dispatchers.Unconfined,
        )
        networkConnectivity = FakeNetworkConnectivity(initialOnline = true)
        backendHealthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    return Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ok")))
                }
            },
            networkMonitor = networkConnectivity,
            ioDispatcher = Dispatchers.Unconfined,
            clockMillis = { nowMillis },
        )
        backendHealthMonitor.markConnected()
        offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = networkConnectivity,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = settingsDataSource,
            syncQueueDao = database.syncQueueDao(),
            clockMillis = { nowMillis },
        )
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        database.close()
    }

    @Test
    fun cashierHistoryAndDetail_whenOfflineOrUnreachableOrOfflineOnly_useThePhoneWithoutAnyRequest() = runWithUnconfinedMain {
        seedCachedTransactionsForUser("kasir-1")
        val repo = RecordingFakeRepo()
        val history = cashierHistory(repo)
        val detail = detail(repo)
        val offlineStates: List<suspend () -> Unit> = listOf(
            { networkConnectivity.setOnline(false) },
            { networkConnectivity.setOnline(true); backendHealthMonitor.markUnreachable() },
            { backendHealthMonitor.markConnected(); database.appSettingDao().upsert(AppDataMode.OFFLINE_ONLY.toSettingEntity()) },
        )
        offlineStates.forEachIndexed { index, goOffline ->
            goOffline()
            // Sempat online sebentar di antara dua keadaan, jadi muat ulang otomatisnya diselesaikan dulu.
            withTimeout(5_000L) { detail.uiState.first { it.isNetworkOffline && !it.isLoading } }
            repo.resetCounts()
            history.seeAllDates(); history.awaitLoaded()
            detail.load("srv-cached-1"); detail.awaitLoaded()
            assertEquals("$index", 0, repo.getTransactionsCalls + repo.getTransactionByIdCalls)
            assertTrue(history.uiState.value.list.isOfflineData)
            assertTrue(history.uiState.value.list.offlineDataLabel?.startsWith("Data offline per ") == true)
            assertTrue(history.uiState.value.list.items.any { it.id == "srv-cached-1" })
            assertTrue(detail.uiState.value.isOfflineData)
            assertEquals("srv-cached-1", detail.uiState.value.transaction?.id)
        }
    }

    @Test
    fun ownerHistory_whenOfflineOrUnreachable_usesThePhoneWithoutAnyRequest() = runWithUnconfinedMain {
        seedCachedTransactionsForUser("kasir-1")
        val repo = RecordingFakeRepo()
        networkConnectivity.setOnline(false)
        val vm = ownerHistory(repo)
        vm.seeAllDates(); vm.awaitLoaded()
        assertEquals(0, repo.getTransactionsCalls)
        assertTrue(vm.uiState.value.isOfflineData)
        assertTrue(vm.uiState.value.offlineDataLabel?.startsWith("Data offline per ") == true)
        assertTrue(vm.uiState.value.items.any { it.id == "srv-cached-1" })

        networkConnectivity.setOnline(true)
        backendHealthMonitor.markUnreachable()
        vm.seeAllDates(); vm.awaitLoaded()
        assertEquals(0, repo.getTransactionsCalls)
        assertTrue(vm.uiState.value.isOfflineData)
    }

    @Test
    fun historiesAndDetail_fallBackToThePhoneOnlyWhenTheServerIsUnreachable() = runWithUnconfinedMain {
        seedCachedTransactionsForUser("kasir-1")
        val repo = RecordingFakeRepo()
        val cashier = cashierHistory(repo)
        val owner = ownerHistory(repo)
        val detail = detail(repo)

        repo.nextListResult = RepositoryResult.Exception(IOException("timeout"))
        repo.nextDetailResult = RepositoryResult.Error("HTTP_503", "503 Service Unavailable")
        cashier.seeAllDates(); cashier.awaitLoaded()
        owner.seeAllDates(); owner.awaitLoaded()
        detail.load("srv-cached-1"); detail.awaitLoaded()
        assertTrue(cashier.uiState.value.list.isOfflineData && owner.uiState.value.isOfflineData && detail.uiState.value.isOfflineData)
        assertNull(cashier.uiState.value.list.error)
        assertNull(owner.uiState.value.error)
        assertNull(detail.uiState.value.errorMessage)
        assertEquals("srv-cached-1", detail.uiState.value.transaction?.id)

        backendHealthMonitor.markConnected()
        for (code in listOf("HTTP_401", "HTTP_403", "HTTP_400")) {
            val message = "$code error"
            repo.nextListResult = RepositoryResult.Error(code, message)
            repo.nextDetailResult = RepositoryResult.Error(code, message)
            cashier.seeAllDates(); cashier.awaitLoaded()
            assertFalse(code, cashier.uiState.value.list.isOfflineData && cashier.uiState.value.list.error == null)
            assertEquals(message, cashier.uiState.value.list.error)
            owner.seeAllDates(); owner.awaitLoaded()
            assertEquals(message, owner.uiState.value.error)
            detail.load("srv-cached-1"); detail.awaitLoaded()
            assertFalse(code, detail.uiState.value.isOfflineData)
            assertEquals(message, detail.uiState.value.errorMessage)
        }
    }

    @Test
    fun cashierHistory_offline_sortsOnThePhoneAndShowsNoServerTotals() = runWithUnconfinedMain {
        seedCachedTransactionsForUser("kasir-1")
        insertLocalPendingTransaction("kasir-1", "client-offline-sort")
        networkConnectivity.setOnline(false)
        val repo = RecordingFakeRepo()
        val vm = cashierHistory(repo)
        vm.seeAllDates(); vm.awaitLoaded()
        SalesHistorySort.entries.forEach { sort ->
            vm.applyFilter(SalesHistoryFilterDraft(sort = sort)); vm.awaitLoaded()
            // Tanda selesai memuat dan barisnya ditulis berurutan; di sini keduanya berjalan di thread lain.
            withTimeout(5_000L) { vm.uiState.first { it.list.items.size == 2 && sort.sort(it.list.items) == it.list.items } }
            assertNull(vm.uiState.value.list.summary)
            assertTrue(vm.uiState.value.list.dailyTotals.isEmpty())
        }
        assertEquals(0, repo.getTransactionsCalls)
    }

    @Test
    fun detail_sendsNoReversalOfflineOrForANoteStillOnThePhone() = runWithUnconfinedMain {
        seedCachedTransactionsForUser("kasir-1")
        val localId = insertLocalPendingTransaction("kasir-1", "client-uuid-99")
        val repo = RecordingFakeRepo()
        val vm = detail(repo)
        fun tryBoth() = ReversalType.entries.forEach { type ->
            vm.reversalActions.open(type)
            vm.reversalActions.setReason("Salah input barang")
            vm.reversalActions.submit()
            vm.reversalActions.cancelApproval()
            vm.reversalActions.close()
        }

        vm.load("srv-cached-1"); vm.awaitLoaded()
        networkConnectivity.setOnline(false)
        vm.load("srv-cached-1"); vm.awaitLoaded()
        assertTrue(vm.uiState.value.isServerActionsDisabled)
        tryBoth()
        assertEquals(0, repo.voidCalls + repo.refundCalls)

        networkConnectivity.setOnline(true)
        backendHealthMonitor.markConnected()
        vm.load(LocalTransactionRouteId.encode(localId)); vm.awaitLoaded()
        assertTrue(vm.uiState.value.isLocalUnsyncedReceipt)
        assertTrue(vm.uiState.value.serverActionsDisabledMessage?.contains("belum terkirim") == true)
        tryBoth()
        assertEquals(0, repo.voidCalls + repo.refundCalls)
        assertNull(vm.reversal.value.form)
    }

    @Test
    fun receiptActions_disablesServerButtonsOffline_whileKeepingPrintPdfShareWhatsAppEnabled() {
        val tx = sampleDetail("srv-1", status = "PARTIAL")
        val disabledMsg = "Bayar piutang, batalkan, dan refund butuh internet."

        composeRule.setContent {
            DagaraTheme {
                DetailStrukScreen(
                    transaction = tx,
                    isLoading = false,
                    errorMessage = null,
                    offlineDataLabel = null,
                    isServerActionsDisabled = true,
                    serverActionsDisabledMessage = disabledMsg,
                    canViewMargin = false,
                    canVoid = true,
                    canRefund = true,
                    canPayReceivable = true,
                    canOpenCustomer = false,
                    canReorder = false,
                    toastMessage = null,
                    onBack = {},
                    onRetry = {},
                    onCopyReceiptNo = {},
                    onWhatsAppClick = {},
                    onPdfClick = {},
                    onDeliveryOrderClick = {},
                    onShareClick = {},
                    onPrintClick = {},
                    onPayReceivableClick = {},
                    onCustomerClick = null,
                    onReorderClick = null,
                    onVoidClick = {},
                    onRefundClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("detail-struk-print-btn").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-wa").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-pdf").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-sj").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-share").assertIsEnabled()

        composeRule.onNodeWithTag("detail-struk-pay-receivable-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("detail-struk-void-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("detail-struk-refund-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText(disabledMsg).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun historyScreens_displayOfflineLabelOnlyWhenNonNull() {
        val offlineLabel = "Data offline per 29 Nov 10:15"
        val offlineLabelState = androidx.compose.runtime.mutableStateOf<String?>(offlineLabel)

        composeRule.setContent {
            DagaraTheme {
                RiwayatPenjualanScreen(
                    state = RiwayatPenjualanUiState(
                        isLoading = false,
                        isOfflineData = offlineLabelState.value != null,
                        offlineDataLabel = offlineLabelState.value,
                    ),
                    canViewReviewFlags = false,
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
                )
            }
        }

        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText(offlineLabel).assertIsDisplayed()

        offlineLabelState.value = null
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sales-history-offline-label").assertDoesNotExist()
    }

    @Test
    fun localTransactionRoutes_encodeAndDecodeSafely_andMatchAccessPolicy() {
        val rawId = "local:42"
        val cashierRoute = AppRoute.CashierReceiptDetail.createRoute(rawId)
        val adminRoute = AppRoute.AdminReceiptDetail.createRoute(rawId)

        assertFalse(cashierRoute.substringAfterLast("/").contains(":"))
        assertFalse(adminRoute.substringAfterLast("/").contains(":"))
        assertEquals(rawId, decodeRoutePathSegment(cashierRoute.substringAfterLast("/")))
        assertEquals(rawId, decodeRoutePathSegment(adminRoute.substringAfterLast("/")))

        assertTrue(AppRouteAccessPolicy.isAllowed(cashierRoute, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(adminRoute, "ADMIN"))
        assertTrue(AppRouteAccessPolicy.isAllowed(adminRoute, "OWNER"))
    }

    private fun runWithUnconfinedMain(block: suspend () -> Unit) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            runBlocking { block() }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun KasirRiwayatViewModel.awaitLoaded() = withTimeout(5_000L) { uiState.first { !it.list.isLoading } }

    private suspend fun RiwayatPenjualanViewModel.awaitLoaded() = withTimeout(5_000L) { uiState.first { !it.isLoading } }

    private suspend fun DetailStrukViewModel.awaitLoaded() = withTimeout(5_000L) { uiState.first { !it.isLoading } }

    private val phoneSales get() = PhoneSalesReader(database.transactionDao(), offlineLoader) { activeUserId }

    private suspend fun cashierHistory(repository: CashReconciliationRepository) = keep(
        KasirRiwayatViewModel(
            KasirRiwayatSources(
                repository = repository,
                phone = phoneSales,
                readShift = { CashierShift.None },
                isOffline = offlineStatusRepository::isEffectivelyOffline,
                uncertainReversals = { emptyList() },
                today = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
            ),
        ),
    ).also { it.awaitLoaded() }

    private suspend fun ownerHistory(repository: CashReconciliationRepository) = keep(
        RiwayatPenjualanViewModel(
            repository = repository,
            transactionDao = database.transactionDao(),
            offlineHistoryLoader = offlineLoader,
            offlineStatusRepository = offlineStatusRepository,
            ownerUserIdProvider = { activeUserId },
        ),
    ).also { it.awaitLoaded() }

    private fun detail(repository: CashReconciliationRepository) = keep(
        DetailStrukViewModel(repository, "KASIR", offlineLoader, cacheStore, phoneSales, offlineStatusRepository = offlineStatusRepository),
    )

    private fun <T : ViewModel> keep(vm: T): T = vm.also { viewModelStore.put("vm-${vmCounter++}", it) }

    private suspend fun seedCachedTransactionsForUser(userId: String) {
        val recentIso = Instant.ofEpochMilli(nowMillis - 60_000L)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        cacheStore.upsertDetail(
            detail = sampleDetail(id = "srv-cached-1", status = "PARTIAL", createdAt = recentIso).copy(userId = userId),
            ownerUserIdOverride = userId,
        )
    }

    private suspend fun insertLocalPendingTransaction(cashierUserId: String, clientGeneratedId: String): Long {
        val localId = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = clientGeneratedId,
                transactionCode = "LOCAL-0099",
                cashierUserId = cashierUserId,
                status = "LUNAS",
                total = ScaledDecimal2.ofWhole(120000),
                paidAmount = ScaledDecimal2.ofWhole(120000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.PENDING,
                occurredAt = nowMillis - 30_000L,
            )
        )
        database.transactionItemDao().upsertItems(
            listOf(
                LocalTransactionItemEntity(
                    transactionLocalId = localId,
                    productServerId = "p-1",
                    productNameSnapshot = "Semen 50kg",
                    unitServerId = "u-1",
                    unitNameSnapshot = "Sak",
                    quantity = ScaledDecimal2.ofWhole(2),
                    priceAtTransaction = ScaledDecimal2.ofWhole(60000),
                    subtotal = ScaledDecimal2.ofWhole(120000),
                )
            )
        )
        database.paymentDao().upsertPayments(
            listOf(
                LocalPaymentEntity(
                    clientGeneratedId = "pay-$clientGeneratedId",
                    transactionLocalId = localId,
                    method = "tunai",
                    amount = ScaledDecimal2.ofWhole(120000),
                )
            )
        )
        return localId
    }

    private fun sampleDetail(
        id: String,
        status: String = "LUNAS",
        createdAt: String = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString(),
    ): CashTransactionDetail {
        val paid = if (status == "PARTIAL") BigDecimal("50000") else BigDecimal("200000")
        return CashTransactionDetail(
            id = id,
            receiptId = "TRX-$id",
            sessionId = "sess-1",
            customerId = null,
            customerName = "CV Maju",
            userId = "kasir-1",
            cashierName = "Kasir Satu",
            paymentMethods = listOf("tunai"),
            type = "PENJUALAN",
            status = status,
            total = BigDecimal("200000"),
            paidAmount = paid,
            amountTendered = paid,
            changeAmount = BigDecimal.ZERO,
            createdAt = createdAt,
            items = listOf(
                CashTransactionItem(
                    productId = "prod-1",
                    productName = "Cat Tembok",
                    unitId = "unit-1",
                    unitName = "Pail",
                    quantity = BigDecimal("2"),
                    priceAtTransaction = BigDecimal("100000"),
                    subtotal = BigDecimal("200000"),
                )
            ),
            payments = listOf(
                TransactionPaymentDetail(
                    id = "pay-1",
                    method = "tunai",
                    amount = paid,
                    paidAt = createdAt,
                )
            ),
        )
    }

    private class FakeNetworkConnectivity(initialOnline: Boolean) : NetworkConnectivity {
        private val onlineFlow = MutableStateFlow(initialOnline)
        fun setOnline(online: Boolean) {
            onlineFlow.value = online
        }

        override fun isOnline(): Boolean = onlineFlow.value
        override fun observeOnline(): Flow<Boolean> = onlineFlow
    }

    private inner class RecordingFakeRepo : CashReconciliationRepository {
        var getTransactionsCalls = 0
        var getTransactionByIdCalls = 0
        var voidCalls = 0
        var refundCalls = 0

        var nextListResult: RepositoryResult<CashTransactionPage> =
            RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, 1, 20, 1))
        var nextDetailResult: RepositoryResult<CashTransactionDetail> =
            RepositoryResult.Success(sampleDetail("srv-cached-1", status = "PARTIAL"))

        fun resetCounts() {
            getTransactionsCalls = 0
            getTransactionByIdCalls = 0
            voidCalls = 0
            refundCalls = 0
        }

        override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)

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
        ): RepositoryResult<CashTransactionPage> {
            getTransactionsCalls += 1
            return nextListResult
        }

        override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> {
            getTransactionByIdCalls += 1
            return nextDetailResult
        }

        override suspend fun voidTransaction(
            id: String,
            reason: String,
            idempotencyKey: String,
            managerApprovalId: String?,
        ): RepositoryResult<TransactionVoidResult> {
            voidCalls += 1
            return RepositoryResult.Error("HTTP_400", "unexpected void")
        }

        override suspend fun refundTransaction(
            id: String,
            reason: String,
            disposition: RefundDisposition,
            idempotencyKey: String,
            managerApprovalId: String?,
        ): RepositoryResult<TransactionRefundResult> {
            refundCalls += 1
            return RepositoryResult.Error("HTTP_400", "unexpected refund")
        }


        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
    }
}
