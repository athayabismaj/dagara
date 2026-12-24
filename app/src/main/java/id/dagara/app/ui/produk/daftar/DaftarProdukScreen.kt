package id.dagara.app.ui.produk.daftar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukAddProductFab
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.ProdukTabBar
import id.dagara.app.ui.produk.shared.ProdukTabItem
import id.dagara.app.ui.produk.shared.ProdukToast
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.riwayat.RiwayatLoadMoreFooter

internal data class DaftarProdukActions(
    val onBack: () -> Unit = {},
    val onProductClick: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onLabelMassal: () -> Unit = {},
    val onCloseLabelMassal: () -> Unit = {},
    val onApplyFilter: (ProdukFilter) -> Unit = {},
    val onFilterDraftChanged: (ProdukFilter) -> Unit = {},
    val onFilterSheetClosed: () -> Unit = {},
    val onShowRestock: () -> Unit = {},
    val onShowPriceCondition: (CatalogPriceCondition) -> Unit = {},
    val onClearFilter: () -> Unit = {},
    val onLoadNextPage: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissError: () -> Unit = {},
)

@Composable
internal fun DaftarProdukScreen(
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    searchState: ProdukSearchState,
    modifier: Modifier = Modifier,
    sidebar: ProdukSidebarModel? = null,
    /** Kosong = tanpa tab (pengguna tidak berhak mengatur harga). */
    tabs: List<DaftarProdukTab> = emptyList(),
    onSelectTab: (DaftarProdukTab) -> Unit = {},
    toast: ProfileToastState? = null,
    onConsumeToast: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var showFilter by rememberSaveable { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    BackHandler(enabled = searchState.isOpen, onBack = searchState::close)

    // Akar layar memegang fokus supaya alat pemindai langsung terbaca tanpa menekan ikon cari dulu.
    OnScreenResumed { if (!searchState.isFieldFocused) runCatching { rootFocus.requestFocus() } }
    LaunchedEffect(searchState.isOpen) {
        if (!searchState.isOpen) runCatching { rootFocus.requestFocus() }
    }

    ProdukPageShell(
        sidebar = sidebar,
        colors = colors,
        modifier = modifier
            .onPreviewKeyEvent(searchState::onRootKeyEvent)
            .focusRequester(rootFocus)
            .focusTarget()
            .testTag("daftar-produk-screen"),
    ) { isTablet ->
        val isScrolled by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarProdukHeader(
                isTablet = isTablet,
                isScrolled = isScrolled,
                hasActiveFilter = !state.filter.isDefault,
                filterEnabled = !state.isOffline,
                searchState = searchState,
                colors = colors,
                onBack = actions.onBack,
                onOpenFilter = { showFilter = true },
                onLabelMassal = actions.onLabelMassal,
                onAdd = actions.onAdd,
                tabs = {
                    if (tabs.size > 1) {
                        ProdukTabBar(
                            tabs = tabs.map { ProdukTabItem(it.key, it.label) },
                            selectedKey = state.tab.key,
                            isTablet = isTablet,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onSelect = { key -> tabs.firstOrNull { it.key == key }?.let(onSelectTab) },
                        )
                    }
                },
            )
            RefreshableContent(
                isRefreshing = state.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                key(state.tab) {
                    DaftarProdukList(
                        state = state,
                        actions = actions,
                        isTablet = isTablet,
                        listState = listState,
                        reduceMotion = reduceMotion,
                        colors = colors,
                    )
                }
            }
        }
        if (!isTablet) {
            ProdukAddProductFab(
                colors = colors,
                onClick = actions.onAdd,
                testTag = "daftar-produk-fab",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .syncButtonObstacle(SyncObstacleKind.FAB),
            )
        }
        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat produk",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.isRefreshing,
            onAction = actions.onRefresh,
            onDismiss = actions.onDismissError,
            visible = state.error != null && state.items.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = if (isTablet) 24.dp else 88.dp),
        )
        ProdukToast(toast, isTablet, reduceMotion, colors, "daftar-produk-pesan", onConsumeToast)
        if (showFilter) {
            DaftarProdukFilterSheet(
                tab = state.tab,
                isTablet = isTablet,
                initial = state.filter,
                preview = state.preview,
                facets = state.facets,
                colors = colors,
                onDraftChanged = actions.onFilterDraftChanged,
                onDismiss = {
                    showFilter = false
                    actions.onFilterSheetClosed()
                },
                onApply = {
                    showFilter = false
                    actions.onApplyFilter(it)
                },
            )
        }
        LabelMassalProgressDialog(
            state = state.labelMassal,
            colors = colors,
            onRetry = actions.onLabelMassal,
            onClose = actions.onCloseLabelMassal,
        )
    }
}

