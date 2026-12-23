package id.dagara.app.ui.produk.daftar

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.CatalogPageCall
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelProductLoaderTest {
    private val repository = FakeProductCatalogRepository()
    private var server: List<ProductCatalogItem> = (1..450).map { testItem("p%04d".format(it)) }

    private fun serve(call: CatalogPageCall) = RepositoryResult.Success(
        ProductCatalogPage(
            items = server.drop((call.page - 1) * call.limit).take(call.limit),
            total = server.size.toLong(),
            page = call.page,
            totalPages = (server.size + call.limit - 1) / call.limit,
        ),
    )

    private suspend fun load() = LabelProductLoader(repository).loadAll { _, _ -> }

    @Test
    fun `450 active products load once each across pages`() = runTest {
        repository.onPage = { serve(it) }
        val result = load() as LabelProductResult.Success
        assertEquals(server.map { it.id }, result.products.map { it.productId })
        assertEquals(listOf(1, 2, 3), repository.pageCalls.map { it.page })
        assertTrue(repository.pageCalls.all { it.query.status == CatalogStatusFilter.ACTIVE })
    }

    @Test
    fun `exactly 200 products need a single page`() = runTest {
        server = server.take(200)
        repository.onPage = { serve(it) }
        assertEquals(200, (load() as LabelProductResult.Success).products.size)
        assertEquals(1, repository.pageCalls.size)
    }

    @Test
    fun `failure on a middle page is a failure, never a partial result`() = runTest {
        repository.onPage = { if (it.page == 2) offline() else serve(it) }
        val network = load() as LabelProductResult.Failure
        assertTrue(network.message.contains("Belum ada label yang dicetak"))

        repository.onPage = { if (it.page == 2) RepositoryResult.Error("INTERNAL_ERROR", "Gangguan server.") else serve(it) }
        val server = load() as LabelProductResult.Failure
        assertTrue(server.message.startsWith("Gangguan server."))
    }

    @Test
    fun `product added while loading restarts so nothing is doubled or skipped`() = runTest {
        var changed = false
        repository.onPage = {
            if (it.page == 2 && !changed) {
                changed = true
                server = listOf(testItem("p0000")) + server
            }
            serve(it)
        }
        val result = load() as LabelProductResult.Success
        assertEquals(server.map { it.id }, result.products.map { it.productId })
    }

    @Test
    fun `swap with the same total is detected by the number of distinct products`() = runTest {
        var swapped = false
        repository.onPage = {
            if (it.page == 2 && !swapped) {
                swapped = true
                // Satu produk masuk di depan, satu keluar di belakang: total tetap 450.
                server = listOf(testItem("p0000")) + server.dropLast(1)
            }
            serve(it)
        }
        val result = load() as LabelProductResult.Success
        assertEquals(server.map { it.id }.toSet(), result.products.map { it.productId }.toSet())
    }

    @Test
    fun `data that keeps changing ends as a clear failure`() = runTest {
        repository.onPage = {
            server = listOf(testItem("baru-${repository.pageCalls.size}")) + server
            serve(it)
        }
        val result = load() as LabelProductResult.Failure
        assertEquals("Data produk berubah saat dimuat. Coba lagi.", result.message)
    }

    @Test
    fun `no active products is explained`() = runTest {
        server = emptyList()
        repository.onPage = { serve(it) }
        assertEquals("Belum ada produk aktif untuk dicetak labelnya.", (load() as LabelProductResult.Failure).message)
    }
}
