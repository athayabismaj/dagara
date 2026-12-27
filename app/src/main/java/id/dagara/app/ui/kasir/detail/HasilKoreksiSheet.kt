package id.dagara.app.ui.kasir.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shift.components.ShiftCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.detail.ReversalDone
import java.math.BigDecimal

/** Hasil yang sudah pasti. Tetap terbuka sampai ditutup, karena kasir masih harus mengembalikan uangnya. */
@Composable
internal fun HasilKoreksiSheet(done: ReversalDone, onDismiss: () -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    val total = done.returned.sumOf { it.amount }
    KasirSheet(
        title = "Transaksi ${done.type.verb}",
        testTag = "koreksi-hasil",
        onDismiss = onDismiss,
        colors = colors,
        footer = { PrimarySheetButton("Selesai", enabled = true, colors, onDismiss, "koreksi-hasil-selesai", modifier = Modifier.weight(1f)) },
    ) {
        Text(
            when {
                done.isByOther -> "Transaksi ini sudah ${done.type.verb} sebelumnya, bukan dari kiriman ini. Laci tidak dibuka, jadi jangan kembalikan uangnya dua kali."
                done.wasUncertain -> "${done.type.noun} sebelumnya ternyata berhasil."
                else -> "${done.type.noun} sudah tersimpan."
            },
            style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = colors.teks),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("koreksi-hasil-kabar"),
        )
        if (done.isByOther) return@KasirSheet
        if (total.signum() == 0) {
            Text("Tidak ada uang yang perlu dikembalikan.", style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
            return@KasirSheet
        }
        ShiftCard(colors, Modifier.testTag("koreksi-hasil-uang")) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kembalikan ke pembeli", style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
                Text(
                    total.toRupiahText(),
                    style = berandaTextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                )
                MoneyRows(done.returned, colors, showTotal = false)
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 520)
@Composable
private fun HasilKoreksiSheetPreview() = DagaraTheme {
    HasilKoreksiSheet(
        ReversalDone(ReversalType.VOID, listOf(ReturnedMoney("CASH", BigDecimal(60_000)), ReturnedMoney("TRANSFER", BigDecimal(40_000))), wasUncertain = true),
        onDismiss = {},
    )
}
