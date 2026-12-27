package id.dagara.app.ui.kasir.pelanggan

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PelangganViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeCustomerList()
    private val sales = FakeSales()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(saved: SavedStateHandle = SavedStateHandle()) =
        PelangganViewModel(server, sales, { LocalDate.of(2026, 12, 27) }, saved).also { it.onResume(); advanceUntilIdle() }

    private val PelangganViewModel.names get() = state.value.list.items.map(Customer::name)

    @Test fun `120 pelanggan termuat semua, hanya yang aktif`() = runTest(dispatcher) {
        server.all = (1..120).map { customerRow("p$it", "Pelanggan %03d".format(it)) }
        val vm = open()
        repeat(4) { vm.loadMore(); advanceUntilIdle() }
        assertEquals(120, vm.state.value.list.items.size)
        assertFalse(vm.state.value.list.hasMore)
        assertEquals(setOf<String?>("ACTIVE"), server.statuses.toSet())
    }

    @Test fun `yang belum terkirim di atas, lalu berganti data server tanpa tampil dua kali`() = runTest(dispatcher) {
        server.all = listOf(customerRow("budi", "Budi", phone = "0811"))
        server.unsent = listOf(customerRow("kunci", "Dewi", phone = "0822").copy(isUnsent = true, outstandingAmount = null))
        val vm = open()
        assertEquals(listOf("Dewi", "Budi"), vm.names)

        server.unsent = emptyList()
        server.all = server.all + customerRow("srv-dewi", "Dewi", phone = "0822")
        vm.onResume()
        advanceUntilIdle()
        assertEquals(listOf("budi", "srv-dewi"), vm.state.value.list.items.map { it.id })
    }

    @Test fun `saat offline waktu data di HP ditulis`() = runTest(dispatcher) {
        val savedAt = LocalDateTime.of(2026, 12, 27, 10, 32).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        server.savedAtMillis = savedAt
        val vm = open()
        assertEquals("Tidak tersambung. Data per 10.32.", vm.state.value.list.note)
        server.savedAtMillis = null
        vm.onResume()
        advanceUntilIdle()
        assertNull(vm.state.value.list.note)
    }

    @Test fun `gagal memuat menawarkan coba lagi`() = runTest(dispatcher) {
        server.failure = RepositoryResult.Exception(IOException("putus"))
        val vm = open()
        assertTrue(vm.state.value.list.error!!.contains("Tidak tersambung"))
        server.failure = null
        vm.retry()
        advanceUntilIdle()
        assertEquals(listOf("Budi"), vm.names)
    }

    @Test fun `rincian meminta tiga belanja terakhir pelanggan itu saja`() = runTest(dispatcher) {
        val vm = open()
        vm.openDetail(server.all.first())
        assertEquals(BelanjaTerakhir.Loading, vm.state.value.detail?.sales ?: BelanjaTerakhir.Loading)
        advanceUntilIdle()
        assertEquals(listOf(Triple(1, 3, "budi")), sales.asked)
        assertEquals(listOf("INV-1"), (vm.state.value.detail!!.sales as BelanjaTerakhir.Loaded).sales.map { it.receiptId })
    }

    @Test fun `belanja yang gagal dimuat tidak menutup rincian dan bisa dicoba lagi`() = runTest(dispatcher) {
        sales.failure = RepositoryResult.Exception(IOException("putus"))
        val vm = open()
        vm.openDetail(server.all.first())
        advanceUntilIdle()
        assertTrue((vm.state.value.detail!!.sales as BelanjaTerakhir.Failed).message.contains("Butuh internet"))

        sales.failure = null
        vm.loadSales()
        advanceUntilIdle()
        assertTrue(vm.state.value.detail!!.sales is BelanjaTerakhir.Loaded)
    }

    @Test fun `belanja pelanggan yang belum terkirim tidak ditanyakan ke server`() = runTest(dispatcher) {
        val vm = open()
        vm.openDetail(customerRow("kunci", "Dewi").copy(isUnsent = true))
        advanceUntilIdle()
        assertEquals(BelanjaTerakhir.NotSentYet, vm.state.value.detail?.sales)
        assertTrue(sales.asked.isEmpty())
    }

    @Test fun `jawaban belanja pelanggan sebelumnya tidak masuk ke rincian yang baru`() = runTest(dispatcher) {
        val vm = open()
        vm.openDetail(server.all.first())
        vm.openDetail(customerRow("kunci", "Dewi").copy(isUnsent = true))
        advanceUntilIdle()
        assertEquals(BelanjaTerakhir.NotSentYet, vm.state.value.detail?.sales)
    }

    @Test fun `pelanggan baru disimpan sekali sebagai pelanggan biasa dan langsung terlihat`() = runTest(dispatcher) {
        val vm = open()
        vm.openForm()
        repeat(2) { vm.save(" Dewi ", "0822", " ") }
        advanceUntilIdle()
        val sent = server.created.single()
        assertEquals("Dewi" to null, sent.name to sent.address)
        assertFalse(sent.isContractor)
        assertEquals(BigDecimal.ZERO, sent.creditLimit)
        assertEquals("Dewi", vm.names.first())
        assertFalse(vm.state.value.isAdding)
        assertEquals("Pelanggan \"Dewi\" disimpan.", vm.state.value.message)
    }

    @Test fun `akun tanpa izin melihat sebabnya dan isiannya tetap terbuka`() = runTest(dispatcher) {
        server.createFailure = RepositoryResult.Error("FORBIDDEN", "Akses ditolak", httpStatus = 403)
        val vm = open()
        vm.openForm()
        vm.save("Dewi", "", "")
        advanceUntilIdle()
        assertTrue(vm.state.value.isAdding)
        assertEquals("Akun ini tidak punya izin menambah pelanggan.", vm.state.value.saveError)
    }

    @Test fun `lembar tambah dan kata cari masih ada setelah aplikasi dibuka lagi`() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        open(saved).run { onQueryChanged("Bud"); openForm() }
        advanceUntilIdle()
        val reopened = open(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        assertTrue(reopened.state.value.isAdding)
        assertEquals("Bud", reopened.state.value.query)
        assertEquals("Bud", server.searches.last())
    }
}

