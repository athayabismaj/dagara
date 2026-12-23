package id.dagara.app.ui.produk.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukHeaderIconButton
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.products.components.ProductPhotoThumbnail
import id.dagara.app.ui.settings.ProfileToastBanner
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

internal data class DetailProdukActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onPrintLabel: () -> Unit = {},
    val onStockCard: () -> Unit = {},
    val onAdjustStock: () -> Unit = {},
    val onEditPrice: () -> Unit = {},
    val onPriceHistory: () -> Unit = {},
    val onActiveChange: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onConsumeToast: () -> Unit = {},
)

@Composable
internal fun DetailProdukScreen(
    state: DetailProdukUiState,
    actions: DetailProdukActions,
    modifier: Modifier = Modifier,
    history: RiwayatHargaUiState = RiwayatHargaUiState(),
    historyActions: RiwayatHargaActions = RiwayatHargaActions(),
    sidebar: ProdukSidebarModel? = null,
    scrollState: ScrollState = rememberScrollState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isScrolled by remember(scrollState) { derivedStateOf { scrollState.value > 8 } }
    var showPhoto by rememberSaveable { mutableStateOf(false) }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    ProdukPageShell(sidebar = sidebar, colors = colors, modifier = modifier.testTag("detail-produk-screen")) { isTablet ->
        Column(modifier = Modifier.fillMaxSize()) {
            ProdukBackHeader("Detail produk", isTablet, isScrolled, colors, actions.onBack)
            RefreshableContent(
                isRefreshing = state.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().verticalScroll(scrollState).testTag("detail-produk-isi"),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
                    Box(
                        modifier = Modifier
                            .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                            .fillMaxWidth()
                            .padding(
                                start = gutter,
                                end = gutter,
                                top = if (isTablet) 24.dp else 16.dp,
                                bottom = if (isTablet) 48.dp else 32.dp,
                            ),
                    ) {
                        when {
                            state.detail != null ->
                                DetailContent(state, actions, isTablet, reduceMotion, colors, onPhotoClick = { showPhoto = true })
                            state.error != null -> EmptyStateBlock(
                                icon = ProdukIcons.Package,
                                title = "Produk belum bisa dimuat",
                                message = state.error,
                                actionLabel = "Coba lagi",
                                onAction = actions.onRetry,
                                colors = colors,
                                actionTestTag = "detail-produk-coba-lagi",
                            )
                            else -> Box(modifier = Modifier.testTag("detail-produk-kerangka")) {
                                SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                            }
                        }
                    }
                }
            }
            if (state.detail != null && state.access.canManage) EditBar(isTablet, colors, actions.onEdit)
        }
        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat produk",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.isRefreshing,
            onAction = actions.onRefresh,
            onDismiss = actions.onDismissError,
            visible = state.error != null && state.detail != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        )
        DetailToast(state, isTablet, reduceMotion, colors, actions.onConsumeToast)
        state.detail?.product?.let { product ->
            val head = RiwayatHargaProduct(product.productName, product.sku, product.unitName, product.photoUrl)
            RiwayatHargaSheet(history, head, historyActions, isTablet, reduceMotion, colors)
        }
    }
    val photoUrl = state.detail?.product?.photoUrl
    if (showPhoto && !photoUrl.isNullOrBlank()) {
        PhotoViewer(photoUrl, state.detail.product.productName, colors, onDismiss = { showPhoto = false })
    }
}

