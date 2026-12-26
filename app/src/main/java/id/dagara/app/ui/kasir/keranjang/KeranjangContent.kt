package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirJualIcons
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.KasirPrimaryButton
import id.dagara.app.ui.kasir.jual.KasirShiftNeeded
import id.dagara.app.ui.kasir.keranjang.components.KeranjangAlerts
import id.dagara.app.ui.kasir.keranjang.components.KeranjangCustomerCard
import id.dagara.app.ui.kasir.keranjang.components.KeranjangItemCard
import id.dagara.app.ui.kasir.keranjang.components.KeranjangLink
import id.dagara.app.ui.kasir.keranjang.components.KeranjangRincian
import id.dagara.app.ui.kasir.keranjang.components.KeranjangSectionLabel
import id.dagara.app.ui.kasir.keranjang.components.QuantityTypingGuard
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isi Keranjang di antara judul dan tombol bayar; satu untuk HP dan panel tablet, jadi keduanya tidak bisa berbeda. */
@Composable
internal fun KeranjangContent(
    state: CheckoutUiState,
    actions: KeranjangActions,
    guard: QuantityTypingGuard,
    emptyHint: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val rows = remember(state, nowMillis) { state.keranjangRows(nowMillis) }
    val isEditable = state.isCartEditable
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("keranjang-isi"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "pelanggan") {
            KeranjangCustomerCard(
                customer = state.selectedCustomer,
                onClick = actions.onPickCustomer.takeIf { isEditable },
                colors = colors,
                modifier = Modifier.widthIn(max = ContentMaxWidth).padding(bottom = 12.dp),
            )
        }
        if (rows.isEmpty()) {
            item(key = "kosong") { EmptyCart(state.heldCarts.size, emptyHint, actions.onOpenParked, colors) }
        } else {
            items(rows, key = { "barang-${it.cartItemId}" }) { row ->
                KeranjangItemCard(row, isEditable, guard, actions, colors, Modifier.widthIn(max = ContentMaxWidth))
            }
            item(key = "rincian") {
                Column(modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(top = 12.dp)) {
                    KeranjangSectionLabel("Rincian", colors, Modifier.padding(start = 4.dp, bottom = 8.dp))
                    KeranjangRincian(state.rincianRows(nowMillis), actions, colors, enabled = isEditable)
                }
            }
        }
    }
}

@Composable
private fun EmptyCart(parkedCount: Int, hint: String, onOpenParked: () -> Unit, colors: DagaraColorTokens) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp).testTag("keranjang-kosong"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(OwnerIcons.Cart, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(40.dp))
        Text("Keranjang kosong", style = berandaTextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = colors.teks))
        Text(hint, textAlign = TextAlign.Center, style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua))
        if (parkedCount > 0) {
            KasirOutlineButton("Lihat $parkedCount transaksi diparkir", onOpenParked, "keranjang-lihat-diparkir", colors, Modifier.padding(top = 8.dp))
        }
    }
}

