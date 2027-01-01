package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.dashboard.owner.OwnerSettingsRoute
import id.dagara.app.ui.help.HelpRoute
import id.dagara.app.ui.settings.pages.CashierDevicesRoute
import id.dagara.app.ui.settings.pages.BusinessHoursRoute
import id.dagara.app.ui.settings.pages.CashRoundingRoute
import id.dagara.app.ui.settings.pages.CashierDiscountRoute
import id.dagara.app.ui.settings.pages.DataTransferRoute
import id.dagara.app.ui.settings.pages.DeviceSettingsRoute
import id.dagara.app.ui.settings.pages.DocumentSettingsRoute
import id.dagara.app.ui.settings.pages.PaymentSettingsRoute
import id.dagara.app.ui.settings.pages.ReceiptSettingsRoute
import id.dagara.app.ui.settings.pages.ScreenLockRoute
import id.dagara.app.ui.settings.pages.SettingsPageHost
import id.dagara.app.ui.settings.pages.StoreIdentityRoute
import id.dagara.app.ui.settings.pages.TaxSettingsRoute
import id.dagara.app.ui.sync.SyncRoute
import id.dagara.app.ui.syncreviews.SyncReviewTab

/** Tab yang diminta saat membuka Perlu ditinjau; dipakai sekali. */
internal const val SYNC_REVIEW_STATUS_KEY = "sync_review_status"

/** Menu Pengaturan pemilik dan semua halamannya; sebagian dipakai bersama kasir. */
internal fun NavGraphBuilder.settingsGraph(
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    authViewModel: AuthViewModel?,
) {
    fun open(route: String) = navController.navigate(route) { launchSingleTop = true }

    fun page(route: AppRoute, content: @Composable (SettingsPageHost) -> Unit) = composable(route.route) {
        val observedUser by sessionManager.activeSessionFlow.collectAsState()
        val user = observedUser ?: sessionManager.readSessionUser()
        if (user == null) {
            LaunchedEffect(Unit) { logout(sessionManager, navController) }
        } else if (AppRouteAccessPolicy.isAllowed(route.route, user)) {
            // Selain itu AppNavGraph mengalihkan ke halaman awal akun ini.
            content(
                SettingsPageHost(
                    container = appContainer,
                    user = user,
                    onBack = { navController.popOrFallbackToDashboard(user.role) },
                    onProfileClick = { open(user.profileRoute()) },
                    onLogout = { signOut(authViewModel, sessionManager, navController) },
                    onOpenStoreIdentity = { open(AppRoute.AdminStoreSettings.route) }
                        .takeIf { AppRouteAccessPolicy.isAllowed(AppRoute.AdminStoreSettings.route, user) },
                ),
            )
        }
    }

    page(AppRoute.AdminSettings) { host ->
        val role = host.user.role
        OwnerSettingsRoute(
            name = host.user.name,
            role = role,
            onDashboardClick = { navController.navigateBackofficePage(AppRoute.Dashboard.route, role) },
            onTransactionsClick = { navController.navigateBackofficePage(AppRoute.BackofficeTransactions.route, role) },
            onFinanceClick = { navController.navigateBackofficePage(AppRoute.BackofficeFinance.route, role) },
            onStockClick = { navController.navigateBackofficePage(AppRoute.BackofficeStock.route, role) },
            onProfileClick = host.onProfileClick,
            onLogout = host.onLogout,
        )
    }
    page(AppRoute.AdminStoreSettings) { StoreIdentityRoute(it) }
    page(AppRoute.AdminTaxSettings) { TaxSettingsRoute(it) }
    page(AppRoute.AdminPaymentSettings) { PaymentSettingsRoute(it) }
    page(AppRoute.AdminReceiptSettings) { ReceiptSettingsRoute(it) }
    page(AppRoute.AdminDocumentSettings) { DocumentSettingsRoute(it) }
    page(AppRoute.AdminCashierDiscount) { CashierDiscountRoute(it) }
    page(AppRoute.AdminCashRounding) { CashRoundingRoute(it) }
    page(AppRoute.AdminBusinessHours) { BusinessHoursRoute(it) }
    page(AppRoute.AdminCashierDevices) { CashierDevicesRoute(it) }
    page(AppRoute.AdminDeviceSettings) { DeviceSettingsRoute(it) }
    page(AppRoute.CashierSettings) { DeviceSettingsRoute(it) }
    page(AppRoute.AppLock) { ScreenLockRoute(it) }
    page(AppRoute.AdminDataTransfer) { host ->
        fun openIfAllowed(route: AppRoute) = { open(route.route) }.takeIf { AppRouteAccessPolicy.isAllowed(route.route, host.user) }
        DataTransferRoute(host, onImport = openIfAllowed(AppRoute.DataImport), onExport = openIfAllowed(AppRoute.DataExport))
    }
    listOf(AppRoute.SyncCenter, AppRoute.CashierSync).forEach { route ->
        page(route) { host ->
            val canReview = AppRouteAccessPolicy.isAllowed(AppRoute.OwnerSyncReviews.route, host.user)
            SyncRoute(
                host = host,
                onOpenReviews = { open(AppRoute.OwnerSyncReviews.route) }.takeIf { canReview },
                onOpenReviewHistory = {
                    open(AppRoute.OwnerSyncReviews.route)
                    navController.currentBackStackEntry?.savedStateHandle?.set(SYNC_REVIEW_STATUS_KEY, SyncReviewTab.ACCEPTED.status)
                    Unit
                }.takeIf { canReview },
            )
        }
    }
    page(AppRoute.Help) { host ->
        HelpRoute(
            host = host,
            onSetupGuideClick = { open(AppRoute.OwnerOnboarding.route) }
                .takeIf { AppRouteAccessPolicy.isAllowed(AppRoute.OwnerOnboarding.route, host.user) },
        )
    }
}

private fun SessionUser.profileRoute(): String =
    if (AppRouteAccessPolicy.isAllowed(AppRoute.AdminProfile.route, this)) AppRoute.AdminProfile.route else AppRoute.CashierProfile.route
