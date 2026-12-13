package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.v1.DashboardReport
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite

@Composable
internal fun OwnerDashboardV1OverviewSection(
    summary: DashboardReport,
    balanceHidden: Boolean,
    isTablet: Boolean,
    onReceivablesClick: () -> Unit,
    onPayablesClick: () -> Unit,
    onCashSessionsClick: () -> Unit,
    onLowStockClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isTablet) SurfaceWhite else Color.Transparent
    val cardBorder = if (isTablet) Color(0xFFE0E1DF) else OwnerCardBorder

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner-dashboard-v1-overview"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kartu ringkasan Hari ini & Bulan ini dari GET /api/v1/reports/dashboard
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DashboardPeriodSummaryCard(
                title = "Penjualan hari ini",
                transactionCount = summary.today.transactionCount,
                netSales = summary.today.netSales,
                grossProfit = summary.today.grossProfit,
                balanceHidden = balanceHidden,
                cardBg = cardBg,
                cardBorder = cardBorder,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-today-card"),
            )
            DashboardPeriodSummaryCard(
                title = "Penjualan bulan ini",
                transactionCount = summary.thisMonth.transactionCount,
                netSales = summary.thisMonth.netSales,
                grossProfit = summary.thisMonth.grossProfit,
                balanceHidden = balanceHidden,
                cardBg = cardBg,
                cardBorder = cardBorder,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-month-card"),
            )
        }

        // Kartu piutang jatuh tempo & hutang supplier jatuh tempo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DashboardCompactStatusCard(
                title = "Piutang jatuh tempo",
                primaryValue = if (balanceHidden) "Rp ••••••" else formatRupiahWhole(summary.receivables.overdueAmount),
                subtitle = "${summary.receivables.overdueCount} nota jatuh tempo · ${summary.receivables.outstandingCount} beredar",
                accentColor = if (summary.receivables.overdueAmount > 0L) OwnerAmberInk else OwnerGreenInk,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onClick = onReceivablesClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-overdue-receivables-card"),
            )
            DashboardCompactStatusCard(
                title = "Hutang jatuh tempo",
                primaryValue = if (balanceHidden) "Rp ••••••" else formatRupiahWhole(summary.payables.overdueAmount),
                subtitle = "${summary.payables.overdueCount} nota jatuh tempo · ${summary.payables.outstandingCount} beredar",
                accentColor = if (summary.payables.overdueAmount > 0L) OwnerAmberInk else OwnerGreenInk,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onClick = onPayablesClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-overdue-payables-card"),
            )
        }

        // Kartu sesi kas terbuka & stok rendah
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DashboardCompactStatusCard(
                title = "Sesi kas terbuka",
                primaryValue = "${summary.openCashSessionCount} shift",
                subtitle = if (summary.openCashSessionCount > 0L) "Sedang berjalan" else "Semua shift tertutup",
                accentColor = if (summary.openCashSessionCount > 0L) OwnerGreenInk else OwnerTextPrimary,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onClick = onCashSessionsClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-open-sessions-card"),
            )
            DashboardCompactStatusCard(
                title = "Produk stok rendah",
                primaryValue = "${summary.lowStockProductCount} SKU",
                subtitle = if (summary.lowStockProductCount > 0L) "Perlu restok segera" else "Stok aman",
                accentColor = if (summary.lowStockProductCount > 0L) Color(0xFFB0173F) else OwnerGreenInk,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onClick = onLowStockClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("owner-dashboard-low-stock-card"),
            )
        }
    }
}

@Composable
private fun DashboardPeriodSummaryCard(
    title: String,
    transactionCount: Long,
    netSales: Long,
    grossProfit: Long,
    balanceHidden: Boolean,
    cardBg: Color,
    cardBorder: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(BorderStroke(1.dp, cardBorder), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerTextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (balanceHidden) "Rp ••••••" else formatRupiahWhole(netSales),
            style = ownerTextStyle(17.sp, 22.sp, FontWeight.Bold, OwnerTextPrimary, tabularNumbers = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "$transactionCount transaksi · Bersih tanpa pajak",
            style = ownerTextStyle(11.5.sp, 15.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .height(1.dp)
                .background(cardBorder),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Laba kotor",
                style = ownerTextStyle(11.5.sp, 15.sp, FontWeight.Normal, OwnerTextMuted),
            )
            Text(
                text = if (balanceHidden) "Rp ••••" else formatRupiahWhole(grossProfit),
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, OwnerGreenInk, tabularNumbers = true),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DashboardCompactStatusCard(
    title: String,
    primaryValue: String,
    subtitle: String,
    accentColor: Color,
    cardBg: Color,
    cardBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(BorderStroke(1.dp, cardBorder), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = title,
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerTextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = primaryValue,
            style = ownerTextStyle(16.sp, 21.sp, FontWeight.Bold, accentColor, tabularNumbers = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = ownerTextStyle(11.5.sp, 15.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
