package id.dagara.app.ui.kasir.pengaturan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shell.KasirMenuCard
import id.dagara.app.ui.kasir.shell.KasirMenuEntry
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.kasir.shell.KasirRowStatus
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Halaman yang dibuka dari Pengaturan kasir, urut dari atas. */
internal enum class KasirPengaturanItem(val group: String, val title: String, val subtitle: String, val route: AppRoute) {
    PELANGGAN("Operasional", "Pelanggan", "Data dan riwayat belanja pelanggan", AppRoute.Customers),
    PENAWARAN("Operasional", "Penawaran (RAB)", "Penawaran harga yang disimpan", AppRoute.Quotations),
    PRINTER("Operasional", "Printer & pemindai", "Printer struk dan bunyi pemindai", AppRoute.CashierSettings),
    PROFIL("Akun", "Profil", "Kata sandi dan PIN", AppRoute.CashierProfile),
    KUNCI("Akun", "Kunci aplikasi", "Kapan aplikasi meminta PIN", AppRoute.AppLock),
    SINKRONISASI("Aplikasi", "Pengiriman data", "Kirim dan terima data", AppRoute.CashierSync),
    BANTUAN("Aplikasi", "Bantuan & tentang", "Salin info aplikasi dan versi", AppRoute.Help),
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

internal fun KasirPengaturanItem.status(signals: KasirSidebarSignals): KasirRowStatus? = when (this) {
    KasirPengaturanItem.PRINTER -> when {
        signals.isPrinterConfigured == false -> KasirRowStatus("Atur", KasirRowStatus.Tone.WARNING)
        signals.isPrinterFailing -> KasirRowStatus("Bermasalah", KasirRowStatus.Tone.WARNING)
        else -> null
    }
    KasirPengaturanItem.SINKRONISASI -> when (signals.sync.status) {
        KasirSyncStatus.TERKIRIM -> KasirRowStatus("Tersinkron", KasirRowStatus.Tone.OK)
        KasirSyncStatus.BELUM_TERKIRIM -> KasirRowStatus(
            label = if (signals.unsentCount > 0) "${signals.unsentCount} belum terkirim" else "Belum terkirim",
            tone = KasirRowStatus.Tone.WARNING,
        )
        KasirSyncStatus.MENGIRIM -> KasirRowStatus("Mengirim", KasirRowStatus.Tone.MUTED)
        KasirSyncStatus.OFFLINE -> KasirRowStatus("Offline", KasirRowStatus.Tone.WARNING)
        KasirSyncStatus.GAGAL -> KasirRowStatus("Gagal", KasirRowStatus.Tone.DANGER)
    }
    else -> null
}

private fun KasirPengaturanItem.subtitle(signals: KasirSidebarSignals): String =
    if (this == KasirPengaturanItem.SINKRONISASI) signals.sync.message.ifBlank { subtitle } else subtitle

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
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                items.groupBy(KasirPengaturanItem::group).forEach { (group, rows) ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = group,
                            style = berandaTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                            modifier = Modifier.semantics { heading() },
                        )
                        KasirMenuCard(
                            entries = rows.map { item ->
                                KasirMenuEntry(
                                    title = item.title,
                                    subtitle = item.subtitle(signals),
                                    icon = item.icon,
                                    testTag = "kasir-pengaturan-${item.name}",
                                    status = item.status(signals),
                                    onClick = { onOpen(item) },
                                )
                            },
                            colors = colors,
                        )
                    }
                }
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun KasirPengaturanPreview() {
    DagaraTheme {
        KasirPengaturanScreen(KasirPengaturanItem.entries, KasirSidebarSignals(isPrinterConfigured = false), {}, {})
    }
}
