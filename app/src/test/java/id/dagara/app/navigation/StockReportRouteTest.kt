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
    fun `filtered stock card keeps the same STOCK capability guard`() {
        val filtered = AppRoute.StockReport.createRoute(lowStockOnly = true)
        assertEquals(AppCapability.STOCK, AppRouteAccessPolicy.requiredCapability(filtered))
        assertEquals(AppCapability.STOCK, AppRouteAccessPolicy.requiredCapability(AppRoute.StockReport.routePattern))
        assertTrue(AppRouteAccessPolicy.isAllowed(filtered, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(filtered, "kasir"))
        assertEquals("Kartu stok", backofficeRouteTitle(filtered, "OWNER"))
    }
}
