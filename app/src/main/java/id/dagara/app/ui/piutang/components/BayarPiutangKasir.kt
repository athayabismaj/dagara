package id.dagara.app.ui.piutang.components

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
import id.dagara.app.ui.kasir.jual.KasirNoticeCard
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.piutang.PiutangBayarUiState
import id.dagara.app.ui.piutang.PiutangPaymentMethod
import id.dagara.app.ui.piutang.ReceivingShift
import id.dagara.app.ui.piutang.RemainingChange
import id.dagara.app.ui.piutang.destinationText
import id.dagara.app.ui.piutang.outcomeText
import id.dagara.app.ui.piutang.samplePiutangBayarUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Yang harus diketahui kasir sebelum mengisi: shiftnya, dan sisa piutang yang berubah. */
@Composable
internal fun BayarPiutangNotices(
    state: PiutangBayarUiState,
    onOpenShift: () -> Unit,
    onCheckShift: () -> Unit,
    colors: DagaraColorTokens,
    shiftChoice: ShiftChoiceActions = ShiftChoiceActions(),
) {
    if ((state.isUncertain && !state.needsShiftChoice) || state.isRecorded) return
    Column(modifier = Modifier.padding(bottom = if (state.hasNotices) 16.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.remainingChange?.let { change ->
            Text(
                "Sisa piutang berubah dari ${formatRupiahFull(change.before)} menjadi ${formatRupiahFull(change.after)}.",
                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksPeringatan),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("piutang-bayar-sisa-berubah"),
            )
        }
        if (state.needsShiftChoice) PilihanShiftLamaCard(state, shiftChoice, colors)
        if (!state.needsShiftNotice) return@Column
        val isChecking = state.isCheckingShift
        // Metode kiriman yang menunggu pilihan sudah terkunci.
        val otherMethods = if (state.needsShiftChoice) "" else " Transfer dan QRIS tetap bisa."
        when (state.shift) {
            ReceivingShift.CLOSED -> KasirNoticeCard(
                title = "Buka shift dulu untuk menerima tunai",
                message = "Uangnya dicatat di shift yang sedang terbuka.$otherMethods",
                actionLabel = "Buka shift",
                onAction = onOpenShift,
                testTag = "piutang-bayar-tanpa-shift",
                colors = colors,
            )
            ReceivingShift.NOT_SENT -> KasirNoticeCard(
                title = "Shift ini belum terkirim",
                message = "Cicilan tunai belum bisa disimpan karena shift ini belum terkirim. Isianmu tetap ada.$otherMethods",
                actionLabel = if (isChecking) "Mengirim…" else "Coba lagi",
                onAction = { if (!isChecking) onCheckShift() },
                testTag = "piutang-bayar-shift-belum-terkirim",
                colors = colors,
            )
            else -> KasirNoticeCard(
                title = "Shift belum bisa diperiksa",
                message = "Cicilan tunai belum bisa disimpan karena belum diketahui shift mana yang menerima uangnya. Isianmu tetap ada.$otherMethods",
                actionLabel = if (isChecking) "Memeriksa…" else "Coba lagi",
                onAction = { if (!isChecking) onCheckShift() },
                testTag = "piutang-bayar-shift-tidak-diketahui",
                colors = colors,
            )
        }
    }
}

private val PiutangBayarUiState.needsShiftNotice: Boolean
    get() = isOnline && method == PiutangPaymentMethod.TUNAI && shift in setOf(ReceivingShift.CLOSED, ReceivingShift.NOT_SENT, ReceivingShift.UNKNOWN)

private val PiutangBayarUiState.hasNotices: Boolean get() = remainingChange != null || needsShiftChoice || needsShiftNotice

/** Akibat pembayaran ini, tepat di bawah isiannya. */
@Composable
internal fun BayarPiutangOutcome(state: PiutangBayarUiState, colors: DagaraColorTokens) {
    val outcome = state.outcomeText()
    val destination = state.destinationText()
    if (outcome == null && destination == null) return
    Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        outcome?.let { Text(it, style = keuanganTextStyle(14.sp, 20.sp, color = colors.teks), modifier = Modifier.testTag("piutang-bayar-akibat")) }
        destination?.let {
            Text(it, style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks), modifier = Modifier.testTag("piutang-bayar-tujuan"))
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun BayarPiutangKasirPreview() = DagaraTheme {
    val colors = rememberDagaraColors()
    val state = samplePiutangBayarUiState().copy(method = PiutangPaymentMethod.TUNAI, shift = ReceivingShift.CLOSED, remainingChange = RemainingChange(900_000, 749_751))
    Column {
        BayarPiutangNotices(state, {}, {}, colors)
        BayarPiutangOutcome(state.copy(shift = ReceivingShift.OPEN), colors)
    }
}
