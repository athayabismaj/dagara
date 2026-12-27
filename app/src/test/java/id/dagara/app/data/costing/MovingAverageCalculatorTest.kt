package id.dagara.app.data.costing

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class MovingAverageCalculatorTest {

    @Test
    fun calculateNewCogs_whenExistingStockZero_returnsIncomingPrice() {
        val newCogs = MovingAverageCalculator.calculateNewCogs(
            existingStock = BigDecimal.ZERO,
            existingCogs = BigDecimal.ZERO,
            incomingQuantity = BigDecimal("50"),
            incomingPrice = BigDecimal("25000")
        )
        assertEquals(BigDecimal("25000"), newCogs)
    }

    @Test
    fun calculateNewCogs_whenExistingStockNegative_returnsIncomingPrice() {
        val newCogs = MovingAverageCalculator.calculateNewCogs(
            existingStock = BigDecimal("-5"),
            existingCogs = BigDecimal("20000"),
            incomingQuantity = BigDecimal("20"),
            incomingPrice = BigDecimal("22000")
        )
        assertEquals(BigDecimal("22000"), newCogs)
    }

    @Test
    fun calculateNewCogs_whenIncomingQuantityZero_returnsExistingCogs() {
        val newCogs = MovingAverageCalculator.calculateNewCogs(
            existingStock = BigDecimal("100"),
            existingCogs = BigDecimal("15000"),
            incomingQuantity = BigDecimal.ZERO,
            incomingPrice = BigDecimal("20000")
        )
        assertEquals(BigDecimal("15000"), newCogs)
    }

    @Test
    fun calculateNewCogs_withPriceIncrease_calculatesCorrectWeightedAverage() {
        // Stok lama: 100 @ Rp 10.000 = Rp 1.000.000
        // Restok: 50 @ Rp 13.000 = Rp 650.000
        // Total: 150 unit = Rp 1.650.000 -> HPP baru = Rp 11.000
        val newCogs = MovingAverageCalculator.calculateNewCogs(
            existingStock = BigDecimal("100"),
            existingCogs = BigDecimal("10000"),
            incomingQuantity = BigDecimal("50"),
            incomingPrice = BigDecimal("13000")
        )
        assertEquals(BigDecimal("11000"), newCogs)
    }

    @Test
    fun calculateNewCogs_withPriceDecrease_calculatesCorrectWeightedAverage() {
        // Stok lama: 40 @ Rp 15.000 = Rp 600.000
        // Restok: 60 @ Rp 10.000 = Rp 600.000
        // Total: 100 unit = Rp 1.200.000 -> HPP baru = Rp 12.000
        val newCogs = MovingAverageCalculator.calculateNewCogs(
            existingStock = BigDecimal("40"),
            existingCogs = BigDecimal("15000"),
            incomingQuantity = BigDecimal("60"),
            incomingPrice = BigDecimal("10000")
        )
        assertEquals(BigDecimal("12000"), newCogs)
    }

    /** Contoh yang sama dengan test `CalculateMovingAverageCost` di dagara-be. */
    @Test
    fun calculateNewCogs_matchesServerExamples() {
        val examples = listOf(
            // stok lama, HPP lama, jumlah masuk, harga beli, HPP baru
            listOf("0", "0", "10", "1000", "1000"),
            listOf("10", "1000", "10", "1200", "1100"),
            listOf("0", "1100", "8", "1500", "1500"),
            listOf("20", "0", "100", "56000", "56000"),
            listOf("115", "56000", "5", "0", "56000"),
            listOf("0", "50000", "20", "0", "50000"),
            listOf("-8", "0", "10", "58000", "58000"),
            listOf("20", "0", "5", "0", "0"),
            listOf("20", "50000", "100", "56000", "55000"),
            listOf("1", "1000", "1", "1001", "1001"),
            listOf("2", "1000", "1", "1001", "1000"),
            listOf("1.50", "1000", "0.50", "1400", "1100"),
        )
        examples.forEach { row ->
            val (stock, cogs, qty, price, expected) = row.map(::BigDecimal)
            assertEquals(
                row.toString(),
                expected,
                MovingAverageCalculator.calculateNewCogs(stock, cogs, qty, price),
            )
        }
    }
}
