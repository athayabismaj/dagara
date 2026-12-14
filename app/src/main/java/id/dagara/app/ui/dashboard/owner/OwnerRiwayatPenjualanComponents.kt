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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import id.dagara.app.ui.components.offline.OfflineDataTimestampLabel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryUiState
import id.dagara.app.ui.salestransactions.SalesSortOrder
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val salesHeroSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

@Immutable
internal data class OwnerSalesSummaryUiState(
    val totalSales: BigDecimal = BigDecimal.ZERO,
    val totalTransactions: Long = 0L,
    val paidTotal: BigDecimal = BigDecimal.ZERO,
    val debtDoTotal: BigDecimal = BigDecimal.ZERO
)

/**
 * TODO: Ringkasan header saat ini dihitung dari transaksi halaman aktif (`uiState.transactions`)
 * karena `CashTransactionPage` belum mengembalikan agregat total penjualan, Lunas, dan Hutang/DO
 * lintas seluruh halaman. Selain itu, konfirmasikan apakah untuk transaksi `DP`/`partial` kolom
 * `Lunas` mengambil `paidAmount` atau hanya transaksi berstatus `Lunas`, serta apakah transaksi
 * `voided` dikecualikan agar rumus `Total penjualan = Lunas + Hutang / DO` selalu tepat.
 */
internal fun computeOwnerSalesSummary(
    displayedTransactions: List<CashTransaction>,
    totalTransactionsFromServer: Long
): OwnerSalesSummaryUiState {
    val activeTransactions = displayedTransactions.filterNot { it.isVoidedSale() }
    var totalSales = BigDecimal.ZERO
    var paidTotal = BigDecimal.ZERO
    var debtDoTotal = BigDecimal.ZERO

    activeTransactions.forEach { tx ->
        val txTotal = tx.total.coerceAtLeast(BigDecimal.ZERO)
        totalSales = totalSales.add(txTotal)
        if (tx.isPaidSale()) {
            paidTotal = paidTotal.add(txTotal)
        } else {
            val paidPart = tx.paidAmount.coerceIn(BigDecimal.ZERO, txTotal)
            val debtPart = txTotal.subtract(paidPart).coerceAtLeast(BigDecimal.ZERO)
            paidTotal = paidTotal.add(paidPart)
            debtDoTotal = debtDoTotal.add(debtPart)
        }
    }

    return OwnerSalesSummaryUiState(
        totalSales = totalSales,
        totalTransactions = totalTransactionsFromServer.coerceAtLeast(0L),
        paidTotal = paidTotal,
        debtDoTotal = debtDoTotal
    )
}

internal fun AdminTransactionHistoryUiState.toOwnerSalesSummary(): OwnerSalesSummaryUiState =
    computeOwnerSalesSummary(
        displayedTransactions = transactions,
        totalTransactionsFromServer = total
    )

private fun CashTransaction.isVoidedSale(): Boolean =
    status.trim().lowercase() in setOf("voided", "void", "dibatalkan", "cancelled", "refunded")

private fun CashTransaction.isPaidSale(): Boolean =
    status.trim().lowercase() in setOf("lunas", "paid", "success", "completed")

internal fun formatSalesHeroAmount(amount: BigDecimal): String {
    val formatter = DecimalFormat("#,##0", salesHeroSymbols)
    return formatter.format(amount.coerceAtLeast(BigDecimal.ZERO))
}

internal fun formatSalesColumnCompactRupiah(amount: BigDecimal): String =
    formatRupiahCompact(amount.coerceAtLeast(BigDecimal.ZERO).toDouble())

internal fun formatHistoryCountLabel(count: Long, unit: String): String {
    val formatter = DecimalFormat("#,##0", salesHeroSymbols)
    return "${formatter.format(count.coerceAtLeast(0L))} $unit"
}

internal fun formatSalesCountLabel(count: Long): String = formatHistoryCountLabel(count, "transaksi")

internal fun salesSortOrderShortLabel(order: SalesSortOrder): String = when (order) {
    SalesSortOrder.Newest -> "Urut: Terbaru"
    SalesSortOrder.HighestAmount -> "Urut: Terbesar"
    SalesSortOrder.ReceiptAsc -> "Urut: No. Struk"
}

/**
 * Baris top bar halaman sekunder Riwayat Penjualan / Pembelian: tinggi 48dp, margin kiri -12dp,
 * jarak item 0dp, tombol kembali 48x48dp, judul 18/22 satu baris, serta 2 ikon aksi kanan
 * (Cari & Filter) masing-masing 48x48dp dengan margin kanan -12dp pada ikon terakhir.
 */
