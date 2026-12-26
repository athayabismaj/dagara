package id.dagara.app.ui.checkout

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Perilaku memilih dan menambah pelanggan di kasir, dikunci sebelum logikanya dipindah dari CheckoutViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutCustomerSelectionTest {
    private val dispatcher = StandardTestDispatcher()
    private val customers = FakeCustomers()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openApp(checkout: FakeCheckoutServer = FakeCheckoutServer()) = CheckoutViewModel(
        checkoutRepository = checkout,
        inventoryRepository = FakeStockServer(stockOf("A")),
        customerRepository = customers,
        cashReconciliationRepository = FakeOpenShift(),
    ).also { advanceUntilIdle() }

    @Test fun `daftar hanya memuat pelanggan aktif dan pencarian menunggu ketikan berhenti`() = runTest(dispatcher) {
        customers.all += customer("lama", "Budi Lama").copy(isActive = false)
        val vm = openApp()
        assertEquals(listOf("Budi", "Citra"), vm.uiState.value.customers.map { it.name })

        customers.searches.clear()
        "Cit".indices.forEach { vm.onCustomerSearchChanged("Cit".take(it + 1)); advanceTimeBy(100) }
        advanceUntilIdle()

        assertEquals(listOf<String?>("Cit"), customers.searches)
        assertEquals(listOf("Citra"), vm.uiState.value.customers.map { it.name })
    }

    @Test fun `memilih pelanggan mengisi penerima tanpa menimpa alamat yang sudah diketik`() = runTest(dispatcher) {
        val vm = openApp()
        vm.updateDeliveryAddress("Gudang Timur")
        vm.selectCustomer(customers.all.first())

        with(vm.uiState.value) {
            assertEquals("budi", selectedCustomer?.id)
            assertEquals("Budi", customerSearchQuery)
            assertEquals("0811", deliveryRecipientPhone)
            assertEquals("Gudang Timur", deliveryAddress)
        }
        vm.clearSelectedCustomer()
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedCustomer)
        assertEquals("", vm.uiState.value.customerSearchQuery)
        assertEquals(2, vm.uiState.value.customers.size)
    }

    @Test fun `harga kontraktor dihitung ulang saat pelanggan dipilih dan dilepas`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A").copy(contractorPrice = BigDecimal("8000")))
        assertEquals(0, BigDecimal("10000").compareTo(vm.uiState.value.finalTotal))

        vm.selectCustomer(customers.all.first().copy(isContractor = true))
        assertEquals(0, BigDecimal("8000").compareTo(vm.uiState.value.finalTotal))

        vm.clearSelectedCustomer()
        assertEquals(0, BigDecimal("10000").compareTo(vm.uiState.value.finalTotal))
    }

    @Test fun `pelanggan baru langsung terpilih dan lembarnya tertutup`() = runTest(dispatcher) {
        val vm = openApp()
        vm.openQuickAddCustomer()
        assertTrue(vm.uiState.value.isQuickAddCustomerOpen)
        vm.quickCreateCustomer("  Dewi ", " 0822 ", "")
        advanceUntilIdle()

        assertEquals("Dewi", customers.created.single().name)
        assertEquals("0822", customers.created.single().phone)
        assertNull(customers.created.single().address)
        with(vm.uiState.value) {
            assertEquals("Dewi", selectedCustomer?.name)
            assertEquals("Dewi", customers.first().name)
            assertFalse(isQuickAddCustomerOpen || isQuickCustomerSubmitting)
        }
    }

    @Test fun `gagal menambah pelanggan membiarkan lembar terbuka beserta sebabnya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.openQuickAddCustomer()
        vm.quickCreateCustomer(" ", "", "")
        assertTrue(vm.uiState.value.customerError.toString().contains("wajib diisi"))

        customers.failure = RepositoryResult.Error("CUSTOMER_PHONE_EXISTS", "Nomor HP sudah dipakai.")
        vm.quickCreateCustomer("Dewi", "0811", "")
        advanceUntilIdle()

        with(vm.uiState.value) {
            assertTrue(isQuickAddCustomerOpen)
            assertFalse(isQuickCustomerSubmitting)
            assertNull(selectedCustomer)
            assertTrue(customerError.toString().contains("Nomor HP sudah dipakai."))
        }
    }

    @Test fun `mencari pelanggan tidak melepas yang sudah terpilih`() = runTest(dispatcher) {
        val vm = openApp()
        vm.openCustomerPicker()
        vm.selectCustomer(customers.all.first())
        assertFalse(vm.uiState.value.isCustomerPickerOpen)
        vm.openCustomerPicker()
        vm.onCustomerSearchChanged("Cit")
        advanceUntilIdle()
        assertEquals("Budi", vm.uiState.value.selectedCustomer?.name)
        assertEquals("Budi", vm.uiState.value.customerSearchQuery)
        vm.clearSelectedCustomer()
        assertFalse(vm.uiState.value.isCustomerPickerOpen)
        assertNull(vm.uiState.value.selectedCustomer)
    }

    @Test fun `mencoba lagi untuk orang yang sama memakai kunci yang sama dan orang lain memakai kunci baru`() = runTest(dispatcher) {
        val vm = openApp()
        customers.failure = RepositoryResult.Exception(IllegalStateException("jawaban tidak terbaca"))
        listOf("Dewi", "Dewi", "Anton").forEach { vm.quickCreateCustomer(it, "0822", ""); advanceUntilIdle() }
        customers.failure = null
        vm.quickCreateCustomer("Anton", "0822", "Jl. Baru")
        vm.quickCreateCustomer("Anton", "0822", "Jl. Baru")
        advanceUntilIdle()

        val keys = customers.attempts.map { it.name to it.clientGeneratedId }
        assertEquals("ketuk dua kali hanya mengirim sekali", 4, keys.size)
        assertEquals(keys[0], keys[1])
        assertEquals(keys[2], keys[3])
        assertTrue(keys[1].second != keys[2].second && keys.all { it.second != null })
    }

    @Test fun `pelanggan yang belum terkirim tetap bisa dipilih dari daftar`() = runTest(dispatcher) {
        customers.unsent += customer("kunci-dewi", "Dewi").copy(isUnsent = true)
        customers.unsent += customer("kunci-budi", "Budi").copy(isUnsent = true)
        val vm = openApp()
        assertEquals(listOf("Dewi", "Budi", "Citra"), vm.uiState.value.customers.map { it.name })
        assertTrue(vm.uiState.value.customers.first().isUnsent)
    }

    @Test fun `pelanggan pesanan yang belum pasti tidak bisa diganti`() = runTest(dispatcher) {
        val checkout = FakeCheckoutServer()
        val vm = openApp(checkout)
        vm.addProduct(posProduct("A"))
        checkout.failNextWith(IOException("Read timed out"))
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        runCurrent()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)

        vm.selectCustomer(customers.all.first())
        vm.onCustomerSearchChanged("Citra")
        vm.openQuickAddCustomer()
        vm.openCustomerPicker()
        vm.quickCreateCustomer("Dewi", "", "")
        advanceUntilIdle()

        with(vm.uiState.value) {
            assertNull(selectedCustomer)
            assertEquals("", customerSearchQuery)
            assertTrue(customers.none { it.name == "Dewi" })
            assertFalse(isQuickAddCustomerOpen || isCustomerPickerOpen)
        }
    }

    private fun FakeCheckoutServer.failNextWith(error: IOException) {
        nextAnswer = RepositoryResult.Exception(error)
    }
}

private fun customer(id: String, name: String) = Customer(
    id = id, name = name, phone = "0811", address = "Jl. Melati 1", isContractor = false, creditLimit = BigDecimal.ZERO,
    paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
)

private class FakeCustomers : CustomerRepository by unusedProxy<CustomerRepository>() {
    val all = mutableListOf(customer("budi", "Budi"), customer("citra", "Citra"))
    val searches = mutableListOf<String?>()
    val created = mutableListOf<CustomerCommand>()
    val attempts = mutableListOf<CustomerCommand>()
    val unsent = mutableListOf<Customer>()
    var failure: RepositoryResult<Customer>? = null

    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        searches += search
        val found = all.filter { search == null || it.name.contains(search, ignoreCase = true) }
        return RepositoryResult.Success(CustomerPage(found, found.size.toLong(), page, limit, 1))
    }

    override suspend fun getUnsentCustomers(search: String?) =
        unsent.filter { search == null || it.name.contains(search, ignoreCase = true) }

    override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> {
        attempts += command
        failure?.let { return it }
        created += command
        return RepositoryResult.Success(customer(command.name.lowercase(), command.name).copy(phone = command.phone, address = command.address))
    }
}
