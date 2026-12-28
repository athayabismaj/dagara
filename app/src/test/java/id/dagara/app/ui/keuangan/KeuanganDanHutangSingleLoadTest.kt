package id.dagara.app.ui.keuangan

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.model.SupplierPaymentPage
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.DashboardDebtSummary
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.hutang.HutangCapabilities
import id.dagara.app.ui.hutang.HutangRoute
import id.dagara.app.ui.hutang.HutangTab
import id.dagara.app.ui.hutang.HutangTabMemory
import id.dagara.app.ui.hutang.HutangViewModel
import id.dagara.app.ui.hutang.sampleHutangPayments
import id.dagara.app.ui.kasharian.KasHarianRoute
import id.dagara.app.ui.kasharian.KasHarianTab
import id.dagara.app.ui.kasharian.KasHarianTabMemory
import id.dagara.app.ui.kasharian.KasHarianViewModel
import id.dagara.app.ui.theme.DagaraTheme
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KeuanganDanHutangSingleLoadTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 28)

    private val ownerUser = SessionUser(
        userId = "owner-1",
        tenantId = "tenant-1",
        name = "Pemilik",
        role = "OWNER",
        isActive = true,
        capabilities = ServerCapability.OWNER_DEFAULT_SET,
    )

    @Before
    fun setUp() {
        HutangTabMemory.lastTab = HutangTab.TAGIHAN
        KasHarianTabMemory.lastTab = KasHarianTab.SHIFT
    }

    @Test
    fun hutangMembukaSatuKali_tundaPembayaran_segarSaatKembali_periksaBelumPasti_gagalDanPindahUsaha() {
        val counters = HutangCounters()
        val store = CountingPendingStore().apply {
            records["supplier-pay:supplier:sup-1:batch"] = PendingSubmissionRecord(
                scope = "supplier-pay:supplier:sup-1:batch",
                idempotencyKey = "k-1",
                intentJson = """{"supplierId":"sup-1","amount":100000,"method":"transfer","reference":"","notes":"","payableIds":["p1"]}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            )
        }
        var suppliers = listOf(supplier("sup-1", "PT Awal", 500_000L))
        var payments = listOf(sampleHutangPayments().first().copy(id = "sp-1", supplierName = "PT Awal"))
        var failPayments = false
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    HutangRoute(
                        sessionUser = ownerUser,
                        purchasingRepository = fakePurchasingRepo(
                            counters = counters,
                            suppliersProvider = { suppliers },
                            paymentsProvider = { payments },
                            failPayments = { failPayments },
                        ),
                        reportsRepository = fakePayablesAgingRepo(counters),
                        userRepository = fakeUserRepo(counters),
                        initialTab = HutangTab.TAGIHAN,
                        pendingSubmissionStore = store,
                        onBack = {},
                        onSupplierDetailClick = {},
                        onRecordBillClick = {},
                        onAdjustmentClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println(
            "KeuanganDanHutangSingleLoadTest (Hutang open): " +
                "suppliers=${counters.suppliersCalls}, aging=${counters.agingCalls}, " +
                "payments=${counters.paymentsCalls}, users=${counters.usersCalls}"
        )

        assertEquals(1, counters.suppliersCalls)
        assertEquals(1, counters.agingCalls)
        assertEquals(0, counters.paymentsCalls)
        assertEquals(0, counters.usersCalls)
        assertEquals(1, store.prefixQueriesFor(PendingSubmissionScopes.SUPPLIER_BATCH_PAYMENT_PREFIX))

        // Gagal di tab Pembayaran -> tampil "Coba lagi", buka lagi -> memuat ulang.
        failPayments = true
        composeRule.onNodeWithTag("hutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(1, counters.paymentsCalls)
        assertEquals(1, counters.usersCalls)
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()

        failPayments = false
        composeRule.onNodeWithTag("hutang-tab-tagihan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(2, counters.paymentsCalls)
        composeRule.onAllNodesWithText("PT Awal", substring = true).assertCountEquals(2)

        // Kembali ke tab Tagihan, simulasi bayar di halaman lain, lalu kembali.
        composeRule.onNodeWithTag("hutang-tab-tagihan").performClick()
        composeRule.waitForIdle()
        suppliers = listOf(supplier("sup-1", "PT Awal", 200_000L))
        payments = payments + sampleHutangPayments().last().copy(id = "sp-2", supplierName = "PT Baru Bayar")
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        assertEquals(2, counters.suppliersCalls)
        assertEquals(2, counters.agingCalls)
        assertEquals(2, store.prefixQueriesFor(PendingSubmissionScopes.SUPPLIER_BATCH_PAYMENT_PREFIX))

        // Buka tab Pembayaran: harus memuat ulang karena ditandai basi dan menampilkan pembayaran baru.
        composeRule.onNodeWithTag("hutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(3, counters.paymentsCalls)
        composeRule.onNodeWithText("PT Baru Bayar", substring = true).assertIsDisplayed()
    }

    @Test
    fun hutangPindahUsahaTidakMenampilkanDataUsahaLama() {
        val countersA = HutangCounters()
        val countersB = HutangCounters()
        val storeOwner = TestStoreOwner()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.RESUMED)
        var currentUser by mutableStateOf(ownerUser)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides lifecycleOwner,
                    LocalViewModelStoreOwner provides storeOwner,
                ) {
                    val activeCounters = if (currentUser.tenantId == "tenant-1") countersA else countersB
                    val activeSuppliers = if (currentUser.tenantId == "tenant-1") {
                        listOf(supplier("sup-a", "Supplier Usaha A", 100_000L))
                    } else {
                        listOf(supplier("sup-b", "Supplier Usaha B", 300_000L))
                    }
                    HutangRoute(
                        sessionUser = currentUser,
                        purchasingRepository = fakePurchasingRepo(activeCounters, suppliersProvider = { activeSuppliers }),
                        reportsRepository = fakePayablesAgingRepo(activeCounters),
                        userRepository = fakeUserRepo(activeCounters),
                        initialTab = HutangTab.TAGIHAN,
                        onBack = {},
                        onSupplierDetailClick = {},
                        onRecordBillClick = {},
                        onAdjustmentClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Supplier Usaha A", substring = true).assertIsDisplayed()
        assertEquals(1, countersA.suppliersCalls)

        composeRule.runOnIdle { currentUser = ownerUser.copy(tenantId = "tenant-2", userId = "owner-2") }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Supplier Usaha B", substring = true).assertIsDisplayed()
        assertEquals(1, countersB.suppliersCalls)
        assertEquals(1, countersB.agingCalls)
        assertEquals(0, countersB.paymentsCalls)
    }

    @Test
    fun keuanganMembukaSatuKaliDanSegarSaatKembali() {
        var dashboardCalls = 0
        var openSessionCalls = 0
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val reportsRepo = fakeDashboardRepo { dashboardCalls++ }
        val cashRepo = fakeCashRepo(
            onSessions = { status ->
                if (status == "OPEN") openSessionCalls++
                RepositoryResult.Success(CashSessionPage(listOf(sampleSession("s1")), 1L, 1, 100, 1))
            },
        )

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    KeuanganRoute(
                        reportsRepository = reportsRepo,
                        cashReconciliationRepository = cashRepo,
                        sessionUser = ownerUser,
                        name = ownerUser.name,
                        role = ownerUser.role,
                        onDailyCashClick = {},
                        onReportsClick = {},
                        onReceivablesClick = {},
                        onSupplierDebtsClick = {},
                        onDashboardClick = {},
                        onTransactionsClick = {},
                        onStockClick = {},
                        onSettingsClick = {},
                        onProfileClick = {},
                        onLogout = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()
        println("KeuanganDanHutangSingleLoadTest (Keuangan open): dashboard=$dashboardCalls, openSessions=$openSessionCalls")
        assertEquals(1, dashboardCalls)
        assertEquals(1, openSessionCalls)

        // Kembali dari sub-layar (Piutang/Hutang/Kas harian) menyegarkan Keuangan.
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        assertEquals(2, dashboardCalls)
        assertEquals(2, openSessionCalls)
    }

    @Test
    fun kasHarianMembukaHanyaTabAktifDanSegarSaatKembali() {
        var sessionCalls = 0
        var expenseCalls = 0
        var usersCalls = 0
        val counters = HutangCounters()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val cashRepo = fakeCashRepo(
            onSessions = {
                sessionCalls++
                RepositoryResult.Success(CashSessionPage(listOf(sampleSession("s1")), 1L, 1, 100, 1))
            },
            onExpenses = {
                expenseCalls++
                RepositoryResult.Success(CashExpensePage(emptyList(), 0L, 1, 100, 1))
            },
        )
        val userRepo = fakeUserRepo(counters) { usersCalls++ }

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    KasHarianRoute(
                        cashReconciliationRepository = cashRepo,
                        userRepository = userRepo,
                        initialTab = KasHarianTab.SHIFT,
                        sessionKey = "tenant-1-owner-1",
                        onBack = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()
        println("KeuanganDanHutangSingleLoadTest (KasHarian open): sessions=$sessionCalls, expenses=$expenseCalls, users=$usersCalls")
        assertEquals(1, sessionCalls)
        assertEquals(0, expenseCalls)
        assertEquals(1, usersCalls)

        composeRule.onNodeWithTag("kas-harian-tab-pengeluaran").performClick()
        composeRule.waitForIdle()
        assertEquals(1, expenseCalls)

        // Kembali dari background: segarkan tab aktif (Pengeluaran) dan tandai Shift basi.
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        assertEquals(2, expenseCalls)
        assertEquals(1, sessionCalls)

        composeRule.onNodeWithTag("kas-harian-tab-shift").performClick()
        composeRule.waitForIdle()
        assertEquals(2, sessionCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun hutangKeuanganKasHarian_refreshSaatInFlightTidakTertimpaHasilLama() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            // 1. HutangViewModel
            val h1 = CompletableDeferred<List<SupplierPayableSummary>>()
            val h2 = CompletableDeferred<List<SupplierPayableSummary>>()
            var hIdx = 0
            val hCounters = HutangCounters()
            val hVm = HutangViewModel(
                purchasingRepository = fakePurchasingRepo(
                    hCounters,
                    suppliersDeferred = { if (++hIdx == 1) h1.await() else h2.await() },
                ),
                reportsRepository = null,
                capabilities = HutangCapabilities(canManagePayables = true),
                todayProvider = { today },
            )
            advanceUntilIdle()
            hVm.refresh()
            advanceUntilIdle()
            h2.complete(listOf(supplier("sup-new", "Supplier Baru", 900_000L)))
            advanceUntilIdle()
            h1.complete(listOf(supplier("sup-old", "Supplier Lama", 100_000L)))
            advanceUntilIdle()
            assertEquals("sup-new", hVm.uiState.value.suppliers.single().supplierId)

            // 2. KeuanganViewModel
            val k1 = CompletableDeferred<DashboardReport>()
            val k2 = CompletableDeferred<DashboardReport>()
            var kIdx = 0
            val kVm = KeuanganViewModel(
                reportsRepository = fakeDashboardRepoDeferred { if (++kIdx == 1) k1.await() else k2.await() },
                cashReconciliationRepository = fakeCashRepo(
                    onSessions = { RepositoryResult.Success(CashSessionPage(listOf(sampleSession("s1")), 1L, 1, 100, 1)) },
                ),
            )
            advanceUntilIdle()
            kVm.refresh()
            advanceUntilIdle()
            k2.complete(dashboardReport(receivables = 999_000L))
            advanceUntilIdle()
            k1.complete(dashboardReport(receivables = 111_000L))
            advanceUntilIdle()
            assertEquals(999_000L, kVm.uiState.value.receivablesOutstanding)

            // 3. KasHarianViewModel (gagal + Coba lagi lewat resetShiftFilter + refresh in-flight)
            var failShift = true
            val s1 = CompletableDeferred<CashSessionPage>()
            val s2 = CompletableDeferred<CashSessionPage>()
            var sIdx = 0
            val khVm = KasHarianViewModel(
                cashReconciliationRepository = fakeCashRepo(
                    onSessions = {
                        if (failShift) {
                            RepositoryResult.Error("ERR", "Gagal shift")
                        } else {
                            RepositoryResult.Success(if (++sIdx == 1) s1.await() else s2.await())
                        }
                    },
                ),
                initialTab = KasHarianTab.SHIFT,
                todayProvider = { today },
            )
            advanceUntilIdle()
            assertNotNull(khVm.uiState.value.shiftError)

            failShift = false
            khVm.resetShiftFilter()
            advanceUntilIdle()
            khVm.refresh()
            advanceUntilIdle()
            s2.complete(CashSessionPage(listOf(sampleSession("s-new")), 1L, 1, 100, 1))
            advanceUntilIdle()
            s1.complete(CashSessionPage(listOf(sampleSession("s-old")), 1L, 1, 100, 1))
            advanceUntilIdle()
            assertNull(khVm.uiState.value.shiftError)
            assertEquals("s-new", khVm.uiState.value.allPeriodShifts.single().id)
            assertFalse(khVm.uiState.value.shiftLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun supplier(id: String, name: String, remaining: Long) = SupplierPayableSummary(
        supplierId = id,
        supplierName = name,
        supplierPhone = null,
        totalAmount = BigDecimal(remaining),
        totalPaid = BigDecimal.ZERO,
        outstandingAmount = BigDecimal(remaining),
        overdueAmount = BigDecimal.ZERO,
        unpaidCount = 1,
        overdueCount = 0,
        earliestDueDate = "2027-01-10",
    )

    private fun sampleSession(id: String) = CashSession(
        id = id,
        userId = "u1",
        userName = "Rina",
        openedAt = "2026-12-28T07:00:00+07:00",
        closedAt = null,
        openingCash = BigDecimal(200_000),
        closingCash = null,
        systemCash = BigDecimal(350_000),
        difference = null,
        totalExpenses = BigDecimal.ZERO,
        notes = null,
        status = "OPEN",
    )

    private fun dashboardReport(receivables: Long = 500_000L) = DashboardReport(
        businessDate = today.toString(),
        timezone = "Asia/Jakarta",
        today = SalesPeriodMetrics(),
        thisMonth = SalesPeriodMetrics(),
        receivables = DashboardDebtSummary(outstandingAmount = receivables, outstandingCount = 1),
        payables = DashboardDebtSummary(outstandingAmount = 200_000L, outstandingCount = 1),
    )

    private class HutangCounters {
        var suppliersCalls = 0
        var agingCalls = 0
        var paymentsCalls = 0
        var usersCalls = 0
    }

    private class ControlledLifecycleOwner(initial: Lifecycle.State) : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = initial }
        override val lifecycle: Lifecycle get() = registry
    }

    private class TestStoreOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private class CountingPendingStore : PendingSubmissionStore {
        val records = mutableMapOf<String, PendingSubmissionRecord>()
        val prefixQueries = mutableListOf<String>()

        fun prefixQueriesFor(prefix: String): Int = prefixQueries.count { it == prefix }

        override suspend fun load(scope: String) = records[scope]

        override suspend fun loadByScopePrefix(scopePrefix: String): List<PendingSubmissionRecord> {
            prefixQueries += scopePrefix
            return records.values.filter { it.scope.startsWith(scopePrefix) }
        }

        override suspend fun save(record: PendingSubmissionRecord): Boolean {
            records[record.scope] = record
            return true
        }

        override suspend fun clear(scope: String) {
            records.remove(scope)
        }

        override suspend fun purgeExpired() = Unit
    }

    private fun fakePurchasingRepo(
        counters: HutangCounters,
        suppliersProvider: () -> List<SupplierPayableSummary> = { emptyList() },
        paymentsProvider: () -> List<SupplierPaymentEntry> = { emptyList() },
        failPayments: () -> Boolean = { false },
        suppliersDeferred: (suspend () -> List<SupplierPayableSummary>)? = null,
    ): PurchasingRepository {
        val proxy = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakePurchasingRepository"
                else -> error("Unexpected PurchasingRepository.${method.name}")
            }
        } as PurchasingRepository
        return object : PurchasingRepository by proxy {
            override suspend fun getSupplierById(id: String, includeInactive: Boolean): RepositoryResult<Supplier> =
                RepositoryResult.Success(Supplier(id, "PT Awal", null, null, 30, true, "", ""))

            override suspend fun getPayableSupplierSummaries(): RepositoryResult<List<SupplierPayableSummary>> {
                counters.suppliersCalls++
                val rows = suppliersDeferred?.invoke() ?: suppliersProvider()
                return RepositoryResult.Success(rows)
            }

            override suspend fun getSupplierPaymentsFiltered(
                page: Int,
                limit: Int,
                supplierId: String?,
                payableId: String?,
                method: String?,
                createdByUserId: String?,
                entryType: String?,
                search: String?,
                startDate: String?,
                endDate: String?,
            ): RepositoryResult<SupplierPaymentPage> {
                if (page == 1) counters.paymentsCalls++
                if (failPayments()) return RepositoryResult.Error("SERVER_ERROR", "Gagal memuat pembayaran hutang")
                val rows = paymentsProvider()
                return RepositoryResult.Success(SupplierPaymentPage(rows, rows.size.toLong(), page, limit, 1))
            }
        }
    }

    private fun fakePayablesAgingRepo(counters: HutangCounters): ReportsRepository =
        Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakePayablesAgingRepo"
                "getPayablesAgingReport" -> {
                    counters.agingCalls++
                    RepositoryResult.Success(
                        AgingReport(
                            asOfDate = today.toString(),
                            timezone = "Asia/Jakarta",
                            totals = AgingBuckets(current = 500_000L, totalOutstanding = 500_000L, documentCount = 1L),
                            parties = emptyList(),
                        )
                    )
                }
                else -> error("Unexpected ReportsRepository.${method.name}")
            }
        } as ReportsRepository

    private fun fakeDashboardRepo(onCall: () -> Unit): ReportsRepository =
        Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeDashboardRepo"
                "getDashboardReport" -> {
                    onCall()
                    RepositoryResult.Success(dashboardReport())
                }
                else -> error("Unexpected ReportsRepository.${method.name}")
            }
        } as ReportsRepository

    private fun fakeDashboardRepoDeferred(provider: suspend () -> DashboardReport): ReportsRepository {
        val proxy = Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeDashboardRepoDeferred"
                else -> error("Unexpected ReportsRepository.${method.name}")
            }
        } as ReportsRepository
        return object : ReportsRepository by proxy {
            override suspend fun getDashboardReport(outletId: String?): RepositoryResult<DashboardReport> =
                RepositoryResult.Success(provider())
        }
    }

    private fun fakeCashRepo(
        onSessions: suspend (status: String?) -> RepositoryResult<CashSessionPage>,
        onExpenses: suspend () -> RepositoryResult<CashExpensePage> = {
            RepositoryResult.Success(CashExpensePage(emptyList(), 0L, 1, 100, 1))
        },
    ): CashReconciliationRepository {
        val proxy = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeCashRepo"
                else -> error("Unexpected CashReconciliationRepository.${method.name}")
            }
        } as CashReconciliationRepository
        return object : CashReconciliationRepository by proxy {
            override suspend fun getSessions(
                page: Int,
                limit: Int,
                status: String?,
                startDate: String?,
                endDate: String?,
            ): RepositoryResult<CashSessionPage> = onSessions(status)

            override suspend fun getExpenseHistory(
                page: Int,
                limit: Int,
                sessionId: String?,
                startDate: String?,
                endDate: String?,
            ): RepositoryResult<CashExpensePage> = onExpenses()

            override suspend fun getExpenseHistory(
                page: Int,
                limit: Int,
                sessionId: String?,
                startDate: String?,
                endDate: String?,
                cashierId: String?,
                category: String?,
                search: String?,
                includeVoided: Boolean,
            ): RepositoryResult<CashExpensePage> = onExpenses()
        }
    }

    private fun fakeUserRepo(counters: HutangCounters, onCall: () -> Unit = {}): UserRepository =
        Proxy.newProxyInstance(
            UserRepository::class.java.classLoader,
            arrayOf(UserRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeUserRepo"
                "getUsers" -> {
                    counters.usersCalls++
                    onCall()
                    RepositoryResult.Success(
                        UserPage(
                            data = listOf(
                                ManagedUser(
                                    id = "kasir-1",
                                    roleId = "r2",
                                    roleName = "KASIR",
                                    name = "Kasir",
                                    username = "kasir",
                                    email = null,
                                    isActive = true,
                                    lastLogin = null,
                                    createdAt = "2026-01-01T00:00:00Z",
                                    userId = "kasir-1",
                                )
                            ),
                            total = 1L,
                            page = 1,
                            limit = 100,
                            totalPages = 1,
                        )
                    )
                }
                else -> error("Unexpected UserRepository.${method.name}")
            }
        } as UserRepository
}