@Composable
internal fun SecondaryHeader(
    title: String,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    showFilterBadge: Boolean = false,
    backTestTag: String = "sales-history-back-btn",
    searchTestTag: String = "sales-history-toggle-search",
    filterTestTag: String = "sales-history-open-filters",
    searchContentDescription: String = "Cari transaksi",
    filterContentDescription: String = "Filter transaksi"
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val actionWidth = 48.dp
    val endOutsetDp = 12.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val startOutsetPx = 12.dp.roundToPx()
                val endOutsetPx = endOutsetDp.roundToPx()
                val expandedWidth = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth + startOutsetPx + endOutsetPx
                } else {
                    constraints.maxWidth
                }
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = if (constraints.hasFixedWidth) expandedWidth else 0,
                        maxWidth = expandedWidth,
                        minHeight = constraints.minHeight,
                        maxHeight = constraints.maxHeight
                    )
                )
                val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                layout(layoutWidth, placeable.height) {
                    placeable.placeRelative(x = -startOutsetPx, y = 0)
                }
            }
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBack
                )
                .semantics { contentDescription = "Kembali" }
                .testTag(backTestTag),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronLeft,
                tint = OnBrand,
                size = 24.dp
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            var maxTitleWidthPx by remember { mutableIntStateOf(0) }
            val titleSize = remember(title, maxTitleWidthPx, density.fontScale) {
                if (maxTitleWidthPx <= 0) {
                    18.sp
                } else {
                    pickFittingSingleLineFontSize(
                        candidatesSp = listOf(18f, 17f, 16f, 15f, 14f, 13f),
                        maxWidthPx = maxTitleWidthPx
                    ) { candidate ->
                        textMeasurer.measure(
                            text = title,
                            style = ownerTextStyle(
                                fontSize = candidate,
                                lineHeight = if (candidate == 18.sp) 22.sp else (candidate.value * 1.22f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                                letterSpacing = (-0.01).em
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width
                    }
                }
            }
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = if (titleSize == 18.sp) 22.sp else (titleSize.value * 1.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { maxTitleWidthPx = it.width }
                    .semantics { heading() }
            )
        }

        HeaderActionIconButton(
            icon = OwnerIcons.Search,
            contentDescription = searchContentDescription,
            onClick = onSearchClick,
            testTag = searchTestTag,
            width = actionWidth
        )
        HeaderActionIconButton(
            icon = OwnerIcons.FilterSliders,
            contentDescription = filterContentDescription,
            onClick = onFilterClick,
            testTag = filterTestTag,
            width = actionWidth,
            showActiveBadge = showFilterBadge
        )
    }
}

@Composable
private fun HeaderActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    width: Dp = 44.dp,
    showActiveBadge: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(width = width, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OnBrand,
            size = 24.dp
        )
        if (showActiveBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF2C14E))
                    .border(1.5.dp, Brand, CircleShape)
            )
        }
    }
}

@Immutable
internal data class OwnerHistoryHeroMetric(
    val label: String,
    val value: String,
    val valueTestTag: String
)

/**
 * Ringkasan penjualan di header hijau (dipakai bersama keadaan kosong dan berisi data):
 * "Total penjualan", "Rp" + nominal penuh (mengecil otomatis hingga 28sp), garis 1dp putih 18%,
 * serta 3 kolom sama lebar (Total transaksi | Lunas | Hutang / DO).
 */
@Composable
internal fun SalesSummary(
    summary: OwnerSalesSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val countText = remember(summary.totalTransactions) { formatSalesCountLabel(summary.totalTransactions) }
    val paidText = remember(summary.paidTotal) { formatSalesColumnCompactRupiah(summary.paidTotal) }
    val debtText = remember(summary.debtDoTotal) { formatSalesColumnCompactRupiah(summary.debtDoTotal) }

    OwnerHistoryHeroSummary(
        totalLabel = "Total penjualan",
        totalAmount = summary.totalSales,
        totalTestTag = "sales-summary-total-amount",
        metrics = listOf(
            OwnerHistoryHeroMetric("Total transaksi", countText, "sales-summary-count"),
            OwnerHistoryHeroMetric("Lunas", paidText, "sales-summary-paid"),
            OwnerHistoryHeroMetric("Hutang / DO", debtText, "sales-summary-debt")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

/**
 * Komponen ringkasan hero riwayat transaksi (Penjualan / Pembelian) di header hijau:
 * label total, "Rp" + nominal penuh (mengecil otomatis hingga 28sp), garis 1dp putih 18%,
 * serta kolom metrik sama lebar yang dipisahkan hairline vertikal 1dp putih 18%.
 */
@Composable
internal fun OwnerHistoryHeroSummary(
    totalLabel: String,
    totalAmount: BigDecimal,
    totalTestTag: String,
    metrics: List<OwnerHistoryHeroMetric>,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OwnerSecondaryAmountHeroSummary(
            label = totalLabel,
            amount = totalAmount,
            amountTestTag = totalTestTag,
            isTablet = isTablet
        )

        if (metrics.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))

            GreenHeaderStatsCard(
                items = metrics.map { metric ->
                    GreenHeaderStatSpec(
                        label = metric.label,
                        value = metric.value,
                        valueTestTag = metric.valueTestTag
                    )
                },
                verticalPadding = if (isTablet) 14.dp else 16.dp,
                columnHorizontalPadding = if (metrics.size >= 3) 12.dp else 16.dp
            )
        }
    }
}

