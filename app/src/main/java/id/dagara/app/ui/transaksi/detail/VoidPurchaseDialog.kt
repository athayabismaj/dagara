package id.dagara.app.ui.transaksi.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatQtyClean
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import java.math.BigDecimal

/**
 * Konfirmasi pembatalan. Jumlah stok yang ditarik sengaja tidak dijanjikan di sini, karena barang yang sudah diopname
 * tidak ditarik; hasil sebenarnya tampil di detail nota sesudah berhasil.
 */
@Composable
internal fun VoidPurchaseDialog(
    purchase: PurchaseDetail,
    remainingDebt: BigDecimal,
    state: VoidPurchaseUiState,
    actions: VoidPurchaseActions,
    colors: DagaraColorTokens,
) {
    val scrollState = rememberScrollState()
    // Penolakan tampil di atas; tanpa ini tidak terlihat bila pengguna sedang mengisi alasan di bawah.
    LaunchedEffect(state.error, state.phase) {
        if (state.error != null || state.isUnconfirmed) scrollState.animateScrollTo(0)
    }
    Dialog(
        onDismissRequest = actions.onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.lapisanGelap)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = actions.onClose)
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .testTag("void-purchase-dialog"),
            ) {
                Column(modifier = Modifier.padding(top = 20.dp, bottom = 16.dp)) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("Batalkan pembelian ini?", style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks))
                        VoidErrorNotice(purchase, state, actions, colors)
                        Consequences(purchase, remainingDebt, colors)
                        ProdukFormField(
                            label = "Alasan pembatalan",
                            value = state.reason,
                            onValueChange = actions.onReasonChange,
                            colors = colors,
                            testTag = "void-purchase-reason",
                            style = ProdukFieldStyle(
                                placeholder = "Misalnya salah jumlah",
                                singleLine = false,
                                keyboardType = KeyboardType.Text,
                            ),
                            enabled = state.phase == VoidPhase.EDITING,
                            helper = { ProdukFieldNote("Wajib diisi, minimal $MIN_VOID_REASON karakter.", colors.teksKedua) },
                        )
                    }
                    DialogButtons(state, actions, colors)
                }
            }
        }
    }
}

@Composable
private fun Consequences(purchase: PurchaseDetail, remainingDebt: BigDecimal, colors: DagaraColorTokens) {
    val supplier = purchase.supplierName.ifBlank { "supplier" }
    val lines = buildList {
        add("Stok" to "Stok barang di nota ini akan disesuaikan. Barang yang sudah diopname setelah nota ini tidak ditarik.")
        add("Harga beli" to "Harga beli rata-rata (HPP) dihitung ulang seolah nota ini tidak pernah ada.")
        if (remainingDebt > BigDecimal.ZERO) {
            add("Hutang" to "Hutang ${formatRoundedRupiah(remainingDebt)} ke $supplier dihapus.")
        }
        if (purchase.amountPaid > BigDecimal.ZERO) {
            add(
                "Uang" to "${formatRoundedRupiah(purchase.amountPaid)} yang dibayar saat beli tidak kembali otomatis, " +
                    "dan kas laci tidak berubah. Urus pengembaliannya dengan supplier.",
            )
        }
        add("Laba" to "Laba dari penjualan yang sudah terjadi tidak berubah.")
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("void-purchase-consequences")) {
        Text(
            "Seluruh nota dibatalkan dan tidak bisa diaktifkan lagi.",
            style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
        )
        lines.forEach { (title, text) ->
            Column {
                Text(title, style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks))
                Text(text, style = keuanganTextStyle(13.sp, 19.sp, color = colors.teksKedua))
            }
        }
    }
}

