package id.dagara.app.ui.produk.mutasi

import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationQuery
import id.dagara.app.ui.produk.shared.MutationCall
import id.dagara.app.ui.produk.shared.mutationPage
import id.dagara.app.ui.produk.shared.testMutation
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MutasiStokModelsTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val today = LocalDate.of(2026, 12, 24)

    private fun state(card: StockMutationPage? = null, canSeeValue: Boolean = true, avgCost: Long? = 80_000) =
        MutasiStokUiState(
            period = MutasiPeriod.thisMonth(today),
            today = today,
            zone = jakarta,
            canSeeValue = canSeeValue,
            product = testProduct("p1"),
            stock = testStock().copy(stockValue = 3_200_000, avgCost = avgCost),
            card = card,
        )

    private fun card(reconciled: Boolean) =
        mutationPage(listOf(testMutation(1, change = "40", balance = "40")), MutationCall(StockMutationQuery("p1"), 1, 50), reconciled)

    @Test
    fun `every server type has an Indonesian name`() {
        val labels = mapOf(
            "SALE" to "Penjualan",
            "VOID" to "Pembatalan penjualan",
            "REFUND" to "Refund",
            "PURCHASE" to "Barang masuk",
            "PURCHASE_VOID" to "Pembatalan pembelian",
            "OPNAME" to "Opname",
            "CORRECTION" to "Koreksi",
            "DAMAGE" to "Rusak atau retur",
            "OPENING_BALANCE" to "Saldo awal",
            "COST_ADJUSTMENT" to "Koreksi harga beli",
            "LEGACY_IMPORT" to "Data lama",
        )
        labels.forEach { (type, label) -> assertEquals(label, mutationLabel(type)) }
        assertEquals("Perubahan stok", mutationLabel("JENIS_BARU"))
    }

    @Test
    fun `quantities keep decimals and sign`() {
        assertEquals("+10 lembar", mutationChangeText(testMutation(1, "PURCHASE", "10"), "lembar"))
        assertEquals("−2,5 m", mutationChangeText(testMutation(1, "SALE", "-2.500"), "m"))
    }

    @Test
    fun `zero change is explained per type`() {
        fun text(type: String) = mutationChangeText(testMutation(1, type, "0"), "sak")
        assertEquals("Stok tetap", text("COST_ADJUSTMENT"))
        assertEquals("Sesuai", text("OPNAME"))
        assertEquals("Tidak ditarik", text("PURCHASE_VOID"))
        assertEquals("Tidak berubah", text("SALE"))
    }

    @Test
    fun `caption uses the business clock`() {
        val mutation = testMutation(7, occurredAt = "2026-12-20T17:30:00Z")
        assertEquals("00.30 · TRX-7", mutationCaption(mutation, jakarta))
        assertEquals(LocalDate.of(2026, 12, 21), mutationTime(mutation.occurredAt, jakarta)?.toLocalDate())
        assertEquals("Tanpa nomor", mutationCaption(testMutation(1, occurredAt = "?", document = null), jakarta))
    }

    @Test
    fun `cost and value are only for the owner`() {
        val format = { amount: Long -> "Rp $amount" }
        assertEquals("Harga beli (HPP) Rp 80000 per sak", unitCostText(state(), format))
        assertEquals("Harga beli (HPP) belum diisi", unitCostText(state(avgCost = 0), format))
        assertNull(unitCostText(state(canSeeValue = false), format))
        assertEquals("Minimum 10 sak · nilai Rp 3,2 jt", stockNote(state()))
        assertEquals("Minimum 10 sak", stockNote(state(canSeeValue = false)))
    }

    @Test
    fun `ledger check tells when the books differ`() {
        val matched = ledgerCheck(state(card(reconciled = true)))!!
        assertTrue(matched.isMatched)
        val different = ledgerCheck(state(card(reconciled = false)))!!
        assertFalse(different.isMatched)
        assertTrue(different.text, "41 sak" in different.text)
    }

    @Test
    fun `details show stock before and after, without unknown rows`() {
        val details = mutationDetails(
            testMutation(5, "DAMAGE", "-2", "18", notes = "Pecah", createdBy = "Budi", document = "ADJ-1"),
            "sak",
            jakarta,
        ).toMap()
        assertEquals("20 sak", details["Stok sebelum"])
        assertEquals("−2 sak", details["Perubahan"])
        assertEquals("18 sak", details["Stok sesudah"])
        assertEquals("Budi", details["Oleh"])
        assertEquals("Pecah", details["Catatan"])
        assertFalse("Catatan" in mutationDetails(testMutation(1), "sak", jakarta).toMap())
    }
}
