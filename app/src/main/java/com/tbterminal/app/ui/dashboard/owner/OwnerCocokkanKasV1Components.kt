package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerDivider
import java.math.BigDecimal

@Composable
internal fun OwnerCocokkanKasV1SummaryRows(
    session: CashSession,
    modifier: Modifier = Modifier,
) {
    val hasV1Detail = !session.sessionNumber.isNullOrBlank() ||
        !session.terminalCode.isNullOrBlank() ||
        session.totalCashSales.signum() > 0 ||
        session.totalCashIn.signum() > 0 ||
        session.totalCashOutReversal.signum() > 0 ||
        !session.closedByName.isNullOrBlank() ||
        !session.closeMode.isNullOrBlank() ||
        session.hasPendingReviews

    if (!hasV1Detail) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("cash-detail-v1-summary"),
    ) {
        session.sessionNumber?.takeIf(String::isNotBlank)?.let { num ->
            V1SessionRow(label = "Nomor sesi", value = num, valueColor = Brand)
        }
        session.terminalCode?.takeIf(String::isNotBlank)?.let { code ->
            V1SessionRow(
                label = "Terminal / Outlet",
                value = listOfNotNull(code, session.outletName?.takeIf(String::isNotBlank)).joinToString(" · "),
            )
        }
        if (session.totalCashSales.signum() > 0) {
            V1SessionRow(label = "Penjualan tunai", value = formatRupiahWhole(session.totalCashSales))
        }
        if (session.totalCashIn.signum() > 0) {
            V1SessionRow(label = "Pelunasan piutang tunai", value = formatRupiahWhole(session.totalCashIn))
        }
        if (session.totalCashOutReversal.signum() > 0) {
            V1SessionRow(
                label = "Keluar void/refund tunai",
                value = "-${formatRupiahWhole(session.totalCashOutReversal)}",
                valueColor = OwnerAmberInk,
            )
        }
        if (!session.closedByName.isNullOrBlank() || !session.closeMode.isNullOrBlank()) {
            val modeLabel = when (session.closeMode?.trim()?.uppercase()) {
                "FORCED" -> "Tutup paksa oleh owner"
                "NORMAL" -> "Tutup normal"
                else -> session.closeMode
            }
            val closedSummary = listOfNotNull(
                session.closedByName?.takeIf(String::isNotBlank),
                modeLabel?.takeIf(String::isNotBlank),
            ).joinToString(" · ")
            if (closedSummary.isNotBlank()) {
                V1SessionRow(
                    label = "Penutupan sesi",
                    value = closedSummary,
                    valueColor = if (session.closeMode.equals("FORCED", ignoreCase = true)) OwnerAmberInk else Ink,
                )
            }
        }
        if (session.hasPendingReviews) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(OwnerAmberBg)
                    .border(1.dp, OwnerAmberInk.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("cash-detail-pending-reviews-banner"),
            ) {
                Text(
                    text = "Masih ada transaksi sinkronisasi offline yang perlu ditinjau pada sesi ini.",
                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerAmberInk),
                )
            }
        }
    }
}

@Composable
private fun V1SessionRow(
    label: String,
    value: String,
    valueColor: Color = Ink,
) {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(OwnerDivider))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.Normal, Muted),
        )
        Text(
            text = value,
            style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.SemiBold, valueColor, tabularNumbers = true),
        )
    }
}
