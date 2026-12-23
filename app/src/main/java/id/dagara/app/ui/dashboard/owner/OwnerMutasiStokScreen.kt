package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.media.ImageSize
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockMovement
import id.dagara.app.ui.components.HistoryDatePickerDialog
import id.dagara.app.ui.products.components.ProductPhotoThumbnail
import id.dagara.app.ui.stockreport.StockMovementPeriod
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val StockCardMovementOutTintBg = Color(0xFFFDE8EC)
private val StockCardDetailWibZone = ZoneId.of("Asia/Jakarta")

@Composable
internal fun OwnerKartuStokDetailScreen(
    stock: ProductStock,
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    movements: List<StockMovement>,
    isLoading: Boolean,
    errorMessage: String?,
    reconciled: Boolean?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMovementPeriodSelected: (StockMovementPeriod) -> Unit,
    onMovementDateSelected: (String) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    cardCurrentStock: BigDecimal? = null,
    cardLedgerBalance: BigDecimal? = null,
    cardAvgCost: BigDecimal? = null,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now(StockCardDetailWibZone).toString() }

    OwnerSecondaryLazyDetailScaffold(
        title = "Mutasi stok",
        listTestTag = "owner-stock-card-detail-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Mutasi stok",
                onBack = onBack,
                backTestTag = "stock-card-detail-back-btn"
            )
        },
        summaryContent = { isTablet ->
            StockCardDetailHeroSummary(stock = stock, isTablet = isTablet)
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        modifier = modifier.testTag("owner-stock-card-detail-screen")
    ) { isTablet ->
        val sidePad = if (isTablet) 0.dp else 21.dp
        item(key = "detail-controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sidePad),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StockCardDetailControls(
                    movementPeriod = movementPeriod,
                    customMovementDate = customMovementDate,
                    reconciled = reconciled,
                    onMovementPeriodSelected = onMovementPeriodSelected,
                    onOpenDatePicker = { showDatePicker = true }
                )
                StockCardReconciliationSummaryBanner(reconciled = reconciled, currentStock = cardCurrentStock, ledgerBalance = cardLedgerBalance, avgCost = cardAvgCost, unitLabel = stock.unitName.trim())
            }
        }
        stockCardDetailBodyItems(
            stock = stock,
            movements = movements,
            movementPeriod = movementPeriod,
            customMovementDate = customMovementDate,
            isLoading = isLoading,
            errorMessage = errorMessage,
            isTablet = isTablet,
            onRetry = onRetry
        )
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = customMovementDate ?: today,
            initialMode = "Hari",
            onDismiss = { showDatePicker = false },
            onConfirm = { dateStr ->
                onMovementDateSelected(dateStr)
                showDatePicker = false
            }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.stockCardDetailBodyItems(
    stock: ProductStock,
    movements: List<StockMovement>,
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    isLoading: Boolean,
    errorMessage: String?,
    isTablet: Boolean,
    onRetry: () -> Unit
) {
    val sidePad = if (isTablet) 0.dp else 21.dp
    when {
        isLoading -> {
            item(key = "detail-loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 12.dp)
                ) {
                    OwnerHistoryLoadingSkeleton(
                        compact = !isTablet,
                        modifier = Modifier.testTag("stock-card-detail-skeleton")
                    )
                }
            }
        }
        errorMessage != null -> {
            item(key = "detail-error") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CatalogErrorPanel(
                        message = errorMessage,
                        retryTestTag = "stock-card-detail-retry",
                        onRetry = onRetry
                    )
                }
            }
        }
        movements.isEmpty() -> {
            item(key = "detail-empty") {
                val periodLabel = formatStockCardMovementPeriodLabel(movementPeriod, customMovementDate)
                val emptyDesc = if (movementPeriod == StockMovementPeriod.ALL) {
                    "Belum ada catatan keluar masuk barang untuk produk ini."
                } else {
                    "Belum ada catatan mutasi barang pada periode $periodLabel."
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = OwnerIcons.StockCard,
                        iconContainerColor = OwnerQuickActionSurface,
                        iconTint = OwnerTextMuted,
                        title = "Belum ada mutasi stok",
                        description = emptyDesc,
                        showAddButton = false,
                        onAddCustomerClick = {},
                        modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                    )
                }
            }
        }
        else -> {
            itemsIndexed(
                items = movements,
                key = { index, item -> item.id.ifBlank { "${item.occurredAt}-$index" } }
            ) { index, movement ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad)
                ) {
                    StockMovementLedgerRow(
                        movement = movement,
                        fallbackUnit = stock.unitName
                    )
                    if (index < movements.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp)
                                .height(1.dp)
                                .background(OwnerDivider)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StockCardDetailHeroSummary(
    stock: ProductStock,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val isOutOfStock = stock.isActive && stock.quantity.compareTo(BigDecimal.ZERO) <= 0
    val isLowStock = stock.isActive && !isOutOfStock && stock.quantity <= stock.minStock
    val dotColor = when {
        !stock.isActive -> Color(0xFF94A3B8)
        isOutOfStock -> StockCardOutOfStockDotColor
        isLowStock -> Color(0xFFF2C14E)
        else -> Color(0xFF5FD3A1)
    }
    val statusText = when {
        !stock.isActive -> "Nonaktif"
        isOutOfStock -> "Stok habis"
        isLowStock -> "Menipis"
        else -> "Stok aman"
    }
    val skuLabel = stock.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = stock.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitLabel = stock.unitName.trim()
    val qtyText = remember(stock.quantity, unitLabel) {
        val qty = formatProductQtyDisplay(stock.quantity)
        if (unitLabel.isEmpty()) qty else "$qty $unitLabel"
    }
    val minText = remember(stock.minStock, unitLabel) {
        val min = formatProductQtyDisplay(stock.minStock)
        if (unitLabel.isEmpty()) min else "$min $unitLabel"
    }
    val valueText = remember(stock.quantity, stock.avgCost, stock.priceBuy) {
        val positiveQty = stock.quantity.coerceAtLeast(BigDecimal.ZERO)
        formatRupiahCompact(positiveQty.multiply(stock.effectiveAvgCost ?: BigDecimal.ZERO).toDouble())
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(56.dp)) {
                val thumbShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(thumbShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), thumbShape),
                    contentAlignment = Alignment.Center
                ) {
                    val fallbackIcon: @Composable () -> Unit = {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.Box,
                            tint = OnBrand,
                            size = 24.dp
                        )
                    }
                    if (stock.photoUrl.isNullOrBlank()) {
                        fallbackIcon()
                    } else {
                        ProductPhotoThumbnail(
                            photoUrl = stock.photoUrl,
                            imageSize = ImageSize.THUMB_SMALL,
                            contentDescription = stock.productName,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(thumbShape)
                                .alpha(if (stock.isActive) 1f else 0.6f),
                            fallback = fallbackIcon
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(width = 2.dp, color = OwnerHeroGreen, shape = CircleShape)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stock.productName,
                    style = ownerTextStyle(
                        fontSize = if (isTablet) 22.sp else 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand,
                        letterSpacing = (-0.01).em
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("stock-card-detail-name")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$skuLabel \u00B7 $categoryLabel",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("stock-card-detail-subtitle")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOutOfStock || isLowStock) StockCardWarningHeroText else OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("stock-card-detail-status-pill")
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        GreenHeaderStatsCard(
            items = buildList {
                add(
                    GreenHeaderStatSpec(
                        label = "Stok saat ini",
                        value = qtyText,
                        valueColor = if (isOutOfStock || isLowStock) StockCardWarningHeroText else OnBrand
                    )
                )
                add(GreenHeaderStatSpec(label = "Stok min.", value = minText))
                if (stock.effectiveAvgCost != null) {
                    add(GreenHeaderStatSpec(label = "Nilai stok", value = valueText))
                }
            },
            verticalPadding = if (isTablet) 14.dp else 16.dp,
            columnHorizontalPadding = 12.dp
        )
    }
}

@Composable
private fun StockCardDetailControls(
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    reconciled: Boolean?,
    onMovementPeriodSelected: (StockMovementPeriod) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Riwayat mutasi",
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .cssLineBoxHeight(24.dp)
                    .semantics { heading() }
            )

            if (reconciled != null) {
                Text(
                    text = if (reconciled) "Rekonsiliasi sesuai" else "Selisih saldo",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (reconciled) Brand else FieldErrorColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("stock-card-detail-reconciled-pill")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dateLabel = if (movementPeriod == StockMovementPeriod.DATE && customMovementDate != null) {
                formatStockCardMovementPeriodLabel(StockMovementPeriod.DATE, customMovementDate)
            } else {
                "Tanggal"
            }
            StockCardDetailPeriodChip(
                label = "Semua",
                selected = movementPeriod == StockMovementPeriod.ALL,
                testTag = "stock-card-detail-period-all",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.ALL) }
            )
            StockCardDetailPeriodChip(
                label = "Hari ini",
                selected = movementPeriod == StockMovementPeriod.DAY,
                testTag = "stock-card-detail-period-day",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.DAY) }
            )
            StockCardDetailPeriodChip(
                label = "Minggu ini",
                selected = movementPeriod == StockMovementPeriod.WEEK,
                testTag = "stock-card-detail-period-week",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.WEEK) }
            )
            StockCardDetailPeriodChip(
                label = "Bulan ini",
                selected = movementPeriod == StockMovementPeriod.MONTH,
                testTag = "stock-card-detail-period-month",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.MONTH) }
            )
            StockCardDetailPeriodChip(
                label = dateLabel,
                selected = movementPeriod == StockMovementPeriod.DATE,
                testTag = "stock-card-detail-period-date",
                onClick = onOpenDatePicker
            )
        }
    }
}

