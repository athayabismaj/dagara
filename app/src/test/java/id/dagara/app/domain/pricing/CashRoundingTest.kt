package id.dagara.app.domain.pricing

import id.dagara.app.domain.pricing.CashRoundingRule.DOWN
import id.dagara.app.domain.pricing.CashRoundingRule.NEAREST
import id.dagara.app.domain.pricing.CashRoundingRule.UP
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

/** Total yang akan dibulatkan menjadi Rp 0 ditagih nilai aslinya; selain itu pembulatan tunai tidak berubah. */
class CashRoundingTest {

    @Test
    fun `pembulatan 500 di semua arah`() {
        val expected = mapOf(
            NEAREST to listOf(200L to 200L, 249L to 249L, 250L to 500L, 499L to 500L, 500L to 500L),
            DOWN to listOf(200L to 200L, 249L to 249L, 250L to 250L, 499L to 499L, 500L to 500L),
            UP to listOf(200L to 500L, 249L to 500L, 250L to 500L, 499L to 500L, 500L to 500L),
        )
        assertRounding(500, expected)
    }

    @Test
    fun `pembulatan 1000 di semua arah`() {
        val expected = mapOf(
            NEAREST to listOf(400L to 400L, 500L to 1_000L),
            DOWN to listOf(400L to 400L, 500L to 500L),
            UP to listOf(400L to 1_000L, 500L to 1_000L),
        )
        assertRounding(1_000, expected)
    }

    @Test
    fun `total di atas satu kelipatan tetap dibulatkan seperti biasa`() {
        assertRounding(500, mapOf(NEAREST to listOf(749L to 500L, 750L to 1_000L), DOWN to listOf(999L to 500L), UP to listOf(501L to 1_000L)))
        assertRounding(100, mapOf(NEAREST to listOf(49L to 49L, 50L to 100L, 149L to 100L), DOWN to listOf(99L to 99L)))
    }

    @Test
    fun `total Rp 0 tetap Rp 0`() {
        CashRoundingRule.entries.forEach { assertEquals(0L to 0L, round(0, 500, it)) }
    }

    @Test
    fun `nota Rp 200 tunai ditagih Rp 200 tanpa baris pembulatan`() {
        val product = ProductSnapshot("p", "Paku", "u", "biji", priceRetail = 200)
        val result = PricingEngine.calculate(
            CalculateInput(
                paymentType = PaymentType.PAID,
                hasCashPayment = true,
                settings = PricingSettings(cashRoundingUnit = 500, cashRoundingRule = NEAREST),
                products = mapOf("p" to product),
                items = listOf(ItemInput("p", quantity = BigDecimal.ONE)),
            ),
        )
        assertEquals(listOf(200L, 0L, 200L), listOf(result.totalBeforeRounding, result.roundingAmount, result.total))
    }

    private fun assertRounding(unit: Long, expected: Map<CashRoundingRule, List<Pair<Long, Long>>>) {
        expected.forEach { (rule, cases) ->
            cases.forEach { (before, total) ->
                assertEquals("Rp $before, kelipatan $unit, $rule", (total - before) to total, round(before, unit, rule))
            }
        }
    }

    private fun round(total: Long, unit: Long, rule: CashRoundingRule) =
        PricingEngine.computeCashRounding(total, PaymentType.PAID, hasCashPayment = true, unit = unit, rule = rule)
}
