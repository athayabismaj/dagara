package id.dagara.app.ui.kasir.bayar

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.StoreQrisStatus
import id.dagara.app.ui.checkout.qrisAmount
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.bayar.components.BayarBottomBar
import id.dagara.app.ui.kasir.bayar.components.BayarCampur
import id.dagara.app.ui.kasir.bayar.components.BayarCard
import id.dagara.app.ui.kasir.bayar.components.BayarDp
import id.dagara.app.ui.kasir.bayar.components.BayarMethodGrid
import id.dagara.app.ui.kasir.bayar.components.BayarPengiriman
import id.dagara.app.ui.kasir.bayar.components.BayarQris
import id.dagara.app.ui.kasir.bayar.components.BayarTempo
import id.dagara.app.ui.kasir.bayar.components.BayarTransfer
import id.dagara.app.ui.kasir.bayar.components.BayarTunai
import id.dagara.app.ui.kasir.bayar.components.DISABLED_ALPHA
import id.dagara.app.ui.kasir.bayar.components.QrisTokoSheet
import id.dagara.app.ui.kasir.jual.KasirHeaderIcon
import id.dagara.app.ui.kasir.jual.KasirNoticeCard
import id.dagara.app.ui.kasir.jual.cartPaneWidth
import id.dagara.app.ui.kasir.jual.cartProblems
import id.dagara.app.ui.kasir.jual.summary
import id.dagara.app.ui.kasir.keranjang.KeranjangPaneHeader
import id.dagara.app.ui.kasir.keranjang.KeranjangReadOnly
import id.dagara.app.ui.kasir.keranjang.components.KeranjangSectionLabel
import id.dagara.app.ui.kasir.keranjang.withUnbrokenRupiah
import id.dagara.app.ui.kasir.shared.CheckoutFailureBoxes
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shell.LocalKasirHasRail
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pembayaran: total, enam cara bayar, isian cara bayar itu, dan pengiriman. Di tablet keranjangnya tetap terlihat di kanan. */
@Composable
internal fun BayarScreen(
    state: CheckoutUiState,
    actions: BayarActions,
    storeName: String,
    fleetOptions: List<String>,
    qrisImage: Bitmap?,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    var isQrisLarge by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar).testTag("bayar-layar")) {
        val isPhone = maxWidth < OwnerBerandaDimens.hpBreakpoint && !LocalKasirHasRail.current
        val paneWidth = cartPaneWidth(maxWidth, LocalConfiguration.current.screenWidthDp.dp)
        val bar = state.bayarBar()
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                BayarHeader(actions.onBack, colors)
                if (state.cartItems.isEmpty()) {
                    EmptyPayment(actions.onToKasir, colors, Modifier.weight(1f))
                } else {
                    BayarForm(
                        state = state,
                        actions = actions,
                        fleetOptions = fleetOptions,
                        qrisImage = qrisImage,
                        device = if (isPhone) "HP ini" else "tablet ini",
                        onEnlargeQris = { isQrisLarge = true },
                        now = now,
                        zone = zone,
                        colors = colors,
                        modifier = Modifier.weight(1f).then(if (isPhone) Modifier else Modifier.navigationBarsPadding().imePadding()),
                    )
                    if (isPhone) {
                        CheckoutFailureBoxes(state, actions.cart, colors, showFailure = state.priceChangeNotice == null)
                        BayarBottomBar(
                            bar,
                            actions,
                            colors,
                            Modifier
                                .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)
                                .background(colors.headerSidebarBilahBawah)
                                .navigationBarsPadding()
                                .imePadding(),
                        )
                    }
                }
            }
            if (!isPhone && state.cartItems.isNotEmpty()) {
                Box(Modifier.fillMaxHeight().width(1.dp).background(colors.garisHeader))
                Column(modifier = Modifier.width(paneWidth).fillMaxHeight().syncButtonObstacle(SyncObstacleKind.CONTENT_END)) {
                    Column(modifier = Modifier.background(colors.headerSidebarBilahBawah)) {
                        KeranjangPaneHeader(colors, Modifier.padding(bottom = 4.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                    }
                    KeranjangReadOnly(state, actions.onToKasir, colors, Modifier.weight(1f), actions.cart, now.toEpochMilli())
                    CheckoutFailureBoxes(state, actions.cart, colors, showFailure = state.priceChangeNotice == null)
                    BayarBottomBar(bar, actions, colors, Modifier.background(colors.headerSidebarBilahBawah).navigationBarsPadding().imePadding())
                }
            }
        }
        if (isQrisLarge && qrisImage != null && !state.isPaymentLocked) {
            QrisTokoSheet(
                image = qrisImage,
                storeName = storeName,
                amount = state.qrisAmount,
                canConfirm = bar is BayarBar.Ready,
                onConfirm = {
                    isQrisLarge = false
                    actions.onPay()
                },
                onDismiss = { isQrisLarge = false },
                colors = colors,
            )
        }
    }
}