@Composable
private fun DaftarProdukList(
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    isTablet: Boolean,
    listState: LazyListState,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
    var shownToken by rememberSaveable { mutableIntStateOf(state.contentToken) }
    LaunchedEffect(state.contentToken) {
        // Hanya saat filter/pencarian berganti; kembali dari Detail tidak mengubah posisi gulir.
        if (shownToken != state.contentToken) {
            shownToken = state.contentToken
            listState.scrollToItem(0)
        }
    }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.items.size, state.hasMore, state.isLoading, state.isRefreshing, state.isLoadingMore) {
        if (nearEnd && state.hasMore && state.loadMoreError == null) actions.onLoadNextPage()
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = gutter,
                end = gutter,
                top = if (isTablet) 24.dp else 16.dp,
                bottom = if (isTablet) 48.dp else 112.dp,
            ),
            modifier = Modifier
                .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                .fillMaxSize()
                .testTag("daftar-produk-list"),
        ) {
            if (state.note != null) {
                item(key = "note", contentType = "note") {
                    Text(
                        text = state.note,
                        style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                        modifier = Modifier
                            .padding(start = 4.dp, end = 4.dp, bottom = 12.dp)
                            .testTag("daftar-produk-keterangan"),
                    )
                }
            }
            if (state.summary != null && state.items.isNotEmpty()) {
                item(key = "summary", contentType = "summary") {
                    val hasShortcut = when (state.tab) {
                        DaftarProdukTab.SEMUA -> StockSummary(state.summary, state, actions, colors)
                        DaftarProdukTab.HARGA -> PriceSummary(state.summary, state, actions, colors)
                    }
                    Spacer(modifier = Modifier.height(if (hasShortcut) 4.dp else 16.dp))
                }
            }
            when {
                state.isLoading -> item(key = "loading", contentType = "loading") {
                    Box(modifier = Modifier.testTag("daftar-produk-kerangka")) {
                        SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                    }
                }
                state.items.isEmpty() -> emptyContent(state, actions, colors)
                else -> productRows(state, actions, isTablet, reduceMotion, colors)
            }
        }
    }
}

/** @return `true` bila baris pintasan tampil. */
@Composable
private fun StockSummary(
    summary: ProductCatalogSummary,
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    colors: DagaraColorTokens,
): Boolean {
    DaftarProdukSummary(summary = summary, colors = colors)
    val restock = state.restockShortcutCount ?: return false
    DaftarProdukShortcut(
        title = "Perlu restok",
        description = "Stok di bawah minimum",
        count = restock,
        actionLabel = "Tampilkan produk perlu restok",
        testTag = "daftar-produk-pintasan-restok",
        colors = colors,
        onClick = actions.onShowRestock,
    )
    return true
}

/** @return `true` bila baris pintasan tampil. */
@Composable
private fun PriceSummary(
    summary: ProductCatalogSummary,
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    colors: DagaraColorTokens,
): Boolean {
    val pricing = summary.pricing ?: return false
    HargaMarginSummary(summary = summary, pricing = pricing, colors = colors)
    val shortcut = state.priceShortcut ?: return false
    PriceShortcutRow(shortcut, colors) { actions.onShowPriceCondition(shortcut.condition) }
    return true
}

