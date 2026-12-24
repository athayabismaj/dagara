package id.dagara.app.ui.produk.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors

internal data class CetakLabelActions(
    val onClose: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onWithPrice: (Boolean) -> Unit = {},
    val onCopies: (Int) -> Unit = {},
    val printing: LabelPrintActions = LabelPrintActions(),
)

/** Cetak label satu produk: lembar bawah di HP, dialog di tablet. */
@Composable
internal fun CetakLabelSheet(
    state: CetakLabelState,
    printing: LabelPrintState,
    actions: CetakLabelActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) = AdaptiveSheetContainer(isTablet, fillHeight = false, colors, onDismiss = actions.onClose, testTag = "cetak-label") {
    Column(modifier = Modifier.imePadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Cetak label",
                style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(KeuanganIcons.Close, "Tutup", colors.teks, colors, actions.onClose, "cetak-label-tutup")
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)
                .testTag("cetak-label-isi"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { SheetContent(state, printing, actions, colors) }
        SheetFooter(state, printing, actions, colors)
    }
}

@Composable
private fun SheetContent(state: CetakLabelState, printing: LabelPrintState, actions: CetakLabelActions, colors: DagaraColorTokens) {
    val data = state.data
    if (data == null) {
        if (state.error != null) {
            Text(state.error, style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua), modifier = Modifier.testTag("cetak-label-gagal"))
            PrimarySheetButton("Coba lagi", true, colors, actions.onRetry, testTag = "cetak-label-coba-lagi")
        } else {
            val context = LocalContext.current
            val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
            Column(modifier = Modifier.testTag("cetak-label-memuat")) {
                SkeletonCard(count = 3, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
            }
        }
        return
    }
    if (state.isOffline) {
        ProdukNoticeCard(
            title = "Tidak tersambung",
            message = "Label harga butuh internet supaya harganya terbaru. Barcode + SKU tetap bisa dicetak dari data tersimpan.",
            isWarning = true,
            colors = colors,
            testTag = "cetak-label-offline",
            actionLabel = "Coba lagi",
            onAction = actions.onRetry,
        )
    } else {
        LabelContentChoice(state.withPrice, enabled = !printing.isPreparing, colors, actions.onWithPrice)
    }
    Column {
        LabelCaption("Pratinjau", colors)
        LabelPreview(state.preview!!, data.store.name, printing.paper, colors)
    }
    CountRow("Jumlah label", colors) {
        CountStepper(
            value = state.copies,
            max = CetakLabelState.MAX_COPIES,
            description = "jumlah label",
            colors = colors,
            testTag = "cetak-label-jumlah",
            onChange = actions.onCopies,
            enabled = !printing.isPreparing,
        )
    }
    if (printing.job == null) PrintStyleNote(printing.asImage, !printing.isPreparing, colors, actions.printing.onAsImageChange)
}

@Composable
private fun SheetFooter(state: CetakLabelState, printing: LabelPrintState, actions: CetakLabelActions, colors: DagaraColorTokens) {
    if (state.data == null && printing.job == null) return
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
        printing.message?.let { PrintMessage(it, colors) }
        if (printing.job != null) {
            LabelPrintPanel(printing.job, printing, colors, actions.printing)
        } else {
            PrintButtons(
                thermalLabel = when {
                    printing.isPreparing -> "Menyiapkan…"
                    state.copies > 1 -> "Cetak thermal (${state.copies})"
                    else -> "Cetak thermal"
                },
                enabled = state.canPrint && !printing.isPreparing,
                colors = colors,
                onPrint = actions.printing.onPrint,
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun CetakLabelPreview() = CetakLabelSheet(sampleCetakLabel(), LabelPrintState(), CetakLabelActions(), false, LightDagaraColors)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun CetakLabelDarkPreview() =
    CetakLabelSheet(sampleCetakLabel().copy(copies = 2), LabelPrintState(), CetakLabelActions(), false, DarkDagaraColors)
