package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.produk.daftar.DaftarProdukRoute
import id.dagara.app.ui.produk.detail.DetailProdukAccess
import id.dagara.app.ui.produk.detail.DetailProdukNavigation
import id.dagara.app.ui.produk.detail.DetailProdukRoute
import id.dagara.app.ui.produk.form.ProdukFormNavigation
import id.dagara.app.ui.produk.form.ProdukFormRepositories
import id.dagara.app.ui.produk.form.ProdukFormRoute
import id.dagara.app.ui.produk.harga.EditHargaRoute
import id.dagara.app.ui.produk.label.LabelMassalRoute
import id.dagara.app.ui.produk.label.labelDependencies
import kotlinx.coroutines.flow.map

/** Halaman Produk pemilik: Daftar, Detail, Tambah, Edit, Edit harga, dan Label massal. */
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
        DaftarProdukDestination(entry, navController, sessionManager, appContainer, openPriceTab = false)
    }

    composable(AppRoute.PriceManagement.route) { entry ->
        DaftarProdukDestination(entry, navController, sessionManager, appContainer, openPriceTab = true)
    }

    composable(AppRoute.ProductLabels.route) {
        SignedInRoute(navController, sessionManager) { user ->
            LabelMassalRoute(
                name = user.name,
                role = user.role,
                dependencies = remember(user) { appContainer.labelDependencies(user) },
                onBack = { navController.returnToCaller(AppRoute.Products.route) },
                onOpenPrinterSettings = { navController.navigateOnTop(AppRoute.AdminDeviceSettings.route) },
                onProfileClick = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            )
        }
    }

    productIdRoute(navController, sessionManager, AppRoute.ProductDetail.route) { entry, user, productId ->
        DetailProdukRoute(
            productId = productId,
            name = user.name,
            role = user.role,
            access = user.detailProdukAccess(),
            catalogRepository = appContainer.productCatalogRepository,
            inventoryRepository = appContainer.inventoryRepository,
            label = remember(user) { appContainer.labelDependencies(user) },
            navigation = DetailProdukNavigation(
                onBack = { navController.returnToCaller(AppRoute.Products.route) },
                onEdit = { navController.navigateOnTop(AppRoute.EditProduct.createRoute(productId)) },
                onStockCard = { navController.navigateOnTop(AppRoute.ProductStockCard.createRoute(productId)) },
                onRecordPurchase = { navController.navigateOnTop(AppRoute.IncomingGoodsForm.createRoute(productId)) },
                onAdjustStock = { navController.navigateOnTop(AppRoute.StockOpnameForm.createRoute(productId)) },
                onEditPrice = { navController.navigateOnTop(AppRoute.ProductPriceEdit.createRoute(productId)) },
                onOpenPrinterSettings = { navController.navigateOnTop(AppRoute.AdminDeviceSettings.route) },
                onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            ),
        )
    }

    composable(AppRoute.AddProduct.route) {
        SignedInRoute(navController, sessionManager) { user ->
            ProdukFormDestination(null, user, navController, sessionManager, appContainer) { productId ->
                navController.showNewProduct(productId)
            }
        }
    }

    composable(AppRoute.AddProductForPurchase.route) {
        SignedInRoute(navController, sessionManager) { user ->
            ProdukFormDestination(null, user, navController, sessionManager, appContainer, asksOpeningStock = false) { productId ->
                navController.returnCreatedProduct(productId)
            }
        }
    }

    productIdRoute(navController, sessionManager, AppRoute.EditProduct.route) { _, user, productId ->
        ProdukFormDestination(productId, user, navController, sessionManager, appContainer) { _ ->
            navController.returnToCaller(AppRoute.Products.route)
        }
    }

    productIdRoute(navController, sessionManager, AppRoute.ProductPriceEdit.route) { _, user, productId ->
        val online = remember(appContainer) { appContainer.offlineStatusRepository.status.map { it.isOnline } }
        EditHargaRoute(
            productId = productId,
            user = user,
            catalogRepository = appContainer.productCatalogRepository,
            pricingRepository = appContainer.productPricingRepository,
            pendingSubmissionStore = appContainer.pendingSubmissionStore,
            online = online,
            onBack = { navController.returnToCaller(AppRoute.Products.route) },
            onSaved = { navController.returnToCaller(AppRoute.Products.route) },
            onProfileClick = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
            onLogout = { navController.logout(sessionManager) },
        )
    }
}

