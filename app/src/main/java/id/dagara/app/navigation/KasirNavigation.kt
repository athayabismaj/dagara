package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.kasirSyncNotice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal val KasirTujuan.route: String
    get() = when (this) {
        KasirTujuan.KASIR -> AppRoute.CashierPos.route
        KasirTujuan.LAPORAN -> AppRoute.CashierReports.route
        KasirTujuan.RIWAYAT -> AppRoute.CashierTransactionHistory.route
        KasirTujuan.PIUTANG -> AppRoute.Receivables.route
        KasirTujuan.PENGATURAN -> AppRoute.CashierMenu.route
        KasirTujuan.KAS_SHIFT -> AppRoute.CashierCashSession.route
        KasirTujuan.PROFIL -> AppRoute.CashierProfile.route
        KasirTujuan.PRINTER -> AppRoute.CashierSettings.route
        KasirTujuan.SINKRON -> AppRoute.CashierSync.route
    }

/** Halaman sidebar menggantikan halaman yang terbuka, jadi tombol kembali dari sana selalu pulang ke Kasir. */
private val sidebarPages = setOf(KasirTujuan.LAPORAN, KasirTujuan.PENGATURAN, KasirTujuan.KAS_SHIFT)

/**
 * Membuka halaman kasir. Entri Kasir tidak pernah dibuang dari tumpukan karena di sanalah keranjang hidup;
 * halaman selain halaman sidebar ditumpuk supaya kembali ke halaman asalnya.
 */
internal fun NavHostController.openKasirPage(tujuan: KasirTujuan) {
    if (tujuan == KasirTujuan.KASIR) {
        navigateToCashierPosRoot()
        return
    }
    if (currentBackStackEntry?.destination?.route?.substringBefore('?') == tujuan.route) return
    navigate(tujuan.route) {
        if (tujuan in sidebarPages) popUpTo(AppRoute.CashierPos.route) { inclusive = false }
        launchSingleTop = true
    }
}

/** Keadaan yang ditandai di sidebar kasir, dibaca dari data di HP. */
@Composable
internal fun rememberKasirSidebarSignals(
    appContainer: AppContainer,
    user: SessionUser?,
    currentRoute: String?,
    offlineStatus: OfflineStatus,
): KasirSidebarSignals {
    val isCashier = user != null && !AppAccessPolicy.can(user, AppCapability.BACKOFFICE)
    val snapshot by remember(appContainer, isCashier) {
        if (isCashier) appContainer.syncMonitoringRepository.observeSnapshot() else flowOf(SyncMonitoringSnapshot())
    }.collectAsState(initial = SyncMonitoringSnapshot())
    val isShiftOpen by remember(appContainer, isCashier, user?.userId, user?.name) {
        if (isCashier) {
            appContainer.localDatabase.cashSessionDao().observeSessions()
                .map { sessions -> hasOpenShift(sessions, user?.userId ?: user?.name) }
                .distinctUntilChanged()
        } else {
            flowOf(null)
        }
    }.collectAsState(initial = null)
    // Pengaturan printer dibaca ulang setiap pindah halaman, jadi tandanya hilang sepulang dari Pengaturan.
    var isPrinterConfigured by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(appContainer, isCashier, currentRoute) {
        if (isCashier) {
            isPrinterConfigured = withContext(Dispatchers.IO) {
                appContainer.localAppSettingsDataSource.getDevicePreferences().isPrinterConfigured
            }
        }
    }
    return remember(user?.outletName, isPrinterConfigured, isShiftOpen, offlineStatus, snapshot) {
        KasirSidebarSignals(
            outletName = user?.outletName,
            isPrinterConfigured = isPrinterConfigured,
            isShiftOpen = isShiftOpen,
            unsentCount = offlineStatus.totalSyncBadgeCount,
            otherUsersUnsentCount = offlineStatus.otherUsersPendingSyncCount,
            sync = kasirSyncNotice(offlineStatus, snapshot),
        )
    }
}

internal fun hasOpenShift(sessions: List<LocalCashSessionEntity>, cashierId: String?): Boolean =
    sessions.any { session ->
        session.deletedAt == null &&
            session.status.trim().equals("OPEN", ignoreCase = true) &&
            session.cashierUserId == cashierId
    }
