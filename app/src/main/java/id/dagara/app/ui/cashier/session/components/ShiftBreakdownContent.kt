package id.dagara.app.ui.cashier.session.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.cash.ShiftSummary
import id.dagara.app.ui.cash.shiftDataNote
import id.dagara.app.ui.cash.shiftSummary
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import java.math.BigDecimal

internal const val SHIFT_SUMMARY_NOT_LOADED = "Ringkasan belum termuat."
internal const val SHIFT_BREAKDOWN_INCOMPLETE = "Rincian belum lengkap."

/** Menjelaskan data mana yang belum masuk angka shift, atau bahwa ringkasan server gagal dimuat. */
@Composable
internal fun ShiftDataNotice(uiState: CashReconciliationUiState, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val isSummaryMissing = uiState.activeSession != null && uiState.shiftSummary() == null
    val texts = listOfNotNull(SHIFT_SUMMARY_NOT_LOADED.takeIf { isSummaryMissing }, uiState.shiftDataNote())
    if (texts.isEmpty()) return
    val colors = LocalDagaraColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.latarKuning)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("shift-data-note"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        texts.forEach { text ->
            Text(text, style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksPeringatan))
        }
        if (isSummaryMissing && onRetry != null) {
            TextButton(
                onClick = onRetry,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.teksPeringatan),
                modifier = Modifier.heightIn(min = 48.dp).testTag("shift-summary-retry"),
            ) {
                Text("Coba lagi", style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = colors.teksPeringatan))
            }
        }
    }
}

/** Rincian metode pembayaran dan arus kas laci dari angka shift yang sama dengan kepala layar. */
@Composable
internal fun ShiftBreakdownContent(summary: ShiftSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text = "Metode pembayaran", style = PosTypography.bodyMedium(OwnerTextPrimary))
        PaymentMethodRow(Icons.Outlined.Payments, "Tunai", null, summary.cash, OwnerGreenInk)
        HorizontalDivider(color = OwnerDivider)
        PaymentMethodRow(Icons.Outlined.AccountBalance, "Non-tunai", "QRIS dan transfer", summary.nonCash, OwnerTextPrimary)
        HorizontalDivider(color = OwnerDivider)
        PaymentMethodRow(OwnerIcons.Receipt, "Belum dibayar", "Tempo dan sisa DP", summary.unpaid, OwnerAmberInk)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Arus kas laci", style = PosTypography.bodyMedium(OwnerTextPrimary))
        summary.drawer?.lines?.forEach { (part, amount) ->
            when {
                part == ShiftCashPart.OPENING -> CashFlowRow(part.label, amount.toRupiahText(), OwnerTextPrimary)
                part.isOut -> CashFlowRow(part.label, "-${amount.toRupiahText()}", FieldErrorColor)
                else -> CashFlowRow(part.label, "+${amount.toRupiahText()}", OwnerGreenInk)
            }
        } ?: Text(SHIFT_BREAKDOWN_INCOMPLETE, style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal))
    }
}

@Composable
private fun PaymentMethodRow(icon: ImageVector, title: String, description: String?, amount: BigDecimal, accentColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            Column {
                Text(text = title, style = PosTypography.bodyMedium(OwnerTextPrimary))
                if (description != null) {
                    Text(text = description, style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal))
                }
            }
        }
        Text(
            text = amount.toRupiahText(),
            style = PosTypography.price(if (amount > BigDecimal.ZERO) OwnerTextPrimary else OwnerTextMuted)
        )
    }
}

@Composable
private fun CashFlowRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal))
        Text(text = value, style = PosTypography.caption(color, FontWeight.SemiBold))
    }
}

@Preview(showBackground = true)
@Composable
private fun ShiftBreakdownContentPreview() {
    val amount = BigDecimal("150000")
    DagaraTheme {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ShiftBreakdownContent(ShiftSummary(amount, 3, amount, amount, amount, ShiftCash(amount, amount, amount, amount, amount, amount)))
        }
    }
}
