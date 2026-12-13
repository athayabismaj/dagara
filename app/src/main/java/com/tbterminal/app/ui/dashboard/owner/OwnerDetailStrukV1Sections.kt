package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.TransactionPaymentDetail
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

@Composable
internal fun OwnerDetailStrukV1Overview(
    transaction: CashTransactionDetail,
    isOwnerRole: Boolean,
    modifier: Modifier = Modifier,
) {
    val outsideDrawerReversals = transaction.payments.filter {
        it.cashLocation.equals("OUTSIDE_DRAWER", ignoreCase = true) &&
            it.entryType in setOf("VOID_REVERSAL", "REFUND_REVERSAL")
    }
    val hasMarginSection = isOwnerRole && (transaction.totalCogs != null || transaction.grossProfit != null)
    val hasReceivableSection = !transaction.receivableStatus.isNullOrBlank() || transaction.receivableTotal != null
    val hasHydratedReversal = !transaction.voidNumber.isNullOrBlank() || !transaction.refundNumber.isNullOrBlank()

    if (outsideDrawerReversals.isEmpty() && !hasMarginSection && !hasReceivableSection && !hasHydratedReversal) {
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (outsideDrawerReversals.isNotEmpty()) {
            OutsideDrawerNoticeCard(reversals = outsideDrawerReversals)
        }
        if (hasMarginSection) {
            OwnerProfitSummaryCard(transaction = transaction)
        }
        if (hasReceivableSection) {
            TransactionReceivableCard(transaction = transaction)
        }
        if (hasHydratedReversal) {
            HydratedReversalDocCard(transaction = transaction)
        }
    }
}

@Composable
private fun OutsideDrawerNoticeCard(
    reversals: List<TransactionPaymentDetail>,
) {
    val totalReversal = reversals.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount.abs()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OwnerAmberBg)
            .border(1.dp, OwnerAmberInk.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("receipt-outside-drawer-banner"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "Dicatat di luar laci kasir (OUTSIDE_DRAWER)",
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerAmberInk,
            ),
        )
        Text(
            text = "Pengembalian dana sebesar ${formatRupiahWhole(totalReversal)} terjadi pada shift yang sudah ditutup atau lewat kas utama pemilik sehingga tidak mengurangi kas laci aktif.",
            style = ownerTextStyle(
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
                color = Ink,
            ),
        )
    }
}

@Composable
private fun OwnerProfitSummaryCard(
    transaction: CashTransactionDetail,
) {
    val totalCogs = transaction.totalCogs
    val grossProfit = transaction.grossProfit
    val itemsWithMargin = transaction.items.filter { it.cogsSubtotal != null || it.grossProfit != null }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerCardBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("receipt-owner-profit-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "HPP & Laba Transaksi (Owner)",
            style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Ink),
        )
        if (totalCogs != null) {
            DetailKvRow(label = "Total HPP", value = formatRupiahWhole(totalCogs), valueColor = Ink)
        }
        if (grossProfit != null) {
            val profitColor = if (grossProfit.signum() < 0) FieldErrorColor else Brand
            DetailKvRow(label = "Laba kotor", value = formatSignedRupiah(grossProfit), valueColor = profitColor)
        }
        if (itemsWithMargin.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerDivider, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsWithMargin.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.productName,
                            style = ownerTextStyle(12.5.sp, 16.sp, FontWeight.Medium, Ink),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "HPP ${formatRupiahWhole(item.cogsSubtotal ?: BigDecimal.ZERO)} · Laba ${formatSignedRupiah(item.grossProfit ?: BigDecimal.ZERO)}",
                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, Muted, tabularNumbers = true),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionReceivableCard(
    transaction: CashTransactionDetail,
) {
    val statusLabel = when (transaction.receivableStatus?.trim()?.uppercase()) {
        "PAID" -> "Lunas"
        "PARTIAL" -> "Sebagian terbayar"
        "UNPAID", "OPEN" -> "Belum lunas"
        "OVERDUE" -> "Jatuh tempo"
        "VOIDED", "CANCELLED" -> "Dibatalkan"
        else -> transaction.receivableStatus ?: "-"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("receipt-receivable-status-card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Status Piutang",
            style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Ink),
        )
        DetailKvRow(label = "Status tagihan", value = statusLabel, valueColor = Brand)
        transaction.receivableTotal?.let {
            DetailKvRow(label = "Total piutang", value = formatRupiahWhole(it), valueColor = Ink)
        }
        transaction.receivablePaidAmount?.let {
            DetailKvRow(label = "Sudah dibayar", value = formatRupiahWhole(it), valueColor = Ink)
        }
        transaction.receivableRemainingAmount?.let {
            DetailKvRow(
                label = "Sisa piutang",
                value = formatRupiahWhole(it),
                valueColor = if (it.signum() > 0) OwnerAmberInk else Brand,
            )
        }
        transaction.receivableDueDate?.takeIf(String::isNotBlank)?.let {
            DetailKvRow(label = "Jatuh tempo", value = it.take(10), valueColor = Muted)
        }
    }
}

@Composable
private fun HydratedReversalDocCard(
    transaction: CashTransactionDetail,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("receipt-reversal-doc-card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        transaction.voidNumber?.takeIf(String::isNotBlank)?.let { voidNo ->
            Text(
                text = "Catatan Pembatalan ($voidNo)",
                style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.SemiBold, FieldErrorColor),
            )
            transaction.voidedByName?.takeIf(String::isNotBlank)?.let {
                DetailKvRow(label = "Dibatalkan oleh", value = it, valueColor = Ink)
            }
            transaction.voidReason?.takeIf(String::isNotBlank)?.let {
                DetailKvRow(label = "Alasan", value = it, valueColor = Muted)
            }
        }
        transaction.refundNumber?.takeIf(String::isNotBlank)?.let { rfdNo ->
            Text(
                text = "Catatan Refund ($rfdNo)",
                style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.SemiBold, FieldErrorColor),
            )
            transaction.refundedAmount?.let {
                DetailKvRow(label = "Nominal refund", value = formatRupiahWhole(it), valueColor = FieldErrorColor)
            }
            transaction.refundDisposition?.takeIf(String::isNotBlank)?.let {
                DetailKvRow(label = "Disposisi stok", value = it, valueColor = Ink)
            }
            transaction.refundRequestedByName?.takeIf(String::isNotBlank)?.let {
                DetailKvRow(label = "Diproses oleh", value = it, valueColor = Ink)
            }
            transaction.refundReason?.takeIf(String::isNotBlank)?.let {
                DetailKvRow(label = "Alasan", value = it, valueColor = Muted)
            }
        }
    }
}

@Composable
private fun DetailKvRow(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = ownerTextStyle(12.5.sp, 17.sp, FontWeight.Normal, Muted),
        )
        Text(
            text = value,
            style = ownerTextStyle(12.5.sp, 17.sp, FontWeight.SemiBold, valueColor, tabularNumbers = true),
        )
    }
}

private fun formatSignedRupiah(amount: BigDecimal): String {
    return if (amount.signum() < 0) "-${formatRupiahWhole(amount.abs())}" else formatRupiahWhole(amount)
}
