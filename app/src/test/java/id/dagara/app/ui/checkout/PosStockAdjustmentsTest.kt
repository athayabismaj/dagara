package id.dagara.app.ui.checkout

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class PosStockAdjustmentsTest {
    private val sak = CartItem("semen", "Semen", BigDecimal("60000"), 5, cartItemId = "semen")
    private val palet = sak.copy(cartItemId = "semen__sec", quantity = BigDecimal.ONE, isSecondaryUnit = true, secondaryUnitFactor = BigDecimal("40"))

    @Test
    fun `sold base qty sums base and secondary lines per product`() {
        assertEquals(0, BigDecimal("45").compareTo(soldBaseQuantities(listOf(sak, palet)).getValue("semen")))
    }

    @Test
    fun `stock is deducted and may go negative when the server had more than the phone knew`() {
        val products = listOf(
            Product("semen", "Semen", BigDecimal("60000"), stockQty = BigDecimal("44")),
            Product("pasir", "Pasir", BigDecimal("1000"), stockQty = BigDecimal("3")),
        )
        val after = products.withSoldStockDeducted(soldBaseQuantities(listOf(sak, palet)))
        assertEquals(0, BigDecimal("-1").compareTo(after[0].stockQty))
        assertEquals(0, BigDecimal("3").compareTo(after[1].stockQty))
    }

    @Test
    fun `list read from the phone catalog is not deducted twice`() {
        val state = CheckoutUiState(products = listOf(Product("semen", "Semen", BigDecimal("60000"), stockQty = BigDecimal("44"))))
        assertEquals(0, BigDecimal("39").compareTo(state.productsAfterSaleOf(listOf(sak)).single().stockQty))
        val local = state.copy(catalog = PosCatalogUiState(isLocal = true))
        assertEquals(0, BigDecimal("44").compareTo(local.productsAfterSaleOf(listOf(sak)).single().stockQty))
    }
}
