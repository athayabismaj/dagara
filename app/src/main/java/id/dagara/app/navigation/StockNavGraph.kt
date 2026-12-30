package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.produk.mutasi.MutasiStokNavigation
import id.dagara.app.ui.produk.mutasi.MutasiStokRoute
import id.dagara.app.ui.produk.sesuaikan.PendingAdjustments
import id.dagara.app.ui.produk.sesuaikan.SesuaikanStokDependencies
import id.dagara.app.ui.produk.sesuaikan.SesuaikanStokNavigation
import id.dagara.app.ui.produk.sesuaikan.SesuaikanStokRoute
import id.dagara.app.ui.produk.sesuaikan.SesuaikanStokSources
import id.dagara.app.ui.produk.stok.StokNavigation
import id.dagara.app.ui.produk.stok.StokRoute
import id.dagara.app.ui.produk.stok.StokTab
import kotlinx.coroutines.flow.map

/** Halaman Stok (Kartu stok dan Opname), Mutasi stok, dan form Sesuaikan stok. */
internal fun NavGraphBuilder.stockGraph(
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
) {
    composable(
        route = AppRoute.StockReport.routePattern,
        arguments = listOf(
            navArgument(AppRoute.StockReport.LOW_STOCK_ARG) {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
    ) { entry ->
        val restockOnly = entry.arguments?.getBoolean(AppRoute.StockReport.LOW_STOCK_ARG, false) == true
        StokDestination(entry, navController, sessionManager, appContainer, StokTab.KARTU, restockOnly)
    }

    composable(AppRoute.StockOpname.route) { entry ->
        StokDestination(entry, navController, sessionManager, appContainer, StokTab.OPNAME, restockOnly = false)
    }

    productIdRoute(
        navController,
        sessionManager,
        AppRoute.ProductStockCard.route,
        optionalArguments = listOf(AppRoute.ProductStockCard.OUTLET_ID_ARG),
    ) { entry, user, productId ->
        MutasiStokRoute(
            productId = productId,
            outletId = entry.arguments?.getString(AppRoute.ProductStockCard.OUTLET_ID_ARG),
            user = user,
            stockRepository = appContainer.stockCatalogRepository,
            catalogRepository = appContainer.productCatalogRepository,
            inventoryRepository = appContainer.inventoryRepository,
            navigation = MutasiStokNavigation(
                onBack = { navController.returnToCaller(AppRoute.StockReport.route) },
                onAdjustStock = { outletId ->
                    navController.navigateOnTop(AppRoute.StockOpnameForm.createRoute(productId, outletId))
                },
                onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            ),
        )
    }

    composable(
        route = AppRoute.StockOpnameForm.route,
        arguments = listOf(AppRoute.StockOpnameForm.PRODUCT_ID_ARG, AppRoute.StockOpnameForm.OUTLET_ID_ARG).map(::optionalText),
    ) { entry ->
        SignedInRoute(navController, sessionManager) { user ->
            // Layar sebelumnya menyegarkan isinya sendiri saat tampil lagi; filter dan posisi gulirnya tetap.
            val goBack = { navController.returnToCaller(AppRoute.StockOpname.route) }
            SesuaikanStokRoute(
                productId = entry.arguments?.getString(AppRoute.StockOpnameForm.PRODUCT_ID_ARG),
                outletId = entry.arguments?.getString(AppRoute.StockOpnameForm.OUTLET_ID_ARG),
                user = user,
                dependencies = remember(appContainer, user) { appContainer.sesuaikanStokDependencies(user) },
                navigation = SesuaikanStokNavigation(
                    onBack = goBack,
                    onSaved = navController::finishStockAdjustment,
                    onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                    onLogout = { navController.logout(sessionManager) },
                ),
            )
        }
    }
}

private val adjustmentCallers = setOf(
    AppRoute.StockReport.routePattern,
    AppRoute.StockOpname.route,
    AppRoute.ProductStockCard.route,
    AppRoute.Products.routePattern,
    AppRoute.ProductDetail.route,
    AppRoute.PurchaseDetail.route,
    AppRoute.OwnerSyncReviews.route,
)

/** Penanda untuk Perlu ditinjau bahwa stok yang dibuka dari sana sudah disesuaikan. */
internal const val STOCK_ADJUSTED_KEY = "stock_adjusted"

/** Kembali ke layar asal; dari layar lain, mis. Beranda, menuju daftar Opname. Pop up-nya dikirim form. */
internal fun NavHostController.finishStockAdjustment() {
    if (previousBackStackEntry?.destination?.route == AppRoute.OwnerSyncReviews.route) {
        previousBackStackEntry?.savedStateHandle?.set(STOCK_ADJUSTED_KEY, true)
    }
    if (previousBackStackEntry?.destination?.route in adjustmentCallers) return returnToCaller(AppRoute.Products.route)
    navigate(AppRoute.StockOpname.route) { popUpTo(AppRoute.StockOpnameForm.route) { inclusive = true } }
}

private fun AppContainer.pendingAdjustments(user: SessionUser) = PendingAdjustments(pendingSubmissionStore, user.tenantId)

private fun AppContainer.sesuaikanStokDependencies(user: SessionUser) = SesuaikanStokDependencies(
    sources = SesuaikanStokSources(
        adjustments = stockAdjustmentRepository,
        stock = stockCatalogRepository,
        products = productCatalogRepository,
        unsentSales = unsentSalesRepository,
        pending = pendingAdjustments(user),
        outlets = inventoryRepository::getOutlets,
        sync = { syncManager.runOnce(includeFailed = false) },
    ),
    online = offlineStatusRepository.status.map { it.isOnline },
    now = trustedOfflineClock::nowMillis,
    onStockChanged = { catalogSyncScheduler.syncNow() },
)

@Composable
private fun StokDestination(
    entry: NavBackStackEntry,
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    startTab: StokTab,
    restockOnly: Boolean,
) = SignedInRoute(navController, sessionManager) { user ->
    StokRoute(
        user = user,
        stockRepository = appContainer.stockCatalogRepository,
        inventoryRepository = appContainer.inventoryRepository,
        pendingAdjustments = remember(appContainer, user) { appContainer.pendingAdjustments(user) },
        startTab = startTab,
        restockOnly = restockOnly,
        navigation = StokNavigation(
            onBack = { navController.returnToCaller(AppRoute.BackofficeStock.route) },
            onOpenMutations = { productId, outletId ->
                navController.navigateOnTop(AppRoute.ProductStockCard.createRoute(productId, outletId))
            },
            onAdjustStock = { productId, outletId ->
                navController.navigateOnTop(AppRoute.StockOpnameForm.createRoute(productId, outletId))
            },
            onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
            onLogout = { navController.logout(sessionManager) },
        ),
    )
}
