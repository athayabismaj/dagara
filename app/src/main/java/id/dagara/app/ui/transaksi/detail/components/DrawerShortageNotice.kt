package id.dagara.app.ui.transaksi.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.detail.CASH_READY
import id.dagara.app.ui.transaksi.detail.DrawerShortage
import java.math.BigDecimal

/** Peringatan bahwa uang di laci diperkirakan tidak cukup. Tidak menahan: kasir bisa menambah uangnya sendiri. */
@Composable
internal fun DrawerShortageNotice(
    shortage: DrawerShortage,
    isConfirmed: Boolean,
    enabled: Boolean,
    onConfirm: (Boolean) -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.latarKuning, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("koreksi-laci-kurang"),
    ) {
        Text(
            "Uang di laci diperkirakan ${shortage.inDrawer.toRupiahText()}, kurang ${shortage.missing.toRupiahText()}.",
            style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksPeringatan, tabularNumbers = true),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = isConfirmed, enabled = enabled, role = Role.Checkbox, onValueChange = onConfirm)
                .testTag("koreksi-uang-ada"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isConfirmed,
                onCheckedChange = null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(checkedColor = colors.tombolHijau, checkmarkColor = colors.teksTombolHijau, uncheckedColor = colors.teksKedua),
                modifier = Modifier.padding(end = 10.dp),
            )
            Text(CASH_READY, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
        }
    }
}

@Preview(widthDp = 360)
@Composable
private fun DrawerShortageNoticePreview() {
    DrawerShortageNotice(DrawerShortage(BigDecimal(80_000), BigDecimal(20_000)), isConfirmed = false, enabled = true, onConfirm = {})
}
