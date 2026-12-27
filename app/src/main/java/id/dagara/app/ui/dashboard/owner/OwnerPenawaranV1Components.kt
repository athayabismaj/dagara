package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider

@Composable
internal fun OwnerPenawaranV1ConvertedReceiptRow(detail: QuotationDetail) {
    val receiptNo = detail.convertedReceiptNumber?.takeIf(String::isNotBlank) ?: return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
            .background(OwnerDivider),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quotation-detail-converted-receipt"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Struk konversi",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted,
            ),
        )
        Text(
            text = receiptNo,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Brand,
                tabularNumbers = true,
            ),
        )
    }
}

/** Pemilik belum berjualan dari aplikasi, jadi penawaran diubah menjadi penjualan oleh kasir. */
@Composable
internal fun OwnerPenawaranKonversiHint() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("quotation-owner-pos-conversion-hint"),
    ) {
        Text(
            text = "Konversi RAB menjadi transaksi dilakukan oleh kasir melalui menu POS.",
            style = ownerTextStyle(
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
                color = Muted,
            ),
        )
    }
}