@Composable
private fun VoidErrorNotice(
    purchase: PurchaseDetail,
    state: VoidPurchaseUiState,
    actions: VoidPurchaseActions,
    colors: DagaraColorTokens,
) {
    val tag = "void-purchase-error"
    if (state.isUnconfirmed) {
        val wait = (state.error as? VoidError.General)?.message
        ProdukNoticeCard(
            title = "Pembatalan belum dipastikan",
            message = wait ?: "Koneksi terputus sebelum server menjawab. Alasan dikunci supaya tidak dibatalkan dua kali. " +
                "Ketuk Periksa lagi untuk memastikannya.",
            isWarning = true,
            colors = colors,
            testTag = "void-purchase-unconfirmed",
        )
        return
    }
    when (val error = state.error) {
        null -> if (!state.isOnline) {
            ProdukNoticeCard(
                title = "Sedang offline",
                message = "Membatalkan pembelian butuh internet.",
                isWarning = true,
                colors = colors,
                testTag = "void-purchase-offline",
            )
        }
        is VoidError.General -> ProdukNoticeCard("Belum dibatalkan", error.message, isWarning = false, colors = colors, testTag = tag)
        is VoidError.StockShort -> ProdukNoticeCard(
            title = "Stok tidak cukup untuk dibatalkan",
            message = "Sebagian barangnya sudah terjual atau keluar." +
                error.items.joinToString("") { "\n• ${shortageText(it, purchase, state.baseUnits)}" } +
                "\nCatat dulu nota yang benar supaya stoknya cukup, lalu batalkan nota ini.",
            isWarning = false,
            colors = colors,
            testTag = tag,
            actionLabel = "Catat yang benar dulu",
            onAction = actions.onRecordCorrect,
        )
        is VoidError.HasPayments -> ProdukNoticeCard(
            title = "Hutang nota ini sudah dibayar",
            message = "Sudah dibayar" + error.paidAmount?.let { " ${formatRoundedRupiah(it)}" }.orEmpty() +
                ". Batalkan dulu pembayarannya di Hutang, lalu batalkan nota ini.",
            isWarning = false,
            colors = colors,
            testTag = tag,
            actionLabel = "Buka hutang",
            onAction = actions.onOpenDebt,
        )
        VoidError.NotFound -> ProdukNoticeCard(
            title = "Nota ini tidak ditemukan",
            message = "Mungkin datanya sudah berubah. Kembali ke riwayat dan muat ulang.",
            isWarning = false,
            colors = colors,
            testTag = tag,
            actionLabel = "Buka riwayat",
            onAction = actions.onOpenHistory,
        )
        VoidError.CheckNote -> ProdukNoticeCard(
            title = "Periksa nota ini dulu",
            message = "Pembatalan ini mungkin sudah tersimpan. Lihat status notanya dulu sebelum membatalkan lagi.",
            isWarning = true,
            colors = colors,
            testTag = tag,
            actionLabel = "Lihat nota",
            onAction = actions.onOpenNote,
        )
    }
}

private fun shortageText(shortage: VoidShortage, purchase: PurchaseDetail, baseUnits: Map<String, String>): String {
    val name = purchase.items.firstOrNull { it.productId == shortage.productId }?.productName?.takeIf(String::isNotBlank) ?: "Produk"
    val unit = (baseUnits[shortage.productId] ?: purchase.baseUnitOf(shortage.productId))?.let { " $it" }.orEmpty()
    return "$name: stok ${formatQtyClean(shortage.available)}$unit, perlu ${formatQtyClean(shortage.requested)}$unit"
}

@Composable
private fun DialogButtons(state: VoidPurchaseUiState, actions: VoidPurchaseActions, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        DialogButton("Kembali", !state.isBusy, Color.Transparent, colors.teks, "void-purchase-back", actions.onClose)
        if (state.isUnconfirmed) {
            DialogButton(
                label = if (state.isBusy) "Memeriksa..." else "Periksa lagi",
                enabled = !state.isBusy,
                background = if (state.isBusy) colors.garis else colors.tombolHijau,
                color = if (state.isBusy) colors.teksKedua else colors.teksTombolHijau,
                testTag = "void-purchase-check",
                onClick = actions.onCheckAgain,
            )
        } else {
            DialogButton(
                label = if (state.isBusy) "Membatalkan..." else "Batalkan pembelian",
                enabled = state.canSubmit,
                background = if (state.canSubmit) colors.tombolMerah else colors.garis,
                color = if (state.canSubmit) colors.teksTombolMerah else colors.teksKedua,
                testTag = "void-purchase-submit",
                onClick = actions.onSubmit,
            )
        }
    }
}

@Composable
private fun DialogButton(
    label: String,
    enabled: Boolean,
    background: Color,
    color: Color,
    testTag: String,
    onClick: () -> Unit,
) = Box(
    modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(background)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
) {
    Text(label, style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color))
}
