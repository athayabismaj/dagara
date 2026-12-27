package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.businessToday
import id.dagara.app.data.model.Customer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.kasir.pelanggan.PelangganRoute
import id.dagara.app.ui.kasir.pelanggan.PelangganViewModel
import id.dagara.app.ui.kasir.shared.isTabletWidth

/** Halaman Pelanggan kasir: melihat dan menambah. Pemilik memakai halamannya sendiri. */
@Composable
internal fun KasirPelangganPage(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer, user: SessionUser) {
    val isTablet = isTabletWidth()
    PelangganRoute(
        userName = user.name,
        role = user.role,
        viewModel = viewModel(
            factory = PelangganViewModel.factory(appContainer.customerRepository, appContainer.cashReconciliationRepository, appContainer::businessToday),
        ),
        today = appContainer::businessToday,
        onBack = { if (!navController.popBackStack()) navController.navigateToCashierPosRoot() },
        onUseInCart = { customer ->
            appContainer.posReorderBridge.enqueueCustomer(customer)
            navController.navigateToCart(isTablet)
        },
        onOpenReceivable = { customer: Customer ->
            navController.navigate(AppRoute.ReceivableCustomerDetail.createRoute(customer.id)) { launchSingleTop = true }
        }.takeIf { AppAccessPolicy.can(user, AppCapability.RECEIVABLES) },
        onOpenSale = { sale -> navController.navigate(AppRoute.CashierReceiptDetail.createRoute(sale.id)) { launchSingleTop = true } },
        onLogout = { logout(sessionManager, navController) },
    )
}
