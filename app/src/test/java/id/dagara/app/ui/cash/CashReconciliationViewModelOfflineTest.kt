package id.dagara.app.ui.cash

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.mapper.toLocalCashSessionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import id.dagara.app.data.remote.PreDispatchIOException
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.data.sync.OfflineStatusRepository
import java.io.EOFException
import java.io.IOException
import java.math.BigDecimal
import java.net.ConnectException
import java.net.SocketTimeoutException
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class CashReconciliationViewModelOfflineTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var cashSessionLocalDataSource: CashSessionLocalDataSource
    private lateinit var localCashSessionService: LocalCashSessionService
    private lateinit var localCashExpenseService: LocalCashExpenseService
    private lateinit var backendHealthMonitor: BackendHealthMonitor
    private lateinit var offlineStatusRepository: OfflineStatusRepository
    private var readinessCalls = 0
    private var readinessResponder: suspend () -> Response<ApiEnvelope<ReadinessDataDto>> = {
        Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
    }
    private var nowMillis = 1_800_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        readinessCalls = 0
        readinessResponder = {
            Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { command -> command.run() }
            .setTransactionExecutor { command -> command.run() }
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
            private val flow = MutableStateFlow(true)
            override fun isOnline(): Boolean = true
            override fun observeOnline(): Flow<Boolean> = flow
        }
        backendHealthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    readinessCalls++
                    return readinessResponder()
                }
            },
            networkMonitor = connectivity,
            throttleMillis = 30_000L,
            timeoutMillis = 1_000L,
            clockMillis = { nowMillis },
        )
        offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = connectivity,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = LocalAppSettingsDataSource(database.appSettingDao()),
            syncQueueDao = database.syncQueueDao(),
        )
    }

    private var cashMoves = 0

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun loadCashOnline_mirrorsSessionToRoom_andCloseOrPettyCashFallsBackWhenServerUnavailable() = runTest(dispatcher) {
        backendHealthMonitor.refresh(force = true)
        val remoteSession = CashSession(
            id = "srv-cash-uuid-1",
            userId = "kasir-1",
            userName = "Kasir Satu",
            openedAt = "2026-11-27T08:00:00+07:00",
            closedAt = null,
            openingCash = BigDecimal("250000"),
            closingCash = null,
            systemCash = BigDecimal("250000"),
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
        )
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(remoteSession)
        }
        val vm = buildVm(repo)
        advanceUntilIdle()

        val mirrored = cashSessionLocalDataSource.getCachedCashSessionByServerId("srv-cash-uuid-1")
        assertNotNull(mirrored)
        assertEquals(mirrored!!.localId, vm.uiState.value.localCashSessionId)
        assertEquals("srv-cash-uuid-1", vm.uiState.value.activeSession?.id)

        // HTTP 400 on closeSession while connected does NOT fallback
        repo.closeSessionResult = RepositoryResult.Error("HTTP_400", "Bad request")
        vm.onClosingCashChanged("250000")
        vm.closeSession()
        advanceUntilIdle()
        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)
        assertEquals("OPEN", cashSessionLocalDataSource.getCachedCashSessionByServerId("srv-cash-uuid-1")?.status)

        // HTTP 500 on petty cash stays online error (no local fallback)
        repo.addExpenseResult = RepositoryResult.Error("HTTP_500", "Internal error")
        vm.showPettyCashDialog(CashMovementType.CASH_OUT)
        vm.onPettyCashAmountChanged("15000")
        vm.onPettyCashDescriptionChanged("Parkir")
        vm.addPettyCash()
        advanceUntilIdle()
        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)
        assertTrue(localCashExpenseService.getLocalExpenses(mirrored.localId).isEmpty())
        assertEquals("gagal dicatat, laci tetap tertutup", 0, cashMoves)

        // CONNECTION_FAILED on petty cash falls back to local movement on mirrored session
        repo.addExpenseResult = RepositoryResult.Error("CONNECTION_FAILED", "Koneksi bermasalah")
        vm.onPettyCashAmountChanged("15000")
        vm.onPettyCashDescriptionChanged("Parkir")
        vm.addPettyCash()
        advanceUntilIdle()
        assertEquals(BackendStatus.UNREACHABLE, backendHealthMonitor.status.value)
        assertEquals(1, localCashExpenseService.getLocalExpenses(mirrored.localId).size)
        assertEquals("tercatat di HP, laci dibuka sekali", 1, cashMoves)

        // Restore CONNECTED + reload online state, then HTTP 503 on closeSession falls back & closes mirrored session
        backendHealthMonitor.markConnected()
        vm.loadCash()
        advanceUntilIdle()
        repo.closeSessionResult = RepositoryResult.Error("HTTP_503", "Gateway down")
        vm.onClosingCashChanged("235000")
        vm.closeSession()
        advanceUntilIdle()

        assertEquals(BackendStatus.UNREACHABLE, backendHealthMonitor.status.value)
        val closedLocal = cashSessionLocalDataSource.getCachedCashSessionByServerId("srv-cash-uuid-1")!!
        assertEquals("CLOSED", closedLocal.status)
        assertEquals(SyncStatus.PENDING, closedLocal.syncStatus)
        val closeQueue = database.syncQueueDao().getLatestForEntityAndOperation(
            entityLocalId = closedLocal.localId,
            entityType = SyncEntityType.CASH_SESSION,
            operation = SyncOperation.UPDATE,
        )
        assertNotNull(closeQueue)
        assertEquals(SyncStatus.PENDING, closeQueue?.status)
    }

    @Test
    fun openSession_whenServerUnavailable_reusesExistingOpenSessionOrOpensNewLocal_neverOnHttp500Or400() = runTest(dispatcher) {
        backendHealthMonitor.refresh(force = true)
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(null)
            openSessionResult = RepositoryResult.Error("HTTP_500", "Server error")
        }
        val vm = buildVm(repo)
        advanceUntilIdle()

        // 1. HTTP 500 -> does NOT fallback
        vm.onOpeningCashChanged("100000")
        vm.openSession()
        advanceUntilIdle()
        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)
        assertFalse(vm.uiState.value.hasActiveSession)
        assertEquals(null, cashSessionLocalDataSource.getLatestOpenSession("kasir-1"))

        // 2. HTTP 503 with no existing session -> opens 1 local session
        repo.openSessionResult = RepositoryResult.Error("HTTP_503", "Service unavailable")
        vm.onOpeningCashChanged("100000")
        vm.openSession()
        advanceUntilIdle()

        assertEquals(BackendStatus.UNREACHABLE, backendHealthMonitor.status.value)
        assertTrue(vm.uiState.value.hasActiveSession)
        val created = cashSessionLocalDataSource.getLatestOpenSession("kasir-1")
        assertNotNull(created)

        // 3. Another openSession attempt while OPEN session already exists -> reuses existing, no duplicate
        val vm2 = buildVm(repo)
        advanceUntilIdle()
        backendHealthMonitor.markConnected()
        repo.openSessionResult = RepositoryResult.Error("CONNECTION_FAILED", "Koneksi bermasalah")
        vm2.onOpeningCashChanged("300000")
        vm2.openSession()
        advanceUntilIdle()

        assertEquals(created!!.localId, vm2.uiState.value.localCashSessionId)
        assertEquals(1, database.cashSessionDao().getUnsyncedOfflineSessions().size)
    }

    @Test
    fun mirrorRemoteSession_doesNotOverwriteUnsyncedClosedLocalSession() = runTest(dispatcher) {
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(
                CashSession(
                    id = "srv-close-protect",
                    userId = "kasir-1",
                    openedAt = "2026-04-08T01:00:00Z",
                    closedAt = null,
                    openingCash = BigDecimal("100000"),
                    closingCash = null,
                    systemCash = null,
                    difference = null,
                    totalExpenses = BigDecimal.ZERO,
                    notes = "shift pagi",
                    status = "OPEN"
                )
            )
        }
        val vm = buildVm(repo)
        advanceUntilIdle()

        val mirroredLocalId = vm.uiState.value.localCashSessionId!!
        database.cashSessionDao().closeSession(
            localId = mirroredLocalId,
            status = "CLOSED",
            closedAt = nowMillis + 1_000L,
            expectedCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
            actualCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
            difference = ScaledDecimal2.ZERO,
            closingNote = "tutup offline",
            syncStatus = SyncStatus.PENDING,
            updatedAt = nowMillis + 1_000L,
        )

        val remoteOpen = (repo.activeSessionResult as RepositoryResult.Success).data!!
        val existingBefore = database.cashSessionDao().getByLocalId(mirroredLocalId)!!
        val mapped = remoteOpen.toLocalCashSessionEntity(existingBefore)
        assertEquals("CLOSED", mapped.status)
        assertEquals(SyncStatus.PENDING, mapped.syncStatus)

        cashSessionLocalDataSource.mirrorRemoteSession(remoteOpen)
        val afterDirectMirror = database.cashSessionDao().getByLocalId(mirroredLocalId)!!
        assertEquals("CLOSED", afterDirectMirror.status)
        assertEquals(SyncStatus.PENDING, afterDirectMirror.syncStatus)

        vm.loadCash()
        advanceUntilIdle()
        val afterVmLoad = database.cashSessionDao().getByLocalId(mirroredLocalId)!!
        assertEquals("CLOSED", afterVmLoad.status)
        assertEquals(SyncStatus.PENDING, afterVmLoad.syncStatus)
        assertFalse(vm.uiState.value.hasActiveSession)
    }

    @Test
    fun closeSessionOnline_marksMirroredLocalSessionClosedAndSynced_soOfflineDoesNotRestoreOpen() = runTest(dispatcher) {
        val openRemote = CashSession(
            id = "srv-close-online",
            userId = "kasir-1",
            openedAt = "2026-04-08T01:00:00Z",
            closedAt = null,
            openingCash = BigDecimal("100000"),
            closingCash = null,
            systemCash = null,
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN"
        )
        val closedRemote = openRemote.copy(
            closedAt = "2026-04-08T09:00:00Z",
            closingCash = BigDecimal("125000"),
            systemCash = BigDecimal("125000"),
            difference = BigDecimal.ZERO,
            notes = "selesai",
            status = "CLOSED"
        )
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(openRemote)
            closeSessionResult = RepositoryResult.Success(closedRemote)
        }
        val vm = buildVm(repo)
        advanceUntilIdle()
        val mirroredLocalId = vm.uiState.value.localCashSessionId!!

        repo.activeSessionResult = RepositoryResult.Success(null)
        vm.onClosingCashChanged("125000")
        vm.onClosingNotesChanged("selesai")
        vm.closeSession()
        advanceUntilIdle()

        val localAfterOnlineClose = database.cashSessionDao().getByLocalId(mirroredLocalId)!!
        assertEquals("CLOSED", localAfterOnlineClose.status)
        assertEquals(SyncStatus.SYNCED, localAfterOnlineClose.syncStatus)

        repo.activeSessionResult = RepositoryResult.Error("CONNECTION_FAILED", "offline")
        vm.loadCash()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.hasActiveSession)
        assertFalse(vm.uiState.value.isUsingLocalActiveSession)
    }

    @Test
    fun reconcileNoActiveRemoteSession_closesSyncedMirrorButPreservesUnsyncedOfflineOpenSession() = runTest(dispatcher) {
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(
                CashSession(
                    id = "srv-stale-mirror",
                    userId = "kasir-1",
                    openedAt = "2026-04-08T01:00:00Z",
                    closedAt = null,
                    openingCash = BigDecimal("50000"),
                    closingCash = null,
                    systemCash = null,
                    difference = null,
                    totalExpenses = BigDecimal.ZERO,
                    notes = null,
                    status = "OPEN"
                )
            )
        }
        val vm = buildVm(repo)
        advanceUntilIdle()
        val syncedMirrorId = vm.uiState.value.localCashSessionId!!

        val offlineOpenId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "offline-unsynced-open",
                cashierUserId = "kasir-1",
                status = "OPEN",
                openedAt = nowMillis + 2_000L,
                startingCash = ScaledDecimal2.ofExact(BigDecimal("75000")),
                syncStatus = SyncStatus.PENDING,
                createdAt = nowMillis + 2_000L,
                updatedAt = nowMillis + 2_000L,
            )
        )

        repo.activeSessionResult = RepositoryResult.Success(null)
        vm.loadCash()
        advanceUntilIdle()

        val mirrorAfter = database.cashSessionDao().getByLocalId(syncedMirrorId)!!
        val offlineAfter = database.cashSessionDao().getByLocalId(offlineOpenId)!!
        assertEquals("CLOSED", mirrorAfter.status)
        assertEquals(SyncStatus.SYNCED, mirrorAfter.syncStatus)
        assertEquals("OPEN", offlineAfter.status)
        assertEquals(SyncStatus.PENDING, offlineAfter.syncStatus)
    }

    @Test
    fun sharedDevice_isolatesLocalOpenSessionAndAgeAlertByCashierUserId() = runTest(dispatcher) {
        val expiredOpenedAt = nowMillis - 73L * 60L * 60L * 1000L
        val sessionKasirA = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "sess-kasir-a-expired",
                deviceId = "android-dev-1",
                cashierUserId = "kasir-a",
                status = "OPEN",
                openedAt = expiredOpenedAt,
                startingCash = ScaledDecimal2.ofWhole(100_000L),
                syncStatus = SyncStatus.PENDING,
                createdAt = expiredOpenedAt,
                updatedAt = expiredOpenedAt,
            )
        )

        val offlineRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Error("CONNECTION_FAILED", "offline")
        }
        val vmKasirB = CashReconciliationViewModel(
            repository = offlineRepo,
            cashSessionLocalDataSource = cashSessionLocalDataSource,
            localCashSessionService = localCashSessionService,
            localCashExpenseService = localCashExpenseService,
            offlineStatusRepository = offlineStatusRepository,
            cashierUserId = "kasir-b",
            cashierNameFallback = "Kasir B",
            actorRole = "KASIR",
            clockMillis = { nowMillis },
        )
        advanceUntilIdle()

        // Kasir B tidak boleh melihat sesi kas lokal Kasir A ataupun peringatan umur sesi Kasir A
        assertFalse(vmKasirB.uiState.value.hasActiveSession)
        assertEquals(null, vmKasirB.uiState.value.offlineSessionAgeAlert)

        // Kasir B dapat membuka sesi kas lokalnya sendiri walaupun Kasir A masih punya sesi OPEN
        vmKasirB.onOpeningCashChanged("150000")
        vmKasirB.openSession()
        advanceUntilIdle()
        assertTrue(vmKasirB.uiState.value.hasActiveSession)
        assertTrue(vmKasirB.uiState.value.localCashSessionId != sessionKasirA)
        assertEquals("kasir-b", vmKasirB.uiState.value.activeSession?.userId)
    }

    @Test
    fun nonIoExceptions_neverMarkBackendUnreachableOrFallbackLocally() = runTest(dispatcher) {
        backendHealthMonitor.refresh(force = true)
        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)

        val openSession = CashSession(
            id = "srv-cash-local-ex",
            userId = "kasir-1",
            userName = "Kasir Satu",
            openedAt = "2026-11-27T08:00:00+07:00",
            closedAt = null,
            openingCash = BigDecimal("250000"),
            closingCash = null,
            systemCash = BigDecimal("250000"),
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
        )
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(openSession)
            addExpenseResult = RepositoryResult.Exception(IllegalStateException("Local state bug"))
            closeSessionResult = RepositoryResult.Exception(SecurityException("Permission error"))
        }
        val vm = buildVm(repo)
        advanceUntilIdle()
        val mirroredLocalId = vm.uiState.value.localCashSessionId!!

        vm.showPettyCashDialog(CashMovementType.CASH_OUT)
        vm.onPettyCashAmountChanged("10000")
        vm.onPettyCashDescriptionChanged("Tes")
        vm.addPettyCash()
        advanceUntilIdle()

        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)
        assertTrue(localCashExpenseService.getLocalExpenses(mirroredLocalId).isEmpty())

        vm.onClosingCashChanged("250000")
        vm.closeSession()
        advanceUntilIdle()

        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)
        assertEquals("OPEN", cashSessionLocalDataSource.getCachedCashSessionByServerId("srv-cash-local-ex")?.status)
    }

    @Test
    fun preflightReadiness_skipsMutationRequestWhenFreshUnreachableOrReadinessProbeFails() = runTest(dispatcher) {
        // 1. Fresh CONNECTED cache, then server dies behind adb reverse -> /api/readiness probe throws EOFException
        backendHealthMonitor.refresh(force = true)
        assertEquals(BackendStatus.CONNECTED, backendHealthMonitor.status.value)

        val openRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(null)
        }
        val openVm = buildVm(openRepo)
        advanceUntilIdle()

        readinessResponder = { throw EOFException("adb reverse closed") }
        val readinessBeforeOpen = readinessCalls
        openVm.onOpeningCashChanged("100000")
        openVm.openSession()
        advanceUntilIdle()

        assertEquals(readinessBeforeOpen + 1, readinessCalls)
        assertEquals(0, openRepo.openSessionCalls)
        assertTrue(openVm.uiState.value.hasActiveSession)
        assertNotNull(cashSessionLocalDataSource.getLatestOpenSession("kasir-1"))
        assertEquals(BackendStatus.UNREACHABLE, backendHealthMonitor.status.value)

        // 2. Fresh UNREACHABLE -> skips readiness probe AND skips addExpense mutation call
        val remoteOpenSession = CashSession(
            id = "srv-preflight-expense",
            userId = "kasir-1",
            userName = "Kasir Satu",
            openedAt = "2026-11-27T08:00:00+07:00",
            closedAt = null,
            openingCash = BigDecimal("250000"),
            closingCash = null,
            systemCash = BigDecimal("250000"),
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
        )
        readinessResponder = { Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))) }
        backendHealthMonitor.refresh(force = true)
        val expenseRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(remoteOpenSession)
        }
        val expenseVm = buildVm(expenseRepo)
        advanceUntilIdle()
        val mirroredLocalId = expenseVm.uiState.value.localCashSessionId!!

        backendHealthMonitor.markUnreachable()
        val readinessBeforeExpense = readinessCalls
        expenseVm.showPettyCashDialog(CashMovementType.CASH_OUT)
        expenseVm.onPettyCashAmountChanged("15000")
        expenseVm.onPettyCashDescriptionChanged("Parkir")
        expenseVm.addPettyCash()
        advanceUntilIdle()

        assertEquals(readinessBeforeExpense, readinessCalls)
        assertEquals(0, expenseRepo.addExpenseCalls)
        assertEquals(1, localCashExpenseService.getLocalExpenses(mirroredLocalId).size)
    }

    @Test
    fun preDispatchConnectTimeoutAndPreDispatchEof_fallbackLocallyOnOpenSessionAndExpense() = runTest(dispatcher) {
        backendHealthMonitor.refresh(force = true)
        val openRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(null)
            openSessionResult = RepositoryResult.Error("CONNECT_TIMEOUT", "Koneksi bermasalah")
        }
        val openVm = buildVm(openRepo)
        advanceUntilIdle()

        openVm.onOpeningCashChanged("100000")
        openVm.openSession()
        advanceUntilIdle()

        assertEquals(1, openRepo.openSessionCalls)
        assertTrue(openVm.uiState.value.hasActiveSession)
        assertNotNull(cashSessionLocalDataSource.getLatestOpenSession("kasir-1"))

        val expenseRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(
                CashSession(
                    id = "srv-predispatch-exp",
                    userId = "kasir-1",
                    userName = "Kasir Satu",
                    openedAt = "2026-11-27T08:00:00+07:00",
                    closedAt = null,
                    openingCash = BigDecimal("250000"),
                    closingCash = null,
                    systemCash = BigDecimal("250000"),
                    difference = null,
                    totalExpenses = BigDecimal.ZERO,
                    notes = null,
                    status = "OPEN",
                )
            )
            addExpenseResult = RepositoryResult.Exception(PreDispatchIOException(EOFException("dropped before headers")))
        }
        backendHealthMonitor.markConnected()
        val expenseVm = buildVm(expenseRepo)
        advanceUntilIdle()
        val mirroredLocalId = expenseVm.uiState.value.localCashSessionId!!

        expenseVm.showPettyCashDialog(CashMovementType.CASH_OUT)
        expenseVm.onPettyCashAmountChanged("20000")
        expenseVm.onPettyCashDescriptionChanged("Bensin")
        expenseVm.addPettyCash()
        advanceUntilIdle()

        assertEquals(1, expenseRepo.addExpenseCalls)
        assertEquals(1, localCashExpenseService.getLocalExpenses(mirroredLocalId).size)
    }

    @Test
    fun offlineLoadWithoutActiveSession_neverEmitsCloseSuccessEvent_onlyCloseSessionDoes() = runTest(dispatcher) {
        backendHealthMonitor.markUnreachable()
        val repo = FakeCashReconciliationOfflineRepo()
        val vm = buildVm(repo)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.hasActiveSession)
        assertNotNull(vm.uiState.value.message)
        assertEquals(0L, vm.uiState.value.closeSessionSuccessEventId)

        vm.onOpeningCashChanged("100000")
        vm.openSession()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasActiveSession)
        assertEquals(0L, vm.uiState.value.closeSessionSuccessEventId)

        vm.onClosingCashChanged("100000")
        vm.closeSession()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasActiveSession)
        assertEquals(1L, vm.uiState.value.closeSessionSuccessEventId)
    }

    @Test
    fun openSessionOffline_phoneStepsWithDeadServerOverUsbOrWifi_succeedsEvenWithStaleMirrorOrOtherCashierOpen() = runTest(dispatcher) {
        // Simulasi HP nyata:
        // 1) Stale mirror OPEN/SYNCED sesi lama di DB lokal + sesi kasir lain OPEN di DB lokal
        database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "srv-stale-old",
                clientGeneratedId = "srv-stale-old",
                cashierUserId = "kasir-1",
                status = "OPEN",
                startingCash = ScaledDecimal2.ofWhole(50_000L),
                expectedCash = ScaledDecimal2.ofWhole(50_000L),
                openedAt = nowMillis - 86_400_000L,
                syncStatus = SyncStatus.SYNCED,
                createdAt = nowMillis - 86_400_000L,
                updatedAt = nowMillis - 86_400_000L,
            )
        )
        database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = null,
                clientGeneratedId = "sess-other-kasir",
                cashierUserId = "kasir-2",
                status = "OPEN",
                startingCash = ScaledDecimal2.ofWhole(75_000L),
                expectedCash = ScaledDecimal2.ofWhole(75_000L),
                openedAt = nowMillis - 60_000L,
                syncStatus = SyncStatus.PENDING,
                createdAt = nowMillis - 60_000L,
                updatedAt = nowMillis - 60_000L,
            )
        )

        // Scenario A: Online load sees Success(null) (reconciling stale mirror), then USB adb reverse mati -> openSession lokal berhasil
        backendHealthMonitor.markConnected()
        val usbRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(null)
        }
        val usbVm = buildVm(usbRepo)
        advanceUntilIdle()

        assertFalse(usbVm.uiState.value.hasActiveSession)
        assertEquals("CLOSED", database.cashSessionDao().getByServerId("srv-stale-old")?.status)

        readinessResponder = { throw EOFException("adb reverse tunnel closed") }
        usbVm.onOpeningCashChanged("200000")
        usbVm.openSession()
        advanceUntilIdle()

        assertTrue(usbVm.uiState.value.hasActiveSession)
        assertEquals(0, usbRepo.openSessionCalls)
        assertNotNull(cashSessionLocalDataSource.getLatestOpenSession("kasir-1"))
        assertNotNull(cashSessionLocalDataSource.getLatestOpenSession("kasir-2"))

        // Scenario B: WiFi server mati (ConnectException pada readiness / openSession) -> tetap bisa buka lokal
        database.openHelper.writableDatabase.execSQL("DELETE FROM sync_queue")
        database.openHelper.writableDatabase.execSQL("DELETE FROM local_cash_sessions WHERE cashierUserId = 'kasir-1'")
        backendHealthMonitor.markConnected()
        readinessResponder = { throw ConnectException("Failed to connect to /192.168.1.10:3000") }
        val wifiRepo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Exception(ConnectException("Failed to connect"))
        }
        val wifiVm = buildVm(wifiRepo)
        advanceUntilIdle()

        wifiVm.onOpeningCashChanged("175000")
        wifiVm.openSession()
        advanceUntilIdle()

        assertTrue(wifiVm.uiState.value.hasActiveSession)
        assertEquals(0, wifiRepo.openSessionCalls)
        assertEquals(BigDecimal("175000.00"), cashSessionLocalDataSource.getLatestOpenSession("kasir-1")?.startingCash?.toBigDecimal())
    }

    @Test
    fun offlineOpenSession_summaryIncludesLocalSales_cashOnlyInDrawerEstimate() = runTest(dispatcher) {
        backendHealthMonitor.markUnreachable()
        val sessionId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "sess-offline-sales",
                deviceId = "device-test",
                cashierUserId = "kasir-1",
                status = "OPEN",
                openedAt = nowMillis,
                startingCash = ScaledDecimal2.ofWhole(200_000L),
                expectedCash = ScaledDecimal2.ofWhole(200_000L),
                syncStatus = SyncStatus.PENDING,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            )
        )
        val cashTx = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "tx-cash", transactionCode = "TRX-10122026-01-003",
                cashSessionLocalId = sessionId, cashierUserId = "kasir-1", status = "PAID",
                total = ScaledDecimal2.ofWhole(183_000L), paidAmount = ScaledDecimal2.ofWhole(183_000L),
                occurredAt = nowMillis + 1_000L,
            )
        )
        database.paymentDao().upsert(
            LocalPaymentEntity(clientGeneratedId = "pay-cash", transactionLocalId = cashTx, method = "tunai", amount = ScaledDecimal2.ofWhole(183_000L))
        )
        database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "tx-credit", transactionCode = "TRX-10122026-01-004",
                cashSessionLocalId = sessionId, cashierUserId = "kasir-1", status = "UNPAID",
                total = ScaledDecimal2.ofWhole(219_780L), remainingAmount = ScaledDecimal2.ofWhole(219_780L),
                occurredAt = nowMillis + 2_000L,
            )
        )

        val vm = buildVm(FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Error("CONNECTION_FAILED", "offline")
        })
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isUsingLocalActiveSession)
        assertEquals(listOf("TRX-10122026-01-004", "TRX-10122026-01-003"), state.transactions.map { it.receiptId })
        assertEquals(2L, state.total)
        // Laci = modal + penjualan tunai saja; piutang tidak masuk laci.
        assertEquals(0, BigDecimal("383000").compareTo(state.systemCash))
        val summary = state.shiftSummary()!!
        assertEquals(0, BigDecimal("402780").compareTo(summary.omzet))
        assertEquals(0, BigDecimal("183000").compareTo(summary.cash))
        assertEquals(0, BigDecimal("219780").compareTo(summary.unpaid))
        assertEquals("Hanya data di HP ini, belum masuk server.", state.shiftDataNote())

        // Slip shift yang ditutup offline memakai penjualan tunai yang sama, bukan Rp 0.
        nowMillis += 60_000L
        vm.onClosingCashChanged("383000")
        vm.closeSession()
        advanceUntilIdle()
        val closed = vm.uiState.value.lastClosedSession!!
        assertTrue(closed.hasCashBreakdown)
        assertEquals(0, BigDecimal("183000").compareTo(closed.totalCashSales))
        assertEquals(0, BigDecimal("383000").compareTo(closed.systemCash))
    }

    @Test
    fun onlineShift_mentionsUnsentLocalData_andOfflineDrawerDoesNotCountSyncedSalesTwice() = runTest(dispatcher) {
        backendHealthMonitor.refresh(force = true)
        val repo = FakeCashReconciliationOfflineRepo().apply {
            activeSessionResult = RepositoryResult.Success(
                CashSession(
                    id = "srv-1", userId = "kasir-1", userName = "Kasir Satu", openedAt = "2026-11-27T08:00:00+07:00", closedAt = null,
                    openingCash = BigDecimal("200000"), closingCash = null, systemCash = BigDecimal("300000"), difference = null,
                    totalExpenses = BigDecimal.ZERO, notes = null, status = "OPEN", totalCashSales = BigDecimal("100000"),
                    transactionCount = 1, totalSales = BigDecimal("100000"), netCashSales = BigDecimal("100000"), totalNonCashSales = BigDecimal.ZERO,
                )
            )
        }
        val vm = buildVm(repo)
        advanceUntilIdle()
        val localId = vm.uiState.value.localCashSessionId!!
        suspend fun sale(code: String, amount: Long, synced: Boolean) {
            val tx = database.transactionDao().upsert(
                LocalTransactionEntity(
                    clientGeneratedId = code, transactionCode = code, cashSessionLocalId = localId, cashierUserId = "kasir-1", status = "PAID",
                    total = ScaledDecimal2.ofWhole(amount), paidAmount = ScaledDecimal2.ofWhole(amount), occurredAt = nowMillis,
                    syncStatus = if (synced) SyncStatus.SYNCED else SyncStatus.PENDING, syncedAt = if (synced) 1L else null,
                )
            )
            database.paymentDao().upsert(LocalPaymentEntity(clientGeneratedId = "pay-$code", transactionLocalId = tx, method = "tunai", amount = ScaledDecimal2.ofWhole(amount)))
        }
        sale("SYNCED", 100_000L, synced = true)
        sale("UNSENT", 40_000L, synced = false)

        vm.loadCash()
        advanceUntilIdle()
        assertEquals("1 penjualan (Rp 40.000) belum masuk server, jadi belum termasuk angka ini.", vm.uiState.value.shiftDataNote())
        assertEquals(0, BigDecimal("100000").compareTo(vm.uiState.value.shiftSummary()!!.omzet))

        backendHealthMonitor.markUnreachable()
        repo.activeSessionResult = RepositoryResult.Error("CONNECTION_FAILED", "offline")
        vm.loadCash()
        advanceUntilIdle()
        val offline = vm.uiState.value
        assertTrue(offline.isUsingLocalActiveSession)
        // Kas server terakhir 300.000 sudah memuat penjualan yang tersinkron; tinggal ditambah 40.000.
        assertEquals(0, BigDecimal("340000").compareTo(offline.systemCash))
        assertEquals("Hanya data di HP ini. Penjualan online pada shift ini belum termasuk.", offline.shiftDataNote())
        assertTrue(offline.activeSession!!.hasCashBreakdown)

        // Kas server memuat 25.000 dari HP lain: rincian HP ini tidak lengkap, jadi tidak boleh ditulis sebagai angka shift.
        val mirror = database.cashSessionDao().getByLocalId(localId)!!
        database.cashSessionDao().upsert(mirror.copy(expectedCash = ScaledDecimal2.ofWhole(325_000L)))
        vm.loadCash()
        advanceUntilIdle()
        val partial = vm.uiState.value.activeSession!!
        assertFalse(partial.hasCashBreakdown)
        assertTrue(CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(partial).contains("Penjualan Tunai   : Belum termuat"))
    }

    private fun buildVm(repository: CashReconciliationRepository): CashReconciliationViewModel {
        return CashReconciliationViewModel(
            repository = repository,
            cashSessionLocalDataSource = cashSessionLocalDataSource,
            localCashSessionService = localCashSessionService,
            localCashExpenseService = localCashExpenseService,
            offlineStatusRepository = offlineStatusRepository,
            cashierUserId = "kasir-1",
            cashierNameFallback = "Kasir Satu",
            actorRole = "KASIR",
            clockMillis = { nowMillis },
            onCashMoved = { cashMoves++ },
        )
    }
}

private class FakeCashReconciliationOfflineRepo : CashReconciliationRepository {
    var openSessionCalls = 0
    var addExpenseCalls = 0
    var activeSessionResult: RepositoryResult<CashSession?> = RepositoryResult.Success(null)
    var openSessionResult: RepositoryResult<CashSession> = RepositoryResult.Error("CONNECTION_FAILED", "offline")
    var closeSessionResult: RepositoryResult<CashSession> = RepositoryResult.Error("CONNECTION_FAILED", "offline")
    var addExpenseResult: RepositoryResult<CashExpense> = RepositoryResult.Error("CONNECTION_FAILED", "offline")

    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = activeSessionResult
    override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> {
        openSessionCalls++
        return openSessionResult
    }
    override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = closeSessionResult
    override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> {
        addExpenseCalls++
        return addExpenseResult
    }
    override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> =
        RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, page, limit, 1))
    override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> =
        RepositoryResult.Success(emptyList())
    override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
    override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("unused")
    override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
    override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
    override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
    override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
}
