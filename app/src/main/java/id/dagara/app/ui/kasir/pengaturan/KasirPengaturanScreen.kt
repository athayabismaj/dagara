package id.dagara.app.ui.kasir.pengaturan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.remote.AppVersionInfo
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.kasir.shell.KasirMenuCard
import id.dagara.app.ui.kasir.shell.KasirMenuEntry
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.kasir.shell.KasirRowStatus
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.settings.SettingsRowValue
import id.dagara.app.ui.settings.printerValue
import id.dagara.app.ui.settings.screenLockValue
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Halaman yang dibuka dari Pengaturan kasir, urut dari atas. */
internal enum class KasirPengaturanItem(val title: String, val subtitle: String, val route: AppRoute) {
    PELANGGAN("Pelanggan", "Data dan riwayat belanja pelanggan", AppRoute.Customers),
    PENAWARAN("Penawaran (RAB)", "Penawaran harga yang disimpan", AppRoute.Quotations),
    PRINTER("Printer & pemindai", "Printer struk dan bunyi pemindai", AppRoute.CashierSettings),
    PROFIL("Profil", "Kata sandi dan PIN", AppRoute.CashierProfile),
    KUNCI("Kunci aplikasi", "Kapan aplikasi meminta PIN", AppRoute.AppLock),
    SINKRONISASI("Pengiriman data", "Kirim dan terima data", AppRoute.CashierSync),
    BANTUAN("Bantuan", "Hubungi kami dan versi aplikasi", AppRoute.Help),
    ;

    val icon: ImageVector
        get() = when (this) {
            PELANGGAN -> OwnerIcons.Customers
            PENAWARAN -> OwnerIcons.DocumentReport
            PRINTER -> OwnerIcons.Printer
            PROFIL -> OwnerIcons.UserSingle
            KUNCI -> Icons.Outlined.Lock
            SINKRONISASI -> OwnerIcons.SyncArrows
            BANTUAN -> Icons.AutoMirrored.Outlined.HelpOutline
        }

    companion object {
        /** Yang tampil sama dengan yang boleh dibuka: aturannya milik penjaga halaman. */
        fun visibleFor(user: SessionUser): List<KasirPengaturanItem> =
            entries.filter { AppRouteAccessPolicy.isAllowed(it.route.route, user) }
    }
}

/** Nilai sekarang di kanan baris; `null` = belum diketahui atau memang tidak punya nilai. */
internal fun KasirPengaturanItem.status(signals: KasirSidebarSignals, userName: String): KasirRowStatus? = when (this) {
    KasirPengaturanItem.PRINTER -> signals.device?.let { printerValue(it, signals.isPrinterFailing).toRowStatus() }
    KasirPengaturanItem.KUNCI -> signals.device?.let { screenLockValue(it, isOwner = false).toRowStatus() }
    KasirPengaturanItem.PROFIL -> userName.takeIf(String::isNotBlank)?.let { KasirRowStatus(it, KasirRowStatus.Tone.PLAIN) }
    KasirPengaturanItem.BANTUAN -> KasirRowStatus("Versi ${AppVersionInfo.versionName}", KasirRowStatus.Tone.PLAIN)
    KasirPengaturanItem.SINKRONISASI -> when (signals.sync.status) {
        KasirSyncStatus.TERKIRIM -> KasirRowStatus("Terkirim", KasirRowStatus.Tone.OK)
        KasirSyncStatus.BELUM_TERKIRIM -> KasirRowStatus(
            label = if (signals.unsentCount > 0) "${signals.unsentCount} belum terkirim" else "Belum terkirim",
            tone = KasirRowStatus.Tone.WARNING,
        )
        KasirSyncStatus.MENGIRIM -> KasirRowStatus("Mengirim", KasirRowStatus.Tone.MUTED)
        KasirSyncStatus.OFFLINE -> KasirRowStatus("Offline", KasirRowStatus.Tone.WARNING)
        KasirSyncStatus.GAGAL -> KasirRowStatus("Gagal", KasirRowStatus.Tone.DANGER)
    }
    KasirPengaturanItem.PELANGGAN, KasirPengaturanItem.PENAWARAN -> null
}

private fun SettingsRowValue.toRowStatus() = KasirRowStatus(
    label = text,
    tone = when (tone) {
        SettingsRowValue.Tone.PLAIN -> KasirRowStatus.Tone.PLAIN
        SettingsRowValue.Tone.OK -> KasirRowStatus.Tone.OK
        SettingsRowValue.Tone.WARNING -> KasirRowStatus.Tone.WARNING
    },
)

private fun KasirPengaturanItem.subtitle(signals: KasirSidebarSignals): String =
    signals.sync.message.takeIf {
        // Jumlah yang belum terkirim sudah tertulis di kanan baris.
        this == KasirPengaturanItem.SINKRONISASI && it.isNotBlank() && signals.sync.status != KasirSyncStatus.BELUM_TERKIRIM
    } ?: subtitle

@Composable
internal fun KasirPengaturanRoute(
    user: SessionUser,
    onBack: () -> Unit,
    onOpen: (AppRoute) -> Unit,
    onLogout: () -> Unit,
) {
    val colors = rememberDagaraColors()
    KasirSettingsShell(KasirSettingsUser(user.name, user.role, onLogout), colors) {
        KasirPengaturanScreen(
            items = KasirPengaturanItem.visibleFor(user),
            signals = LocalKasirSidebarSignals.current,
            userName = user.name,
            onBack = onBack,
            onOpen = { onOpen(it.route) },
            colors = colors,
        )
    }
}

@Composable
internal fun KasirPengaturanScreen(
    items: List<KasirPengaturanItem>,
    signals: KasirSidebarSignals,
    userName: String,
    onBack: () -> Unit,
    onOpen: (KasirPengaturanItem) -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp
        Column(modifier = Modifier.fillMaxSize()) {
            KasirPageHeader(title = "Pengaturan", isTablet = isTablet, onBack = onBack, colors = colors)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp)
                    .testTag("kasir-pengaturan"),
            ) {
                KasirMenuCard(
                    entries = items.map { item ->
                        KasirMenuEntry(
                            title = item.title,
                            subtitle = item.subtitle(signals),
                            icon = item.icon,
                            testTag = "kasir-pengaturan-${item.name}",
                            status = item.status(signals, userName),
                            onClick = { onOpen(item) },
                        )
                    },
                    colors = colors,
                )
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun KasirPengaturanPreview() {
    DagaraTheme {
        KasirPengaturanScreen(KasirPengaturanItem.entries, KasirSidebarSignals(device = DevicePreferences()), "Budi Santoso", {}, {})
    }
}
