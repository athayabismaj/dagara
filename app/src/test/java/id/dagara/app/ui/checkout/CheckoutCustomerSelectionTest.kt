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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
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
        assertEquals(listOf("Budi", "Citra"), vm.uiState.value.customerList.items.map { it.name })

        customers.searches.clear()
        "Cit".indices.forEach { vm.onCustomerSearchChanged("Cit".take(it + 1)); advanceTimeBy(100) }
        advanceUntilIdle()

        assertEquals(listOf<String?>("Cit"), customers.searches)
        assertEquals(listOf("Citra"), vm.uiState.value.customerList.items.map { it.name })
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
        assertEquals(2, vm.uiState.value.customerList.items.size)
    }

    @Test fun `pakai di keranjang dari halaman Pelanggan mengganti pelanggan dan harganya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A").copy(contractorPrice = BigDecimal("8000")))
        vm.useCustomer(customers.all.last().copy(isContractor = true))
        advanceUntilIdle()
        with(vm.uiState.value) {
            assertEquals("citra", selectedCustomer?.id)
            assertEquals(1, cartItems.size)
            assertEquals(0, BigDecimal("8000").compareTo(finalTotal))
            assertEquals("Pelanggan \"Citra\" dipakai di keranjang.", quickFeedbackMessage)
        }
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
            assertEquals("Dewi", customerList.items.first().name)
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

    @Test fun `ketuk Simpan dua kali hanya mengirim sekali`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.quickCreateCustomer("Anton", "0822", "Jl. Baru") }
        advanceUntilIdle()
        assertEquals(1, customers.attempts.size)
    }

    @Test fun `semua pelanggan toko besar bisa dimuat tanpa ganda dan tanpa terlewat`() = runTest(dispatcher) {
        customers.all.clear()
        (1..120).forEach { customers.all += customer("p$it", "Pelanggan %03d".format(it)) }
        val vm = openApp()
        assertEquals(50, vm.uiState.value.customerList.items.size)
        assertTrue(vm.uiState.value.customerList.hasMore)

        repeat(4) { vm.loadMoreCustomers(); advanceUntilIdle() }
        assertEquals((1..120).map { "p$it" }, vm.uiState.value.customerList.items.map { it.id })
        assertFalse(vm.uiState.value.customerList.hasMore)
    }

    @Test fun `halaman berikutnya yang gagal tidak menghapus yang sudah tampil dan bisa dicoba lagi`() = runTest(dispatcher) {
        customers.all.clear()
        (1..60).forEach { customers.all += customer("p$it", "Pelanggan %03d".format(it)) }
        val vm = openApp()
        customers.listFailure = RepositoryResult.Exception(IOException("putus"))
        vm.loadMoreCustomers()
        advanceUntilIdle()
        assertEquals(50, vm.uiState.value.customerList.items.size)
        assertTrue(vm.uiState.value.customerList.error != null)

        customers.listFailure = null
        vm.retryCustomers()
        advanceUntilIdle()
        assertEquals(60, vm.uiState.value.customerList.items.size)
        assertNull(vm.uiState.value.customerList.error)
    }

    @Test fun `jawaban pencarian lama yang datang terlambat dibuang`() = runTest(dispatcher) {
        val vm = openApp()
        customers.answerDelay = { search -> if (search == "Bud") 5_000L else 0L }
        vm.onCustomerSearchChanged("Bud")
        advanceTimeBy(1_000)
        vm.onCustomerSearchChanged("Citra")
        advanceUntilIdle()
        assertEquals(listOf("citra"), vm.uiState.value.customerList.items.map { it.id })
    }

    @Test fun `pelanggan yang belum terkirim tetap bisa dipilih dari daftar`() = runTest(dispatcher) {
        customers.unsent += customer("kunci-dewi", "Dewi").copy(isUnsent = true)
        customers.unsent += customer("kunci-budi", "Budi").copy(isUnsent = true)
        val vm = openApp()
        assertEquals(listOf("Dewi", "Budi", "Citra"), vm.uiState.value.customerList.items.map { it.name })
        assertTrue(vm.uiState.value.customerList.items.first().isUnsent)
    }

    @Test fun `pelanggan belum terkirim yang hanya bernama sama tidak disembunyikan`() = runTest(dispatcher) {
        customers.unsent += customer("kunci-budi", "Budi").copy(phone = null, isUnsent = true)
        customers.unsent += customer("kunci-citra", "Citra").copy(phone = "08-11", isUnsent = true)
        val vm = openApp()
        assertEquals(listOf("kunci-budi", "budi", "citra"), vm.uiState.value.customerList.items.map { it.id })
    }

    @Test fun `pelanggan pesanan yang belum pasti tidak bisa diganti`() = runTest(dispatcher) {
        val checkout = FakeCheckoutServer()
        val vm = openApp(checkout)
        vm.addProduct(posProduct("A"))
        checkout.failNextWith(IOException("Read timed out"))
        vm.prepareCheckout()
        runCurrent()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)

        vm.useCustomer(customers.all.first())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.errorEvent != null)
        vm.selectCustomer(customers.all.first())
        vm.onCustomerSearchChanged("Citra")
        vm.openQuickAddCustomer()
        vm.openCustomerPicker()
        vm.quickCreateCustomer("Dewi", "", "")
        advanceUntilIdle()

        with(vm.uiState.value) {
            assertNull(selectedCustomer)
            assertEquals("", customerSearchQuery)
            assertTrue(customerList.items.none { it.name == "Dewi" })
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
    var listFailure: RepositoryResult.Exception? = null
    var answerDelay: (String?) -> Long = { 0L }

    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        searches += search
        // Repositori sungguhan bisa menelan pembatalan, jadi jawabannya tetap datang.
        withContext(NonCancellable) { delay(answerDelay(search)) }
        listFailure?.let { return it }
        val found = all.filter { search == null || it.name.contains(search, ignoreCase = true) }
        val shown = found.drop((page - 1) * limit).take(limit)
        return RepositoryResult.Success(CustomerPage(shown, found.size.toLong(), page, limit, (found.size + limit - 1) / limit))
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
