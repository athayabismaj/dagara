package id.dagara.app.ui.checkout

import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.customer.CustomerCreditReader
import id.dagara.app.data.local.customer.LocalCustomerService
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
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.cash.OnlineShiftOpenings
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.cash.CashEntryRecorder
import id.dagara.app.data.cash.CashEntrySubmitter
import id.dagara.app.data.cash.QueuedShiftSender
import id.dagara.app.data.cash.ShiftActivityReader
import id.dagara.app.data.cash.ShiftCopyStore
import id.dagara.app.data.cash.ShiftMatcher
import id.dagara.app.data.cash.ShiftSender
import id.dagara.app.data.cash.repository
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1CashEntryRepository
import id.dagara.app.data.repository.v1.toOfflineCustomer
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.NetworkConnectivity
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.catalog.CatalogSyncReport
import id.dagara.app.data.sync.catalog.DeltaSyncOutcome
import id.dagara.app.data.sync.v1.QueuedSendResult
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.math.BigDecimal
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import retrofit2.Response

/**
 * Satu HP kasir dengan penyimpanan sungguhan dan server tiruan. [restart] = aplikasi ditutup lalu dibuka lagi; isi HP tetap.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CheckoutPhone(
    private val test: TestScope,
    var now: Long = 1_800_000_000_000L,
    val zone: ZoneId = ZoneId.of("Asia/Jakarta"),
    /** Shift sungguhan dari repositori dan mesin sinkron; HP-nya mulai tanpa shift. */
    val shiftServer: FakeShiftServer? = null,
    val crash: CrashPoint = CrashPoint(),
    val database: TbTerminalDatabase = crashingDatabase(crash),
    /** Daftar produk Kasir dibaca dari katalog di HP seperti di aplikasi sungguhan. */
    private val hasCatalog: Boolean = false,
) {
    val server = FakeCheckoutServer(catalogPrice = 70_000L)
    val inventory = FakeStockServer()
    val connectivity = SwitchableConnectivity()
    var crashAfter = 0
    var survived = false
    private val products = ProductLocalDataSource(database.productDao())
    private val customers = CustomerLocalDataSource(database.customerDao())
    val sessions = CashSessionLocalDataSource(
        database.cashSessionDao(), database.transactionDao(), database.cashExpenseDao(), database.syncQueueDao(),
        ShiftCopyStore(database.pendingSubmissionDao()), { now },
    )
    val customerServer = FakeCustomerServer(customers) { now }
    val shift = FakeOpenShift { server.byReceiptResult(it) }
    val shiftRepository: CashReconciliationRepository = shiftServer?.repository(database) { now } ?: shift
    val onlineOpenings: OnlineShiftOpenings? = shiftServer?.let { server -> OnlineShiftOpenings(database.appSettingDao(), { server.cashApi }, "device-test", { now }) }
    val engine: V1SyncEngine? = shiftServer?.let { server -> V1SyncEngine(database, { server.syncApi }, "device-test", onlineOpenings) { now } }
    val shiftService = LocalCashSessionService(database, "device-test", { now }, roleProvider = { "KASIR" }, zone = { zone })
    val shiftSender: ShiftSender? = engine?.let { engine -> QueuedShiftSender(database, engine, { "kasir-1" }, { now }) }
    private lateinit var health: BackendHealthMonitor

    /** Utas yang dipakai aplikasi untuk bertanya ke server. Harus utas test, supaya [settle] benar-benar menunggu sampai selesai. */
    val healthCheckThreads: MutableSet<Thread> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val cashEntries get() = shiftServer?.let { server -> V1CashEntryRepository({ server.cashApi }, { "device-test" }, health) }
    val cashEntryService = LocalCashExpenseService(database, "device-test", { now })
    val cashEntryRecorder: CashEntryRecorder? get() = cashEntries?.let { entries ->
        val store = RoomPendingSubmissionStore(database.pendingSubmissionDao(), { "kasir-1" }, { now })
        CashEntryRecorder(CashEntrySubmitter(store, entries, { now }), cashEntryService, shiftService)
    }
    val shiftActivities: ShiftActivityReader? get() = cashEntries?.let { ShiftActivityReader(database, it) { now } }
    val shiftMatcher: ShiftMatcher? = engine?.let { engine -> ShiftMatcher(database, shiftRepository, sessions, engine, { "kasir-1" }, { now }) }
    lateinit var app: CheckoutViewModel
    lateinit var offlineStatus: OfflineStatusRepository
    lateinit var receipts: TerminalReceiptSequenceManager

    /** Kabar "penjualan pasti tersimpan" yang memicu laci dan cetak, sejak HP ini pertama dipakai. */
    val completed = mutableListOf<Pair<CompletedSale, Boolean>>()

    /** Jawaban server untuk pelanggan baru; bila berhasil, id servernya sudah tertulis di HP seperti oleh mesin sinkron. */
    var newCustomerAnswer: QueuedSendResult = QueuedSendResult.Sent
    val newCustomersSent = mutableListOf<Long>()

    suspend fun open() {
        seed()
        restart()
    }

    private fun syncCatalog() = CatalogSyncReport(
        listOf("products", "stock").map {
            if (connectivity.online) DeltaSyncOutcome.Synced(it, false, 0, 0, null) else DeltaSyncOutcome.Failed(it, "NETWORK_UNAVAILABLE", "")
        },
        settingsSynced = connectivity.online,
    )

    private suspend fun seed() {
        if (hasCatalog) LocalAppSettingsDataSource(database.appSettingDao()).run {
            setDeltaCursor("products", "2026-12-25T03:30:00Z")
            setDeltaCursor("stock", "2026-12-25T03:32:00Z")
        }
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-1", clientGeneratedId = "PROD-1", name = "Semen", sku = "SMN-01",
                unitServerId = "unit-sak", unitName = "Sak",
                priceSell = money("70000"), priceBuy = money("60000"), priceRetail = money("70000"), priceContractor = money("68000"),
                stock = money("50"), minimumStock = money("5"), syncStatus = SyncStatus.SYNCED,
            )
        )
        if (shiftServer == null) database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "sess-1", clientGeneratedId = "SESSION-1", cashierUserId = "kasir-1", status = "OPEN",
                openedAt = now - 60_000L, startingCash = money("100000"), syncStatus = SyncStatus.SYNCED,
            )
        )
        LocalAppSettingsDataSource(database.appSettingDao()).setTerminalConfig("01", "Kasir depan", now)
    }

    /** ViewModel baru di atas penyimpanan yang sama = aplikasi dibuka lagi. [whileOpening] terjadi sebelum isi HP selesai dibaca. */
    fun restart(whileOpening: CheckoutViewModel.() -> Unit = {}) {
        if (::app.isInitialized) app.viewModelScope.cancel()
        test.advanceUntilIdle()
        crash.revive()
        server.gate = null
        val settings = LocalAppSettingsDataSource(database.appSettingDao())
        health = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    healthCheckThreads += Thread.currentThread()
                    if (shiftServer?.isDown == true) throw java.net.ConnectException("refused")
                    return Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
                }
            },
            networkMonitor = connectivity, throttleMillis = 0L, timeoutMillis = 1_000L, clockMillis = { now },
            ioDispatcher = StandardTestDispatcher(test.testScheduler),
        )
        offlineStatus = OfflineStatusRepository(connectivity, health, settings, database.syncQueueDao())
        receipts = TerminalReceiptSequenceManager(
            database = database, localAppSettingsDataSource = settings, deviceIdProvider = { "device-test" }, clockMillis = { now },
            businessZoneProvider = { zone },
        )
        app = CheckoutViewModel(
            checkoutRepository = server,
            inventoryRepository = inventory,
            posCatalog = if (hasCatalog) PosCatalogRepository(database.productDao(), database.appSettingDao(), ::syncCatalog, StandardTestDispatcher(test.testScheduler)) else null,
            customerRepository = customerServer,
            cashReconciliationRepository = shiftRepository,
            cashSessionLocalDataSource = sessions,
            localCheckoutLookupService = LocalCheckoutLookupService(products, customers, database.cashSessionDao()),
            localCheckoutService = LocalCheckoutService(database, "device-test", { now }, receiptSequenceManager = receipts, businessZoneProvider = { zone }),
            businessZone = { zone },
            offlineStatusRepository = offlineStatus,
            clockMillis = { now },
            customerCreditReader = CustomerCreditReader(customers) { database.receivableDao() },
            pendingSubmissionStore = RoomPendingSubmissionStore(database.pendingSubmissionDao(), { "kasir-1" }, { now }),
            checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }, { now }),
            productLocalDataSource = products,
            customerLocalDataSource = customers,
            localCashSessionService = shiftService,
            cashierUserId = "kasir-1",
            atomicLocalWrite = RoomAtomicLocalWrite(database),
            terminalReceiptSequenceManager = receipts,
            onSaleCompleted = { sale, isActive -> completed += sale to isActive },
            sendShiftOpening = shiftSender?.let { it::sendOpening },
            sendNewCustomer = { localId ->
                newCustomersSent += localId
                if (newCustomerAnswer == QueuedSendResult.Sent) {
                    val saved = database.customerDao().getByLocalId(localId)!!
                    customers.cacheCustomer(saved.copy(serverId = "srv-dewi", syncStatus = SyncStatus.SYNCED))
                }
                newCustomerAnswer
            },
        )
        app.onStoreQrisChanged(StoreQrisStatus.READY)
        app.whileOpening()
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
        app.prepareCheckout()
        test.advanceUntilIdle()
    }

    /** Yang dilakukan kasir setelah aplikasi dibuka lagi: Periksa lagi, atau membayar pesanan yang masih ada. */
    fun finishOrderIfUnsold() {
        if (app.uiState.value.cartItems.isNotEmpty()) pay()
    }

    /** Pelanggan terdaftar yang datanya sudah ada di HP. */
    suspend fun knowCustomer(limit: Long = 0, outstanding: Long = 0, termDays: Int = 0, at: Long = now): Customer {
        val saved = LocalCustomerEntity(
            serverId = "budi", clientGeneratedId = "c-budi", name = "Budi", creditLimit = ScaledDecimal2.ofWhole(limit),
            outstandingAmount = ScaledDecimal2.ofWhole(outstanding), paymentTermDays = termDays, syncStatus = SyncStatus.SYNCED, updatedAt = at,
        )
        customers.cacheCustomer(saved.copy(localId = customers.getCachedCustomerByServerId("budi")?.localId ?: 0))
        customerServer.onServer = saved
        return saved.toOfflineCustomer()
    }

    /** Pelanggan yang dibuat kasir saat offline; di antrean, belum ada di server. */
    suspend fun addUnsentCustomer(): Customer = LocalCustomerService(database, "device-test", { now })
        .createOffline(CustomerCommand("Dewi", "0822", null, false, BigDecimal.ZERO, 7), "kasir-1")

    fun goOffline() {
        connectivity.online = false
        customerServer.isOffline = true
        test.advanceUntilIdle()
    }

    fun fillCart(method: PaymentMethod, customer: Customer? = null, amount: String? = null) {
        app.addProduct(cement())
        customer?.let(app::selectCustomer)
        app.selectPaymentMethod(method)
        amount?.let(app::onAmountPaidChanged)
        test.advanceUntilIdle()
    }

    /** Tombol bayar, dengan isian yang sudah ada. */
    fun press() {
        app.prepareCheckout()
        settle()
    }

    fun settle() = test.advanceUntilIdle()

    fun sell(method: PaymentMethod, customer: Customer? = null, amount: String? = null) {
        fillCart(method, customer, amount)
        press()
    }

    /** Isi kiriman penjualan offline, dari yang pertama. */
    suspend fun queuedSales(): List<SyncCheckoutRequestDto> = database.syncQueueDao().getAllNonSynced()
        .filter { it.entityType == SyncEntityType.TRANSACTION }.sortedBy { it.id }.map { SyncPayloads.decodeCheckout(it.payloadJson)!! }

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

    /** Kasir masih harus bisa membaca kembaliannya, juga setelah layar dan aplikasinya dibuka ulang. */
    suspend fun assertChangeStillShown() {
        restart()
        val done = app.uiState.value.completedSale ?: throw AssertionError("layar Pembayaran berhasil hilang")
        assertEquals(listOf(70_000L, 100_000L, 30_000L), listOf(done.total, done.received, done.change))
        assertTrue("struknya bisa dibuka", !done.receiptId.isNullOrBlank())
        assertTrue(app.uiState.value.cartItems.isEmpty())
    }

    private suspend fun cashFromSales(): Long {
        val session = database.cashSessionDao().getLatestByStatus("OPEN")!!
        return database.paymentDao().getCashPerSale(session.localId).sumOf { it.amount.toBigDecimal() }.toLong()
    }

    fun close() {
        app.viewModelScope.cancel()
        test.advanceUntilIdle()
        database.close()
    }
}

    internal fun cement() = Product(
        productId = "prod-1", name = "Semen", unitPrice = BigDecimal("70000"), sku = "SMN-01", unitName = "Sak",
        stockQty = BigDecimal("50"), baseUnitId = "unit-sak",
    )

    internal fun money(value: String) = ScaledDecimal2.ofExact(BigDecimal(value))

