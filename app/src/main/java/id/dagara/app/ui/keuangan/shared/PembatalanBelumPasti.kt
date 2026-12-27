package id.dagara.app.ui.keuangan.shared

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isi kiriman yang belum pasti: hanya bisa diperiksa, tidak bisa diubah. */
@Composable
internal fun PembatalanBelumPasti(colors: DagaraColorTokens, testTagPrefix: String, cashSource: String? = null) {
    ProdukNoticeCard(
        title = "Belum pasti dibatalkan",
        message = listOfNotNull(
            "Internet terputus saat pembatalan dikirim. Ketuk Periksa lagi untuk memastikannya.",
            cashSource?.let { "Uang diambil dari: ${it.replaceFirstChar(Char::lowercase)}." },
        ).joinToString(" "),
        isWarning = true,
        colors = colors,
        testTag = "$testTagPrefix-batal-belum-pasti",
    )
}

/** Jalan kembali ke pembatalan yang belum pasti, juga setelah aplikasi ditutup. */
internal fun LazyListScope.uncertainCancellationNotices(
    notices: List<UncertainInstallmentCancellation>,
    gutter: Dp,
    colors: DagaraColorTokens,
    onOpen: (paymentId: String) -> Unit,
    testTagPrefix: String = "piutang",
) {
    notices.forEach { notice ->
        val cancellation = notice.cancellation
        item(key = "batal-belum-pasti-${cancellation.paymentId}") {
            ProdukNoticeCard(
                title = "Pembatalan belum pasti tersimpan",
                message = "${cancellation.partyName} · ${formatRupiahFull(cancellation.amount)}. Periksa dulu sebelum mencatat yang lain.",
                isWarning = true,
                colors = colors,
                testTag = "$testTagPrefix-batal-belum-pasti-${cancellation.paymentId}",
                modifier = Modifier.padding(start = gutter, end = gutter, bottom = 16.dp),
                actionLabel = "Buka pembatalan",
                onAction = { onOpen(cancellation.paymentId) },
            )
        }
    }
}
