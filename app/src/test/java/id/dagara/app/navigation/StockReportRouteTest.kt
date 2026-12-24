package id.dagara.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StockReportRouteTest {

    @Test
    fun `create route adds low stock filter only when requested`() {
        assertEquals("admin/reports/stock", AppRoute.StockReport.createRoute())
        assertEquals("admin/reports/stock?lowStock=true", AppRoute.StockReport.createRoute(lowStockOnly = true))
        assertEquals("admin/reports/stock?lowStock={lowStock}", AppRoute.StockReport.routePattern)
    }

    @Test
    fun `mutation and form routes carry the outlet`() {
        assertEquals("admin/products/stock-card/p%2F1", AppRoute.ProductStockCard.createRoute("p/1"))
        assertEquals("admin/products/stock-card/p1?outletId=o1", AppRoute.ProductStockCard.createRoute("p1", "o1"))
        assertEquals("admin/stock-opname/form", AppRoute.StockOpnameForm.createRoute())
        assertEquals("admin/stock-opname/form?outletId=o1", AppRoute.StockOpnameForm.createRoute(outletId = "o1"))
        assertEquals("admin/stock-opname/form?productId=p1&outletId=o1", AppRoute.StockOpnameForm.createRoute("p1", "o1"))
        listOf(
            AppRoute.ProductStockCard.createRoute("p1", "o1"),
            AppRoute.ProductStockCard.route,
            AppRoute.StockOpnameForm.createRoute("p1", "o1"),
            AppRoute.StockOpnameForm.route,
            AppRoute.StockOpname.route,
        ).forEach { route ->
            assertTrue(route, AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse(route, AppRouteAccessPolicy.isAllowed(route, "KASIR"))
        }
    }

    @Test
    fun `filtered stock card keeps the same STOCK capability guard`() {
        val filtered = AppRoute.StockReport.createRoute(lowStockOnly = true)
        assertEquals(AppCapability.STOCK, AppRouteAccessPolicy.requiredCapability(filtered))
        assertEquals(AppCapability.STOCK, AppRouteAccessPolicy.requiredCapability(AppRoute.StockReport.routePattern))
        assertTrue(AppRouteAccessPolicy.isAllowed(filtered, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(filtered, "kasir"))
        assertEquals("Stok", backofficeRouteTitle(filtered, "OWNER"))
    }
}