@Composable
private fun DetailContent(
    state: DetailProdukUiState,
    actions: DetailProdukActions,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onPhotoClick: () -> Unit,
) {
    val detail = state.detail ?: return
    val cost = state.costDisplay
    val gap = if (isTablet) 28.dp else 24.dp
    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.note != null) {
            Text(
                text = state.note,
                style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                modifier = Modifier
                    .padding(start = 4.dp, end = 4.dp, bottom = 12.dp)
                    .testTag("detail-produk-keterangan"),
            )
        }
        DetailIdentity(detail.product, state.isActive, colors, onPhotoClick)
        Spacer(modifier = Modifier.height(gap + 16.dp))
        DetailHeroCard(detailHero(detail, cost), isTablet, colors)
        Spacer(modifier = Modifier.height(gap + 12.dp))
        DetailActionRow(detailActions(state.access, actions), isTablet, colors)
        Spacer(modifier = Modifier.height(gap + 20.dp))
        DetailSection(
            title = "Harga",
            rows = detailPriceRows(detail, cost),
            colors = colors,
            linkLabel = "Riwayat harga".takeIf { state.access.canSeeCost },
            linkEnabled = !state.isOffline,
            linkTestTag = "detail-produk-riwayat-harga",
            onLinkClick = actions.onPriceHistory,
            notes = detailPriceNotes(detail.product),
        )
        Spacer(modifier = Modifier.height(gap + 20.dp))
        DetailSection(
            title = "Stok dan satuan",
            rows = detailStockRows(detail, cost, state.isFromCache),
            colors = colors,
            linkLabel = "Mutasi stok".takeIf { state.access.canOpenStockCard },
            linkTestTag = "detail-produk-mutasi-stok",
            onLinkClick = actions.onStockCard,
        )
        if (state.access.canManage) {
            Spacer(modifier = Modifier.height(gap + 20.dp))
            ActiveSwitchCard(
                isActive = state.isActive,
                enabled = !state.isOffline && state.pendingActive == null,
                reduceMotion = reduceMotion,
                colors = colors,
                onChange = actions.onActiveChange,
            )
        }
    }
}

private fun detailActions(access: DetailProdukAccess, actions: DetailProdukActions): List<DetailAction> = buildList {
    add(DetailAction(ProdukIcons.Barcode, "Cetak label", "detail-produk-label", actions.onPrintLabel))
    if (access.canOpenStockCard) {
        add(DetailAction(ProdukIcons.Clipboard, "Kartu stok", "detail-produk-kartu-stok", actions.onStockCard))
    }
    if (access.canManage) {
        add(DetailAction(ProdukIcons.PlusMinus, "Sesuaikan", "detail-produk-sesuaikan", actions.onAdjustStock))
        add(DetailAction(ProdukIcons.PriceTag, "Edit harga", "detail-produk-edit-harga", actions.onEditPrice))
    }
}

@Composable
private fun EditBar(isTablet: Boolean, colors: DagaraColorTokens, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.permukaan)
            .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        PrimarySheetButton(
            label = "Edit produk",
            enabled = true,
            colors = colors,
            onClick = onClick,
            testTag = "detail-produk-edit",
            icon = ProdukIcons.Pencil,
            height = 52.dp,
            cornerRadius = 12.dp,
            isPageAction = true,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(
                    start = if (isTablet) 32.dp else 16.dp,
                    end = if (isTablet) 32.dp else 16.dp,
                    top = if (isTablet) 14.dp else 12.dp,
                    bottom = if (isTablet) 20.dp else 12.dp,
                )
                .widthIn(max = ProdukDimens.lebarIsiMaks),
        )
    }
}

@Composable
private fun BoxScope.DetailToast(
    state: DetailProdukUiState,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onConsume: () -> Unit,
) = ProfileToastBanner(
    toast = state.toast,
    onDismiss = onConsume,
    colors = colors,
    reduceMotion = reduceMotion,
    testTag = "detail-produk-pesan",
    modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = if (isTablet) 16.dp else 8.dp, start = 16.dp, end = 16.dp),
)

@Composable
private fun PhotoViewer(photoUrl: String, name: String, colors: DagaraColorTokens, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.latar)
                .clickable(onClickLabel = "Tutup foto", onClick = onDismiss)
                .testTag("detail-produk-foto-penuh"),
            contentAlignment = Alignment.Center,
        ) {
            ProductPhotoThumbnail(
                photoUrl = photoUrl,
                imageSize = ImageSize.FULL,
                contentDescription = "Foto $name",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(24.dp),
                fallback = {
                    Icon(ProdukIcons.Box, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(64.dp))
                },
            )
            ProdukHeaderIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup foto",
                colors = colors,
                onClick = onDismiss,
                testTag = "detail-produk-foto-tutup",
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
            )
        }
    }
}

@Preview(name = "Detail produk - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun DetailProdukPhonePreview() {
    DetailProdukScreen(sampleDetailProdukState(), DetailProdukActions(), colors = LightDagaraColors)
}

@Preview(name = "Detail produk - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun DetailProdukTabletPreview() {
    DetailProdukScreen(
        state = sampleDetailProdukState(),
        actions = DetailProdukActions(),
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
