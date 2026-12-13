package com.tbterminal.app.ui.cash

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.cashexpense.LocalCashExpenseService
import com.tbterminal.app.data.local.cashsession.LocalCashSessionService
import com.tbterminal.app.data.local.database.CashSessionLocalDataSource
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.data.model.CashExpensePage
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashSessionPage
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.model.TransactionRefundResult
import com.tbterminal.app.data.model.TransactionVoidResult
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.HealthApi
import com.tbterminal.app.data.remote.dto.ReadinessDataDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.sync.BackendHealthMonitor
import com.tbterminal.app.data.sync.NetworkConnectivity
import com.tbterminal.app.data.sync.OfflineStatusRepository
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashReconciliationResidual11b2Test {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var cashSessionLocalDataSource: CashSessionLocalDataSource
    private lateinit var localCashSessionService: LocalCashSessionService
    private lateinit var localCashExpenseService: LocalCashExpenseService
    private lateinit var offlineStatusRepository: OfflineStatusRepository
    private var nowMillis = 1_800_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        cashSessionLocalDataSource = CashSessionLocalDataSource(
            cashSessionDao = database.cashSessionDao(),
            transactionDao = database.transactionDao(),
            cashExpenseDao = database.cashExpenseDao(),
            syncQueueDao = database.syncQueueDao(),
        )
        localCashSessionService = LocalCashSessionService(database, "device-test", roleProvider = { "KASIR" })
        localCashExpenseService = LocalCashExpenseService(database, "device-test")
        val connectivity = object : NetworkConnectivity {
            private val flow = MutableStateFlow(false)
            override fun isOnline(): Boolean = false
            override fun observeOnline(): Flow<Boolean> = flow
        }
        val backendHealthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    return Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
                }
            },
            networkMonitor = connectivity,
            clockMillis = { nowMillis },
        )
        offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = connectivity,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = LocalAppSettingsDataSource(database.appSettingDao()),
            syncQueueDao = database.syncQueueDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun offlineCloseShift_populatesCashierNameNotUuid_andOpeningNewShiftClearsLastClosedSession() = runTest(dispatcher) {
        val cashierUuid = "0195b8f0-0000-7000-8000-000000000001"
        val cashierName = "Budi Kasir"
        val vm = CashReconciliationViewModel(
            repository = NoopCashReconciliationRepo(),
            cashSessionLocalDataSource = cashSessionLocalDataSource,
            localCashSessionService = localCashSessionService,
            localCashExpenseService = localCashExpenseService,
            offlineStatusRepository = offlineStatusRepository,
            cashierUserId = cashierUuid,
            cashierNameFallback = cashierName,
            actorRole = "KASIR",
            clockMillis = { nowMillis },
        )
        advanceUntilIdle()

        vm.onOpeningCashChanged("100000")
        vm.openSession()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasActiveSession)
        assertEquals(cashierName, vm.uiState.value.activeSession?.userName)

        nowMillis += 60_000L
        vm.onClosingCashChanged("100000")
        vm.onClosingNotesChanged("Tutup shift offline")
        vm.closeSession()
        advanceUntilIdle()

        val closed = vm.uiState.value.lastClosedSession
        assertEquals(cashierName, closed?.userName)
        assertEquals("Tutup shift offline", closed?.notes)
        assertEquals(1L, vm.uiState.value.closeSessionSuccessEventId)

        nowMillis += 60_000L
        vm.onOpeningCashChanged("200000")
        vm.openSession()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasActiveSession)
        assertNull(vm.uiState.value.lastClosedSession)
        assertEquals(cashierName, vm.uiState.value.activeSession?.userName)
    }
}

private class NoopCashReconciliationRepo : CashReconciliationRepository {
    override suspend fun getActiveSession(): RepositoryResult<CashSession?> =
        RepositoryResult.Error("NETWORK_UNAVAILABLE", "Offline")

    override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> =
        RepositoryResult.Error("NETWORK_UNAVAILABLE", "Offline")

    override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> =
        RepositoryResult.Error("NETWORK_UNAVAILABLE", "Offline")

    override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> =
        RepositoryResult.Error("NETWORK_UNAVAILABLE", "Offline")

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
    ): RepositoryResult<CashTransactionPage> =
        RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, page, limit, 1))

    override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> =
        RepositoryResult.Success(emptyList())

    override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> =
        error("unused")

    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")

    override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> =
        error("unused")

    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("unused")

    override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> =
        error("unused")

    override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> =
        error("unused")

    override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> =
        error("unused")

    override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> =
        error("unused")
}
