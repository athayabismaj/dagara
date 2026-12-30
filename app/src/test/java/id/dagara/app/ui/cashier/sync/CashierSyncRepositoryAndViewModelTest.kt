package id.dagara.app.ui.cashier.sync

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.payments.InstallmentCancellation
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.repository.CashierClockWarningKind
import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncRepository
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.CashSessionActiveBlockingMatcher
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OtherUserUncertain
import id.dagara.app.data.sync.SyncNowScheduleResult
import id.dagara.app.data.sync.SyncRunOutcome
import id.dagara.app.data.sync.SyncRunSummary
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.ui.sync.explain
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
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
import org.junit.Assert.assertNotNull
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
class CashierSyncRepositoryAndViewModelTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var sessionManager: SessionManager
    private lateinit var onlineFlow: MutableStateFlow<Boolean>
    private lateinit var healthMonitor: BackendHealthMonitor
    private lateinit var offlineStatusRepository: OfflineStatusRepository
    private lateinit var repository: CashierSyncRepository

    private var fakeClockMillis = 1_795_000_000_000L
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())

        sessionManager = SessionManager(
            FakeSyncTokenStore(
                user = SessionUser(
                    name = "Kasir A",
                    role = "KASIR",
                    isActive = true,
                    joinedAt = "2026-01-01",
                    lastLoginAt = null,
                    userId = "kasir-a",
                )
            )
        )
        onlineFlow = MutableStateFlow(true)
        val connectivity = object : NetworkConnectivity {
            override fun isOnline(): Boolean = onlineFlow.value
            override fun observeOnline(): Flow<Boolean> = onlineFlow
        }
        healthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> =
                    Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
            },
            networkMonitor = connectivity,
            throttleMillis = 0L,
            timeoutMillis = 1_000L,
        )
        healthMonitor.markConnected()

        offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = connectivity,
            backendHealthMonitor = healthMonitor,
            localAppSettingsDataSource = settings,
            syncQueueDao = database.syncQueueDao(),
            cashSessionDao = database.cashSessionDao(),
            transactionDao = database.transactionDao(),
            cashExpenseDao = database.cashExpenseDao(),
            activeUserIdFlow = sessionManager.activeUserIdFlow,
            pendingSubmissionDao = database.pendingSubmissionDao(),
            clockMillis = { fakeClockMillis },
            monotonicClockMillis = { fakeClockMillis },
            bootCountProvider = { 1L },
            activeTenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
        )

        repository = CashierSyncRepository(
            offlineStatusRepository = offlineStatusRepository,
            syncQueueDao = database.syncQueueDao(),
            cashSessionDao = database.cashSessionDao(),
            transactionDao = database.transactionDao(),
            cashExpenseDao = database.cashExpenseDao(),
            pendingSubmissionDao = database.pendingSubmissionDao(),
            localAppSettingsDataSource = settings,
            activeUserIdFlow = sessionManager.activeUserIdFlow,
            activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
            activeTenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
            clockMillis = { fakeClockMillis },
            monotonicClockMillis = { fakeClockMillis },
            bootCountProvider = { 1L },
            ioDispatcher = testDispatcher,
        )
    }

    /** Barang masuk yang belum pasti hanya terlihat oleh pengirimnya di usaha yang sama, tanpa harga atau supplier. */
    @Test
    fun uncertainPurchasesStayWithTheirSenderAndTenant() = runBlocking {
        withTimeout(10_000L) {
            fun login(userId: String, role: String, tenantId: String) = sessionManager.updateSessionUser(
                SessionUser(name = userId, role = role, isActive = true, userId = userId, tenantId = tenantId),
            )
            listOf(
                PendingSubmissionScopes.purchaseCreate("usaha-1"),
                PendingSubmissionScopes.purchaseVoid("usaha-1", "nota-9"),
                PendingSubmissionScopes.purchaseCreate("usaha-2"),
            ).forEach { scope ->
                database.pendingSubmissionDao().upsert(
                    PendingSubmissionEntity(
                        ownerUserId = "pemilik",
                        scope = scope,
                        idempotencyKey = "kunci-$scope",
                        intentJson = """{"supplierId":"s","amountPaid":465000,"items":[{"price":46500}]}""",
                        payloadJson = """{"form":{"supplier":{"name":"PT Rahasia"}}}""",
                        status = PendingSubmissionStatus.AMBIGUOUS.name,
                        createdAt = fakeClockMillis,
                        updatedAt = fakeClockMillis,
                        createdAtElapsedMillis = fakeClockMillis,
                        bootCount = 1L,
                    ),
                )
            }

            login("pemilik", "OWNER", "usaha-1")
            val own = repository.observeSnapshot().first { it.items.isNotEmpty() }.items
            assertEquals(setOf("Barang masuk", "Batalkan pembelian"), own.map { it.title }.toSet())
            assertTrue(own.all { it.failureReason!!.contains("Periksa lagi") })
            val text = own.joinToString()
            listOf("PT Rahasia", "465", "46500").forEach { assertFalse(text, text.contains(it)) }
            assertEquals(2, offlineStatusRepository.status.first().pendingSubmissionCount)

            login("kasir-a", "KASIR", "usaha-1")
            assertTrue(repository.observeSnapshot().first().items.isEmpty())
            assertEquals(0, offlineStatusRepository.status.first().pendingSubmissionCount)
        }
    }

    /** Pemilik melihat siapa yang masih punya catatan lama dan berapa, tanpa isinya. Yang baru atau milik usaha lain tidak ikut. */
    @Test
    fun oldUncertainRecordsOfOtherAccountsAreCountedByNameWithoutTheirContent() = runBlocking {
        withTimeout(10_000L) {
            val day = 86_400_000L
            suspend fun leave(owner: String, scope: String, ageDays: Int, status: PendingSubmissionStatus = PendingSubmissionStatus.AMBIGUOUS) =
                database.pendingSubmissionDao().upsert(
                    PendingSubmissionEntity(
                        ownerUserId = owner, scope = scope, idempotencyKey = "k-$scope",
                        intentJson = "amount=987654|category=Rahasia|description=Rahasia", status = status.name,
                        createdAt = fakeClockMillis - ageDays * day, updatedAt = fakeClockMillis,
                    ),
                )
            settings.userNames.remember("kasir-b", "Andi")
            leave("kasir-b", PendingSubmissionScopes.cashOut("s-1"), ageDays = 5)
            leave("kasir-b", PendingSubmissionScopes.cashIn("s-2"), ageDays = 9)
            leave("kasir-b", PendingSubmissionScopes.cashIn("s-3"), ageDays = 0)
            leave("kasir-c", PendingSubmissionScopes.checkoutOrder("o-1"), ageDays = 2)
            leave("kasir-d", PendingSubmissionScopes.purchaseCreate("usaha-2"), ageDays = 30)
            leave("kasir-e", PendingSubmissionScopes.LAST_SALE, ageDays = 30)
            leave("pemilik", PendingSubmissionScopes.cashOut("s-9"), ageDays = 4, status = PendingSubmissionStatus.IN_FLIGHT)
            sessionManager.updateSessionUser(
                SessionUser(name = "Bu Rina", role = "OWNER", isActive = true, userId = "pemilik", tenantId = "usaha-1"),
            )

            val snapshot = repository.observeSnapshot().first { it.items.isNotEmpty() && it.otherUsersUncertain.isNotEmpty() }

            assertEquals(listOf(OtherUserUncertain("Andi", 2, 9), OtherUserUncertain(null, 1, 2)), snapshot.otherUsersUncertain)
            val shown = snapshot.otherUsersUncertain.joinToString { it.explain() }
            listOf("987", "Rahasia", "kasir-").forEach { assertFalse(shown, shown.contains(it)) }
            val own = snapshot.items.single()
            assertEquals(4, own.ageDays)
            assertEquals("kiriman yang terputus empat hari lalu tidak sedang dikirim", CashierSyncItemStatus.NEEDS_CHECK, own.status)
        }
    }

    /** Penyesuaian stok yang belum pasti: satu baris per barang, hanya untuk pengirimnya di usaha yang sama. */
    @Test
    fun uncertainStockAdjustmentsNameTheProductAndStayWithTheirTenant() = runBlocking {
        withTimeout(10_000L) {
            fun login(userId: String, role: String, tenantId: String) = sessionManager.updateSessionUser(
                SessionUser(name = userId, role = role, isActive = true, userId = userId, tenantId = tenantId),
            )
            listOf("usaha-1" to "p-1", "usaha-1" to "p-2", "usaha-2" to "p-3").forEach { (tenant, product) ->
                database.pendingSubmissionDao().upsert(
                    PendingSubmissionEntity(
                        ownerUserId = "pemilik",
                        scope = PendingSubmissionScopes.stockAdjust(tenant, "outlet-1", product),
                        idempotencyKey = "kunci-$product",
                        intentJson = "{}",
                        payloadJson = """{"stock":{"name":"Barang $product","avgCost":77123}}""",
                        status = PendingSubmissionStatus.AMBIGUOUS.name,
                        createdAt = fakeClockMillis,
                        updatedAt = fakeClockMillis,
                        createdAtElapsedMillis = fakeClockMillis,
                        bootCount = 1L,
                    ),
                )
            }
            login("pemilik", "OWNER", "usaha-1")
            val own = repository.observeSnapshot().first { it.items.isNotEmpty() }.items
            assertEquals(setOf("Barang p-1", "Barang p-2"), own.map { it.summary }.toSet())
            assertTrue(own.all { it.title == "Sesuaikan stok" && it.failureReason!!.contains("ketuk Stok") })
            assertFalse(own.joinToString().contains("77123"))

            login("kasir-a", "KASIR", "usaha-1")
            assertTrue(repository.observeSnapshot().first().items.isEmpty())
        }
    }

    /** Pembayaran piutang dan hutang yang belum pasti menyebut jumlahnya dan jalan memastikannya, juga setelah lebih dari 72 jam. */
    @Test
    fun uncertainDebtPaymentsSayTheAmountAndWhereToCheckThem() = runBlocking {
        withTimeout(10_000L) {
            val longAgo = fakeClockMillis - 100L * 3_600_000L
            listOf(
                "receivable-pay:cust-1:batch" to
                    """{"customerId":"cust-1","amount":400000,"method":"tunai","reference":"","notes":"","receivableIds":["a","b"]}""",
                "supplier-pay:supplier:sup-1:batch" to
                    """{"supplierId":"sup-1","amount":750000,"method":"transfer","reference":"","notes":"","payableIds":["a"]}""",
            ).forEach { (scope, content) ->
                database.pendingSubmissionDao().upsert(
                    PendingSubmissionEntity(
                        ownerUserId = "pemilik", scope = scope, idempotencyKey = "k-$scope", intentJson = content,
                        status = PendingSubmissionStatus.AMBIGUOUS.name, createdAt = longAgo, updatedAt = longAgo,
                        createdAtElapsedMillis = longAgo, bootCount = 1L,
                    ),
                )
            }
            sessionManager.updateSessionUser(
                SessionUser(name = "pemilik", role = "OWNER", isActive = true, userId = "pemilik", tenantId = "usaha-1"),
            )
            val items = repository.observeSnapshot().first { it.items.size == 2 }.items.associateBy { it.title }
            val piutang = items.getValue("Pembayaran piutang")
            assertTrue(piutang.summary, piutang.summary.contains("400.000") && piutang.summary.endsWith("TUNAI · 2 nota"))
            assertTrue(piutang.failureReason!!.contains("Buka Piutang, ketuk Buka pembayaran"))
            val hutang = items.getValue("Pembayaran hutang supplier")
            assertTrue(hutang.summary, hutang.summary.contains("750.000") && hutang.summary.endsWith("TRANSFER · 1 nota"))
            assertTrue(hutang.failureReason!!.contains("Buka Hutang supplier, ketuk Buka pembayaran"))
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun repositoryIsolatesCashiersCountsFourBucketsAndFormatsIndonesianErrors() = runBlocking {
        withTimeout(10_000L) {
            // Kasir A data: 1 PENDING open session, 1 FAILED tx, 1 SYNCING expense, 1 AMBIGUOUS refund, 1 SYNCED tx (excluded)
        val sessA = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "sess-a",
                cashierUserId = "kasir-a",
                status = "OPEN",
                startingCash = ScaledDecimal2.ofWhole(150_000L),
                syncStatus = SyncStatus.PENDING,
            )
        )
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.CASH_SESSION,
                entityLocalId = sessA,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            )
        )
        val txFailedA = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "tx-a-failed",
                transactionCode = "TRX-A-01",
                cashSessionLocalId = sessA,
                cashierUserId = "kasir-a",
                status = "PAID",
                total = ScaledDecimal2.ofWhole(75_000L),
                paidAmount = ScaledDecimal2.ofWhole(75_000L),
                syncStatus = SyncStatus.FAILED,
            )
        )
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = txFailedA,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.FAILED,
                lastError = "OFFLINE_PRICE_CONFLICT",
                lastErrorCode = "OFFLINE_PRICE_CONFLICT",
            )
        )
        val expA = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                clientGeneratedId = "exp-a-syncing",
                cashSessionLocalId = sessA,
                category = "CASH_OUT: Bensin",
                description = "Bensin kirim barang",
                amount = ScaledDecimal2.ofWhole(30_000L),
                syncStatus = SyncStatus.SYNCING,
            )
        )
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.CASH_EXPENSE,
                entityLocalId = expA,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCING,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-a",
                scope = PendingSubmissionScopes.CASHIER_REFUND_PREFIX + "tx-1",
                idempotencyKey = "idem-refund-a",
                intentJson = """{"transactionId":"tx-1","reason":"Barang rusak","dispositionName":"RETURN_TO_STOCK","receiptNumber":"TRX-1"}""",
                status = PendingSubmissionStatus.AMBIGUOUS.name,
                createdAt = fakeClockMillis - 10_000L,
                updatedAt = fakeClockMillis - 10_000L,
                createdAtElapsedMillis = fakeClockMillis - 10_000L,
                bootCount = 1L,
            )
        )
        // Expired pending submission for kasir-a (> 72h) must be ignored
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-a",
                scope = PendingSubmissionScopes.CASHIER_PAY_DEBT,
                idempotencyKey = "idem-debt-expired",
                intentJson = """{"transactionId":"tx-old","amountInput":"50000"}""",
                status = PendingSubmissionStatus.AMBIGUOUS.name,
                createdAt = fakeClockMillis - 80L * 3_600_000L,
                updatedAt = fakeClockMillis - 80L * 3_600_000L,
                createdAtElapsedMillis = fakeClockMillis - 80L * 3_600_000L,
                bootCount = 1L,
            )
        )

        // Kasir B data must NOT appear in Kasir A snapshot
        val sessB = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "sess-b",
                cashierUserId = "kasir-b",
                status = "OPEN",
                startingCash = ScaledDecimal2.ofWhole(200_000L),
                syncStatus = SyncStatus.PENDING,
            )
        )
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.CASH_SESSION,
                entityLocalId = sessB,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-b",
                scope = PendingSubmissionScopes.CASHIER_PAY_DEBT,
                idempotencyKey = "idem-pay-b",
                intentJson = """{"transactionId":"tx-b","amountInput":"50000","method":"tunai","fingerprint":"fp"}""",
                status = PendingSubmissionStatus.AMBIGUOUS.name,
                createdAt = fakeClockMillis - 5_000L,
                updatedAt = fakeClockMillis - 5_000L,
                createdAtElapsedMillis = fakeClockMillis - 5_000L,
                bootCount = 1L,
            )
        )

        settings.setLastSuccessfulSyncAt("kasir-a", fakeClockMillis - 60_000L)

        val snapshot = repository.observeSnapshot().first { it.items.size == 4 }
        assertTrue(snapshot.isServerOnline)
        assertEquals(fakeClockMillis - 60_000L, snapshot.lastSuccessfulSyncAtMillis)
        assertEquals(1, snapshot.pendingCount)
        assertEquals(1, snapshot.sendingCount)
        assertEquals(1, snapshot.failedCount)
        assertEquals(1, snapshot.needsCheckCount)
        assertEquals(1, snapshot.otherUsersPendingSyncCount)

        val failedItem = snapshot.items.first { it.status == CashierSyncItemStatus.FAILED }
        assertEquals(CashierSyncItemKind.TRANSACTION, failedItem.kind)
        assertTrue(failedItem.summary.contains("TRX-A-01"))
        assertNotNull(failedItem.failureReason)
        assertTrue(failedItem.failureReason!!.contains("Harga produk sudah berubah"))

        val refundItem = snapshot.items.first { it.isPendingSubmission }
        assertEquals(CashierSyncItemKind.REFUND_TRANSACTION, refundItem.kind)
        assertEquals(CashierSyncItemStatus.NEEDS_CHECK, refundItem.status)
        assertEquals("TRX-1 · Barang rusak", refundItem.summary)
        assertTrue(refundItem.failureReason!!.contains("Buka nota TRX-1 di Riwayat penjualan, lalu ketuk Periksa lagi"))

            val statusBadge = offlineStatusRepository.status.first {
                it.pendingSyncCount == 3 && it.pendingSubmissionCount == 1
            }
            assertEquals(1, statusBadge.pendingSubmissionCount)
            assertEquals(4, statusBadge.totalSyncBadgeCount)
        }
    }

    @Test
    fun contractorSentAsGeneralCustomer_tellsCashierToAskTheOwner() = runBlocking<Unit> {
        suspend fun enqueue(name: String, flags: String?) = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.CUSTOMER,
                entityLocalId = 1L,
                operation = SyncOperation.CREATE,
                payloadJson = """{"name":"$name"}""",
                status = SyncStatus.SYNCED,
                syncedAt = fakeClockMillis,
                ownerUserId = "kasir-a",
                flagsJson = flags,
            )
        )
        enqueue("Pak Mandor", """["SENT_AS_GENERAL_CUSTOMER"]""")
        enqueue("Bu Ani", null)

        val items = repository.observeSnapshot().first().items.associateBy { it.summary }

        assertEquals(
            "Dikirim sebagai pelanggan umum. Minta pemilik menandainya sebagai kontraktor.",
            items.getValue("Pak Mandor").failureReason,
        )
        assertNull(items.getValue("Bu Ani").failureReason)
    }

    @Test
    fun viewModelBlocksSyncWhenServerOfflineAndShowsSummaryAfterManualSync() = runBlocking {
        withTimeout(10_000L) {
            val runner = FakeCashierSyncRunner()
            val store = ViewModelStore()
            try {
                val viewModel = createViewModel(store, runner)
                viewModel.uiState.first { !it.isInitialLoading && it.isServerOnline }

                // Server goes offline -> tap must NOT enqueue anything
                healthMonitor.markUnreachable()
                viewModel.uiState.first { !it.isServerOnline }

                viewModel.onSyncNowClick()
                val offlineState = viewModel.uiState.first { it.feedbackMessage?.contains("Dagara belum bisa dihubungi") == true }
                assertEquals(0, runner.triggerCalls)
                assertFalse(offlineState.isSyncing)

                // Server back online -> tap triggers sync, disables button, then displays summary
                healthMonitor.markConnected()
                viewModel.uiState.first { it.isServerOnline }

                viewModel.onSyncNowClick()
                viewModel.uiState.first { it.isSyncing }
                assertEquals(1, runner.triggerCalls)

                runner.completeRun(
                    SyncRunSummary(
                        runId = 1L,
                        ownerUserId = "kasir-a",
                        includedFailed = true,
                        syncedCount = 4,
                        failedCount = 1,
                        outcome = SyncRunOutcome.SUCCESS,
                        completedAtMillis = fakeClockMillis,
                    )
                )

                val finishedState = viewModel.uiState.first {
                    !it.isSyncing && it.feedbackMessage == "4 data terkirim, 1 gagal."
                }
                assertFalse(finishedState.isSyncing)
                assertEquals("4 data terkirim, 1 gagal.", finishedState.feedbackMessage)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun viewModelTapWhileAutoSyncRunningShowsProgressAndPromptsRetryIfFailedRemains() = runBlocking {
        withTimeout(10_000L) {
            val txFailedA = database.transactionDao().upsert(
                LocalTransactionEntity(
                    clientGeneratedId = "tx-failed-hint",
                    transactionCode = "TRX-FAIL",
                    cashierUserId = "kasir-a",
                    status = "PAID",
                    total = ScaledDecimal2.ofWhole(10_000L),
                    paidAmount = ScaledDecimal2.ofWhole(10_000L),
                    syncStatus = SyncStatus.FAILED,
                )
            )
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.TRANSACTION,
                    entityLocalId = txFailedA,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.FAILED,
                    lastError = "Validasi gagal",
                )
            )

            val runner = FakeCashierSyncRunner()
            runner.setRunning(true)
            val store = ViewModelStore()
            try {
                val viewModel = createViewModel(store, runner)
                viewModel.uiState.first { !it.isInitialLoading && it.failedCount == 1 && it.isSyncing }

                // Tap while auto-sync is already running -> do NOT trigger new work, show "Sedang mengirim…"
                viewModel.onSyncNowClick()
                val progressState = viewModel.uiState.first { it.feedbackMessage == "Sedang mengirim…" }
                assertEquals(0, runner.triggerCalls)
                assertEquals("Sedang mengirim…", progressState.feedbackMessage)
                assertTrue(progressState.isSyncing)

                // Running auto-sync (includedFailed = false) finishes, and 1 FAILED item remains
                runner.completeRun(
                    SyncRunSummary(
                        runId = 1L,
                        ownerUserId = "kasir-a",
                        includedFailed = false,
                        syncedCount = 2,
                        failedCount = 0,
                        outcome = SyncRunOutcome.SUCCESS,
                        completedAtMillis = fakeClockMillis,
                    )
                )

                val finishedState = viewModel.uiState.first {
                    !it.isSyncing && it.feedbackMessage?.contains("data terkirim") == true
                }
                assertFalse(finishedState.isSyncing)
                assertEquals(
                    "2 data terkirim, 0 gagal. Ketuk Kirim sekarang untuk mencoba lagi.",
                    finishedState.feedbackMessage,
                )
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun blockingChainAttributesFiveBlockedItemsToRootConflictAndShowsBlockedFeedback() = runBlocking {
        withTimeout(10_000L) {
            val s4 = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    serverId = "srv-s4",
                    clientGeneratedId = "sess-4",
                    cashierUserId = "kasir-a",
                    status = "CLOSED",
                    openedAt = fakeClockMillis - 3_600_000L,
                    closedAt = fakeClockMillis - 1_800_000L,
                    startingCash = ScaledDecimal2.ofWhole(500_000L),
                    actualCash = ScaledDecimal2.ofWhole(490_000L),
                    syncStatus = SyncStatus.PENDING,
                )
            )
            val exp2 = database.cashExpenseDao().upsert(
                LocalCashExpenseEntity(
                    clientGeneratedId = "exp-2",
                    cashSessionLocalId = s4,
                    cashSessionServerId = "srv-s4",
                    category = "CASH_OUT: Bensin Armada",
                    description = "Bensin Armada",
                    amount = ScaledDecimal2.ofWhole(10_000L),
                    occurredAt = fakeClockMillis - 2_000_000L,
                    syncStatus = SyncStatus.CONFLICT,
                )
            )
            val qExp = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_EXPENSE,
                    entityLocalId = exp2,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.CONFLICT,
                    lastErrorCode = "OFFLINE_OCCURRED_AT_INVALID",
                )
            )
            val qClose4 = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_SESSION,
                    entityLocalId = s4,
                    operation = SyncOperation.UPDATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                )
            )
            val s5 = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    clientGeneratedId = "sess-5",
                    cashierUserId = "kasir-a",
                    status = "CLOSED",
                    openedAt = fakeClockMillis - 1_200_000L,
                    closedAt = fakeClockMillis - 1_100_000L,
                    startingCash = ScaledDecimal2.ofWhole(500_000L),
                    actualCash = ScaledDecimal2.ofWhole(500_000L),
                    syncStatus = SyncStatus.PENDING,
                )
            )
            val qOpen5 = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_SESSION,
                    entityLocalId = s5,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                    lastErrorCode = CashSessionActiveBlockingMatcher.ERROR_CODE_ACTIVE_SESSION_BLOCKING_OPEN,
                )
            )
            val qClose5 = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_SESSION,
                    entityLocalId = s5,
                    operation = SyncOperation.UPDATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                )
            )
            val s6 = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    clientGeneratedId = "sess-6",
                    cashierUserId = "kasir-a",
                    status = "OPEN",
                    openedAt = fakeClockMillis - 900_000L,
                    startingCash = ScaledDecimal2.ofWhole(500_000L),
                    syncStatus = SyncStatus.PENDING,
                )
            )
            val qOpen6 = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_SESSION,
                    entityLocalId = s6,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                    lastErrorCode = CashSessionActiveBlockingMatcher.ERROR_CODE_ACTIVE_SESSION_BLOCKING_OPEN,
                )
            )
            val tx8 = database.transactionDao().upsert(
                LocalTransactionEntity(
                    clientGeneratedId = "tx-8",
                    transactionCode = "TRX-8",
                    cashSessionLocalId = s6,
                    cashierUserId = "kasir-a",
                    status = "PAID",
                    total = ScaledDecimal2.ofWhole(40_000L),
                    paidAmount = ScaledDecimal2.ofWhole(40_000L),
                    occurredAt = fakeClockMillis - 600_000L,
                    syncStatus = SyncStatus.PENDING,
                )
            )
            val qTx8 = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.TRANSACTION,
                    entityLocalId = tx8,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                )
            )

            val snapshot = repository.observeSnapshot().first { it.items.size == 6 }
            assertEquals(5, snapshot.blockedCount)
            val expItem = snapshot.items.first { it.id == "queue-$qExp" }
            assertTrue(expItem.isConflict)
            assertEquals(5, expItem.blockingCount)
            assertEquals(null, expItem.blockedByLabel)

            listOf(qClose4, qOpen5, qClose5, qOpen6, qTx8).forEach { queueId ->
                val dependent = snapshot.items.first { it.id == "queue-$queueId" }
                assertEquals(0, dependent.blockingCount)
                assertEquals("Pengeluaran kas · Bensin Armada", dependent.blockedByLabel)
            }

            val runner = FakeCashierSyncRunner()
            val store = ViewModelStore()
            try {
                val viewModel = createViewModel(store, runner)
                viewModel.uiState.first { !it.isInitialLoading && it.blockedCount == 5 }
                viewModel.onSyncNowClick()
                runner.completeRun(
                    SyncRunSummary(
                        runId = 1L,
                        ownerUserId = "kasir-a",
                        includedFailed = true,
                        syncedCount = 0,
                        failedCount = 0,
                        outcome = SyncRunOutcome.SUCCESS,
                        completedAtMillis = fakeClockMillis,
                    )
                )
                val finishedState = viewModel.uiState.first {
                    !it.isSyncing && it.feedbackMessage?.startsWith("Belum ada data yang terkirim") == true
                }
                assertEquals(
                    "Belum ada data yang terkirim. 5 data tertahan oleh 1 data yang perlu dicek.",
                    finishedState.feedbackMessage,
                )
                assertTrue(finishedState.isFeedbackError)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun deferredFutureClockItemShowsHhmmMessageAndRepositoryEmitsClockWarnings() = runBlocking {
        withTimeout(10_000L) {
            var wallMillis = fakeClockMillis + 3_600_000L // +1h skew
            var elapsedMillis = 100_000L
            var currentBoot = 1L
            val trustedClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { wallMillis },
                elapsedRealtimeMillis = { elapsedMillis },
                bootCountProvider = { currentBoot },
            )
            trustedClock.recordServerSample(
                serverTimeIso = Instant.ofEpochMilli(fakeClockMillis).toString(),
                requestElapsedMillis = 100_000L,
                responseElapsedMillis = 100_000L,
            )

            val clockRepo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { wallMillis },
                monotonicClockMillis = { elapsedMillis },
                bootCountProvider = { currentBoot },
                trustedOfflineClock = trustedClock,
                ioDispatcher = testDispatcher,
            )

            val sess = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    serverId = "srv-clock",
                    clientGeneratedId = "sess-clock",
                    cashierUserId = "kasir-a",
                    status = "OPEN",
                    openedAt = fakeClockMillis - 600_000L,
                    startingCash = ScaledDecimal2.ofWhole(100_000L),
                    syncStatus = SyncStatus.SYNCED,
                )
            )
            val futureOccurredAt = fakeClockMillis + 300_000L
            val expId = database.cashExpenseDao().upsert(
                LocalCashExpenseEntity(
                    clientGeneratedId = "exp-future-ui",
                    cashSessionLocalId = sess,
                    cashSessionServerId = "srv-clock",
                    category = "CASH_OUT: Bensin",
                    description = "Bensin",
                    amount = ScaledDecimal2.ofWhole(10_000L),
                    occurredAt = futureOccurredAt,
                    syncStatus = SyncStatus.PENDING,
                )
            )
            val qId = database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_EXPENSE,
                    entityLocalId = expId,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                    lastError = "Waktu pengeluaran kas di masa depan",
                    lastErrorCode = "OFFLINE_OCCURRED_AT_INVALID",
                )
            )

            val expectedHhmm = Instant.ofEpochMilli(futureOccurredAt + 60_000L)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID")))

            val skewedSnapshot = clockRepo.observeSnapshot().first { it.items.size == 1 }
            assertEquals(CashierClockWarningKind.DEVICE_CLOCK_SKEWED, skewedSnapshot.clockWarning?.kind)
            val item = skewedSnapshot.items.first { it.id == "queue-$qId" }
            assertTrue(item.isDeferredByClock)
            assertEquals(
                "Jam di data ini terlalu maju. Akan dikirim otomatis setelah $expectedHhmm.",
                item.failureReason,
            )

        // Simulate reboot -> UNCALIBRATED_AFTER_REBOOT warning
        currentBoot = 2L
        elapsedMillis = 1_000L
        wallMillis = fakeClockMillis
        trustedClock.recordServerSample(
            serverTimeIso = Instant.ofEpochMilli(fakeClockMillis).toString(),
            requestElapsedMillis = 1_000L,
            responseElapsedMillis = 1_000L,
        )
        currentBoot = 3L
        elapsedMillis = 500L
        val rebootSnapshot = clockRepo.observeSnapshot().first {
            it.clockWarning?.kind == CashierClockWarningKind.UNCALIBRATED_AFTER_REBOOT
        }
        assertEquals(
            CashierClockWarningKind.UNCALIBRATED_AFTER_REBOOT,
            rebootSnapshot.clockWarning?.kind,
        )
        }
    }

    @Test
    fun clockSkewWarningShowsDirectionOnEmptyQueueForNegativeAndPositiveSkews() = runBlocking {
        withTimeout(10_000L) {
            var wallMillis = fakeClockMillis
            val elapsedMillis = 100_000L
            val trustedClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { wallMillis },
                elapsedRealtimeMillis = { elapsedMillis },
                bootCountProvider = { 1L },
            )
            trustedClock.recordServerSample(
                serverTimeIso = Instant.ofEpochMilli(fakeClockMillis).toString(),
                requestElapsedMillis = 100_000L,
                responseElapsedMillis = 100_000L,
            )
            val debugRepo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { wallMillis },
                monotonicClockMillis = { elapsedMillis },
                bootCountProvider = { 1L },
                trustedOfflineClock = trustedClock,
                isDebugBuild = true,
                ioDispatcher = testDispatcher,
            )

            // -60 minutes skew on empty queue
            wallMillis = fakeClockMillis - 60L * 60_000L
            debugRepo.notifyClockCheck()
            val minusOneHour = debugRepo.observeSnapshot().first {
                it.clockWarning?.message?.contains("lebih lambat 60 menit") == true
            }
            assertTrue(minusOneHour.items.isEmpty())
            assertEquals(CashierClockWarningKind.DEVICE_CLOCK_SKEWED, minusOneHour.clockWarning?.kind)
            assertTrue(minusOneHour.debugClockInfo?.contains("-60 menit") == true)

            // -23 hours (-1380 minutes) skew on empty queue
            wallMillis = fakeClockMillis - 23L * 60L * 60_000L
            debugRepo.notifyClockCheck()
            val minus23Hours = debugRepo.observeSnapshot().first {
                it.clockWarning?.message?.contains("lebih lambat 1380 menit") == true
            }
            assertTrue(minus23Hours.items.isEmpty())
            assertTrue(minus23Hours.debugClockInfo?.contains("-1380 menit") == true)

            // +60 minutes skew on empty queue
            wallMillis = fakeClockMillis + 60L * 60_000L
            debugRepo.notifyClockCheck()
            val plusOneHour = debugRepo.observeSnapshot().first {
                it.clockWarning?.message?.contains("lebih cepat 60 menit") == true
            }
            assertTrue(plusOneHour.items.isEmpty())
            assertTrue(plusOneHour.debugClockInfo?.contains("+60 menit") == true)
        }
    }

    @Test
    fun clockSkewReEvaluatesAfterResumeAndPinUnlockWithFreshClockInstance() = runBlocking {
        withTimeout(10_000L) {
            val elapsedMillis = 100_000L
            // First session calibrated & persisted anchor in Room
            val initialClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { fakeClockMillis },
                elapsedRealtimeMillis = { elapsedMillis },
                bootCountProvider = { 1L },
            )
            initialClock.recordServerSample(
                serverTimeIso = Instant.ofEpochMilli(fakeClockMillis).toString(),
                requestElapsedMillis = elapsedMillis,
                responseElapsedMillis = elapsedMillis,
            )

            // Simulate user went to Settings, turned clock back -1h, and returned through PIN unlock
            // onto a fresh/recreated screen where TrustedOfflineClock has not yet loaded from Room
            val skewedWallMillis = fakeClockMillis - 3_600_000L
            val resumedClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { skewedWallMillis },
                elapsedRealtimeMillis = { elapsedMillis },
                bootCountProvider = { 1L },
            )
            val repo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { skewedWallMillis },
                monotonicClockMillis = { elapsedMillis },
                bootCountProvider = { 1L },
                trustedOfflineClock = resumedClock,
                isDebugBuild = true,
                ioDispatcher = testDispatcher,
            )
            val runner = FakeCashierSyncRunner()
            val store = ViewModelStore()
            try {
                val vmFactory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return CashierSyncViewModel(repository = repo, runner = runner) as T
                    }
                }
                val viewModel = ViewModelProvider(store, vmFactory)[CashierSyncViewModel::class.java]
                viewModel.onScreenResumed()
                val resumedState = viewModel.uiState.first {
                    !it.isInitialLoading && it.clockWarning?.kind == CashierClockWarningKind.DEVICE_CLOCK_SKEWED
                }
                assertTrue(resumedState.clockWarning?.message?.contains("lebih lambat 60 menit") == true)
                assertTrue(resumedState.debugClockInfo?.contains("-60 menit") == true)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun manualSyncWhenQueueEmptyShowsSemuaDataSudahTersinkron() = runBlocking {
        withTimeout(10_000L) {
            val runner = FakeCashierSyncRunner()
            val store = ViewModelStore()
            try {
                val viewModel = createViewModel(store, runner)
                viewModel.uiState.first { !it.isInitialLoading && it.isServerOnline && it.items.isEmpty() }

                viewModel.onSyncNowClick()
                viewModel.uiState.first { it.isSyncing }

                runner.completeRun(
                    SyncRunSummary(
                        runId = 1L,
                        ownerUserId = "kasir-a",
                        includedFailed = true,
                        syncedCount = 0,
                        failedCount = 0,
                        outcome = SyncRunOutcome.SUCCESS,
                        completedAtMillis = fakeClockMillis,
                    )
                )

                val finishedState = viewModel.uiState.first {
                    !it.isSyncing && it.feedbackMessage == "Semua data sudah terkirim."
                }
                assertEquals("Semua data sudah terkirim.", finishedState.feedbackMessage)
                assertFalse(finishedState.isFeedbackError)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun ownerAndAdminSeeOwnNonCashierPendingSubmissionsAndIsolateOtherUsers() = runBlocking {
        withTimeout(10_000L) {
            val ownerSession = SessionManager(
                FakeSyncTokenStore(
                    user = SessionUser(
                        name = "Pemilik Toko",
                        role = "OWNER",
                        isActive = true,
                        joinedAt = "2026-01-01",
                        lastLoginAt = null,
                        userId = "owner-1",
                    )
                )
            )
            val ownerStatusRepo = OfflineStatusRepository(
                networkMonitor = object : NetworkConnectivity {
                    override fun isOnline(): Boolean = onlineFlow.value
                    override fun observeOnline(): Flow<Boolean> = onlineFlow
                },
                backendHealthMonitor = healthMonitor,
                localAppSettingsDataSource = settings,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                activeUserIdFlow = ownerSession.activeUserIdFlow,
                pendingSubmissionDao = database.pendingSubmissionDao(),
                clockMillis = { fakeClockMillis },
                monotonicClockMillis = { fakeClockMillis },
                bootCountProvider = { 1L },
            )
            val ownerSyncRepo = CashierSyncRepository(
                offlineStatusRepository = ownerStatusRepo,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = ownerSession.activeUserIdFlow,
                activeUserIdProvider = { ownerSession.resolveOwnerUserId() },
                clockMillis = { fakeClockMillis },
                monotonicClockMillis = { fakeClockMillis },
                bootCountProvider = { 1L },
                ioDispatcher = testDispatcher,
            )

            // Owner's own supplier payment + purchase pending submissions
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    ownerUserId = "owner-1",
                    scope = PendingSubmissionScopes.supplierPayment("pay-1"),
                    idempotencyKey = "idem-sup-1",
                    intentJson = """{"payableId":"pay-1","normalizedAmount":"250000","method":"transfer","reference":"BCA-01"}""",
                    status = PendingSubmissionStatus.AMBIGUOUS.name,
                    createdAt = fakeClockMillis - 5_000L,
                    updatedAt = fakeClockMillis - 5_000L,
                    createdAtElapsedMillis = fakeClockMillis - 5_000L,
                    bootCount = 1L,
                )
            )
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    ownerUserId = "owner-1",
                    scope = PendingSubmissionScopes.PURCHASE,
                    idempotencyKey = "idem-pur-1",
                    intentJson = """{"supplierId":"sup-1","invoiceNo":"INV-88","paymentMethod":"tunai","normalizedAmountPaid":"150000","dueDays":0,"items":[{"productId":"p-1","normalizedQty":"2","normalizedPrice":"75000"}]}""",
                    status = PendingSubmissionStatus.IN_FLIGHT.name,
                    createdAt = fakeClockMillis - 3_000L,
                    updatedAt = fakeClockMillis - 3_000L,
                    createdAtElapsedMillis = fakeClockMillis - 3_000L,
                    bootCount = 1L,
                )
            )
            val cancellation = UncertainInstallmentCancellation(
                InstallmentCancellation("p-1", "Pak Budi", 200_000L, "Salah nominal", isCash = true), "rcv-rev-1", fakeClockMillis - 4_000L,
            ).record(PendingSubmissionStatus.AMBIGUOUS, fakeClockMillis - 4_000L)
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    ownerUserId = "owner-1",
                    scope = cancellation.scope,
                    idempotencyKey = cancellation.idempotencyKey,
                    intentJson = cancellation.intentJson,
                    status = cancellation.status.name,
                    createdAt = cancellation.createdAt,
                    updatedAt = cancellation.updatedAt,
                )
            )
            // Other user's pending submission & sync_queue item must NOT appear in owner's item list
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    ownerUserId = "kasir-a",
                    scope = PendingSubmissionScopes.CASHIER_REFUND,
                    idempotencyKey = "idem-kasir-a",
                    intentJson = """{"transactionId":"tx-a","reason":"Salah"}""",
                    status = PendingSubmissionStatus.AMBIGUOUS.name,
                    createdAt = fakeClockMillis - 2_000L,
                    updatedAt = fakeClockMillis - 2_000L,
                    createdAtElapsedMillis = fakeClockMillis - 2_000L,
                    bootCount = 1L,
                )
            )
            val sessKasir = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    clientGeneratedId = "sess-kasir-other",
                    cashierUserId = "kasir-a",
                    status = "OPEN",
                    startingCash = ScaledDecimal2.ofWhole(100_000L),
                    syncStatus = SyncStatus.PENDING,
                )
            )
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_SESSION,
                    entityLocalId = sessKasir,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.PENDING,
                )
            )

            val snapshot = ownerSyncRepo.observeSnapshot().first { it.items.size == 3 }
            assertEquals(1, snapshot.sendingCount)
            assertEquals(2, snapshot.needsCheckCount)
            assertEquals(1, snapshot.otherUsersPendingSyncCount)
            val supItem = snapshot.items.first { it.kind == CashierSyncItemKind.SUPPLIER_PAYMENT }
            assertEquals("Pembayaran hutang supplier", supItem.title)
            assertTrue(supItem.summary.contains("TRANSFER"))
            val cancelItem = snapshot.items.first { it.title == "Batalkan pembayaran piutang" }
            assertEquals("Pak Budi · Rp 200.000", cancelItem.summary)
            val purItem = snapshot.items.first { it.kind == CashierSyncItemKind.PURCHASE }
            assertEquals("Barang masuk", purItem.title)
            assertFalse("Harga beli tidak ditulis di Status sinkron", purItem.summary.contains("150"))
        }
    }

    @Test
    fun clockSkewWarningAppearsReactivelyWhenDeviceClockChangesWithoutReopeningScreen() = runBlocking {
        withTimeout(10_000L) {
            var wallMillis = fakeClockMillis
            val elapsedMillis = 100_000L
            val trustedClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { wallMillis },
                elapsedRealtimeMillis = { elapsedMillis },
                bootCountProvider = { 1L },
            )
            trustedClock.recordServerSample(
                serverTimeIso = Instant.ofEpochMilli(fakeClockMillis).toString(),
                requestElapsedMillis = 100_000L,
                responseElapsedMillis = 100_000L,
            )

            val debugRepo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { wallMillis },
                monotonicClockMillis = { elapsedMillis },
                bootCountProvider = { 1L },
                trustedOfflineClock = trustedClock,
                isDebugBuild = true,
                ioDispatcher = testDispatcher,
            )

            val runner = FakeCashierSyncRunner()
            val store = ViewModelStore()
            try {
                val vmFactory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return CashierSyncViewModel(repository = debugRepo, runner = runner) as T
                    }
                }
                val viewModel = ViewModelProvider(store, vmFactory)[CashierSyncViewModel::class.java]
                val initial = viewModel.uiState.first { !it.isInitialLoading }
                assertEquals(null, initial.clockWarning)
                assertTrue(initial.debugClockInfo?.contains("+0 menit") == true)

                // Move device clock +1 hour forward and trigger tick/broadcast WITHOUT recreating ViewModel
                wallMillis = fakeClockMillis + 3_600_000L
                viewModel.onClockTick()

                val skewed = viewModel.uiState.first {
                    it.clockWarning?.kind == CashierClockWarningKind.DEVICE_CLOCK_SKEWED
                }
                assertEquals(CashierClockWarningKind.DEVICE_CLOCK_SKEWED, skewed.clockWarning?.kind)
                assertTrue(skewed.debugClockInfo?.contains("+60 menit") == true)
            } finally {
                store.clear()
            }

            // Release build hides debugClockInfo completely
            val releaseRepo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { wallMillis },
                monotonicClockMillis = { elapsedMillis },
                bootCountProvider = { 1L },
                trustedOfflineClock = trustedClock,
                isDebugBuild = false,
                ioDispatcher = testDispatcher,
            )
            val releaseSnapshot = releaseRepo.observeSnapshot().first()
            assertEquals(null, releaseSnapshot.debugClockInfo)
        }
    }

    @Test
    fun showsNotCalibratedWarningWhenOnlineWithoutAnchorAndHidesWhenOffline() = runBlocking {
        withTimeout(10_000L) {
            val uncalibratedClock = TrustedOfflineClock(
                localAppSettingsDataSource = settings,
                wallClockMillis = { fakeClockMillis },
                elapsedRealtimeMillis = { fakeClockMillis },
                bootCountProvider = { 1L },
            )
            val repo = CashierSyncRepository(
                offlineStatusRepository = offlineStatusRepository,
                syncQueueDao = database.syncQueueDao(),
                cashSessionDao = database.cashSessionDao(),
                transactionDao = database.transactionDao(),
                cashExpenseDao = database.cashExpenseDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                localAppSettingsDataSource = settings,
                activeUserIdFlow = sessionManager.activeUserIdFlow,
                activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
                clockMillis = { fakeClockMillis },
                monotonicClockMillis = { fakeClockMillis },
                bootCountProvider = { 1L },
                trustedOfflineClock = uncalibratedClock,
                isDebugBuild = true,
                ioDispatcher = testDispatcher,
            )

            healthMonitor.markConnected()
            val onlineSnapshot = repo.observeSnapshot().first { it.isServerOnline }
            assertEquals(CashierClockWarningKind.NOT_CALIBRATED_ONLINE, onlineSnapshot.clockWarning?.kind)
            assertEquals("Jam HP ini belum dicocokkan. Sambungkan internet.", onlineSnapshot.clockWarning?.message)
            assertEquals("Selisih jam HP vs server: belum terkalibrasi", onlineSnapshot.debugClockInfo)

            healthMonitor.markUnreachable()
            val offlineSnapshot = repo.observeSnapshot().first { !it.isServerOnline }
            assertEquals(null, offlineSnapshot.clockWarning)
        }
    }

    @Test
    fun inReviewAndRecentSyncedItemsShowBadgesDetailsAndOnlyStuckItemsAreDeletable() = runBlocking {
        withTimeout(10_000L) {
            val sess = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    clientGeneratedId = "sess-review",
                    cashierUserId = "kasir-a",
                    status = "OPEN",
                    startingCash = ScaledDecimal2.ofWhole(100_000L),
                    syncStatus = SyncStatus.SYNCED,
                    serverId = "srv-sess",
                )
            )
            val txReview = database.transactionDao().upsert(
                LocalTransactionEntity(
                    clientGeneratedId = "tx-review",
                    transactionCode = "TRX-01-000123",
                    cashSessionLocalId = sess,
                    cashierUserId = "kasir-a",
                    status = "PAID",
                    total = ScaledDecimal2.ofWhole(60_000L),
                    paidAmount = ScaledDecimal2.ofWhole(60_000L),
                    syncStatus = SyncStatus.IN_REVIEW,
                )
            )
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.TRANSACTION,
                    entityLocalId = txReview,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{\"clientGeneratedId\":\"tx-review\"}",
                    status = SyncStatus.IN_REVIEW,
                    lastErrorCode = "OFFLINE_STOCK_INSUFFICIENT",
                    ownerUserId = "kasir-a",
                )
            )
            val expSynced = database.cashExpenseDao().upsert(
                LocalCashExpenseEntity(
                    clientGeneratedId = "exp-synced",
                    cashSessionLocalId = sess,
                    category = "Bensin",
                    description = "Bensin",
                    amount = ScaledDecimal2.ofWhole(20_000L),
                    syncStatus = SyncStatus.SYNCED,
                    expenseNumber = "EXP-20261210-0001",
                )
            )
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_EXPENSE,
                    entityLocalId = expSynced,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.SYNCED,
                    ownerUserId = "kasir-a",
                    syncedAt = fakeClockMillis - 60_000L,
                    documentNumber = "EXP-20261210-0001",
                )
            )
            // Tersinkron lebih dari 24 jam lalu: tidak ditampilkan lagi.
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CASH_EXPENSE,
                    entityLocalId = expSynced,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = SyncStatus.SYNCED,
                    ownerUserId = "kasir-a",
                    syncedAt = fakeClockMillis - 25L * 3_600_000L,
                )
            )

            val snapshot = repository.observeSnapshot().first { it.items.size == 2 }
            val review = snapshot.items.first { it.status == CashierSyncItemStatus.WAITING_OWNER }
            assertEquals("OFFLINE_STOCK_INSUFFICIENT", review.errorCode)
            assertEquals("TRX-01-000123", review.documentNumber)
            assertEquals("{\"clientGeneratedId\":\"tx-review\"}", review.payloadJson)
            assertNotNull(review.queueId)
            assertEquals(1, snapshot.needsCheckCount)

            val synced = snapshot.items.first { it.status == CashierSyncItemStatus.SYNCED }
            assertEquals("EXP-20261210-0001", synced.documentNumber)
            assertEquals(null, synced.errorCode)
            assertEquals(0, snapshot.pendingCount)
        }
    }

    @Test
    fun cashInWaitsForItsShiftAndIsShownAsKasMasuk() = runBlocking {
        withTimeout(10_000L) {
            val shift = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    clientGeneratedId = "shift-1", cashierUserId = "kasir-a", status = "CLOSED",
                    startingCash = ScaledDecimal2.ofWhole(100_000L), syncStatus = SyncStatus.PENDING,
                )
            )
            val cashIn = database.cashExpenseDao().upsert(
                LocalCashExpenseEntity(
                    clientGeneratedId = "in-1", cashSessionLocalId = shift, category = "CASH_IN: Setoran brankas",
                    description = "Uang receh", amount = ScaledDecimal2.ofWhole(150_000L), syncStatus = SyncStatus.PENDING,
                )
            )
            suspend fun enqueue(type: SyncEntityType, id: Long, operation: SyncOperation, status: SyncStatus) = database.syncQueueDao().enqueue(
                SyncQueueEntity(entityType = type, entityLocalId = id, operation = operation, payloadJson = "{}", status = status, ownerUserId = "kasir-a")
            )
            suspend fun shown(kind: CashierSyncItemKind) = repository.observeSnapshot().first { s -> s.items.any { it.kind == kind } }.items.first { it.kind == kind }

            val open = enqueue(SyncEntityType.CASH_SESSION, shift, SyncOperation.CREATE, SyncStatus.FAILED)
            val waiting = enqueue(SyncEntityType.CASH_IN, cashIn, SyncOperation.CREATE, SyncStatus.PENDING)
            val item = shown(CashierSyncItemKind.CASH_IN)
            assertEquals("Kas masuk" to "Uang receh · Rp 150.000", item.title to item.summary)
            assertTrue("menunggu buka shift: ${item.blockedByLabel}", item.blockedByLabel.orEmpty().startsWith("Buka shift"))

            database.syncQueueDao().deleteByIds(listOf(open, waiting))
            enqueue(SyncEntityType.CASH_IN, cashIn, SyncOperation.CREATE, SyncStatus.FAILED)
            enqueue(SyncEntityType.CASH_SESSION, shift, SyncOperation.UPDATE, SyncStatus.PENDING)
            assertEquals("Kas masuk · Uang receh", shown(CashierSyncItemKind.CLOSE_CASH_SESSION).blockedByLabel)
        }
    }

    private fun createViewModel(
        store: ViewModelStore,
        runner: CashierSyncRunner,
    ): CashierSyncViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CashierSyncViewModel(repository = repository, runner = runner) as T
            }
        }
        return ViewModelProvider(store, factory)[CashierSyncViewModel::class.java]
    }

    private class FakeCashierSyncRunner : CashierSyncRunner {
        private val runningFlow = MutableStateFlow(false)
        private val summaryFlow = MutableStateFlow<SyncRunSummary?>(null)
        var triggerCalls = 0

        override val isAnySyncRunning: Flow<Boolean> = runningFlow
        override val lastRunSummary: Flow<SyncRunSummary?> = summaryFlow

        override suspend fun triggerManualSyncNow(): SyncNowScheduleResult {
            triggerCalls += 1
            runningFlow.value = true
            return SyncNowScheduleResult.ENQUEUED
        }

        override suspend fun refreshServerStatus(): BackendStatus = BackendStatus.CONNECTED

        fun setRunning(running: Boolean) {
            runningFlow.value = running
        }

        fun completeRun(summary: SyncRunSummary) {
            summaryFlow.value = summary
            runningFlow.value = false
        }
    }

    private class FakeSyncTokenStore(
        private var user: SessionUser?,
    ) : TokenStore {
        override fun readAccessToken(): String? = "token"
        override fun readRefreshToken(): String? = "refresh"
        override fun saveAccessToken(token: String) = Unit
        override fun saveTokens(accessToken: String, refreshToken: String) = Unit
        override fun readSessionUser(): SessionUser? = user
        override fun saveSessionUser(user: SessionUser) { this.user = user }
        override fun clearAccessToken() { user = null }
    }
}
