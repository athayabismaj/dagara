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
import id.dagara.app.ui.pricemanagement.ProductPriceEditRoute
import id.dagara.app.ui.produk.daftar.DaftarProdukRoute
import id.dagara.app.ui.produk.detail.DetailProdukAccess
import id.dagara.app.ui.produk.detail.DetailProdukNavigation
import id.dagara.app.ui.produk.detail.DetailProdukRoute
import id.dagara.app.ui.stockreport.ProductStockCardRoute

/** Halaman Produk pemilik: Daftar, Detail, mutasi stok per produk, dan edit harga per produk. */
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
                canManagePrices = AppRouteAccessPolicy.isAllowed(AppRoute.ProductPriceEdit.route, user),
                openPriceTab = false,
                onEditPriceClick = { id -> navController.navigateOnTop(AppRoute.ProductPriceEdit.createRoute(id)) },
                onBack = { navController.returnToCaller(AppRoute.BackofficeStock.route) },
                onProductClick = { id -> navController.navigateOnTop(AppRoute.ProductDetail.createRoute(id)) },
                onAddProductClick = { navController.navigateOnTop(AppRoute.AddProduct.route) },
                onImportClick = { navController.navigateOnTop(AppRoute.DataImport.route) },
                onProfileClick = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            )
        }
    }

    productIdRoute(navController, sessionManager, AppRoute.ProductDetail.route) { user, productId ->
        DetailProdukRoute(
            productId = productId,
            name = user.name,
            role = user.role,
            access = user.detailProdukAccess(),
            catalogRepository = appContainer.productCatalogRepository,
            inventoryRepository = appContainer.inventoryRepository,
            thermalPrinterManager = appContainer.thermalPrinterManager,
            navigation = DetailProdukNavigation(
                onBack = { navController.returnToCaller(AppRoute.Products.route) },
                onEdit = { navController.navigateOnTop(AppRoute.EditProduct.createRoute(productId)) },
                onStockCard = { navController.navigateOnTop(AppRoute.ProductStockCard.createRoute(productId)) },
                onAdjustStock = { navController.navigateOnTop(AppRoute.StockOpnameForm.createRoute(productId)) },
                onEditPrice = { navController.navigateOnTop(AppRoute.ProductPriceEdit.createRoute(productId)) },
                onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            ),
        )
    }

    productIdRoute(navController, sessionManager, AppRoute.ProductStockCard.route) { _, productId ->
        ProductStockCardRoute(
            productId = productId,
            catalogRepository = appContainer.productCatalogRepository,
            inventoryRepository = appContainer.inventoryRepository,
            onBack = { navController.returnToCaller(AppRoute.Products.route) },
        )
    }

    productIdRoute(navController, sessionManager, AppRoute.ProductPriceEdit.route) { _, productId ->
        ProductPriceEditRoute(
            productId = productId,
            inventoryRepository = appContainer.inventoryRepository,
            onBack = { navController.returnToCaller(AppRoute.Products.route) },
            onStockClick = { navController.navigateOnTop(AppRoute.BackofficeStock.route) },
            onDashboardClick = { navController.navigateOnTop(AppRoute.Dashboard.route) },
            onPriceHistoryClick = { navController.navigateOnTop(AppRoute.ProductPriceHistory.createRoute(productId)) },
        )
    }
}

/** Aksi Detail produk memakai izin yang sama dengan penjaga halaman tujuannya; harga beli hanya untuk pemilik. */
internal fun SessionUser.detailProdukAccess() = DetailProdukAccess(
    canSeeCost = role.trim().equals("OWNER", ignoreCase = true),
    canManage = AppRouteAccessPolicy.isAllowed(AppRoute.ProductPriceEdit.route, this),
    canOpenStockCard = AppRouteAccessPolicy.isAllowed(AppRoute.ProductStockCard.route, this),
)

private const val PRODUCT_ID_ARG = "productId"

/** Rute dengan satu argumen `productId`; id kosong kembali ke Daftar produk. */
private fun NavGraphBuilder.productIdRoute(
    navController: NavHostController,
    sessionManager: SessionManager,
    route: String,
    content: @Composable (SessionUser, String) -> Unit,
) = composable(
    route = route,
    arguments = listOf(navArgument(PRODUCT_ID_ARG) { type = NavType.StringType }),
) { entry ->
    val productId = entry.arguments?.getString(PRODUCT_ID_ARG)
    SignedInRoute(navController, sessionManager) { user ->
        if (productId.isNullOrBlank()) {
            LaunchedEffect(Unit) { navController.returnToCaller(AppRoute.Products.route) }
        } else {
            content(user, productId)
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
