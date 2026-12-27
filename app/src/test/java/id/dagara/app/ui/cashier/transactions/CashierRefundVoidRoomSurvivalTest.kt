package id.dagara.app.ui.cashier.transactions

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryViewModel
import id.dagara.app.ui.transaksi.detail.message
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashierRefundVoidRoomSurvivalTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var store: RoomPendingSubmissionStore
    private var nowMillis = 1_800_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { command -> command.run() }
            .setTransactionExecutor { command -> command.run() }
            .build()
        store = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(),
            ownerUserIdProvider = { "kasir-1" },
            clockMillis = { nowMillis },
            monotonicClockMillis = { nowMillis },
            bootCountProvider = { 1L },
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun syncedOfflineTransactionLaterRefunded_updatesRoomCache_reloadsHistoryAndDisablesActions() = runTest(dispatcher) {
        val txDao = database.transactionDao()
        txDao.upsert(
            LocalTransactionEntity(
                serverId = "tx-hp-1",
                clientGeneratedId = "offline-client-1",
                transactionCode = "TRX-HP-1",
                status = "PAID",
                total = ScaledDecimal2.ofExact(BigDecimal("100000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("100000")),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.SYNCED,
                occurredAt = nowMillis,
                syncedAt = nowMillis,
            )
        )
        val repo = FakeRoomRefundVoidRepo().apply {
            historyItems = listOf(summaryRow("tx-hp-1", "LUNAS"))
        }
        val vm = CashierTransactionHistoryViewModel(
            repository = repo,
            transactionDao = txDao,
            actorRole = "OWNER",
            pendingSubmissionStore = store,
            clockMillis = { nowMillis },
        )
        advanceUntilIdle()
        val initialTxCalls = repo.getTransactionsCalls

        vm.loadReceipt("tx-hp-1")
        advanceUntilIdle()
        vm.reversalActions.open(ReversalType.REFUND)
        vm.reversalActions.setReason("Pelanggan mengembalikan barang")
        vm.reversalActions.submit()
        advanceUntilIdle()

        assertEquals("REFUNDED", vm.uiState.value.selectedTransaction?.status)
        assertEquals("REFUNDED", vm.uiState.value.transactions.single { it.id == "tx-hp-1" }.status)
        assertTrue(repo.getTransactionsCalls > initialTxCalls)
        assertEquals("REFUNDED", txDao.getByServerId("tx-hp-1")?.status)

        val access = transactionActionAccess(
            role = "OWNER",
            transactionStatus = vm.uiState.value.selectedTransaction!!.status,
            transactionType = vm.uiState.value.selectedTransaction!!.type,
        )
        assertFalse(access.canRefund)
        assertFalse(access.canVoid)
    }

    @Test
    fun serverStatusWinsOverStaleLocalCache_updatesLocalTransactionsAndOfflineReportAggregates() = runTest(dispatcher) {
        val txDao = database.transactionDao()
        txDao.upsert(
            LocalTransactionEntity(
                serverId = "tx-offline-2",
                clientGeneratedId = "offline-client-2",
                transactionCode = "TRX-OFFLINE-2",
                status = "PAID",
                total = ScaledDecimal2.ofExact(BigDecimal("75000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("75000")),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.SYNCED,
                occurredAt = nowMillis,
                syncedAt = nowMillis,
            )
        )
        val repo = FakeRoomRefundVoidRepo().apply {
            historyItems = listOf(summaryRow("tx-offline-2", "refunded"))
        }

        val adminVm = AdminTransactionHistoryViewModel(
            repository = repo,
            transactionDao = txDao,
        )
        advanceUntilIdle()

        assertEquals("refunded", adminVm.uiState.value.transactions.single().status)
        assertEquals("REFUNDED", txDao.getByServerId("tx-offline-2")?.status)

        val summary = database.offlineSalesReportDao()
            .observeSummary(nowMillis - 10_000L, nowMillis + 10_000L)
            .first()
        assertEquals(0, summary.totalTransactions)
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.localRevenue.toBigDecimal()))
    }

    @Test
    fun alreadyRefundedResponse_updatesDetailHistoryRoomCache_andBlocksDoubleRefund() = runTest(dispatcher) {
        val txDao = database.transactionDao()
        txDao.upsert(
            LocalTransactionEntity(
                serverId = "tx-hp-1",
                clientGeneratedId = "offline-client-already-refunded",
                transactionCode = "TRX-HP-1",
                status = "PAID",
                total = ScaledDecimal2.ofExact(BigDecimal("100000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("100000")),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.SYNCED,
                occurredAt = nowMillis,
                syncedAt = nowMillis,
            )
        )
        val repo = FakeRoomRefundVoidRepo().apply {
            historyItems = listOf(summaryRow("tx-hp-1", "lunas"))
        }
        val vm = CashierTransactionHistoryViewModel(
            repository = repo,
            transactionDao = txDao,
            actorRole = "OWNER",
            pendingSubmissionStore = store,
            clockMillis = { nowMillis },
        )
        advanceUntilIdle()
        vm.loadReceipt("tx-hp-1")
        advanceUntilIdle()
        val detailCallsBefore = repo.getTransactionByIdCalls
        val historyCallsBefore = repo.getTransactionsCalls

        vm.reversalActions.open(ReversalType.REFUND)
        vm.reversalActions.setReason("Barang dikembalikan pelanggan")
        repo.detail = repo.detail.copy(status = "REFUNDED")
        repo.historyItems = listOf(summaryRow("tx-hp-1", "refunded"))
        repo.nextRefundResult = RepositoryResult.Error("TRANSACTION_ALREADY_FINAL", "Transaksi sudah final", httpStatus = 409, details = kotlinx.serialization.json.buildJsonObject { put("status", kotlinx.serialization.json.JsonPrimitive("REFUNDED")) })
        vm.reversalActions.submit()
        advanceUntilIdle()

        assertEquals(1, repo.refundCalls.size)
        assertTrue(repo.getTransactionByIdCalls > detailCallsBefore)
        assertTrue(repo.getTransactionsCalls > historyCallsBefore)
        assertEquals("REFUNDED", vm.uiState.value.selectedTransaction?.status)
        assertEquals("refunded", vm.uiState.value.transactions.single { it.id == "tx-hp-1" }.status)
        assertEquals("REFUNDED", txDao.getByServerId("tx-hp-1")?.status)
        assertNull(vm.reversal.value.form)
        assertNull(store.load(ReversalType.REFUND.scope("tx-hp-1")))
        assertEquals("Transaksi ini sudah direfund sebelumnya.", vm.reversal.value.done?.message())

        // Subsequent submitRefund() must be a no-op once status is REFUNDED (no double refund)
        vm.reversalActions.submit()
        advanceUntilIdle()
        assertEquals(1, repo.refundCalls.size)
    }

    private fun summaryRow(id: String, status: String) = CashTransaction(
        id = id,
        receiptId = "TRX-$id",
        sessionId = "s1",
        customerId = null,
        customerName = "Umum",
        paymentMethods = listOf("tunai"),
        type = "PENJUALAN",
        status = status,
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-11-28T00:00:00Z",
    )

    private fun grant(approvalId: String, action: ManagerApprovalAction, txId: String) = ManagerApprovalGrant(
        approvalId = approvalId,
        action = action,
        resourceType = ManagerApprovalResourceType.TRANSACTION,
        resourceId = txId,
        status = ManagerApprovalStatus.APPROVED,
        createdAt = "2026-11-28T00:00:00Z",
        expiresAt = "2026-11-28T00:05:00Z",
    )
}

private data class RecordedRefundCall(
    val idempotencyKey: String,
    val reason: String,
    val disposition: RefundDisposition,
    val managerApprovalId: String?,
)

private class FakeRoomRefundVoidRepo : CashReconciliationRepository {
    var detail = CashTransactionDetail(
        id = "tx-hp-1",
        receiptId = "TRX-HP-1",
        sessionId = "s1",
        customerId = null,
        customerName = null,
        type = "PENJUALAN",
        status = "LUNAS",
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        amountTendered = BigDecimal("100000"),
        changeAmount = BigDecimal.ZERO,
        createdAt = "2026-11-28T00:00:00Z",
        items = emptyList(),
    )
    var refundGate: CompletableDeferred<Unit>? = null
    var nextRefundResult: RepositoryResult<TransactionRefundResult>? = null
    var nextVoidResult: RepositoryResult<TransactionVoidResult>? = null
    var historyItems: List<CashTransaction> = emptyList()
    var getTransactionByIdCalls = 0
    var getTransactionsCalls = 0
    val refundCalls = mutableListOf<RecordedRefundCall>()

    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> {
        getTransactionByIdCalls++
        return RepositoryResult.Success(detail)
    }

    override suspend fun refundTransaction(
        id: String,
        reason: String,
        disposition: RefundDisposition,
        idempotencyKey: String,
        managerApprovalId: String?,
    ): RepositoryResult<TransactionRefundResult> {
        refundCalls += RecordedRefundCall(idempotencyKey, reason, disposition, managerApprovalId)
        refundGate?.await()
        nextRefundResult?.let {
            nextRefundResult = null
            return it
        }
        detail = detail.copy(status = "REFUNDED")
        historyItems = historyItems.map { tx -> if (tx.id == id) tx.copy(status = "REFUNDED") else tx }
        return RepositoryResult.Success(
            TransactionRefundResult(
                refundId = "refund-1",
                refundNumber = "RF-001",
                transactionId = id,
                status = "COMPLETED",
                transactionAmount = BigDecimal("100000"),
                refundedAmount = BigDecimal("100000"),
                returnDisposition = disposition,
                reason = reason,
                createdAt = "2026-11-28T00:05:00Z",
                idempotentReplay = false,
            )
        )
    }

    override suspend fun voidTransaction(
        id: String,
        reason: String,
        idempotencyKey: String,
        managerApprovalId: String?,
    ): RepositoryResult<TransactionVoidResult> {
        nextVoidResult?.let {
            nextVoidResult = null
            return it
        }
        detail = detail.copy(status = "VOIDED", voidReason = reason, voidedAt = "2026-11-28T00:05:00Z")
        return RepositoryResult.Success(
            TransactionVoidResult("void-1", id, detail.receiptId, reason, detail.voidedAt!!, false)
        )
    }

    override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)
    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
    override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
    override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> {
        getTransactionsCalls++
        return RepositoryResult.Success(CashTransactionPage(historyItems, historyItems.size.toLong(), 1, limit, 1))
    }
    override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
    override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
}