/**
 * Keadaan hasil kosong riwayat transaksi: lingkaran 88dp polos dengan ikon pencarian-silang 40dp,
 * judul 18/600 (24dp di bawah ikon), penjelasan 14/20 OwnerTextMuted (8dp di bawah judul,
 * maks 280dp ponsel / 320dp tablet). Tanpa tombol apa pun.
 */
@Composable
internal fun EmptyResult(
    title: String,
    description: String?,
    descriptionMaxWidth: Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(OwnerQuickActionSurface),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.SearchNotFound,
                tint = OwnerGreenInk,
                size = 40.dp
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = descriptionMaxWidth)
                .semantics { heading() }
        )

        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerTextMuted
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = descriptionMaxWidth)
            )
        }
    }
}

@Composable
internal fun OwnerHistoryResponsiveLayout(
    title: String,
    panelTitle: String,
    sortLabel: String,
    sortLabelTestTag: String,
    searchPlaceholder: String,
    backTestTag: String,
    searchTestTag: String,
    filterTestTag: String,
    searchBackTestTag: String,
    searchInputTestTag: String,
    searchClearTestTag: String,
    searchContentDescription: String,
    filterContentDescription: String,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isLoading: Boolean,
    errorMessage: String?,
    isEmpty: Boolean,
    emptyTitle: String,
    emptyDescription: String?,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    heroSummary: @Composable (isTablet: Boolean) -> Unit,
    loadingContent: @Composable (isTablet: Boolean) -> Unit,
    errorContent: @Composable (message: String) -> Unit,
    dataContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    offlineDataLabel: String? = null,
    isFiltered: Boolean = false,
    topActionContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
    trailingTopBarAction: OwnerTopBarIconAction? = null,
) {
    OwnerSecondaryEmptyScaffold(
        title = title,
        topBar = {
            OwnerSecondaryTopBar(
                title = title,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                showBackButton = showBackButton,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                autoFocusSearch = autoFocusSearch,
                backTestTag = backTestTag,
                searchTestTag = searchTestTag,
                searchBackTestTag = searchBackTestTag,
                searchInputTestTag = searchInputTestTag,
                searchClearTestTag = searchClearTestTag,
                searchPlaceholder = searchPlaceholder,
                searchContentDescription = searchContentDescription,
                filterTestTag = filterTestTag,
                filterContentDescription = filterContentDescription,
                onOpenFilter = onOpenFilter,
                trailingAction = trailingTopBarAction,
            )
        },
        summaryContent = heroSummary,
        onNavSelect = onNavSelect,
        centerPanelContent = false,
        activeNavDestination = DashboardNavDestination.TRANSAKSI,
        modifier = modifier,
        panelContent = { isTablet ->
            val sheetMinContentHeight = LocalOwnerSheetMinContentHeight.current
            val density = LocalDensity.current
            var headerSectionHeightPx by remember { mutableIntStateOf(0) }
            val remainingMinHeight = sheetMinContentHeight?.let { totalHeight ->
                (totalHeight - with(density) { headerSectionHeightPx.toDp() })
                    .coerceAtLeast(if (isTablet) 440.dp else 220.dp)
            } ?: if (isTablet) 440.dp else 240.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerSectionHeightPx = it.height }
                ) {
                    if (topActionContent != null) {
                        topActionContent()
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    OwnerSecondarySectionHeaderRow(
                        sectionTitle = panelTitle,
                        sortLabel = sortLabel,
                        sortTestTag = sortLabelTestTag,
                        isTablet = isTablet
                    )

                    if (!offlineDataLabel.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OfflineDataTimestampLabel(
                            label = offlineDataLabel,
                            color = OwnerTextMuted,
                            modifier = Modifier.testTag("sales-history-offline-label"),
                        )
                    }
                }

                when {
                    isLoading -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        loadingContent(isTablet)
                    }
                    errorMessage != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = remainingMinHeight)
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            errorContent(errorMessage)
                        }
                    }
                    isEmpty -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = remainingMinHeight)
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyResult(
                                title = emptyTitle,
                                description = emptyDescription,
                                descriptionMaxWidth = if (isTablet) 320.dp else 280.dp
                            )
                        }
                    }
                    else -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        dataContent(isTablet)
                    }
                }
            }
        }
    )
}

internal inline fun pickFittingSingleLineFontSize(
    candidatesSp: List<Float>,
    maxWidthPx: Int,
    measureWidthPx: (TextUnit) -> Int
): TextUnit {
    candidatesSp.forEach { sizeValue ->
        val candidate = sizeValue.sp
        if (measureWidthPx(candidate) <= maxWidthPx) {
            return candidate
        }
    }
    return candidatesSp.last().sp
}