@Composable
private fun StockCardDetailPeriodChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor = if (selected) BrandTint else SurfaceWhite
    val borderColor = if (selected) Brand else OwnerBorder
    val textColor = if (selected) Brand else Ink
    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun StockMovementLedgerRow(
    movement: StockMovement,
    fallbackUnit: String,
    modifier: Modifier = Modifier
) {
    val isIn = movement.qtyIn.compareTo(BigDecimal.ZERO) > 0
    val isOut = movement.qtyOut.compareTo(BigDecimal.ZERO) > 0
    val unitLabel = movement.unitName.trim().ifEmpty { fallbackUnit.trim() }
    val deltaText = when {
        isIn -> "+${formatProductQtyDisplay(movement.qtyIn)}" + if (unitLabel.isEmpty()) "" else " $unitLabel"
        isOut -> "-${formatProductQtyDisplay(movement.qtyOut)}" + if (unitLabel.isEmpty()) "" else " $unitLabel"
        else -> "0" + if (unitLabel.isEmpty()) "" else " $unitLabel"
    }
    val deltaColor = when {
        isIn -> Brand
        isOut -> FieldErrorColor
        else -> Muted
    }
    val icon = when {
        isIn -> OwnerIcons.TrendUp
        isOut -> OwnerIcons.TrendDown
        else -> OwnerIcons.SlidersAdjust
    }
    val iconBg = when {
        isIn -> BrandTint
        isOut -> StockCardMovementOutTintBg
        else -> OwnerAmberBg
    }
    val iconTint = when {
        isIn -> Brand
        isOut -> FieldErrorColor
        else -> OwnerAmberInk
    }
    val titleText = stockMovementTypeLabel(movement.type)
    val refText = movement.referenceNumber?.takeIf { it.isNotBlank() }
        ?: stockMovementReferenceLabel(movement.referenceType)
    val timeText = formatHistoryShortDateTime(movement.occurredAt)
    val subtitleText = if (timeText.isNotBlank()) "$refText \u00B7 $timeText" else refText
    val balanceBeforeText = formatProductQtyDisplay(movement.balanceBefore)
    val balanceAfterText = formatProductQtyDisplay(movement.balanceAfter)
    val balanceTransition = "$balanceBeforeText \u2192 $balanceAfterText" +
        if (unitLabel.isEmpty()) "" else " $unitLabel"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$titleText, $subtitleText, $deltaText, saldo $balanceTransition"
            }
            .testTag("stock-card-movement-row-${movement.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = icon,
                tint = iconTint,
                size = 18.dp
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = titleText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = deltaText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = deltaColor,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitleText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(18.dp)
                )

                Text(
                    text = balanceTransition,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }
    }
}

