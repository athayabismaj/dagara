package id.dagara.app.ui.piutang.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.slipTime
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant

/** Data yang tampil dimuat pada [loadedAtMillis] dan belum bisa diperbarui. */
@Composable
internal fun PiutangStaleNotice(loadedAtMillis: Long, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val time = Instant.ofEpochMilli(loadedAtMillis).atZone(LocalBusinessZone.current).slipTime()
    Text(
        "Belum bisa diperbarui. Data per $time.",
        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksPeringatan),
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("piutang-data-lama"),
    )
}

@Preview(widthDp = 390)
@Composable
private fun PiutangStaleNoticePreview() = DagaraTheme { PiutangStaleNotice(1_798_356_600_000, rememberDagaraColors()) }
