package id.dagara.app.ui.kasir.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun KasirLaporanRoute(
    userName: String,
    role: String,
    onBack: () -> Unit,
    onLogout: () -> Unit,
) {
    val navigator = LocalKasirNavigator.current
    val capabilities = effectiveCapabilitiesFor(role)
    KasirShell(
        userName = userName,
        role = role,
        activeMenu = KasirMenu.LAPORAN,
        lockKey = "laporan",
        onLogout = onLogout,
    ) {
        KasirLaporanScreen(
            showSalesHistory = AppAccessPolicy.can(capabilities, AppCapability.OWN_TRANSACTIONS),
            showReceivables = AppAccessPolicy.can(capabilities, AppCapability.RECEIVABLES),
            onBack = onBack,
            onSalesHistoryClick = { navigator?.invoke(KasirTujuan.RIWAYAT) },
            onReceivablesClick = { navigator?.invoke(KasirTujuan.PIUTANG) },
        )
    }
}

/** Halaman Laporan kasir: jalan masuk ke Riwayat penjualan dan Piutang pelanggan. */
@Composable
internal fun KasirLaporanScreen(
    showSalesHistory: Boolean,
    showReceivables: Boolean,
    onBack: () -> Unit,
    onSalesHistoryClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp
        Column(modifier = Modifier.fillMaxSize()) {
            KasirPageHeader(title = "Laporan", isTablet = isTablet, onBack = onBack, colors = colors)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
            ) {
                KasirMenuCard(
                    entries = listOfNotNull(
                        KasirMenuEntry(
                            title = "Riwayat penjualan",
                            subtitle = "Struk dan total penjualan",
                            icon = OwnerIcons.Receipt,
                            testTag = "kasir-laporan-riwayat",
                            onClick = onSalesHistoryClick,
                        ).takeIf { showSalesHistory },
                        KasirMenuEntry(
                            title = "Piutang pelanggan",
                            subtitle = "Tagihan dan pembayaran pelanggan",
                            icon = KeuanganIcons.Inbox,
                            testTag = "kasir-laporan-piutang",
                            onClick = onReceivablesClick,
                        ).takeIf { showReceivables },
                    ),
                    colors = colors,
                )
            }
        }
    }
}

/** Header halaman kasir dengan tombol kembali. */
@Composable
internal fun KasirPageHeader(
    title: String,
    isTablet: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        modifier = modifier.fillMaxWidth().syncButtonObstacle(SyncObstacleKind.HEADER),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                    .padding(horizontal = if (isTablet) 20.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = "Kembali" }
                        .testTag("kasir-page-back"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(OwnerIcons.ChevronLeft, contentDescription = null, tint = colors.teks, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = title,
                    style = berandaTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                    modifier = Modifier.padding(start = 4.dp).semantics { heading() },
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        }
    }
}

@Preview(widthDp = 390, heightDp = 480)
@Composable
private fun KasirLaporanPreview() {
    DagaraTheme {
        KasirLaporanScreen(
            showSalesHistory = true,
            showReceivables = true,
            onBack = {},
            onSalesHistoryClick = {},
            onReceivablesClick = {},
        )
    }
}
