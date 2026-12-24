package id.dagara.app.ui.produk.label

import android.app.Application
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.offline
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LabelProductSourceTest {
    private val kit = LabelTestKit(TestScope()).apply { products = LabelTestKit.many(450) }

    private suspend fun all() = kit.source.all()

    private fun LabelLoad<List<LabelProduct>>.ids() = (this as LabelLoad.Success).data.map { it.id }

    @Test
    fun `any number of active products loads completely, once each`() = runTest {
        for (count in listOf(1, 199, 200, 201, 450, 612)) {
            kit.products = LabelTestKit.many(count)
            kit.repository.pageCalls.clear()
            assertEquals(kit.products.map { it.id }, all().ids())
            assertEquals((count + 199) / 200, kit.repository.pageCalls.size)
            assertTrue(kit.repository.pageCalls.all { it.query.status == CatalogStatusFilter.ACTIVE })
        }
    }

    @Test
    fun `failure on a middle page is a failure, never a partial result`() = runTest {
        val serve = kit.repository.onPage
        kit.repository.onPage = { if (it.page == 2) offline() else serve(it) }
        assertTrue((all() as LabelLoad.Failure).isOffline)
        kit.repository.onPage = { if (it.page == 2) RepositoryResult.Error("FORBIDDEN", "x", httpStatus = 403) else serve(it) }
        assertEquals("Kamu tidak punya akses untuk mencetak label.", (all() as LabelLoad.Failure).message)
        kit.repository.onPage = { RepositoryResult.Error("RATE_LIMITED", "x", retryAfterSeconds = 90, httpStatus = 429) }
        assertEquals("Terlalu banyak permintaan. Tunggu 1 menit 30 detik, lalu coba lagi.", (all() as LabelLoad.Failure).message)
    }

    @Test
    fun `product added or swapped while loading restarts so nothing is doubled or skipped`() = runTest {
        val serve = kit.repository.onPage
        for (keepsTotal in listOf(false, true)) {
            kit.products = LabelTestKit.many(450)
            var changed = false
            kit.repository.onPage = {
                if (it.page == 2 && !changed) {
                    changed = true
                    kit.products = listOf(LabelTestKit.item("p0000")) + if (keepsTotal) kit.products.dropLast(1) else kit.products
                }
                serve(it)
            }
            val loaded = all().ids().toSet()
            assertEquals(kit.products.map { it.id }.toSet(), loaded)
        }
    }

    @Test
    fun `data that keeps changing ends as a clear failure`() = runTest {
        val serve = kit.repository.onPage
        kit.repository.onPage = {
            kit.products = listOf(LabelTestKit.item("baru-${kit.repository.pageCalls.size}")) + kit.products
            serve(it)
        }
        assertEquals("Data produk berubah saat dimuat. Coba lagi.", (all() as LabelLoad.Failure).message)
    }

    @Test
    fun `fresh data leaves out deleted and inactive products of a batch`() = runTest {
        kit.change("p0002") { it.copy(product = it.product.copy(isActive = false)) }
        val few = kit.source.fresh(setOf("p0001", "p0002", "hilang")) as LabelLoad.Success
        assertEquals(setOf("p0001"), few.data.products.keys)
        val many = kit.source.fresh((1..30).map { "p%04d".format(it) }.toSet()) as LabelLoad.Success
        assertEquals(29, many.data.products.size)
        assertFalse("p0002" in many.data.products)
        // Label satu produk nonaktif tetap boleh dicetak dari Detail produk.
        val single = kit.source.fresh(setOf("p0002")) as LabelLoad.Success
        assertEquals(setOf("p0002"), single.data.products.keys)
    }

    @Test
    fun `price is the general price after discount and saved data has no price`() = runTest {
        kit.changePrice("p0001", normal = 60_000, effective = 54_000)
        val product = (kit.source.one("p0001") as LabelLoad.Success).data
        assertEquals(LabelRetail(60_000, 54_000), product.retail)
        kit.saveDetail("p0001")
        assertNull(kit.source.savedOne("p0001")!!.retail)
    }
}
