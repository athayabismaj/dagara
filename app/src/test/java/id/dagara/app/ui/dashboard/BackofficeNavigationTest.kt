package id.dagara.app.ui.dashboard

import id.dagara.app.R
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.backofficeHeaderSubtitle
import id.dagara.app.ui.dashboard.admin.backofficeHeaderTitle
import id.dagara.app.ui.dashboard.admin.backofficeSection
import id.dagara.app.ui.dashboard.admin.isBackofficeRootDestination
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class BackofficeNavigationTest {
    @Test
    fun `phone keeps bottom navigation in portrait and landscape`() {
        assertEquals(BackofficeNavigationMode.BOTTOM_BAR, backofficeNavigationMode(411f, 914f))
        assertEquals(BackofficeNavigationMode.BOTTOM_BAR, backofficeNavigationMode(914f, 411f))
    }

    @Test
    fun `tablet uses rail or drawer according to available width`() {
        assertEquals(BackofficeNavigationMode.RAIL, backofficeNavigationMode(800f, 1280f))
        assertEquals(BackofficeNavigationMode.DRAWER, backofficeNavigationMode(1280f, 800f))
    }

    @Test
    fun `tablet navigation stays compact`() {
        assertEquals(76.dp, OwnerCompactSidebarWidth)
        assertEquals(204.dp, OwnerExpandedSidebarWidth)
    }

    @Test
    fun `owner sidebar can collapse and expand`() {
        val state = BackofficeSidebarState()
        assertEquals(false, state.isCollapsed)
        state.toggle()
        assertEquals(true, state.isCollapsed)
        state.toggle()
        assertEquals(false, state.isCollapsed)
    }

    @Test
    fun `navigation exposes exactly five daily work sections`() {
        assertEquals(
            listOf(R.string.nav_home, R.string.nav_transactions, R.string.nav_finance, R.string.nav_stock, R.string.nav_menu),
            visibleBackofficeSections("OWNER").map(BackofficeSection::labelRes)
        )
    }

    @Test
    fun `owner persona is explicit while non-owner receives no backoffice sections`() {
        assertEquals(listOf(BackofficeSection.HOME, BackofficeSection.TRANSACTIONS, BackofficeSection.FINANCE,
            BackofficeSection.STOCK, BackofficeSection.MENU), visibleBackofficeSections("OWNER"))
        assertEquals(emptyList<BackofficeSection>(), visibleBackofficeSections("ADMIN"))
        assertEquals(visibleBackofficeSections("OWNER"), visibleBackofficeSections(" owner "))
        assertEquals(emptyList<BackofficeSection>(), visibleBackofficeSections("KASIR"))
        assertEquals(false, isOwnerPersona("ADMIN"))
        assertEquals(false, isOwnerPersona("KASIR"))
    }

    @Test
    fun `technical destinations stay highlighted under their work section`() {
        assertEquals(BackofficeSection.TRANSACTIONS, AdminDestination.PurchaseHistory.backofficeSection())
        assertEquals(BackofficeSection.TRANSACTIONS, AdminDestination.IncomingGoodsForm.backofficeSection())
        assertEquals(BackofficeSection.FINANCE, AdminDestination.SupplierDebts.backofficeSection())
        assertEquals(BackofficeSection.FINANCE, AdminDestination.CashExpenses.backofficeSection())
        assertEquals(BackofficeSection.FINANCE, AdminDestination.Reports.backofficeSection("OWNER"))
        assertEquals(BackofficeSection.STOCK, AdminDestination.StockOpname.backofficeSection())
        assertEquals(BackofficeSection.STOCK, AdminDestination.ProductUnits.backofficeSection())
        assertEquals(BackofficeSection.MENU, AdminDestination.ExportData.backofficeSection("OWNER"))
        assertEquals(BackofficeSection.MENU, AdminDestination.Profile.backofficeSection("OWNER"))
        assertEquals(BackofficeSection.MENU, AdminDestination.Quotations.backofficeSection("OWNER"))
    }

    @Test
    fun `role labels use simple Indonesian terms`() {
        assertEquals("Pemilik", "owner".toBackofficeRoleLabel())
        assertEquals("Kasir", "cashier".toBackofficeRoleLabel())
    }

    @Test
    fun `only five navbar destinations are root pages without shell header`() {
        val roots = listOf(
            AdminDestination.Dashboard,
            AdminDestination.TransactionsHub,
            AdminDestination.FinanceHub,
            AdminDestination.StockHub,
            AdminDestination.MoreHub,
        )
        assertEquals(5, roots.count(AdminDestination::isBackofficeRootDestination))
        listOf(
            AdminDestination.Profile,
            AdminDestination.SalesTransactions,
            AdminDestination.Receivables,
            AdminDestination.Products,
        ).forEach { assertEquals(false, it.isBackofficeRootDestination()) }
    }

    @Test fun `all owner menu destinations share the menu section`() {
        listOf(
            AdminDestination.MoreHub, AdminDestination.Customers, AdminDestination.Suppliers,
            AdminDestination.SupplierForm,
            AdminDestination.UserManagement,
            AdminDestination.ExportData, AdminDestination.Settings, AdminDestination.SyncCenter,
            AdminDestination.OperationalAudit, AdminDestination.Profile,
        ).forEach { assertEquals(BackofficeSection.MENU, it.backofficeSection("OWNER")) }
    }

    @Test
    fun `header titles and subtitles adapt to owner pages`() {
        assertEquals("Dashboard", AdminDestination.Dashboard.backofficeHeaderTitle("OWNER"))
        assertEquals("Transaksi", AdminDestination.TransactionsHub.backofficeHeaderTitle("OWNER"))
        assertEquals("Keuangan", AdminDestination.FinanceHub.backofficeHeaderTitle("OWNER"))
        assertEquals("Stok", AdminDestination.StockHub.backofficeHeaderTitle("OWNER"))
        assertEquals("Menu", AdminDestination.MoreHub.backofficeHeaderTitle("OWNER"))
        assertEquals("", AdminDestination.Dashboard.backofficeHeaderSubtitle("OWNER"))
        assertEquals("Toko Maju", AdminDestination.SalesTransactions.backofficeHeaderSubtitle("OWNER", "Toko Maju"))
        assertEquals("", AdminDestination.Reports.backofficeHeaderSubtitle("OWNER"))
    }
}
