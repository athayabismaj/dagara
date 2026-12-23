package id.dagara.app.ui.produk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProdukModelsTest {

    @Test
    fun `menu has two groups and five rows with design text and icons`() {
        val groups = buildProdukMenuGroups()
        assertEquals(listOf("Katalog", "Kontrol stok"), groups.map { it.title })
        val rows = groups.flatMap { it.rows }
        assertEquals(
            listOf(
                "Daftar produk" to "Cari, tambah, dan ubah produk",
                "Harga & margin" to "Atur harga jual, modal, dan untung",
                "Kategori & satuan" to "Atur kelompok dan satuan produk",
                "Kartu stok" to "Lihat sisa dan riwayat stok",
                "Sesuaikan stok" to "Catat opname, koreksi, dan retur",
            ),
            rows.map { it.title to it.subtitle },
        )
        assertEquals(
            listOf(
                ProdukIcons.Package,
                ProdukIcons.PriceTag,
                ProdukIcons.Folder,
                ProdukIcons.Clipboard,
                ProdukIcons.Sliders,
            ),
            rows.map { it.icon },
        )
        assertEquals(
            listOf(
                ProdukActionId.PRODUCTS,
                ProdukActionId.PRICES,
                ProdukActionId.CATEGORIES_AND_UNITS,
                ProdukActionId.STOCK_CARD,
                ProdukActionId.ADJUST_STOCK,
            ),
            rows.map { it.id },
        )
        // Keterangan tanpa angka dan paling panjang sekitar 34 huruf (spesifikasi).
        rows.forEach { row ->
            assertFalse(row.subtitle.any(Char::isDigit))
            assertTrue(row.subtitle.length <= 34)
        }
    }

    @Test
    fun `restock box opens filtered list only when something is below minimum`() {
        assertEquals(ProdukActionId.PRODUCTS_RESTOCK, restockBoxTarget(7))
        assertEquals(ProdukActionId.PRODUCTS, restockBoxTarget(0))
        assertEquals(ProdukActionId.PRODUCTS, restockBoxTarget(null))
    }

    @Test
    fun `captions follow design for loaded, zero, loading, failed, and never loaded states`() {
        val loaded = sampleProdukUiState().summary
        assertEquals("Dari 60 produk di katalog", activeCaption(loaded))
        assertEquals("Di bawah stok minimum", restockCaption(loaded))
        assertEquals("Semua stok aman", restockCaption(loaded.copy(restockCount = 0)))
        assertFalse(loaded.copy(loading = true).showSkeleton)

        val loading = ProdukSummaryState()
        assertTrue(loading.showSkeleton)
        assertEquals("Memuat…", activeCaption(loading))
        assertEquals("Memuat…", restockCaption(loading))

        val failed = ProdukSummaryState(loading = false, error = "Gagal")
        assertEquals("Gagal dimuat", activeCaption(failed))
        assertEquals("Gagal dimuat", restockCaption(failed))

        val never = ProdukSummaryState(loading = false, neverLoaded = true)
        assertEquals("Belum pernah dimuat", activeCaption(never))
        assertEquals("Belum pernah dimuat", restockCaption(never))
    }

    @Test
    fun `screen reader description reads label, count, and caption`() {
        assertEquals(
            "Perlu restok, 6 produk, di bawah stok minimum",
            summaryCellDescription("Perlu restok", 6, "Di bawah stok minimum"),
        )
        assertEquals("Produk aktif, memuat…", summaryCellDescription("Produk aktif", null, "Memuat…"))
    }
}
