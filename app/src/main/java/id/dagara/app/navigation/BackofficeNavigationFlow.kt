package id.dagara.app.navigation

import androidx.navigation.NavHostController
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.backofficePageTitle
import id.dagara.app.ui.dashboard.admin.backofficePageTitleRes

/** Primary tabs reset to the dashboard; drill-down pages retain the page they were opened from. */
internal fun isBackofficePrimaryRoute(route: String?, role: String?): Boolean {
    if (!AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) return false
    return route in listOf(
        AppRoute.Dashboard.route,
        AppRoute.BackofficeTransactions.route,
        AppRoute.BackofficeFinance.route,
        AppRoute.BackofficeStock.route,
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
        navigate(route) { launchSingleTop = true }
    }
}

/** A back-to-list action must not push a second copy of the list above its detail/form. */
internal fun NavHostController.returnToBackofficePage(route: String, @Suppress("UNUSED_PARAMETER") role: String?) {
    if (popBackStack(route, false)) return
    navigate(route) { launchSingleTop = true }
}

/** Child pages pop back to the caller (e.g. Pengaturan) and fall back to Beranda when the stack is empty. */
internal fun NavHostController.popOrFallbackToDashboard(role: String?) {
    if (!popBackStack()) {
        navigateBackofficePage(AppRoute.Dashboard.route, role)
    }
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

@Suppress("UNUSED_PARAMETER")
internal fun ownerMenuParentRoute(route: String?, role: String?): String? = null
