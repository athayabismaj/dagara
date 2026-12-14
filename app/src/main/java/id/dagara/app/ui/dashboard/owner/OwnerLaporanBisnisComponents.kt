package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.remote.CashierSalesSummaryDto
import id.dagara.app.data.remote.DailySalesSummaryDto
import id.dagara.app.data.remote.PaymentMethodSummaryDto
import id.dagara.app.data.remote.SalesReportResponseDto
import id.dagara.app.data.remote.TopProductSalesDto
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

private val LaporanErrorBg = Color(0xFFFDF0F3)
private val LaporanErrorBorder = Color(0xFFF5C6D3)
private val LaporanSecondaryBarColor = Color(0xFF8BB5A3)
private val LaporanTabletCardBorder = Color(0xFFE0E1DF)

@Composable
internal fun OwnerLaporanSegmentedTabs(
    selectedTab: LaporanBisnisTab,
    transactionTotal: Long,
    onSelectTab: (LaporanBisnisTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val salesLabel = if (transactionTotal > 0L) {
        "Transaksi (${formatLaporanNumber(transactionTotal)})"
    } else {
        LaporanBisnisTab.TRANSAKSI.label
    }
    val options = remember(salesLabel) {
        listOf(
            GreenSegmentedOption(
                value = LaporanBisnisTab.RINGKASAN,
                label = LaporanBisnisTab.RINGKASAN.label,
                icon = null,
                testTag = "reports-tab-ringkasan"
            ),
            GreenSegmentedOption(
                value = LaporanBisnisTab.PRODUK_KASIR,
                label = LaporanBisnisTab.PRODUK_KASIR.label,
                icon = null,
                testTag = "reports-tab-produk-kasir"
            ),
            GreenSegmentedOption(
                value = LaporanBisnisTab.TRANSAKSI,
                label = salesLabel,
                icon = null,
                testTag = "reports-tab-transaksi"
            )
        )
    }

    GreenHeaderSegmentedControl(
        options = options,
        selectedValue = selectedTab,
        onSelect = { tab ->
            if (tab != selectedTab) {
                onSelectTab(tab)
            }
        },
        groupContentDescription = "Bagian laporan bisnis",
        modifier = modifier,
        testTag = "reports-segmented-control",
        labelFontSize = 13.sp,
        minLabelFontSize = 11.sp,
        optionHorizontalPadding = 6.dp,
        tabularNumbers = true
    )
}

@Composable
internal fun LaporanSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    trailingColor: Color = OwnerTextMuted
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(20.dp)
                .semantics { heading() }
        )

        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = trailingText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = trailingColor,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }
    }
}

@Composable
internal fun LaporanProportionBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(OwnerQuickActionSurface)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(fillColor)
            )
        }
    }
}

