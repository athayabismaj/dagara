package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/**
 * Kotak merah untuk kegagalan: menetap di halaman sampai ditutup atau dicoba lagi, teksnya utuh. Pop up notif tidak dipakai
 * untuk kegagalan karena hilang sendiri.
 */
@Composable
fun FailureBox(
    message: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    testTag: String = "failure-box",
    onRetry: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.latarMerah,
        border = BorderStroke(1.dp, colors.merah),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }.testTag(testTag),
    ) {
        Row(modifier = Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(KeuanganIcons.Alert, contentDescription = "Gagal", tint = colors.merah, modifier = Modifier.padding(top = 14.dp).size(20.dp))
            Column(modifier = Modifier.weight(1f).padding(top = 14.dp, bottom = if (onRetry == null) 14.dp else 0.dp)) {
                Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teks, tabularNumbers = true))
                if (onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.merah),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("$testTag-retry"),
                    ) {
                        Text("Coba lagi", style = berandaTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.merah))
                    }
                }
            }
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).size(48.dp).testTag("$testTag-close")) {
                    Icon(KeuanganIcons.Close, contentDescription = "Tutup", tint = colors.teksKedua, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
