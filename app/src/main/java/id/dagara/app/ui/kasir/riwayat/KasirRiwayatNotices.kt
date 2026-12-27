package id.dagara.app.ui.kasir.riwayat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.TransactionReversal
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.math.BigDecimal

internal fun KasirRiwayatUiState.hasNotices(uncertainOrderCount: Int): Boolean =
    unsentCount > 0 || uncertainReversals.isNotEmpty() || shiftNote != null || uncertainOrderCount > 0

/** Yang belum masuk hitungan server atau masih perlu dipastikan, tepat di bawah totalnya. */
@Composable
internal fun KasirRiwayatNotices(
    state: KasirRiwayatUiState,
    uncertainOrderCount: Int,
    onOpenSync: () -> Unit,
    onCheckOrders: () -> Unit,
    onOpenSale: (String) -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.shiftNote?.let { note ->
            Text(
                note,
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua),
                modifier = Modifier.testTag("kasir-riwayat-shift"),
            )
        }
        state.uncertainReversals.forEach { uncertain ->
            val noun = if (uncertain.reversal.type == ReversalType.VOID) "Pembatalan" else "Refund"
            KasirNoticeCard(
                title = "$noun belum pasti tersimpan",
                message = uncertain.reversal.receiptNumber?.let { "$it. Buka notanya, lalu ketuk Periksa lagi." } ?: "Buka notanya, lalu ketuk Periksa lagi.",
                actionLabel = "Buka",
                onAction = { onOpenSale(uncertain.reversal.transactionId) },
                testTag = "kasir-riwayat-koreksi-${uncertain.reversal.transactionId}",
                colors = colors,
            )
        }
        if (uncertainOrderCount > 0) {
            KasirNoticeCard(
                title = "$uncertainOrderCount pembayaran belum pasti tersimpan",
                message = "Periksa dulu supaya barangnya tidak terjual dua kali.",
                actionLabel = "Periksa",
                onAction = onCheckOrders,
                testTag = "kasir-riwayat-belum-pasti",
                colors = colors,
            )
        }
        if (state.unsentCount > 0) {
            KasirNoticeCard(
                title = "${state.unsentCount} transaksi belum terkirim",
                message = if (state.list.summary == null) "Totalnya ${state.unsentTotal.toRupiahText()}." else "${state.unsentTotal.toRupiahText()} belum termasuk di total penjualan.",
                actionLabel = "Lihat",
                onAction = onOpenSync,
                testTag = "kasir-riwayat-belum-terkirim",
                colors = colors,
            )
        }
    }
}

@Preview(widthDp = 360)
@Composable
private fun KasirRiwayatNoticesPreview() = DagaraTheme {
    KasirRiwayatNotices(
        state = KasirRiwayatUiState(
            list = RiwayatPenjualanUiState(),
            unsentCount = 2,
            unsentTotal = BigDecimal(185_000),
            uncertainReversals = listOf(UncertainReversal(TransactionReversal(ReversalType.VOID, "tx-1", "Salah barang", receiptNumber = "TRX-01-20261227-0004"), "void-mobile-1", 0)),
        ),
        uncertainOrderCount = 1,
        onOpenSync = {},
        onCheckOrders = {},
        onOpenSale = {},
    )
}