internal class SwitchableConnectivity : NetworkConnectivity {
    private val flow = MutableStateFlow(true)
    var online: Boolean by flow::value
    override fun isOnline(): Boolean = flow.value
    override fun observeOnline(): Flow<Boolean> = flow
}

/** Pelanggan di server. Saat offline, yang terakhir tersimpan di HP yang dijawab, seperti repositori aslinya. */
internal class FakeCustomerServer(
    private val local: CustomerLocalDataSource,
    private val clockMillis: () -> Long,
) : CustomerRepository by unusedProxy<CustomerRepository>() {
    /** Data terbaru di server; menjawab `GET /customers/{id}` dan ikut tersimpan ke HP. */
    var onServer: LocalCustomerEntity? = null
    var isOffline = false

    override suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()
    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
        RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))

    override suspend fun getCustomerById(id: String): RepositoryResult<Customer> {
        if (!isOffline) {
            onServer?.let { fresh -> local.cacheCustomer(fresh.copy(updatedAt = clockMillis(), localId = local.getCachedCustomerByServerId(id)?.localId ?: 0)) }
                ?: return RepositoryResult.Exception(java.io.IOException("Read timed out"))
        }
        return RepositoryResult.Success(local.getCachedCustomerByServerId(id)!!.toOfflineCustomer())
    }
}

/** Uang yang diketik kasir, bukan uang pas. */
internal fun CheckoutUiState.typedCash(amount: String) = copy(amountPaidInput = amount, isExactCash = false)
