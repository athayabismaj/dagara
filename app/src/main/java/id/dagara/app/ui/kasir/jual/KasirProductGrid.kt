package id.dagara.app.ui.kasir.jual

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.shared.ProductPhotoThumbnail
import id.dagara.app.ui.theme.DagaraColorTokens

/** Daftar produk: satu kolom di HP, kartu bergambar besar di tablet. [notices] ikut tergulir di atas daftar. */
@Composable
internal fun KasirProductGrid(
    state: CheckoutUiState,
    badges: Map<String, CartBadge>,
    isPhone: Boolean,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onProductClick: (Product) -> Unit,
    onLoadMore: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    notices: LazyGridScope.() -> Unit,
) {
    val catalog = state.catalog
    ScrollToTopOnNewQuery(
        gridState = gridState,
        queryKey = listOf(state.searchQuery.trim(), catalog.categoryId, catalog.onlyInStock, catalog.sort).joinToString("|"),
        products = state.products,
    )
    val canLoadMore = if (catalog.isLocal) catalog.hasMore else state.productPage < state.productTotalPages
    LoadMoreNearEnd(gridState, state.products.size, canLoadMore, state.isLoadingMoreProducts || state.isProductLoading, onLoadMore)

    LazyVerticalGrid(
        columns = if (isPhone) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 140.dp),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isPhone) 8.dp else 12.dp),
        modifier = modifier.fillMaxSize().testTag("kasir-products"),
    ) {
        notices()
        items(items = state.products, key = { it.productId }, contentType = { "produk" }) { product ->
            KasirProductCard(
                product = product,
                badge = badges[product.productId],
                isOffline = state.isOfflineMode,
                isPhone = isPhone,
                onClick = { onProductClick(product) },
                colors = colors,
            )
        }
        if (state.isLoadingMoreProducts) {
            item(key = "memuat", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.hijau, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/**
 * Kembali ke atas saat kata cari, kategori, atau urutan diganti: sekali saat diganti dan sekali saat hasilnya tiba,
 * karena daftar mengikuti kartu yang tadinya paling atas. Kembali dari layar lain tidak mengubah posisi gulir.
 */
@Composable
private fun ScrollToTopOnNewQuery(gridState: LazyGridState, queryKey: String, products: List<Product>) {
    var shownKey by rememberSaveable { mutableStateOf(queryKey) }
    var replaced by remember { mutableStateOf<List<Product>?>(null) }
    LaunchedEffect(queryKey) {
        if (shownKey != queryKey) {
            shownKey = queryKey
            replaced = products
            gridState.scrollToItem(0)
        }
    }
    LaunchedEffect(products) {
        if (replaced != null && replaced !== products) {
            replaced = null
            gridState.scrollToItem(0)
        }
    }
}

@Composable
private fun LoadMoreNearEnd(gridState: LazyGridState, loadedCount: Int, canLoadMore: Boolean, isBusy: Boolean, onLoadMore: () -> Unit) {
    val isNearEnd by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - 12
        }
    }
    LaunchedEffect(isNearEnd, loadedCount, canLoadMore, isBusy) {
        if (isNearEnd && canLoadMore && !isBusy) onLoadMore()
    }
}

@Composable
internal fun KasirProductCard(
    product: Product,
    badge: CartBadge?,
    isOffline: Boolean,
    isPhone: Boolean,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val level = product.stockLevel()
    val isSoldOut = product.isSoldOut(isOffline)
    Surface(
        onClick = onClick,
        // Saat offline tetap bisa diketuk, supaya kasir membaca cara memperbarui stoknya.
        enabled = !isSoldOut || isOffline,
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = if (badge != null) BorderStroke(2.dp, colors.hijau) else BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth().testTag("kasir-product-${product.productId}"),
    ) {
        val stockColor = when {
            isSoldOut -> colors.merah
            level == StockLevel.AVAILABLE -> colors.teksKedua
            else -> colors.teksPeringatan
        }
        val stockWeight = if (level == StockLevel.AVAILABLE) FontWeight.Normal else FontWeight.SemiBold
        if (isPhone) {
            PhoneCardContent(product, badge, isOffline, isSoldOut, SpanStyle(color = stockColor, fontWeight = stockWeight), colors)
        } else {
            TabletCardContent(product, badge, isOffline, isSoldOut, SpanStyle(color = stockColor, fontWeight = stockWeight), colors)
        }
    }
}

@Composable
private fun PhoneCardContent(
    product: Product,
    badge: CartBadge?,
    isOffline: Boolean,
    isSoldOut: Boolean,
    stockStyle: SpanStyle,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier.heightIn(min = 80.dp).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KasirProductPhoto(product, ImageSize.THUMB_SMALL, colors, Modifier.size(56.dp).alpha(if (isSoldOut) 0.5f else 1f))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.teks, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)) {
                        append(product.unitPrice.toRupiahText())
                    }
                    if (product.unitName.isNotBlank()) append(" / ${product.unitName.lowercase()}")
                    append(" · ")
                    withStyle(stockStyle) { append(product.stockText(isOffline)) }
                },
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true),
            )
        }
        if (!isSoldOut || badge != null) QuantityCircle(badge, 36, colors)
    }
}

