package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.LoadedOrderNotice
import id.dagara.app.ui.checkout.PendingReorderConflict
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Nota lama disalin saat keranjang masih berisi. */
@Composable
internal fun KeranjangBerisiSheet(
    conflict: PendingReorderConflict,
    onHold: () -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirSheet(
        title = "Keranjang sudah berisi barang",
        testTag = "salin-nota",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            KasirOutlineButton("Tambahkan", onAdd, "salin-nota-tambah", colors, Modifier.weight(1f))
            PrimarySheetButton("Tahan yang sekarang", enabled = true, colors, onHold, "salin-nota-tahan", modifier = Modifier.weight(1f))
        },
    ) {
        KasirFieldNote(
            "${conflict.order.plan.items.size} barang dari nota ${conflict.receiptNumber} siap dimuat. Tahan yang sekarang memindahkan " +
                "isi keranjang ke Transaksi diparkir; Tambahkan menggabungkannya.",
            "salin-nota-keterangan",
            colors,
        )
        ProblemList(conflict.order.plan.problems, colors)
    }
}

/** Yang berubah saat nota lama atau penawaran dimuat, dan jalan membuka keranjang yang baru saja ditahan. */
@Composable
internal fun PesananDimuatSheet(
    notice: LoadedOrderNotice,
    onOpenParked: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirSheet(
        title = notice.title,
        testTag = "dimuat",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            if (notice.parkedNote != null) {
                KasirOutlineButton("Transaksi diparkir", onOpenParked, "dimuat-parkir", colors, Modifier.weight(1f))
            }
            PrimarySheetButton("Lanjut", enabled = true, colors, onDismiss, "dimuat-lanjut", modifier = Modifier.weight(1f))
        },
    ) {
        notice.parkedNote?.let {
            KasirFieldNote("Keranjang sebelumnya ditahan sebagai \"$it\". Isinya lengkap di Transaksi diparkir.", "dimuat-ditahan", colors)
        }
        notice.note?.let { KasirFieldNote(it, "dimuat-catatan", colors) }
        ProblemList(notice.problems, colors)
    }
}

/** Server menolak penawarannya saat dibayar, misalnya karena sudah jadi penjualan di tempat lain. */
@Composable
internal fun PenawaranDitolakSheet(
    quotationNumber: String?,
    onUseTodayPrices: () -> Unit,
    onEmptyCart: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirSheet(
        title = "Penawaran tidak bisa dijual",
        testTag = "penawaran-ditolak",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            KasirOutlineButton("Kosongkan", onEmptyCart, "penawaran-ditolak-kosongkan", colors, Modifier.weight(1f), contentColor = colors.merah)
            PrimarySheetButton(
                "Pakai harga hari ini", enabled = true, colors, onUseTodayPrices, "penawaran-ditolak-lanjut", modifier = Modifier.weight(1f),
            )
        },
    ) {
        KasirFieldNote(
            "${quotationNumber?.let { "Penawaran $it" } ?: "Penawaran ini"} mungkin sudah jadi penjualan atau dibatalkan. " +
                "Periksa Riwayat penjualan dulu supaya tidak terjual dua kali.",
            "penawaran-ditolak-sebab",
            colors,
        )
        KasirFieldNote(
            "Pakai harga hari ini melepas harga dan diskon penawarannya; barangnya tetap di keranjang.",
            "penawaran-ditolak-pilihan",
            colors,
        )
    }
}

@Composable
private fun ProblemList(problems: List<String>, colors: DagaraColorTokens) {
    if (problems.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("muat-masalah")) {
        problems.forEach { problem ->
            Text("• $problem", style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teks, tabularNumbers = true))
        }
    }
}

@Preview
@Composable
private fun PesananDimuatPreview() = DagaraTheme {
    PesananDimuatSheet(
        LoadedOrderNotice("Penawaran RAB-001 dimuat", listOf("Pipa PVC: nonaktif, tidak dimuat"), parkedNote = "Pesanan Pak Budi"), {}, {},
    )
}
