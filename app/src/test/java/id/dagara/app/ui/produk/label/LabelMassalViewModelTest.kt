package id.dagara.app.ui.produk.label

import android.app.Application
import id.dagara.app.data.printer.label.LabelJobStatus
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
class LabelMassalViewModelTest {
    private val scope = TestScope(StandardTestDispatcher())
    private val kit = LabelTestKit(scope.backgroundScope).apply { products = LabelTestKit.many(612) }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel() = LabelMassalViewModel(kit.source, { kit.flow(it) }, { kit.now }).also { runCurrent() }

    @Test
    fun `612 products with a failure in the middle print once each`() = scope.runTest {
        kit.printer.failAtLabel = 400
        val viewModel = viewModel()
        viewModel.selectAllFound()
        viewModel.arrange()
        viewModel.setSpecialCopies("p0002", 3)
        assertEquals(614, viewModel.state.value.totalLabels)
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        assertEquals(399, viewModel.printing.state.value.job!!.queue.sent)
        kit.printer.failAtLabel = null
        viewModel.printing.resume()
        runCurrent()
        val expected = kit.products.flatMap { item -> List(if (item.id == "p0002") 3 else 1) { item.product.sku } }
        assertEquals(expected, kit.printer.printed)
        assertEquals(LabelJobStatus.FINISHED, viewModel.printing.state.value.job!!.status)
    }

    @Test
    fun `selection survives searching and going back`() = scope.runTest {
        kit.products = listOf(LabelTestKit.item("semen", "SMN-1"), LabelTestKit.item("cat", "CAT-1"), LabelTestKit.item("cat2", "CAT-2"))
        val viewModel = viewModel()
        viewModel.toggle("semen")
        viewModel.search("cat")
        assertEquals(2, viewModel.state.value.found.size)
        viewModel.selectAllFound()
        assertEquals(3, viewModel.state.value.selected.size)
        viewModel.clearFound()
        assertEquals(listOf("semen"), viewModel.state.value.selected.map { it.id })
        viewModel.search("perekat smn")
        assertEquals("kategori dan SKU ikut dicari", listOf("semen"), viewModel.state.value.found.map { it.id })
        viewModel.arrange()
        viewModel.backToChoose()
        assertEquals(listOf("semen"), viewModel.state.value.selected.map { it.id })
    }

    @Test
    fun `removing the last product returns to choosing`() = scope.runTest {
        val viewModel = viewModel()
        viewModel.arrange()
        assertEquals("tanpa pilihan tidak bisa lanjut", LabelStep.CHOOSE, viewModel.state.value.step)
        viewModel.toggle("p0001")
        viewModel.arrange()
        assertEquals(LabelStep.ARRANGE, viewModel.state.value.step)
        viewModel.toggle("p0001")
        assertEquals(LabelStep.CHOOSE, viewModel.state.value.step)
    }

    @Test
    fun `special copies follow the general number again after being cleared`() = scope.runTest {
        val viewModel = viewModel()
        listOf("p0001", "p0002").forEach(viewModel::toggle)
        viewModel.setCopies(2)
        viewModel.setSpecialCopies("p0001", 500)
        assertEquals(99, viewModel.state.value.copiesOf("p0001"))
        viewModel.clearSpecialCopies("p0001")
        viewModel.setCopies(4)
        assertEquals(8, viewModel.state.value.totalLabels)
        viewModel.setSpecialCopies("p0002", 0)
        assertFalse(viewModel.state.value.canPrint)
    }

    @Test
    fun `failed load can be retried and shows no products`() = scope.runTest {
        kit.isOffline = true
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.error!!.startsWith("Dagara sedang gangguan"))
        kit.isOffline = false
        viewModel.load()
        runCurrent()
        assertNull(viewModel.state.value.error)
        assertEquals(612, viewModel.state.value.products.size)
    }

    @Test
    fun `product removed since loading leaves the list with its selection`() = scope.runTest {
        val viewModel = viewModel()
        listOf("p0001", "p0002").forEach(viewModel::toggle)
        viewModel.arrange()
        kit.products = kit.products.drop(1)
        kit.now += 10 * 60_000
        viewModel.print(LabelTarget.THERMAL)
        runCurrent()
        val question = viewModel.printing.state.value.question as LabelQuestion.Changed
        assertTrue(question.changes.products.single().isGone)
        viewModel.printing.answer(LabelAnswer.CONFIRM)
        runCurrent()
        assertEquals(listOf("SKU-p0002"), kit.printer.printed)
        assertEquals(listOf("p0002"), viewModel.state.value.selected.map { it.id })
    }
}
