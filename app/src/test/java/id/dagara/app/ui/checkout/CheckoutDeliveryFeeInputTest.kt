package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CreateProductCommand
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductCsvImportResult
import id.dagara.app.data.model.ProductCsvPreview
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductPage
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.StockAdjustmentPage
import id.dagara.app.data.model.StockCard
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.model.UpdateProductCommand
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutDeliveryFeeInputTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun updateDeliveryFee_usesWholeRupiahIdrRulesAndDoesNotConcatenateCents() = runTest(testDispatcher) {
        val vm = buildViewModel()

        vm.updateDeliveryFee("15.000")
        assertEquals("15.000", vm.uiState.value.deliveryFeeInput)
        assertEquals(0, BigDecimal("15000").compareTo(vm.uiState.value.deliveryFee))

        vm.updateDeliveryFee("20000,00")
        assertEquals("20000,00", vm.uiState.value.deliveryFeeInput)
        assertEquals(0, BigDecimal("20000").compareTo(vm.uiState.value.deliveryFee))

        vm.updateDeliveryFee("1.500,50")
        assertEquals("1.500,50", vm.uiState.value.deliveryFeeInput)
        assertEquals(0, BigDecimal.ZERO.compareTo(vm.uiState.value.deliveryFee))
    }

    private fun buildViewModel(): CheckoutViewModel {
        return CheckoutViewModel(
            checkoutRepository = object : CheckoutRepository {
                override suspend fun previewCheckout(command: CheckoutPreviewCommand): RepositoryResult<CheckoutPreview> = error("unused")
                override suspend fun submitCheckout(command: CheckoutSubmitCommand): RepositoryResult<CheckoutReceipt> = error("unused")
            },
            inventoryRepository = object : InventoryRepository {
                override suspend fun getProductStocks(page: Int, limit: Int, search: String?): RepositoryResult<ProductStockPage> =
                    RepositoryResult.Success(ProductStockPage(emptyList(), 0L, page, limit, 1))
                override suspend fun getStockAdjustments(page: Int, limit: Int, search: String?, type: String?): RepositoryResult<StockAdjustmentPage> = error("unused")
                override suspend fun getStockCard(page: Int, limit: Int, productId: String?, search: String?, type: String?, startDate: String?, endDate: String?): RepositoryResult<StockCard> = error("unused")
                override suspend fun getProduct(id: String): RepositoryResult<Product> = error("unused")
                override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> = error("unused")
                override suspend fun getProductsPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductPage> = error("unused")
                override suspend fun createProduct(command: CreateProductCommand): RepositoryResult<Product> = error("unused")
                override suspend fun updateProduct(id: String, command: UpdateProductCommand): RepositoryResult<Product> = error("unused")
                override suspend fun deleteProduct(id: String): RepositoryResult<Unit> = error("unused")
                override suspend fun activateProduct(id: String): RepositoryResult<Product> = error("unused")
                override suspend fun executeStockOpname(productId: String, adjustmentType: String, actualQty: BigDecimal, notes: String?): RepositoryResult<Unit> = error("unused")
                override suspend fun previewProductCsv(csv: String): RepositoryResult<ProductCsvPreview> = error("unused")
                override suspend fun commitProductCsv(csv: String): RepositoryResult<ProductCsvImportResult> = error("unused")
                override suspend fun createOpeningStock(productId: String, date: String, quantity: BigDecimal, note: String): RepositoryResult<Unit> = error("unused")
                override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> = error("unused")
                override suspend fun getCategoryPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductCategoryPage> = error("unused")
                override suspend fun createCategory(name: String): RepositoryResult<ProductCategory> = error("unused")
                override suspend fun updateCategory(id: String, name: String): RepositoryResult<ProductCategory> = error("unused")
                override suspend fun deleteCategory(id: String): RepositoryResult<Unit> = error("unused")
                override suspend fun getUnits(): RepositoryResult<List<ProductUnit>> = error("unused")
                override suspend fun getUnitPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductUnitPage> = error("unused")
                override suspend fun createUnit(name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
                override suspend fun updateUnit(id: String, name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
                override suspend fun deleteUnit(id: String): RepositoryResult<Unit> = error("unused")
            },
            customerRepository = object : CustomerRepository {
                override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> =
                    RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))
                override suspend fun getCustomerById(id: String): RepositoryResult<Customer> = error("unused")
                override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> = error("unused")
                override suspend fun updateCustomer(id: String, command: CustomerCommand): RepositoryResult<Customer> = error("unused")
                override suspend fun deactivateCustomer(id: String): RepositoryResult<Unit> = error("unused")
                override suspend fun activateCustomer(id: String): RepositoryResult<Customer> = error("unused")
            },
            cashReconciliationRepository = object : CashReconciliationRepository {
                override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)
                override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("unused")
                override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
                override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
                override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
                override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
                override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> = error("unused")
                override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("unused")
                override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
                override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
                override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("unused")
                override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = error("unused")
                override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
                override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
            },
        )
    }
}