private fun LazyListScope.productRows(
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    itemsIndexed(state.items, key = { _, item -> item.id }, contentType = { _, _ -> "product" }) { index, item ->
        val isFirst = index == 0
        val isLast = index == state.items.lastIndex
        val onClick = { actions.onProductClick(item.id) }
        when (state.tab) {
            DaftarProdukTab.SEMUA -> DaftarProdukRow(item, isFirst, isLast, isTablet, colors, onClick)
            DaftarProdukTab.HARGA -> HargaMarginRow(item, isFirst, isLast, isTablet, colors, onClick)
        }
    }
    item(key = "footer", contentType = "footer") {
        RiwayatLoadMoreFooter(
            isLoadingMore = state.isLoadingMore,
            loadMoreError = state.loadMoreError,
            hasMore = state.hasMore,
            loadedCount = state.items.size,
            unitLabel = "produk",
            gutter = 0.dp,
            reduceMotion = reduceMotion,
            colors = colors,
            onRetry = actions.onLoadNextPage,
        )
    }
}

private fun LazyListScope.emptyContent(
    state: DaftarProdukUiState,
    actions: DaftarProdukActions,
    colors: DagaraColorTokens,
) = item(key = "empty", contentType = "empty") {
    val clearFilter = if (state.filter.isDefault || state.isOffline) null else actions.onClearFilter
    when {
        state.error != null -> EmptyStateBlock(
            icon = ProdukIcons.Package,
            title = "Produk belum bisa dimuat",
            message = state.error,
            actionLabel = "Coba lagi",
            onAction = actions.onRetry,
            colors = colors,
            actionTestTag = "daftar-produk-coba-lagi",
        )
        state.appliedSearch.isNotEmpty() -> EmptyStateBlock(
            icon = KeuanganIcons.Search,
            title = "Tidak ada hasil untuk \"${state.appliedSearch}\"",
            message = "Periksa ejaannya atau cari dengan kata lain.",
            actionLabel = clearFilter?.let { "Hapus filter" },
            onAction = clearFilter,
            colors = colors,
            actionTestTag = "daftar-produk-hapus-filter",
        )
        clearFilter != null -> EmptyStateBlock(
            icon = ProdukIcons.Package,
            title = "Tidak ada produk yang cocok",
            message = "Coba ganti atau hapus filternya.",
            actionLabel = "Hapus filter",
            onAction = clearFilter,
            colors = colors,
            actionTestTag = "daftar-produk-hapus-filter",
        )
        else -> Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EmptyStateBlock(
                icon = ProdukIcons.Package,
                title = "Belum ada produk",
                message = when (state.tab) {
                    DaftarProdukTab.SEMUA -> "Tambahkan produk pertama supaya bisa dijual di kasir."
                    DaftarProdukTab.HARGA -> "Harga muncul di sini setelah produk ditambahkan."
                },
                actionLabel = "Tambah produk",
                onAction = actions.onAdd,
                colors = colors,
                actionTestTag = "daftar-produk-tambah-pertama",
            )
            TextButton(onClick = actions.onImport, modifier = Modifier.testTag("daftar-produk-impor")) {
                Text(
                    text = "Impor data",
                    style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.tautan),
                )
            }
        }
    }
}

@Preview(name = "Daftar produk - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun DaftarProdukPhonePreview() {
    DaftarProdukScreen(sampleDaftarProdukState(), DaftarProdukActions(), ProdukSearchState(), colors = LightDagaraColors)
}

@Preview(name = "Harga & margin - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun HargaMarginPhonePreview() {
    DaftarProdukScreen(
        state = sampleHargaMarginState(),
        actions = DaftarProdukActions(),
        searchState = ProdukSearchState(),
        tabs = DaftarProdukTab.entries,
        colors = LightDagaraColors,
    )
}

@Preview(name = "Daftar produk - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun DaftarProdukTabletPreview() {
    DaftarProdukScreen(
        state = sampleDaftarProdukState(),
        actions = DaftarProdukActions(),
        searchState = ProdukSearchState(),
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
