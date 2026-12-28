package id.dagara.app.ui.piutang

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
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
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
import org.junit.Assert.assertTrue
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
class PiutangSingleLoadTest {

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

    private val cashierUser = SessionUser(
        userId = "kasir-1",
        tenantId = "tenant-1",
        name = "Kasir Andi",
        role = "KASIR",
        isActive = true,
        capabilities = ServerCapability.KASIR_DEFAULT_SET,
    )

    @Before
    fun setUp() {
        PiutangTabMemory.lastTab = PiutangTab.TAGIHAN
    }

    @Test
    fun membukaHalamanPiutangPemilikHanyaMengirimPermintaanSatuKali() {
        val counters = CallCounters()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = ownerUser,
                        receivableRepository = fakeReceivableRepo(counters),
                        reportsRepository = fakeReportsRepo(counters),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        // Simulasi respons jaringan selesai sebelum transisi NavHost berakhir (STARTED -> RESUMED).
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()

        println(
            "PiutangSingleLoadTest (owner open): " +
                "summary=${counters.summaryCalls}, " +
                "aging=${counters.agingCalls}, " +
                "payments=${counters.paymentsCalls}, " +
                "users=${counters.usersCalls}"
        )

        assertEquals("summary/customers harus 1x", 1, counters.summaryCalls)
        assertEquals("reports/receivables/aging harus 1x", 1, counters.agingCalls)
        assertEquals("receivable-payments belum boleh dimuat sebelum tab dibuka", 0, counters.paymentsCalls)
        assertEquals("users belum boleh dimuat sebelum tab Pembayaran dibuka", 0, counters.usersCalls)
    }

    @Test
    fun kasirHanyaMengirimRingkasanDanAgingSatuKali_danTabPembayaranDimuatSaatDibuka() {
        val counters = CallCounters()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = cashierUser,
                        receivableRepository = fakeReceivableRepo(counters),
                        reportsRepository = fakeReportsRepo(counters),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println(
            "PiutangSingleLoadTest (cashier open): " +
                "summary=${counters.summaryCalls}, " +
                "aging=${counters.agingCalls}, " +
                "payments=${counters.paymentsCalls}, " +
                "users=${counters.usersCalls}"
        )

        assertEquals(1, counters.summaryCalls)
        assertEquals(1, counters.agingCalls)
        assertEquals(0, counters.paymentsCalls)
        assertEquals(0, counters.usersCalls)

        // Buka tab Pembayaran yang hasilnya kosong: hanya 1x request, bolak-balik tidak memuat ulang.
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(1, counters.paymentsCalls)
        assertEquals(0, counters.usersCalls)

        composeRule.onNodeWithTag("piutang-tab-tagihan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals("Periode kosong yang sudah sukses tidak dimuat ulang saat pindah tab", 1, counters.paymentsCalls)
        assertEquals(1, counters.summaryCalls)
        assertEquals(1, counters.agingCalls)
    }

    @Test
    fun daftarLebihDari20Dan100PelangganTetapLengkapDanRingkasanAkurat() {
        val counters = CallCounters()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)
        val customers = (1..120).map { idx ->
            CustomerReceivableSummary(
                customerId = "cust-$idx",
                customerName = "Pelanggan %03d".format(idx),
                totalAmount = BigDecimal(10_000L * idx),
                totalPaid = BigDecimal.ZERO,
                totalRemaining = BigDecimal(10_000L * idx),
                unpaidCount = 1L,
                overdueCount = 0L,
                nearestDueDate = "2027-01-10",
            )
        }
        val totalOutstanding = customers.sumOf { it.totalRemaining.toLong() }

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = ownerUser,
                        receivableRepository = fakeReceivableRepo(counters, customers = customers),
                        reportsRepository = fakeReportsRepo(counters, totalOutstanding = totalOutstanding, docCount = 120L),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("120 nota · 120 pelanggan", substring = true).assertIsDisplayed()
        assertEquals(0, counters.paymentsCalls)
        assertEquals(1, counters.agingCalls)
    }

