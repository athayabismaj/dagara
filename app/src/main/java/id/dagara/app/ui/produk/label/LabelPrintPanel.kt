package id.dagara.app.ui.produk.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJob
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.sesuaikan.NoticeButton
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors

internal data class LabelPrintActions(
    val onPrint: (LabelTarget) -> Unit = {},
    val onStop: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onRestartAsText: () -> Unit = {},
    val onMoveResumeFrom: (Int) -> Unit = {},
    val onClosePrint: () -> Unit = {},
    val onAsImageChange: (Boolean) -> Unit = {},
    val onAnswer: (LabelAnswer) -> Unit = {},
    val onOpenPrinterSettings: () -> Unit = {},
    val onAllowBluetooth: () -> Unit = {},
)

/** Kemajuan cetakan thermal, menggantikan tombol cetak sampai cetakannya ditutup. */
@Composable
internal fun LabelPrintPanel(
    job: LabelJob,
    state: LabelPrintState,
    colors: DagaraColorTokens,
    actions: LabelPrintActions,
    modifier: Modifier = Modifier,
) = Column(modifier = modifier.fillMaxWidth().testTag("label-kemajuan")) {
    Text(
        text = jobTitle(job),
        style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
        modifier = Modifier.semantics {
            heading()
            // Tiap label tidak dibacakan satu per satu; cukup saat berhenti atau selesai.
            if (job.status != LabelJobStatus.RUNNING) liveRegion = LiveRegionMode.Polite
        }.testTag("label-kemajuan-judul"),
    )
    when (job.status) {
        LabelJobStatus.RUNNING -> RunningContent(job, colors, actions)
        LabelJobStatus.STOPPED -> StoppedContent(job, state, colors, actions)
        LabelJobStatus.FINISHED -> FinishedContent(job, state, colors, actions)
    }
}

@Composable
private fun PanelNote(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier, isError: Boolean = false) = Text(
    text = text,
    style = produkTextStyle(
        13.sp, 18.sp, if (isError) FontWeight.Medium else FontWeight.Normal, if (isError) colors.merah else colors.teksKedua, tabularNumbers = true,
    ),
    modifier = modifier.padding(top = 2.dp),
)

@Composable
private fun ColumnScope.RunningContent(job: LabelJob, colors: DagaraColorTokens, actions: LabelPrintActions) {
    LinearProgressIndicator(
        progress = { job.queue.sent.toFloat() / job.queue.total.coerceAtLeast(1) },
        color = colors.tombolHijau,
        trackColor = colors.disentuh,
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(6.dp),
    )
    PanelNote("Cetakan tetap berjalan walau halaman ini ditutup.", colors)
    NoticeButton(
        label = if (job.isStopping) "Menghentikan…" else "Hentikan",
        enabled = !job.isStopping,
        colors = colors,
        testTag = "label-hentikan",
        modifier = Modifier.padding(top = 10.dp),
        onClick = actions.onStop,
    )
}

@Composable
private fun ColumnScope.StoppedContent(job: LabelJob, state: LabelPrintState, colors: DagaraColorTokens, actions: LabelPrintActions) {
    lastSentText(job)?.let { PanelNote(it, colors, Modifier.testTag("label-terakhir")) }
    job.error?.let { PanelNote(printerMessage(it), colors, Modifier.testTag("label-sebab"), isError = true) }
    val hasSent = job.queue.sent > 0
    if (hasSent) {
        CountRowWithNote(job, state, colors, actions)
    }
    val fix = when (job.error) {
        PrinterErrorReason.NOT_CONFIGURED -> "Buka Perangkat & printer" to actions.onOpenPrinterSettings
        PrinterErrorReason.PERMISSION -> "Izinkan Bluetooth" to actions.onAllowBluetooth
        else -> null
    }
    Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fix?.let { (label, onClick) ->
            PrimarySheetButton(label, !state.isPreparing, colors, onClick, testTag = "label-perbaiki")
        }
        val resumeLabel = when {
            state.isPreparing -> "Memeriksa harga…"
            hasSent || job.error == null -> "Lanjutkan"
            else -> "Coba lagi"
        }
        if (fix == null) PrimarySheetButton(resumeLabel, !state.isPreparing, colors, actions.onResume, testTag = "label-lanjutkan")
        else NoticeButton(resumeLabel, !state.isPreparing, colors, "label-lanjutkan", onClick = actions.onResume)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasSent) {
                NoticeButton("Ulangi dari awal", !state.isPreparing, colors, "label-ulangi", Modifier.weight(1f), onClick = actions.onRestart)
            }
            NoticeButton("Tutup", !state.isPreparing, colors, "label-tutup-cetakan", Modifier.weight(1f), onClick = actions.onClosePrint)
        }
    }
    Column(modifier = Modifier.padding(top = 12.dp)) {
        PrintStyleNote(state.asImage, !state.isPreparing, colors, actions.onAsImageChange)
    }
}

@Composable
private fun CountRowWithNote(job: LabelJob, state: LabelPrintState, colors: DagaraColorTokens, actions: LabelPrintActions) =
    Column(modifier = Modifier.padding(top = 10.dp)) {
        CountRow("Lanjutkan dari label", colors) {
            CountStepper(
                value = state.resumeFrom,
                max = job.queue.total,
                description = "label awal",
                colors = colors,
                testTag = "label-lanjut-dari",
                onChange = actions.onMoveResumeFrom,
                enabled = !state.isPreparing,
            )
        }
        resumeTargetText(job, state.resumeFrom)?.let { PanelNote(it, colors, Modifier.testTag("label-lanjut-produk")) }
        PanelNote("Cocokkan dengan kertas yang keluar. Printer tidak memberi tahu label yang benar-benar tercetak.", colors)
    }

@Composable
private fun ColumnScope.FinishedContent(job: LabelJob, state: LabelPrintState, colors: DagaraColorTokens, actions: LabelPrintActions) {
    PanelNote("Cocokkan dengan kertas yang keluar.", colors)
    PrimarySheetButton(
        label = "Selesai",
        enabled = !state.isPreparing,
        colors = colors,
        onClick = actions.onClosePrint,
        testTag = "label-tutup-cetakan",
        modifier = Modifier.padding(top = 12.dp),
    )
    if (job.queue.asImage) {
        Column(modifier = Modifier.padding(top = 14.dp, bottom = LinkOverhang)) {
            PanelNote("Hasilnya kosong atau acak?", colors, Modifier.padding(bottom = 6.dp))
            ProdukTextLink(
                label = "Ulangi dengan cara teks",
                enabled = !state.isPreparing,
                colors = colors,
                testTag = "label-ulangi-teks",
                onClick = actions.onRestartAsText,
            )
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun LabelPrintPanelPreview() {
    val job = sampleLabelJob(sent = 7, error = PrinterErrorReason.WRITE_FAILED)
    LabelPrintPanel(job, LabelPrintState(job = job, resumeFrom = 8), LightDagaraColors, LabelPrintActions())
}
