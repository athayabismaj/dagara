package id.dagara.app.ui.piutang.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import id.dagara.app.ui.kasir.shared.KasirDangerButton
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.piutang.PiutangBayarUiState
import id.dagara.app.ui.piutang.PiutangPaymentMethod
import id.dagara.app.ui.piutang.ReceivingShift
import id.dagara.app.ui.piutang.samplePiutangBayarUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Yang dilakukan kasir setelah server menolak karena shift penerima uangnya sudah lama ditutup. */
internal data class ShiftChoiceActions(
    val onRecordInOpenShift: () -> Unit = {},
    val onAskNotToRecord: () -> Unit = {},
    val onKeepChoosing: () -> Unit = {},
    val onDoNotRecord: () -> Unit = {},
)

@Composable
internal fun PilihanShiftLamaCard(state: PiutangBayarUiState, actions: ShiftChoiceActions, colors: DagaraColorTokens) = Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.permukaan,
    border = BorderStroke(1.dp, colors.garis),
    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("piutang-bayar-shift-lama"),
) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text("Shift ini sudah lama ditutup", style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            Text(
                "${state.paymentInSentence} belum tersimpan. Shift yang menerima uangnya sudah terlalu lama ditutup, jadi cicilan ini tidak bisa " +
                    "masuk ke sana lagi. Kamu bisa mencatatnya di shift yang sekarang terbuka.",
                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            )
        }
        PrimarySheetButton(
            label = if (state.isSubmitting) "Menyimpan…" else "Catat di shift yang terbuka",
            enabled = state.canRecordInOpenShift,
            colors = colors,
            onClick = actions.onRecordInOpenShift,
            testTag = "piutang-bayar-catat-di-shift-terbuka",
            modifier = Modifier.fillMaxWidth(),
        )
        KasirOutlineButton(
            "Jangan catat", actions.onAskNotToRecord, "piutang-bayar-jangan-catat", colors,
            modifier = Modifier.fillMaxWidth(), enabled = !state.isSubmitting,
        )
    }
}

@Composable
internal fun JanganCatatSheet(state: PiutangBayarUiState, actions: ShiftChoiceActions, colors: DagaraColorTokens) = KasirSheet(
    title = "Jangan catat cicilan ini?",
    testTag = "piutang-bayar-konfirmasi-jangan-catat",
    onDismiss = actions.onKeepChoosing,
    colors = colors,
    footer = {
        KasirOutlineButton("Kembali", actions.onKeepChoosing, "piutang-bayar-jangan-catat-kembali", colors, modifier = Modifier.weight(1f))
        KasirDangerButton("Jangan catat", actions.onDoNotRecord, "piutang-bayar-jangan-catat-ya", colors, modifier = Modifier.weight(1f))
    },
) {
    Text("${state.paymentInSentence} tidak akan dicatat.", style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
    Text(
        "Uang yang sudah kamu terima harus dikembalikan ke pelanggan, atau dicatat ulang. Piutangnya tidak berkurang.",
        style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
    )
}

/** "Cicilan Pak Budi Rp 200.000". */
private val PiutangBayarUiState.paymentInSentence: String
    get() = "Cicilan ${customerName.ifBlank { "pelanggan ini" }} ${formatRupiahFull(enteredAmount)}"

@Preview(widthDp = 390)
@Composable
private fun PilihanShiftLamaPreview() = DagaraTheme {
    val state = samplePiutangBayarUiState().copy(
        method = PiutangPaymentMethod.TUNAI, shift = ReceivingShift.OPEN, isUncertain = true, needsShiftChoice = true,
    )
    PilihanShiftLamaCard(state, ShiftChoiceActions(), rememberDagaraColors())
}