@Composable
internal fun LaporanPeriodHighlightsSection(
    report: SalesReportResponseDto,
    startDate: String,
    endDate: String,
    isTablet: Boolean = false,
    modifier: Modifier = Modifier
) {
    val totals = report.totals
    val receivables = report.receivables
    val voided = report.voided
    val revenueBase = if (totals.netRevenue.signum() > 0) totals.netRevenue else totals.grossRevenue
    val aov = remember(revenueBase, totals.transactionCount) {
        computeLaporanAverageOrderValue(revenueBase, totals.transactionCount)
    }
    val marginPct = remember(totals.grossProfit, revenueBase) {
        formatLaporanPercent(totals.grossProfit, revenueBase)
    }
    val totalStatusCount = remember(report.transactionStatuses, voided) {
        report.transactionStatuses.sumOf { it.transactionCount } + voided.transactionCount
    }
    val lunasCount = remember(report.transactionStatuses) {
        report.transactionStatuses
            .filter { it.status.lowercase() in setOf("paid", "lunas", "completed", "success") }
            .sumOf { it.transactionCount }
    }
    val txSubtext = if (totalStatusCount > 0L) {
        "${formatLaporanPercent(BigDecimal.valueOf(lunasCount), BigDecimal.valueOf(totalStatusCount))} lunas"
    } else {
        "Periode terpilih"
    }
    val hasDeductions = totals.discountAmount.signum() > 0 || totals.refundAmount.signum() > 0
    val showAdjustments = hasDeductions || voided.transactionCount > 0L

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LaporanSectionHeader(
            title = "Sorotan periode",
            trailingText = formatLaporanRangeText(startDate, endDate)
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LaporanKpiCard(
                    label = "Total transaksi",
                    value = formatLaporanCount(totals.transactionCount, "nota"),
                    subtext = txSubtext,
                    isTablet = isTablet,
                    modifier = Modifier.weight(1f).testTag("reports-kpi-tx-count")
                )
                LaporanKpiCard(
                    label = "Rata-rata nota",
                    value = formatRupiahWhole(aov),
                    subtext = "Per transaksi",
                    isTablet = isTablet,
                    modifier = Modifier.weight(1f).testTag("reports-kpi-aov")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LaporanKpiCard(
                    label = "Margin laba kotor",
                    value = marginPct,
                    subtext = "Sebelum biaya operasional",
                    valueColor = OwnerGreenInk,
                    isTablet = isTablet,
                    modifier = Modifier.weight(1f).testTag("reports-kpi-profit")
                )
                LaporanKpiCard(
                    label = "Piutang periode",
                    value = if (totals.outstandingAmount.signum() > 0) {
                        formatRupiahWhole(totals.outstandingAmount)
                    } else {
                        "Rp 0"
                    },
                    subtext = if (receivables.receivableCount > 0L) {
                        formatLaporanCount(receivables.receivableCount, "nota belum lunas")
                    } else {
                        "Semua lunas"
                    },
                    valueColor = if (totals.outstandingAmount.signum() > 0) OwnerAmberInk else OwnerGreenInk,
                    isTablet = isTablet,
                    modifier = Modifier.weight(1f).testTag("reports-kpi-receivables")
                )
            }
        }

        if (showAdjustments) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("reports-adjustments-card")
            ) {
                LaporanRowDivider()
                if (hasDeductions) {
                    LaporanSummaryRow(
                        label = "Penjualan kotor",
                        value = formatRupiahWhole(totals.grossRevenue),
                        verticalPadding = 10.dp
                    )
                    if (totals.discountAmount.signum() > 0) {
                        LaporanRowDivider()
                        LaporanSummaryRow(
                            label = "Potongan / diskon",
                            value = "-${formatRupiahWhole(totals.discountAmount)}",
                            valueColor = OwnerAmberInk,
                            verticalPadding = 10.dp
                        )
                    }
                    if (totals.refundAmount.signum() > 0) {
                        LaporanRowDivider()
                        LaporanSummaryRow(
                            label = "Retur / refund",
                            value = "-${formatRupiahWhole(totals.refundAmount)}",
                            valueColor = FieldErrorColor,
                            verticalPadding = 10.dp
                        )
                    }
                    LaporanRowDivider()
                    LaporanSummaryRow(
                        label = "Penjualan bersih",
                        value = formatRupiahWhole(totals.netRevenue),
                        labelWeight = FontWeight.Medium,
                        labelColor = OwnerTextPrimary,
                        valueColor = OwnerTextPrimary,
                        valueWeight = FontWeight.SemiBold,
                        verticalPadding = 10.dp,
                        rowModifier = Modifier.testTag("reports-net-revenue-row")
                    )
                }
                if (voided.transactionCount > 0L) {
                    if (hasDeductions) {
                        LaporanRowDivider()
                    }
                    LaporanSummaryRow(
                        label = "Transaksi dibatalkan",
                        value = "${formatLaporanCount(voided.transactionCount, "nota")} \u00B7 ${formatRupiahWhole(voided.amount)}",
                        valueColor = FieldErrorColor,
                        verticalPadding = 10.dp,
                        rowModifier = Modifier.testTag("reports-voided-row")
                    )
                }
                LaporanRowDivider()
            }
        }
    }
}

