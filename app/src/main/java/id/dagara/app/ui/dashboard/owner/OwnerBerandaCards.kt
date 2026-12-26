package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val MASK_MONEY = "Rp ••••••"

@Composable
internal fun OwnerPeriodSegmentedRow(
    selectedPeriod: Period,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onSelectPeriod: (Period) -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val segments = remember {
        listOf(
            Period.HARI to "Hari",
            Period.MINGGU to "Minggu",
            Period.BULAN to "Bulan",
        )
    }
    val heightDp = if (isTablet) 40.dp else 36.dp
    val customActive = selectedPeriod == Period.KUSTOM

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionLeft || ev.key == Key.DirectionRight)
                ) {
                    val idx = segments.indexOfFirst { it.first == selectedPeriod }.let {
                        if (it < 0) 0 else it
                    }
                    val next = if (ev.key == Key.DirectionRight) (idx + 1) % 3 else (idx + 2) % 3
                    onSelectPeriod(segments[next].first)
                    true
                } else {
                    false
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (isTablet) Modifier.widthIn(max = 320.dp).weight(1f, fill = false)
                    else Modifier.weight(1f)
                )
                .height(heightDp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.jalurSegmented)
                .padding(2.dp)
                .testTag("owner-period-segmented"),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            segments.forEach { (period, label) ->
                val isSelected = selectedPeriod == period
                val pillColor = if (isSelected) colors.pilSegmentedAktif else Color.Transparent
                Surface(
                    color = pillColor,
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = if (isSelected && !colors.isDark) 1.dp else 0.dp,
                    border = if (isSelected && !colors.isDark) BorderStroke(1.dp, colors.garis) else null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelectPeriod(period) },
                        )
                        .semantics { selected = isSelected }
                        .testTag("owner-period-${period.name}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = berandaTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) colors.teks else colors.teksKedua,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(heightDp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (customActive) colors.teks else Color.Transparent)
                .then(
                    if (customActive) Modifier
                    else Modifier.border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
                )
                .clickable(role = Role.Button, onClick = onOpenCalendar)
                .semantics {
                    contentDescription = "Pilih rentang tanggal"
                    stateDescription = if (customActive) "Rentang kustom aktif" else "Nonaktif"
                }
                .testTag("owner-period-calendar-btn"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DateRange,
                contentDescription = "Pilih rentang tanggal",
                tint = if (customActive) colors.latar else colors.teksKedua,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun OwnerNetSalesCard(
    state: DashboardUiState,
    isTabletLandscape: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onSelectPeriod: (Period) -> Unit,
    onOpenCalendar: () -> Unit,
    onToggleHidden: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner-net-sales-card"),
    ) {
        val horizontalPad = if (isTablet) 24.dp else 16.dp
        val verticalPad = if (isTablet) 20.dp else 16.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = verticalPad),
        ) {
            OwnerPeriodSegmentedRow(
                selectedPeriod = state.period,
                isTablet = isTablet,
                colors = colors,
                onSelectPeriod = onSelectPeriod,
                onOpenCalendar = onOpenCalendar,
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (isTabletLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1.25f)) {
                        NetSalesHeaderAndAmount(
                            state = state,
                            isTablet = true,
                            isTabletLandscape = true,
                            colors = colors,
                            onToggleHidden = onToggleHidden,
                        )
                    }
                    NetSalesThreeColumns(
                        state = state,
                        colors = colors,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                NetSalesHeaderAndAmount(
                    state = state,
                    isTablet = isTablet,
                    isTabletLandscape = false,
                    colors = colors,
                    onToggleHidden = onToggleHidden,
                )
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Spacer(modifier = Modifier.height(14.dp))
                NetSalesThreeColumns(
                    state = state,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun NetSalesHeaderAndAmount(
    state: DashboardUiState,
    isTablet: Boolean,
    isTabletLandscape: Boolean,
    colors: DagaraColorTokens,
    onToggleHidden: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Penjualan bersih",
            style = berandaTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teksKedua,
            ),
        )
        if (state.period == Period.KUSTOM && state.customRange != null) {
            Text(
                text = "· ${formatCustomRangeChipLabel(state.customRange)}",
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                ),
                modifier = Modifier.testTag("owner-net-sales-custom-range-label"),
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onToggleHidden)
                .semantics {
                    contentDescription = if (state.balanceHidden) "Tampilkan nominal" else "Sembunyikan nominal"
                }
                .testTag("owner-dashboard-toggle-privacy"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (state.balanceHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (state.balanceHidden) "Tampilkan angka" else "Sembunyikan angka",
                tint = colors.teksKedua,
                modifier = Modifier.size(20.dp),
            )
        }
    }

    // Angka besar Penjualan bersih TETAP ditulis lengkap (Putaran 6)
    val amountText = when {
        state.isLoading || state.netSalesUnavailable -> "—"
        state.balanceHidden -> MASK_MONEY
        else -> formatRupiahSpaced(state.netSales)
    }
    val amountFontSize = when {
        isTabletLandscape -> 34.sp
        isTablet -> 40.sp
        else -> 32.sp
    }
    val amountLineHeight = when {
        isTabletLandscape -> 42.sp
        isTablet -> 48.sp
        else -> 40.sp
    }
    Text(
        text = amountText,
        style = berandaTextStyle(
            fontSize = amountFontSize,
            lineHeight = amountLineHeight,
            fontWeight = FontWeight.Bold,
            color = colors.teks,
            letterSpacing = (-0.6).sp,
            tabularNumbers = true,
        ),
        maxLines = 2,
        modifier = Modifier
            .padding(top = 2.dp)
            .testTag("owner-net-sales-amount"),
    )

    val delta = state.deltaPercent
    if (delta != null) {
        val isUp = delta >= 0.0
        val deltaColor = if (isUp) colors.hijau else colors.merah
        val roundedPct = "${abs(delta).roundToInt()}%"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .padding(top = 4.dp)
                .testTag("owner-net-sales-delta"),
        ) {
            Icon(
                imageVector = if (isUp) OwnerIcons.TrendUp else OwnerIcons.TrendDown,
                contentDescription = null,
                tint = deltaColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = roundedPct,
                style = berandaTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = deltaColor,
                    tabularNumbers = true,
                ),
            )
            Text(
                text = periodComparisonLabel(state.period),
                style = berandaTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.teksKedua,
                ),
            )
        }
    } else if (state.deltaUnavailable && !state.isLoading) {
        // Perbandingan gagal dimuat: tampilkan "—", jangan persentase yang salah.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .padding(top = 4.dp)
                .testTag("owner-net-sales-delta-unavailable"),
        ) {
            Text(
                text = "—",
                style = berandaTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teksKedua,
                ),
            )
            Text(
                text = periodComparisonLabel(state.period),
                style = berandaTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.teksKedua,
                ),
            )
        }
    }
}

