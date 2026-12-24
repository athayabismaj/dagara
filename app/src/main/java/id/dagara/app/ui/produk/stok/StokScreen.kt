package id.dagara.app.ui.produk.stok

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.StockListItem
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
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
import id.dagara.app.ui.produk.shared.OutletChoiceButton
import id.dagara.app.ui.produk.shared.PagedListEffects
import id.dagara.app.ui.produk.shared.ProdukHeaderIconButton
import id.dagara.app.ui.produk.shared.ProdukListHeader
import id.dagara.app.ui.produk.shared.ProdukListRow
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.sesuaikan.AdjustTarget
import id.dagara.app.ui.produk.sesuaikan.OtherAdjustment
import id.dagara.app.ui.produk.sesuaikan.OtherAdjustmentsNotice
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.produk.shared.ProdukShortcutRow
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.ProdukSummaryRow
import id.dagara.app.ui.produk.shared.ProdukTabBar
import id.dagara.app.ui.produk.shared.ProdukTabItem
import id.dagara.app.ui.produk.shared.ProdukToast
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.riwayat.RiwayatLoadMoreFooter
import java.time.LocalDate

internal data class StokActions(
    val onBack: () -> Unit = {},
    val onSelectTab: (StokTab) -> Unit = {},
    /** Tab Kartu stok membuka Mutasi stok, tab Opname membuka form dengan produk dan outlet baris itu. */
    val onItemClick: (StockListItem) -> Unit = {},
    /** Tombol ±: produknya dipilih di form, outletnya yang sedang tampil. */
    val onAdjust: () -> Unit = {},
    val onSelectOutlet: (String) -> Unit = {},
    val onApplyFilter: (StokFilter) -> Unit = {},
    val onFilterDraftChanged: (StokFilter) -> Unit = {},
    val onFilterSheetClosed: () -> Unit = {},
    val onShortcut: () -> Unit = {},
    val onClearFilter: () -> Unit = {},
    val onLoadNextPage: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    /** Membuka form penyesuaian yang belum pasti tersimpan. */
    val onOpenPending: (AdjustTarget) -> Unit = {},
)

@Composable
internal fun StokScreen(
    state: StokUiState,
    actions: StokActions,
    searchState: ProdukSearchState,
    today: LocalDate,
    modifier: Modifier = Modifier,
    outlets: List<OutletSummary> = emptyList(),
    sidebar: ProdukSidebarModel? = null,
    pending: List<OtherAdjustment> = emptyList(),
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
            .testTag("stok-screen"),
    ) { isTablet ->
        val isScrolled by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            ProdukListHeader(
                title = "Stok",
                tagPrefix = "stok",
                isTablet = isTablet,
                isScrolled = isScrolled,
                hasActiveFilter = !state.filter.isDefault,
                filterEnabled = true,
                searchState = searchState,
                colors = colors,
                onBack = actions.onBack,
                onOpenFilter = { showFilter = true },
                tabs = {
                    ProdukTabBar(
                        tabs = StokTab.entries.map { ProdukTabItem(it.key, it.label) },
                        selectedKey = state.tab.key,
                        isTablet = isTablet,
                        reduceMotion = reduceMotion,
                        colors = colors,
                        onSelect = { key -> StokTab.entries.firstOrNull { it.key == key }?.let(actions.onSelectTab) },
                    )
                },
                extraActions = {
                    if (isTablet) {
                        ProdukHeaderIconButton(
                            icon = ProdukIcons.PlusMinus,
                            description = "Sesuaikan stok",
                            colors = colors,
                            onClick = actions.onAdjust,
                            testTag = "stok-sesuaikan",
                        )
                    }
                },
            )
            RefreshableContent(
                isRefreshing = state.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                key(state.tab) { StokList(state, actions, outlets, pending, today, isTablet, listState, reduceMotion, colors) }
            }
        }
        if (!isTablet) {
            ProdukAddProductFab(
                colors = colors,
                onClick = actions.onAdjust,
                contentDescription = "Sesuaikan stok",
                testTag = "stok-sesuaikan",
                icon = ProdukIcons.PlusMinus,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .syncButtonObstacle(SyncObstacleKind.FAB),
            )
        }
        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat stok",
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
        ProdukToast(toast, isTablet, reduceMotion, colors, "stok-pesan", onConsumeToast)
        if (showFilter) {
            StokFilterSheet(
                state = state,
                isTablet = isTablet,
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
    }
}