@Composable
private fun TabletCardContent(
    product: Product,
    badge: CartBadge?,
    isOffline: Boolean,
    isSoldOut: Boolean,
    stockStyle: SpanStyle,
    colors: DagaraColorTokens,
) {
    Column(modifier = Modifier.padding(8.dp)) {
        // Jumlah dua satuan terlalu lebar untuk berdampingan dengan harga, jadi pindah ke sudut foto.
        val isWideBadge = badge != null && badge.circleText.length > WIDE_BADGE_CHARS
        Box {
            KasirProductPhoto(
                product,
                ImageSize.THUMB_MEDIUM,
                colors,
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).alpha(if (isSoldOut) 0.5f else 1f),
            )
            if (isWideBadge) {
                Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { QuantityCircle(badge, 32, colors) }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(
                text = product.name,
                minLines = 2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                text = buildAnnotatedString { withStyle(stockStyle) { append(product.stockText(isOffline)) } },
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.unitPrice.toRupiahText(),
                        maxLines = 1,
                        style = berandaTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            tabularNumbers = true,
                        ),
                    )
                    if (product.unitName.isNotBlank()) {
                        Text(
                            text = "/ ${product.unitName.lowercase()}",
                            style = berandaTextStyle(fontSize = 13.sp, lineHeight = 16.sp, color = colors.teksKedua),
                        )
                    }
                }
                if ((!isSoldOut || badge != null) && !isWideBadge) QuantityCircle(badge, 32, colors)
            }
        }
    }
}

private const val WIDE_BADGE_CHARS = 4

/** Lingkaran + yang berubah menjadi jumlah; memanjang menjadi pil untuk dua satuan. Seluruh kartu yang diketuk. */
@Composable
private fun QuantityCircle(badge: CartBadge?, sizeDp: Int, colors: DagaraColorTokens) {
    val shape = RoundedCornerShape(sizeDp.dp / 2)
    if (badge == null) {
        Box(
            modifier = Modifier.size(sizeDp.dp).border(1.dp, colors.garisKolom, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(OwnerIcons.Plus, contentDescription = "Tambah ke keranjang", tint = colors.teks, modifier = Modifier.size(18.dp))
        }
    } else {
        Box(
            modifier = Modifier
                .heightIn(min = sizeDp.dp)
                .widthIn(min = sizeDp.dp, max = 112.dp)
                .clip(shape)
                .background(colors.tombolHijau)
                .padding(horizontal = 8.dp)
                .clearAndSetSemantics { contentDescription = badge.description }
                .testTag("kasir-product-quantity"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = badge.circleText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teksTombolHijau,
                    tabularNumbers = true,
                ),
            )
        }
    }
}

/** Foto diminta dalam ukuran kecil dan hanya untuk kartu yang sedang tampil. */
@Composable
internal fun KasirProductPhoto(product: Product, size: ImageSize, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    ProductPhotoThumbnail(
        photoUrl = product.photoUrl,
        imageSize = size,
        contentDescription = null,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(colors.hover),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(ProdukIcons.Package, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(24.dp))
        }
    }
}

/** Kerangka kartu saat daftar pertama kali dimuat. */
@Composable
internal fun KasirProductSkeleton(isPhone: Boolean, contentPadding: PaddingValues, colors: DagaraColorTokens) {
    LazyVerticalGrid(
        columns = if (isPhone) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 140.dp),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isPhone) 8.dp else 12.dp),
        userScrollEnabled = false,
        modifier = Modifier.fillMaxSize().testTag("kasir-products-loading").clearAndSetSemantics { contentDescription = "Memuat produk" },
    ) {
        items(if (isPhone) 8 else 9) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (isPhone) 80.dp else 220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.kerangkaMemuat),
            )
        }
    }
}
