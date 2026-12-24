package id.dagara.app.ui.produk.stok

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListSummary
import id.dagara.app.data.model.StockOpnameResult
import id.dagara.app.data.model.StockOpnameStatus
import id.dagara.app.data.model.StockOpnameSummary
import id.dagara.app.ui.produk.shared.RowStatus
import id.dagara.app.ui.produk.shared.RowTone
import id.dagara.app.ui.produk.shared.testStockItem
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StokModelsTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val summary = StockListSummary(
        totalCount = 1_204,
        restockCount = 9,
        lowCount = 7,
        outCount = 2,
        stockValue = 283_100_000,
        opname = StockOpnameSummary(38, 3, shortageValue = 420_000, surplusValue = 1_500_000),
    )

    private fun state(tab: StokTab = StokTab.KARTU, owner: Boolean = true) =
        StokUiState(tab = tab, canSeeValue = owner, summary = summary)

    @Test
    fun `stock value and restock shortcut come from the summary`() {
        val text = stokSummary(state())!!
        assertEquals("Nilai stok", text.title)
        assertEquals("Rp 283,1 jt", text.value)
        assertEquals("1.204 produk aktif", text.note)
        assertEquals(StokShortcut("Perlu restok", "7 menipis · 2 habis", 9), text.shortcut)
        assertNull(stokSummary(StokUiState()))
    }

    @Test
    fun `no value anywhere without permission`() {
        val stock = stokSummary(state(owner = false))!!
        assertEquals("Jumlah produk", stock.title)
        assertEquals("1.204", stock.value)
        val opname = stokSummary(state(StokTab.OPNAME, owner = false))!!
        assertFalse("Rp" in opname.shortcut!!.description)
        assertEquals("Minimum 10 sak", stokCaption(testStockItem("p1"), StokTab.KARTU, canSeeValue = false, today = today))
    }

    @Test
    fun `summary says when it only covers a filter or search`() {
        val filtered = state().copy(filter = StokFilter(condition = StockCondition.RESTOCK))
        assertEquals("Hasil filter, dari harga beli", stokSummary(filtered)!!.caption)
        assertNull(stokSummary(filtered)!!.shortcut)
        val search = state().copy(appliedSearch = "semen", filter = StokFilter(status = CatalogStatusFilter.INACTIVE))
        assertEquals("Hasil pencarian, dari harga beli", stokSummary(search)!!.caption)
        assertEquals("1.204 produk nonaktif", stokSummary(search)!!.note)
    }

    @Test
    fun `opname summary counts this month`() {
        val text = stokSummary(state(StokTab.OPNAME))!!
        assertEquals("38", text.value)
        assertEquals("dari 1.204", text.unit)
        assertEquals("Kurang Rp 420.000 · lebih Rp 1,5 jt", text.shortcut!!.description)
    }

    @Test
    fun `stock rows show minimum, value, and condition`() {
        val item = testStockItem("p1", minStock = "2.5", status = CatalogStockStatus.LOW)
        assertEquals("Minimum 2,5 sak · nilai Rp 3,2 jt", stokCaption(item, StokTab.KARTU, true, today))
        assertEquals(RowStatus("Menipis", RowTone.WARNING), stokStatus(item, StokTab.KARTU))
        assertEquals(RowStatus("Nonaktif"), stokStatus(item.copy(isActive = false), StokTab.KARTU))
    }

    @Test
    fun `opname rows show the count and the frozen difference`() {
        fun row(status: StockOpnameStatus, difference: String?, counted: String? = "38", date: LocalDate? = LocalDate.of(2026, 12, 3)) =
            testStockItem(
                "p1",
                opname = StockOpnameResult(status, date, counted?.let(::BigDecimal), difference?.let(::BigDecimal)),
            )

        val short = row(StockOpnameStatus.DIFFERENCE, "-2")
        assertEquals(RowStatus("Kurang 2 sak", RowTone.DANGER), stokStatus(short, StokTab.OPNAME))
        assertEquals("Fisik 38 sak · dihitung 3 Des", stokCaption(short, StokTab.OPNAME, true, today))
        assertEquals(RowStatus("Lebih 1,5 sak", RowTone.WARNING), stokStatus(row(StockOpnameStatus.DIFFERENCE, "1.500"), StokTab.OPNAME))
        assertEquals(RowStatus("Sesuai"), stokStatus(row(StockOpnameStatus.MATCHED, "0"), StokTab.OPNAME))

        val lastMonth = row(StockOpnameStatus.UNCOUNTED, null, null, LocalDate.of(2025, 11, 3))
        assertEquals(RowStatus("Belum dihitung"), stokStatus(lastMonth, StokTab.OPNAME))
        assertEquals("Terakhir dihitung 3 Nov 2025", stokCaption(lastMonth, StokTab.OPNAME, true, today))
        assertEquals("SKU-p1 · belum pernah dihitung", stokCaption(testStockItem("p1"), StokTab.OPNAME, true, today))
    }
}
