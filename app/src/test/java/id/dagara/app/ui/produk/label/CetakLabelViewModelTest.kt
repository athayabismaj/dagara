package id.dagara.app.ui.produk.label

import android.app.Application
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.offline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CetakLabelViewModelTest {
    private val scope = TestScope(StandardTestDispatcher())
    private val kit = LabelTestKit(scope.backgroundScope).apply { products = listOf(LabelTestKit.item("a", 60_000, 54_000)) }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel() = CetakLabelViewModel("a", kit.source, { kit.flow(it) }, { kit.now }).also {
        it.open()
        runCurrent()
    }

    @Test
    fun `label shows the price paid, the old price, and the unit`() = scope.runTest {
        val state = viewModel().state.value
        assertEquals(54_000L, state.preview!!.amount)
        assertEquals(60_000L, state.preview!!.originalAmount)
        assertEquals("sak", state.preview!!.unitName)
        assertEquals("Toko Demo · Pusat", state.data!!.store.name)
        assertTrue(state.canPrint)
    }

    @Test
    fun `offline only allows barcode and sku from saved data`() = scope.runTest {
        kit.saveDetail("a")
        kit.isOffline = true
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.isOffline)
        assertNull(viewModel.state.value.preview!!.amount)
        viewModel.setWithPrice(true)
        assertFalse(viewModel.state.value.withPrice)
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        assertEquals(listOf("SKU-a"), kit.printer.printed)
    }

    @Test
    fun `offline without saved data and deleted product are explained`() = scope.runTest {
        kit.isOffline = true
        val viewModel = viewModel()
        assertEquals("Tidak tersambung ke internet. Periksa internet, lalu coba lagi.", viewModel.state.value.error)
        kit.isOffline = false
        kit.products = emptyList()
        viewModel.load()
        runCurrent()
        assertEquals("Produk ini sudah dihapus.", viewModel.state.value.error)
    }

    @Test
    fun `copies stay between 1 and 999 and an empty field cannot print`() = scope.runTest {
        val viewModel = viewModel()
        viewModel.setCopies(5_000)
        assertEquals(999, viewModel.state.value.copies)
        viewModel.setCopies(0)
        assertFalse(viewModel.state.value.canPrint)
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        assertTrue(kit.printer.printed.isEmpty())
    }

    @Test
    fun `reopening loads the price again`() = scope.runTest {
        val viewModel = viewModel()
        viewModel.setCopies(7)
        viewModel.open()
        assertEquals("lembar yang masih terbuka tidak direset", 7, viewModel.state.value.copies)
        viewModel.close()
        kit.changePrice("a", 70_000)
        viewModel.open()
        runCurrent()
        assertEquals(70_000L, viewModel.state.value.preview!!.amount)
        assertEquals(1, viewModel.state.value.copies)
    }

    @Test
    fun `connection lost while refreshing keeps the label on screen`() = scope.runTest {
        val viewModel = viewModel()
        kit.repository.onDetail = { offline() }
        kit.now += 10 * 60_000
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        assertTrue(kit.printer.printed.isEmpty())
        assertTrue(viewModel.printing.state.value.message!!.startsWith("Label harga butuh internet"))
        kit.repository.onDetail = { RepositoryResult.Error("INTERNAL_ERROR", "Gangguan server.", httpStatus = 400) }
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        assertEquals("Gangguan server.", viewModel.printing.state.value.message)
    }
}
