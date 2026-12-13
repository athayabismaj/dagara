package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.QuotationDetail
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider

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

@Composable
internal fun OwnerPenawaranV1DetailActionOrHint(
    canConvertToPos: Boolean,
    showOwnerConversionHint: Boolean,
    isEditable: Boolean,
    isMutating: Boolean,
    onConvertToTransaction: () -> Unit,
) {
    if (canConvertToPos && isEditable) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isMutating) Muted else Brand)
                .clickable(
                    enabled = !isMutating,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onConvertToTransaction,
                )
                .testTag("quotation-detail-convert"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Proses transaksi kasir (POS)",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                ),
                maxLines = 1,
            )
        }
    } else if (showOwnerConversionHint && isEditable) {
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
}
