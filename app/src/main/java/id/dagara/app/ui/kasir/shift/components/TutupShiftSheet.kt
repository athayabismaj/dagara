package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.dagara.app.data.cash.ShiftClosedByOther
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.differenceText
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.printer.ShiftSlipFormatter
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shift.CloseForm
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.RunningShift
import id.dagara.app.ui.kasir.shift.UnfinishedItem
import id.dagara.app.ui.kasir.shift.dayTimeText
import id.dagara.app.ui.kasir.shift.difference
import id.dagara.app.ui.kasir.shift.isReady
import id.dagara.app.ui.kasir.shift.needsReason
import id.dagara.app.ui.kasir.shift.text
import id.dagara.app.ui.kasir.shift.toInstantOrNull
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal

/** Yang belum pasti atau belum terkirim. Kasir tetap boleh menutup; datanya menyusul ke shift ini. */
@Composable
internal fun BelumBeresSheet(items: List<UnfinishedItem>, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    KasirSheet(
        title = "Masih ada yang belum beres",
        testTag = "kas-belum-beres",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = {
            KasirOutlineButton("Tetap tutup", { onAction(KasShiftAction.CloseAnyway) }, "kas-belum-beres-tutup", colors)
            PrimarySheetButton("Periksa dulu", true, colors, { onAction(KasShiftAction.CheckFirst) }, "kas-belum-beres-periksa", modifier = Modifier.weight(1f))
        },
    ) {
        ShiftCard(colors) {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                    Text(item.title, style = titleStyle(colors))
                    Text(item.message, style = smallStyle(colors))
                }
            }
        }
        KasirFieldNote("Kalau shift ditutup sekarang, hitungan kasnya masih bisa berubah.", "kas-belum-beres-keterangan", colors)
    }
}

