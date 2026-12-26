package id.dagara.app.ui.kasir.berhasil

import id.dagara.app.data.model.CashTransactionDetail
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PembayaranBerhasilViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var receipt: SaleReceipt? = SaleReceipt(sampleReceiptDetail(), isUnsent = false)
    private var loads = 0
    private var prints = 0
    private var printer: suspend (CashTransactionDetail) -> PrintOutcome = { PrintOutcome.Printed }
    private val viewModel by lazy {
        PembayaranBerhasilViewModel({ loads++; receipt }) { detail -> prints++; printer(detail) }
    }
    private val state get() = viewModel.uiState.value

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `membuka lembar tidak mencetak apa pun`() = runTest(dispatcher) {
        viewModel.show(soldCash)
        advanceUntilIdle()
        assertNotNull(state.receipt)
        assertEquals(0 to PrintStatus.Idle, prints to state.print)
    }

    @Test fun `dua ketukan cetak hanya mencetak sekali`() = runTest(dispatcher) {
        val busy = CompletableDeferred<PrintOutcome>()
        printer = { busy.await() }
        viewModel.show(soldCash)
        advanceUntilIdle()
        repeat(2) { viewModel.print() }
        advanceUntilIdle()
        assertEquals(1 to PrintStatus.Printing, prints to state.print)
        busy.complete(PrintOutcome.Printed)
        advanceUntilIdle()
        assertEquals(PrintStatus.Printed, state.print)
    }

    @Test fun `layar diputar tidak menghapus hasil cetak dan tidak memuat ulang nota yang sudah lengkap`() = runTest(dispatcher) {
        printer = { throw IOException("putus") }
        viewModel.show(soldCash)
        advanceUntilIdle()
        viewModel.print()
        advanceUntilIdle()
        viewModel.show(soldCash)
        advanceUntilIdle()
        assertEquals(PrintStatus.Failed("Printer tidak menjawab."), state.print)
        assertEquals(1, loads)
    }

    @Test fun `hasil cetak nota lama tidak muncul di penjualan berikutnya`() = runTest(dispatcher) {
        val busy = CompletableDeferred<PrintOutcome>()
        printer = { busy.await() }
        viewModel.show(soldCash)
        advanceUntilIdle()
        viewModel.print()
        advanceUntilIdle()
        viewModel.show(soldCash.copy(orderId = "2"))
        busy.complete(PrintOutcome.Failed("Kertas habis."))
        advanceUntilIdle()
        assertEquals("2" to PrintStatus.Idle, state.orderId to state.print)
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

    @Test fun `printer bawaan Android membuka dialognya sekali`() = runTest(dispatcher) {
        printer = { PrintOutcome.NeedsAndroidDialog }
        viewModel.show(soldCash)
        advanceUntilIdle()
        viewModel.print()
        advanceUntilIdle()
        assertNotNull(state.androidPrint)
        viewModel.onAndroidPrintOpened()
        assertNull(state.androidPrint)
        assertEquals(PrintStatus.Idle, state.print)
    }
}
