package id.dagara.app.navigation

import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.produk.detail.DetailProdukAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductRouteTest {
    @Test
    fun `product list route adds the restock filter only when requested`() {
        assertEquals("admin/products", AppRoute.Products.createRoute())
        assertEquals("admin/products?stok=restok", AppRoute.Products.createRoute(restockOnly = true))
        assertEquals("admin/products?stok={stok}", AppRoute.Products.routePattern)
    }

    @Test
    fun `filtered product list keeps the PRODUCTS guard and rejects cashiers`() {
        listOf(AppRoute.Products.createRoute(restockOnly = true), AppRoute.Products.routePattern).forEach { route ->
            assertEquals(AppCapability.PRODUCTS, AppRouteAccessPolicy.requiredCapability(route))
            assertTrue(AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse(AppRouteAccessPolicy.isAllowed(route, "kasir"))
        }
        assertEquals(
            backofficeRouteTitle(AppRoute.Products.route, "OWNER"),
            backofficeRouteTitle(AppRoute.Products.createRoute(restockOnly = true), "OWNER"),
        )
    }

    @Test
    fun `per product pages keep the guard of the page they come from and reject cashiers`() {
        val stockCard = AppRoute.ProductStockCard.createRoute("p/1")
        val priceEdit = AppRoute.ProductPriceEdit.createRoute("p/1")
        assertEquals(AppCapability.STOCK, AppRouteAccessPolicy.requiredCapability(stockCard))
        assertEquals(AppCapability.MANAGE_INVENTORY, AppRouteAccessPolicy.requiredCapability(priceEdit))
        listOf(
            stockCard,
            priceEdit,
            AppRoute.ProductStockCard.route,
            AppRoute.ProductPriceEdit.route,
        ).forEach { route ->
            assertTrue(route, AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse(route, AppRouteAccessPolicy.isAllowed(route, "KASIR"))
        }
    }

    @Test
    fun `detail actions follow the same permissions as the pages they open`() {
        val owner = SessionUser(name = "O", role = "OWNER", isActive = true)
        assertEquals(DetailProdukAccess(canSeeCost = true, canManage = true, canOpenStockCard = true), owner.detailProdukAccess())
        val reader = owner.copy(role = "ADMIN", capabilities = setOf(AppCapability.PRODUCTS.serverCapabilities.first()))
        val access = reader.detailProdukAccess()
        assertFalse(access.canSeeCost)
        assertEquals(AppRouteAccessPolicy.isAllowed(AppRoute.PriceManagement.route, reader), access.canManage)
        assertEquals(AppRouteAccessPolicy.isAllowed(AppRoute.StockReport.route, reader), access.canOpenStockCard)
    }
}
