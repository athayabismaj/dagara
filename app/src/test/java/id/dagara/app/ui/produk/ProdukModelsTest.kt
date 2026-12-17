package id.dagara.app.ui.produk

import id.dagara.app.data.model.ProductStock
import java.math.BigDecimal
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
    fun `kategori dan satuan sheet leads to existing category and unit pages`() {
        val rows = buildKategoriSatuanRows()
        assertEquals(listOf("Kategori", "Satuan"), rows.map { it.title })
        assertEquals(listOf(ProdukActionId.CATEGORIES, ProdukActionId.UNITS), rows.map { it.id })
    }

    @Test
    fun `restock cell opens filtered stock card only when something is below minimum`() {
        assertEquals(ProdukActionId.STOCK_CARD_BELOW_MIN, restockCellTarget(6))
        assertEquals(ProdukActionId.STOCK_CARD, restockCellTarget(0))
        assertEquals(ProdukActionId.STOCK_CARD, restockCellTarget(null))
    }

    @Test
    fun `captions follow design for loaded, zero, loading, and failed states`() {
        val loaded = sampleProdukUiState()
        assertEquals("Di katalog", activeCaption(loaded))
        assertEquals("Di bawah stok minimum", restockCaption(loaded))
        assertEquals("Semua di atas minimum", restockCaption(loaded.copy(lowStockCount = 0)))

        val loading = ProdukUiState(loading = true)
        assertTrue(loading.summaryLoading)
        assertEquals("Memuat…", activeCaption(loading))
        assertEquals("Memuat…", restockCaption(loading))

        val refreshing = loaded.copy(loading = true)
        assertFalse(refreshing.summaryLoading)

        val failed = ProdukUiState(loading = false, error = "Gagal")
        assertEquals("Gagal dimuat", activeCaption(failed))
        assertEquals("Gagal dimuat", restockCaption(failed))
    }

    @Test
    fun `screen reader description reads label, count, and caption`() {
        assertEquals(
            "Perlu restok, 6 produk, di bawah stok minimum",
            summaryCellDescription("Perlu restok", 6, "Di bawah stok minimum"),
        )
        assertEquals("Produk aktif, memuat…", summaryCellDescription("Produk aktif", null, "Memuat…"))
    }

    @Test
    fun `below minimum count uses active products at or under minimum stock`() {
        val products = listOf(
            stock("a", qty = "4", min = "5", active = true),
            stock("b", qty = "5", min = "5", active = true),
            stock("c", qty = "9", min = "5", active = true),
            stock("d", qty = "1", min = "5", active = false),
        )
        assertEquals(2, countBelowMinimum(products))
    }

    private fun stock(id: String, qty: String, min: String, active: Boolean) = ProductStock(
        productId = id,
        sku = "SKU-$id",
        productName = "Produk $id",
        categoryName = "Material",
        unitName = "pcs",
        quantity = BigDecimal(qty),
        minStock = BigDecimal(min),
        priceBuy = BigDecimal.ZERO,
        priceRetail = BigDecimal.ONE,
        priceContractor = BigDecimal.ONE,
        discount = BigDecimal.ZERO,
        isActive = active,
    )
}
