package com.tbterminal.app.ui.dashboard.owner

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

@Composable
internal fun StockCardFilterControlsStrip(
    outlets: List<OutletSummary>,
    selectedOutletId: String?,
    lowStockOnly: Boolean,
    onOutletSelected: ((String) -> Unit)?,
    onLowStockToggle: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (outlets.size <= 1 && onLowStockToggle == null) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (outlets.size > 1 && onOutletSelected != null) {
            OwnerStockOutletChipStrip(
                outlets = outlets,
                selectedOutletId = selectedOutletId,
                onSelectOutlet = onOutletSelected,
            )
        }
        if (onLowStockToggle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (lowStockOnly) BrandTint else SurfaceWhite)
                        .border(1.dp, if (lowStockOnly) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                        .clickable(role = Role.Checkbox) { onLowStockToggle(!lowStockOnly) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("stock-card-low-stock-chip"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (lowStockOnly) "Stok rendah aktif" else "Filter stok rendah",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (lowStockOnly) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (lowStockOnly) Brand else Ink,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun StockCardProductRowSpecs(
    stock: ProductStock,
    minStockLabel: String,
    hppLabel: String,
    stockValueLabel: String,
) {
    val hppCost = stock.effectiveAvgCost
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 60.dp, end = 28.dp)
            .testTag("stock-card-specs-${stock.productId}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        StockCardSpecColumnItem(
            label = "Stok min.",
            value = minStockLabel,
            valueColor = Ink,
            valueWeight = FontWeight.Medium,
            alignment = Alignment.Start,
            modifier = Modifier
                .weight(1f)
                .testTag("stock-card-min-${stock.productId}"),
        )
        if (hppCost != null) {
            StockCardSpecColumnItem(
                label = "HPP / unit",
                value = hppLabel,
                valueColor = Ink,
                valueWeight = FontWeight.Medium,
                alignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock-card-hpp-${stock.productId}"),
            )
            StockCardSpecColumnItem(
                label = "Nilai stok",
                value = stockValueLabel,
                valueColor = Ink,
                valueWeight = FontWeight.SemiBold,
                alignment = Alignment.End,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock-card-value-${stock.productId}"),
            )
        }
    }
}

@Composable
private fun StockCardSpecColumnItem(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    valueWeight: FontWeight,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = alignment) {
        Text(
            text = label,
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = ownerTextStyle(13.sp, 18.sp, valueWeight, valueColor, tabularNumbers = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun StockCardReconciliationSummaryBanner(
    reconciled: Boolean?,
    currentStock: BigDecimal?,
    ledgerBalance: BigDecimal?,
    avgCost: BigDecimal?,
    unitLabel: String,
) {
    if (reconciled == null && avgCost == null) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("stock-card-reconciliation-summary"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (currentStock != null && ledgerBalance != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Stok sistem: ${formatProductQtyDisplay(currentStock)} $unitLabel",
                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
                )
                Text(
                    text = "Saldo buku: ${formatProductQtyDisplay(ledgerBalance)} $unitLabel",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (reconciled == false) FieldErrorColor else Brand,
                    ),
                )
            }
        }
        if (avgCost != null) {
            Text(
                text = "HPP rata-rata: ${formatRupiahWhole(avgCost)}",
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink, tabularNumbers = true),
                modifier = Modifier.testTag("stock-card-detail-avg-cost"),
            )
        }
    }
}

internal fun buildStockCardDetailHeroStats(
    stock: ProductStock,
    qtyText: String,
    minText: String,
    valueText: String,
    isOutOfStock: Boolean,
    isLowStock: Boolean,
): List<GreenHeaderStatSpec> = buildList {
    add(
        GreenHeaderStatSpec(
            label = "Stok saat ini",
            value = qtyText,
            valueColor = if (isOutOfStock || isLowStock) BrandTint else OnBrand,
        )
    )
    add(GreenHeaderStatSpec(label = "Stok min.", value = minText))
    if (stock.effectiveAvgCost != null) {
        add(GreenHeaderStatSpec(label = "Nilai stok", value = valueText))
    }
}
