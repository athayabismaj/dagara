package com.tbterminal.app.ui.products

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.model.ProductDetail
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.remote.v1.StockLevelCashierDto
import com.tbterminal.app.data.repository.v1.toProductStock
import com.tbterminal.app.ui.dashboard.owner.OwnerDetailProdukRoute
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class CashierNoHppDisplayTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cashierStockDtoHasNullAvgCostAndZeroEffectiveAvgCost() {
        val dto = StockLevelCashierDto(
            productId = "p-1",
            sku = "PRD-001",
            productName = "Semen 50kg",
            categoryName = "Material",
            baseUnitId = "u-1",
            baseUnitName = "Sak",
            baseUnitSymbol = "sak",
            priceRetail = 72000L,
            priceContractor = 70000L,
            quantity = BigDecimal("10"),
            minStock = BigDecimal("2"),
            isActive = true,
            outletId = "out-1",
            version = 1L,
            lowStock = false,
        )
        val stock: ProductStock = dto.toProductStock(local = null)
        assertNull(stock.avgCost)
        assertFalse(stock.hasHpp)
        assertNull(stock.effectiveAvgCost)
    }

    @Test
    fun productDetailHidesHppAndNeverDisplaysRp0WhenEffectiveAvgCostIsNull() {
        val cashierStock = ProductStock(
            productId = "p-1",
            sku = "PRD-001",
            productName = "Paku Beton",
            categoryName = "Material",
            unitName = "kg",
            quantity = BigDecimal("20"),
            minStock = BigDecimal("5"),
            priceBuy = BigDecimal.ZERO,
            priceRetail = BigDecimal("25000"),
            priceContractor = BigDecimal("23000"),
            discount = BigDecimal.ZERO,
            isActive = true,
            avgCost = null,
        )
        val detail = ProductDetail(
            product = Product(
                id = "p-1",
                categoryId = "cat-1",
                baseUnitId = "u-1",
                sku = "PRD-001",
                name = "Paku Beton",
                priceBuy = BigDecimal.ZERO,
                priceRetail = BigDecimal("25000"),
                priceContractor = BigDecimal("23000"),
                discount = BigDecimal.ZERO,
                minStock = BigDecimal("5"),
                isActive = true,
            ),
            stock = cashierStock,
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukRoute(
                    uiState = ProductDetailUiState(detail = detail, isLoading = false),
                    thermalPrinterManager = null,
                    onBack = {},
                    onRetry = {},
                    onEditProductClick = {},
                    onStockClick = {},
                    onDashboardClick = {},
                )
            }
        }

        composeRule.onAllNodesWithText("HPP", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Harga beli", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Rp 0", substring = true).assertCountEquals(0)
    }
}
