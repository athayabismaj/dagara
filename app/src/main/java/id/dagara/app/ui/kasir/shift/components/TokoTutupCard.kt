package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.SHOP_CLOSED_TITLE
import id.dagara.app.ui.kasir.shift.ShopClosed
import id.dagara.app.ui.kasir.shift.nextOpenText
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.ZoneId

private const val LARGE_FONT = 1.15f

/** Server menolak membuka shift karena toko tutup. */
@Composable
internal fun TokoTutupCard(closed: ShopClosed, zone: ZoneId, isBusy: Boolean, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    ShiftCard(colors, Modifier.testTag("kas-shift-toko-tutup")) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(KeuanganIcons.Alert, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.padding(top = 1.dp).size(20.dp))
                Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(SHOP_CLOSED_TITLE, style = titleStyle(colors))
                    Text(nextOpenText(closed.nextOpenAt, zone), style = smallStyle(colors))
                }
            }
            val retry = @Composable { modifier: Modifier ->
                KasirOutlineButton("Coba lagi", { onAction(KasShiftAction.OpenShift) }, "kas-shift-coba-lagi", colors, modifier, enabled = !isBusy)
            }
            val askPin = @Composable { modifier: Modifier ->
                KasirOutlineButton("Minta PIN pemilik", { onAction(KasShiftAction.AskOwnerPin) }, "kas-shift-minta-pin", colors, modifier, enabled = !isBusy, contentColor = colors.tautan)
            }
            // Dengan huruf besar kedua tulisannya tidak muat bersebelahan.
            if (LocalDensity.current.fontScale > LARGE_FONT) {
                retry(Modifier.fillMaxWidth())
                askPin(Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    retry(Modifier.weight(1f))
                    askPin(Modifier.weight(1f))
                }
            }
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun TokoTutupPreview() {
    DagaraTheme { TokoTutupCard(ShopClosed(Instant.parse("2027-01-15T01:00:00Z")), ZoneId.of("Asia/Jakarta"), isBusy = false, rememberDagaraColors(), onAction = {}) }
}