@Composable
private fun BayarHeader(onBack: () -> Unit, colors: DagaraColorTokens) {
    Column(modifier = Modifier.background(colors.headerSidebarBilahBawah).syncButtonObstacle(SyncObstacleKind.HEADER).statusBarsPadding()) {
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            KasirHeaderIcon(KeuanganIcons.ChevronLeft, "Kembali", colors.teks, "bayar-kembali", onBack)
            Text(
                "Pembayaran",
                style = berandaTextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
    }
}

@Composable
private fun BayarForm(
    state: CheckoutUiState,
    actions: BayarActions,
    fleetOptions: List<String>,
    qrisImage: Bitmap?,
    device: String,
    onEnlargeQris: () -> Unit,
    now: Instant,
    zone: ZoneId,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    val enabled = !state.isPaymentLocked
    val credit = state.batasKredit(device, now, zone)
    val qris: @Composable () -> Unit = {
        BayarQris(
            image = qrisImage,
            isMissing = state.storeQris != StoreQrisStatus.READY,
            isDownloading = state.isQrisImageDownloading,
            amount = state.qrisAmount,
            device = device,
            enabled = enabled,
            onDownload = actions.onDownloadQris,
            onEnlarge = onEnlargeQris,
            colors = colors,
        )
    }
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).testTag("bayar-isi"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            PaymentNotice(state, actions.onToKasir, colors)
            TotalSection(state, colors)
            Column(modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeranjangSectionLabel("Metode pembayaran", colors, Modifier.padding(start = 4.dp))
                    BayarMethodGrid(state, enabled, actions.onSelectMethod, colors)
                }
                BayarCard("bayar-isian", colors) {
                    when (state.selectedPaymentMethod) {
                        PaymentMethod.TUNAI -> BayarTunai(state, enabled, actions, colors)
                        PaymentMethod.TRANSFER -> BayarTransfer(state, enabled, actions, colors)
                        PaymentMethod.QRIS -> qris()
                        PaymentMethod.HUTANG -> BayarTempo(state, credit, enabled, actions, colors)
                        PaymentMethod.DP -> BayarDp(state, credit, enabled, actions, colors)
                        PaymentMethod.CAMPUR -> BayarCampur(state, enabled, actions, colors, qris)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeranjangSectionLabel("Pengiriman", colors, Modifier.padding(start = 4.dp))
                    BayarCard("bayar-pengiriman", colors) { BayarPengiriman(state, fleetOptions, enabled, actions.delivery, colors) }
                }
            }
        }
    }
}

/** Hal yang harus diketahui kasir sebelum melanjutkan, di atas total. */
@Composable
private fun PaymentNotice(state: CheckoutUiState, onEditCart: () -> Unit, colors: DagaraColorTokens) {
    val change = state.priceChangeNotice
    val problem = state.cartProblems().summary()
    when {
        state.hasAmbiguousCheckout -> InfoCard(
            title = "Pembayaran belum pasti",
            message = "Belum ada jawaban dari Dagara, jadi belum tentu tersimpan. Jangan terima pembayaran lagi. Periksa dulu, atau tahan " +
                "pesanan ini supaya bisa melayani pembeli lain.",
            testTag = "bayar-belum-pasti",
            colors = colors,
        )
        problem != null -> KasirNoticeCard("Keranjang perlu diperbaiki", problem, "Ubah", onEditCart, "bayar-stok-kurang", colors)
        change != null -> InfoCard(
            title = "Total berubah",
            message = listOfNotNull(
                change.expectedTotal?.let { "Dari ${it.toBigDecimal().toRupiahText()}" },
                change.actualTotal?.let { "jadi ${it.toBigDecimal().toRupiahText()}" },
            ).joinToString(" ").ifEmpty { "Harga di toko baru saja diubah" }.withUnbrokenRupiah() +
                ". Belum ada yang tersimpan. Beri tahu pembeli, lalu selesaikan pembayaran lagi.",
            testTag = "bayar-total-berubah",
            colors = colors,
        )
    }
}

@Composable
private fun InfoCard(title: String, message: String, testTag: String, colors: DagaraColorTokens) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(testTag),
    ) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(KeuanganIcons.Alert, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Column {
                Text(title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true))
            }
        }
    }
}

@Composable
private fun TotalSection(state: CheckoutUiState, colors: DagaraColorTokens) {
    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Total tagihan", style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                Text(state.totalCaption(), style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true))
            }
            Text(
                state.finalTotal.toRupiahText().withUnbrokenRupiah(),
                textAlign = TextAlign.End,
                style = berandaTextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.testTag("bayar-total"),
            )
        }
        if (state.isDeliveryEnabled && state.deliveryFee.signum() > 0) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(vertical = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("bayar-ongkos-kirim")) {
                val style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teks, tabularNumbers = true)
                Text("Ongkos kirim (di luar total)", style = style, modifier = Modifier.weight(1f))
                Text(state.deliveryFee.toRupiahText(), style = style.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun EmptyPayment(onToKasir: () -> Unit, colors: DagaraColorTokens, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp).testTag("bayar-kosong"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(OwnerIcons.Cart, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(40.dp))
        Text("Keranjang kosong", style = berandaTextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = colors.teks))
        Text("Pilih produk dulu di halaman Kasir.", style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua))
        KasirOutlineButton("Ke Kasir", onToKasir, "bayar-ke-kasir", colors, Modifier.padding(top = 8.dp))
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun BayarScreenPreview() {
    DagaraTheme {
        BayarScreen(
            state = CheckoutUiState(
                cartItems = listOf(
                    CartItem("1", "Semen Tiga Roda 50kg", BigDecimal("64000"), BigDecimal("2.5"), unitName = "sak"),
                    CartItem("2", "Baja Ringan Kanal C75 0.75mm 6m", BigDecimal("105000"), BigDecimal.ONE, unitName = "batang"),
                ),
                finalTotal = BigDecimal("265000"),
                amountPaidInput = "265000",
                hasActiveCashSession = true,
                businessToday = LocalDate.of(2026, 12, 26),
            ),
            actions = BayarActions(),
            storeName = "Toko Bangunan Demo",
            fleetOptions = listOf("Pick-up toko"),
            qrisImage = null,
        )
    }
}
