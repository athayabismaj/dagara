package id.dagara.app.ui.piutang.bukti

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.PaidNote
import id.dagara.app.data.model.paidNotes
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shift.components.ShiftCard
import id.dagara.app.ui.kasir.shift.components.smallStyle
import id.dagara.app.ui.kasir.shift.components.titleStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.paymentMethodDisplay
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Pembayaran yang baru saja disimpan, dari jawaban server; dipakai selama buktinya belum termuat. */
@Immutable
internal data class RecordedPayment(val customerName: String, val amount: Long, val method: String, val notes: List<PaidNote>)

@Immutable
internal class BuktiBayarActions(
    val onPrint: () -> Unit = {},
    val onWhatsApp: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onSetUpPrinter: () -> Unit = {},
    val onDone: () -> Unit = {},
)

/** "Pembayaran dicatat" setelah menyimpan ([recorded] terisi), atau "Bukti bayar" dari riwayat. */
@Composable
internal fun BuktiBayarSheet(
    state: BuktiBayarUiState,
    recorded: RecordedPayment?,
    isJustRecorded: Boolean,
    actions: BuktiBayarActions,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val payment = state.proof?.payment
    val info = payment?.let { RecordedPayment(it.customerName, it.amount.toLong(), it.method, it.paidNotes()) } ?: recorded
    KasirSheet(
        title = if (isJustRecorded) "Pembayaran dicatat" else "Bukti bayar",
        testTag = "bukti-bayar",
        onDismiss = actions.onDone,
        colors = colors,
        footer = { PrimarySheetButton("Selesai", enabled = true, colors, actions.onDone, "bukti-bayar-selesai", modifier = Modifier.weight(1f)) },
    ) {
        if (info != null) PaymentCard(info, isReversed = payment?.isReversed == true, colors)
        when {
            state.debt != null -> DebtText(state.debt, colors)
            state.isLoading -> Text("Memuat bukti…", style = smallStyle(colors), modifier = Modifier.testTag("bukti-bayar-memuat"))
            state.hasLoadFailed -> LoadProblem(isJustRecorded, actions.onReload, colors)
        }
        if (state.isReady) ProofButtons(state, actions, colors)
        state.message?.let {
            Text(
                it.text,
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = if (it.isError) colors.merah else colors.teks),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("bukti-bayar-kabar"),
            )
        }
        if (state.isPrinterMissing) {
            KasirOutlineButton("Atur printer", actions.onSetUpPrinter, "bukti-bayar-atur-printer", colors, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PaymentCard(info: RecordedPayment, isReversed: Boolean, colors: DagaraColorTokens) {
    ShiftCard(colors, Modifier.testTag("bukti-bayar-isi")) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                listOf(info.customerName, paymentMethodDisplay(info.method)).filter(String::isNotBlank).joinToString(" · "),
                style = smallStyle(colors),
            )
            Text(
                info.amount.toRupiahText(),
                style = berandaTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isReversed) colors.teksKedua else colors.teks,
                    tabularNumbers = true,
                ).copy(textDecoration = if (isReversed) TextDecoration.LineThrough else TextDecoration.None),
            )
            if (isReversed) Text("Dibatalkan", style = titleStyle(colors).copy(color = colors.merah))
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            info.notes.forEach { note ->
                PairRow(note.number, note.paid.toRupiahText(), titleStyle(colors).copy(fontWeight = FontWeight.Medium))
                if (!isReversed) {
                    Text(
                        if (note.remaining.signum() == 0) "Lunas" else "Sisa ${note.remaining.toRupiahText()}",
                        style = smallStyle(colors),
                    )
                }
            }
        }
    }
}

@Composable
private fun DebtText(debt: CustomerDebt, colors: DagaraColorTokens) {
    Column(modifier = Modifier.testTag("bukti-bayar-sisa")) {
        if (debt.remaining.signum() == 0) {
            Text("Semua piutangnya sudah lunas.", style = titleStyle(colors))
        } else {
            PairRow("Sisa piutang saat ini", debt.remaining.toRupiahText(), titleStyle(colors))
            parseLocalDate(debt.nearestDueDate)?.let { Text("Tempo terdekat ${formatDateWithYear(it)}", style = smallStyle(colors)) }
        }
    }
}

/** Nilai turun ke bawah bila hurufnya besar, tidak dipotong. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairRow(label: String, value: String, style: androidx.compose.ui.text.TextStyle) {
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = style)
        Text(value, style = style)
    }
}

@Composable
private fun LoadProblem(isJustRecorded: Boolean, onReload: () -> Unit, colors: DagaraColorTokens) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("bukti-bayar-gagal")) {
        Text(
            if (isJustRecorded) "Pembayaran sudah dicatat. Buktinya belum bisa diambil." else "Buktinya belum bisa diambil. Periksa internet lalu coba lagi.",
            style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teks),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        KasirOutlineButton("Coba lagi", onReload, "bukti-bayar-coba-lagi", colors, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProofButtons(state: BuktiBayarUiState, actions: BuktiBayarActions, colors: DagaraColorTokens) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        val label = when {
            state.isPrinting -> "Mencetak…"
            state.wasPrinted -> "Cetak ulang"
            else -> "Cetak bukti"
        }
        KasirOutlineButton(label, actions.onPrint, "bukti-bayar-cetak", colors, Modifier.weight(1f), enabled = !state.isPrinting, icon = KeuanganIcons.Printer)
        KasirOutlineButton("WhatsApp", actions.onWhatsApp, "bukti-bayar-whatsapp", colors, Modifier.weight(1f), icon = KeuanganIcons.Chat)
    }
}

@Preview(widthDp = 390, heightDp = 640)
@Composable
private fun BuktiBayarSheetPreview() = DagaraTheme {
    BuktiBayarSheet(sampleBuktiBayarUiState(), recorded = null, isJustRecorded = true, actions = BuktiBayarActions())
}
