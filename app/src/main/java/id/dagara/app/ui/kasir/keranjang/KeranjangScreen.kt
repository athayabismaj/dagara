package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.barcode.hardwareBarcodeScanner
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirHeaderIcon
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.payBar
import id.dagara.app.ui.kasir.keranjang.components.KeranjangMenu
import id.dagara.app.ui.kasir.keranjang.components.QuantityTypingGuard
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shared.CheckoutFailureBoxes
import id.dagara.app.ui.kasir.shared.LastScanLine
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal

/** Keranjang di HP: satu halaman penuh. Di tablet isinya sama lewat [KeranjangPane]. */
@Composable
internal fun KeranjangScreen(
    state: CheckoutUiState,
    actions: KeranjangActions,
    onBack: () -> Unit,
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    val guard = remember { QuantityTypingGuard() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .hardwareBarcodeScanner(
                enabled = !LocalKasirTerkunci.current,
                onScannedInField = { code ->
                    guard.undo(code)
                    onScan(code)
                },
                onBarcodeScanned = onScan,
            )
            .testTag("keranjang-layar"),
    ) {
        Column(modifier = Modifier.background(colors.headerSidebarBilahBawah).syncButtonObstacle(SyncObstacleKind.HEADER).statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KasirHeaderIcon(KeuanganIcons.ChevronLeft, "Kembali ke Kasir", colors.teks, "keranjang-kembali", onBack)
                KeranjangTitle(colors, Modifier.weight(1f))
                KeranjangMenuFor(state, actions, colors)
            }
            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        }
        KeranjangContent(state, actions, guard, "Ketuk produk di halaman Kasir untuk menambahkan.", colors, Modifier.weight(1f))
        LastScanLine(state, colors)
        CheckoutFailureBoxes(state, actions, colors)
        KeranjangFooter(
            bar = state.payBar(),
            actions = actions,
            colors = colors,
            modifier = Modifier
                .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)
                .background(colors.headerSidebarBilahBawah)
                .navigationBarsPadding()
                .imePadding(),
        )
    }
}

/** Keranjang yang menetap di kanan tablet, di samping daftar produk. */
@Composable
internal fun KeranjangPane(
    state: CheckoutUiState,
    bar: KasirPayBar,
    actions: KeranjangActions,
    guard: QuantityTypingGuard,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.background(colors.latar).testTag("keranjang-panel")) {
        KeranjangPaneHeader(colors) { KeranjangMenuFor(state, actions, colors) }
        KeranjangContent(state, actions, guard, "Ketuk produk di kiri untuk menambahkan.", colors, Modifier.weight(1f))
        CheckoutFailureBoxes(state, actions, colors)
        Box(modifier = Modifier.background(colors.headerSidebarBilahBawah).navigationBarsPadding().imePadding()) {
            KeranjangFooter(bar, actions, colors)
        }
    }
}

@Composable
internal fun KeranjangPaneHeader(colors: DagaraColorTokens, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(
        modifier = modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 12.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeranjangTitle(colors, Modifier.weight(1f).padding(start = 4.dp))
        action()
    }
}

@Composable
private fun KeranjangTitle(colors: DagaraColorTokens, modifier: Modifier) {
    Text(
        "Keranjang",
        style = berandaTextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = colors.teks),
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun KeranjangMenuFor(state: CheckoutUiState, actions: KeranjangActions, colors: DagaraColorTokens) {
    val canChange = state.cartItems.isNotEmpty() && !state.hasAmbiguousCheckout && !state.isLoading
    KeranjangMenu(
        kindCount = state.cartItems.productKindCount(),
        canSaveQuotation = canChange,
        canClear = canChange && state.hasActiveCashSession,
        actions = actions,
        colors = colors,
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun KeranjangScreenPreview() {
    DagaraTheme {
        KeranjangScreen(
            state = CheckoutUiState(
                cartItems = listOf(
                    CartItem("1", "Semen Tiga Roda 50kg", BigDecimal("64000"), BigDecimal("2.5"), unitName = "sak"),
                    CartItem("2", "Baja Ringan Kanal C75 0.75mm 6m", BigDecimal("105000"), BigDecimal.ONE, unitName = "batang"),
                ),
                finalTotal = BigDecimal("265000"),
                hasActiveCashSession = true,
            ),
            actions = KeranjangActions(),
            onBack = {},
            onScan = {},
        )
    }
}
