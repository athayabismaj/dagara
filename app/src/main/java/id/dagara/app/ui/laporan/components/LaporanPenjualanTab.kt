package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.laporan.LAPORAN_DEFAULT_DAILY_LIMIT
import id.dagara.app.ui.laporan.LaporanPeriodOption
import id.dagara.app.ui.laporan.LaporanUiState
import id.dagara.app.ui.laporan.buildPaymentMethodRows
import id.dagara.app.ui.laporan.dailyHeadingLabel
import id.dagara.app.ui.laporan.filterActiveDailyRows
import id.dagara.app.ui.laporan.formatLaporanComparison
import id.dagara.app.ui.laporan.formatLaporanPercent
import id.dagara.app.ui.laporan.formatMinusRupiah
import id.dagara.app.ui.laporan.resolveLaporanPreviousRange
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun LaporanPenjualanTab(
    state: LaporanUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onShowThisMonth: () -> Unit,
    onToggleExpandDaily: () -> Unit,
) {
    if (state.isLoadingSales && state.salesReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Penjualan bersih",
                leftSub = "",
                rightAmount = "",
                rightSub = "",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-penjualan-summary",
                isLoading = true,
                reduceMotion = reduceMotion,
            )
            SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
        }
        return
    }

    val error = state.salesError
    if (error != null && state.salesReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Penjualan bersih",
                leftSub = state.periodCaption,
                rightAmount = formatRupiahFull(0L),
                rightSub = "Gagal dimuat",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-penjualan-summary",
            )
            id.dagara.app.ui.keuangan.shared.EmptyStateBlock(
                icon = KeuanganIcons.Alert,
                title = "Laporan gagal dimuat",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
                colors = colors,
                actionTestTag = "laporan-penjualan-error",
            )
        }
        return
    }

    val report = state.salesReport
    val summary = report?.summary
    val activeDays = filterActiveDailyRows(report?.daily.orEmpty())
    val hasSales = (summary?.transactionCount ?: 0L) > 0L || (summary?.refundCount ?: 0L) > 0L || activeDays.isNotEmpty()
    val netAfterRefund = summary?.netSalesAfterRefunds ?: 0L
    val profitAfterRefund = summary?.grossProfitAfterRefunds ?: 0L
    val trxCount = summary?.transactionCount ?: 0L
    val prevRange = resolveLaporanPreviousRange(state.period, state.customStart, state.customEnd, state.today)
    val prevSummary = state.prevSalesReport?.summary
    val salesComparison = if (hasSales && prevRange != null && prevSummary != null) {
        formatLaporanComparison(netAfterRefund, prevSummary.netSalesAfterRefunds, prevRange.label)
    } else {
        null
    }
    val profitComparison = if (hasSales && prevRange != null && prevSummary != null && prevSummary.netSalesAfterRefunds > 0L) {
        formatLaporanComparison(profitAfterRefund, prevSummary.grossProfitAfterRefunds, prevRange.label)
    } else {
        null
    }

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SummaryOneRow(
            leftLabel = "Penjualan bersih",
            leftSub = state.periodCaption,
            rightAmount = formatRupiahFull(netAfterRefund),
            rightSub = if (trxCount > 0L) "$trxCount transaksi" else "Belum ada transaksi",
            rightSubAnnotated = salesComparison?.let { comparisonAnnotatedString(it, colors) },
            gutter = gutter,
            colors = colors,
            testTag = "laporan-penjualan-summary",
        )

        if (!hasSales) {
            LaporanEmptyState(
                icon = KeuanganIcons.ChartUp,
                title = if (state.period == LaporanPeriodOption.HARI_INI) {
                    "Belum ada penjualan hari ini"
                } else {
                    "Belum ada penjualan"
                },
                body = "Penjualan muncul di sini setelah kasir mencatat transaksi.",
                period = state.period,
                colors = colors,
                onShowThisMonth = onShowThisMonth,
                testTag = "laporan-penjualan-empty",
            )
            return@Column
        }

        val safeSummary = summary!!
        val avgTicket = if (trxCount > 0L) {
            BigDecimal.valueOf(safeSummary.netSales).divide(BigDecimal.valueOf(trxCount), 0, RoundingMode.HALF_UP).toLong()
        } else {
            0L
        }
        val netCogs = (safeSummary.cogs - safeSummary.refundCogsReturned).coerceAtLeast(0L)
        val cellPadH = if (isTablet) 20.dp else 16.dp
        val cellPadTop = if (isTablet) 16.dp else 14.dp
        val cellPadBottom = if (isTablet) 18.dp else 16.dp

        Box(modifier = Modifier.padding(horizontal = gutter)) {
            ListCard(colors = colors) {
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = cellPadH, end = cellPadH, top = cellPadTop, bottom = cellPadBottom),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Laba kotor",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        )
                        Text(
                            formatRupiahFull(profitAfterRefund),
                            style = keuanganTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Margin ${formatLaporanPercent(profitAfterRefund, netAfterRefund)}",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                        )
                        if (profitComparison != null) {
                            Text(
                                text = comparisonAnnotatedString(profitComparison, colors),
                                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.garis),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = cellPadH, end = cellPadH, top = cellPadTop, bottom = cellPadBottom),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Rata-rata nota",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        )
                        Text(
                            formatRupiahFull(avgTicket),
                            style = keuanganTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Dari $trxCount transaksi",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                        )
                    }
                }
            }
        }

        Column {
            LaporanSectionHeader(title = "Rincian", gutter = gutter, colors = colors)
            LaporanKeyValueCard(
                rows = listOf(
                    LaporanKvRow("Penjualan kotor", formatRupiahFull(safeSummary.grossSales)),
                    LaporanKvRow("Diskon", formatMinusRupiah(safeSummary.discounts), isZero = safeSummary.discounts == 0L),
                    LaporanKvRow("Refund", formatMinusRupiah(safeSummary.refundTaxableBase), isZero = safeSummary.refundTaxableBase == 0L),
                    LaporanKvRow("Penjualan bersih", formatRupiahFull(netAfterRefund), isTotal = true),
                    LaporanKvRow("Modal (HPP)", formatMinusRupiah(netCogs), isZero = netCogs == 0L),
                    LaporanKvRow("Laba kotor", formatRupiahFull(profitAfterRefund), isTotal = true),
                ),
                isTablet = isTablet,
                gutter = gutter,
                colors = colors,
                testTag = "laporan-penjualan-rincian",
            )
            LaporanFootnote(
                text = "Laba kotor belum dikurangi biaya operasional.",
                gutter = gutter,
                colors = colors,
            )
        }

        Column {
            LaporanSectionHeader(title = "Metode pembayaran", gutter = gutter, colors = colors)
            val methodRows = buildPaymentMethodRows(report?.byPaymentMethod.orEmpty())
            val kvRows = buildList {
                methodRows.forEach { method ->
                    add(
                        LaporanKvRow(
                            label = method.label,
                            value = formatRupiahFull(method.amount),
                            prefixMuted = method.percentText,
                            isZero = method.amount == 0L,
                        )
                    )
                }
                add(LaporanKvRow("Total ditagih", formatRupiahFull(safeSummary.totalBilled), isTotal = true))
            }
            LaporanKeyValueCard(
                rows = kvRows,
                isTablet = isTablet,
                gutter = gutter,
                colors = colors,
                testTag = "laporan-penjualan-metode",
            )
            if (safeSummary.tax > 0L) {
                LaporanFootnote(
                    text = "Total ditagih sudah termasuk pajak ${formatRupiahFull(safeSummary.tax)}.",
                    gutter = gutter,
                    colors = colors,
                )
            }
        }

        if (activeDays.isNotEmpty()) {
            Column {
                LaporanSectionHeader(
                    title = "Per hari",
                    trailing = "${activeDays.size} hari",
                    gutter = gutter,
                    colors = colors,
                )
                val shown = if (state.expandDaily) activeDays else activeDays.take(LAPORAN_DEFAULT_DAILY_LIMIT)
                val hPadStart = if (isTablet) 20.dp else 16.dp
                val hPadEnd = if (isTablet) 20.dp else 16.dp
                Box(modifier = Modifier.padding(horizontal = gutter)) {
                    ListCard(colors = colors) {
                        shown.forEachIndexed { index, day ->
                            if (index > 0) {
                                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            }
                            val parsed = parseLocalDate(day.date) ?: state.today
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = hPadStart, end = hPadEnd, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                KeuanganDateTile(date = parsed, today = state.today, colors = colors)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = dailyHeadingLabel(parsed, state.today),
                                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${day.metrics.transactionCount} transaksi",
                                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = formatRupiahFull(day.metrics.netSalesAfterRefunds),
                                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "Laba ${formatRupiahFull(day.metrics.grossProfitAfterRefunds)}",
                                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (activeDays.size > LAPORAN_DEFAULT_DAILY_LIMIT) {
                            LaporanMoreButton(
                                text = if (state.expandDaily) {
                                    "Tampilkan lebih sedikit"
                                } else {
                                    "Lihat semua (${activeDays.size})"
                                },
                                colors = colors,
                                onClick = onToggleExpandDaily,
                                testTag = "laporan-daily-more",
                            )
                        }
                    }
                }
            }
        }
    }
}