internal fun customerRow(id: String, name: String, phone: String? = null, debt: String = "0", isContractor: Boolean = false) = Customer(
    id = id, name = name, phone = phone, address = null, isContractor = isContractor, creditLimit = BigDecimal.ZERO, paymentTermDays = 0,
    isActive = true, createdAt = "", updatedAt = "", outstandingAmount = BigDecimal(debt),
)

internal fun saleRow(id: String, receipt: String, status: String = "PAID", total: String = "125000") = CashTransaction(
    id = id, receiptId = receipt, sessionId = "", customerId = "budi", customerName = "Budi", paymentMethods = listOf("CASH"), type = "SALE",
    status = status, total = BigDecimal(total), paidAmount = BigDecimal(total), createdAt = "2026-12-26T14:32:00+07:00",
)

private class FakeCustomerList : CustomerRepository by unusedProxy<CustomerRepository>() {
    var all = listOf(customerRow("budi", "Budi"))
    var unsent = emptyList<Customer>()
    var savedAtMillis: Long? = null
    var failure: RepositoryResult.Exception? = null
    var createFailure: RepositoryResult.Error? = null
    val created = mutableListOf<CustomerCommand>()
    val searches = mutableListOf<String?>()
    val statuses = mutableListOf<String?>()

    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        failure?.let { return it }
        searches += search
        statuses += status
        val pages = (all.size + limit - 1) / limit
        return RepositoryResult.Success(CustomerPage(all.drop((page - 1) * limit).take(limit), all.size.toLong(), page, limit, pages, savedAtMillis))
    }

    override suspend fun getUnsentCustomers(search: String?) = unsent

    override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> {
        createFailure?.let { return it }
        created += command
        return RepositoryResult.Success(customerRow("baru", command.name, command.phone))
    }
}

private class FakeSales : CashReconciliationRepository by unusedProxy<CashReconciliationRepository>() {
    val asked = mutableListOf<Triple<Int, Int, String?>>()
    var failure: RepositoryResult.Exception? = null

    override suspend fun getTransactions(
        page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?,
        paymentMethod: String?, status: String?, startDate: String?, endDate: String?,
    ): RepositoryResult<CashTransactionPage> {
        asked += Triple(page, limit, customerId)
        failure?.let { return it }
        return RepositoryResult.Success(CashTransactionPage(listOf(saleRow("t1", "INV-1")), 1, page, limit, 1))
    }
}
