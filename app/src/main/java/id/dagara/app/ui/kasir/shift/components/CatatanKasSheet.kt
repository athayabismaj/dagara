package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import id.dagara.app.data.cash.ShiftActivity
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.model.label
import id.dagara.app.data.model.signedText
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shift.HIDDEN_AMOUNT
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.KasShiftSheet
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.RunningShift
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.kasir.shift.asRupiah
import id.dagara.app.ui.kasir.shift.cancelProblem
import id.dagara.app.ui.kasir.shift.dayTimeText
import id.dagara.app.ui.kasir.shift.isCancelReason
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant

/** Bagaimana kas di laci dihitung, lalu dengan apa penjualannya dibayar. */
@Composable
internal fun RincianKasSheet(state: KasShiftUiState, shift: RunningShift, isTablet: Boolean, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    val session = shift.session
    val isHidden = state.areAmountsHidden
    KasirSheet("Rincian kas shift", "kas-rincian", { onAction(KasShiftAction.DismissSheet) }, colors = colors) {
        val lines = session.cash?.detailLines
        val total = ShiftRow(if (session.isEstimate) "Perkiraan kas di laci" else "Estimasi kas di laci", session.expectedText(isHidden), isTotal = true)
        ShiftRows(
            (lines?.map { ShiftRow(it.part.label, if (isHidden) HIDDEN_AMOUNT else it.signedText("−")) }
                ?: listOf(ShiftRow(ShiftCashPart.OPENING.label, amountText(session.openingCash, isHidden)))) + total,
            colors,
        )
        if (lines == null && !session.isMatching) KasirFieldNote("Rincian belum lengkap. Sambungkan internet untuk memuatnya.", "kas-rincian-belum-lengkap", colors)
        EstimateNotice(session, shift.hasMatchingFailed, state.zone, isTablet, colors)
        val sales = session.totalSales
        val cash = session.netCashSales
        val nonCash = session.totalNonCashSales
        if (sales != null && cash != null && nonCash != null) {
            SectionTitle("Penjualan shift ini", colors)
            ShiftRows(
                listOf(
                    ShiftRow("Tunai", amountText(cash, isHidden)),
                    ShiftRow("QRIS dan transfer", amountText(nonCash, isHidden)),
                    ShiftRow("Belum dibayar", amountText((sales - cash - nonCash).max(java.math.BigDecimal.ZERO), isHidden)),
                    ShiftRow("Omzet", amountText(sales, isHidden), isTotal = true),
                ),
                colors,
            )
        }
    }
}

@Composable
internal fun CatatanKasSheet(activity: ShiftActivity, state: KasShiftUiState, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    val entry = activity.entry
    val cancellation = entry.cancellation
    val problem = activity.cancelProblem(state.isOffline, state.uncertain != null)
    KasirSheet(
        title = entry.type.label,
        testTag = "kas-catatan",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = if (cancellation != null) null else {
            {
                KasirOutlineButton(
                    "Batalkan catatan", { onAction(KasShiftAction.ShowCancel(activity.key)) }, "kas-catatan-batalkan", colors, Modifier.weight(1f),
                    enabled = problem == null, contentColor = colors.merah,
                )
            }
        },
    ) {
        ShiftRows(
            listOfNotNull(
                ShiftRow("Jumlah", activity.signedText(state.areAmountsHidden)),
                ShiftRow("Kategori", entry.category),
                entry.note.takeIf(String::isNotEmpty)?.let { ShiftRow("Catatan", it) },
                ShiftRow("Dicatat", Instant.ofEpochMilli(entry.occurredAt).dayTimeText(state.now, state.zone).replaceFirstChar(Char::uppercase)),
                entry.number?.let { ShiftRow("Nomor", it) },
                activity.status.label?.let { ShiftRow("Status", it) },
                cancellation?.let { ShiftRow("Alasan", it.reason) },
                cancellation?.let { ShiftRow("Dibatalkan", Instant.ofEpochMilli(it.at).dayTimeText(state.now, state.zone).replaceFirstChar(Char::uppercase)) },
            ),
            colors,
        )
        if (cancellation != null) KasirFieldNote("Tidak dihitung di kas shift ini.", "kas-catatan-keterangan", colors)
        else if (problem != null) KasirFieldNote(problem, "kas-catatan-keterangan", colors)
    }
}

@Composable
internal fun BatalkanCatatanSheet(
    sheet: KasShiftSheet.CancelActivity, activity: ShiftActivity, state: KasShiftUiState, onAction: (KasShiftAction) -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val entry = activity.entry
    val problem = activity.cancelProblem(state.isOffline, state.uncertain != null)
    KasirSheet(
        title = "Batalkan catatan",
        testTag = "kas-batalkan",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = {
            PrimarySheetButton(
                label = if (state.isBusy) "Membatalkan…" else "Batalkan catatan" + if (state.areAmountsHidden) "" else " · ${entry.amount.asRupiah()}",
                enabled = sheet.reason.isCancelReason && problem == null && !state.isBusy,
                colors = colors,
                onClick = { onAction(KasShiftAction.CancelActivity) },
                testTag = "kas-batalkan-simpan",
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        KasirSummaryCard(entry.category, entry.type.label, activity.signedText(state.areAmountsHidden), colors)
        KasirTextField(
            value = sheet.reason,
            onValueChange = { onAction(KasShiftAction.CancelReason(it)) },
            placeholder = "Alasan, wajib diisi",
            label = "Alasan membatalkan",
            testTag = "kas-batalkan-alasan",
            colors = colors,
            enabled = !state.isBusy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        val error = state.error ?: problem
        if (error != null) KasirFieldNote(error, "kas-batalkan-galat", colors, isError = true)
        else KasirFieldNote("Paling sedikit 5 huruf. Catatannya tetap terlihat sebagai dibatalkan, dan laci tidak terbuka.", "kas-batalkan-keterangan", colors)
    }
}
