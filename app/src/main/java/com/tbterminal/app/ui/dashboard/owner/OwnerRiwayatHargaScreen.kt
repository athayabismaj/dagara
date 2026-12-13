package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.PriceHistoryEntry
import com.tbterminal.app.ui.components.SkeletonBox
import com.tbterminal.app.ui.products.pricehistory.PriceHistoryFieldFilter
import com.tbterminal.app.ui.products.pricehistory.ProductPriceHistoryUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

@Composable
internal fun OwnerRiwayatHargaScreen(
    uiState: ProductPriceHistoryUiState,
    onSelectFilter: (PriceHistoryFieldFilter) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onBack: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    OwnerSecondaryLazyDetailScaffold(
        title = "Riwayat harga",
        listTestTag = "price-history-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Riwayat harga",
                onBack = onBack,
                backTestTag = "price-history-back-btn",
            )
        },
        summaryContent = {
            PriceHistoryHeroSummary(uiState = uiState)
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        modifier = modifier.testTag("owner-price-history-screen"),
    ) {
        item(key = "filter-chips") {
            PriceHistoryFilterStrip(
                selected = uiState.selectedFilter,
                onSelect = onSelectFilter,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        when {
            uiState.isLoading && uiState.entries.isEmpty() -> {
                items(4) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
            uiState.errorMessage != null && uiState.entries.isEmpty() -> {
                item(key = "error-box") {
                    PriceHistoryErrorCard(
                        message = uiState.errorMessage,
                        onRetry = onRefresh,
                    )
                }
            }
            uiState.entries.isEmpty() -> {
                item(key = "empty-box") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                            .padding(20.dp)
                            .testTag("price-history-empty"),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Belum ada perubahan harga",
                            style = ownerTextStyle(16.sp, 22.sp, FontWeight.SemiBold, Ink),
                        )
                        Text(
                            text = "Perubahan harga retail, kontraktor, maupun tier grosir akan tercatat otomatis di sini.",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted),
                        )
                    }
                }
            }
            else -> {
                items(items = uiState.entries, key = { it.id }) { entry ->
                    PriceHistoryEntryCard(entry = entry)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (uiState.page < uiState.totalPages) {
                    item(key = "load-more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                                .clickable(enabled = !uiState.isLoadingMore, role = Role.Button, onClick = onLoadMore)
                                .testTag("price-history-load-more"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (uiState.isLoadingMore) "Memuat..." else "Muat lebih banyak",
                                style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Brand),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceHistoryHeroSummary(uiState: ProductPriceHistoryUiState) {
    val product = uiState.product
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = product?.name ?: "Memuat produk...",
            style = ownerTextStyle(18.sp, 24.sp, FontWeight.SemiBold, Color.White),
        )
        val skuText = product?.sku?.takeIf { it.isNotBlank() } ?: "Produk"
        Text(
            text = "$skuText \u00B7 ${uiState.total} perubahan tercatat",
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, OwnerOnGreenMuted),
        )
    }
}

@Composable
private fun PriceHistoryFilterStrip(
    selected: PriceHistoryFieldFilter,
    onSelect: (PriceHistoryFieldFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PriceHistoryFieldFilter.entries.forEach { filter ->
            val active = selected == filter
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) BrandTint else SurfaceWhite)
                    .border(1.dp, if (active) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                    .clickable(role = Role.Tab) { onSelect(filter) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("price-history-filter-${filter.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = filter.label,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Brand else Ink,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PriceHistoryEntryCard(entry: PriceHistoryEntry) {
    val fieldLabel = when (entry.field.uppercase()) {
        "RETAIL" -> "Harga retail"
        "CONTRACTOR" -> "Harga kontraktor"
        "TIER" -> {
            val minQty = entry.tierMinQty?.stripTrailingZeros()?.toPlainString()
            if (minQty != null) "Grosir (\u2265 $minQty)" else "Harga grosir"
        }
        else -> entry.field
    }
    val oldText = entry.oldValue?.let(::formatRupiahWhole) ?: "-"
    val newText = entry.newValue?.let(::formatRupiahWhole) ?: "Dihapus"
    val increased = entry.oldValue != null && entry.newValue != null && entry.newValue > entry.oldValue
    val decreased = entry.oldValue != null && entry.newValue != null && entry.newValue < entry.oldValue
    val newColor = when {
        increased -> Brand
        decreased -> FieldErrorColor
        else -> Ink
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("price-history-entry-${entry.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = fieldLabel,
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
            )
            Text(
                text = formatAuditFullDateTime(entry.changedAt),
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = oldText,
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Muted, tabularNumbers = true),
            )
            Text(
                text = "\u2192",
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Muted),
            )
            Text(
                text = newText,
                style = ownerTextStyle(15.sp, 20.sp, FontWeight.SemiBold, newColor, tabularNumbers = true),
            )
        }
        Text(
            text = "Diubah oleh ${entry.changedByName.ifBlank { "Owner" }}",
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
        )
    }
}

@Composable
private fun PriceHistoryErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, FieldErrorColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = message,
            style = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, FieldErrorColor),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BrandTint)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Coba lagi",
                style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Brand),
            )
        }
    }
}
