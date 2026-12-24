package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeStockCatalogRepository
import id.dagara.app.ui.produk.shared.stockPage
import id.dagara.app.ui.produk.shared.testStockItem
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StockPickerViewModelTest {
    private var products = (1..120).map { testStockItem("p$it") }
    private val repository = FakeStockCatalogRepository().apply {
        onPage = { call ->
            val found = products.filter { it.name.contains(call.query.search) || it.sku.contains(call.query.search) }
            RepositoryResult.Success(stockPage(found, call.copy(query = call.query.copy(search = ""))))
        }
    }
    private val picked = mutableListOf<StockListItem>()
    private val viewModel = StockPickerViewModel(repository, picked::add)
    private val now get() = viewModel.state.value

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open() {
        viewModel.open("outlet-1")
        advanceUntilIdle()
    }

    @Test
    fun `every active product of the outlet can be reached`() = runTest {
        open()
        assertEquals("outlet-1", repository.pageCalls.single().query.outletId)
        repeat(3) {
            viewModel.loadMore()
            advanceUntilIdle()
        }
        assertEquals(120, now.items.map { it.productId }.toSet().size)
        assertFalse(now.hasMore)
        assertEquals("halaman keempat tidak diminta", 3, repository.pageCalls.size)
    }

    @Test
    fun `typing asks the server once and an old answer does not replace the new one`() = runTest {
        open()
        val late = CompletableDeferred<Unit>()
        val answer = repository.onPage
        repository.onPage = { call ->
            if (call.query.search == "p11") late.await()
            answer(call)
        }
        viewModel.editQuery("p1")
        viewModel.editQuery("p11")
        viewModel.submit()
        testScheduler.runCurrent()
        viewModel.editQuery("p120")
        advanceUntilIdle()
        late.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("", "p11", "p120"), repository.pageCalls.map { it.query.search })
        assertEquals(listOf("p120"), now.items.map { it.productId })
    }

    @Test
    fun `a scanned code picks only the exact SKU`() = runTest {
        open()
        viewModel.editQuery("SKU-p1")
        viewModel.submit()
        advanceUntilIdle()
        assertEquals(listOf("p1"), picked.map { it.productId })
        assertFalse(now.isOpen)
    }

    @Test
    fun `an unknown code is named and nothing is picked`() = runTest {
        open()
        viewModel.editQuery("899123")
        viewModel.submit()
        advanceUntilIdle()
        assertEquals("899123", now.unknownCode)
        assertTrue(picked.isEmpty())
        viewModel.editQuery("p7")
        assertEquals(null, now.unknownCode)
    }

    @Test
    fun `a failed next page keeps the list and can be repeated`() = runTest {
        open()
        val answer = repository.onPage
        repository.onPage = { RepositoryResult.Exception(java.io.IOException("putus")) }
        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(now.isFailed)
        assertEquals(50, now.items.size)
        repository.onPage = answer
        viewModel.loadMore()
        advanceUntilIdle()
        assertFalse(now.isFailed)
        assertEquals(100, now.items.size)
    }
}
