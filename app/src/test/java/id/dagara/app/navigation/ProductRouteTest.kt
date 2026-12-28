package id.dagara.app.navigation

import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.dashboard.admin.AdminDestination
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
        listOf(AppRoute.Products.createRoute(restockOnly = true), AppRoute.Products.routePattern, AppRoute.ProductLabels.route).forEach { route ->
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
            AppRoute.PriceManagement.route,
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
        assertEquals(
            DetailProdukAccess(canSeeCost = true, canManage = true, canOpenStockCard = true, canRecordPurchase = true),
            owner.detailProdukAccess(),
        )
        val reader = owner.copy(role = "ADMIN", capabilities = setOf(AppCapability.PRODUCTS.serverCapabilities.first()))
        val access = reader.detailProdukAccess()
        assertFalse(access.canSeeCost)
        assertEquals(AppRouteAccessPolicy.isAllowed(AppRoute.PriceManagement.route, reader), access.canManage)
        assertEquals(AppRouteAccessPolicy.isAllowed(AppRoute.StockReport.route, reader), access.canOpenStockCard)
        assertEquals(AppRouteAccessPolicy.isAllowed(AppRoute.IncomingGoodsForm.route, reader), access.canRecordPurchase)
    }

    @Test
    fun `restock notification opens the filtered list only after sign in and PIN`() {
        assertEquals("admin/products?stok=restok", AdminDestination.ProductsRestock.adminRouteOrNull("OWNER"))
        assertEquals(AppRoute.CashierPos.route, AdminDestination.ProductsRestock.adminRouteOrNull("KASIR"))

        val owner = SessionUser(name = "O", role = "OWNER", isActive = true)
        assertFalse(isReadyForNotificationTarget(AppRoute.Dashboard.route, null))
        assertFalse(isReadyForNotificationTarget(AppRoute.Login.route, owner))
        assertFalse(isReadyForNotificationTarget(AppRoute.Pin.route, owner))
        assertFalse(isReadyForNotificationTarget(AppRoute.ForceChangePassword.route, owner.copy(mustChangePassword = true)))
        assertFalse(isReadyForNotificationTarget(null, owner))
        assertTrue(isReadyForNotificationTarget(AppRoute.Dashboard.route, owner))
        assertTrue(isReadyForNotificationTarget(AppRoute.AddProduct.route, owner))
    }
}
