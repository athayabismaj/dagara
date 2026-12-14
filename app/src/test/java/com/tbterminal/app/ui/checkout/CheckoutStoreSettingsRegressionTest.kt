package com.tbterminal.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.checkout.LocalCheckoutLookupService
import com.tbterminal.app.data.local.database.CustomerLocalDataSource
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.ProductLocalDataSource
import com.tbterminal.app.data.local.database.RoomCheckoutDraftStore
import com.tbterminal.app.data.local.database.RoomPendingSubmissionStore
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.entity.LocalCashSessionEntity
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
import com.tbterminal.app.data.model.CheckoutReceipt
import com.tbterminal.app.data.model.CheckoutSubmitCommand
import com.tbterminal.app.data.model.CreateProductCommand
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.model.CustomerPage
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductCategoryPage
import com.tbterminal.app.data.model.ProductCsvImportResult
import com.tbterminal.app.data.model.ProductCsvPreview
import com.tbterminal.app.data.model.ProductDetail
import com.tbterminal.app.data.model.ProductPage
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.model.ProductUnitPage
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.model.StockAdjustmentPage
import com.tbterminal.app.data.model.StockCard
import com.tbterminal.app.data.model.StoreSettings
import com.tbterminal.app.data.model.TransactionRefundResult
import com.tbterminal.app.data.model.TransactionVoidResult
import com.tbterminal.app.data.model.UpdateProductCommand
import com.tbterminal.app.data.model.UpdateStoreSettingsCommand
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.HealthApi
import com.tbterminal.app.data.remote.dto.ReceiptBankAccountDto
import com.tbterminal.app.data.remote.dto.ReadinessDataDto
import com.tbterminal.app.data.remote.dto.SettingsDataDto
import com.tbterminal.app.data.remote.dto.SettingsOutletDto
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.dto.UpdateSettingsV1RequestDto
import com.tbterminal.app.data.remote.v1.OutletV1Api
import com.tbterminal.app.data.remote.v1.OutletV1Dto
import com.tbterminal.app.data.remote.v1.SettingsV1Api
import com.tbterminal.app.data.remote.v1.UpdateOutletV1RequestDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CheckoutRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.StoreSettingsRepository
import com.tbterminal.app.data.repository.v1.V1StoreSettingsRepository
import com.tbterminal.app.data.sync.BackendHealthMonitor
import com.tbterminal.app.data.sync.NetworkConnectivity
import com.tbterminal.app.data.sync.OfflineStatusRepository
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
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
class CheckoutStoreSettingsRegressionTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var settingsDataSource: LocalAppSettingsDataSource
    private lateinit var pendingSubmissionStore: RoomPendingSubmissionStore
    private lateinit var checkoutDraftStore: RoomCheckoutDraftStore
    private lateinit var productLocalDataSource: ProductLocalDataSource
    private lateinit var customerLocalDataSource: CustomerLocalDataSource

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
        pendingSubmissionStore = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(),
            ownerUserIdProvider = { "kasir-1" },
        )
        checkoutDraftStore = RoomCheckoutDraftStore(
            dao = database.checkoutDraftDao(),
            ownerUserIdProvider = { "kasir-1" },
        )
        productLocalDataSource = ProductLocalDataSource(database.productDao())
        customerLocalDataSource = CustomerLocalDataSource(database.customerDao())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun checkoutViewModel_appliesTaxRoundingDiscountLimitAndIdentity_onlineAndOfflineFromCache() = runTest(dispatcher) {
        val onlineApi = RegressionSettingsApi(failRemote = false)
        val repo = V1StoreSettingsRepository(
            settingsApiProvider = { onlineApi },
            outletApiProvider = { RegressionOutletApi() },
            localAppSettingsDataSource = settingsDataSource,
            ioDispatcher = dispatcher,
        )

        val onlineVm = buildCheckoutVm(storeSettingsRepository = repo, online = true)
        advanceUntilIdle()

        onlineVm.addProduct(sampleProduct(unitPrice = BigDecimal("10000")))
        onlineVm.selectPaymentMethod(PaymentMethod.TUNAI)
        advanceUntilIdle()

        val onlineState = onlineVm.uiState.value
        assertEquals("TB Online Jaya", onlineState.storeName)
        assertEquals("12.345.678", onlineState.storeNpwp)
        assertTrue(onlineState.taxEnabled)
        assertEquals(BigDecimal("11.00"), onlineState.taxRate)
        assertEquals(BigDecimal("15.00"), onlineState.cashierDiscountLimitPct)
        assertEquals(500, onlineState.cashRoundingUnit)
        assertEquals("NEAREST", onlineState.cashRoundingRule)
        // Subtotal 10,000 + PPN 11% (1,100) = 11,100 -> rounded to nearest 500 = 11,000 (rounding -100)
        assertEquals(0, BigDecimal("1100").compareTo(onlineState.taxAmount))
        assertEquals(0, BigDecimal("-100").compareTo(onlineState.roundingAmount))
        assertEquals(0, BigDecimal("11000").compareTo(onlineState.finalTotal))

        // Now create a fresh CheckoutViewModel while offline & remote returns HTTP 503 error.
        val offlineApi = RegressionSettingsApi(failRemote = true)
        val offlineRepo = V1StoreSettingsRepository(
            settingsApiProvider = { offlineApi },
            outletApiProvider = { RegressionOutletApi() },
            localAppSettingsDataSource = settingsDataSource,
            ioDispatcher = dispatcher,
        )
        val offlineVm = buildCheckoutVm(storeSettingsRepository = offlineRepo, online = false)
        advanceUntilIdle()

        offlineVm.addProduct(sampleProduct(unitPrice = BigDecimal("10000")))
        offlineVm.selectPaymentMethod(PaymentMethod.TUNAI)
        advanceUntilIdle()

        val offlineState = offlineVm.uiState.value
        assertEquals("TB Online Jaya", offlineState.storeName)
        assertEquals("12.345.678", offlineState.storeNpwp)
        assertTrue(offlineState.taxEnabled)
        assertEquals(BigDecimal("11.00"), offlineState.taxRate)
        assertEquals(BigDecimal("15.00"), offlineState.cashierDiscountLimitPct)
        assertEquals(500, offlineState.cashRoundingUnit)
        assertEquals("NEAREST", offlineState.cashRoundingRule)
        assertEquals(0, BigDecimal("1100").compareTo(offlineState.taxAmount))
        assertEquals(0, BigDecimal("-100").compareTo(offlineState.roundingAmount))
        assertEquals(0, BigDecimal("11000").compareTo(offlineState.finalTotal))
    }

    private fun buildCheckoutVm(
        storeSettingsRepository: StoreSettingsRepository,
        online: Boolean,
    ): CheckoutViewModel {
        val connectivity = object : NetworkConnectivity {
            private val flow = MutableStateFlow(online)
            override fun isOnline(): Boolean = online
            override fun observeOnline(): Flow<Boolean> = flow
        }
        val healthApi = object : HealthApi {
            override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> =
                if (online) Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
                else Response.error(503, "{}".toResponseBody("application/json".toMediaType()))
        }
        val monitor = BackendHealthMonitor(
            healthApi = healthApi,
            networkMonitor = connectivity,
        )
        val offlineStatusRepository = OfflineStatusRepository(
            networkMonitor = connectivity,
            backendHealthMonitor = monitor,
            localAppSettingsDataSource = settingsDataSource,
            syncQueueDao = database.syncQueueDao(),
        )
        val lookup = LocalCheckoutLookupService(
            productLocalDataSource = productLocalDataSource,
            customerLocalDataSource = customerLocalDataSource,
            cashSessionDao = database.cashSessionDao(),
        )
        return CheckoutViewModel(
            checkoutRepository = FakeRegCheckoutRepo(),
            inventoryRepository = FakeRegInventoryRepo(),
            customerRepository = FakeRegCustomerRepo(),
            cashReconciliationRepository = FakeRegCashRepo(),
            localCheckoutLookupService = lookup,
            offlineStatusRepository = offlineStatusRepository,
            localAppSettingsDataSource = settingsDataSource,
            storeSettingsRepository = storeSettingsRepository,
            pendingSubmissionStore = pendingSubmissionStore,
            checkoutDraftStore = null,
            productLocalDataSource = productLocalDataSource,
            customerLocalDataSource = customerLocalDataSource,
            cartDraftSaveDebounceMs = 0L,
            cashierUserId = "kasir-1",
        )
    }

    private fun sampleProduct(unitPrice: BigDecimal) = Product(
        productId = "prod-1",
        name = "Cat Tembok",
        unitPrice = unitPrice,
        sku = "CAT-01",
        unitName = "Pail",
        stockQty = BigDecimal("20"),
        baseUnitId = "unit-1",
    )

    private class RegressionSettingsApi(private val failRemote: Boolean) : SettingsV1Api {
        override suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>> {
            if (failRemote) {
                return Response.error(503, """{"error":{"code":"UNAVAILABLE","message":"offline"}}""".toResponseBody("application/json".toMediaType()))
            }
            return Response.success(
                ApiEnvelope(
                    data = SettingsDataDto(
                        tenantId = "ten-1",
                        cashierDiscountLimitPct = 15.0,
                        taxEnabled = true,
                        taxRate = 11.0,
                        taxMode = "EXCLUDE",
                        taxLabel = "PPN",
                        npwp = "12.345.678",
                        cashRoundingUnit = 500,
                        cashRoundingRule = "NEAREST",
                        offlinePinValidDays = 7,
                        outlet = SettingsOutletDto(
                            id = "out-1",
                            code = "PUSAT",
                            name = "TB Online Jaya",
                            address = "Jl. Merdeka",
                            phone = "08111",
                            receiptHeader = "TB Online Jaya",
                            receiptFooter = "Terima Kasih",
                            bankAccounts = listOf(
                                ReceiptBankAccountDto("b1", "BRI", "999", "TB Online Jaya", 0)
                            ),
                        ),
                    )
                )
            )
        }

        override suspend fun updateSettings(request: UpdateSettingsV1RequestDto) = error("unused")
        override suspend fun updateTenantProfile(request: com.tbterminal.app.data.remote.v1.UpdateTenantProfileV1RequestDto) = error("unused")
        override suspend fun getMyTerminal(deviceId: String?): Response<ApiEnvelope<TerminalV1Dto?>> =
            Response.success(ApiEnvelope(data = null))
    }

    private class RegressionOutletApi : OutletV1Api {
        override suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>> = Response.success(ApiEnvelope(data = emptyList()))
        override suspend fun getOutlet(id: String) = error("unused")
        override suspend fun updateOutlet(id: String, request: UpdateOutletV1RequestDto) = error("unused")
        override suspend fun uploadReceiptLogo(id: String, file: okhttp3.MultipartBody.Part) = error("unused")
        override suspend fun downloadReceiptLogo(id: String, ifNoneMatch: String?) = error("unused")
        override suspend fun deleteReceiptLogo(id: String) = error("unused")
        override suspend fun uploadQris(id: String, file: okhttp3.MultipartBody.Part) = error("unused")
        override suspend fun downloadQris(id: String, ifNoneMatch: String?) = error("unused")
        override suspend fun deleteQris(id: String) = error("unused")
    }

    private class FakeRegCheckoutRepo : CheckoutRepository {
        override suspend fun previewCheckout(command: CheckoutPreviewCommand) = error("unused")
        override suspend fun submitCheckout(command: CheckoutSubmitCommand) = error("unused")
    }

    private class FakeRegCashRepo : CashReconciliationRepository {
        override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)
        override suspend fun openSession(startingCash: BigDecimal) = error("unused")
        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getSessionById(id: String) = error("unused")
        override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?) = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?) = error("unused")
        override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> = RepositoryResult.Success(CashTransactionPage(emptyList(), 0, 1, limit, 1))
        override suspend fun getTransactionById(id: String) = error("unused")
        override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?) = error("unused")
        override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?) = error("unused")
        override suspend fun addExpense(amount: BigDecimal, description: String) = error("unused")
        override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = RepositoryResult.Success(emptyList())
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?) = error("unused")
        override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?) = error("unused")
    }

    private class FakeRegInventoryRepo : InventoryRepository {
        override suspend fun getProductStocks(page: Int, limit: Int, search: String?): RepositoryResult<ProductStockPage> = RepositoryResult.Success(ProductStockPage(emptyList(), 0L, page, limit, 1))
        override suspend fun getStockAdjustments(page: Int, limit: Int, search: String?, type: String?): RepositoryResult<StockAdjustmentPage> = error("unused")
        override suspend fun getStockCard(page: Int, limit: Int, productId: String?, search: String?, type: String?, startDate: String?, endDate: String?) = error("unused")
        override suspend fun getProduct(id: String) = error("unused")
        override suspend fun getProductDetail(id: String) = error("unused")
        override suspend fun getProductsPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductPage> = error("unused")
        override suspend fun createProduct(command: CreateProductCommand) = error("unused")
        override suspend fun updateProduct(id: String, command: UpdateProductCommand) = error("unused")
        override suspend fun deleteProduct(id: String) = error("unused")
        override suspend fun activateProduct(id: String) = error("unused")
        override suspend fun executeStockOpname(productId: String, adjustmentType: String, actualQty: BigDecimal, notes: String?) = error("unused")
        override suspend fun previewProductCsv(csv: String) = error("unused")
        override suspend fun commitProductCsv(csv: String) = error("unused")
        override suspend fun createOpeningStock(productId: String, date: String, quantity: BigDecimal, note: String) = error("unused")
        override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> = error("unused")
        override suspend fun getCategoryPage(page: Int, limit: Int, search: String?) = error("unused")
        override suspend fun createCategory(name: String) = error("unused")
        override suspend fun updateCategory(id: String, name: String) = error("unused")
        override suspend fun deleteCategory(id: String) = error("unused")
        override suspend fun getUnits(): RepositoryResult<List<ProductUnit>> = error("unused")
        override suspend fun getUnitPage(page: Int, limit: Int, search: String?) = error("unused")
        override suspend fun createUnit(name: String, symbol: String) = error("unused")
        override suspend fun updateUnit(id: String, name: String, symbol: String) = error("unused")
        override suspend fun deleteUnit(id: String) = error("unused")
    }

    private class FakeRegCustomerRepo : CustomerRepository {
        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> = RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))
        override suspend fun getCustomerById(id: String) = error("unused")
        override suspend fun createCustomer(command: CustomerCommand) = error("unused")
        override suspend fun updateCustomer(id: String, command: CustomerCommand) = error("unused")
        override suspend fun deactivateCustomer(id: String) = error("unused")
        override suspend fun activateCustomer(id: String) = error("unused")
    }
}
