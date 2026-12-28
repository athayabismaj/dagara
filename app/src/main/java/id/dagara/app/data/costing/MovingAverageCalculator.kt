package id.dagara.app.data.costing

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Utility dan kalkulator penetapan nilai persediaan menggunakan metode
 * Weighted Moving Average Cost (MAC / HPP Rata-rata Bergerak).
 *
 * Standar Akuntansi Persediaan (Inventory Valuation):
 * HPP Baru = ((Stok Lama * HPP Lama) + (Qty Masuk * Harga Beli Masuk)) / (Stok Lama + Qty Masuk)
 * Aturan server: HPP 0 berarti belum diisi, jadi stok tanpa HPP tidak ikut menarik rata-rata ke bawah.
 * - Stok lama <= 0 atau HPP lama 0: HPP baru = harga beli masuk.
 * - Harga beli masuk 0 (barang tanpa nilai): HPP lama tetap.
 */
object MovingAverageCalculator {

    /**
     * Menghitung HPP Rata-Rata Bergerak baru, dalam rupiah bulat seperti di server.
     */
    fun calculateNewCogs(
        existingStock: BigDecimal,
        existingCogs: BigDecimal,
        incomingQuantity: BigDecimal,
        incomingPrice: BigDecimal
    ): BigDecimal {
        if (incomingQuantity <= BigDecimal.ZERO) {
            return existingCogs.setScale(0, RoundingMode.HALF_UP)
        }

        if (incomingPrice <= BigDecimal.ZERO) {
            return existingCogs.setScale(0, RoundingMode.HALF_UP)
        }

        // Stok kosong atau negatif (terjual sebelum restok tercatat) dan stok yang HPP-nya belum diisi:
        // HPP baru sepenuhnya dari pembelian ini.
        if (existingStock <= BigDecimal.ZERO || existingCogs <= BigDecimal.ZERO) {
            return incomingPrice.setScale(0, RoundingMode.HALF_UP)
        }

        val existingValuation = existingStock.multiply(existingCogs)
        val incomingValuation = incomingQuantity.multiply(incomingPrice)
        val totalValuation = existingValuation.add(incomingValuation)
        val totalQuantity = existingStock.add(incomingQuantity)

        return totalValuation.divide(totalQuantity, 0, RoundingMode.HALF_UP)
    }
}
