package id.dagara.app.navigation

import androidx.navigation.NavHostController
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.database.PurchaseVoidReminderStore
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.transaksi.barangmasuk.RecordMode
import id.dagara.app.ui.transaksi.detail.DetailNotaCorrectionNavigation
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianDependencies
import kotlinx.coroutines.flow.map

internal fun AppContainer.purchaseVoidReminders(user: SessionUser) =
    PurchaseVoidReminderStore(localDatabase.appSettingDao(), user.tenantId, user.userId)

internal fun AppContainer.detailNotaDependencies(user: SessionUser) = DetailNotaPembelianDependencies(
    purchasing = purchasingRepository,
    catalog = productCatalogRepository,
    pendingSubmissions = pendingSubmissionStore,
    voidReminders = purchaseVoidReminders(user),
    online = offlineStatusRepository.status.map { it.isOnline },
    onStockChanged = { catalogSyncScheduler.syncNow() },
)

internal fun NavHostController.detailNotaCorrection(purchaseId: String) = DetailNotaCorrectionNavigation(
    onRecordAgain = { navigateOnTop(AppRoute.IncomingGoodsForm.createReplacementRoute(purchaseId, RecordMode.AGAIN.name)) },
    onRecordCorrect = { navigateOnTop(AppRoute.IncomingGoodsForm.createReplacementRoute(purchaseId, RecordMode.CORRECT.name)) },
    onAdjustStock = { productId -> navigate(AppRoute.StockOpnameForm.createRoute(productId)) { launchSingleTop = true } },
    onOpenHistory = {
        if (!popBackStack(AppRoute.PurchaseHistory.route, inclusive = false)) {
            navigate(AppRoute.PurchaseHistory.route) {
                popUpTo(AppRoute.PurchaseDetail.route) { inclusive = true }
                launchSingleTop = true
            }
        }
    },
)
