package id.dagara.app.ui.kasir.berhasil

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CompletedPayment
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.withUnbrokenRupiah
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shared.printProblemText
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.statussinkron.StatusSinkronIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Immutable
internal data class BerhasilActions(
    val onNewSale: () -> Unit = {},
    val onPrint: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onSetUpPrinter: () -> Unit = {},
    val onWhatsApp: () -> Unit = {},
    val onInvoice: () -> Unit = {},
    val onDeliveryNote: () -> Unit = {},
    val onOpenReceipt: () -> Unit = {},
)

/** Penjualan sudah tersimpan. Menutup lembar ini dengan cara apa pun sama dengan Transaksi baru. */
@Composable
internal fun PembayaranBerhasilSheet(
    sale: CompletedSale,
    state: PembayaranBerhasilUiState,
    actions: BerhasilActions,
    colors: DagaraColorTokens = rememberDagaraColors(),
    isTablet: Boolean = isTabletWidth(),
) {
    val receipt = state.receipt
    // Penjualan offline yang baru saja terkirim tidak lagi disebut "akan dikirim".
    val isUnsent = receipt?.isUnsent ?: sale.isOffline
    KasirSheet(
        title = "Pembayaran berhasil",
        testTag = "berhasil",
        onDismiss = actions.onNewSale,
        isTablet = isTablet,
        colors = colors,
        footer = {
            PrintButton(state, sale.receiptId != null, actions, colors, Modifier.weight(if (isLargeText()) 1.1f else 0.9f))
            PrimarySheetButton("Transaksi baru", enabled = true, colors, actions.onNewSale, "berhasil-transaksi-baru", modifier = Modifier.weight(1.1f))
        },
    ) {
        HeroCard(sale.hero(), colors)
        PrintNotice(state.print, colors)
        if (isUnsent) {
            InfoRow(
                StatusSinkronIcons.CloudOff,
                "Tersimpan di ${if (isTablet) "tablet" else "HP"} ini, akan dikirim saat online",
                null,
                colors.teksPeringatan,
                "berhasil-offline",
                colors,
            )
        }
        sale.warning?.let { InfoRow(KeuanganIcons.Alert, it, null, colors.teksPeringatan, "berhasil-peringatan", colors) }
        SaleRows(sale, colors)
        if (sale.hasDelivery) {
            InfoRow(OwnerIcons.Truck, "Surat jalan sudah terisi dan siap dicetak.", null, colors.teksKedua, "berhasil-surat-jalan-siap", colors)
        }
        DocumentButtons(isReady = receipt != null, hasReceipt = sale.receiptId != null, actions, colors)
        if (receipt == null && !state.isLoading && sale.receiptId != null) {
            KasirFieldNote("Isi struk belum bisa dimuat. Pembayarannya sudah tersimpan; tekan Coba lagi atau cetak dari Riwayat.", "berhasil-struk-gagal", colors)
        }
    }
}

@Composable
private fun isLargeText(): Boolean = LocalDensity.current.fontScale > 1.15f

@Composable
private fun PrintButton(state: PembayaranBerhasilUiState, hasReceipt: Boolean, actions: BerhasilActions, colors: DagaraColorTokens, modifier: Modifier) {
    val status = state.print.status
    val needsReload = state.receipt == null && !state.isLoading
    when {
        !hasReceipt -> Unit
        needsReload -> KasirOutlineButton("Coba lagi", actions.onReload, "berhasil-muat-lagi", colors, modifier)
        status == PrintStatus.NotConfigured -> KasirOutlineButton("Atur printer", actions.onSetUpPrinter, "berhasil-atur-printer", colors, modifier)
        else -> KasirOutlineButton(
            label = when {
                state.print.isWaitingForLabels -> "Tunggu…"
                status == PrintStatus.Printing -> "Mencetak…"
                state.print.wasSent || status is PrintStatus.Failed -> "Cetak ulang"
                else -> "Cetak struk"
            },
            onClick = actions.onPrint,
            testTag = "berhasil-cetak",
            colors = colors,
            modifier = modifier,
            enabled = state.receipt != null && !status.isBusy,
            // Dengan huruf besar tulisannya lebih penting daripada ikonnya.
            icon = KeuanganIcons.Printer.takeUnless { isLargeText() },
            contentColor = colors.tautan,
        )
    }
}

