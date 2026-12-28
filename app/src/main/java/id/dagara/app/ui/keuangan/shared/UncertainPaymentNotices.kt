package id.dagara.app.ui.keuangan.shared

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens

/** Pembayaran yang belum pasti beserta nama pelanggan atau suppliernya; nama null selama belum diketahui. */
data class UncertainPaymentNotice(val payment: UncertainDebtPayment, val partyName: String?)

internal fun List<UncertainPaymentNotice>.withName(partyId: String, name: String): List<UncertainPaymentNotice> =
    map { if (it.payment.payment.partyId == partyId) it.copy(partyName = name) else it }

internal val DebtPayment.methodLabel: String
    get() = TagihanPaymentMethod.entries.firstOrNull { it.apiValue == method }?.label ?: method

/**
 * Satu-satunya jalan kembali ke pembayaran yang belum pasti bila tagihannya ternyata sudah lunas: pelanggan atau supplier itu tidak
 * ada lagi di daftar. Tidak menambah apa pun ke layar bila semua pembayaran sudah pasti.
 */
internal fun LazyListScope.uncertainPaymentNotices(
    notices: List<UncertainPaymentNotice>,
    unknownName: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onOpen: (partyId: String) -> Unit,
) {
    notices.forEach { notice ->
        val payment = notice.payment.payment
        item(key = "belum-pasti-${payment.partyId}") {
            ProdukNoticeCard(
                title = "Pembayaran belum pasti tersimpan",
                message = "${notice.partyName ?: unknownName} · ${formatRupiahFull(payment.amount)} · ${payment.methodLabel}. Jangan dicatat ulang.",
                isWarning = true,
                colors = colors,
                testTag = "$testTagPrefix-belum-pasti-${payment.partyId}",
                modifier = Modifier.padding(start = gutter, end = gutter, bottom = 16.dp),
                actionLabel = "Buka pembayaran",
                onAction = { onOpen(payment.partyId) },
            )
        }
    }
}

/** Pembayaran sebelumnya hanya bisa dipastikan lewat riwayatnya, jadi riwayat itu dibuka langsung dari sini. */
@Composable
internal fun TagihanCheckHistoryNotice(message: String, onOpenHistory: () -> Unit, colors: DagaraColorTokens, testTag: String) = ProdukNoticeCard(
    title = "Periksa riwayat dulu",
    message = message,
    isWarning = true,
    colors = colors,
    testTag = testTag,
    modifier = Modifier.padding(bottom = 16.dp),
    actionLabel = "Lihat pembayaran",
    onAction = onOpenHistory,
)
