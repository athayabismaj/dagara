package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.Hardware
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.TbPagination
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.produk.shared.ProductPhotoThumbnail
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

private val PosCardSelectedBorder = Color(0xFF93C5AC)
private val PosCartBadgeBg = Color(0xFFD7EDE0)

/**
 * Daftar produk POS untuk layar HP: baris 72dp ala Owner Daftar Produk dengan divider inset
 * dan tombol aksi cepat.
 */
@Composable
internal fun PosProductList(
    products: List<Product>,
    cartItems: List<CartItem>,
    onProductClick: (Product) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    sellWithoutStock: Boolean = false,
) {
    if (products.isEmpty()) {
        ProductGridEmptyState(modifier)
        return
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val totalItemsCount = listState.layoutInfo.totalItemsCount
            val lastVisibleItemIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItemsCount > 0 && lastVisibleItemIndex >= totalItemsCount - 4
        }
    }

    LaunchedEffect(shouldLoadMore, canLoadMore, isLoadingMore) {
        if (shouldLoadMore && canLoadMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(PosMetrics.SmallGap),
        contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)
    ) {
        items(
            items = products,
            key = { product -> product.productId }
        ) { product ->
            val cartQty = cartItems.firstOrNull { it.productId == product.productId }?.quantity ?: BigDecimal.ZERO
            PosProductListRow(
                product = product,
                cartQty = cartQty,
                onClick = { onProductClick(product) },
                sellWithoutStock = sellWithoutStock,
            )
        }

        if (isLoadingMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Brand,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PosProductListRow(
    product: Product,
    cartQty: BigDecimal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sellWithoutStock: Boolean = false,
) {
    // Offline: stok lokal boleh minus; kartu tetap bisa dipilih (konflik diputuskan server).
    val isOutOfStock = !sellWithoutStock && product.stockQty <= BigDecimal.ZERO
    val isInCart = cartQty.signum() > 0
    val supportingAnnotated = remember(product.sku, product.stockQty, product.unitName, sellWithoutStock) {
        buildProductSupportingText(product, sellWithoutStock)
    }

    Surface(
        onClick = onClick,
        enabled = !isOutOfStock,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceWhite,
        contentColor = OwnerTextPrimary,
        border = posProductCardBorder(isInCart = isInCart, isOutOfStock = isOutOfStock),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .alpha(if (isOutOfStock) 0.55f else 1f)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap)
        ) {
            PosProductThumbnail(
                product = product,
                size = PosMetrics.PhoneThumbnailSize
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = product.name,
                    style = PosTypography.itemTitle(OwnerTextPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = supportingAnnotated,
                    style = PosTypography.supporting(OwnerTextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PosProductPriceText(
                    product = product,
                    isOutOfStock = isOutOfStock
                )

                if (!isOutOfStock) {
                    PosProductActionIndicator(
                        cartQty = cartQty,
                        badgeSize = 28.dp
                    )
                }
            }
        }
    }
}

/**
 * Grid kartu ringkas POS untuk layar tablet.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun ProductCardGrid(
    products: List<Product>,
    cartItems: List<CartItem>,
    onProductClick: (Product) -> Unit,
    onUpdateQty: (String, BigDecimal) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    sellWithoutStock: Boolean = false,
) {
    if (products.isEmpty()) {
        ProductGridEmptyState(modifier)
        return
    }

    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val totalItemsCount = gridState.layoutInfo.totalItemsCount
            val lastVisibleItemIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItemsCount > 0 && lastVisibleItemIndex >= totalItemsCount - 4
        }
    }

    LaunchedEffect(shouldLoadMore, canLoadMore, isLoadingMore) {
        if (shouldLoadMore && canLoadMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        state = gridState,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap),
        verticalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
    ) {
        items(products, key = { product -> product.productId }) { product ->
            val cartQty = cartItems.firstOrNull { item -> item.productId == product.productId }?.quantity ?: BigDecimal.ZERO
            PosProductCompactCard(
                product = product,
                cartQty = cartQty,
                onClick = { onProductClick(product) },
                sellWithoutStock = sellWithoutStock,
            )
        }

        if (isLoadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Brand,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/**
 * Kartu produk minimalis POS tablet: latar putih bersih, border halus (aksen saat di keranjang),
 * serta info SKU, stok, satuan, dan harga yang selalu terbaca jelas.
 */
@Composable
internal fun PosProductCompactCard(
    product: Product,
    cartQty: BigDecimal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sellWithoutStock: Boolean = false,
) {
    // Offline: stok lokal boleh minus; kartu tetap bisa dipilih (konflik diputuskan server).
    val isOutOfStock = !sellWithoutStock && product.stockQty <= BigDecimal.ZERO
    val isInCart = cartQty.signum() > 0
    val supportingAnnotated = remember(product.sku, product.stockQty, product.unitName, sellWithoutStock) {
        buildProductSupportingText(product, sellWithoutStock)
    }

    Surface(
        onClick = onClick,
        enabled = !isOutOfStock,
        color = SurfaceWhite,
        contentColor = OwnerTextPrimary,
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        border = posProductCardBorder(isInCart = isInCart, isOutOfStock = isOutOfStock),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isOutOfStock) 0.55f else 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PosProductThumbnail(
                    product = product,
                    size = 40.dp
                )

                if (!isOutOfStock) {
                    PosProductActionIndicator(
                        cartQty = cartQty,
                        badgeSize = 28.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = product.name,
                style = PosTypography.itemTitle(OwnerTextPrimary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 40.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = supportingAnnotated,
                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            PosProductPriceText(
                product = product,
                isOutOfStock = isOutOfStock
            )
        }
    }
}

private fun posProductCardBorder(
    isInCart: Boolean,
    isOutOfStock: Boolean,
): BorderStroke {
    return when {
        isInCart -> BorderStroke(1.25.dp, PosCardSelectedBorder)
        isOutOfStock -> BorderStroke(1.dp, OwnerBorder)
        else -> BorderStroke(1.dp, OwnerCardBorder)
    }
}

private fun buildProductSupportingText(product: Product, sellWithoutStock: Boolean = false): AnnotatedString {
    val isOutOfStock = product.stockQty <= BigDecimal.ZERO
    val isLowStock = !isOutOfStock && product.stockQty <= BigDecimal(5)
    val unitSuffix = if (product.unitName.isNotBlank()) " ${product.unitName}" else ""
    val (stockText, stockColor) = when {
        // Stok lokal minus/habis saat offline: tampil 0 + tanda peringatan, penjualan tetap boleh.
        isOutOfStock && sellWithoutStock -> "\u26A0 Stok 0$unitSuffix" to OwnerAmberInk
        isOutOfStock -> "Habis" to FieldErrorColor
        isLowStock -> "Sisa ${product.stockQty.qtyText()}$unitSuffix" to OwnerAmberInk
        else -> "Stok ${product.stockQty.qtyText()}$unitSuffix" to OwnerTextMuted
    }
    return buildAnnotatedString {
        if (product.sku.isNotBlank()) {
            withStyle(SpanStyle(color = OwnerTextMuted)) {
                append("${product.sku} · ")
            }
        }
        withStyle(SpanStyle(color = stockColor, fontWeight = if (isOutOfStock || isLowStock) FontWeight.Medium else FontWeight.Normal)) {
            append(stockText)
        }
    }
}

@Composable
private fun PosProductPriceText(
    product: Product,
    isOutOfStock: Boolean,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = product.unitPrice.toRupiahText(),
            style = PosTypography.price(
                color = if (isOutOfStock) OwnerTextMuted else OwnerTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (product.unitName.isNotBlank()) {
            Text(
                text = "/${product.unitName}",
                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PosProductActionIndicator(
    cartQty: BigDecimal,
    badgeSize: Dp,
) {
    if (cartQty.signum() > 0) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = PosCartBadgeBg,
            shadowElevation = 0.dp,
            modifier = Modifier
                .height(24.dp)
                .widthIn(min = badgeSize)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cartQty.toQuantityText(),
                    style = PosTypography.caption(OwnerGreenInk, FontWeight.Bold)
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(badgeSize)
                .clip(CircleShape)
                .background(ChipBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = OwnerIcons.Plus,
                contentDescription = "Tambah ke keranjang",
                tint = OwnerTextMuted,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun PosProductThumbnail(
    product: Product,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val visual = getCategoryVisual(product.categoryName)
    val thumbShape = RoundedCornerShape(PosMetrics.ThumbnailRadius)

    Box(
        modifier = modifier
            .size(size)
            .clip(thumbShape)
            .background(visual.containerBg),
        contentAlignment = Alignment.Center
    ) {
        ProductPhotoThumbnail(
            photoUrl = product.photoUrl,
            imageSize = ImageSize.THUMB_SMALL,
            contentDescription = product.name,
            modifier = Modifier.fillMaxSize(),
            fallback = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        )
    }
}

@Composable
internal fun ProductPaginationBar(
    page: Int,
    totalPages: Int,
    totalItems: Long,
    limit: Int,
    isLoading: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safePage = page.coerceAtLeast(1)
    val safeTotalPages = totalPages.coerceAtLeast(1)
    val firstItem = if (totalItems == 0L) 0L else ((safePage.toLong() - 1L) * limit) + 1L
    val lastItem = if (totalItems == 0L) 0L else minOf(safePage.toLong() * limit, totalItems)

    TbPagination(
        currentPage = safePage,
        totalPages = safeTotalPages,
        onPreviousPage = onPrevious,
        onNextPage = onNext,
        modifier = modifier.padding(vertical = 4.dp),
        supportingText = if (totalItems == 0L) "Tidak ada produk"
        else "$firstItem-$lastItem dari $totalItems produk",
        isLoading = isLoading,
        testTag = "pos-product-pagination",
    )
}

@Composable
internal fun ProductErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    id.dagara.app.ui.components.AppErrorState(
        message = message,
        onRetry = onRetry,
        modifier = modifier,
    )
}

@Composable
private fun ProductGridEmptyState(modifier: Modifier) {
    Surface(
        modifier = modifier.padding(vertical = 24.dp),
        color = SurfaceWhite,
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ChipBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = OwnerIcons.Box,
                        contentDescription = null,
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = "Tidak ada produk",
                    style = PosTypography.section(OwnerTextPrimary)
                )
                Text(
                    text = "Tidak ada produk pada kategori atau pencarian ini.",
                    style = PosTypography.supporting(OwnerTextMuted)
                )
            }
        }
    }
}

/**
 * Placeholder katalog produk saat awal memuat agar daftar POS langsung konsisten
 * tanpa kedipan spinner polos atau teks kosong.
 */
@Composable
internal fun PosProductLoadingSkeleton(
    isTabletSplit: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isTabletSplit) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            verticalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap),
            horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = modifier.fillMaxSize()
        ) {
            items(count = 6) {
                Surface(
                    shape = RoundedCornerShape(PosMetrics.CardRadius),
                    color = SurfaceWhite,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ChipBg)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SkeletonBar(modifier = Modifier.fillMaxWidth(0.85f), height = 14.dp, color = ChipBg)
                        Spacer(modifier = Modifier.height(6.dp))
                        SkeletonBar(modifier = Modifier.fillMaxWidth(0.55f), height = 12.dp, color = OwnerPageBg)
                        Spacer(modifier = Modifier.height(12.dp))
                        SkeletonBar(modifier = Modifier.width(78.dp), height = 14.dp, color = ChipBg)
                    }
                }
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(PosMetrics.SmallGap),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = modifier.fillMaxSize()
        ) {
            items(count = 6) {
                Surface(
                    shape = RoundedCornerShape(PosMetrics.CardRadius),
                    color = SurfaceWhite,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PosMetrics.PhoneThumbnailSize)
                                .clip(RoundedCornerShape(PosMetrics.ThumbnailRadius))
                                .background(ChipBg)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SkeletonBar(modifier = Modifier.fillMaxWidth(0.72f), height = 14.dp, color = ChipBg)
                            SkeletonBar(modifier = Modifier.fillMaxWidth(0.45f), height = 11.dp, color = OwnerPageBg)
                        }
                        SkeletonBar(modifier = Modifier.width(64.dp), height = 14.dp, color = ChipBg)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonBar(
    height: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
    )
}

private data class PosCategoryVisual(
    val icon: ImageVector,
    val containerBg: Color,
    val iconTint: Color,
)

/**
 * Menghasilkan ikon dan warna lembut per kategori produk agar kasir cepat mengenali kelompok barang.
 */
private fun getCategoryVisual(categoryName: String): PosCategoryVisual {
    val lower = categoryName.lowercase()
    return when {
        lower.contains("semen") || lower.contains("mortar") -> PosCategoryVisual(
            icon = Icons.Outlined.Layers,
            containerBg = BrandTint,
            iconTint = OwnerGreenInk,
        )
        lower.contains("besi") || lower.contains("baja") || lower.contains("galvalum") -> PosCategoryVisual(
            icon = Icons.Outlined.Hardware,
            containerBg = Color(0xFFE7EDF2),
            iconTint = Color(0xFF3E5568),
        )
        lower.contains("cat") || lower.contains("thinner") || lower.contains("kuas") -> PosCategoryVisual(
            icon = Icons.Outlined.FormatPaint,
            containerBg = Color(0xFFE6F0FA),
            iconTint = Color(0xFF1F5D99),
        )
        lower.contains("pipa") || lower.contains("sanitasi") || lower.contains("alat") || lower.contains("pertukangan") -> PosCategoryVisual(
            icon = Icons.Outlined.Construction,
            containerBg = OwnerAmberBg,
            iconTint = OwnerAmberInk,
        )
        lower.contains("kayu") || lower.contains("triplek") || lower.contains("papan") -> PosCategoryVisual(
            icon = Icons.Outlined.Straighten,
            containerBg = Color(0xFFF3ECE3),
            iconTint = Color(0xFF7A5638),
        )
        lower.contains("pasir") || lower.contains("batu") || lower.contains("bata") || lower.contains("hebel") -> PosCategoryVisual(
            icon = Icons.Outlined.Landscape,
            containerBg = Color(0xFFF1ECE6),
            iconTint = Color(0xFF6B5B4B),
        )
        else -> PosCategoryVisual(
            icon = Icons.Outlined.Inventory2,
            containerBg = OwnerIconTintSoft,
            iconTint = OwnerGreenInk,
        )
    }
}

private fun BigDecimal.qtyText(): String {
    return stripTrailingZeros().toPlainString()
}
