package id.dagara.app.ui.salestransactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary

/** Ongkir di bawah total struk. Kartu struk selalu putih, jadi warnanya tidak mengikuti mode gelap. */
@Composable
internal fun DeliveryFeeOutsideTotalRow(amountText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, color = OwnerTextMuted, fontSize = 13.sp)
        Text(amountText, color = OwnerTextPrimary, fontSize = 13.sp)
    }
}

@Preview(showBackground = true)
@Composable
private fun DeliveryFeeOutsideTotalRowPreview() = DeliveryFeeOutsideTotalRow("Rp 35.000")
