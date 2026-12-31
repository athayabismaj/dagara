package id.dagara.app.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class AppRouteAccessPolicyTest {
    @Test
    fun cashierOnlyOpensOperationalRoutesAssignedToCashier() {
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.Products.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.UserManagement.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AddProduct.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.EditProduct.createRoute("product-1"), "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.StockOpnameForm.createRoute("product-1"), "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPos.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCart.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPayment.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Customers.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Receivables.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePayments.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivableCustomerDetail.createRoute("c1"), "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePaymentForm.createRoute("c1"), "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierNotifications.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCalculator.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed("cashier/stock-check", "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.StockReport.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.StockOpname.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.PriceManagement.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.SupplierForm.route, "kasir"))
    }

    @Test
    fun adminRoleIsDeniedAllProtectedRoutesAndCapabilities() {
        listOf(
            AppRoute.Dashboard.route,
            AppRoute.Products.route,
            AppRoute.SupplierForm.route,
            AppRoute.AdminSettings.route,
            AppRoute.AdminDeviceSettings.route,
            AppRoute.AdminStoreSettings.route,
            AppRoute.AdminReceiptSettings.route,
            AppRoute.UserManagement.route,
            AppRoute.Reports.route,
            AppRoute.DataExport.route,
            AppRoute.Quotations.route,
            AppRoute.CashierPos.route,
            AppRoute.CashierSync.route,
            AppRoute.BackofficeTransactions.route,
            AppRoute.BackofficeFinance.route,
            AppRoute.BackofficeStock.route,
            AppRoute.BackofficeMore.route,
        ).forEach { route ->
            assertFalse("Expected $route denied for admin", AppRouteAccessPolicy.isAllowed(route, "admin"))
            assertFalse("Expected $route denied for ADMIN", AppRouteAccessPolicy.isAllowed(route, "ADMIN"))
        }
        assertTrue(AppAccessPolicy.visibleMenuFeatures("ADMIN").isEmpty())
        assertFalse(AppAccessPolicy.isSupportedRole("admin"))
        assertTrue(AppAccessPolicy.isSupportedRole("OWNER"))
        assertTrue(AppAccessPolicy.isSupportedRole("KASIR"))
    }

    @Test
    fun ownerHasOwnerCapabilitiesButCannotEnterCashierPos() {
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.UserManagement.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.SupplierForm.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminStoreSettings.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Reports.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.DataExport.route, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.DataExport.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPos.route, "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierNotifications.route, "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCalculator.route, "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.Dashboard.route, "guest"))
    }

    @Test
    fun unknownRouteIsDeniedForEveryRole() {
        assertFalse(AppRouteAccessPolicy.isAllowed("admin/not-registered", "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed("cashier/not-registered", "kasir"))
    }

    @Test
    fun backofficeWorkAreasAreAllowedForOwnerAndHiddenFromCashierAndAdmin() {
        listOf(
            AppRoute.BackofficeTransactions.route,
            AppRoute.BackofficeFinance.route,
            AppRoute.BackofficeStock.route,
            AppRoute.BackofficeMore.route
        ).forEach { route ->
            assertTrue(AppRouteAccessPolicy.isAllowed(route, "owner"))
            assertFalse(AppRouteAccessPolicy.isAllowed(route, "admin"))
            assertFalse(AppRouteAccessPolicy.isAllowed(route, "kasir"))
        }
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Quotations.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Quotations.route, "kasir"))
    }

    @Test
    fun ownerMenuContainsFullControlFeatures() {
        assertEquals(
            setOf(
                AppMenuFeature.DASHBOARD,
                AppMenuFeature.PRODUCTS,
                AppMenuFeature.STOCK,
                AppMenuFeature.SUPPLIERS,
                AppMenuFeature.PURCHASES,
                AppMenuFeature.PAYABLES,
                AppMenuFeature.CUSTOMERS,
                AppMenuFeature.RECEIVABLES,
                AppMenuFeature.RECEIVABLE_PAYMENTS,
                AppMenuFeature.TRANSACTIONS,
                AppMenuFeature.CASH_SESSIONS,
                AppMenuFeature.REPORTS,
                AppMenuFeature.USER_MANAGEMENT,
                AppMenuFeature.AUDIT,
                AppMenuFeature.STORE_SETTINGS,
                AppMenuFeature.SECURITY_SETTINGS,
                AppMenuFeature.DEVICE_SETTINGS,
                AppMenuFeature.ACCOUNT,
            ),
            AppAccessPolicy.visibleMenuFeatures("OWNER").toSet(),
        )
    }

    @Test
    fun adminHasNoCapabilitiesOrVisibleFeatures() {
        assertTrue(AppAccessPolicy.visibleMenuFeatures("ADMIN").isEmpty())
        AppCapability.entries.forEach { capability ->
            assertFalse(AppAccessPolicy.can("ADMIN", capability))
        }
    }

    @Test
    fun cashierMenuContainsOnlyDailyOperationalFeatures() {
        assertEquals(
            setOf(
                AppMenuFeature.DASHBOARD,
                AppMenuFeature.CUSTOMERS,
                AppMenuFeature.RECEIVABLES,
                AppMenuFeature.RECEIVABLE_PAYMENTS,
                AppMenuFeature.OWN_TRANSACTIONS,
                AppMenuFeature.POS,
                AppMenuFeature.DEVICE_SETTINGS,
                AppMenuFeature.ACCOUNT,
            ),
            AppAccessPolicy.visibleMenuFeatures("KASIR").toSet(),
        )
    }

    @Test
    fun sharedActionsUseCentralCapabilities() {
        assertTrue(AppAccessPolicy.can("KASIR", AppCapability.MANAGE_CUSTOMERS))
        assertFalse(AppAccessPolicy.can("KASIR", AppCapability.STOCK))
        assertFalse(AppAccessPolicy.can("KASIR", AppCapability.MANAGE_INVENTORY))
        assertFalse(AppAccessPolicy.can("KASIR", AppCapability.ADJUST_RECEIVABLES))
        assertFalse(AppAccessPolicy.can("KASIR", AppCapability.REVERSE_RECEIVABLE_PAYMENTS))
        assertTrue(AppAccessPolicy.can("OWNER", AppCapability.MANAGE_INVENTORY))
        assertFalse(AppAccessPolicy.can("ADMIN", AppCapability.MANAGE_INVENTORY))
    }

    /** Server: tambah pelanggan butuh RECEIVABLES_USE, ubah/aktif/nonaktif butuh RECEIVABLES_MANAGE. */
    @Test
    fun cashierMayAddCustomersButNotEditThem() {
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AddCustomer.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.EditCustomer.createRoute("cust-1"), "KASIR"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.EditCustomer.createRoute("cust-1"), "OWNER"))
    }

    @Test
    fun profileDetailAndEditRoutesUseAccountCapabilityForSupportedRolesOnly() {
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminProfile.route, "OWNER"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminEditProfile.route, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminProfile.route, "ADMIN"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminEditProfile.route, "ADMIN"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminProfile.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminEditProfile.route, "KASIR"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierProfile.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed("cashier_profile/edit", "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminEditProfile.route, "guest"))
    }

    @Test
    fun onlyCashierCanOpenCashSessionOrAccessCashierShiftRoute() {
        assertTrue(AppAccessPolicy.canOpenCashSession("KASIR"))
        assertTrue(AppAccessPolicy.canOpenCashSession("kasir"))
        assertFalse(AppAccessPolicy.canOpenCashSession("ADMIN"))
        assertFalse(AppAccessPolicy.canOpenCashSession("OWNER"))
        assertFalse(AppAccessPolicy.canOpenCashSession("guest"))
        assertFalse(AppAccessPolicy.canOpenCashSession(null as String?))

        assertFalse(AppAccessPolicy.can("OWNER", AppCapability.POS))
        assertFalse(AppAccessPolicy.can("OWNER", AppCapability.CASHIER_SHIFT))
        assertTrue(AppAccessPolicy.can("OWNER", AppCapability.CASH_SESSIONS))
        assertFalse(AppAccessPolicy.can("ADMIN", AppCapability.CASHIER_SHIFT))
        assertFalse(AppAccessPolicy.can("ADMIN", AppCapability.POS))
        assertFalse(AppAccessPolicy.can("ADMIN", AppCapability.CASH_SESSIONS))
        assertFalse(AppAccessPolicy.can("KASIR", AppCapability.CASH_SESSIONS))

        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCashSession.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCashSession.route, "admin"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierCashSession.route, "owner"))

        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashReconciliation.route, "admin"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashReconciliation.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashSessionHistory.route, "kasir"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashExpenses.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashReconciliation.route, "owner"))
    }

    @Test
    fun ownerReceiptAndDeviceSettingsRoutesRespectRoleAccess() {
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminSettings.route, "OWNER"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminStoreSettings.route, "OWNER"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminDeviceSettings.route, "OWNER"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.AdminReceiptSettings.route, "OWNER"))

        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminSettings.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminStoreSettings.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminDeviceSettings.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminReceiptSettings.route, "KASIR"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSettings.route, "KASIR"))

        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminReceiptSettings.route, "ADMIN"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AdminReceiptSettings.route, "guest"))
    }

    @Test
    fun ownerSettingsPagesStayClosedForCashierEvenWithServerCapabilities() {
        val ownerPages = listOf(
            AppRoute.AdminTaxSettings,
            AppRoute.AdminPaymentSettings,
            AppRoute.AdminDocumentSettings,
            AppRoute.AdminCashierDiscount,
            AppRoute.AdminCashRounding,
            AppRoute.AdminBusinessHours,
            AppRoute.AdminCashierDevices,
            AppRoute.AdminDataTransfer,
        )
        ownerPages.forEach { page ->
            assertTrue(page.route, AppRouteAccessPolicy.isAllowed(page.route, "OWNER"))
            assertFalse(page.route, AppRouteAccessPolicy.isAllowed(page.route, "KASIR"))
            assertFalse(page.route, AppRouteAccessPolicy.isAllowed(page.route, ServerCapability.KASIR_DEFAULT_SET))
            assertFalse(page.route, AppRouteAccessPolicy.isAllowed(page.route, "guest"))
        }
        listOf(AppRoute.Help, AppRoute.AppLock).forEach { page ->
            assertTrue(page.route, AppRouteAccessPolicy.isAllowed(page.route, "OWNER"))
            assertTrue(page.route, AppRouteAccessPolicy.isAllowed(page.route, "KASIR"))
            assertFalse(page.route, AppRouteAccessPolicy.isAllowed(page.route, "guest"))
        }
    }

    @Test
    fun openingReceivableFormIsRestrictedToOwner() {
        val route = AppRoute.OpeningReceivableForm.createRoute()
        assertTrue(AppRouteAccessPolicy.isAllowed(route, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, "ADMIN"))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, null as String?))
    }

    @Test
    fun allSupplierDebtRoutesAreRestrictedToOwnerWithPurchasingManage() {
        val routes = listOf(
            AppRoute.SupplierDebts.route,
            AppRoute.SupplierDebts.tagihanRoute,
            AppRoute.SupplierDebts.pembayaranRoute,
            AppRoute.SupplierDebtDetail.createRoute("sup-1"),
            AppRoute.SupplierDebtDetail.paymentsRoute("sup-1"),
            AppRoute.SupplierDebtDetail.routePattern,
            AppRoute.SupplierDebtPaymentForm.createRoute("sup-1"),
            AppRoute.SupplierDebtPaymentForm.createRoute("sup-1", "pay-1"),
            AppRoute.OpeningSupplierDebtForm.createRoute(),
            AppRoute.AdjustmentSupplierDebtForm.createRoute(),
        )
        routes.forEach { route ->
            assertTrue("Expected $route allowed for OWNER", AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse("Expected $route denied for KASIR", AppRouteAccessPolicy.isAllowed(route, "KASIR"))
            assertFalse("Expected $route denied for ADMIN", AppRouteAccessPolicy.isAllowed(route, "ADMIN"))
        }
        assertFalse(AppAccessPolicy.visibleMenuFeatures("KASIR").contains(AppMenuFeature.PAYABLES))
        assertTrue(AppAccessPolicy.visibleMenuFeatures("OWNER").contains(AppMenuFeature.PAYABLES))
    }

    @Test
    fun cashierSyncRouteIsAllowedForSupportedAuthenticatedRolesOnly() {
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "KASIR"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "admin"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "ADMIN"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "owner"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "OWNER"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, "guest"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, null as String?))

        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, "kasir"))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, "admin"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, "guest"))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, null as String?))
    }

    @Test
    fun landingRouteForRoleSkipsOldDashboardForCashier() {
        assertEquals(AppRoute.CashierPos.route, resolveLandingRouteForRole("kasir"))
        assertEquals(AppRoute.CashierPos.route, resolveLandingRouteForRole("KASIR"))
        assertEquals(AppRoute.Dashboard.route, resolveLandingRouteForRole("owner"))
        assertEquals(AppRoute.Dashboard.route, resolveLandingRouteForRole("OWNER"))
    }
}
