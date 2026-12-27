package id.dagara.app.ui.customers

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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

/** Hanya pemilik yang mengatur kontraktor, limit kredit, dan mengubah pelanggan. Kasir memakai `ui/kasir/pelanggan`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h920dp-mdpi")
class OwnerCustomerRightsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ownerForm_setsContractorAndCreditLimit() {
        showForm()
        composeRule.onNodeWithTag("customer-type-kontraktor").assertIsDisplayed()
        composeRule.onNodeWithTag("tambah-pelanggan-credit-limit").assertIsDisplayed()
    }

    @Test
    fun ownerDetail_keepsEdit() {
        showDetail()
        composeRule.onNodeWithTag("detail-pelanggan-edit-btn").assertIsDisplayed()
    }

    private fun showForm() {
        val formViewModel = CustomerFormViewModel(OneCustomer, null)
        composeRule.setContent {
            DagaraTheme {
                AdminCustomerFormScreen(
                    customerRepository = OneCustomer, customerId = null, onDashboardClick = {}, onBackToCustomers = {},
                    viewModel = formViewModel,
                )
            }
        }
    }

    private fun showDetail() {
        val detailViewModel = CustomerDetailViewModel(OneCustomer, "cust-1")
        composeRule.setContent {
            DagaraTheme {
                AdminCustomerDetailScreen(
                    role = "OWNER", customerRepository = OneCustomer, customerId = "cust-1", onDashboardClick = {},
                    onCustomersClick = {}, onEditCustomerClick = {}, viewModel = detailViewModel,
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