@Composable
private fun StokList(
    state: StokUiState,
    actions: StokActions,
    outlets: List<OutletSummary>,
    pending: List<OtherAdjustment>,
    today: LocalDate,
    isTablet: Boolean,
    listState: LazyListState,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
    PagedListEffects(
        listState = listState,
        contentToken = state.contentToken,
        loadedCount = state.items.size,
        canLoadMore = state.hasMore && state.loadMoreError == null,
        isBusy = state.isLoading || state.isRefreshing || state.isLoadingMore,
        onLoadNextPage = actions.onLoadNextPage,
    )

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
                .testTag("stok-list"),
        ) {
            if (pending.isNotEmpty()) {
                item(key = "pending", contentType = "pending") {
                    Box(modifier = Modifier.padding(bottom = 16.dp)) {
                        OtherAdjustmentsNotice(
                            others = pending,
                            isOnline = true,
                            colors = colors,
                            testTag = "stok-belum-pasti",
                            onOpen = { id -> pending.firstOrNull { it.id == id }?.let { actions.onOpenPending(it.target) } },
                        )
                    }
                }
            }
            if (outlets.size > 1) {
                item(key = "outlet", contentType = "outlet") {
                    OutletChoiceButton(outlets, state.effectiveOutletId, isTablet, "stok", colors, actions.onSelectOutlet)
                }
            }
            if (state.note != null) {
                item(key = "note", contentType = "note") {
                    Text(
                        text = state.note,
                        style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp).testTag("stok-keterangan"),
                    )
                }
            }
            if (state.items.isNotEmpty()) {
                item(key = "summary", contentType = "summary") { StokSummary(state, colors, actions.onShortcut) }
            }
            when {
                state.isLoading -> item(key = "loading", contentType = "loading") {
                    Box(modifier = Modifier.testTag("stok-kerangka")) {
                        SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                    }
                }
                state.items.isEmpty() -> emptyContent(state, actions, colors)
                else -> stockRows(state, actions, today, isTablet, reduceMotion, colors)
            }
        }
    }
}

@Composable
private fun StokSummary(state: StokUiState, colors: DagaraColorTokens, onShortcut: () -> Unit) {
    val text = stokSummary(state) ?: return
    Column {
        ProdukSummaryRow(
            title = text.title,
            caption = text.caption,
            value = text.value,
            unit = text.unit,
            note = text.note,
            colors = colors,
            testTag = "stok-ringkasan",
        )
        text.shortcut?.let { shortcut ->
            ProdukShortcutRow(
                title = shortcut.title,
                description = shortcut.description,
                count = shortcut.count,
                actionLabel = "Tampilkan produk ${shortcut.title.lowercase()}",
                testTag = "stok-pintasan",
                colors = colors,
                onClick = onShortcut,
            )
        }
        Spacer(modifier = Modifier.height(if (text.shortcut != null) 4.dp else 16.dp))
    }
}

private fun LazyListScope.stockRows(
    state: StokUiState,
    actions: StokActions,
    today: LocalDate,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    itemsIndexed(state.items, key = { _, item -> item.productId }, contentType = { _, _ -> "stock" }) { index, item ->
        ProdukListRow(
            title = item.name,
            caption = stokCaption(item, state.tab, state.canSeeValue, today),
            value = formatProdukQtyUnit(item.quantity, item.unitName),
            status = stokStatus(item, state.tab),
            isMuted = !item.isActive,
            clickLabel = if (state.tab == StokTab.OPNAME) "Hitung stok" else "Buka mutasi stok",
            testTag = "stok-baris-${item.productId}",
            isFirst = index == 0,
            isLast = index == state.items.lastIndex,
            isTablet = isTablet,
            colors = colors,
            wrapsLargeText = true,
            onClick = { actions.onItemClick(item) },
        )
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
    state: StokUiState,
    actions: StokActions,
    colors: DagaraColorTokens,
) = item(key = "empty", contentType = "empty") {
    val clearFilter = actions.onClearFilter.takeUnless { state.filter.isDefault }
    val isSearch = state.appliedSearch.isNotEmpty()
    if (state.error != null) {
        EmptyStateBlock(
            icon = ProdukIcons.Package,
            title = "Stok belum bisa dimuat",
            message = state.error,
            actionLabel = "Coba lagi",
            onAction = actions.onRetry,
            colors = colors,
            actionTestTag = "stok-coba-lagi",
        )
    } else {
        EmptyStateBlock(
            icon = if (isSearch) KeuanganIcons.Search else ProdukIcons.Package,
            title = when {
                isSearch -> "Tidak ada hasil untuk \"${state.appliedSearch}\""
                clearFilter != null -> "Tidak ada produk yang cocok"
                else -> "Belum ada produk"
            },
            message = when {
                isSearch -> "Periksa ejaannya atau cari dengan kata lain."
                clearFilter != null -> "Coba ganti atau hapus filternya."
                else -> "Stok muncul di sini setelah produk aktif ditambahkan."
            },
            actionLabel = clearFilter?.let { "Hapus filter" },
            onAction = clearFilter,
            colors = colors,
            actionTestTag = "stok-hapus-filter",
        )
    }
}

@Preview(name = "Kartu stok - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun KartuStokPhonePreview() {
    StokScreen(sampleKartuStokState(), StokActions(), ProdukSearchState(), sampleStokToday, colors = LightDagaraColors)
}

@Preview(name = "Opname - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun OpnameTabletPreview() {
    StokScreen(
        state = sampleOpnameState(),
        actions = StokActions(),
        searchState = ProdukSearchState(),
        today = sampleStokToday,
        outlets = sampleStokOutlets,
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
