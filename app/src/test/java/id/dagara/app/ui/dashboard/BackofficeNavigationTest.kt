package id.dagara.app.ui.dashboard

import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.backofficeHeaderSubtitle
import id.dagara.app.ui.dashboard.admin.backofficeHeaderTitle
import id.dagara.app.ui.dashboard.admin.backofficeSection
import id.dagara.app.ui.dashboard.admin.isBackofficeRootDestination
import org.junit.Assert.assertEquals
import org.junit.Test

class BackofficeNavigationTest {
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
    fun `owner persona is explicit`() {
        assertEquals(true, isOwnerPersona(" Owner "))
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
    fun `only four navbar destinations are root pages without shell header`() {
        val roots = listOf(
            AdminDestination.Dashboard,
            AdminDestination.TransactionsHub,
            AdminDestination.FinanceHub,
            AdminDestination.StockHub,
        )
        assertEquals(4, roots.count(AdminDestination::isBackofficeRootDestination))
        listOf(
            AdminDestination.MoreHub,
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
        assertEquals("Produk", AdminDestination.StockHub.backofficeHeaderTitle("OWNER"))
        assertEquals("Menu", AdminDestination.MoreHub.backofficeHeaderTitle("OWNER"))
        assertEquals("", AdminDestination.Dashboard.backofficeHeaderSubtitle("OWNER"))
        assertEquals("Toko Maju", AdminDestination.SalesTransactions.backofficeHeaderSubtitle("OWNER", "Toko Maju"))
        assertEquals("", AdminDestination.Reports.backofficeHeaderSubtitle("OWNER"))
    }
}
