package id.dagara.app.ui.checkout

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.customer.CustomerCreditReader
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.mapper.OFFLINE_SESSION_PENDING_LABEL
import id.dagara.app.data.local.mapper.displaySessionNumber
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OfflineCapableCustomerRepository
import id.dagara.app.data.repository.CustomerRepository
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineCheckoutAssemblyTest {
    private lateinit var db: TbTerminalDatabase
    private lateinit var assembler: CheckoutLocalCommandAssembler
    private var sessionLocalId = 0L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        db.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-semen", clientGeneratedId = "p1", name = "Semen",
                unitServerId = "unit-sak", stock = ScaledDecimal2.ZERO, priceRetail = ScaledDecimal2.ofWhole(60_000),
            )
        )
        sessionLocalId = db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                clientGeneratedId = "sess-cgid", cashierUserId = "kasir-1", status = "OPEN",
                openedAt = 1_000L, startingCash = ScaledDecimal2.ofWhole(100_000), syncStatus = SyncStatus.PENDING,
            )
        )
        assembler = CheckoutLocalCommandAssembler(
            LocalCheckoutLookupService(ProductLocalDataSource(db.productDao()), CustomerLocalDataSource(db.customerDao()), db.cashSessionDao()),
            CustomerCreditReader(CustomerLocalDataSource(db.customerDao())) { db.receivableDao() },
        )
    }

    @After
    fun tearDown() = db.close()

    private fun semen(qty: Int) = CartItem(
        productId = "prod-semen", productName = "Semen", unitPrice = BigDecimal("60000"), quantity = qty,
        unitName = "sak", baseUnitId = "unit-sak", retailBaseUnitPrice = BigDecimal("60000"),
    )

    private fun state(method: PaymentMethod = PaymentMethod.TUNAI, customer: Customer? = null) =
        CheckoutUiState(
            selectedPaymentMethod = method,
            selectedCustomer = customer,
            activeCashSession = ActiveCashSessionUi(
                localId = sessionLocalId, serverId = "", cashierUserId = "kasir-1", openedAt = "", startingCash = BigDecimal("100000"), status = "OPEN",
            ),
        ).recalculateCheckoutState(listOf(semen(3)), null)

    @Test
    fun productWithoutStockRecord_canStillBeSoldOffline() = runBlocking {
        val result = assembler.build(state())
        assertTrue(result is LocalCheckoutCommandBuildResult.Success)
        val command = (result as LocalCheckoutCommandBuildResult.Success).command
        assertEquals(180_000L, command.v1!!.totals.total)
        assertEquals("NONE", command.v1!!.items.single().discountSource)
        assertNull(result.warning)
    }

    @Test
    fun offlineCreatedCustomer_isReferencedByClientGeneratedId() = runBlocking {
        val created = LocalCustomerService(db, "android-x").createOffline(
            CustomerCommand("Budi", null, null, false, BigDecimal.ZERO, 0), "kasir-1",
        )
        val result = assembler.build(state(PaymentMethod.HUTANG, created)) as LocalCheckoutCommandBuildResult.Success
        assertEquals(created.id, result.command.v1!!.customerRef!!.clientGeneratedId)
        assertNull(result.command.v1!!.customerRef!!.serverId)
        assertEquals("CREDIT", result.command.v1!!.paymentType)
    }

    @Test
    fun exceedingCachedCreditLimit_warnsButStillBuilds() = runBlocking {
        db.customerDao().upsert(
            LocalCustomerEntity(
                serverId = "cust-srv", clientGeneratedId = "c1", name = "Ani",
                creditLimit = ScaledDecimal2.ofWhole(100_000), outstandingAmount = ScaledDecimal2.ofWhole(50_000),
                syncStatus = SyncStatus.SYNCED,
            )
        )
        val ani = Customer("cust-srv", "Ani", null, null, false, BigDecimal("100000"), 0, true, "", "")
        val result = assembler.build(state(PaymentMethod.HUTANG, ani)) as LocalCheckoutCommandBuildResult.Success
        assertEquals(CREDIT_EXCEEDED_OFFLINE_MESSAGE, result.warning)
        assertEquals("cust-srv", result.command.v1!!.customerRef!!.serverId)
    }

    @Test
    fun offlineSessionShowsTemporaryLabelUntilServerNumber() = runBlocking {
        val session = db.cashSessionDao().getByLocalId(sessionLocalId)!!
        assertEquals(OFFLINE_SESSION_PENDING_LABEL, session.displaySessionNumber())
        assertEquals("SHF-1", session.copy(serverId = "s", sessionNumber = "SHF-1").displaySessionNumber())
    }

    @Test
    fun offlineCustomerRepository_createsLocally_andListsFromCache() = runBlocking {
        val online = object : CustomerRepository by FailingCustomerRepository {}
        val repo = OfflineCapableCustomerRepository(
            online = online,
            localCustomerService = LocalCustomerService(db, "android-x"),
            customerLocalDataSource = CustomerLocalDataSource(db.customerDao()),
            isOffline = { true },
            ownerUserIdProvider = { "kasir-1" },
            newCustomerKeys = id.dagara.app.data.local.customer.NewCustomerKeys(id.dagara.app.data.local.database.InMemoryPendingSubmissionStore()),
        )
        val created = (repo.createCustomer(CustomerCommand("Citra", null, null, true, BigDecimal.ZERO, 0)) as RepositoryResult.Success).data
        val page = (repo.getCustomers(1, 10, "Cit", null) as RepositoryResult.Success).data
        assertEquals(listOf(created.id), page.data.map { it.id })
        assertEquals(1, db.syncQueueDao().getByStatus(SyncStatus.PENDING, 10).size)
    }
}

private object FailingCustomerRepository : CustomerRepository {
    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) = error("online dipanggil")
    override suspend fun getCustomerById(id: String) = error("online dipanggil")
    override suspend fun createCustomer(command: CustomerCommand) = error("online dipanggil")
    override suspend fun updateCustomer(id: String, command: CustomerCommand) = error("online dipanggil")
    override suspend fun deactivateCustomer(id: String) = error("online dipanggil")
    override suspend fun activateCustomer(id: String) = error("online dipanggil")
}
