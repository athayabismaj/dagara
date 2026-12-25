package id.dagara.app.navigation

import id.dagara.app.R
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.toCashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import org.junit.Assert.*
import org.junit.Test

class BackofficeNavigationFlowTest {
    @Test fun ownerHasFourPrimaryRootsAndChildPagesPopWithoutMenuParent() {
        listOf(
            AppRoute.Dashboard,
            AppRoute.BackofficeTransactions,
            AppRoute.BackofficeFinance,
            AppRoute.BackofficeStock,
        ).forEach {
            assertTrue(isBackofficePrimaryRoute(it.route, "OWNER"))
        }
        assertFalse(isBackofficePrimaryRoute(AppRoute.BackofficeMore.route, "OWNER"))
        listOf(
            AppRoute.AdminProfile,
            AppRoute.Customers,
            AppRoute.UserManagement,
            AppRoute.AdminSettings,
            AppRoute.AdminStoreSettings,
            AppRoute.AdminDeviceSettings,
            AppRoute.AdminReceiptSettings,
            AppRoute.AdminTaxSettings,
            AppRoute.AdminPaymentSettings,
            AppRoute.AdminDocumentSettings,
            AppRoute.AdminCashierRules,
            AppRoute.AdminCashierDevices,
            AppRoute.Help,
            AppRoute.About,
            AppRoute.DataExport,
        ).forEach {
            assertFalse(isBackofficePrimaryRoute(it.route, "OWNER"))
            assertNull(ownerMenuParentRoute(it.route, "OWNER"))
        }
    }

    @Test fun adminHasNoBackofficeAccessAndCashierKeepsPolicy() {
        assertFalse(isBackofficePrimaryRoute(AppRoute.BackofficeMore.route, "ADMIN"))
        assertFalse(isBackofficePrimaryRoute(AppRoute.Dashboard.route, "ADMIN"))
        assertFalse(isBackofficePrimaryRoute(AppRoute.AdminProfile.route, "ADMIN"))
        assertFalse(isBackofficePrimaryRoute(AppRoute.Dashboard.route, "KASIR"))
        assertFalse(isBackofficePrimaryRoute(AppRoute.Dashboard.route, "unknown"))
    }

    @Test fun childHeadersDescribeActualPageAndNotOtherMenu() {
        assertNull(backofficeRouteTitle(null, "OWNER"))
        assertEquals("Pengguna & akses", backofficeRouteTitle(AppRoute.UserManagement.route, "OWNER"))
        assertEquals("Ekspor data", backofficeRouteTitle(AppRoute.DataExport.route, "OWNER"))
        assertEquals("Stok", backofficeRouteTitle(AppRoute.StockReport.route, "OWNER"))
        assertEquals("Pelanggan", backofficeRouteTitle(AppRoute.Customers.route, "OWNER"))
        assertEquals("Perangkat & printer", backofficeRouteTitle(AppRoute.AdminDeviceSettings.route, "OWNER"))
        assertEquals("Tampilan struk", backofficeRouteTitle(AppRoute.AdminReceiptSettings.route, "OWNER"))
        assertEquals("Profil", backofficeRouteTitle(AppRoute.AdminProfile.route, "OWNER"))
    }

    @Test fun `admin and cashier never receive owner menu parent behavior`() {
        assertNull(ownerMenuParentRoute(AppRoute.AdminProfile.route, "ADMIN"))
        assertNull(ownerMenuParentRoute(AppRoute.Customers.route, "KASIR"))
        assertNull(ownerMenuParentRoute(AppRoute.BackofficeMore.route, "OWNER"))
    }

    @Test fun `standard owner menu titles use shared string resources`() {
        assertEquals(R.string.profile_title, backofficeRouteTitleRes(AppRoute.AdminProfile.route, "OWNER"))
        assertEquals(R.string.owner_menu_users, backofficeRouteTitleRes(AppRoute.UserManagement.route, "OWNER"))
        assertEquals(R.string.owner_menu_reports, backofficeRouteTitleRes(AppRoute.Reports.route, "OWNER"))
        assertEquals(R.string.owner_menu_export_data, backofficeRouteTitleRes(AppRoute.DataExport.route, "OWNER"))
        assertEquals(R.string.owner_menu_settings, backofficeRouteTitleRes(AppRoute.AdminSettings.route, "OWNER"))
        assertEquals(R.string.owner_menu_store_settings, backofficeRouteTitleRes(AppRoute.AdminStoreSettings.route, "OWNER"))
        assertEquals(R.string.owner_menu_device_settings, backofficeRouteTitleRes(AppRoute.AdminDeviceSettings.route, "OWNER"))
        assertEquals(R.string.owner_menu_receipt_settings, backofficeRouteTitleRes(AppRoute.AdminReceiptSettings.route, "OWNER"))
    }

