package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatSources
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatViewModel
import id.dagara.app.ui.produk.shared.OnScreenReturned
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailNotaCorrectionNavigation
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianDependencies
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianRoute
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianViewModel
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianRoute
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class TransaksiDanKasirSingleLoadTest {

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

    @Test
    fun transaksiMembukaHanyaTabPenjualan_tundaPembelian_segarSaatKembali_danGagalReload() {
        var salesCalls = 0
        var purchaseCalls = 0
        var failPurchases = false
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val cashRepo = fakeCashRepo {
            salesCalls++
            RepositoryResult.Success(
                CashTransactionPage(
                    data = listOf(sale("tx-1", 100_000L)),
                    total = 1L,
                    page = 1,
                    limit = 6,
                    totalPages = 1,
                    summary = HistoryListSummary(100_000L, 1L, 0L, 0L, 0L),
                )
            )
        }
        val purchaseRepo = fakePurchasingRepo(
            onPurchases = {
                purchaseCalls++
                if (failPurchases) {
                    RepositoryResult.Error("SERVER_ERROR", "Gagal pembelian")
                } else {
                    RepositoryResult.Success(
                        PurchaseSummaryPage(
                            data = listOf(purchase("p-1", 250_000L)),
                            total = 1L,
                            page = 1,
                            limit = 6,
                            totalPages = 1,
                            summary = HistoryListSummary(250_000L, 1L, 0L, 0L, 0L),
                        )
                    )
                }
            },
        )

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    TransaksiRoute(
                        sessionUser = ownerUser,
                        cashReconciliationRepository = cashRepo,
                        purchasingRepository = purchaseRepo,
                        onSalesHistoryClick = {},
                        onPurchasesHistoryClick = {},
                        onSaleItemClick = {},
                        onPurchaseItemClick = {},
                        onNewPurchaseClick = {},
                        onSelectPrimaryTab = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println("TransaksiDanKasirSingleLoadTest (Transaksi open): sales=$salesCalls, purchases=$purchaseCalls")
        assertEquals("Ringkasan + terbaru penjualan = 2", 2, salesCalls)
        assertEquals("Tab Pembelian belum dimuat sebelum dibuka", 0, purchaseCalls)

        // Gagal di tab Pembelian -> kembali ke Penjualan -> buka lagi tab Pembelian -> memuat ulang.
        failPurchases = true
        composeRule.onNodeWithTag("transaksi-tab-pembelian").performClick()
        composeRule.waitForIdle()
        assertEquals(2, purchaseCalls)
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()

        failPurchases = false
        composeRule.onNodeWithTag("transaksi-tab-penjualan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transaksi-tab-pembelian").performClick()
        composeRule.waitForIdle()
        assertEquals(4, purchaseCalls)

        // Kembali dari halaman lain saat di tab Pembelian: segarkan tab aktif & tandai tab Penjualan basi.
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
        assertEquals(6, purchaseCalls)
        assertEquals(2, salesCalls)

        composeRule.onNodeWithTag("transaksi-tab-penjualan").performClick()
        composeRule.waitForIdle()
        assertEquals(4, salesCalls)
    }

    @Test
    fun transaksiPindahUsahaTidakMenampilkanDataUsahaLama() {
        val storeOwner = TestStoreOwner()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.RESUMED)
        var currentUser by mutableStateOf(ownerUser)
        var callsA = 0
        var callsB = 0

        val repoA = fakeCashRepo {
            callsA++
            RepositoryResult.Success(CashTransactionPage(listOf(sale("tx-a", 100_000L, "Toko Usaha A")), 1L, 1, 6, 1))
        }
        val repoB = fakeCashRepo {
            callsB++
            RepositoryResult.Success(CashTransactionPage(listOf(sale("tx-b", 200_000L, "Toko Usaha B")), 1L, 1, 6, 1))
        }

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides lifecycleOwner,
                    LocalViewModelStoreOwner provides storeOwner,
                ) {
                    TransaksiRoute(
                        sessionUser = currentUser,
                        cashReconciliationRepository = if (currentUser.tenantId == "tenant-1") repoA else repoB,
                        purchasingRepository = fakePurchasingRepo(),
                        onSalesHistoryClick = {},
                        onPurchasesHistoryClick = {},
                        onSaleItemClick = {},
                        onPurchaseItemClick = {},
                        onNewPurchaseClick = {},
                        onSelectPrimaryTab = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Toko Usaha A", substring = true).assertIsDisplayed()
        assertEquals(2, callsA)

        composeRule.runOnIdle { currentUser = ownerUser.copy(tenantId = "tenant-2", userId = "owner-2") }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Toko Usaha B", substring = true).assertIsDisplayed()
        assertEquals(2, callsB)
    }

    @Test
    fun riwayatPembelianMembukaSatuKaliDanSegarSaatKembali() {
        var supplierCalls = 0
        var purchaseCalls = 0
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val repo = fakePurchasingRepo(
            onSuppliers = {
                supplierCalls++
                RepositoryResult.Success(SupplierPage(emptyList(), 0L, 1, 100, 1))
            },
            onPurchases = {
                purchaseCalls++
                RepositoryResult.Success(PurchaseSummaryPage(listOf(purchase("p-1", 150_000L)), 1L, 1, 20, 1))
            },
        )

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    RiwayatPembelianRoute(
                        purchasingRepository = repo,
                        sessionKey = "tenant-1-owner-1",
                        onBack = {},
                        onPurchaseClick = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println("TransaksiDanKasirSingleLoadTest (RiwayatPembelian open): suppliers=$supplierCalls, purchases=$purchaseCalls")
        assertEquals(1, supplierCalls)
        assertEquals(1, purchaseCalls)

        // Kembali dari detail nota: menyegarkan daftar 1x.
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
        assertEquals(2, purchaseCalls)
    }

    @Test
    fun detailNotaPembelianMembukaSatuKaliDanSegarSaatKembali_pengingatTetapDiperiksa() {
        var detailCalls = 0
        var reminderChecks = 0
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val purchasingRepo = fakePurchasingRepo(
            onDetail = { id ->
                detailCalls++
                RepositoryResult.Success(purchaseDetail(id, "PT Sumber Jaya"))
            },
        )
        val reminders = object : PurchaseVoidReminders {
            override suspend fun get(purchaseId: String): String? {
                reminderChecks++
                return null
            }
            override suspend fun set(purchaseId: String, replacementNumber: String) = Unit
            override suspend fun clear(purchaseId: String) = Unit
        }
        val dependencies = DetailNotaPembelianDependencies(
            purchasing = purchasingRepo,
            catalog = dummyCatalogRepo(),
            pendingSubmissions = emptyPendingStore(),
            voidReminders = reminders,
            online = emptyFlow(),
            onStockChanged = {},
        )

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    DetailNotaPembelianRoute(
                        sessionUser = ownerUser,
                        purchaseId = "nota-1",
                        dependencies = dependencies,
                        onBack = {},
                        onSupplierDebtDetailClick = {},
                        onSupplierProfileClick = {},
                        onPayDebtClick = { _, _ -> },
                        correction = DetailNotaCorrectionNavigation({}, {}, { _, _ -> }, {}),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println("TransaksiDanKasirSingleLoadTest (DetailNotaPembelian open): detail=$detailCalls, reminders=$reminderChecks")
        assertEquals(1, detailCalls)
        assertTrue("Pengingat lokal diperiksa saat buka", reminderChecks >= 1)
        val remindersBeforeReturn = reminderChecks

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
        assertEquals(2, detailCalls)
        assertTrue("Pengingat lokal diperiksa ulang saat kembali", reminderChecks > remindersBeforeReturn)
    }

    @Test
    fun kasirRiwayatMembukaSatuKaliDanSegarSaatKembali_catatanBelumPastiDiperiksa() {
        var transactionCalls = 0
        var reversalChecks = 0
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        val cashRepo = fakeCashRepo {
            transactionCalls++
            RepositoryResult.Success(CashTransactionPage(listOf(sale("tx-k1", 50_000L)), 1L, 1, 20, 1))
        }
        val sources = KasirRiwayatSources(
            repository = cashRepo,
            phone = null,
            readShift = { CashierShift.None },
            isOffline = { false },
            uncertainReversals = {
                reversalChecks++
                emptyList()
            },
            today = { today },
        )
        val vm = KasirRiwayatViewModel(sources)

        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                OnScreenReturned(key = "kasir-riwayat-tenant-1-kasir-1-false", onReturned = vm::onResume)
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()

        println("TransaksiDanKasirSingleLoadTest (KasirRiwayat open): transactions=$transactionCalls, uncertainReversals=$reversalChecks")
        assertEquals(1, transactionCalls)
        assertEquals(1, reversalChecks)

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
        assertEquals(2, transactionCalls)
        assertEquals(2, reversalChecks)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun detailNotaDanKasirRiwayatDanTransaksi_refreshInFlightTidakTertimpa() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            // 1. DetailNotaPembelianViewModel
            val d1 = CompletableDeferred<PurchaseDetail>()
            val d2 = CompletableDeferred<PurchaseDetail>()
            var dIdx = 0
            val dVm = DetailNotaPembelianViewModel(
                purchasingRepository = fakePurchasingRepo(
                    onDetail = { RepositoryResult.Success(if (++dIdx == 1) d1.await() else d2.await()) },
                ),
                purchaseId = "nota-1",
                todayProvider = { today },
            )
            advanceUntilIdle()
            dVm.refreshOnResume()
            advanceUntilIdle()
            d2.complete(purchaseDetail("nota-1", "Supplier Baru"))
            advanceUntilIdle()
            d1.complete(purchaseDetail("nota-1", "Supplier Lama"))
            advanceUntilIdle()
            assertEquals("Supplier Baru", dVm.uiState.value.purchase?.supplierName)

            // 2. KasirRiwayatViewModel
            val k1 = CompletableDeferred<CashTransactionPage>()
            val k2 = CompletableDeferred<CashTransactionPage>()
            var kIdx = 0
            val kVm = KasirRiwayatViewModel(
                KasirRiwayatSources(
                    repository = fakeCashRepo { RepositoryResult.Success(if (++kIdx == 1) k1.await() else k2.await()) },
                    phone = null,
                    readShift = { CashierShift.None },
                    isOffline = { false },
                    uncertainReversals = { emptyList() },
                    today = { today },
                )
            )
            advanceUntilIdle()
            kVm.onResume()
            advanceUntilIdle()
            k2.complete(CashTransactionPage(listOf(sale("tx-new", 900_000L)), 1L, 1, 20, 1))
            advanceUntilIdle()
            k1.complete(CashTransactionPage(listOf(sale("tx-old", 100_000L)), 1L, 1, 20, 1))
            advanceUntilIdle()
            assertEquals("tx-new", kVm.uiState.value.list.items.single().id)

            // 3. TransaksiViewModel (tab aktif Penjualan)
            val t1 = CompletableDeferred<CashTransactionPage>()
            val t2 = CompletableDeferred<CashTransactionPage>()
            var tIdx = 0
            val tVm = TransaksiViewModel(
                cashReconciliationRepository = fakeCashRepo {
                    RepositoryResult.Success(if (++tIdx <= 2) t1.await() else t2.await())
                },
                purchasingRepository = fakePurchasingRepo(),
                canViewPurchases = true,
                todayProvider = { today },
            )
            advanceUntilIdle()
            tVm.refreshOnResume()
            advanceUntilIdle()
            t2.complete(CashTransactionPage(listOf(sale("s-new", 500_000L)), 1L, 1, 6, 1))
            advanceUntilIdle()
            t1.complete(CashTransactionPage(listOf(sale("s-old", 100_000L)), 1L, 1, 6, 1))
            advanceUntilIdle()
            assertEquals("s-new", tVm.uiState.value.recentSales.single().id)
            assertNotNull(tVm.uiState.value.salesCountFallback)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private class ControlledLifecycleOwner(initial: Lifecycle.State) : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = initial }
        override val lifecycle: Lifecycle get() = registry
    }

    private class TestStoreOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private fun dummyCatalogRepo(): ProductCatalogRepository =
        Proxy.newProxyInstance(
            ProductCatalogRepository::class.java.classLoader,
            arrayOf(ProductCatalogRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "DummyCatalogRepo"
                else -> error("Unexpected ProductCatalogRepository.${method.name}")
            }
        } as ProductCatalogRepository

    private fun emptyPendingStore() = object : PendingSubmissionStore {
        override suspend fun load(scope: String): PendingSubmissionRecord? = null
        override suspend fun loadByScopePrefix(scopePrefix: String): List<PendingSubmissionRecord> = emptyList()
        override suspend fun save(record: PendingSubmissionRecord): Boolean = true
        override suspend fun clear(scope: String) = Unit
        override suspend fun purgeExpired() = Unit
    }

    private fun fakeCashRepo(
        handler: suspend () -> RepositoryResult<CashTransactionPage>,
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
            ): RepositoryResult<CashTransactionPage> = handler()
        }
    }

    private fun fakePurchasingRepo(
        onSuppliers: suspend () -> RepositoryResult<SupplierPage> = {
            RepositoryResult.Success(SupplierPage(emptyList(), 0L, 1, 100, 1))
        },
        onPurchases: suspend () -> RepositoryResult<PurchaseSummaryPage> = {
            RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 0L, 1, 20, 1))
        },
        onDetail: suspend (String) -> RepositoryResult<PurchaseDetail> = { id ->
            RepositoryResult.Success(purchaseDetail(id, "Supplier"))
        },
    ): PurchasingRepository {
        val proxy = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { p, method, args ->
            when (method.name) {
                "equals" -> p === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(p)
                "toString" -> "FakePurchasingRepo"
                else -> error("Unexpected PurchasingRepository.${method.name}")
            }
        } as PurchasingRepository
        return object : PurchasingRepository by proxy {
            override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?) = onSuppliers()

            override suspend fun getPurchases(
                page: Int,
                limit: Int,
                supplierId: String?,
                startDate: String?,
                endDate: String?,
                search: String?,
                status: String?,
                sort: String?,
                includeSummary: Boolean,
                includeVoided: Boolean,
            ) = onPurchases()

            override suspend fun getPurchaseById(id: String) = onDetail(id)
        }
    }

    private fun sale(id: String, total: Long, customerName: String = "Pelanggan umum") = CashTransaction(
        id = id,
        receiptId = "STR-$id",
        sessionId = "s-1",
        customerId = null,
        customerName = customerName,
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = "PAID",
        total = BigDecimal.valueOf(total),
        paidAmount = BigDecimal.valueOf(total),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-28T09:00:00+07:00",
    )

    private fun purchase(id: String, total: Long) = PurchaseSummary(
        id = id,
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-$id",
        total = BigDecimal.valueOf(total),
        receivedAt = "2026-12-28T08:00:00+07:00",
        createdAt = "2026-12-28T08:00:00+07:00",
        status = "PAID",
        remainingAmount = BigDecimal.ZERO,
    )

    private fun purchaseDetail(id: String, supplierName: String) = PurchaseDetail(
        id = id,
        supplierId = "sup-1",
        supplierName = supplierName,
        invoiceNo = "INV-$id",
        total = BigDecimal(250_000L),
        notes = null,
        receivedAt = "2026-12-28T08:00:00+07:00",
        createdAt = "2026-12-28T08:00:00+07:00",
        items = emptyList(),
        purchaseNumber = "PO-001",
        payableId = "pay-1",
        payableStatus = "PAID",
        payableRemaining = BigDecimal.ZERO,
    )
}
