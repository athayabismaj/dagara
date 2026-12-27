package id.dagara.app.ui.kasir.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirNoticeCard
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.detail.OTHER_CASHIER_NOTE
import id.dagara.app.ui.transaksi.detail.components.CorrectionActionRow
import id.dagara.app.ui.transaksi.detail.components.DetailSectionTitle
import java.math.BigDecimal

internal class KoreksiActions(
    val onOpen: (ReversalType) -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onSendNow: () -> Unit = {},
    val onOpenShift: () -> Unit = {},
    val onOpenSync: () -> Unit = {},
    /** `null`: kasir tidak punya izin membuka piutang. */
    val onOpenReceivable: (() -> Unit)? = null,
    val onReload: () -> Unit = {},
)

/** Bagian Koreksi di Detail struk kasir. Yang belum bisa dilakukan dijelaskan di sini, sebelum pemilik memasukkan PIN. */
@Composable
internal fun KoreksiSection(
    koreksi: Koreksi,
    actions: KoreksiActions,
    modifier: Modifier = Modifier,
    /** Kiriman nota atau pemeriksaan sedang berjalan. */
    isBusy: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    if (koreksi == Koreksi.Hidden) return
    Column(modifier = modifier.fillMaxWidth().testTag("koreksi"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailSectionTitle(title = "Koreksi", colors = colors)
        when (koreksi) {
            Koreksi.Hidden -> Unit
            is Koreksi.Uncertain -> KasirNoticeCard(
                title = "${koreksi.type.noun} ini belum pasti tersimpan",
                message = "Jawabannya terputus. Periksa lagi sebelum mengembalikan uang; transaksinya tidak akan ${koreksi.type.verb} dua kali.",
                actionLabel = if (isBusy) "Memeriksa…" else "Periksa lagi",
                onAction = { if (!isBusy) actions.onCheckAgain() },
                testTag = "koreksi-belum-pasti",
                colors = colors,
            )
            Koreksi.NotSent -> KasirNoticeCard(
                title = "Transaksi belum terkirim",
                message = "Bisa dibatalkan atau direfund setelah transaksinya terkirim.",
                actionLabel = if (isBusy) "Mengirim…" else "Kirim sekarang",
                onAction = { if (!isBusy) actions.onSendNow() },
                testTag = "koreksi-belum-terkirim",
                colors = colors,
            )
            Koreksi.ShiftNotSent -> KasirNoticeCard(
                title = "Shift ini belum terkirim",
                message = "Transaksi bisa direfund setelah shiftnya terkirim.",
                actionLabel = "Lihat",
                onAction = actions.onOpenSync,
                testTag = "koreksi-shift-belum-terkirim",
                colors = colors,
            )
            Koreksi.NoShift -> KasirNoticeCard(
                title = "Buka shift dulu untuk refund",
                message = "Uang yang dikembalikan dicatat di shift yang sedang terbuka.",
                actionLabel = "Buka shift",
                onAction = actions.onOpenShift,
                testTag = "koreksi-tanpa-shift",
                colors = colors,
            )
            Koreksi.InReview -> KoreksiExplanation("Menunggu keputusan pemilik, jadi belum bisa dibatalkan atau direfund.", "koreksi-ditinjau", colors)
            Koreksi.OtherCashier -> KoreksiExplanation(OTHER_CASHIER_NOTE, "koreksi-kasir-lain", colors)
            is Koreksi.HasInstallments -> InstallmentSteps(koreksi.paid, actions, colors)
            is Koreksi.Allowed -> {
                if (koreksi.canVoid) {
                    CorrectionActionRow(
                        icon = Icons.AutoMirrored.Outlined.Undo, label = "Batalkan transaksi", tint = colors.merah, enabled = true, colors = colors,
                        onClick = { actions.onOpen(ReversalType.VOID) }, testTag = "detail-struk-void-btn",
                    )
                }
                CorrectionActionRow(
                    icon = Icons.Outlined.Outbox, label = "Refund", tint = colors.teks, enabled = true, colors = colors,
                    onClick = { actions.onOpen(ReversalType.REFUND) }, testTag = "detail-struk-refund-btn",
                )
                KasirFieldNote(
                    if (koreksi.canVoid) "Keduanya perlu persetujuan pemilik." else "Shift transaksi ini sudah ditutup, jadi hanya bisa direfund. Perlu persetujuan pemilik.",
                    "koreksi-keterangan",
                    colors,
                )
            }
        }
    }
}

/** Server menolak nota yang cicilannya belum dibatalkan, dan hanya pemilik yang bisa membatalkan cicilan. */
@Composable
private fun InstallmentSteps(paid: BigDecimal, actions: KoreksiActions, colors: DagaraColorTokens) = KoreksiCard("koreksi-sudah-dicicil", colors) {
    Text(
        "Nota ini sudah dicicil ${paid.toRupiahText()}",
        style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true),
    )
    listOf(
        "1. Minta pemilik membatalkan cicilannya di Piutang, bagian Pembayaran.",
        "2. Setelah itu, batalkan atau refund transaksi ini di sini.",
    ).forEach { step -> Text(step, style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua)) }
    Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.onOpenReceivable?.let { KasirOutlineButton("Lihat piutang", it, "koreksi-lihat-piutang", colors, Modifier.weight(1f)) }
        KasirOutlineButton("Muat ulang", actions.onReload, "koreksi-muat-ulang", colors, Modifier.weight(1f))
    }
}

@Composable
private fun KoreksiExplanation(text: String, testTag: String, colors: DagaraColorTokens) = KoreksiCard(testTag, colors) {
    Text(text, style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teks))
}

@Composable
private fun KoreksiCard(testTag: String, colors: DagaraColorTokens, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

internal val ReversalType.noun: String get() = if (this == ReversalType.VOID) "Pembatalan" else "Refund"
internal val ReversalType.verb: String get() = if (this == ReversalType.VOID) "dibatalkan" else "direfund"

@Preview(widthDp = 390)
@Composable
private fun KoreksiSectionPreview() = DagaraTheme {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        KoreksiSection(Koreksi.Allowed(canVoid = true), KoreksiActions())
        KoreksiSection(Koreksi.HasInstallments(BigDecimal(200_000)), KoreksiActions(onOpenReceivable = {}))
        KoreksiSection(Koreksi.Uncertain(ReversalType.REFUND), KoreksiActions())
    }
}
