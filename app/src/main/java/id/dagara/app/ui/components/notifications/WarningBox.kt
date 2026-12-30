package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/** Catatan yang perlu dibaca (bukan kegagalan): menetap di halaman sampai ditutup, teksnya utuh. */
@Composable
fun WarningBox(
    message: String,
    colors: DagaraColorTokens,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "warning-box",
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.latarKuning,
        border = BorderStroke(1.dp, colors.kuning),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(testTag),
    ) {
        Row(modifier = Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(KeuanganIcons.Alert, contentDescription = "Perhatian", tint = colors.kuning, modifier = Modifier.padding(top = 14.dp).size(20.dp))
            Text(
                message,
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).size(48.dp).testTag("$testTag-close")) {
                Icon(KeuanganIcons.Close, contentDescription = "Tutup", tint = colors.teksKedua, modifier = Modifier.size(18.dp))
            }
        }
    }
}