@Composable
private fun PrintNotice(print: SalePrint, colors: DagaraColorTokens) {
    val problem = print.problemText()
    if (print.isWaitingForLabels) {
        InfoRow(KeuanganIcons.Printer, WAITING_FOR_LABELS_TEXT, null, colors.teksKedua, "berhasil-menunggu-label", colors)
    } else if (problem != null) {
        val isUnset = print.status == PrintStatus.NotConfigured
        InfoRow(
            OwnerIcons.PrinterOff,
            problem.title,
            "Pembayaran sudah tersimpan. ${problem.message}",
            if (isUnset) colors.teksPeringatan else colors.merah,
            if (isUnset) "berhasil-printer-belum-diatur" else "berhasil-gagal-cetak",
            colors,
        )
    } else if (print.drawerProblem != null) {
        InfoRow(KeuanganIcons.Alert, "Laci tidak terbuka", printProblemText(print.drawerProblem), colors.teksPeringatan, "berhasil-laci", colors)
    }
}

@Composable
private fun HeroCard(hero: BerhasilHero, colors: DagaraColorTokens) {
    BerhasilCard("berhasil-utama", colors) {
        Column(modifier = Modifier.padding(16.dp)) {
            val small = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(hero.label, style = small, modifier = Modifier.weight(1f))
                Text(
                    hero.badge,
                    style = small.copy(fontWeight = FontWeight.SemiBold, color = if (hero.badge == "Lunas") colors.hijau else colors.teksPeringatan),
                )
            }
            Text(
                hero.amount.rupiah().withUnbrokenRupiah(),
                style = berandaTextStyle(fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("berhasil-angka"),
            )
            Text(hero.caption.withUnbrokenRupiah(), style = small)
        }
    }
}

@Composable
private fun SaleRows(sale: CompletedSale, colors: DagaraColorTokens) {
    val rows = listOfNotNull(
        "Pelanggan" to (sale.customerName ?: "Pelanggan umum"),
        "Metode" to sale.methodText().withUnbrokenRupiah(),
        sale.dueText()?.let { "Jatuh tempo" to it },
        if (sale.hasDelivery && sale.deliveryFee > 0) "Ongkos kirim" to "${sale.deliveryFee.rupiah().withUnbrokenRupiah()} (di luar total)" else null,
        "No. struk" to sale.receiptNumber,
    )
    BerhasilCard("berhasil-rincian", colors) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true)
                    Text(label, style = style)
                    Text(
                        value,
                        textAlign = TextAlign.End,
                        style = style.copy(color = colors.teks, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentButtons(isReady: Boolean, hasReceipt: Boolean, actions: BerhasilActions, colors: DagaraColorTokens) {
    if (!hasReceipt) return
    BerhasilCard("berhasil-dokumen", colors) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            DocumentButton(KeuanganIcons.Chat, "WhatsApp", "berhasil-whatsapp", isReady, actions.onWhatsApp, colors, Modifier.weight(1f))
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            DocumentButton(ProdukIcons.Document, "Faktur PDF", "berhasil-faktur", isReady, actions.onInvoice, colors, Modifier.weight(1f))
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            DocumentButton(OwnerIcons.Truck, "Surat jalan", "berhasil-surat-jalan", isReady, actions.onDeliveryNote, colors, Modifier.weight(1f))
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            DocumentButton(KeuanganIcons.Receipt, "Lihat struk", "berhasil-lihat-struk", true, actions.onOpenReceipt, colors, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DocumentButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    val tint = if (enabled) colors.teks else colors.teksContoh
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = Color.Transparent,
        modifier = modifier.fillMaxHeight().heightIn(min = 68.dp).semantics { role = Role.Button }.testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 1.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                label,
                textAlign = TextAlign.Center,
                style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint),
            )
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, message: String?, accent: Color, testTag: String, colors: DagaraColorTokens) {
    BerhasilCard(testTag, colors) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.padding(top = 1.dp).size(20.dp))
            Column {
                Text(
                    title,
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (accent == colors.merah) colors.merah else colors.teks,
                    ),
                )
                if (message != null) Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua))
            }
        }
    }
}

@Composable
private fun BerhasilCard(testTag: String, colors: DagaraColorTokens, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) { Box { content() } }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PembayaranBerhasilPreview() {
    DagaraTheme {
        PembayaranBerhasilSheet(
            sale = CompletedSale(
                orderId = "1",
                receiptNumber = "TRX-26122026-04-003",
                receiptId = "local:1",
                isOffline = true,
                paymentType = "PAID",
                payments = listOf(CompletedPayment("CASH", 400_000)),
                total = 395_000,
                change = 5_000,
            ),
            state = PembayaranBerhasilUiState(isLoading = true),
            actions = BerhasilActions(),
        )
    }
}
