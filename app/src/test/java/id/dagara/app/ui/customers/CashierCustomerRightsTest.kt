package id.dagara.app.ui.customers

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Server menolak (403) kasir yang membuat kontraktor, memberi limit kredit, atau mengubah pelanggan.
 * Pilihan yang pasti ditolak tidak boleh ditawarkan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h920dp-mdpi")
class CashierCustomerRightsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cashierForm_hidesContractorAndCreditLimit_butKeepsTerm() {
        showForm("KASIR")
        composeRule.onNodeWithTag("tambah-pelanggan-name").assertIsDisplayed()
        composeRule.onNodeWithTag("tambah-pelanggan-payment-term").assertIsDisplayed()
        composeRule.onNodeWithText("Jenis pelanggan").assertDoesNotExist()
        composeRule.onNodeWithTag("customer-type-kontraktor").assertDoesNotExist()
        composeRule.onNodeWithTag("tambah-pelanggan-credit-limit").assertDoesNotExist()
        composeRule.onNodeWithText("Kontraktor dan limit kredit diatur oleh pemilik.").assertIsDisplayed()
    }

    @Test
    fun ownerForm_isUnchanged() {
        showForm("OWNER")
        composeRule.onNodeWithTag("customer-type-kontraktor").assertIsDisplayed()
        composeRule.onNodeWithTag("tambah-pelanggan-credit-limit").assertIsDisplayed()
        composeRule.onNodeWithText("Kontraktor dan limit kredit diatur oleh pemilik.").assertDoesNotExist()
    }

    @Test
    fun cashierDetail_hasNoEditOrDeactivate() {
        showDetail("KASIR")
        composeRule.onNodeWithTag("detail-pelanggan-name").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-pelanggan-edit-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-pelanggan-deactivate-btn").assertDoesNotExist()
    }

    @Test
    fun ownerDetail_keepsEdit() {
        showDetail("OWNER")
        composeRule.onNodeWithTag("detail-pelanggan-edit-btn").assertIsDisplayed()
    }

    private fun showForm(role: String) {
        val formViewModel = CustomerFormViewModel(OneCustomer, null)
        composeRule.setContent {
            DagaraTheme {
                AdminCustomerFormScreen(
                    name = "Rani", role = role, customerRepository = OneCustomer, customerId = null,
                    onDashboardClick = {}, onProductsClick = {}, onAddProductClick = {}, onProductCategoriesClick = {},
                    onProductUnitsClick = {}, onStockOpnameClick = {}, onStockOpnameFormClick = {}, onIncomingGoodsClick = {},
                    onIncomingGoodsFormClick = {}, onSupplierDebtsClick = {}, onCustomersClick = {}, onBackToCustomers = {},
                    onLogout = {}, viewModel = formViewModel,
                )
            }
        }
    }

    private fun showDetail(role: String) {
        val detailViewModel = CustomerDetailViewModel(OneCustomer, "cust-1")
        composeRule.setContent {
            DagaraTheme {
                AdminCustomerDetailScreen(
                    name = "Rani", role = role, customerRepository = OneCustomer, customerId = "cust-1",
                    onDashboardClick = {}, onProductsClick = {}, onAddProductClick = {}, onProductCategoriesClick = {},
                    onProductUnitsClick = {}, onStockOpnameClick = {}, onStockOpnameFormClick = {}, onIncomingGoodsClick = {},
                    onIncomingGoodsFormClick = {}, onSupplierDebtsClick = {}, onCustomersClick = {}, onEditCustomerClick = {},
                    onLogout = {}, viewModel = detailViewModel,
                )
            }
        }
    }

    private object OneCustomer : CustomerRepository {
        private val customer = Customer(
            id = "cust-1", name = "Pak Mandor", phone = null, address = null, isContractor = false,
            creditLimit = BigDecimal.ZERO, paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
        )

        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(CustomerPage(listOf(customer), 1, 1, limit, 1))
        override suspend fun getCustomerById(id: String) = RepositoryResult.Success(customer)
        override suspend fun createCustomer(command: CustomerCommand) = RepositoryResult.Success(customer)
        override suspend fun updateCustomer(id: String, command: CustomerCommand) = RepositoryResult.Success(customer)
        override suspend fun deactivateCustomer(id: String) = RepositoryResult.Success(Unit)
        override suspend fun activateCustomer(id: String) = RepositoryResult.Success(customer)
    }
}
