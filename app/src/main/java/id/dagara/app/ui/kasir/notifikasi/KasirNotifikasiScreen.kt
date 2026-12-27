package id.dagara.app.ui.kasir.notifikasi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.produk.shared.ProductPhotoThumbnail
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun KasirNotifikasiRoute(
    userName: String,
    role: String,
    viewModel: KasirNotifikasiViewModel,
    onBack: () -> Unit,
    /** Membuka Kasir dengan pencarian barang ini; keranjang tidak berubah. */
    onOpenProduct: (StokMenipis) -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    KasirShell(userName = userName, role = role, activeMenu = KasirMenu.NOTIFIKASI, onLogout = onLogout) {
        KasirNotifikasiScreen(state, onBack, onOpenProduct, onRetry = viewModel::refresh, onLoadMore = viewModel::loadMore)
    }
}

@Composable
internal fun KasirNotifikasiScreen(
    state: KasirNotifikasiUiState,
    onBack: () -> Unit,
    onOpenProduct: (StokMenipis) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) 32.dp else 16.dp
        Column(modifier = Modifier.fillMaxSize()) {
            KasirPageHeader(title = "Notifikasi", isTablet = isTablet, onBack = onBack, colors = colors)
            if (!state.isLoading && state.items.isEmpty()) {
                EmptyOrFailed(state, onRetry, colors)
                return@Column
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isTablet) 2 else 1),
                contentPadding = PaddingValues(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).testTag("notifikasi-daftar"),
            ) {
                state.dataAsOf?.let { text -> item(span = { GridItemSpan(maxLineSpan) }) { Note(text, colors) } }
                if (state.isLoading) {
                    items(SKELETON_COUNT) { SkeletonCard(colors) }
                } else {
                    items(state.items, key = StokMenipis::id) { StokMenipisCard(it, colors) { onOpenProduct(it) } }
                }
                state.error?.let { text -> item(span = { GridItemSpan(maxLineSpan) }) { FailedRow(text, onRetry, colors) } }
                if (state.hasMore && state.error == null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LaunchedEffect(state.items.size) { onLoadMore() }
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.tautan, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StokMenipisCard(item: StokMenipis, colors: DagaraColorTokens, onClick: () -> Unit) {
    Card(colors, onClick, Modifier.testTag("notifikasi-${item.id}")) {
        ProductPhotoThumbnail(
            photoUrl = item.photoUrl,
            imageSize = ImageSize.THUMB_SMALL,
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(colors.hover),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(ProdukIcons.Package, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(22.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(15.sp, 21.sp, FontWeight.SemiBold, colors.teks),
            )
            Text(
                text = item.stockText,
                style = berandaTextStyle(13.sp, 18.sp, FontWeight.SemiBold, if (item.isOut) colors.merah else colors.teksPeringatan),
            )
        }
        Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SkeletonCard(colors: DagaraColorTokens) {
    Card(colors, onClick = null, Modifier.testTag("notifikasi-memuat")) {
        val shape = RoundedCornerShape(6.dp)
        Box(Modifier.size(48.dp).background(colors.kerangkaMemuat, RoundedCornerShape(10.dp)))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(180.dp, 14.dp).background(colors.kerangkaMemuat, shape))
            Box(Modifier.size(110.dp, 12.dp).background(colors.kerangkaMemuat, shape))
        }
    }
}

@Composable
private fun Card(colors: DagaraColorTokens, onClick: (() -> Unit)?, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun Note(text: String, colors: DagaraColorTokens) {
    Text(text, style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua), modifier = Modifier.testTag("notifikasi-waktu-data"))
}

@Composable
private fun FailedRow(text: String, onRetry: () -> Unit, colors: DagaraColorTokens) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, style = berandaTextStyle(14.sp, 20.sp, color = colors.merah), modifier = Modifier.weight(1f))
        KasirOutlineButton("Coba lagi", onRetry, "notifikasi-coba-lagi", colors)
    }
}

@Composable
private fun EmptyOrFailed(state: KasirNotifikasiUiState, onRetry: () -> Unit, colors: DagaraColorTokens) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).background(colors.hover, CircleShape), contentAlignment = Alignment.Center) {
            Icon(OwnerIcons.Bell, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(24.dp))
        }
        Text(
            text = if (state.error == null) "Tidak ada notifikasi" else "Notifikasi belum bisa dimuat",
            style = berandaTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = state.error ?: "Produk yang stoknya menipis muncul di sini.",
            textAlign = TextAlign.Center,
            style = berandaTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        state.dataAsOf?.let { Note(it, colors) }
        if (state.error != null) KasirOutlineButton("Coba lagi", onRetry, "notifikasi-coba-lagi", colors)
    }
}

private const val SKELETON_COUNT = 8

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun KasirNotifikasiPreview() {
    DagaraTheme {
        KasirNotifikasiScreen(
            state = KasirNotifikasiUiState(
                items = listOf(
                    StokMenipis("1", "Pasir Pasang", null, "Stok habis", isOut = true),
                    StokMenipis("2", "Nat Keramik AM 1kg", null, "Stok tinggal 4 kg", isOut = false),
                ),
                isLoading = false,
            ),
            onBack = {}, onOpenProduct = {}, onRetry = {}, onLoadMore = {},
        )
    }
}