@Composable
private fun ProdukFormDestination(
    productId: String?,
    user: SessionUser,
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    asksOpeningStock: Boolean = true,
    onSaved: (productId: String) -> Unit,
) {
    val online = remember(appContainer) { appContainer.offlineStatusRepository.status.map { it.isOnline } }
    ProdukFormRoute(
        productId = productId,
        user = user,
        repositories = ProdukFormRepositories(
            catalog = appContainer.productCatalogRepository,
            write = appContainer.productWriteRepository,
            pricing = appContainer.productPricingRepository,
            inventory = appContainer.inventoryRepository,
            pendingSubmissions = appContainer.pendingSubmissionStore,
        ),
        online = online,
        asksOpeningStock = asksOpeningStock,
        navigation = ProdukFormNavigation(
            onBack = { navController.returnToCaller(AppRoute.Products.route) },
            onSaved = onSaved,
            onOpenProduct = { id -> navController.navigateOnTop(AppRoute.ProductDetail.createRoute(id)) },
            onEditPrice = { id -> navController.navigateOnTop(AppRoute.ProductPriceEdit.createRoute(id)) },
            onAdjustStock = { id -> navController.navigateOnTop(AppRoute.StockOpnameForm.createRoute(id)) },
            onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
            onLogout = { navController.logout(sessionManager) },
        ),
    )
}

@Composable
private fun DaftarProdukDestination(
    entry: NavBackStackEntry,
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    openPriceTab: Boolean,
) = SignedInRoute(navController, sessionManager) { user ->
    DaftarProdukRoute(
        catalogRepository = appContainer.productCatalogRepository,
        name = user.name,
        role = user.role,
        restockOnly = entry.arguments?.getString(AppRoute.Products.STOCK_ARG) == AppRoute.Products.STOCK_RESTOCK,
        canManagePrices = AppRouteAccessPolicy.isAllowed(AppRoute.ProductPriceEdit.route, user),
        openPriceTab = openPriceTab,
        onEditPriceClick = { id -> navController.navigateOnTop(AppRoute.ProductPriceEdit.createRoute(id)) },
        onBack = { navController.returnToCaller(AppRoute.BackofficeStock.route) },
        onProductClick = { id -> navController.navigateOnTop(AppRoute.ProductDetail.createRoute(id)) },
        onAddProductClick = { navController.navigateOnTop(AppRoute.AddProduct.route) },
        onLabelMassalClick = { navController.navigateOnTop(AppRoute.ProductLabels.route) },
        onImportClick = { navController.navigateOnTop(AppRoute.DataImport.route) },
        onProfileClick = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
        onLogout = { navController.logout(sessionManager) },
    )
}

/** Ganti layar Tambah dengan Detail produk yang baru dibuat; kembali dari sana menuju layar sebelum Tambah. */
internal fun NavHostController.showNewProduct(productId: String) {
    navigate(AppRoute.ProductDetail.createRoute(productId)) {
        popUpTo(AppRoute.AddProduct.route) { inclusive = true }
    }
}

/** Aksi Detail produk memakai izin yang sama dengan penjaga halaman tujuannya; harga beli hanya untuk pemilik. */
internal fun SessionUser.detailProdukAccess() = DetailProdukAccess(
    canSeeCost = role.trim().equals("OWNER", ignoreCase = true),
    canManage = AppRouteAccessPolicy.isAllowed(AppRoute.ProductPriceEdit.route, this),
    canOpenStockCard = AppRouteAccessPolicy.isAllowed(AppRoute.ProductStockCard.route, this),
    canRecordPurchase = AppRouteAccessPolicy.isAllowed(AppRoute.IncomingGoodsForm.route, this),
)

private const val PRODUCT_ID_ARG = "productId"

/** Rute dengan argumen `productId`; id kosong kembali ke Daftar produk. */
internal fun NavGraphBuilder.productIdRoute(
    navController: NavHostController,
    sessionManager: SessionManager,
    route: String,
    optionalArguments: List<String> = emptyList(),
    content: @Composable (NavBackStackEntry, SessionUser, String) -> Unit,
) = composable(
    route = route,
    arguments = listOf(navArgument(PRODUCT_ID_ARG) { type = NavType.StringType }) + optionalArguments.map(::optionalText),
) { entry ->
    val productId = entry.arguments?.getString(PRODUCT_ID_ARG)
    SignedInRoute(navController, sessionManager) { user ->
        if (productId.isNullOrBlank()) {
            LaunchedEffect(Unit) { navController.returnToCaller(AppRoute.Products.route) }
        } else {
            content(entry, user, productId)
        }
    }
}

/** Argumen teks yang boleh tidak dikirim. */
internal fun optionalText(name: String): NamedNavArgument = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

/**
 * Kembali ke layar yang membuka layar ini tanpa membuat ulang isinya, supaya filter dan posisi gulir
 * Daftar produk tetap. [fallbackRoute] dipakai bila layar ini dibuka langsung (tanpa layar sebelumnya).
 */
internal fun NavHostController.returnToCaller(fallbackRoute: String) {
    if (previousBackStackEntry == null || !popBackStack()) navigateOnTop(fallbackRoute)
}

internal fun NavHostController.navigateOnTop(route: String) = navigate(route) { launchSingleTop = true }

internal fun NavHostController.logout(sessionManager: SessionManager) {
    sessionManager.logout()
    navigate(AppRoute.Login.route) {
        popUpTo(0)
        launchSingleTop = true
    }
}

@Composable
internal fun SignedInRoute(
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