    @Test fun `cashier route and navbar destination map cash session properly`() {
        assertEquals(AppRoute.CashierCashSession.route, AdminDestination.CashierCashSession.adminRouteOrNull("kasir"))
        assertEquals(AppRoute.CashierCashSession.route, AdminDestination.CashReconciliation.adminRouteOrNull("kasir"))
        assertEquals(AppRoute.CashierCashSession.route, AdminDestination.CashSessionHistory.adminRouteOrNull("kasir"))
        assertEquals(AppRoute.CashierTransactionHistory.route, AdminDestination.SalesTransactions.adminRouteOrNull("kasir"))
        assertNull(AdminDestination.CashReconciliation.adminRouteOrNull("admin"))
        assertNull(AdminDestination.AddProduct.adminRouteOrNull("admin"))
        assertNull(AdminDestination.Quotations.adminRouteOrNull("admin"))
        assertEquals(AppRoute.Quotations.route, AdminDestination.Quotations.adminRouteOrNull("kasir"))
        assertEquals(AppRoute.CashReconciliation.route, AdminDestination.CashReconciliation.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AddProduct.route, AdminDestination.AddProduct.adminRouteOrNull("owner"))
        assertEquals(AppRoute.IncomingGoodsForm.createRoute(), AdminDestination.IncomingGoodsForm.adminRouteOrNull("owner"))
        assertEquals(AppRoute.StockOpnameForm.createRoute(), AdminDestination.StockOpnameForm.adminRouteOrNull("owner"))
        assertEquals(AppRoute.Quotations.route, AdminDestination.Quotations.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AdminDeviceSettings.route, AdminDestination.DeviceSettings.adminRouteOrNull("owner"))
        assertEquals(AppRoute.CashierSettings.route, AdminDestination.DeviceSettings.adminRouteOrNull("kasir"))
        assertEquals(AppRoute.AdminReceiptSettings.route, AdminDestination.ReceiptSettings.adminRouteOrNull("owner"))
        assertNull(AdminDestination.ReceiptSettings.adminRouteOrNull("admin"))
        assertEquals(AppRoute.AdminTaxSettings.route, AdminDestination.TaxSettings.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AdminPaymentSettings.route, AdminDestination.PaymentSettings.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AdminDocumentSettings.route, AdminDestination.DocumentSettings.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AdminCashierRules.route, AdminDestination.CashierRules.adminRouteOrNull("owner"))
        assertEquals(AppRoute.AdminCashierDevices.route, AdminDestination.CashierDevices.adminRouteOrNull("owner"))
        assertEquals(AppRoute.OwnerOnboarding.route, AdminDestination.SetupGuide.adminRouteOrNull("owner"))
        listOf("owner", "kasir").forEach { role ->
            assertEquals(AppRoute.Help.route, AdminDestination.Help.adminRouteOrNull(role))
            assertEquals(AppRoute.About.route, AdminDestination.About.adminRouteOrNull(role))
        }
        listOf(
            AdminDestination.StoreSettings,
            AdminDestination.TaxSettings,
            AdminDestination.PaymentSettings,
            AdminDestination.ReceiptSettings,
            AdminDestination.DocumentSettings,
            AdminDestination.CashierRules,
            AdminDestination.CashierDevices,
            AdminDestination.SetupGuide,
        ).forEach { assertFalse("$it terbuka untuk kasir", AppRouteAccessPolicy.isAllowed(it.adminRouteOrNull("kasir"), "kasir")) }

        assertEquals(CashierDestination.CashSession, AdminDestination.CashierCashSession.toCashierDestination())
        assertEquals(CashierDestination.CashSession, AdminDestination.CashReconciliation.toCashierDestination())
        assertEquals(CashierDestination.CashSession, AdminDestination.CashSessionHistory.toCashierDestination())
        assertEquals(CashierDestination.TransactionHistory, AdminDestination.CashierTransactionHistory.toCashierDestination())
        assertEquals(CashierDestination.Receivables, AdminDestination.Receivables.toCashierDestination())
    }
}
