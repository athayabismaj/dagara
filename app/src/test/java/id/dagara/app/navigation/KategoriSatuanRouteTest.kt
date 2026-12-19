package id.dagara.app.navigation

import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KategoriSatuanRouteTest {

    @Test
    fun `one tabbed route with optional tab argument`() {
        assertEquals("admin/products/kategori-satuan", AppRoute.KategoriSatuan.route)
        assertEquals("admin/products/kategori-satuan?tab={tab}", AppRoute.KategoriSatuan.routePattern)
        assertEquals("admin/products/kategori-satuan?tab=kategori", AppRoute.KategoriSatuan.kategoriRoute)
        assertEquals("admin/products/kategori-satuan?tab=satuan", AppRoute.KategoriSatuan.satuanRoute)
    }

    @Test
    fun `tab argument maps to the matching tab and absence means remembered tab`() {
        assertEquals(KategoriSatuanTab.KATEGORI, KategoriSatuanTab.fromKey("kategori"))
        assertEquals(KategoriSatuanTab.SATUAN, KategoriSatuanTab.fromKey("satuan"))
        assertNull(KategoriSatuanTab.fromKey(null))
        assertNull(KategoriSatuanTab.fromKey("lain"))
    }

    @Test
    fun `links from other screens open the matching tab`() {
        assertEquals(AppRoute.KategoriSatuan.kategoriRoute, AdminDestination.ProductCategories.adminRouteOrNull("OWNER"))
        assertEquals(AppRoute.KategoriSatuan.satuanRoute, AdminDestination.ProductUnits.adminRouteOrNull("OWNER"))
    }

    @Test
    fun `every form of the route keeps the MANAGE_INVENTORY guard`() {
        listOf(
            AppRoute.KategoriSatuan.route,
            AppRoute.KategoriSatuan.routePattern,
            AppRoute.KategoriSatuan.kategoriRoute,
            AppRoute.KategoriSatuan.satuanRoute,
        ).forEach { route ->
            assertEquals(route, AppCapability.MANAGE_INVENTORY, AppRouteAccessPolicy.requiredCapability(route))
            assertTrue(route, AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse(route, AppRouteAccessPolicy.isAllowed(route, "kasir"))
        }
    }

    @Test
    fun `page title resolves for the tabbed route`() {
        assertEquals(
            backofficeRouteTitle(AppRoute.KategoriSatuan.kategoriRoute, "OWNER"),
            backofficeRouteTitle(AppRoute.KategoriSatuan.routePattern, "OWNER"),
        )
    }
}