@Composable
private fun LaporanKpiCard(
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
    valueColor: Color = OwnerTextPrimary,
    isTablet: Boolean = false,
) {
    val cardBg = if (isTablet) SurfaceWhite else Color.Transparent
    val cardBorder = if (isTablet) LaporanTabletCardBorder else OwnerCardBorder
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerTextMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                letterSpacing = (-0.01).em,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtext,
            style = ownerTextStyle(
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerTextMuted,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun LaporanDailySalesSection(
    startDate: String,
    endDate: String,
    dailySales: List<DailySalesSummaryDto>,
    modifier: Modifier = Modifier
) {
    var showAllDays by rememberSaveable(startDate, endDate) { mutableStateOf(false) }
    val sortedDesc = remember(dailySales) { dailySales.sortedByDescending { it.date } }
    val visibleDays = if (showAllDays) sortedDesc else sortedDesc.take(5)
    val totalRevenue = remember(sortedDesc) {
        sortedDesc.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.totalRevenue) }
    }
    val maxDayRevenue = remember(sortedDesc) {
        sortedDesc.maxOfOrNull { it.totalRevenue } ?: BigDecimal.ZERO
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LaporanSectionHeader(
            title = "Tren penjualan harian",
            trailingText = if (dailySales.isNotEmpty()) "${dailySales.size} hari" else null
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (dailySales.isEmpty()) {
            LaporanEmptyInlineText("Belum ada penjualan pada rentang tanggal ini.")
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                visibleDays.forEachIndexed { index, sale ->
                    if (index > 0) {
                        LaporanRowDivider()
                    }
                    val hasVoid = sale.voidedTransactionCount > 0L
                    val sharePct = formatLaporanPercent(sale.totalRevenue, totalRevenue)
                    val barFraction = computeLaporanBarFraction(sale.totalRevenue, maxDayRevenue)
                    val isPeak = maxDayRevenue.signum() > 0 && sale.totalRevenue.compareTo(maxDayRevenue) == 0
                    val subtitleText = buildString {
                        append(formatLaporanCount(sale.transactionCount, "transaksi"))
                        if (hasVoid) {
                            append(" \u00B7 ${sale.voidedTransactionCount} batal")
                        }
                        if (sale.totalDp.signum() > 0) {
                            append(" \u00B7 DP ${formatLaporanShortCurrency(sale.totalDp)}")
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = formatLaporanWeekdayShortDate(sale.date),
                                    style = ownerTextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = OwnerTextPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitleText,
                                    style = ownerTextStyle(
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = OwnerTextMuted,
                                        tabularNumbers = true
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = formatRupiahWhole(sale.totalRevenue),
                                    style = ownerTextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OwnerTextPrimary,
                                        tabularNumbers = true
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = sharePct,
                                    style = ownerTextStyle(
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isPeak) OwnerGreenInk else OwnerTextMuted,
                                        tabularNumbers = true
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        LaporanProportionBar(
                            fraction = barFraction,
                            fillColor = if (isPeak) OwnerHeroGreen else LaporanSecondaryBarColor
                        )
                    }
                }
            }

            if (sortedDesc.size > 5) {
                LaporanExpandTextButton(
                    expanded = showAllDays,
                    collapsedLabel = "Lihat semua (${sortedDesc.size} hari)",
                    expandedLabel = "Tampilkan lebih sedikit",
                    onToggle = { showAllDays = !showAllDays },
                    testTag = "reports-daily-expand-btn"
                )
            }
        }
    }
}

internal fun laporanPaymentMethodIcon(method: String): ImageVector = when (method.trim().lowercase()) {
    "cash", "tunai" -> OwnerIcons.Banknote
    "qris", "qr" -> OwnerIcons.Qris
    "transfer", "bank_transfer", "bank", "transfer bank" -> OwnerIcons.BankTransfer
    "dp", "partial", "ewallet", "e-wallet", "gopay", "ovo", "dana", "shopeepay", "linkaja" -> OwnerIcons.Wallet
    "debt", "hutang", "credit", "piutang" -> OwnerIcons.Receipt
    else -> OwnerIcons.CreditCard
}

internal fun laporanPaymentMethodIconTint(method: String): Color = when (method.trim().lowercase()) {
    "debt", "hutang", "credit", "piutang", "dp", "partial" -> OwnerAmberInk
    else -> OwnerGreenInk
}

@Composable
internal fun LaporanPaymentMethodsSection(
    paymentMethods: List<PaymentMethodSummaryDto>,
    modifier: Modifier = Modifier
) {
    val sorted = remember(paymentMethods) { paymentMethods.sortedByDescending { it.amount } }
    val total = remember(sorted) {
        sorted.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LaporanSectionHeader(
            title = "Metode pembayaran",
            trailingText = if (total.signum() > 0) formatRupiahWhole(total) else null
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (sorted.isEmpty()) {
            LaporanEmptyInlineText("Belum ada pembayaran pada rentang tanggal ini.")
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                sorted.forEachIndexed { index, item ->
                    if (index > 0) {
                        LaporanIndentedDivider(startPadding = 42.dp)
                    }
                    val shareText = formatLaporanPercent(item.amount, total)
                    val barFraction = computeLaporanBarFraction(item.amount, total)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 28.dp, height = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = laporanPaymentMethodIcon(item.method),
                                tint = laporanPaymentMethodIconTint(item.method),
                                size = 24.dp
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = toLaporanPaymentMethodLabel(item.method),
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = OwnerTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatLaporanCount(item.paymentCount, "pembayaran"),
                                        style = ownerTextStyle(
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = OwnerTextMuted,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formatRupiahWhole(item.amount),
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = OwnerTextPrimary,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = shareText,
                                        style = ownerTextStyle(
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (index == 0) OwnerGreenInk else OwnerTextMuted,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            LaporanProportionBar(
                                fraction = barFraction,
                                fillColor = if (index == 0) OwnerHeroGreen else LaporanSecondaryBarColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LaporanTopProductsSection(
    products: List<TopProductSalesDto>,
    modifier: Modifier = Modifier
) {
    var showAllProducts by rememberSaveable(products.size) { mutableStateOf(false) }
    val visibleProducts = if (showAllProducts) products else products.take(5)
    val maxRevenue = remember(products) {
        products.maxOfOrNull { it.revenue } ?: BigDecimal.ZERO
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LaporanSectionHeader(
            title = "Produk terlaris",
            trailingText = if (products.isEmpty()) null else "Top ${visibleProducts.size}"
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (products.isEmpty()) {
            LaporanEmptyInlineText("Belum ada produk terjual pada rentang tanggal ini.")
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                visibleProducts.forEachIndexed { index, product ->
                    if (index > 0) {
                        LaporanIndentedDivider(startPadding = 42.dp)
                    }
                    val isFirst = index == 0
                    val marginPct = formatLaporanPercent(product.grossProfit, product.revenue)
                    val barFraction = computeLaporanBarFraction(product.revenue, maxRevenue)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 28.dp, height = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = ownerTextStyle(
                                    fontSize = if (isFirst) 15.sp else 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = if (isFirst) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isFirst) OwnerGreenInk else OwnerTextMuted,
                                    tabularNumbers = true
                                )
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = product.productName,
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = OwnerTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val detailText = if (product.grossProfit.signum() != 0) {
                                        "${product.qtySold.stripTrailingZeros().toPlainString()} terjual \u00B7 Laba ${formatLaporanShortCurrency(product.grossProfit)}"
                                    } else {
                                        "${product.qtySold.stripTrailingZeros().toPlainString()} terjual"
                                    }
                                    Text(
                                        text = detailText,
                                        style = ownerTextStyle(
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = OwnerTextMuted,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formatRupiahWhole(product.revenue),
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = OwnerTextPrimary,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (product.grossProfit.signum() != 0) {
                                        Text(
                                            text = "$marginPct margin",
                                            style = ownerTextStyle(
                                                fontSize = 12.5.sp,
                                                lineHeight = 17.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isFirst) OwnerGreenInk else OwnerTextMuted,
                                                tabularNumbers = true
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            LaporanProportionBar(
                                fraction = barFraction,
                                fillColor = if (isFirst) OwnerHeroGreen else LaporanSecondaryBarColor
                            )
                        }
                    }
                }
            }

            if (products.size > 5) {
                LaporanExpandTextButton(
                    expanded = showAllProducts,
                    collapsedLabel = "Lihat semua (${products.size} produk)",
                    expandedLabel = "Tampilkan top 5",
                    onToggle = { showAllProducts = !showAllProducts },
                    testTag = "reports-products-expand-btn"
                )
            }
        }
    }
}

@Composable
internal fun LaporanCashierPerformanceSection(
    cashiers: List<CashierSalesSummaryDto>,
    modifier: Modifier = Modifier
) {
    val sortedCashiers = remember(cashiers) { cashiers.sortedByDescending { it.revenue } }
    val totalCashierRevenue = remember(sortedCashiers) {
        sortedCashiers.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.revenue) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LaporanSectionHeader(
            title = "Performa kasir",
            trailingText = if (sortedCashiers.isNotEmpty()) "${sortedCashiers.size} kasir" else null
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (sortedCashiers.isEmpty()) {
            LaporanEmptyInlineText("Belum ada transaksi kasir pada rentang tanggal ini.")
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                sortedCashiers.forEachIndexed { index, cashier ->
                    if (index > 0) {
                        LaporanIndentedDivider(startPadding = 42.dp)
                    }
                    val isFirst = index == 0
                    val sharePct = remember(cashier.revenue, totalCashierRevenue) {
                        formatLaporanPercent(cashier.revenue, totalCashierRevenue)
                    }
                    val barFraction = computeLaporanBarFraction(cashier.revenue, totalCashierRevenue)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 28.dp, height = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = OwnerIcons.UserSingle,
                                tint = if (isFirst) OwnerGreenInk else OwnerTextMuted,
                                size = 24.dp
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = cashier.cashierName,
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = OwnerTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitleText = if (cashier.transactionCount > 0L) {
                                        "${formatLaporanCount(cashier.transactionCount, "transaksi")} \u00B7 $sharePct"
                                    } else {
                                        "0 transaksi"
                                    }
                                    Text(
                                        text = subtitleText,
                                        style = ownerTextStyle(
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = OwnerTextMuted,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formatRupiahWhole(cashier.revenue),
                                        style = ownerTextStyle(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = OwnerTextPrimary,
                                            tabularNumbers = true
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (cashier.grossProfit.signum() > 0) {
                                        Text(
                                            text = "Laba ${formatLaporanShortCurrency(cashier.grossProfit)}",
                                            style = ownerTextStyle(
                                                fontSize = 12.5.sp,
                                                lineHeight = 17.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isFirst) OwnerGreenInk else OwnerTextMuted,
                                                tabularNumbers = true
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            LaporanProportionBar(
                                fraction = barFraction,
                                fillColor = if (isFirst) OwnerHeroGreen else LaporanSecondaryBarColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LaporanSalesTransactionRow(
    transaction: CashTransaction,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val remaining = transaction.remainingAmount
        ?: transaction.total.subtract(transaction.paidAmount).coerceAtLeast(BigDecimal.ZERO)
    val isVoided = transaction.status.equals("voided", ignoreCase = true) ||
        transaction.status.equals("void", ignoreCase = true) ||
        transaction.status.equals("cancelled", ignoreCase = true) ||
        transaction.status.equals("canceled", ignoreCase = true)
    val displayStatus = if (!isVoided && remaining.signum() == 0) {
        "Lunas"
    } else {
        toLaporanStatusLabel(transaction.status)
    }
    val statusIconTint = when {
        isVoided -> OwnerTextMuted
        remaining.signum() > 0 -> OwnerAmberInk
        else -> OwnerGreenInk
    }
    val customerLabel = transaction.customerName?.takeIf { it.isNotBlank() } ?: "Pelanggan umum"
    val timeLabel = formatLaporanTimestamp(transaction.createdAt)
    val methodLabel = transaction.paymentMethods
        .firstOrNull()
        ?.takeIf { it.isNotBlank() }
        ?.let { toLaporanPaymentMethodLabel(it) }
    val cashierLabel = transaction.cashierName?.takeIf { it.isNotBlank() }
    val metaLine = listOfNotNull(timeLabel, methodLabel, cashierLabel).joinToString(" \u00B7 ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(vertical = 14.dp)
            .testTag("reports-tx-row-${transaction.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .semantics { contentDescription = displayStatus },
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Receipt,
                tint = statusIconTint,
                size = 24.dp
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = customerLabel,
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isVoided) OwnerTextMuted else OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = transaction.receiptId,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerTextMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaLine,
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerTextMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = formatRupiahWhole(transaction.total),
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isVoided) OwnerTextMuted else OwnerTextPrimary,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = if (!isVoided && remaining.signum() > 0) {
                    "Sisa ${formatLaporanShortCurrency(remaining)}"
                } else {
                    displayStatus
                },
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = when {
                        isVoided -> OwnerTextMuted
                        remaining.signum() > 0 -> OwnerAmberInk
                        else -> OwnerGreenInk
                    },
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        if (onClick != null) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = OwnerTextMuted,
                size = 20.dp
            )
        }
    }
}

@Composable
internal fun LaporanEmptyCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.DocumentReport,
            tint = OwnerTextMuted,
            size = 30.dp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerTextMuted
            ),
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerGreenInk, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 20.dp)
                    .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerGreenInk
                    )
                )
            }
        }
    }
}

@Composable
internal fun LaporanErrorCard(
    message: String,
    onRetry: () -> Unit,
    retryTag: String = "reports-retry-btn",
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LaporanErrorBg)
            .border(1.dp, LaporanErrorBorder, shape)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.AlertCircle,
            tint = FieldErrorColor,
            size = 24.dp
        )
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = FieldErrorColor
            ),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerHeroGreen)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 20.dp)
                .testTag(retryTag),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Coba lagi",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

@Composable
internal fun LaporanLoadingSkeletons(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.width(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(15.dp))
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.35f).height(13.dp))
                }
                SkeletonBox(modifier = Modifier.width(80.dp).height(15.dp))
            }
        }
    }
}

@Composable
private fun LaporanExpandTextButton(
    expanded: Boolean,
    collapsedLabel: String,
    expandedLabel: String,
    onToggle: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onToggle
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (expanded) expandedLabel else collapsedLabel,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = OwnerGreenInk,
                tabularNumbers = true
            )
        )
    }
}

@Composable
private fun LaporanRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerLine)
    )
}

@Composable
private fun LaporanIndentedDivider(
    startPadding: Dp = 52.dp,
    endPadding: Dp = 0.dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = endPadding)
            .height(1.dp)
            .background(OwnerLine)
    )
}

@Composable
private fun LaporanSummaryRow(
    label: String,
    value: String,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = OwnerTextMuted,
    valueColor: Color = OwnerTextPrimary,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: TextUnit = 15.sp,
    verticalPadding: Dp = 12.dp,
    rowModifier: Modifier = Modifier
) {
    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .padding(vertical = verticalPadding),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(20.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun LaporanEmptyInlineText(message: String) {
    Text(
        text = message,
        style = ownerTextStyle(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Normal,
            color = OwnerTextMuted
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    )
}
