package id.dagara.app.ui.kasir.bayar.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.bayar.BayarActions
import id.dagara.app.ui.kasir.bayar.BayarBar
import id.dagara.app.ui.kasir.jual.KasirJualIcons
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.KasirPrimaryButton
import id.dagara.app.ui.kasir.jual.KasirShiftNeeded
import id.dagara.app.ui.kasir.keranjang.withUnbrokenRupiah
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.statussinkron.StatusSinkronIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal

/** Kembalian atau sebab belum bisa selesai, dan tombolnya. */
@Composable
internal fun BayarBottomBar(bar: BayarBar, actions: BayarActions, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (bar) {
                is BayarBar.Ready -> {
                    BarLine(bar.label, colors.teksKedua, bar.amount, colors)
                    PayButton(bar.button, enabled = true, colors) {
                        focus.clearFocus()
                        actions.onPay()
                    }
                }
                is BayarBar.Incomplete -> {
                    BarLine(bar.message, colors.merah, amount = null, colors)
                    PayButton(bar.button, enabled = false, colors, actions.onPay)
                }
                is BayarBar.Saving -> {
                    BarLine("Tunggu sebentar", colors.teksKedua, bar.total, colors)
                    KasirPrimaryButton(
                        label = "Menyimpan…",
                        onClick = {},
                        colors = colors,
                        modifier = Modifier.fillMaxWidth().testTag("bayar-selesaikan"),
                        enabled = false,
                        isBusy = true,
                        busyLabel = "Menyimpan…",
                    )
                }
                is BayarBar.Uncertain -> {
                    BarLine("Belum pasti tersimpan", colors.teksPeringatan, bar.total, colors)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KasirOutlineButton(
                            label = "Tahan",
                            onClick = actions.onHold,
                            testTag = "bayar-tahan",
                            colors = colors,
                            modifier = Modifier.weight(0.8f).heightIn(min = 52.dp),
                            enabled = !bar.isChecking,
                            icon = KasirJualIcons.Hold,
                        )
                        KasirPrimaryButton(
                            label = "Periksa lagi",
                            onClick = actions.onRecheck,
                            colors = colors,
                            modifier = Modifier.weight(1.2f).testTag("bayar-periksa-lagi"),
                            enabled = !bar.isChecking,
                            isBusy = bar.isChecking,
                            busyLabel = "Memeriksa…",
                            icon = StatusSinkronIcons.Sync,
                        )
                    }
                }
                is BayarBar.NeedShift -> KasirShiftNeeded(KasirPayBar.NeedShift(bar.canOpen), actions.onOpenShift, colors)
            }
        }
    }
}

@Composable
private fun PayButton(label: String, enabled: Boolean, colors: DagaraColorTokens, onClick: () -> Unit) {
    KasirPrimaryButton(
        label = label,
        onClick = onClick,
        colors = colors,
        modifier = Modifier.fillMaxWidth().testTag("bayar-selesaikan"),
        enabled = enabled,
        icon = KeuanganIcons.Check,
    )
}

@Composable
private fun BarLine(text: String, textColor: Color, amount: BigDecimal?, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text.withUnbrokenRupiah(),
            style = berandaTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (textColor == colors.teksKedua) FontWeight.Normal else FontWeight.SemiBold,
                color = textColor,
                tabularNumbers = true,
            ),
            modifier = Modifier.weight(1f).testTag("bayar-bilah-keterangan"),
        )
        if (amount != null) {
            Text(
                amount.toRupiahText().withUnbrokenRupiah(),
                style = berandaTextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.testTag("bayar-bilah-jumlah"),
            )
        }
    }
}
