package id.dagara.app.navigation

import androidx.navigation.NavHostController
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.backofficePageTitle
import id.dagara.app.ui.dashboard.admin.backofficePageTitleRes
import id.dagara.app.ui.dashboard.admin.backofficeSection
import id.dagara.app.ui.dashboard.isOwnerPersona

/** Primary tabs reset to the dashboard; drill-down pages retain the page they were opened from. */
internal fun isBackofficePrimaryRoute(route: String?, role: String?): Boolean {
    if (!AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) return false
    return route in listOf(
        AppRoute.Dashboard.route, AppRoute.BackofficeTransactions.route,
        AppRoute.BackofficeFinance.route, AppRoute.BackofficeStock.route,
        AppRoute.BackofficeMore.route,
    )
}

internal fun NavHostController.navigateBackofficePage(route: String, role: String?) {
    if (currentBackStackEntry?.destination?.route == route) return
    if (isBackofficePrimaryRoute(route, role)) {
        navigate(route) {
            popUpTo(AppRoute.Dashboard.route)
            launchSingleTop = true
        }
    } else {
        // Menu is a primary destination. Reuse the existing entry when returning from a child page.
        if (route == AppRoute.BackofficeMore.route && popBackStack(route, false)) return
        navigate(route) { launchSingleTop = true }
    }
}

/** A back-to-list action must not push a second copy of the list above its detail/form. */
internal fun NavHostController.returnToBackofficePage(route: String, role: String?) {
    if (popBackStack(route, false)) return
    navigate(route) { launchSingleTop = true }
}

private fun resolveBackofficeDestination(route: String?, role: String?): AdminDestination? {
    if (route == null) return null
    return AdminDestination.entries.firstOrNull { it.adminRouteOrNull(role) == route }
        ?: AdminDestination.entries.firstOrNull {
            it.adminRouteOrNull(role)?.substringBefore('?') == route.substringBefore('?')
        }
}

internal fun backofficeRouteTitle(route: String?, role: String?): String? =
    resolveBackofficeDestination(route, role)?.backofficePageTitle()

internal fun backofficeRouteTitleRes(route: String?, role: String?): Int? =
    resolveBackofficeDestination(route, role)?.backofficePageTitleRes()

internal fun ownerMenuParentRoute(route: String?, role: String?): String? {
    if (!isOwnerPersona(role) || route == null || route == AppRoute.BackofficeMore.route) return null
    val destination = resolveBackofficeDestination(route, role) ?: return null
    return if (destination.backofficeSection(role) == id.dagara.app.ui.dashboard.BackofficeSection.MENU) {
        AppRoute.BackofficeMore.route
    } else null
}
