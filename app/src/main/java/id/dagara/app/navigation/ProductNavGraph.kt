package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.produk.daftar.DaftarProdukRoute

/** Halaman Produk pemilik: Daftar produk. */
internal fun NavGraphBuilder.productGraph(
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
) {
    composable(
        route = AppRoute.Products.routePattern,
        arguments = listOf(
            navArgument(AppRoute.Products.STOCK_ARG) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        SignedInRoute(navController, sessionManager) { user ->
            DaftarProdukRoute(
                catalogRepository = appContainer.productCatalogRepository,
                thermalPrinterManager = appContainer.thermalPrinterManager,
                name = user.name,
                role = user.role,
                restockOnly = entry.arguments?.getString(AppRoute.Products.STOCK_ARG) == AppRoute.Products.STOCK_RESTOCK,
                onBack = { navController.returnToCaller(AppRoute.BackofficeStock.route) },
                onProductClick = { id -> navController.navigateOnTop(AppRoute.ProductDetail.createRoute(id)) },
                onAddProductClick = { navController.navigateOnTop(AppRoute.AddProduct.route) },
                onImportClick = { navController.navigateOnTop(AppRoute.DataImport.route) },
                onProfileClick = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            )
        }
    }
}

/**
 * Kembali ke layar yang membuka layar ini tanpa membuat ulang isinya, supaya filter dan posisi gulir
 * Daftar produk tetap. [fallbackRoute] dipakai bila layar ini dibuka langsung (tanpa layar sebelumnya).
 */
internal fun NavHostController.returnToCaller(fallbackRoute: String) {
    if (previousBackStackEntry == null || !popBackStack()) navigateOnTop(fallbackRoute)
}

private fun NavHostController.navigateOnTop(route: String) = navigate(route) { launchSingleTop = true }

private fun NavHostController.logout(sessionManager: SessionManager) {
    sessionManager.logout()
    navigate(AppRoute.Login.route) {
        popUpTo(0)
        launchSingleTop = true
    }
}

@Composable
private fun SignedInRoute(
    navController: NavHostController,
    sessionManager: SessionManager,
    content: @Composable (SessionUser) -> Unit,
) {
    val user = sessionManager.readSessionUser()
    if (user == null) {
        LaunchedEffect(Unit) { navController.logout(sessionManager) }
    } else {
        content(user)
    }
}
