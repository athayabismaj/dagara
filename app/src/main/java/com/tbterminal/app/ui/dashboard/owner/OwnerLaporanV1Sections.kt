package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.repository.v1.CashSessionReport
import com.tbterminal.app.data.repository.v1.CategoryReportItem
import com.tbterminal.app.data.repository.v1.DailySalesMetrics
import com.tbterminal.app.data.repository.v1.ReportFilterOption
import com.tbterminal.app.data.repository.v1.SalesReport
import com.tbterminal.app.data.repository.v1.StockValuationReport
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerHeroGreen
import com.tbterminal.app.ui.theme.OwnerLine
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

internal enum class LaporanReportMode(val label: String) {
    PENJUALAN("Penjualan"),
    SESI_KAS("Sesi kas"),
    VALUASI_STOK("Valuasi stok"),
    AGING("Aging"),
}

@Composable
internal fun OwnerLaporanModeStrip(
    selectedMode: LaporanReportMode,
    activeFilterCount: Int,
    onSelectMode: (LaporanReportMode) -> Unit,
    onOpenAdvancedFilter: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LaporanReportMode.entries.forEach { mode ->
            val selected = selectedMode == mode
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) BrandTint else SurfaceWhite)
                    .border(
                        width = 1.dp,
                        color = if (selected) Brand else OwnerBorder,
                        shape = RoundedCornerShape(999.dp),
                    )
                    .clickable(role = Role.Tab) { onSelectMode(mode) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("reports-mode-${mode.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mode.label,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) Brand else Ink,
                    ),
                )
            }
        }
        if (onOpenAdvancedFilter != null && (selectedMode == LaporanReportMode.PENJUALAN || selectedMode == LaporanReportMode.SESI_KAS)) {
            val hasFilter = activeFilterCount > 0
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (hasFilter) OwnerAmberBg else ChipBg)
                    .border(
                        width = 1.dp,
                        color = if (hasFilter) OwnerAmberInk.copy(alpha = 0.4f) else OwnerBorder,
                        shape = RoundedCornerShape(999.dp),
                    )
                    .clickable(role = Role.Button, onClick = onOpenAdvancedFilter)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("reports-open-advanced-filter"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (hasFilter) "Filter ($activeFilterCount)" else "Filter",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasFilter) OwnerAmberInk else Ink,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun LaporanSalesV1BreakdownSection(
    report: SalesReport,
    modifier: Modifier = Modifier,
) {
    val s = report.summary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports-v1-definisi-section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LaporanSectionHeader(
            title = "Rincian definisi laporan",
            trailingText = report.timezone.ifBlank { null },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceWhite)
                .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            V1MetricRow("Penjualan kotor", formatRupiahWhole(s.grossSales))
            V1Divider()
            V1MetricRow(
                label = "Total diskon",
                value = "-${formatRupiahWhole(s.discounts)}",
                valueColor = if (s.discounts > 0L) OwnerAmberInk else OwnerTextMuted,
            )
            V1Divider()
            V1MetricRow(
                label = "Penjualan bersih (tanpa pajak)",
                value = formatRupiahWhole(s.netSales),
                bold = true,
                rowModifier = Modifier.testTag("reports-v1-net-sales"),
            )
            V1Divider()
            V1MetricRow("Pajak (PPN)", formatRupiahWhole(s.tax))
            if (s.rounding != 0L) {
                V1Divider()
                V1MetricRow("Pembulatan tunai", formatRupiahWhole(s.rounding))
            }
            V1Divider()
            V1MetricRow(
                label = "Total ditagih ke pembeli",
                value = formatRupiahWhole(s.totalBilled),
                bold = true,
                rowModifier = Modifier.testTag("reports-v1-total-billed"),
            )
            V1Divider()
            V1MetricRow("Harga pokok penjualan (HPP)", formatRupiahWhole(s.cogs))
            V1Divider()
            V1MetricRow(
                label = "Laba kotor",
                value = formatRupiahWhole(s.grossProfit),
                valueColor = OwnerGreenInk,
                bold = true,
                rowModifier = Modifier.testTag("reports-v1-gross-profit"),
            )
        }

        // Blok refund terpisah (berdasarkan tanggal refund) & angka setelah refund
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (s.refundCount > 0L || s.refunds > 0L) OwnerAmberBg.copy(alpha = 0.5f) else OwnerPageBg)
                .border(
                    width = 1.dp,
                    color = if (s.refundCount > 0L || s.refunds > 0L) OwnerAmberInk.copy(alpha = 0.35f) else OwnerCardBorder,
                    shape = RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("reports-v1-refund-section"),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Refund (dihitung terpisah pada tanggal refund)",
                style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.SemiBold, OwnerTextPrimary),
            )
            Text(
                text = "Transaksi yang di-refund tetap tercatat di tanggal jual; nilai refund menjadi pengurang pada periode terjadinya refund.",
                style = ownerTextStyle(11.5.sp, 16.sp, FontWeight.Normal, OwnerTextMuted),
            )
            Spacer(modifier = Modifier.height(6.dp))
            V1MetricRow("Jumlah refund", "${s.refundCount} transaksi")
            V1Divider()
            V1MetricRow(
                label = "Nilai refund",
                value = formatRupiahWhole(s.refunds),
                valueColor = if (s.refunds > 0L) FieldErrorColor else OwnerTextPrimary,
            )
            V1Divider()
            V1MetricRow("Dasar pajak refund", formatRupiahWhole(s.refundTaxableBase))
            V1Divider()
            V1MetricRow("HPP barang kembali ke stok", formatRupiahWhole(s.refundCogsReturned))
            V1Divider()
            V1MetricRow(
                label = "Penjualan bersih setelah refund",
                value = formatRupiahWhole(s.netSalesAfterRefunds),
                bold = true,
                rowModifier = Modifier.testTag("reports-v1-net-after-refund"),
            )
            V1Divider()
            V1MetricRow(
                label = "Laba kotor setelah refund",
                value = formatRupiahWhole(s.grossProfitAfterRefunds),
                valueColor = OwnerGreenInk,
                bold = true,
                rowModifier = Modifier.testTag("reports-v1-profit-after-refund"),
            )
        }
    }
}

