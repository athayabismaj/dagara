package id.dagara.app.ui.dashboard.cashier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell

/**
 * Tindakan khusus peran kasir untuk layar `Owner*` yang dipakai bersama.
 * `null` = layar dibuka pemilik.
 */
internal data class CashierScreenChrome(
    val activeDestination: CashierDestination,
    val onBack: () -> Unit,
    val onCustomersClick: () -> Unit,
    val onReceivablePaymentsClick: () -> Unit,
)

internal val LocalCashierScreenChrome = staticCompositionLocalOf<CashierScreenChrome?> { null }

/** Menu sidebar yang ditandai aktif untuk halaman kasir. */
internal fun CashierDestination.toKasirMenu(): KasirMenu = when (this) {
    CashierDestination.Dashboard,
    CashierDestination.Pos -> KasirMenu.KASIR
    CashierDestination.CashSession -> KasirMenu.KAS_SHIFT
    CashierDestination.TransactionHistory,
    CashierDestination.Receivables,
    CashierDestination.ReceivablePayments -> KasirMenu.LAPORAN
    CashierDestination.Customers,
    CashierDestination.SyncData,
    CashierDestination.Menu,
    CashierDestination.Profile,
    CashierDestination.Settings -> KasirMenu.PENGATURAN
}

/** Pembungkus layar `Owner*` saat dibuka kasir: sidebar, kunci layar, dan arah kembali. */
@Composable
internal fun CashierOwnerScreenHost(
    userName: String,
    role: String,
    activeDestination: CashierDestination,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onCustomersClick: (() -> Unit)? = null,
    onReceivablePaymentsClick: (() -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
    content: @Composable () -> Unit,
) {
    val adminNavigator = LocalAdminDestinationNavigator.current
    val chrome = CashierScreenChrome(
        activeDestination = activeDestination,
        onBack = onBack,
        onCustomersClick = onCustomersClick ?: { adminNavigator?.invoke(AdminDestination.Customers) ?: Unit },
        onReceivablePaymentsClick = onReceivablePaymentsClick
            ?: { adminNavigator?.invoke(AdminDestination.ReceivablePayments) ?: Unit },
    )
    KasirShell(
        userName = userName,
        role = role,
        activeMenu = activeDestination.toKasirMenu(),
        lockKey = "owner_host_${activeDestination.name}",
        onLogout = onLogout,
        onLockScreen = onLockScreen,
        pinUnlockService = pinUnlockService,
    ) {
        CompositionLocalProvider(LocalCashierScreenChrome provides chrome) { content() }
    }
}
