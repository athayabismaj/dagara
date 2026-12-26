package id.dagara.app.ui.checkout

import android.app.Application
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.RoomAtomicLocalWrite
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.data.sync.OfflineStatusRepository
import java.math.BigDecimal
import java.net.ConnectException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/**
 * Aplikasi mati di setiap langkah penyimpanan. Setelah dibuka lagi: tepat satu nota, atau pesanan utuh yang belum terjual,
 * dan stok serta uang tunai di laci cocok dengannya.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutCrashAtEveryStepTest {
    private val dispatcher = StandardTestDispatcher()
    private val now = 1_800_000_000_000L

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `penjualan offline`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.connectivity.online = false
            phone.payAndDie()
            phone.restart()

            val sold = phone.localSales()
            if (sold == 0) phone.assertOrderIntact() else phone.assertSoldOnce()
            phone.finishOrderIfUnsold()
            assertEquals(1, phone.localSales())
            assertEquals(0, phone.server.sales.size)
        }
    }

    @Test fun `kiriman yang tidak berangkat lalu disimpan offline`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.server.nextAnswer = RepositoryResult.Exception(ConnectException("Connection refused"))
            phone.payAndDie()
            phone.server.nextAnswer = null
            phone.connectivity.online = true
            phone.restart()

            if (phone.localSales() == 0) phone.assertOrderIntact() else phone.assertSoldOnce()
            phone.finishOrderIfUnsold()
            assertEquals("nota di HP ditambah nota di server", 1, phone.localSales() + phone.server.sales.size)
            assertTrue(phone.uncertainRecords().isEmpty())
        }
    }

    @Test fun `penjualan online`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.payAndDie()
            phone.restart()

            phone.finishOrderIfUnsold()
            assertEquals(1, phone.server.sales.size)
            assertEquals(0, phone.localSales())
            assertTrue(phone.app.uiState.value.cartItems.isEmpty())
            assertTrue(phone.uncertainRecords().isEmpty())
            assertEquals("stok di HP", BigDecimal("49.00"), phone.stock())
        }
    }

    /** Sisa dari versi sebelumnya, yang menghapus catatan belum pasti dalam langkah terpisah. */
    @Test fun `pesanan yang ternyata sudah di antrean ditutup tanpa dikirim lagi`() = runTest(dispatcher) {
        val phone = openPhone()
        phone.server.gate = CompletableDeferred()
        phone.server.nextAnswer = RepositoryResult.Exception(ConnectException("Connection refused"))
        phone.app.addProduct(cement())
        advanceUntilIdle()
        phone.pay()
        val leftover = phone.snapshotOrder()
        phone.server.gate!!.complete(Unit)
        advanceUntilIdle()
        phone.assertSoldOnce()

        phone.putBack(leftover)
        phone.restart()

        phone.assertSoldOnce()
        assertTrue(phone.uncertainRecords().isEmpty())
        assertEquals("hanya kiriman yang tidak berangkat tadi", 1, phone.server.attempts.size)
        phone.close()
    }

    @Test fun `keranjang tidak bisa diubah selama menyimpan`() = runTest(dispatcher) {
        val phone = openPhone()
        phone.server.gate = CompletableDeferred()
        phone.app.addProduct(cement())
        advanceUntilIdle()
        phone.pay()

        phone.app.addProduct(cement())
        phone.app.selectPaymentMethod(PaymentMethod.TRANSFER)
        advanceUntilIdle()
        assertEquals(BigDecimal.ONE, phone.app.uiState.value.cartItems.single().quantity)
        assertEquals(PaymentMethod.TUNAI, phone.app.uiState.value.selectedPaymentMethod)
        phone.server.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, phone.server.sales.size)
        phone.close()
    }

    /** Mengulang [scenario] dengan aplikasi mati satu tulisan lebih lambat, sampai seluruh penyimpanan sempat selesai. */
    private suspend fun TestScope.everyCrashPoint(scenario: suspend TestScope.(Phone) -> Unit) {
        var steps = 0
        while (true) {
            val phone = openPhone()
            phone.crashAfter = steps
            try {
                scenario(phone)
            } catch (failure: Throwable) {
                throw AssertionError("Aplikasi mati setelah $steps tulisan: ${failure.message}", failure)
            }
            val survived = phone.survived
            phone.close()
            if (survived) break
            steps++
        }
        assertTrue("penyimpanan harus punya beberapa langkah", steps > 3)
    }

    private suspend fun TestScope.openPhone(): Phone = Phone(this).also { phone ->
        phone.seed()
        phone.restart()
    }

    private inner class Phone(private val test: TestScope) {
        val crash = CrashPoint()
        val server = FakeCheckoutServer(catalogPrice = 70_000L)
        val connectivity = SwitchableConnectivity()
        var crashAfter = 0
        var survived = false
        private val database: TbTerminalDatabase = crashingDatabase(crash)
        private val products = ProductLocalDataSource(database.productDao())
        private val customers = CustomerLocalDataSource(database.customerDao())
        private val sessions = CashSessionLocalDataSource(
            database.cashSessionDao(), database.transactionDao(), database.cashExpenseDao(), database.syncQueueDao(),
        )
        lateinit var app: CheckoutViewModel

        suspend fun seed() {
            database.productDao().upsert(
                LocalProductEntity(
                    serverId = "prod-1", clientGeneratedId = "PROD-1", name = "Semen", sku = "SMN-01",
                    unitServerId = "unit-sak", unitName = "Sak",
                    priceSell = money("70000"), priceBuy = money("60000"), priceRetail = money("70000"), priceContractor = money("68000"),
                    stock = money("50"), minimumStock = money("5"), syncStatus = SyncStatus.SYNCED,
                )
            )
            database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    serverId = "sess-1", clientGeneratedId = "SESSION-1", cashierUserId = "kasir-1", status = "OPEN",
                    openedAt = now - 60_000L, startingCash = money("100000"), syncStatus = SyncStatus.SYNCED,
                )
            )
            LocalAppSettingsDataSource(database.appSettingDao()).setTerminalConfig("01", "Kasir depan", now)
        }

        /** ViewModel baru di atas penyimpanan yang sama = aplikasi dibuka lagi. */
        fun restart() {
            if (::app.isInitialized) app.viewModelScope.cancel()
            test.advanceUntilIdle()
            crash.revive()
            server.gate = null
            val settings = LocalAppSettingsDataSource(database.appSettingDao())
            val health = BackendHealthMonitor(
                healthApi = FakeCheckoutHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))),
                networkMonitor = connectivity, throttleMillis = 0L, timeoutMillis = 1_000L, clockMillis = { now },
            )
            app = CheckoutViewModel(
                checkoutRepository = server,
                inventoryRepository = FakeStockServer(),
                customerRepository = FakeScanCustomers(),
                cashReconciliationRepository = FakeOpenShift { server.byReceiptResult(it) },
                cashSessionLocalDataSource = sessions,
                localCheckoutLookupService = LocalCheckoutLookupService(products, customers, database.cashSessionDao()),
                localCheckoutService = LocalCheckoutService(database, "device-test", { now }),
                offlineStatusRepository = OfflineStatusRepository(connectivity, health, settings, database.syncQueueDao()),
                clockMillis = { now },
                pendingSubmissionStore = RoomPendingSubmissionStore(database.pendingSubmissionDao(), { "kasir-1" }, { now }),
                checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }, { now }),
                productLocalDataSource = products,
                customerLocalDataSource = customers,
                localCashSessionService = LocalCashSessionService(database, "device-test", roleProvider = { "KASIR" }),
                cashierUserId = "kasir-1",
                atomicLocalWrite = RoomAtomicLocalWrite(database),
                terminalReceiptSequenceManager = TerminalReceiptSequenceManager(
                    database = database, localAppSettingsDataSource = settings, deviceIdProvider = { "device-test" }, clockMillis = { now },
                ),
            )
            test.advanceUntilIdle()
        }

        fun payAndDie() {
            app.addProduct(cement())
            test.advanceUntilIdle()
            crash.onDeath = {
                server.gate = CompletableDeferred() // Aplikasi yang mati tidak mengirim apa pun lagi.
                app.viewModelScope.cancel()
            }
            crash.dieAfterWrites(crashAfter)
            pay()
            survived = !crash.isDead
        }

        fun pay() {
            app.onAmountPaidChanged("100000")
            app.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("70000"))
            test.advanceUntilIdle()
        }

        /** Yang dilakukan kasir setelah aplikasi dibuka lagi: Periksa lagi, atau membayar pesanan yang masih ada. */
        fun finishOrderIfUnsold() {
            if (app.uiState.value.cartItems.isNotEmpty()) pay()
        }

        suspend fun localSales(): Int = database.transactionDao().getNonDeletedForCashier("kasir-1").size
        suspend fun stock(): BigDecimal = database.productDao().getByServerId("prod-1")!!.stock.toBigDecimal()
        suspend fun uncertainRecords() = database.pendingSubmissionDao().getByScopePrefix("kasir-1", PendingSubmissionScopes.CHECKOUT)

        suspend fun snapshotOrder() = database.checkoutDraftDao().get("kasir-1")!! to uncertainRecords().single()

        suspend fun putBack(order: Pair<CheckoutDraftEntity, PendingSubmissionEntity>) {
            database.checkoutDraftDao().upsert(order.first)
            database.pendingSubmissionDao().upsert(order.second)
        }

        suspend fun assertOrderIntact() {
            assertEquals(listOf("prod-1"), app.uiState.value.cartItems.map { it.productId })
            assertEquals(BigDecimal("50.00"), stock())
            assertEquals(0L, cashFromSales())
            assertEquals(0, database.syncQueueDao().getAllNonSynced().size)
        }

        suspend fun assertSoldOnce() {
            assertEquals(1, localSales())
            assertTrue("keranjang lama tidak boleh muncul lagi", app.uiState.value.run { cartItems.isEmpty() && heldCarts.isEmpty() })
            assertTrue("pesanan yang sudah di antrean tidak boleh tertulis belum pasti", app.uiState.value.uncertainOrderIds.isEmpty())
            assertEquals(BigDecimal("49.00"), stock())
            assertEquals(70_000L, cashFromSales())
            assertEquals(1, database.syncQueueDao().getAllNonSynced().size)
        }

        private suspend fun cashFromSales(): Long {
            val session = database.cashSessionDao().getLatestByStatus("OPEN")!!
            return database.paymentDao().sumCashPaymentsByCashSession(session.localId).toBigDecimal().toLong()
        }

        fun close() {
            app.viewModelScope.cancel()
            test.advanceUntilIdle()
            database.close()
        }
    }

    private fun cement() = Product(
        productId = "prod-1", name = "Semen", unitPrice = BigDecimal("70000"), sku = "SMN-01", unitName = "Sak",
        stockQty = BigDecimal("50"), baseUnitId = "unit-sak",
    )

    private fun money(value: String) = ScaledDecimal2.ofExact(BigDecimal(value))
}

internal class SwitchableConnectivity : NetworkConnectivity {
    private val flow = MutableStateFlow(true)
    var online: Boolean by flow::value
    override fun isOnline(): Boolean = flow.value
    override fun observeOnline(): Flow<Boolean> = flow
}
