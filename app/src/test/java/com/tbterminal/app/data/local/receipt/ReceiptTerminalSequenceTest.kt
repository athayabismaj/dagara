package com.tbterminal.app.data.local.receipt

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.checkout.LocalCheckoutCommand
import com.tbterminal.app.data.local.checkout.LocalCheckoutItemCommand
import com.tbterminal.app.data.local.checkout.LocalCheckoutLookupService
import com.tbterminal.app.data.local.checkout.LocalCheckoutResult
import com.tbterminal.app.data.local.checkout.LocalCheckoutService
import com.tbterminal.app.data.local.database.CashSessionLocalDataSource
import com.tbterminal.app.data.local.database.CustomerLocalDataSource
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.PendingSubmissionScopes
import com.tbterminal.app.data.local.database.PendingSubmissionStatus
import com.tbterminal.app.data.local.database.ProductLocalDataSource
import com.tbterminal.app.data.local.database.RoomCheckoutDraftStore
import com.tbterminal.app.data.local.database.RoomPendingSubmissionStore
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.entity.LocalCashSessionEntity
import com.tbterminal.app.data.local.entity.LocalProductEntity
import com.tbterminal.app.data.local.entity.LocalReceiptCounterEntity
import com.tbterminal.app.data.local.entity.LocalTransactionEntity
import com.tbterminal.app.data.local.entity.LocalTransactionItemEntity
import com.tbterminal.app.data.local.entity.SyncQueueEntity
import com.tbterminal.app.data.local.model.ScaledDecimal2
import com.tbterminal.app.data.local.model.SyncEntityType
import com.tbterminal.app.data.local.model.SyncOperation
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.data.model.CashExpensePage
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashSessionPage
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.model.CheckoutPreview
import com.tbterminal.app.data.model.CheckoutPreviewCommand
import com.tbterminal.app.data.model.CheckoutPreviewItem
import com.tbterminal.app.data.model.CheckoutReceipt
import com.tbterminal.app.data.model.CheckoutSubmitCommand
import com.tbterminal.app.data.model.CreateProductCommand
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.model.CustomerPage
import com.tbterminal.app.data.model.PosTerminalDto
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductCategoryPage
import com.tbterminal.app.data.model.ProductCsvImportResult
import com.tbterminal.app.data.model.ProductCsvPreview
import com.tbterminal.app.data.model.ProductDetail
import com.tbterminal.app.data.model.ProductPage
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.model.ProductUnitPage
import com.tbterminal.app.data.model.ReassignTerminalRequestDto
import com.tbterminal.app.data.model.ReassignTerminalResponseDto
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.model.RegisterTerminalRequestDto
import com.tbterminal.app.data.model.StockAdjustmentPage
import com.tbterminal.app.data.model.StockCard
import com.tbterminal.app.data.model.StoreSettings
import com.tbterminal.app.data.model.TransactionRefundResult
import com.tbterminal.app.data.model.TransactionVoidResult
import com.tbterminal.app.data.model.UpdateProductCommand
import com.tbterminal.app.data.model.UpdateStoreSettingsCommand
import com.tbterminal.app.data.model.UpdateTerminalRequestDto
import com.tbterminal.app.data.network.SystemApi
import com.tbterminal.app.data.remote.ApiResponse
import com.tbterminal.app.data.remote.HealthApi
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.ReadinessDataDto
import com.tbterminal.app.data.remote.PreDispatchIOException
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.v1.CheckoutPreviewRequestDto
import com.tbterminal.app.data.remote.v1.CheckoutRequestDto
import com.tbterminal.app.data.remote.v1.CheckoutV1Api
import com.tbterminal.app.data.remote.v1.CreateManagerApprovalRequestDto
import com.tbterminal.app.data.remote.v1.CreateTerminalRequestDto
import com.tbterminal.app.data.remote.v1.ReassignTerminalV1Dto
import com.tbterminal.app.data.remote.v1.ReceiptSequenceDto
import com.tbterminal.app.data.remote.v1.TerminalV1Api
import com.tbterminal.app.data.remote.v1.UpdateTerminalV1RequestDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CheckoutRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.SystemRepository
import com.tbterminal.app.data.sync.BackendHealthMonitor
import com.tbterminal.app.data.sync.NetworkConnectivity
import com.tbterminal.app.data.sync.OfflineStatusRepository
import com.tbterminal.app.data.sync.TrustedOfflineClock
import com.tbterminal.app.ui.checkout.CheckoutViewModel
import com.tbterminal.app.ui.checkout.PaymentMethod
import com.tbterminal.app.ui.checkout.Product
import com.tbterminal.app.ui.common.UiText
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryViewModel
import com.tbterminal.app.ui.settings.SettingsViewModel
import java.io.IOException
import java.math.BigDecimal
import java.net.ConnectException
import java.time.Instant
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReceiptTerminalSequenceTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var settingsDataSource: LocalAppSettingsDataSource
    private lateinit var server: MockWebServer
    private lateinit var systemApi: SystemApi
    private lateinit var fakeSystemApi: FakeSeqSystemApi
    private lateinit var fakeSalesApi: FakeSeqSalesApi
    private lateinit var trustedClock: TrustedOfflineClock
    private lateinit var connectivity: FakeSeqConnectivity
    private lateinit var healthApi: FakeSeqHealthApi
    private lateinit var backendHealthMonitor: BackendHealthMonitor
    private lateinit var offlineStatusRepository: OfflineStatusRepository

    private var rawWallMillis = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli() // Intentionally wrong device clock
    private var elapsedMillis = 10_000L
    private var activeUserId = "kasir-A"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        settingsDataSource = LocalAppSettingsDataSource(database.appSettingDao())
        server = MockWebServer()
        server.start()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        systemApi = retrofit.create(SystemApi::class.java)
        fakeSystemApi = FakeSeqSystemApi()
        fakeSalesApi = FakeSeqSalesApi()
        trustedClock = TrustedOfflineClock(
            localAppSettingsDataSource = settingsDataSource,
            wallClockMillis = { rawWallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
        )
        connectivity = FakeSeqConnectivity(true)
        healthApi = FakeSeqHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        backendHealthMonitor = BackendHealthMonitor(
            healthApi = healthApi,
            networkMonitor = connectivity,
            throttleMillis = 30_000L,
            timeoutMillis = 1_000L,
            clockMillis = { elapsedMillis },
        )
        offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = connectivity,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = settingsDataSource,
            syncQueueDao = database.syncQueueDao(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun dailyResetAtWibMidnight_usesTrustedOfflineClockAndIgnoresWrongDeviceClockAndNonWibTimezone() = runTest(dispatcher) {
        val originalTz = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            // Wrong device wall clock is 2026-12-05, timezone is UTC, but TrustedOfflineClock is 2026-11-29T23:59:50+07:00
            trustedClock.recordServerSample("2026-11-29T23:59:50+07:00", elapsedMillis, elapsedMillis)
            settingsDataSource.setTerminalConfig("01", "HP Kasir", elapsedMillis)
            // Pemulihan counter awal hari ke server tidak boleh menggeser jam tepercaya di test ini.
            fakeSalesApi.serverTimeIso = ""
            val manager = buildSequenceManager()

            val first = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
            assertEquals("TRX-29112026-01-001", first.allocation.receiptNumber)
            assertEquals("2026-11-29", first.allocation.dateWib)

            // Cross WIB midnight -> 2026-11-30T00:00:05+07:00
            elapsedMillis += 15_000L
            val second = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
            assertEquals("TRX-30112026-01-001", second.allocation.receiptNumber)
            assertEquals("2026-11-30", second.allocation.dateWib)

            // Next on 30 Nov increments to 002
            val third = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
            assertEquals("TRX-30112026-01-002", third.allocation.receiptNumber)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun onlineAndOfflineShareSingleTightSequence_001Online_002Offline_003Online() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T10:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("01", "HP Kasir 1", elapsedMillis)
        fakeSystemApi.myTerminal = PosTerminalDto("t1", "01", "android-test-device", "HP Kasir 1", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T10:00:00+07:00"
        val manager = buildSequenceManager()
        val sessionLocalId = seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-1")
        val checkoutRepo = FakeSeqCheckoutRepository()
        val vm = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A")
        backendHealthMonitor.refresh(force = true)
        advanceUntilIdle()

        // 001 Online
        vm.addProduct(sampleProduct())
        advanceUntilIdle()
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals(1, checkoutRepo.submittedCommands.size)
        assertEquals("TRX-29112026-01-001", checkoutRepo.submittedCommands[0].receiptNumber)
        assertEquals(checkoutRepo.submittedCommands[0].idempotencyKey, checkoutRepo.submittedCommands[0].clientGeneratedId)

        // 002 Offline
        connectivity.online = false
        vm.addProduct(sampleProduct())
        advanceUntilIdle()
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        val localTxs = database.transactionDao().getNonDeletedForCashier("kasir-A")
        assertEquals(1, localTxs.size)
        assertEquals("TRX-29112026-01-002", localTxs.single().transactionCode)
        assertEquals(sessionLocalId, localTxs.single().cashSessionLocalId)

        // 003 Online
        connectivity.online = true
        backendHealthMonitor.refresh(force = true)
        vm.addProduct(sampleProduct())
        advanceUntilIdle()
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals(2, checkoutRepo.submittedCommands.size)
        assertEquals("TRX-29112026-01-003", checkoutRepo.submittedCommands[1].receiptNumber)
    }

    @Test
    fun retryAfterAmbiguousTimeout_reusesExactSameReceiptNumberIssuedAtAndKeys() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T14:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("02", "HP Kasir 2", elapsedMillis)
        fakeSystemApi.myTerminal = PosTerminalDto("t2", "02", "android-test-device", "HP Kasir 2", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T14:00:00+07:00"
        val manager = buildSequenceManager()
        seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-1")
        val checkoutRepo = FakeSeqCheckoutRepository().apply {
            nextSubmitResult = RepositoryResult.Error("NETWORK_TIMEOUT", "Timeout")
        }
        backendHealthMonitor.refresh(force = true)

        val vm1 = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A")
        advanceUntilIdle()
        vm1.addProduct(sampleProduct())
        advanceUntilIdle()
        vm1.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()

        val firstCmd = checkoutRepo.submittedCommands.single()
        assertEquals("TRX-29112026-02-001", firstCmd.receiptNumber)
        assertNotNull(firstCmd.receiptIssuedAt)
        assertEquals(firstCmd.idempotencyKey, firstCmd.clientGeneratedId)
        assertTrue(vm1.uiState.value.hasAmbiguousCheckout)

        // Advance time & simulate restart
        elapsedMillis += 60_000L
        val vm2 = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A")
        advanceUntilIdle()
        assertTrue(vm2.uiState.value.hasAmbiguousCheckout)
        vm2.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()

        assertEquals(2, checkoutRepo.submittedCommands.size)
        val retryCmd = checkoutRepo.submittedCommands[1]
        assertEquals(firstCmd.idempotencyKey, retryCmd.idempotencyKey)
        assertEquals(firstCmd.clientGeneratedId, retryCmd.clientGeneratedId)
        assertEquals(firstCmd.receiptNumber, retryCmd.receiptNumber)
        assertEquals(firstCmd.receiptIssuedAt, retryCmd.receiptIssuedAt)
        assertEquals(1, database.receiptCounterDao().get("02", "2026-11-29")?.lastSequence)
    }

    @Test
    fun definite4xxNonConflictRollsBackCounterOnlyIfLatest_andDoesNotRollbackIfNewerAllocated() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T11:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("01", "HP Kasir 1", elapsedMillis)
        fakeSystemApi.myTerminal = PosTerminalDto("t1", "01", "android-test-device", "HP Kasir 1", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T11:00:00+07:00"
        val manager = buildSequenceManager()
        seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-1")
        backendHealthMonitor.refresh(force = true)

        val checkoutRepo = FakeSeqCheckoutRepository().apply {
            nextSubmitResult = RepositoryResult.Error("STOCK_INSUFFICIENT", "Stok tidak cukup")
        }
        val vm = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A")
        advanceUntilIdle()

        vm.addProduct(sampleProduct())
        advanceUntilIdle()
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()

        assertEquals("TRX-29112026-01-001", checkoutRepo.submittedCommands[0].receiptNumber)
        // Counter rolled back to 0 so next checkout reuses 001!
        assertEquals(0, database.receiptCounterDao().get("01", "2026-11-29")?.lastSequence)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)

        // Retry succeeds and gets 001 again
        checkoutRepo.nextSubmitResult = null
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals("TRX-29112026-01-001", checkoutRepo.submittedCommands[1].receiptNumber)
        assertEquals(1, database.receiptCounterDao().get("01", "2026-11-29")?.lastSequence)

        // Allocate 002 separately, then rollback 001 -> counter must stay at 2!
        val seq2 = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-002", seq2.allocation.receiptNumber)
        assertFalse(manager.rollbackIfLatest("TRX-29112026-01-001"))
        assertEquals(2, database.receiptCounterDao().get("01", "2026-11-29")?.lastSequence)
    }

    @Test
    fun receiptNumberConflict409_keepsCartAndDraftIntact_createsNoLocalTx_syncsServerAndNextTapGetsNewNumber() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T12:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("01", "HP Kasir 1", elapsedMillis)
        fakeSystemApi.myTerminal = PosTerminalDto("t1", "01", "android-test-device", "HP Kasir 1", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T12:00:00+07:00"
        val manager = buildSequenceManager()
        seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-1")
        backendHealthMonitor.refresh(force = true)

        val checkoutRepo = FakeSeqCheckoutRepository().apply {
            nextSubmitResult = RepositoryResult.Error("RECEIPT_NUMBER_CONFLICT", "Nomor nota sudah terpakai")
        }
        val draftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-A" }, clockMillis = { elapsedMillis })
        val vm = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A", draftStore = draftStore)
        advanceUntilIdle()

        vm.addProduct(sampleProduct())
        advanceUntilIdle()
        assertNotNull(draftStore.load()?.activeCartJson)

        // Server already advanced to maxSequence = 5 when 409 syncFromServer() runs
        fakeSalesApi.maxSequence = 5
        fakeSalesApi.serverTimeIso = "2026-11-29T12:00:05+07:00"

        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()

        // Fase 11b-1: 001 kena 409 → counter dipulihkan dari server (5) → nomor baru 006 dikirim
        // otomatis dengan idempotencyKey YANG SAMA; tidak ada transaksi lokal, tidak ambigu.
        assertEquals(2, checkoutRepo.submittedCommands.size)
        assertEquals("TRX-29112026-01-001", checkoutRepo.submittedCommands[0].receiptNumber)
        assertEquals("TRX-29112026-01-006", checkoutRepo.submittedCommands[1].receiptNumber)
        assertEquals(checkoutRepo.submittedCommands[0].idempotencyKey, checkoutRepo.submittedCommands[1].idempotencyKey)
        assertEquals(0, database.transactionDao().getNonDeletedForCashier("kasir-A").size)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals(6, database.receiptCounterDao().get("01", "2026-11-29")?.lastSequence)
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test
    fun twoUsersOnSameDeviceShareOneSequence() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T09:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("03", "HP Bersama", elapsedMillis)
        fakeSystemApi.myTerminal = PosTerminalDto("t3", "03", "android-test-device", "HP Bersama", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T09:00:00+07:00"
        val manager = buildSequenceManager()
        seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-A")
        seedProductAndOpenSession(cashierId = "kasir-B", serverSessionId = "sess-B")
        backendHealthMonitor.refresh(force = true)

        val repoA = FakeSeqCheckoutRepository()
        val vmA = buildCheckoutViewModel(repoA, manager, cashierId = "kasir-A")
        advanceUntilIdle()
        vmA.addProduct(sampleProduct())
        advanceUntilIdle()
        vmA.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals("TRX-29112026-03-001", repoA.submittedCommands.single().receiptNumber)

        // Kasir B logs in on same device -> gets 002 (offline)
        connectivity.online = false
        val vmB = buildCheckoutViewModel(FakeSeqCheckoutRepository(), manager, cashierId = "kasir-B")
        advanceUntilIdle()
        vmB.addProduct(sampleProduct())
        advanceUntilIdle()
        vmB.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        val txB = database.transactionDao().getNonDeletedForCashier("kasir-B").single()
        assertEquals("TRX-29112026-03-002", txB.transactionCode)
    }

    @Test
    fun reinstallRecovery_handles4DigitsAndNeverLowersCounterWithLocalQueue() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T15:00:00+07:00", elapsedMillis, elapsedMillis)
        val manager = buildSequenceManager()
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-1",
                clientGeneratedId = "srv-prod-1",
                name = "Semen",
                priceSell = ScaledDecimal2.ofWhole(70_000),
                priceBuy = ScaledDecimal2.ofWhole(55_000),
                stock = ScaledDecimal2.ofWhole(50),
                syncStatus = SyncStatus.SYNCED,
            )
        )
        val sessId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "sess-1",
                clientGeneratedId = "sess-1",
                cashierUserId = "kasir-A",
                status = "OPEN",
                openedAt = trustedClock.nowMillis() - 60_000L,
                startingCash = ScaledDecimal2.ofWhole(100_000),
                syncStatus = SyncStatus.SYNCED,
            )
        )

        // Part A: Reinstall recovery with maxSequence = 999 -> next is 1000 (4 digits)
        fakeSystemApi.myTerminal = PosTerminalDto("t1", "01", "android-test-device", "HP 1", isActive = true)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 999
        fakeSalesApi.serverTimeIso = "2026-11-29T15:00:00+07:00"
        val syncRes = manager.syncFromServer() as TerminalSyncResult.Synced
        assertEquals(999, syncRes.effectiveLocalSequence)
        val alloc1000 = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-1000", alloc1000.allocation.receiptNumber)

        // Seed a higher pending local tx (1005) while server only knows 1002 -> recovery must keep 1005!
        database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "cli-1005",
                deviceId = "android-test-device",
                transactionCode = "TRX-29112026-01-1005",
                cashSessionLocalId = sessId,
                cashierUserId = "kasir-A",
                status = "PAID",
                subtotal = ScaledDecimal2.ofWhole(70_000),
                total = ScaledDecimal2.ofWhole(70_000),
                paidAmount = ScaledDecimal2.ofWhole(70_000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.PENDING,
                occurredAt = trustedClock.nowMillis(),
            )
        )
        fakeSalesApi.maxSequence = 1002
        fakeSalesApi.serverTimeIso = "2026-11-29T15:05:00+07:00"
        val recovered = manager.syncFromServer() as TerminalSyncResult.Synced
        assertEquals(1005, recovered.effectiveLocalSequence)
    }

    @Test
    fun startOfBusinessDay_recoversCounterFromServerBeforeFirstAllocation() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T08:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("01", "HP 1", elapsedMillis)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 7 // nota 001..007 sudah dibuat perangkat ini sebelum reinstall
        fakeSalesApi.serverTimeIso = "2026-11-29T08:00:00+07:00"
        val manager = buildSequenceManager()

        val alloc = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-008", alloc.allocation.receiptNumber)

        // Counter hari ini sudah ada -> tidak bertanya ke server lagi, urutan tetap lokal.
        fakeSalesApi.maxSequence = 100
        val next = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-009", next.allocation.receiptNumber)
    }

    @Test
    fun receiptNumberConflict_recoversPastConflictingNumberAndServerLastSequence() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T09:00:00+07:00", elapsedMillis, elapsedMillis)
        settingsDataSource.setTerminalConfig("01", "HP 1", elapsedMillis)
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 0
        fakeSalesApi.serverTimeIso = "2026-11-29T09:00:00+07:00"
        val manager = buildSequenceManager()
        val first = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-001", first.allocation.receiptNumber)

        // Server ternyata sudah punya s/d 004 (mis. HP lama dengan kode sama) -> 001 bentrok.
        fakeSalesApi.maxSequence = 4
        val recovered = manager.recoverAfterConflict(first.allocation.receiptNumber) as TerminalSyncResult.Synced
        assertEquals(4, recovered.effectiveLocalSequence)
        val retry = manager.allocateForOnlineCheckout() as ReceiptAllocationResult.Success
        assertEquals("TRX-29112026-01-005", retry.allocation.receiptNumber)

        // Bila server tertinggal dari nomor yang bentrok, counter tetap melewati nomor bentrok itu.
        fakeSalesApi.maxSequence = 2
        val recoveredAgain = manager.recoverAfterConflict("TRX-29112026-01-009") as TerminalSyncResult.Synced
        assertEquals(9, recoveredAgain.effectiveLocalSequence)
    }

    @Test
    fun unregisteredDeviceBlocksBothOnlineAndOfflineCheckoutWithSettingsMessage() = runTest(dispatcher) {
        trustedClock.recordServerSample("2026-11-29T10:00:00+07:00", elapsedMillis, elapsedMillis)
        fakeSystemApi.myTerminal = null
        val manager = buildSequenceManager()
        seedProductAndOpenSession(cashierId = "kasir-A", serverSessionId = "sess-1")
        backendHealthMonitor.refresh(force = true)

        val checkoutRepo = FakeSeqCheckoutRepository()
        val vm = buildCheckoutViewModel(checkoutRepo, manager, cashierId = "kasir-A")
        advanceUntilIdle()

        vm.addProduct(sampleProduct())
        advanceUntilIdle()

        // Online blocked before preview/submit
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals(0, checkoutRepo.previewCalls)
        assertEquals(0, checkoutRepo.submittedCommands.size)
        val onlineErr = (vm.uiState.value.errorEvent as UiText.DynamicString).value
        assertTrue(onlineErr.contains("belum terdaftar"))

        // Offline blocked without creating local tx
        connectivity.online = false
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
        advanceUntilIdle()
        assertEquals(0, database.transactionDao().getNonDeletedForCashier("kasir-A").size)
        val offlineErr = (vm.uiState.value.errorEvent as UiText.DynamicString).value
        assertTrue(offlineErr.contains("belum terdaftar"))
    }

    @Test
    fun settingsViewModel_autoFillsNextAvailableCodeAndSurfacesReassignWarning() = runTest(dispatcher) {
        fakeSystemApi.myTerminal = null
        fakeSystemApi.allTerminals = listOf(
            PosTerminalDto("t1", "01", "dev-1", "Kasir 1", isActive = true),
            PosTerminalDto("t2", "02", "dev-2", "Kasir 2", isActive = true),
        )
        fakeSalesApi.maxDate = "2026-11-29"
        fakeSalesApi.maxSequence = 12
        fakeSalesApi.serverTimeIso = "2026-11-29T13:00:00+07:00"
        val manager = buildSequenceManager()

        val vm = SettingsViewModel(
            systemRepository = SystemRepository(fakeSystemApi),
            localAppSettingsDataSource = settingsDataSource,
            loadRemoteSettings = false,
            terminalReceiptSequenceManager = manager,
        )
        advanceUntilIdle()
        assertEquals("03", vm.uiState.value.terminalCodeInput)
        assertNull(vm.uiState.value.terminalCode)

        // Reassign terminal 01 -> saves code 01 and surfaces server warning
        vm.reassignTerminal("01", "HP Pengganti")
        advanceUntilIdle()
        assertEquals("01", vm.uiState.value.terminalCode)
        assertTrue(vm.uiState.value.reassignWarningMessage?.contains("dev-1") == true)
    }

    @Test
    fun onlineHistoryViewModel_searchesNewCanonicalAnd4DigitReceiptNumbers() = runTest(dispatcher) {
        val capturedSearches = mutableListOf<String?>()
        val historyRepo = object : FakeSeqCashRepo() {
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
                if (sessionId == null) {
                    capturedSearches += search
                }
                val items = listOf(
                    CashTransaction(
                        id = "tx-1",
                        receiptId = "TRX-29112026-01-001",
                        sessionId = "s1",
                        customerId = null,
                        customerName = null,
                        type = "PENJUALAN",
                        status = "LUNAS",
                        total = BigDecimal("50000"),
                        paidAmount = BigDecimal("50000"),
                        remainingAmount = BigDecimal.ZERO,
                        createdAt = "2026-11-29T10:00:00+07:00",
                    ),
                    CashTransaction(
                        id = "tx-1000",
                        receiptId = "TRX-29112026-01-1000",
                        sessionId = "s1",
                        customerId = null,
                        customerName = null,
                        type = "PENJUALAN",
                        status = "LUNAS",
                        total = BigDecimal("90000"),
                        paidAmount = BigDecimal("90000"),
                        remainingAmount = BigDecimal.ZERO,
                        createdAt = "2026-11-29T18:00:00+07:00",
                    ),
                ).filter { search.isNullOrBlank() || it.receiptId.contains(search, ignoreCase = true) }
                return RepositoryResult.Success(CashTransactionPage(items, items.size.toLong(), page, limit, 1))
            }
        }

        val vm = AdminTransactionHistoryViewModel(repository = historyRepo)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.transactions.size)

        vm.updateSearchQuery("TRX-29112026-01-1000")
        advanceUntilIdle()
        assertEquals("TRX-29112026-01-1000", capturedSearches.last())
        assertEquals(listOf("TRX-29112026-01-1000"), vm.uiState.value.transactions.map { it.receiptId })
    }

    private fun buildSequenceManager(): TerminalReceiptSequenceManager {
        return TerminalReceiptSequenceManager(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            deviceIdProvider = { "android-test-device" },
            trustedOfflineClock = trustedClock,
            clockMillis = { trustedClock.readNowCached().millis },
            elapsedRealtimeMillis = { elapsedMillis },
            terminalApiProvider = { FakeSeqTerminalV1Api(fakeSystemApi) },
            checkoutApiProvider = { FakeSeqCheckoutV1Api(fakeSalesApi) },
        )
    }

    private fun buildCheckoutViewModel(
        checkoutRepo: CheckoutRepository,
        manager: TerminalReceiptSequenceManager,
        cashierId: String,
        draftStore: RoomCheckoutDraftStore? = null,
    ): CheckoutViewModel {
        val lookup = LocalCheckoutLookupService(
            productLocalDataSource = ProductLocalDataSource(database.productDao()),
            customerLocalDataSource = CustomerLocalDataSource(database.customerDao()),
            cashSessionDao = database.cashSessionDao(),
        )
        val localCheckoutService = LocalCheckoutService(
            database = database,
            deviceId = "android-test-device",
            trustedOfflineClock = trustedClock,
            receiptSequenceManager = manager,
        )
        return CheckoutViewModel(
            checkoutRepository = checkoutRepo,
            inventoryRepository = FakeSeqInventoryRepo(),
            customerRepository = FakeSeqCustomerRepo(),
            cashReconciliationRepository = FakeSeqCashRepo(cashierId),
            cashSessionLocalDataSource = CashSessionLocalDataSource(
                database.cashSessionDao(),
                database.transactionDao(),
                database.cashExpenseDao(),
                database.syncQueueDao(),
            ),
            localCheckoutLookupService = lookup,
            localCheckoutService = localCheckoutService,
            offlineStatusRepository = offlineStatusRepository,
            actorRole = "KASIR",
            clockMillis = { elapsedMillis },
            pendingSubmissionStore = RoomPendingSubmissionStore(
                dao = database.pendingSubmissionDao(),
                ownerUserIdProvider = { cashierId },
                clockMillis = { elapsedMillis },
            ),
            checkoutDraftStore = draftStore ?: RoomCheckoutDraftStore(
                dao = database.checkoutDraftDao(),
                ownerUserIdProvider = { cashierId },
                clockMillis = { elapsedMillis },
            ),
            productLocalDataSource = ProductLocalDataSource(database.productDao()),
            customerLocalDataSource = CustomerLocalDataSource(database.customerDao()),
            cartDraftSaveDebounceMs = 0L,
            cashierUserId = cashierId,
            terminalReceiptSequenceManager = manager,
        )
    }

    private suspend fun seedProductAndOpenSession(cashierId: String, serverSessionId: String): Long {
        if (database.productDao().getByServerId("prod-1") == null) {
            database.productDao().upsert(
                LocalProductEntity(
                    serverId = "prod-1",
                    clientGeneratedId = "server-product-prod-1",
                    name = "Semen Tiga Roda",
                    sku = "SMN-1",
                    unitServerId = "unit-sak",
                    unitName = "Sak",
                    priceSell = ScaledDecimal2.ofWhole(70_000L),
                    priceBuy = ScaledDecimal2.ofWhole(55_000L),
                    priceRetail = ScaledDecimal2.ofWhole(70_000L),
                    stock = ScaledDecimal2.ofWhole(100L),
                    syncStatus = SyncStatus.SYNCED,
                )
            )
        }
        return database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = serverSessionId,
                clientGeneratedId = serverSessionId,
                deviceId = "android-test-device",
                cashierUserId = cashierId,
                status = "OPEN",
                openedAt = 1_700_000_000_000L,
                startingCash = ScaledDecimal2.ofWhole(100_000L),
                syncStatus = SyncStatus.SYNCED,
            )
        )
    }

    private fun sampleProduct() = Product(
        productId = "prod-1",
        name = "Semen Tiga Roda",
        unitPrice = BigDecimal("70000"),
        sku = "SMN-1",
        unitName = "Sak",
        stockQty = BigDecimal("100"),
        baseUnitId = "unit-sak",
    )

    private class FakeSeqConnectivity(var online: Boolean) : NetworkConnectivity {
        override fun isOnline(): Boolean = online
        override fun observeOnline(): Flow<Boolean> = MutableStateFlow(online)
    }

    private class FakeSeqHealthApi(var nextResponse: Response<ApiEnvelope<ReadinessDataDto>>) : HealthApi {
        override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> = nextResponse
    }

    private open class FakeSeqCheckoutRepository : CheckoutRepository {
        var previewCalls = 0
        val submittedCommands = mutableListOf<CheckoutSubmitCommand>()
        var nextSubmitResult: RepositoryResult<CheckoutReceipt>? = null

        override suspend fun previewCheckout(command: CheckoutPreviewCommand): RepositoryResult<CheckoutPreview> {
            previewCalls += 1
            val total = command.items.fold(BigDecimal.ZERO) { acc, item ->
                acc.add(BigDecimal("70000").multiply(item.quantity))
            }
            return RepositoryResult.Success(
                CheckoutPreview(
                    checkoutAttemptId = "attempt-1",
                    discountFingerprint = "fp-1",
                    items = command.items.map { item ->
                        CheckoutPreviewItem(
                            productId = item.productId,
                            quantity = item.quantity,
                            unitPrice = BigDecimal("70000"),
                            grossLineTotal = BigDecimal("70000").multiply(item.quantity),
                            discountType = null,
                            discountValue = BigDecimal.ZERO,
                            discountAmount = BigDecimal.ZERO,
                            netLineTotal = BigDecimal("70000").multiply(item.quantity),
                        )
                    },
                    grossSubtotal = total,
                    itemDiscountTotal = BigDecimal.ZERO,
                    transactionDiscountAmount = BigDecimal.ZERO,
                    totalDiscountAmount = BigDecimal.ZERO,
                    effectiveDiscountPercent = BigDecimal.ZERO,
                    netTotal = total,
                    cashierDiscountLimitPercent = BigDecimal("10"),
                    approvalRequired = false,
                    expiresAt = "2099-01-01T00:00:00Z",
                )
            )
        }

        override suspend fun submitCheckout(command: CheckoutSubmitCommand): RepositoryResult<CheckoutReceipt> {
            submittedCommands += command
            nextSubmitResult?.let { nextSubmitResult = null; return it }
            return RepositoryResult.Success(
                CheckoutReceipt(
                    receiptId = command.receiptNumber ?: "TRX-FALLBACK",
                    transactionId = "srv-tx-${submittedCommands.size}",
                    amountTendered = command.amountPaid,
                    changeAmount = "0",
                    idempotentReplay = false,
                )
            )
        }
    }

    private open class FakeSeqCashRepo(private val cashierId: String = "kasir-A") : CashReconciliationRepository {
        override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(
            CashSession(
                id = "sess-1",
                userId = cashierId,
                openedAt = "2026-11-29T08:00:00+07:00",
                closedAt = null,
                openingCash = BigDecimal("100000"),
                closingCash = null,
                systemCash = BigDecimal("100000"),
                difference = null,
                totalExpenses = BigDecimal.ZERO,
                notes = null,
                status = "OPEN",
            )
        )
        override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("unused")
        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
        override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> = RepositoryResult.Success(CashTransactionPage(emptyList(), 0, 1, limit, 1))
        override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("unused")
        override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
        override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
        override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("unused")
        override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = error("unused")
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
        override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
    }

    private class FakeSeqInventoryRepo : InventoryRepository {
        override suspend fun getProductStocks(page: Int, limit: Int, search: String?): RepositoryResult<ProductStockPage> =
            RepositoryResult.Success(ProductStockPage(emptyList(), 0L, page, limit, 1))
        override suspend fun getStockAdjustments(page: Int, limit: Int, search: String?, type: String?): RepositoryResult<StockAdjustmentPage> = error("unused")
        override suspend fun getStockCard(page: Int, limit: Int, productId: String?, search: String?, type: String?, startDate: String?, endDate: String?): RepositoryResult<StockCard> = error("unused")
        override suspend fun getProduct(id: String) = error("unused")
        override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> = error("unused")
        override suspend fun getProductsPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductPage> = error("unused")
        override suspend fun createProduct(command: CreateProductCommand) = error("unused")
        override suspend fun updateProduct(id: String, command: UpdateProductCommand) = error("unused")
        override suspend fun deleteProduct(id: String) = error("unused")
        override suspend fun activateProduct(id: String) = error("unused")
        override suspend fun executeStockOpname(productId: String, adjustmentType: String, actualQty: BigDecimal, notes: String?) = error("unused")
        override suspend fun previewProductCsv(csv: String): RepositoryResult<ProductCsvPreview> = error("unused")
        override suspend fun commitProductCsv(csv: String): RepositoryResult<ProductCsvImportResult> = error("unused")
        override suspend fun createOpeningStock(productId: String, date: String, quantity: BigDecimal, note: String) = error("unused")
        override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> = error("unused")
        override suspend fun getCategoryPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductCategoryPage> = error("unused")
        override suspend fun createCategory(name: String) = error("unused")
        override suspend fun updateCategory(id: String, name: String) = error("unused")
        override suspend fun deleteCategory(id: String) = error("unused")
        override suspend fun getUnits(): RepositoryResult<List<ProductUnit>> = error("unused")
        override suspend fun getUnitPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductUnitPage> = error("unused")
        override suspend fun createUnit(name: String, symbol: String) = error("unused")
        override suspend fun updateUnit(id: String, name: String, symbol: String) = error("unused")
        override suspend fun deleteUnit(id: String) = error("unused")
    }

    private class FakeSeqCustomerRepo : CustomerRepository {
        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> =
            RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))
        override suspend fun getCustomerById(id: String): RepositoryResult<Customer> = error("unused")
        override suspend fun createCustomer(command: CustomerCommand) = error("unused")
        override suspend fun updateCustomer(id: String, command: CustomerCommand) = error("unused")
        override suspend fun deactivateCustomer(id: String) = error("unused")
        override suspend fun activateCustomer(id: String) = error("unused")
    }

    private class FakeSeqSystemApi : SystemApi {
        var myTerminal: PosTerminalDto? = null
        var allTerminals: List<PosTerminalDto> = emptyList()

        override suspend fun getAuditLogs(page: Int, limit: Int, action: String?, range: String?) = error("unused")
        override suspend fun getStoreSettings(): Response<ApiResponse<StoreSettings>> = error("unused")
        override suspend fun updateStoreSettings(command: UpdateStoreSettingsCommand): Response<ApiResponse<StoreSettings>> = error("unused")

        override suspend fun getTerminals(): Response<ApiResponse<List<PosTerminalDto>>> {
            return Response.success(ApiResponse(success = true, data = allTerminals))
        }

        override suspend fun getMyTerminal(deviceId: String, headerDeviceId: String): Response<ApiResponse<PosTerminalDto?>> {
            val active = myTerminal?.takeIf { it.deviceId == deviceId && it.isActive }
            return Response.success(
                ApiResponse(
                    success = true,
                    data = active,
                    message = if (active == null) "Perangkat belum terdaftar ke kode terminal" else null,
                )
            )
        }

        override suspend fun registerTerminal(request: RegisterTerminalRequestDto): Response<ApiResponse<PosTerminalDto>> {
            val created = PosTerminalDto(
                id = "t-${request.terminalCode}",
                terminalCode = request.terminalCode,
                deviceId = request.deviceId,
                label = request.label,
                isActive = true,
            )
            myTerminal = created
            allTerminals = (allTerminals.filterNot { it.terminalCode == request.terminalCode } + created)
                .sortedBy { it.terminalCode }
            return Response.success(ApiResponse(success = true, data = created))
        }

        override suspend fun updateTerminal(terminalCode: String, request: UpdateTerminalRequestDto): Response<ApiResponse<PosTerminalDto>> {
            val existing = allTerminals.firstOrNull { it.terminalCode == terminalCode } ?: myTerminal ?: error("unused")
            val updated = existing.copy(
                label = request.label ?: existing.label,
                isActive = request.isActive ?: existing.isActive,
            )
            if (myTerminal?.terminalCode == terminalCode) myTerminal = updated
            return Response.success(ApiResponse(success = true, data = updated))
        }

        override suspend fun reassignTerminal(
            terminalCode: String,
            request: ReassignTerminalRequestDto,
        ): Response<ApiResponse<ReassignTerminalResponseDto>> {
            val existing = allTerminals.firstOrNull { it.terminalCode == terminalCode }
            val prevDevice = existing?.deviceId ?: "dev-old"
            val updated = PosTerminalDto(
                id = existing?.id ?: "t-$terminalCode",
                terminalCode = terminalCode,
                deviceId = request.deviceId,
                label = request.label ?: existing?.label,
                isActive = true,
            )
            myTerminal = updated
            allTerminals = (allTerminals.filterNot { it.terminalCode == terminalCode } + updated)
                .sortedBy { it.terminalCode }
            return Response.success(
                ApiResponse(
                    success = true,
                    message = "Terminal berhasil dipindahkan",
                    data = ReassignTerminalResponseDto(
                        terminal = updated,
                        previousDeviceId = prevDevice,
                        warning = "Kode terminal $terminalCode telah dipindahkan ke perangkat baru. Transaksi offline dari perangkat lama ($prevDevice) akan ditolak.",
                    ),
                )
            )
        }
    }

    /** Status urutan nota server yang dibaca [FakeSeqCheckoutV1Api] (`/sales/receipt-sequence/next`). */
    private class FakeSeqSalesApi {
        var maxSequence: Int = 0
        var maxDate: String = "2026-11-29"
        var serverTimeIso: String = "2026-11-29T12:00:00+07:00"
    }

    /** Adapter v1 di atas state [FakeSeqSystemApi] (terminals/me, POST/GET terminals, reassign). */
    private class FakeSeqTerminalV1Api(private val legacy: FakeSeqSystemApi) : TerminalV1Api {
        private fun PosTerminalDto.toV1() = TerminalV1Dto(
            id = id,
            outletId = "outlet-1",
            terminalCode = terminalCode,
            deviceId = deviceId,
            label = label.orEmpty(),
            isActive = isActive,
        )

        override suspend fun getMyTerminal(deviceId: String, deviceIdQuery: String?): Response<ApiEnvelope<TerminalV1Dto?>> {
            val active = legacy.myTerminal?.takeIf { it.deviceId == deviceId && it.isActive }
            return Response.success(ApiEnvelope(data = active?.toV1()))
        }

        override suspend fun registerTerminal(request: CreateTerminalRequestDto): Response<ApiEnvelope<TerminalV1Dto>> {
            val body = legacy.registerTerminal(
                RegisterTerminalRequestDto(request.terminalCode, request.deviceId, request.label)
            ).body()!!.data!!
            return Response.success(ApiEnvelope(data = body.toV1()))
        }

        override suspend fun listTerminals(): Response<ApiEnvelope<List<TerminalV1Dto>>> =
            Response.success(ApiEnvelope(data = legacy.allTerminals.map { it.toV1() }))

        override suspend fun updateTerminal(
            code: String,
            request: UpdateTerminalV1RequestDto,
        ): Response<ApiEnvelope<TerminalV1Dto>> {
            val body = legacy.updateTerminal(
                code,
                UpdateTerminalRequestDto(label = request.label, isActive = request.isActive),
            ).body()!!.data!!
            return Response.success(ApiEnvelope(data = body.toV1()))
        }

        override suspend fun reassignTerminal(
            code: String,
            request: ReassignTerminalRequestDto,
        ): Response<ApiEnvelope<ReassignTerminalV1Dto>> {
            val payload = legacy.reassignTerminal(code, request).body()!!.data!!
            return Response.success(
                ApiEnvelope(
                    data = ReassignTerminalV1Dto(
                        terminal = payload.terminal.toV1(),
                        previousDeviceId = payload.previousDeviceId,
                        warning = payload.warning,
                    )
                )
            )
        }
    }

    /** Adapter v1 `GET /sales/receipt-sequence/next` di atas state [FakeSeqSalesApi]. */
    private class FakeSeqCheckoutV1Api(private val legacy: FakeSeqSalesApi) : CheckoutV1Api {
        var requestedDates = mutableListOf<String?>()

        override suspend fun receiptSequenceNext(deviceId: String, date: String?): Response<ApiEnvelope<ReceiptSequenceDto>> {
            requestedDates += date
            return Response.success(
                ApiEnvelope(
                    data = ReceiptSequenceDto(
                        terminalCode = "",
                        date = date ?: legacy.maxDate,
                        lastSequence = legacy.maxSequence.toLong(),
                        nextSequence = legacy.maxSequence + 1L,
                        serverTime = legacy.serverTimeIso,
                    )
                )
            )
        }

        override suspend fun preview(request: CheckoutPreviewRequestDto) = error("unused")
        override suspend fun checkout(request: CheckoutRequestDto, deviceId: String) = error("unused")
        override suspend fun listApprovers() = error("unused")
        override suspend fun createManagerApproval(request: CreateManagerApprovalRequestDto, deviceId: String) = error("unused")
    }
}