/** Total dan tombol bayar. Selama ada barang yang kurang, sebabnya ditulis merah di samping total. */
@Composable
internal fun KeranjangFooter(bar: KasirPayBar, actions: KeranjangActions, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    if (bar == KasirPayBar.Hidden) return
    val focusManager = LocalFocusManager.current
    // Jumlah yang masih diketik diselesaikan dulu, supaya yang dibayar atau ditahan sama dengan yang tampil.
    fun finishTyping(action: () -> Unit) {
        focusManager.clearFocus()
        action()
    }
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        Surface(color = colors.headerSidebarBilahBawah, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (bar) {
                    KasirPayBar.Hidden -> Unit
                    is KasirPayBar.NeedShift -> KasirShiftNeeded(bar, actions.onOpenShift, colors)
                    is KasirPayBar.Pay -> {
                        FooterTotal(bar, colors)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KasirOutlineButton(
                                label = "Tahan",
                                onClick = { finishTyping(actions.onHold) },
                                testTag = "keranjang-tahan",
                                colors = colors,
                                modifier = Modifier.weight(0.8f).heightIn(min = 52.dp),
                                enabled = !bar.isBusy,
                                icon = KasirJualIcons.Hold,
                            )
                            KasirPrimaryButton(
                                label = if (bar.isUncertain) "Periksa lagi" else "Lanjut bayar",
                                onClick = { finishTyping(if (bar.isUncertain) actions.onRecheck else actions.onPay) },
                                colors = colors,
                                enabled = bar.isPayEnabled,
                                isBusy = bar.isBusy,
                                modifier = Modifier.weight(1.2f).testTag("keranjang-lanjut-bayar"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FooterTotal(bar: KasirPayBar.Pay, colors: DagaraColorTokens) {
    if (bar.isUncertain) {
        Text(
            "Pesanan ini belum pasti tersimpan. Periksa dulu sebelum melanjutkan.",
            style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksPeringatan),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("keranjang-belum-pasti"),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            bar.problemLabel ?: "Total · ${bar.kindCount} barang",
            style = berandaTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (bar.problemLabel == null) FontWeight.Normal else FontWeight.SemiBold,
                color = if (bar.problemLabel == null) colors.teksKedua else colors.merah,
                tabularNumbers = true,
            ),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }.testTag("keranjang-masalah"),
        )
        Text(
            bar.total.toRupiahText(),
            textAlign = TextAlign.End,
            style = berandaTextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("keranjang-total"),
        )
    }
}

/** Isi keranjang saat Pembayaran terbuka: hanya untuk dibaca. [onEdit] kembali ke Kasir. */
@Composable
internal fun KeranjangReadOnly(
    state: CheckoutUiState,
    onEdit: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** Pelanggan dan diskon nota masih bisa diubah dari sini. */
    actions: KeranjangActions? = null,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val rows = remember(state, nowMillis) { state.keranjangRows(nowMillis) }
    val editing = actions?.takeIf { state.isCartEditable }
    LazyColumn(modifier = modifier.fillMaxWidth().testTag("keranjang-baca"), contentPadding = PaddingValues(16.dp)) {
        item(key = "pelanggan") { KeranjangCustomerCard(state.selectedCustomer, onClick = editing?.onPickCustomer, colors = colors) }
        item(key = "jumlah") {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                KeranjangSectionLabel("${state.cartItems.productKindCount()} barang", colors, Modifier.weight(1f))
                if (state.isCartEditable) {
                    KeranjangLink("Ubah", "Ubah keranjang", enabled = true, testTag = "keranjang-ubah", colors = colors, onClick = onEdit)
                }
            }
        }
        item(key = "barang") {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.permukaan, border = BorderStroke(1.dp, colors.garis), modifier = Modifier.fillMaxWidth()) {
                Column {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        ReadOnlyRow(row, colors)
                    }
                }
            }
        }
        item(key = "rincian") {
            Column(modifier = Modifier.padding(top = 20.dp)) {
                KeranjangSectionLabel("Rincian", colors, Modifier.padding(start = 4.dp, bottom = 8.dp))
                KeranjangRincian(state.rincianRows(nowMillis), actions = editing, colors = colors)
            }
        }
    }
}

@Composable
private fun ReadOnlyRow(row: KeranjangRow, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).testTag("keranjang-baca-${row.cartItemId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.name, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
            val detail = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true)
            Text(row.amount, style = detail)
            row.discount?.let { Text(it.text, style = detail.copy(color = if (it.needsApproval) colors.teksPeringatan else colors.hijau)) }
            row.note?.let { Text("Catatan: $it", style = detail) }
            KeranjangAlerts(row.alerts, "keranjang-baca-tanda-${row.cartItemId}", colors)
        }
        Text(
            row.total,
            textAlign = TextAlign.End,
            style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true),
        )
    }
}

private val ContentMaxWidth: Dp = 640.dp