@Composable
private fun NetSalesThreeColumns(
    state: DashboardUiState,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetSalesMiniColumn(
            label = "Transaksi",
            value = if (state.isLoading || state.netSalesUnavailable) "—" else state.transactionCount.toString(),
            colors = colors,
            testTag = "owner-stat-transactions",
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(34.dp)
                .background(colors.garis),
        )
        NetSalesMiniColumn(
            label = "Laba",
            value = when {
                state.isLoading || state.netSalesUnavailable -> "—"
                state.balanceHidden -> MASK_MONEY
                else -> formatRupiahJuta(state.estimatedProfit)
            },
            colors = colors,
            testTag = "owner-stat-profit",
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(34.dp)
                .background(colors.garis),
        )
        NetSalesMiniColumn(
            label = "Tunai diterima",
            value = when {
                state.isLoading -> "—"
                state.cashIn == null -> "—"
                state.balanceHidden -> MASK_MONEY
                else -> formatRupiahJuta(state.cashIn)
            },
            colors = colors,
            testTag = "owner-stat-cashin",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NetSalesMiniColumn(
    label: String,
    value: String,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = berandaTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = colors.teksKedua,
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = berandaTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.teks,
                tabularNumbers = true,
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun OwnerAttentionSection(
    state: DashboardUiState,
    colors: DagaraColorTokens,
    onReceivablesClick: () -> Unit,
    onStockClick: () -> Unit,
    onSyncReviewsClick: () -> Unit,
    onOnboardingClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Perlu perhatian",
            style = berandaTextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!state.onboardingReady && state.onboardingTotalRequired > 0) {
            OwnerOnboardingBannerCard(
                completedRequired = state.onboardingCompletedRequired,
                totalRequired = state.onboardingTotalRequired,
                onClick = onOnboardingClick,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (state.pendingSyncReviewCount > 0) {
            OwnerSyncReviewAttentionCard(
                pendingCount = state.pendingSyncReviewCount,
                onClick = onSyncReviewsClick,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("owner-attention-card"),
        ) {
            Column {
                val receivablesValue = when {
                    state.isLoading -> "—"
                    state.balanceHidden -> MASK_MONEY
                    else -> formatRupiahJuta(state.receivables)
                }
                OwnerAttentionRow(
                    dotColor = colors.kuning,
                    title = "Piutang aktif",
                    subtitle = "Belum dibayar pelanggan",
                    valueText = receivablesValue,
                    colors = colors,
                    onClick = onReceivablesClick,
                    testTag = "owner-attention-receivables",
                )

                HorizontalDivider(thickness = 1.dp, color = colors.garis)

                val (stockDot, stockValue, stockSub) = when (val s = state.stockStatus) {
                    is StockStatus.Critical -> Triple(colors.merah, "${s.count} produk", "Di bawah stok minimum")
                    StockStatus.Safe -> Triple(colors.titikHijauSesi, "Aman", "Semua stok mencukupi")
                }
                OwnerAttentionRow(
                    dotColor = stockDot,
                    title = "Stok kritis",
                    subtitle = stockSub,
                    valueText = if (state.isLoading) "—" else stockValue,
                    colors = colors,
                    onClick = onStockClick,
                    testTag = "owner-attention-stock",
                )
            }
        }
    }
}

@Composable
private fun OwnerAttentionRow(
    dotColor: Color,
    title: String,
    subtitle: String,
    valueText: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                ),
            )
            Text(
                text = subtitle,
                style = berandaTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.teksKedua,
                ),
            )
        }
        Text(
            text = valueText,
            style = berandaTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                tabularNumbers = true,
            ),
            maxLines = 1,
        )
        Icon(
            imageVector = OwnerIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun OwnerSummaryCardsSection(
    summary: DashboardReport,
    openSessionsCashIn: Double?,
    balanceHidden: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onTodaySalesClick: () -> Unit,
    onMonthSalesClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onPayablesClick: () -> Unit,
    onCashSessionsClick: () -> Unit,
    onLowStockClick: () -> Unit,
) {
    val openSessionCashText = when {
        openSessionsCashIn == null -> "—"
        balanceHidden -> MASK_MONEY
        else -> formatRupiahJuta(openSessionsCashIn)
    }

    val cards = listOf(
        SummaryCardModel(
            tag = "owner-summary-today",
            label = "Penjualan hari ini",
            value = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.today.netSales.toDouble()),
            statusText = "${summary.today.transactionCount} transaksi",
            statusDotColor = null,
            footerPrefix = "Laba",
            footerHighlight = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.today.grossProfit.toDouble()),
            footerAction = false,
            onClick = onTodaySalesClick,
        ),
        SummaryCardModel(
            tag = "owner-summary-month",
            label = "Penjualan bulan ini",
            value = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.thisMonth.netSales.toDouble()),
            statusText = "${summary.thisMonth.transactionCount} transaksi",
            statusDotColor = null,
            footerPrefix = "Laba",
            footerHighlight = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.thisMonth.grossProfit.toDouble()),
            footerAction = false,
            onClick = onMonthSalesClick,
        ),
        SummaryCardModel(
            tag = "owner-summary-receivables",
            label = "Piutang jatuh tempo",
            value = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.receivables.overdueAmount.toDouble()),
            statusText = "${summary.receivables.overdueCount} nota",
            statusDotColor = if (summary.receivables.overdueCount > 0L) colors.kuning else colors.titikHijauSesi,
            footerPrefix = "Beredar",
            footerHighlight = "${summary.receivables.outstandingCount} nota",
            footerAction = false,
            onClick = onReceivablesClick,
        ),
        SummaryCardModel(
            tag = "owner-summary-payables",
            label = "Hutang jatuh tempo",
            value = if (balanceHidden) MASK_MONEY else formatRupiahJuta(summary.payables.overdueAmount.toDouble()),
            statusText = "${summary.payables.overdueCount} nota",
            statusDotColor = if (summary.payables.overdueCount > 0L) colors.kuning else colors.titikHijauSesi,
            footerPrefix = "Beredar",
            footerHighlight = "${summary.payables.outstandingCount} nota",
            footerAction = false,
            onClick = onPayablesClick,
        ),
        SummaryCardModel(
            tag = "owner-summary-cash-sessions",
            label = "Sesi kas terbuka",
            value = "${summary.openCashSessionCount} shift",
            statusText = if (summary.openCashSessionCount > 0L) "Berjalan" else "Semua tertutup",
            statusDotColor = if (summary.openCashSessionCount > 0L) colors.titikHijauSesi else colors.teksKedua,
            footerPrefix = "Tunai diterima",
            footerHighlight = openSessionCashText,
            footerAction = false,
            onClick = onCashSessionsClick,
        ),
        SummaryCardModel(
            tag = "owner-summary-low-stock",
            label = "Produk stok rendah",
            value = "${summary.lowStockProductCount} SKU",
            statusText = if (summary.lowStockProductCount > 0L) "Perlu restok" else "Stok aman",
            statusDotColor = if (summary.lowStockProductCount > 0L) colors.merah else colors.titikHijauSesi,
            footerPrefix = "Lihat produk",
            footerHighlight = "",
            footerAction = true,
            onClick = onLowStockClick,
        ),
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Ringkasan",
            style = berandaTextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
        )
        Spacer(modifier = Modifier.height(12.dp))

        val columns = if (isTablet) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cards.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { card ->
                        SummarySingleCard(
                            model = card,
                            colors = colors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private data class SummaryCardModel(
    val tag: String,
    val label: String,
    val value: String,
    val statusText: String,
    val statusDotColor: Color?,
    val footerPrefix: String,
    val footerHighlight: String,
    val footerAction: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun SummarySingleCard(
    model: SummaryCardModel,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = model.onClick,
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.testTag(model.tag),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 14.dp),
            ) {
                Text(
                    text = model.label,
                    style = berandaTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.teksKedua,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = model.value,
                    style = berandaTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                        tabularNumbers = true,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (model.statusDotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(model.statusDotColor),
                        )
                    }
                    Text(
                        text = model.statusText,
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.teksKedua,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.garis)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.kakiKartu)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = model.footerPrefix,
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (model.footerAction) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (model.footerAction) colors.hijau else colors.teksKedua,
                    ),
                    maxLines = 1,
                )
                if (model.footerAction) {
                    Icon(
                        imageVector = OwnerIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.hijau,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(
                        text = model.footerHighlight,
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                            tabularNumbers = true,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OwnerSalesTrendLineCard(
    chart: List<DayPoint>,
    balanceHidden: Boolean,
    isLoading: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val points = remember(chart) { chart.takeLast(5) }
    val todayIdx = remember(points) {
        points.indexOfLast { it.isToday }.let { if (it >= 0) it else (points.lastIndex).coerceAtLeast(0) }
    }
    var selectedIdx by remember(points) { mutableIntStateOf(todayIdx) }
    LaunchedEffect(todayIdx, points.size) {
        selectedIdx = todayIdx
    }

    val totalAmount = remember(points) { points.sumOf { it.revenue } }

    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner-trend-chart-card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(
                        text = "Tren penjualan",
                        style = berandaTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                    )
                    Text(
                        text = "${points.size.coerceAtLeast(5)} hari terakhir",
                        style = berandaTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.teksKedua,
                        ),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = when {
                            isLoading -> "—"
                            balanceHidden -> "Rp ••••"
                            else -> formatRupiahJuta(totalAmount)
                        },
                        style = berandaTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            tabularNumbers = true,
                        ),
                        modifier = Modifier.testTag("owner-trend-total"),
                    )
                    Text(
                        text = "total",
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.teksKedua,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isLoading) "Memuat tren penjualan…" else "Belum ada data penjualan.",
                        style = berandaTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.teksKedua,
                        ),
                    )
                }
            } else {
                val safeSelectedIdx = selectedIdx.coerceIn(0, points.lastIndex)
                val maxRevenue = points.maxOfOrNull { it.revenue } ?: 0.0
                val yStep = 2_000_000.0
                val topScale = maxOf(6_000_000.0, ceil(maxRevenue / yStep) * yStep).coerceAtLeast(yStep)
                val gridValues = remember(topScale) {
                    val count = (topScale / yStep).roundToInt().coerceAtLeast(3)
                    val stepMul = if (count > 4) ceil(count / 3.0).roundToInt() else 1
                    (0..count step stepMul).map { it * yStep }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .testTag("owner-trend-canvas"),
                ) {
                    val density = LocalDensity.current
                    val chartWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val chartHeightPx = with(density) { 184.dp.toPx() }
                    val topMarginPx = with(density) { 46.dp.toPx() }
                    val plotHeightPx = (chartHeightPx - topMarginPx).coerceAtLeast(1f)

                    fun pointX(i: Int): Float = ((i + 0.5f) / points.size.toFloat()) * chartWidthPx
                    fun pointY(revenue: Double): Float {
                        val ratio = (revenue / topScale).coerceIn(0.0, 1.0).toFloat()
                        return topMarginPx + (1f - ratio) * plotHeightPx
                    }

                    // Garis bantu horizontal & label sumbu dalam juta
                    gridValues.forEach { v ->
                        val yPx = pointY(v)
                        val yDp = with(density) { yPx.toDp() }
                        val isZero = v == 0.0
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = yDp),
                        ) {
                            if (v > 0.0 && !balanceHidden) {
                                val jutaLabel = "${(v / 1_000_000.0).roundToInt()} juta"
                                Text(
                                    text = jutaLabel,
                                    style = berandaTextStyle(
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = colors.teksKedua,
                                        tabularNumbers = true,
                                    ),
                                    modifier = Modifier
                                        .offset(y = (-16).dp)
                                        .testTag("owner-trend-axis-label"),
                                )
                            }
                            if (isZero) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(colors.garis),
                                )
                            }
                        }
                    }

                    val selectedX = pointX(safeSelectedIdx)
                    val selectedY = pointY(points[safeSelectedIdx].revenue)
                    val lineColor = colors.grafikDanPenandaAktif
                    val gridDashColor = colors.garis
                    val selectedVerticalLineColor = colors.garisHeader

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        gridValues.filter { it > 0.0 }.forEach { v ->
                            val gy = pointY(v)
                            drawLine(
                                color = gridDashColor,
                                start = Offset(0f, gy),
                                end = Offset(size.width, gy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect,
                            )
                        }

                        // Garis tegak hari terpilih
                        drawLine(
                            color = selectedVerticalLineColor,
                            start = Offset(selectedX, topMarginPx * 0.65f),
                            end = Offset(selectedX, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )

                        // Kurva garis melengkung + area gradasi
                        val coords = points.mapIndexed { idx, p ->
                            Offset(pointX(idx), pointY(p.revenue))
                        }
                        if (coords.isNotEmpty()) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (k in 1 until coords.size) {
                                    val prev = coords[k - 1]
                                    val curr = coords[k]
                                    val midX = (prev.x + curr.x) / 2f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }
                            val areaPath = Path().apply {
                                addPath(linePath)
                                lineTo(coords.last().x, size.height)
                                lineTo(coords.first().x, size.height)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        lineColor.copy(alpha = 0.24f),
                                        lineColor.copy(alpha = 0f),
                                    ),
                                    startY = topMarginPx,
                                    endY = size.height,
                                ),
                            )
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }

                        // Titik harian & titik terpilih
                        coords.forEachIndexed { idx, pt ->
                            if (idx == safeSelectedIdx) {
                                drawCircle(
                                    color = lineColor.copy(alpha = 0.22f),
                                    radius = 10.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = colors.permukaan,
                                    radius = 8.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = lineColor,
                                    radius = 6.dp.toPx(),
                                    center = pt,
                                )
                            } else {
                                drawCircle(
                                    color = colors.permukaan,
                                    radius = 4.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = lineColor,
                                    radius = 4.dp.toPx(),
                                    center = pt,
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                            }
                        }
                    }

                    // Tooltip gelap di atas hari terpilih
                    val selPoint = points[safeSelectedIdx]
                    val dayText = if (selPoint.isToday) "Hari ini" else selPoint.dateLabel
                    val valueText = if (balanceHidden) MASK_MONEY else formatRupiahJuta(selPoint.revenue)
                    val tipBias = when (safeSelectedIdx) {
                        0 -> Alignment.TopStart
                        points.lastIndex -> Alignment.TopEnd
                        else -> Alignment.TopCenter
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        contentAlignment = tipBias,
                    ) {
                        val centerOffsetPx = if (safeSelectedIdx in 1 until points.lastIndex) {
                            (selectedX - chartWidthPx / 2f).roundToInt()
                        } else {
                            0
                        }
                        Surface(
                            color = colors.teks,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .offset { IntOffset(centerOffsetPx, 0) }
                                .semantics(mergeDescendants = true) {}
                                .testTag("owner-trend-tooltip"),
                        ) {
                            Text(
                                text = "$dayText · $valueText",
                                style = berandaTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.latar,
                                    tabularNumbers = true,
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // Area sentuh kolom per hari
                    Row(modifier = Modifier.fillMaxSize()) {
                        points.forEachIndexed { idx, p ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { selectedIdx = idx },
                                    )
                                    .semantics {
                                        contentDescription = if (p.isToday) "Hari ini" else p.dateLabel
                                        selected = idx == safeSelectedIdx
                                    }
                                    .testTag("owner-trend-day-hit-$idx"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEachIndexed { idx, p ->
                        val isSel = idx == safeSelectedIdx
                        Text(
                            text = if (p.isToday) "Hari ini" else p.dateLabel,
                            style = berandaTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSel) colors.teks else colors.teksKedua,
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OwnerRecentTransactionsCard(
    recent: List<TransactionUi>,
    balanceHidden: Boolean,
    isLoading: Boolean,
    colors: DagaraColorTokens,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner-recent-transactions-card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Transaksi terkini",
                    style = berandaTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                )
                Text(
                    text = "Lihat semua",
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.hijau,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onSeeAll)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("owner-recent-see-all"),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (recent.isEmpty()) {
                Text(
                    text = if (isLoading) "Memuat transaksi terkini…" else "Belum ada transaksi hari ini.",
                    style = berandaTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.teksKedua,
                    ),
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                recent.forEachIndexed { idx, trx ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = trx.title,
                                style = berandaTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.teks,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = trx.subtitle,
                                style = berandaTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = colors.teksKedua,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (balanceHidden) MASK_MONEY else formatRupiahJuta(trx.amount),
                            style = berandaTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teks,
                                tabularNumbers = true,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
