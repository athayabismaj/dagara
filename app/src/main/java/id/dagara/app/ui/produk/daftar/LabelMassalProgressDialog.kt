package id.dagara.app.ui.produk.daftar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId

/** Tampil selama produk untuk label massal dimuat atau bila gagal; pemilih label baru dibuka saat lengkap. */
@Composable
internal fun LabelMassalProgressDialog(
    state: LabelMassalState,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    val (title, message) = when (state) {
        LabelMassalState.Closed, is LabelMassalState.Ready -> return
        is LabelMassalState.Loading -> "Menyiapkan label" to when (state.total) {
            null -> "Memuat produk aktif…"
            else -> "Memuat ${formatCountId(state.loaded.toLong())} dari ${formatCountId(state.total)} produk aktif…"
        }
        is LabelMassalState.Failed -> "Label belum bisa disiapkan" to state.message
    }
    Dialog(onDismissRequest = onClose) {
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().testTag("daftar-produk-label-dialog"),
        ) {
            Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)) {
                Text(
                    text = title,
                    style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = message,
                    style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (state is LabelMassalState.Loading) {
                    val total = state.total
                    LinearProgressIndicator(
                        progress = { if (total == null || total == 0L) 0f else state.loaded / total.toFloat() },
                        color = colors.progres,
                        trackColor = colors.jalurProgres,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.End).padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DialogButton(if (state is LabelMassalState.Failed) "Tutup" else "Batal", colors, onClose, "tutup")
                    if (state is LabelMassalState.Failed) DialogButton("Coba lagi", colors, onRetry, "coba-lagi")
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, colors: DagaraColorTokens, onClick: () -> Unit, tag: String) {
    TextButton(onClick = onClick, modifier = Modifier.testTag("daftar-produk-label-$tag")) {
        Text(text = label, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.tautan))
    }
}
