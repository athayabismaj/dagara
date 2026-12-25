package id.dagara.app.navigation

import id.dagara.app.data.session.SessionUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerCapabilitiesRoutePolicyTest {
    @Test
    fun capabilitiesDriveRouteAccessRegardlessOfRoleString() {
        val customUser = SessionUser(
            name = "Supervisor",
            role = "KASIR",
            isActive = true,
            capabilities = setOf(ServerCapability.ANALYTICS_VIEW, ServerCapability.INVENTORY_MANAGE),
        )

        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Reports.route, customUser))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Products.route, customUser))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPos.route, customUser))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.UserManagement.route, customUser))
        assertEquals(AppRoute.Dashboard.route, resolveLandingRoute(customUser))
    }

    @Test
    fun mustChangePasswordGatesEveryProtectedAndPinRouteUntilCleared() {
        val tempPasswordUser = SessionUser(
            name = "Kasir Baru",
            role = "KASIR",
            isActive = true,
            mustChangePassword = true,
            capabilities = ServerCapability.KASIR_DEFAULT_SET,
        )

        assertEquals(AppRoute.ForceChangePassword.route, resolveLandingRoute(tempPasswordUser))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.ForceChangePassword.route, tempPasswordUser))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPos.route, tempPasswordUser))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.Pin.route, tempPasswordUser))

        val clearedUser = tempPasswordUser.copy(mustChangePassword = false)
        assertEquals(AppRoute.CashierPos.route, resolveLandingRoute(clearedUser))
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.CashierPos.route, clearedUser))
    }

    @Test
    fun onlyOwnerOpensSyncReviewsEvenWhenServerGrantsCashierExtraCapabilities() {
        val route = AppRoute.OwnerSyncReviews.route
        val cashier = SessionUser(name = "Kasir", role = "KASIR", isActive = true, capabilities = ServerCapability.KASIR_DEFAULT_SET)
        val cashierWithExtras = cashier.copy(capabilities = ServerCapability.OWNER_DEFAULT_SET + ServerCapability.KASIR_DEFAULT_SET)
        val owner = cashier.copy(role = "OWNER", capabilities = ServerCapability.OWNER_DEFAULT_SET)

        assertFalse(AppRouteAccessPolicy.isAllowed(route, cashier))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, cashier.copy(capabilities = emptySet())))
        assertFalse(AppRouteAccessPolicy.isAllowed("$route?from=notification", cashierWithExtras))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, null as SessionUser?))
        assertTrue(AppRouteAccessPolicy.isAllowed(route, owner))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, owner.copy(capabilities = setOf(ServerCapability.ANALYTICS_VIEW))))
    }
}
