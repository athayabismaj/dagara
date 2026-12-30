package id.dagara.app.ui.kasir.penawaran

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.DetailCard
import id.dagara.app.ui.kasir.shared.DetailHeading
import id.dagara.app.ui.kasir.shared.DetailLine
import id.dagara.app.ui.kasir.shared.KasirDangerButton
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.quotations.QuotationDocumentLine
import id.dagara.app.ui.quotations.toDocument
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

internal class PenawaranDetailActions(
    val onRetry: () -> Unit = {},
    val onShare: (QuotationDetail) -> Unit = {},
    val onPrint: (QuotationDetail) -> Unit = {},
    val onLoadToCart: (QuotationDetail) -> Unit = {},
    val onAskCancel: (Boolean) -> Unit = {},
    val onCancel: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** Isinya disusun dari dokumen yang sama dengan PDF dan WhatsApp, jadi angkanya tidak bisa berbeda. */
@Composable
internal fun PenawaranDetailSheet(detail: PenawaranDetail, actions: PenawaranDetailActions, colors: DagaraColorTokens = rememberDagaraColors()) {
    val quotation = detail.quotation
    if (detail.isConfirmingCancel && quotation != null) {
        BatalkanPenawaranSheet(quotation, actions, colors)
        return
    }
    KasirSheet(
        title = "Detail penawaran",
        testTag = "penawaran-detail",
        onDismiss = actions.onDismiss,
        colors = colors,
        footer = if (quotation == null || !quotation.effectiveStatus.isOpen) null else {
            {
                KasirOutlineButton(
                    "Batalkan", { actions.onAskCancel(true) }, "penawaran-batalkan", colors, Modifier.weight(1f),
                    enabled = !detail.isChanging, contentColor = colors.merah,
                )
                PrimarySheetButton(
                    "Muat ke keranjang", enabled = !detail.isChanging, colors, { actions.onLoadToCart(quotation) }, "penawaran-muat",
                    modifier = Modifier.weight(1.4f),
                )
            }
        },
    ) {
        when {
            quotation != null -> PenawaranContent(quotation, detail.isChanging, actions, colors)
            detail.isLoading -> repeat(3) {
                SkeletonBox(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag("penawaran-detail-memuat"), shape = RoundedCornerShape(12.dp))
            }
        }
        detail.actionError?.let { KasirFieldNote(it, "penawaran-aksi-gagal", colors, isError = true) }
        detail.error?.let {
            KasirFieldNote(it, "penawaran-detail-gagal", colors, isError = true)
            KasirOutlineButton("Coba lagi", actions.onRetry, "penawaran-detail-coba-lagi", colors)
        }
    }
}

@Composable
private fun PenawaranContent(quotation: QuotationDetail, isChanging: Boolean, actions: PenawaranDetailActions, colors: DagaraColorTokens) {
    val document = remember(quotation) { quotation.toDocument("") }
    val status = quotation.effectiveStatus
    DetailHeading(quotation.displayCustomer, "${quotation.quotationNumber} · ${document.header.first { it.label == "Tanggal" }.value}", colors) {
        Icon(OwnerIcons.DocumentReport, contentDescription = null, tint = colors.hijau, modifier = Modifier.size(22.dp))
    }
    when (status) {
        PenawaranStatus.EXPIRED ->
            KasirFieldNote("Masa berlakunya sudah habis. Harga dan diskon mengikuti hari ini.", "penawaran-kedaluwarsa", colors, isError = true)
        PenawaranStatus.CONVERTED -> KasirFieldNote(
            quotation.convertedReceiptNumber?.let { "Sudah jadi penjualan dengan nota $it." } ?: "Sudah jadi penjualan.", "penawaran-terjual", colors,
        )
        PenawaranStatus.CANCELLED -> KasirFieldNote("Penawaran ini sudah dibatalkan.", "penawaran-batal", colors)
        PenawaranStatus.DRAFT, PenawaranStatus.SENT -> Unit
    }
    DetailCard(
        listOf(
            { DetailLine("Status", status.label, colors, Modifier.testTag("penawaran-detail-status"), valueColor = status.color(colors)) },
            { DetailLine("Berlaku sampai", document.validUntil, colors) },
        ),
        colors,
    )
    DetailCard(document.lines.map { line -> { ItemRow(line, colors) } }, colors, Modifier.testTag("penawaran-barang"))
    DetailCard(
        document.amounts.map { field -> @Composable { DetailLine(field.label, field.value, colors) } } +
            @Composable { DetailLine("Total", document.total, colors, Modifier.testTag("penawaran-total"), isTotal = true) },
        colors,
    )
    document.notes?.let { KasirFieldNote("Catatan: $it", "penawaran-catatan", colors) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KasirOutlineButton(
            "WhatsApp", { actions.onShare(quotation) }, "penawaran-bagikan", colors, Modifier.weight(1f), !isChanging, KeuanganIcons.Chat,
        )
        KasirOutlineButton("Cetak PDF", { actions.onPrint(quotation) }, "penawaran-cetak", colors, Modifier.weight(1f), icon = OwnerIcons.Printer)
    }
}

@Composable
private fun ItemRow(line: QuotationDocumentLine, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(line.name, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            val small = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true)
            Text("${line.quantity} × ${line.unitPrice}", style = small)
            line.discount?.let { Text("Potongan $it", style = small) }
            line.note?.let { Text(it, style = small) }
        }
        Text(line.amount, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true))
    }
}

@Composable
private fun BatalkanPenawaranSheet(quotation: QuotationDetail, actions: PenawaranDetailActions, colors: DagaraColorTokens) {
    KasirSheet(
        title = "Batalkan penawaran?",
        testTag = "penawaran-konfirmasi-batal",
        onDismiss = { actions.onAskCancel(false) },
        colors = colors,
        footer = {
            KasirOutlineButton("Kembali", { actions.onAskCancel(false) }, "penawaran-batal-kembali", colors, Modifier.weight(1f))
            KasirDangerButton("Batalkan", actions.onCancel, "penawaran-batal-ya", colors, Modifier.weight(1f))
        },
    ) {
        KasirFieldNote(
            "${quotation.quotationNumber} untuk ${quotation.displayCustomer} tidak bisa dijual lagi, tetapi tetap terlihat di daftar. " +
                "Pembatalan tidak bisa diurungkan.",
            "penawaran-batal-keterangan",
            colors,
        )
    }
}

internal val QuotationDetail.displayCustomer: String get() = customerName?.trim()?.ifEmpty { null } ?: "Pelanggan umum"
