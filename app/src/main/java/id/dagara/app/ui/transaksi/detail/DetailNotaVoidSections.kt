package id.dagara.app.ui.transaksi.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseVoid
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.detail.components.CorrectionActionRow
import id.dagara.app.ui.transaksi.detail.components.DetailKeyValueCard
import id.dagara.app.ui.transaksi.detail.components.DetailSectionTitle
import id.dagara.app.ui.transaksi.formatQtyClean
import java.time.LocalDate

@Immutable
internal data class VoidPurchaseActions(
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onReasonChange: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onDismissReminder: () -> Unit = {},
    /** Mencatat nota pengganti dari isi nota yang sudah batal. */
    val onRecordAgain: () -> Unit = {},
    /** Mencatat nota yang benar sebelum nota salah ini dibatalkan. */
    val onRecordCorrect: () -> Unit = {},
    val onOpenDebt: () -> Unit = {},
    val onAdjustStock: (productId: String) -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onOpenNote: () -> Unit = {},
)

/** Pembatalan yang belum pasti, atau ajakan membatalkan nota yang gantinya sudah dicatat. */
@Composable
internal fun DetailNotaVoidNotices(
    void: VoidPurchaseUiState,
    actions: VoidPurchaseActions,
    colors: DagaraColorTokens,
) {
    if (void.isUnconfirmed) {
        ProdukNoticeCard(
            title = "Pembatalan belum dipastikan",
            message = if (void.isOnline) {
                "Koneksi terputus sebelum server menjawab. Ketuk Periksa lagi untuk memastikannya."
            } else {
                "Koneksi terputus sebelum server menjawab. Sambungkan internet, lalu ketuk Periksa lagi."
            },
            isWarning = true,
            colors = colors,
            testTag = "detail-nota-void-unconfirmed",
            actionLabel = if (void.isBusy) "Memeriksa..." else "Periksa lagi",
            onAction = actions.onCheckAgain,
        )
        return
    }
    val replacement = void.replacementNumber ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.latarKuning)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)
            .testTag("detail-nota-void-reminder"),
    ) {
        Text(
            text = "Sekarang batalkan nota ini",
            style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Bold, colors.teksPeringatan),
        )
        Text(
            text = (if (replacement.isBlank()) "Nota yang benar" else "Nota yang benar ($replacement)") +
                " sudah tersimpan. Selama nota ini belum dibatalkan, barangnya terhitung dua kali.",
            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksPeringatan),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ReminderButton("Batalkan pembelian", colors, "detail-nota-void-reminder-open", actions.onOpen)
            ReminderButton("Tutup pengingat", colors, "detail-nota-void-reminder-dismiss", actions.onDismissReminder)
        }
    }
}

@Composable
private fun ReminderButton(label: String, colors: DagaraColorTokens, testTag: String, onClick: () -> Unit) =
    TextButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Text(text = label, style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksPeringatan))
    }

/** Siapa membatalkan nota ini, kapan, dan alasannya. */
@Composable
internal fun DetailNotaVoidInfo(
    void: PurchaseVoid,
    today: LocalDate,
    colors: DagaraColorTokens,
) {
    Column(
        modifier = Modifier.testTag("detail-nota-void-info"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailSectionTitle(title = "Pembatalan", colors = colors)
        DetailKeyValueCard(
            rows = buildList {
                void.voidNumber.takeIf(String::isNotBlank)?.let { add("No. pembatalan" to it) }
                void.reason.takeIf(String::isNotBlank)?.let { add("Alasan" to it) }
                void.voidedByName.takeIf(String::isNotBlank)?.let { add("Dibatalkan oleh" to it) }
                void.voidedAt.takeIf(String::isNotBlank)?.let { add("Waktu" to formatRelativeDateTime(it, today)) }
            },
            colors = colors,
        )
    }
}

/** Hasil sebenarnya pada stok, termasuk barang yang tidak ditarik karena sudah diopname. */
@Composable
internal fun DetailNotaVoidResult(
    purchase: PurchaseDetail,
    stockAfter: Map<String, StockAfterVoid>,
    canAdjustStock: Boolean,
    onAdjustStock: (String) -> Unit,
    colors: DagaraColorTokens,
) {
    val stocks = purchase.voidedStocks()
    if (purchase.void == null || stocks.isEmpty()) return
    Column(
        modifier = Modifier.testTag("detail-nota-void-result"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailSectionTitle(title = "Hasil pembatalan", colors = colors)
        ListCard(colors = colors) {
            stocks.forEachIndexed { index, stock ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                val after = stockAfter[stock.productId]
                val unit = (after?.unitName ?: purchase.baseUnitOf(stock.productId))?.let { " $it" }.orEmpty()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(stock.productName, style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                    Text(
                        text = if (stock.isRecounted) "Stok tidak diubah karena sudah diopname"
                        else "Stok dikurangi ${formatQtyClean(stock.quantity)}$unit",
                        style = keuanganTextStyle(
                            13.sp,
                            18.sp,
                            color = if (stock.isRecounted) colors.teksPeringatan else colors.teksKedua,
                            tabularNumbers = true,
                        ),
                    )
                    if (after != null) {
                        val cost = when {
                            after.averageCost == null -> ""
                            after.averageCost <= 0L -> " · HPP belum diisi"
                            else -> " · HPP ${formatRupiahFull(after.averageCost)}"
                        }
                        Text(
                            text = "Stok sekarang ${formatQtyClean(after.quantity)}$unit$cost",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                        )
                    }
                    if (stock.isRecounted && canAdjustStock) {
                        TextButton(
                            onClick = { onAdjustStock(stock.productId) },
                            modifier = Modifier.testTag("detail-nota-adjust-stock-${stock.productId}"),
                        ) {
                            Text("Sesuaikan stok", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
                        }
                    }
                }
            }
        }
        if (stocks.any(VoidedStock::isRecounted)) {
            ProdukNoticeCard(
                title = "Hitung lagi barang yang sudah diopname",
                message = "Stoknya tidak ditarik karena sudah dihitung ulang setelah nota ini. Cocokkan dengan jumlah di rak. " +
                    "Kalau nota ini dicatat ulang, stoknya akan bertambah lagi.",
                isWarning = true,
                colors = colors,
                testTag = "detail-nota-recounted",
            )
        }
    }
}

@Composable
internal fun DetailNotaCorrection(
    isVoided: Boolean,
    onVoid: () -> Unit,
    onRecordAgain: () -> Unit,
    colors: DagaraColorTokens,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailSectionTitle(title = "Koreksi", colors = colors)
        if (isVoided) {
            CorrectionActionRow(
                icon = Icons.Outlined.EditNote,
                label = "Catat ulang",
                tint = colors.teks,
                enabled = true,
                colors = colors,
                onClick = onRecordAgain,
                testTag = "detail-nota-record-again-row",
            )
        } else {
            CorrectionActionRow(
                icon = Icons.AutoMirrored.Outlined.Undo,
                label = "Batalkan pembelian",
                tint = colors.merah,
                enabled = true,
                colors = colors,
                onClick = onVoid,
                testTag = "detail-nota-void-btn",
            )
        }
    }
}

@Composable
internal fun DetailNotaBottomBar(
    label: String,
    icon: ImageVector,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(color = colors.permukaan, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = gutter, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                PrimarySheetButton(
                    label = label,
                    enabled = true,
                    colors = colors,
                    onClick = onClick,
                    testTag = testTag,
                    icon = icon,
                    height = 52.dp,
                    cornerRadius = 12.dp,
                    modifier = Modifier.widthIn(max = 880.dp),
                )
            }
        }
    }
}