internal fun stockMovementTypeLabel(type: String): String = when (type.uppercase(Locale.ROOT)) {
    "OPENING_BALANCE" -> "Saldo awal"
    "PURCHASE", "INCOMING_GOODS" -> "Barang masuk"
    "SALE" -> "Penjualan"
    "VOID", "SALE_VOID" -> "Pembatalan penjualan"
    "PURCHASE_VOID" -> "Pembatalan pembelian"
    "REFUND" -> "Refund"
    "OPNAME", "STOCK_OPNAME" -> "Opname"
    "COST_ADJUSTMENT" -> "Koreksi harga beli"
    "LEGACY_IMPORT" -> "Impor data lama"
    "CORRECTION", "ADJUSTMENT" -> "Koreksi stok"
    "DAMAGED", "DAMAGE" -> "Barang rusak"
    "RETURN", "SALES_RETURN" -> "Retur"
    else -> type.replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
}

internal fun stockMovementReferenceLabel(referenceType: String): String = when (referenceType.uppercase(Locale.ROOT)) {
    "TRANSACTION", "TRANSACTION_ITEM", "SALE", "SALE_ITEM" -> "Penjualan"
    "TRANSACTION_VOID" -> "Pembatalan penjualan"
    "TRANSACTION_REFUND", "REFUND" -> "Refund"
    "PURCHASE", "PURCHASE_ITEM" -> "Pembelian"
    "PURCHASE_VOID" -> "Pembatalan pembelian"
    "STOCK_ADJUSTMENT" -> "Penyesuaian stok"
    "OPENING_BALANCE" -> "Saldo awal"
    "COST_ADJUSTMENT" -> "Koreksi harga beli"
    else -> referenceType.replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
}
