package id.dagara.app.ui.kasir.riwayat

import id.dagara.app.data.transactions.PhoneSale
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.ServerSales
import id.dagara.app.data.transactions.ServerSalesPager
import id.dagara.app.data.transactions.ServerSalesResult
import id.dagara.app.data.transactions.mergeSales
import id.dagara.app.ui.transaksi.SalesHistorySort
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lebih dari 200 nota, dimuat bertahap, tanpa ganda dan tanpa yang terlewat. */
class ServerSalesPagerTest {
    private val start = Instant.parse("2026-12-20T01:00:00Z")
    private val server = SalesServer().apply { repeat(230) { sell("%03d".format(it), start.plusSeconds(it * 60L)) } }
    private val pager = ServerSalesPager(server::page)

    private fun ServerSalesResult.sales(): ServerSales = (this as ServerSalesResult.Loaded).sales

    private suspend fun loadAll(afterEachPage: (Int) -> Unit = {}): ServerSales {
        var loaded = pager.first().sales()
        var pages = 1
        while (loaded.hasMore) {
            afterEachPage(pages++)
            loaded = pager.next().sales()
            assertEquals("ganda", loaded.sales.size, loaded.sales.distinctBy { it.id }.size)
        }
        return loaded
    }

    private fun assertComplete(loaded: ServerSales) =
        assertEquals(server.sales.sortedByDescending { it.createdAt }.map { it.id }, loaded.sales.map { it.id })

    @Test fun `semua halaman termuat sekali`() = runTest {
        assertComplete(loadAll())
        assertEquals(5, server.calls.size)
    }

    @Test fun `nota baru di tengah pemuatan ikut tampil dan tidak menggandakan yang lain`() = runTest {
        val loaded = loadAll { page -> server.sell("baru-$page", start.plusSeconds(100_000L + page)) }
        assertComplete(loaded)
        assertTrue(loaded.sales.count { it.id.startsWith("baru") } >= 3)
    }

    @Test fun `nota yang keluar dari saringan tidak membuat nota lain terlewat`() = runTest {
        val loaded = loadAll { page -> if (page == 2) server.sales.removeAll { it.id == "229" } }
        assertComplete(loaded)
        assertEquals(229, loaded.sales.size)
    }

    @Test fun `satu masuk dan satu keluar dikenali walau jumlahnya tetap`() = runTest {
        val loaded = loadAll { page ->
            if (page == 1) {
                server.sales.removeAll { it.id == "229" }
                server.sell("baru", start.plusSeconds(100_000), total = 25_000)
            }
        }
        assertComplete(loaded)
    }

    @Test fun `muat ulang mempertahankan banyaknya baris`() = runTest {
        pager.first(); pager.next(); pager.next()
        server.sell("baru", start.plusSeconds(100_000))
        val refreshed = pager.refresh().sales()
        assertEquals("baru", refreshed.sales.first().id)
        assertTrue(refreshed.sales.size >= 150)
        assertComplete(loadAllFrom())
    }

    private suspend fun loadAllFrom(): ServerSales {
        var loaded = pager.next().sales()
        while (loaded.hasMore) loaded = pager.next().sales()
        return loaded
    }

    @Test fun `halaman yang gagal bisa diulang tanpa kehilangan baris`() = runTest {
        pager.first()
        server.isDown = true
        assertTrue(pager.next() is ServerSalesResult.Failed)
        server.isDown = false
        assertEquals(100, pager.next().sales().sales.size)
    }

    @Test fun `daftar yang berubah terus tidak ditampilkan sebagai lengkap`() = runTest {
        pager.first(); pager.next()
        var added = 0
        server.beforeAnswer = { server.sell("terus-$added", start.plusSeconds(200_000L + added++)) }
        assertEquals(ServerSalesResult.KeepsChanging, pager.next())
    }

    @Test fun `nota di HP disisipkan menurut waktunya, dan nota yang sama tampil sekali`() {
        val rows = listOf(sale("c", start.plusSeconds(300)), sale("a", start.plusSeconds(100), number = "TRX-A-S1").copy(originalReceiptId = "TRX-A"))
        val phone = listOf(
            PhoneSale(2, sale("local:2", start.plusSeconds(200)), PhoneSaleState.NOT_SENT),
            PhoneSale(1, sale("local:1", start.plusSeconds(100), number = "TRX-A"), PhoneSaleState.JUST_SENT),
            PhoneSale(3, sale("local:3", start), PhoneSaleState.IN_REVIEW),
        )
        assertEquals(listOf("c", "local:2", "a", "local:3"), mergeSales(rows, phone, SalesHistorySort.TERBARU::isBefore).map { it.id })
    }

    @Test fun `urutan nominal dan nomor struk mengikuti server`() {
        val rows = listOf(sale("x", start, total = 90_000, number = "TRX-3"), sale("y", start, total = 10_000, number = "TRX-1"))
        val phone = listOf(PhoneSale(1, sale("local:1", start, total = 50_000, number = "TRX-2"), PhoneSaleState.NOT_SENT))
        assertEquals(listOf("x", "local:1", "y"), mergeSales(rows, phone, SalesHistorySort.NOMINAL_TERBESAR::isBefore).map { it.id })
        assertEquals(listOf("y", "local:1", "x"), mergeSales(rows.reversed(), phone, SalesHistorySort.NO_STRUK::isBefore).map { it.id })
    }
}