@Composable
internal fun TutupShiftSheet(form: CloseForm, state: KasShiftUiState, shift: RunningShift, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    val session = shift.session
    val expected = session.expectedCash
    val difference = form.difference(expected)
    fun edit(changed: CloseForm) = onAction(KasShiftAction.EditClose(changed))
    KasirSheet(
        title = "Tutup shift",
        testTag = "kas-tutup",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = {
            PrimarySheetButton(
                label = if (state.isBusy) "Menutup…" else "Tutup shift",
                enabled = form.isReady(session) && !state.isBusy,
                colors = colors,
                onClick = { onAction(KasShiftAction.ConfirmClose) },
                testTag = "kas-tutup-simpan",
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        ShiftRows(session.closingRows(), colors, Modifier.testTag("kas-tutup-hitungan"))
        RupiahField(
            value = form.counted, onValueChange = { edit(form.copy(counted = it)) }, placeholder = "Kas dihitung", label = "Kas dihitung",
            testTag = "kas-tutup-dihitung", colors = colors, enabled = !state.isBusy, imeAction = ImeAction.Next,
            trailing = expected?.takeIf { it.signum() >= 0 }?.let { amount ->
                {
                    TextButton(
                        onClick = { edit(form.copy(counted = amount.toLong().toString())) },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.tautan),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("kas-tutup-samakan"),
                    ) { Text("Samakan", style = titleStyle(colors).copy(color = colors.tautan)) }
                }
            },
        )
        when {
            form.value == null -> KasirFieldNote("Hitung uang tunai di laci, lalu isi jumlahnya.", "kas-tutup-petunjuk", colors)
            difference == null -> DifferenceRow(ShiftSlipFormatter.MATCHING, colors.teksKedua, colors)
            else -> DifferenceRow(differenceText(difference), colors.ofDifference(difference.signum()), colors)
        }
        if (form.value != null) {
            val isRequired = form.needsReason(expected)
            KasirTextField(
                value = form.note,
                onValueChange = { edit(form.copy(note = it)) },
                placeholder = if (isRequired) "Penyebab selisih, wajib diisi" else "Catatan (opsional)",
                label = if (isRequired) "Penyebab selisih, wajib diisi" else "Catatan, opsional",
                testTag = "kas-tutup-catatan",
                colors = colors,
                enabled = !state.isBusy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
        state.error?.let { KasirFieldNote(it, "kas-tutup-galat", colors, isError = true) }
        if (session.isEstimate) KasirFieldNote(session.closingNote(), "kas-tutup-perkiraan", colors)
    }
}

private fun CashSession.closingNote(): String =
    if (isMatching) "Kas seharusnya sedang dicocokkan dengan server. Shift tetap bisa ditutup, selisihnya menyusul."
    else "Kas seharusnya masih perkiraan. Selisihnya bisa berubah setelah semua data masuk server."

/** Ringkas: rinciannya ada di Rincian. */
private fun CashSession.closingRows(): List<ShiftRow> {
    val expected = ShiftRow(if (isEstimate && !isMatching) "Kas seharusnya (perkiraan)" else "Kas seharusnya", expectedText(), isTotal = true)
    val cash = cash ?: return listOf(ShiftRow(ShiftCashPart.OPENING.label, openingCash.toRupiahText()), expected)
    fun signed(amount: BigDecimal, sign: String) = (if (amount.signum() == 0) "" else sign) + amount.toRupiahText()
    return listOf(
        ShiftRow(ShiftCashPart.OPENING.label, cash.opening.toRupiahText()),
        ShiftRow("Uang masuk", signed(cash.cashSales + cash.receivable + cash.cashIn, "+")),
        ShiftRow("Uang keluar", signed(cash.cashOut + cash.returned, "−")),
        expected,
    )
}

@Composable
private fun DifferenceRow(text: String, color: Color, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag("kas-tutup-selisih"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Selisih", style = titleStyle(colors))
        Text(text, textAlign = TextAlign.End, style = titleStyle(colors).copy(color = color, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
    }
}

/** Hasil penutupan, satu-satunya kesempatan kasir melihat selisih dan mencetak slipnya. */
@Composable
internal fun ShiftDitutupSheet(session: CashSession, state: KasShiftUiState, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    KasirSheet(
        title = "Shift ditutup",
        testTag = "kas-hasil",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = { PrimarySheetButton("Selesai", true, colors, { onAction(KasShiftAction.DismissSheet) }, "kas-hasil-selesai", modifier = Modifier.weight(1f)) },
    ) {
        val counted = session.closingCash
        val expected = session.expectedCash
        val difference = if (counted == null || expected == null) null else counted - expected
        ShiftRows(
            listOfNotNull(
                ShiftRow("Nomor shift", session.sessionNumber?.takeIf(String::isNotBlank) ?: "Belum terkirim"),
                session.closedAt?.toInstantOrNull()?.let { ShiftRow("Ditutup", it.dayTimeText(state.now, state.zone).replaceFirstChar(Char::uppercase)) },
                ShiftRow(if (session.isEstimate && !session.isMatching) "Kas seharusnya (perkiraan)" else "Kas seharusnya", session.expectedText()),
                ShiftRow("Kas dihitung", counted?.toRupiahText() ?: ShiftSlipFormatter.NOT_COUNTED),
            ),
            colors,
        )
        DifferenceRow(difference?.let(::differenceText) ?: ShiftSlipFormatter.MATCHING, colors.ofDifference(difference?.signum()), colors)
        if (session.isEstimate) {
            KasirFieldNote("Belum semuanya masuk server, jadi selisihnya masih bisa berubah. Datanya terkirim sendiri saat tersambung.", "kas-hasil-perkiraan", colors)
        }
        state.failure?.let { KasirFieldNote(it, "kas-hasil-gagal", colors, isError = true) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KasirOutlineButton(
                if (state.isPrinting) "Mencetak…" else "Cetak slip", { onAction(KasShiftAction.PrintSlip) }, "kas-hasil-cetak", colors, Modifier.weight(1f),
                enabled = !state.isPrinting, icon = KeuanganIcons.Printer,
            )
            KasirOutlineButton("WhatsApp", { onAction(KasShiftAction.SendWhatsApp) }, "kas-hasil-whatsapp", colors, Modifier.weight(1f), icon = KeuanganIcons.Chat)
        }
    }
}

/** Kasir menekan Tutup shift, ternyata pemilik atau HP lain sudah menutupnya. */
@Composable
internal fun DitutupOrangLainSheet(notice: ShiftClosedByOther, state: KasShiftUiState, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    KasirSheet(
        title = "Shift sudah ditutup",
        testTag = "kas-ditutup-orang-lain",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = { PrimarySheetButton("Buka shift baru", true, colors, { onAction(KasShiftAction.DismissSheet) }, "kas-ditutup-orang-lain-buka", modifier = Modifier.weight(1f)) },
    ) {
        Text(notice.text(state.now, state.zone), style = titleStyle(colors))
        KasirFieldNote("Hitungan yang tadi diisi tidak dipakai. Buka shift baru untuk berjualan lagi, keranjang tidak hilang.", "kas-ditutup-orang-lain-keterangan", colors)
    }
}