    @Test
    fun bayarLaluKembaliLaluBukaTabPembayaranMenampilkanPembayaranBaru_danCatatanBelumPastiSelaluDiperiksa() {
        val counters = CallCounters()
        val store = CountingPendingStore().apply {
            records["receivable-pay:cust-1:batch"] = PendingSubmissionRecord(
                scope = "receivable-pay:cust-1:batch",
                idempotencyKey = "k-1",
                intentJson = """{"customerId":"cust-1","amount":100000,"method":"tunai","reference":"","notes":"","receivableIds":["TRX-001"]}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            )
        }
        var customers = listOf(customer("cust-1", "CV Maju", 500_000L))
        var payments = listOf(samplePiutangPayments().first().copy(id = "pay-lama", customerName = "CV Maju"))
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = ownerUser,
                        receivableRepository = fakeReceivableRepo(
                            counters = counters,
                            customersProvider = { customers },
                            paymentsProvider = { payments },
                        ),
                        reportsRepository = fakeReportsRepo(
                            counters = counters,
                            totalOutstandingProvider = { customers.sumOf { it.totalRemaining.toLong() } },
                            docCountProvider = { customers.sumOf { it.unpaidCount } },
                        ),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        pendingSubmissionStore = store,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()
        assertEquals(1, store.prefixQueriesFor(PendingSubmissionScopes.RECEIVABLE_PAYMENT_PREFIX))

        // Buka tab Pembayaran: melihat pembayaran lama.
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(1, counters.paymentsCalls)
        assertEquals(1, counters.usersCalls)

        // Kembali ke tab Tagihan.
        composeRule.onNodeWithTag("piutang-tab-tagihan").performClick()
        composeRule.waitForIdle()
        assertEquals(1, counters.summaryCalls)

        // Simulasi pengguna pergi ke halaman Bayar piutang, menyimpan pembayaran baru, lalu kembali.
        customers = listOf(customer("cust-1", "CV Maju", 200_000L))
        payments = payments + samplePiutangPayments().last().copy(id = "pay-baru", customerName = "Toko Baru Lunas")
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

        // Tab aktif (Tagihan) langsung segar dan catatan belum pasti diperiksa lagi.
        assertEquals(2, counters.summaryCalls)
        assertEquals(2, counters.agingCalls)
        assertEquals(2, store.prefixQueriesFor(PendingSubmissionScopes.RECEIVABLE_PAYMENT_PREFIX))
        composeRule.onAllNodesWithText("Rp 200.000", substring = true).assertCountEquals(2)

        // Buka tab Pembayaran: harus memuat ulang karena ditandai basi dan menampilkan pembayaran baru.
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(2, counters.paymentsCalls)
        composeRule.onNodeWithText("Toko Baru Lunas", substring = true).assertIsDisplayed()

        // Kembali dari layar lain saat di tab Pembayaran juga memeriksa catatan belum pasti.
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
        assertEquals(3, counters.paymentsCalls)
        assertEquals(3, store.prefixQueriesFor(PendingSubmissionScopes.RECEIVABLE_PAYMENT_PREFIX))
    }

    @Test
    fun tabPembayaranGagalLaluDibukaLagiMemuatUlangDanMenampilkanError() {
        val counters = CallCounters()
        var failPayments = true
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.RESUMED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = ownerUser,
                        receivableRepository = fakeReceivableRepo(
                            counters = counters,
                            failPayments = { failPayments },
                            paymentsProvider = { listOf(samplePiutangPayments().first().copy(customerName = "Pembayaran Pulih")) },
                        ),
                        reportsRepository = fakeReportsRepo(counters),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(1, counters.paymentsCalls)
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()

        // Pindah ke tab lain lalu kembali: karena gagal, tab Pembayaran memuat ulang.
        failPayments = false
        composeRule.onNodeWithTag("piutang-tab-tagihan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("piutang-tab-pembayaran").performClick()
        composeRule.waitForIdle()
        assertEquals(2, counters.paymentsCalls)
        composeRule.onNodeWithText("Pembayaran Pulih", substring = true).assertIsDisplayed()
    }

    @Test
    fun pindahUsahaTidakMenampilkanDataUsahaLamaDanHanyaMemuatSekali() {
        val countersA = CallCounters()
        val countersB = CallCounters()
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
                    val activeCustomers = if (currentUser.tenantId == "tenant-1") {
                        listOf(customer("cust-a", "Pelanggan Usaha A", 100_000L))
                    } else {
                        listOf(customer("cust-b", "Pelanggan Usaha B", 250_000L))
                    }
                    PiutangRoute(
                        sessionUser = currentUser,
                        receivableRepository = fakeReceivableRepo(activeCounters, customers = activeCustomers),
                        reportsRepository = fakeReportsRepo(
                            activeCounters,
                            totalOutstanding = activeCustomers.sumOf { it.totalRemaining.toLong() },
                        ),
                        userRepository = fakeUserRepo(activeCounters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pelanggan Usaha A", substring = true).assertIsDisplayed()
        assertEquals(1, countersA.summaryCalls)

        composeRule.runOnIdle {
            currentUser = ownerUser.copy(tenantId = "tenant-2", userId = "owner-2")
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pelanggan Usaha B", substring = true).assertIsDisplayed()
        assertEquals(1, countersB.summaryCalls)
        assertEquals(1, countersB.agingCalls)
        assertEquals(0, countersB.paymentsCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun refreshSaatPemuatanBerjalan_hasilLamaTidakMenimpaHasilBaru() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstSummary = CompletableDeferred<CustomerReceivableSummaryPage>()
            val secondSummary = CompletableDeferred<CustomerReceivableSummaryPage>()
            var summaryIndex = 0
            val proxy = Proxy.newProxyInstance(
                ReceivableRepository::class.java.classLoader,
                arrayOf(ReceivableRepository::class.java),
            ) { _, method, _ -> error("Unexpected ReceivableRepository.${method.name}") } as ReceivableRepository
            val repo = object : ReceivableRepository by proxy {
                override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?) =
                    RepositoryResult.Success(
                        if (++summaryIndex == 1) firstSummary.await() else secondSummary.await()
                    )
            }
            val vm = PiutangViewModel(
                receivableRepository = repo,
                reportsRepository = null,
                capabilities = PiutangCapabilities(canManageReceivables = true, canViewPaymentsTab = true),
                initialTab = PiutangTab.TAGIHAN,
                todayProvider = { today },
            )
            advanceUntilIdle()
            vm.refresh()
            advanceUntilIdle()

            secondSummary.complete(
                CustomerReceivableSummaryPage(listOf(customer("cust-new", "Pelanggan Baru", 900_000L)), 1L, 1, 100, 1)
            )
            advanceUntilIdle()
            assertEquals("cust-new", vm.uiState.value.customers.single().customerId)

            firstSummary.complete(
                CustomerReceivableSummaryPage(listOf(customer("cust-old", "Pelanggan Lama", 100_000L)), 1L, 1, 100, 1)
            )
            advanceUntilIdle()
            assertEquals("Hasil lama tidak boleh menimpa hasil baru", "cust-new", vm.uiState.value.customers.single().customerId)
            assertFalse(vm.uiState.value.tagihanLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun gagalDiTabTagihanLaluRefreshMengembalikanKeberhasilan() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var shouldFail = true
            val counters = CallCounters()
            val vm = PiutangViewModel(
                receivableRepository = fakeReceivableRepo(
                    counters = counters,
                    failSummary = { shouldFail },
                    customers = listOf(customer("cust-1", "CV Pulih", 300_000L)),
                ),
                reportsRepository = fakeReportsRepo(counters),
                capabilities = PiutangCapabilities(canManageReceivables = true, canViewPaymentsTab = true),
                initialTab = PiutangTab.TAGIHAN,
                todayProvider = { today },
            )
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.tagihanError)

            // Pindah ke Pembayaran lalu kembali ke Tagihan: karena gagal, Tagihan dimuat ulang.
            shouldFail = false
            vm.selectTab(PiutangTab.PEMBAYARAN)
            advanceUntilIdle()
            vm.selectTab(PiutangTab.TAGIHAN)
            advanceUntilIdle()
            assertNull(vm.uiState.value.tagihanError)
            assertEquals(2, counters.summaryCalls)
            assertTrue(vm.uiState.value.customers.any { it.customerName == "CV Pulih" })
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun customer(id: String, name: String, remaining: Long) = CustomerReceivableSummary(
        customerId = id,
        customerName = name,
        totalAmount = BigDecimal(remaining),
        totalPaid = BigDecimal.ZERO,
        totalRemaining = BigDecimal(remaining),
        unpaidCount = 1L,
        overdueCount = 0L,
        nearestDueDate = "2027-01-10",
    )

    private class CallCounters {
        var summaryCalls = 0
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

    private fun fakeReceivableRepo(
        counters: CallCounters,
        customers: List<CustomerReceivableSummary> = listOf(customer("cust-1", "CV Maju", 500_000L)),
        customersProvider: () -> List<CustomerReceivableSummary> = { customers },
        paymentsProvider: () -> List<ReceivablePaymentHistory> = { emptyList() },
        failSummary: () -> Boolean = { false },
        failPayments: () -> Boolean = { false },
    ): ReceivableRepository {
        val proxy = Proxy.newProxyInstance(
            ReceivableRepository::class.java.classLoader,
            arrayOf(ReceivableRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeReceivableRepository"
                else -> error("Unexpected ReceivableRepository.${method.name}")
            }
        } as ReceivableRepository
        return object : ReceivableRepository by proxy {
            override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?): RepositoryResult<CustomerReceivableSummaryPage> {
                if (page == 1) counters.summaryCalls++
                if (failSummary()) return RepositoryResult.Error("SERVER_ERROR", "Gagal memuat ringkasan")
                val rows = customersProvider()
                val totalPages = ((rows.size + limit - 1) / limit).coerceAtLeast(1)
                val slice = rows.drop((page - 1) * limit).take(limit)
                return RepositoryResult.Success(CustomerReceivableSummaryPage(slice, rows.size.toLong(), page, limit, totalPages))
            }

            override suspend fun getReceivables(
                page: Int,
                limit: Int,
                customerId: String?,
                status: String?,
                dueFilter: String?,
                dueFrom: String?,
                dueTo: String?,
            ) = RepositoryResult.Success(ReceivablePage(emptyList(), 0L, page, limit, 1))

            override suspend fun getReceivablePaymentsFiltered(
                page: Int,
                limit: Int,
                receivableId: String?,
                customerId: String?,
                method: String?,
                userId: String?,
                entryType: String?,
                search: String?,
                dateFrom: String?,
                dateTo: String?,
            ): RepositoryResult<ReceivablePaymentHistoryPage> {
                if (page == 1) counters.paymentsCalls++
                if (failPayments()) return RepositoryResult.Error("SERVER_ERROR", "Gagal memuat pembayaran")
                val rows = paymentsProvider()
                val totalPages = ((rows.size + limit - 1) / limit).coerceAtLeast(1)
                val slice = rows.drop((page - 1) * limit).take(limit)
                return RepositoryResult.Success(ReceivablePaymentHistoryPage(slice, rows.size.toLong(), page, limit, totalPages))
            }
        }
    }

    private fun fakeReportsRepo(
        counters: CallCounters,
        totalOutstanding: Long = 500_000L,
        docCount: Long = 1L,
        totalOutstandingProvider: () -> Long = { totalOutstanding },
        docCountProvider: () -> Long = { docCount },
    ): ReportsRepository =
        Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeReportsRepository"
                "getReceivablesAgingReport" -> {
                    counters.agingCalls++
                    RepositoryResult.Success(
                        AgingReport(
                            asOfDate = today.toString(),
                            timezone = "Asia/Jakarta",
                            totals = AgingBuckets(
                                current = totalOutstandingProvider(),
                                totalOutstanding = totalOutstandingProvider(),
                                documentCount = docCountProvider(),
                            ),
                            parties = emptyList(),
                        )
                    )
                }
                else -> error("Unexpected ReportsRepository.${method.name}")
            }
        } as ReportsRepository

    private fun fakeUserRepo(counters: CallCounters): UserRepository =
        Proxy.newProxyInstance(
            UserRepository::class.java.classLoader,
            arrayOf(UserRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakeUserRepository"
                "getUsers" -> {
                    counters.usersCalls++
                    RepositoryResult.Success(
                        UserPage(
                            data = listOf(
                                ManagedUser(
                                    id = "owner-1",
                                    roleId = "r1",
                                    roleName = "OWNER",
                                    name = "Pemilik",
                                    username = "pemilik",
                                    email = null,
                                    isActive = true,
                                    lastLogin = null,
                                    createdAt = "2026-01-01T00:00:00Z",
                                    userId = "owner-1",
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
