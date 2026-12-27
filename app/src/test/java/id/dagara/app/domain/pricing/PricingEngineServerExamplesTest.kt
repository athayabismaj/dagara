package id.dagara.app.domain.pricing

import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 600 keranjang acak yang jawabannya dihitung oleh kode harga server (Go). Aplikasi harus menjawab sama persis:
 * harga satuan, diskon, pajak, pembulatan tunai, total, dan sidik diskon. Selisih Rp 1 saja membuat nota offline
 * ditolak server. Bila test ini gagal, yang dibetulkan [PricingEngine], bukan contohnya; cara membuat ulang contoh
 * setelah rumus server berubah ada di `resources/harga/pembuat-contoh.go.txt`.
 */
class PricingEngineServerExamplesTest {

    private val examples = File(checkNotNull(javaClass.getResource("/harga/contoh-acak.txt")).toURI()).readLines()

    @Test
    fun `hitungan aplikasi sama dengan server untuk semua contoh`() {
        val different = examples.mapIndexedNotNull { index, line ->
            val (input, server) = line.split(" => ")
            val app = answer(Fields(input).cart())
            "Baris ${index + 1}: server $server, aplikasi $app".takeIf { app != server }
        }
        assertEquals(different.take(5).joinToString("\n"), 0, different.size)
    }

    @Test
    fun `contohnya mencakup bagian yang mudah berbeda`() {
        assertEquals(600, examples.size)
        val inputs = examples.map { Fields(it.substringBefore(" => ")).cart() }
        val totals = examples.map { it.substringAfter(" => ").split("#") }.filter { it.size > 1 }
        assertTrue(CashRoundingRule.entries.all { rule -> inputs.any { it.settings.cashRoundingRule == rule } })
        assertTrue(TaxMode.entries.all { mode -> inputs.any { it.settings.taxEnabled && it.settings.taxMode == mode } })
        assertTrue(inputs.any { it.transactionDiscount != null } && inputs.any { cart -> cart.items.any { it.unitId != null } })
        assertTrue("Ada total yang dibulatkan", totals.count { it[3] != "0" } > 50)
        assertTrue("Ada total kecil yang tidak dibulatkan menjadi Rp 0", inputs.zip(examples).count { (cart, line) -> cart.keepsSmallTotal(line) } > 3)
    }

    private fun CalculateInput.keepsSmallTotal(line: String): Boolean {
        val answer = line.substringAfter(" => ").split("#")
        if (answer.size == 1 || paymentType != PaymentType.PAID || !hasCashPayment) return false
        return answer[4].toLong() in 1 until settings.cashRoundingUnit
    }

    private fun answer(cart: CalculateInput): String = try {
        val result = PricingEngine.calculate(cart)
        val lines = result.items.joinToString(";") { "${it.unitPrice}/${it.grossAmount}/${it.discountAmount}/${it.subtotal}" }
        listOf(
            lines, result.taxableBase, result.taxAmount, result.roundingAmount, result.total,
            result.approvalRequired, result.discountFingerprint,
        ).joinToString("#")
    } catch (_: PricingException) {
        "DITOLAK"
    }

    /** Urutan kolomnya mengikuti `pembuat-contoh.go.txt`. */
    private class Fields(line: String) {
        private val values = line.split(" ").iterator()

        private fun text() = values.next()
        private fun flag() = text().toBooleanStrict()
        private fun rupiah() = text().toLong()
        private fun number() = BigDecimal(text())

        fun cart(): CalculateInput {
            val taxEnabled = flag()
            val taxRate = number()
            val taxMode = TaxMode.valueOf(text())
            val settings = PricingSettings(
                cashierDiscountLimitPct = number(),
                taxEnabled = taxEnabled,
                taxRate = taxRate,
                taxMode = taxMode,
                cashRoundingUnit = rupiah(),
                cashRoundingRule = CashRoundingRule.valueOf(text()),
            )
            val contractor = flag()
            val paymentType = PaymentType.valueOf(text())
            val cash = flag()
            val lines = List(text().toInt()) { line() }
            return CalculateInput(
                isContractor = contractor,
                paymentType = paymentType,
                hasCashPayment = cash,
                settings = settings,
                products = lines.associate { (product, _) -> product.id to product },
                items = lines.map { (_, item) -> item },
                transactionDiscount = discount()?.let { (type, value) -> DiscountInput(type, value) },
            )
        }

        private fun line(): Pair<ProductSnapshot, ItemInput> {
            val id = text()
            val baseUnit = text()
            val secondUnit = text()
            val factor = number()
            val retail = rupiah()
            val contractor = rupiah()
            val catalog = discount()
            val tiers = List(text().toInt()) { ProductPriceTier(number(), rupiah()) }
            val product = ProductSnapshot(
                id, "b", baseUnit, "u", secondUnit, "", factor, retail, contractor, catalog?.first, catalog?.second, tiers,
            )
            val quantity = number()
            val inSecondUnit = flag()
            val manual = discount()?.let { (type, value) -> DiscountInput(type, value) }
            return product to ItemInput(id, secondUnit.takeIf { inSecondUnit }, quantity, manual)
        }

        private fun discount(): Pair<DiscountType, BigDecimal>? {
            val type = text()
            val value = number()
            return if (type == "-") null else DiscountType.valueOf(type) to value
        }
    }
}
