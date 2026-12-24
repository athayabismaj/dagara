package id.dagara.app.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukDependencies
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukEntry
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukNavigation
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukRoute
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukSources
import id.dagara.app.ui.transaksi.barangmasuk.RecordMode
import id.dagara.app.ui.transaksi.barangmasuk.SavedPurchase
import kotlinx.coroutines.flow.map

private const val CREATED_PRODUCT_KEY = "produk_baru"

/** Catat barang masuk: kosong, dari satu produk, atau dari nota lama. */
internal fun NavGraphBuilder.barangMasukRoute(
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
) = composable(
    route = AppRoute.IncomingGoodsForm.route,
    arguments = listOf(
        AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG,
        AppRoute.IncomingGoodsForm.SOURCE_PURCHASE_ARG,
        AppRoute.IncomingGoodsForm.MODE_ARG,
    ).map { name ->
        navArgument(name) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }
    },
) { entry ->
    SignedInRoute(navController, sessionManager) { user ->
        val createdProductId by entry.savedStateHandle.getStateFlow<String?>(CREATED_PRODUCT_KEY, null)
            .collectAsStateWithLifecycle()
        BarangMasukRoute(
            entry = entry.barangMasukEntry(),
            user = user,
            dependencies = remember(appContainer, user) { appContainer.barangMasukDependencies(user) },
            navigation = BarangMasukNavigation(
                onBack = { navController.returnToCaller(AppRoute.BackofficeTransactions.route) },
                onSaved = navController::finishBarangMasuk,
                onOpenHistory = { navController.navigateOnTop(AppRoute.PurchaseHistory.route) },
                onAddProduct = { navController.navigateOnTop(AppRoute.AddProductForPurchase.route) }
                    .takeIf { AppRouteAccessPolicy.isAllowed(AppRoute.AddProductForPurchase.route, user) },
                onAddSupplier = { navController.navigateOnTop(AppRoute.SupplierForm.route) }
                    .takeIf { AppRouteAccessPolicy.isAllowed(AppRoute.SupplierForm.route, user) },
                onProfile = { navController.navigateOnTop(AppRoute.AdminProfile.route) },
                onLogout = { navController.logout(sessionManager) },
            ),
            createdProductId = createdProductId,
            onCreatedProductTaken = { entry.savedStateHandle[CREATED_PRODUCT_KEY] = null },
        )
    }
}

internal fun NavBackStackEntry.barangMasukEntry() = BarangMasukEntry(
    productId = arguments?.getString(AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG)?.takeIf(String::isNotBlank),
    sourcePurchaseId = arguments?.getString(AppRoute.IncomingGoodsForm.SOURCE_PURCHASE_ARG)?.takeIf(String::isNotBlank),
    mode = arguments?.getString(AppRoute.IncomingGoodsForm.MODE_ARG)
        ?.let { name -> RecordMode.entries.firstOrNull { it.name == name } } ?: RecordMode.AGAIN,
)

private fun AppContainer.barangMasukDependencies(user: SessionUser) = BarangMasukDependencies(
    sources = BarangMasukSources(
        purchasing = purchasingRepository,
        catalog = productCatalogRepository,
        inventory = inventoryRepository,
        pendingSubmissions = pendingSubmissionStore,
        voidReminders = purchaseVoidReminders(user),
    ),
    online = offlineStatusRepository.status.map { it.isOnline },
    now = trustedOfflineClock::nowMillis,
    onStockChanged = { catalogSyncScheduler.syncNow() },
)

/** Tutup Tambah produk dan serahkan produk barunya ke form Barang masuk yang membukanya. */
internal fun NavHostController.returnCreatedProduct(productId: String) {
    previousBackStackEntry?.savedStateHandle?.set(CREATED_PRODUCT_KEY, productId)
    returnToCaller(AppRoute.IncomingGoodsForm.createRoute(productId))
}

/** Setelah disimpan: kembali ke nota yang salah, ke layar asal yang bisa menampilkan pesan, atau buka nota barunya. */
internal fun NavHostController.finishBarangMasuk(saved: SavedPurchase) {
    val previous = previousBackStackEntry
    val wrongPurchaseId = saved.source?.takeIf { it.mode == RecordMode.CORRECT }?.purchaseId
    val showsMessage = when {
        wrongPurchaseId != null -> previous.isDetailOf(wrongPurchaseId)
        saved.source != null -> false
        else -> previous?.destination?.route in setOf(AppRoute.BackofficeTransactions.route, AppRoute.ProductDetail.route)
    }
    if (showsMessage) {
        returnWithProductMessage(saved.message)
        return
    }
    navigate(AppRoute.PurchaseDetail.createRoute(wrongPurchaseId ?: saved.id)) {
        popUpTo(AppRoute.IncomingGoodsForm.route) { inclusive = true }
    }
    currentBackStackEntry?.showProductMessage(saved.message)
}

private fun NavBackStackEntry?.isDetailOf(purchaseId: String): Boolean =
    this?.destination?.route == AppRoute.PurchaseDetail.route &&
        arguments?.getString(AppRoute.PurchaseDetail.PURCHASE_ID_ARG) == purchaseId
