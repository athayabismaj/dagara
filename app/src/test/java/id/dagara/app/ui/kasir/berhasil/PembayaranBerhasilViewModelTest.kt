package id.dagara.app.ui.kasir.berhasil

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.ui.checkout.CompletedSale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PembayaranBerhasilViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var receipt: SaleReceipt? = SaleReceipt(sampleReceiptDetail(), isUnsent = false)
    private var loads = 0
    private val printer = object : SalePrints {
        override val prints = MutableStateFlow<Map<String, SalePrint>>(emptyMap())
        val done = mutableListOf<String>()
        override fun watch(sale: CompletedSale) { done += "lihat ${sale.orderId}" }
        override fun print(sale: CompletedSale, detail: CashTransactionDetail) { done += "cetak ${sale.orderId}" }
        override fun onAndroidPrintOpened(orderId: String) { done += "android $orderId" }
    }
    private val viewModel by lazy { PembayaranBerhasilViewModel({ loads++; receipt }, printer) }
    private val state get() = viewModel.uiState.value

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `membuka lembar dan memutar layar tidak mencetak apa pun`() = runTest(dispatcher) {
        repeat(3) { viewModel.show(soldCash) }
        advanceUntilIdle()
        assertNotNull(state.receipt)
        assertEquals(listOf("lihat 1"), printer.done)
        viewModel.print()
        viewModel.onAndroidPrintOpened()
        assertEquals(listOf("lihat 1", "cetak 1", "android 1"), printer.done)
    }

    @Test fun `belum ada isi struk, belum ada yang bisa dicetak`() = runTest(dispatcher) {
        receipt = null
        viewModel.show(soldCash)
        advanceUntilIdle()
        viewModel.print()
        assertEquals(listOf("lihat 1"), printer.done)
    }

    @Test fun `hasil cetak yang tampil milik penjualan ini, juga bila sudah selesai sebelum lembarnya tampil`() = runTest(dispatcher) {
        val failed = SalePrint(PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED))
        printer.prints.value = mapOf("1" to failed)
        viewModel.show(soldCash)
        advanceUntilIdle()
        viewModel.show(soldCash)
        advanceUntilIdle()
        assertEquals(failed to 1, state.print to loads)

        viewModel.show(soldCash.copy(orderId = "2"))
        printer.prints.value = mapOf("1" to SalePrint(PrintStatus.Printed, wasSent = true))
        advanceUntilIdle()
        assertEquals("2" to SalePrint(), state.orderId to state.print)
    }

    @Test fun `nota offline dimuat lagi setelah terkirim, dan gagal memuat tidak menghapus yang sudah ada`() = runTest(dispatcher) {
        receipt = SaleReceipt(sampleReceiptDetail(), isUnsent = true)
        viewModel.show(soldCash)
        advanceUntilIdle()
        receipt = null
        viewModel.show(soldCash)
        advanceUntilIdle()
        assertEquals(true, state.receipt?.isUnsent)
        receipt = SaleReceipt(sampleReceiptDetail(), isUnsent = false)
        viewModel.show(soldCash)
        advanceUntilIdle()
        assertEquals(false, state.receipt?.isUnsent)
        assertEquals(3, loads)
    }
}