@Composable
internal fun LaporanDailySalesV1Section(
    startDate: String,
    endDate: String,
    daily: List<DailySalesMetrics>,
    modifier: Modifier = Modifier,
) {
    var showAllDays by rememberSaveable(startDate, endDate) { mutableStateOf(false) }
    val sortedDesc = remember(daily) { daily.sortedByDescending { it.date } }
    val visibleDays = if (showAllDays) sortedDesc else sortedDesc.take(5)
    val totalNet = remember(sortedDesc) { sortedDesc.sumOf { it.metrics.netSales } }
    val maxDayNet = remember(sortedDesc) { sortedDesc.maxOfOrNull { it.metrics.netSales } ?: 0L }

    Column(modifier = modifier.fillMaxWidth()) {
        LaporanSectionHeader(
            title = "Tren penjualan harian",
            trailingText = if (daily.isNotEmpty()) "${daily.size} hari" else null,
        )
        Spacer(modifier = Modifier.height(6.dp))

        if (daily.isEmpty()) {
            Text(
                text = "Belum ada penjualan pada rentang tanggal ini.",
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, OwnerTextMuted),
                modifier = Modifier.padding(vertical = 14.dp),
            )
        } else {
            visibleDays.forEachIndexed { index, item ->
                if (index > 0) V1Divider()
                val m = item.metrics
                val barFraction = if (maxDayNet > 0L) {
                    (m.netSales.toFloat() / maxDayNet.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val sharePct = if (totalNet > 0L) {
                    formatLaporanPercent(BigDecimal.valueOf(m.netSales), BigDecimal.valueOf(totalNet))
                } else {
                    "0%"
                }
                val isPeak = maxDayNet > 0L && m.netSales == maxDayNet

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .testTag("reports-v1-daily-${item.date}"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = formatLaporanWeekdayShortDate(item.date),
                                style = ownerTextStyle(15.sp, 20.sp, FontWeight.Medium, OwnerTextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${m.transactionCount} transaksi · Laba ${formatLaporanShortCurrency(BigDecimal.valueOf(m.grossProfit))}",
                                style = ownerTextStyle(12.5.sp, 17.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = formatRupiahWhole(m.netSales),
                                style = ownerTextStyle(15.sp, 20.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = sharePct,
                                style = ownerTextStyle(
                                    12.5.sp,
                                    17.sp,
                                    FontWeight.Medium,
                                    if (isPeak) OwnerGreenInk else OwnerTextMuted,
                                    tabularNumbers = true,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    if (m.refundCount > 0L || m.refunds > 0L) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(OwnerAmberBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Refund pada tanggal ini (${m.refundCount}x): -${formatRupiahWhole(m.refunds)}",
                                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerAmberInk, tabularNumbers = true),
                            )
                            Text(
                                text = "Netto ${formatRupiahWhole(m.netSalesAfterRefunds)}",
                                style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
                            )
                        }
                    }

                    LaporanProportionBar(
                        fraction = barFraction,
                        fillColor = if (isPeak) OwnerHeroGreen else Color(0xFF8BB5A3),
                    )
                }
            }

            if (sortedDesc.size > 5) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { showAllDays = !showAllDays }
                        .testTag("reports-daily-expand-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (showAllDays) "Tampilkan lebih sedikit" else "Lihat semua (${sortedDesc.size} hari)",
                        style = ownerTextStyle(13.5.sp, 18.sp, FontWeight.Medium, OwnerGreenInk),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LaporanByCategorySection(
    categories: List<CategoryReportItem>,
    modifier: Modifier = Modifier,
) {
    val maxSales = remember(categories) { categories.maxOfOrNull { it.sales } ?: 0L }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports-v1-by-category"),
    ) {
        LaporanSectionHeader(
            title = "Penjualan per kategori",
            trailingText = "${categories.size} kategori",
        )
        Spacer(modifier = Modifier.height(6.dp))
        categories.forEachIndexed { index, cat ->
            if (index > 0) V1Divider()
            val fraction = if (maxSales > 0L) (cat.sales.toFloat() / maxSales.toFloat()).coerceIn(0f, 1f) else 0f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cat.categoryName.ifBlank { "Tanpa kategori" },
                            style = ownerTextStyle(14.5.sp, 19.sp, FontWeight.Medium, OwnerTextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${cat.quantitySold.stripTrailingZeros().toPlainString()} unit · HPP ${formatRupiahWhole(cat.cogs)}",
                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatRupiahWhole(cat.sales),
                            style = ownerTextStyle(14.5.sp, 19.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
                        )
                        Text(
                            text = "Laba ${formatRupiahWhole(cat.grossProfit)}",
                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerGreenInk, tabularNumbers = true),
                        )
                    }
                }
                LaporanProportionBar(
                    fraction = fraction,
                    fillColor = if (index == 0) OwnerHeroGreen else Color(0xFF8BB5A3),
                )
            }
        }
    }
}

@Composable
internal fun LaporanCashSessionsReportSection(
    report: CashSessionReport?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSessionClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports-v1-cash-sessions"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            isLoading && report == null -> LaporanLoadingSkeletons()
            error != null && report == null -> LaporanErrorCard(message = error, onRetry = onRetry)
            report == null -> LaporanEmptyCard(
                title = "Belum ada laporan sesi kas",
                subtitle = "Pilih periode untuk melihat ringkasan shift kasir.",
            )
            else -> {
                val sum = report.summary
                LaporanSectionHeader(
                    title = "Ringkasan sesi kas",
                    trailingText = "${sum.sessionCount} sesi",
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    V1MetricRow("Status sesi", "${sum.openCount} terbuka · ${sum.closedCount} tutup")
                    V1Divider()
                    V1MetricRow("Total modal awal", formatRupiahWhole(sum.totalOpeningCash))
                    V1Divider()
                    V1MetricRow("Penjualan tunai", formatRupiahWhole(sum.totalCashSales))
                    V1Divider()
                    V1MetricRow("Pelunasan piutang tunai", formatRupiahWhole(sum.totalCashInReceivable))
                    V1Divider()
                    V1MetricRow("Total pengeluaran kas", formatRupiahWhole(sum.totalExpenses), valueColor = OwnerAmberInk)
                    V1Divider()
                    V1MetricRow("Pembalikan tunai (void/refund)", formatRupiahWhole(sum.totalCashOutReversal), valueColor = FieldErrorColor)
                    V1Divider()
                    V1MetricRow("Kas sistem (expected)", formatRupiahWhole(sum.totalExpectedCash), bold = true)
                    V1Divider()
                    V1MetricRow("Kas aktual tutup shift", formatRupiahWhole(sum.totalClosingCash), bold = true)
                    V1Divider()
                    V1MetricRow(
                        label = "Total selisih kas",
                        value = formatRupiahWhole(sum.totalDifference),
                        valueColor = if (sum.totalDifference == 0L) OwnerGreenInk else FieldErrorColor,
                        bold = true,
                    )
                }

                if (report.byCashierTerminal.isNotEmpty()) {
                    LaporanSectionHeader(title = "Per kasir & terminal", trailingText = "${report.byCashierTerminal.size} grup")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        report.byCashierTerminal.forEachIndexed { idx, group ->
                            if (idx > 0) V1Divider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${group.cashierName} · Terminal ${group.terminalCode}",
                                        style = ownerTextStyle(14.sp, 18.sp, FontWeight.Medium, OwnerTextPrimary),
                                    )
                                    Text(
                                        text = "${group.sessionCount} sesi · Aktual ${formatRupiahWhole(group.totalClosingCash)}",
                                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatRupiahWhole(group.totalExpectedCash),
                                        style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
                                    )
                                    Text(
                                        text = "Selisih ${formatRupiahWhole(group.totalDifference)}",
                                        style = ownerTextStyle(
                                            12.sp,
                                            16.sp,
                                            FontWeight.Medium,
                                            if (group.totalDifference == 0L) OwnerGreenInk else FieldErrorColor,
                                            tabularNumbers = true,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                LaporanSectionHeader(title = "Daftar sesi kas", trailingText = "${report.sessions.size} sesi")
                if (report.sessions.isEmpty()) {
                    LaporanEmptyCard(
                        title = "Tidak ada sesi kas",
                        subtitle = "Tidak ada sesi kas pada filter & periode ini.",
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp)),
                    ) {
                        report.sessions.forEachIndexed { idx, session ->
                            if (idx > 0) V1Divider()
                            CashSessionReportRow(
                                session = session,
                                onClick = onSessionClick?.let { click -> { click(session.id) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CashSessionReportRow(
    session: CashSession,
    onClick: (() -> Unit)?,
) {
    val isOpen = session.status.equals("OPEN", ignoreCase = true)
    val isForced = session.closeMode.equals("FORCED", ignoreCase = true)
    val displayNumber = session.sessionNumber?.takeIf { it.isNotBlank() } ?: "Shift"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "$displayNumber · ${session.userName ?: "Kasir"}",
                style = ownerTextStyle(14.sp, 19.sp, FontWeight.SemiBold, OwnerTextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append("Terminal ${session.terminalCode ?: "-"}")
                    append(" · ")
                    append(if (isOpen) "Terbuka" else if (isForced) "Tutup paksa" else "Tutup normal")
                },
                style = ownerTextStyle(
                    12.sp,
                    16.sp,
                    FontWeight.Normal,
                    if (isOpen) OwnerAmberInk else OwnerTextMuted,
                ),
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatRupiahWhole(session.systemCash ?: session.openingCash),
                style = ownerTextStyle(14.sp, 19.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
            )
            session.difference?.let { diff ->
                Text(
                    text = "Selisih ${formatRupiahWhole(diff)}",
                    style = ownerTextStyle(
                        12.sp,
                        16.sp,
                        FontWeight.Medium,
                        if (diff.signum() == 0) OwnerGreenInk else FieldErrorColor,
                        tabularNumbers = true,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun LaporanStockValuationSection(
    report: StockValuationReport?,
    isLoading: Boolean,
    error: String?,
    outlets: List<ReportFilterOption>,
    selectedOutletId: String?,
    searchQuery: String,
    includeZero: Boolean,
    onSelectOutlet: (String?) -> Unit,
    onSearchChanged: (String) -> Unit,
    onToggleIncludeZero: (Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports-v1-stock-valuation"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (outlets.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                outlets.forEach { outlet ->
                    val selected = selectedOutletId == outlet.id || (selectedOutletId == null && outlet == outlets.first())
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) BrandTint else SurfaceWhite)
                            .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                            .clickable(role = Role.RadioButton) { onSelectOutlet(outlet.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = outlet.label,
                            style = ownerTextStyle(12.5.sp, 17.sp, FontWeight.Medium, if (selected) Brand else Ink),
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChanged,
            label = { Text("Cari SKU atau nama produk") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Checkbox) { onToggleIncludeZero(!includeZero) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = includeZero,
                onCheckedChange = onToggleIncludeZero,
                colors = CheckboxDefaults.colors(checkedColor = Brand),
            )
            Text(
                text = "Sertakan produk dengan stok 0",
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
            )
        }

        when {
            isLoading && report == null -> LaporanLoadingSkeletons()
            error != null && report == null -> LaporanErrorCard(message = error, onRetry = onRetry)
            report == null -> LaporanEmptyCard(
                title = "Data valuasi stok kosong",
                subtitle = "Muat ulang untuk melihat nilai persediaan.",
            )
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    V1MetricRow("Outlet", report.outletName.ifBlank { "-" })
                    V1Divider()
                    V1MetricRow("Total SKU", "${report.totalSkuCount} produk")
                    V1Divider()
                    V1MetricRow("Total kuantitas", report.totalQuantity.stripTrailingZeros().toPlainString())
                    V1Divider()
                    V1MetricRow(
                        label = "Total valuasi persediaan",
                        value = formatRupiahWhole(report.totalValuation),
                        valueColor = OwnerGreenInk,
                        bold = true,
                    )
                }

                if (report.items.isEmpty()) {
                    LaporanEmptyCard(
                        title = "Tidak ada item stok",
                        subtitle = "Ubah kata kunci pencarian atau centang stok 0.",
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp)),
                    ) {
                        report.items.forEachIndexed { idx, item ->
                            if (idx > 0) V1Divider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.productName,
                                        style = ownerTextStyle(14.sp, 19.sp, FontWeight.Medium, OwnerTextPrimary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.sku} · ${item.quantity.stripTrailingZeros().toPlainString()} ${item.baseUnitSymbol} × ${formatRupiahWhole(item.avgCost)}",
                                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatRupiahWhole(item.valuation),
                                    style = ownerTextStyle(14.sp, 19.sp, FontWeight.SemiBold, OwnerTextPrimary, tabularNumbers = true),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun V1MetricRow(
    label: String,
    value: String,
    valueColor: Color = OwnerTextPrimary,
    bold: Boolean = false,
    rowModifier: Modifier = Modifier,
) {
    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                13.5.sp,
                18.sp,
                if (bold) FontWeight.SemiBold else FontWeight.Normal,
                if (bold) OwnerTextPrimary else OwnerTextMuted,
            ),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = ownerTextStyle(
                14.sp,
                19.sp,
                if (bold) FontWeight.Bold else FontWeight.Medium,
                valueColor,
                tabularNumbers = true,
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun V1Divider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerLine),
    )
}
