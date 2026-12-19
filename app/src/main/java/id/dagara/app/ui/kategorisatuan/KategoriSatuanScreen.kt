package id.dagara.app.ui.kategorisatuan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.dashboard.owner.OwnerSidebarPanel
import id.dagara.app.ui.dashboard.owner.resolveOwnerBerandaLayoutMode
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanDeleteDialogView
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanEmptyState
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanFormSheet
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanHeader
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanHeaderModel
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanListLabel
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanLoadFailedState
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanNotFoundState
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanRow
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanSkeletonRow
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanTableHeader
import id.dagara.app.ui.produk.ProdukAddProductFab
import id.dagara.app.ui.settings.ProfileToastBanner
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

/** Aksi layar; semua bawaan kosong agar preview dan test cukup mengisi yang perlu. */
internal data class KategoriSatuanActions(
    val onBack: () -> Unit = {},
    val onSelectTab: (KategoriSatuanTab) -> Unit = {},
    val onOpenSearch: () -> Unit = {},
    val onCloseSearch: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onSearchEscape: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (KategoriSatuanItem) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSymbolChange: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismissForm: () -> Unit = {},
    val onRequestDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDeleteDialog: () -> Unit = {},
    val onConsumeToast: () -> Unit = {},
    val onConsumeHighlight: () -> Unit = {},
)

/** Sidebar/rel pemilik di tablet, sama dengan Profil dan Produk (aktif: Produk/STOK). */
internal data class KategoriSatuanSidebarModel(
    val userName: String,
    val role: String,
    val storeName: String,
    val isPrinterConfigured: Boolean = true,
    val isLandscapeCollapsed: Boolean = false,
    val onToggleLandscapeCollapsed: () -> Unit = {},
    val onSwitchTenant: (() -> Unit)? = null,
    val onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    val onSettingsClick: () -> Unit = {},
    val onLockScreenClick: (() -> Unit)? = null,
    val onProfileClick: () -> Unit = {},
    val onLogoutClick: () -> Unit = {},
)

/**
 * Halaman "Kategori & satuan" bertab (stateless). HP: daftar kartu + tombol Tambah mengambang.
 * Tablet: tabel dalam satu kolom (paling lebar 960) di samping rel/sidebar pemilik.
 */
@Composable
internal fun KategoriSatuanScreen(
    state: KategoriSatuanUiState,
    actions: KategoriSatuanActions,
    modifier: Modifier = Modifier,
    sidebar: KategoriSatuanSidebarModel? = null,
    colors: DagaraColorTokens = rememberDagaraColors(),
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    BackHandler(enabled = state.searchOpen && state.form == null) { actions.onCloseSearch() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("kategori-satuan-screen"),
    ) {
        val layoutMode = resolveOwnerBerandaLayoutMode(maxWidth)
        val isTablet = layoutMode != OwnerBerandaLayoutMode.PHONE
        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet && sidebar != null) {
                val isRail = layoutMode == OwnerBerandaLayoutMode.TABLET_PORTRAIT || sidebar.isLandscapeCollapsed
                OwnerSidebarPanel(
                    userName = sidebar.userName,
                    role = sidebar.role,
                    storeName = sidebar.storeName,
                    activeItem = OwnerSidebarActiveItem.STOK,
                    isPrinterConfigured = sidebar.isPrinterConfigured,
                    colors = colors,
                    isPhone = false,
                    isRail = isRail,
                    showPrimaryTabs = true,
                    onToggleOrClose = sidebar.onToggleLandscapeCollapsed,
                    onSwitchTenant = sidebar.onSwitchTenant,
                    onSelectPrimaryTab = sidebar.onSelectPrimaryTab,
                    onSettingsClick = sidebar.onSettingsClick,
                    onLockScreenClick = sidebar.onLockScreenClick,
                    onProfileClick = sidebar.onProfileClick,
                    onLogoutClick = sidebar.onLogoutClick,
                    modifier = Modifier
                        .width(if (isRail) OwnerBerandaDimens.relTablet else OwnerBerandaDimens.sidebarTabletMendatar)
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_START)
                        .testTag(if (isRail) "owner-sidebar-rail" else "owner-sidebar-full"),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.garis),
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                val gutter = if (isTablet) KategoriSatuanDimens.tabletGutter(maxWidth) else KategoriSatuanDimens.phoneGutter
                KategoriSatuanMainArea(
                    state = state,
                    actions = actions,
                    isTablet = isTablet,
                    gutter = gutter,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    listState = listState,
                )
            }
        }
        KategoriSatuanOverlays(state = state, actions = actions, isTablet = isTablet, colors = colors)
    }
}

@Composable
private fun KategoriSatuanMainArea(
    state: KategoriSatuanUiState,
    actions: KategoriSatuanActions,
    isTablet: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    listState: LazyListState,
) {
    val active = state.active
    val loaded = active.status == KategoriSatuanLoadStatus.LOADED
    val isEmpty = loaded && active.items.isEmpty()
    val showAdd = active.status != KategoriSatuanLoadStatus.FAILED && !isEmpty
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    val isScrolled by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > shadowThresholdPx
        }
    }
    val searchIconFocus = remember { FocusRequester() }
    var wasSearchOpen by remember { mutableStateOf(state.searchOpen) }
    LaunchedEffect(state.searchOpen) {
        // X atau Esc mengembalikan fokus ke ikon cari.
        if (wasSearchOpen && !state.searchOpen) runCatching { searchIconFocus.requestFocus() }
        wasSearchOpen = state.searchOpen
    }
    // Keadaan kosong: kolom cari yang terbuka ikut ditutup.
    LaunchedEffect(state.searchOpen, isEmpty) {
        if (state.searchOpen && isEmpty) actions.onCloseSearch()
    }
    // Pindah tab mengganti isi di tempat dan menggulir ke atas.
    LaunchedEffect(state.activeTab) { listState.scrollToItem(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            KategoriSatuanHeader(
                model = KategoriSatuanHeaderModel(
                    isTablet = isTablet,
                    gutter = gutter,
                    activeTab = state.activeTab,
                    categoryCount = state.categories.total.takeIf { state.categories.status == KategoriSatuanLoadStatus.LOADED },
                    unitCount = state.units.total.takeIf { state.units.status == KategoriSatuanLoadStatus.LOADED },
                    searchOpen = state.searchOpen,
                    query = state.query,
                    showSearchIcon = loaded && !isEmpty,
                    showAddButton = showAdd,
                    isScrolled = isScrolled,
                    reduceMotion = reduceMotion,
                ),
                colors = colors,
                onBack = actions.onBack,
                onOpenSearch = actions.onOpenSearch,
                onCloseSearch = actions.onCloseSearch,
                onQueryChange = actions.onQueryChange,
                onSearchEscape = actions.onSearchEscape,
                onAdd = actions.onAdd,
                onSelectTab = actions.onSelectTab,
                searchIconFocusRequester = searchIconFocus,
                modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                KategoriSatuanBody(
                    state = state,
                    actions = actions,
                    isTablet = isTablet,
                    gutter = gutter,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    listState = listState,
                )
            }
        }
        if (!isTablet && showAdd) {
            ProdukAddProductFab(
                colors = colors,
                onClick = actions.onAdd,
                contentDescription = "Tambah ${state.activeTab.one}",
                testTag = "kategori-satuan-fab",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .syncButtonObstacle(SyncObstacleKind.FAB),
            )
        }
        ProfileToastBanner(
            toast = state.toast,
            onDismiss = actions.onConsumeToast,
            colors = colors,
            reduceMotion = reduceMotion,
            testTag = "kategori-satuan-toast",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = if (isTablet) 16.dp else 8.dp, start = 16.dp, end = 16.dp),
        )
    }
}

@Composable
private fun KategoriSatuanBody(
    state: KategoriSatuanUiState,
    actions: KategoriSatuanActions,
    isTablet: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    listState: LazyListState,
) {
    val active = state.active
    val tab = state.activeTab
    // Keadaan di tengah ruang isi (kosong, gagal muat): naik 16 lewat ruang bawah 32.
    val centered: (@Composable () -> Unit)? = when {
        active.status == KategoriSatuanLoadStatus.FAILED -> {
            {
                KategoriSatuanLoadFailedState(
                    tab = tab,
                    message = active.loadErrorMessage ?: KategoriSatuanErrorMapper.LOAD_GENERIC,
                    colors = colors,
                    onRetry = actions.onRetry,
                )
            }
        }
        active.status == KategoriSatuanLoadStatus.LOADED && active.items.isEmpty() -> {
            { KategoriSatuanEmptyState(tab = tab, colors = colors, onAdd = actions.onAdd) }
        }
        else -> null
    }
    if (centered != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(
                    start = gutter,
                    end = gutter,
                    top = if (isTablet) 24.dp else 16.dp,
                    bottom = if (isTablet) 48.dp else 16.dp,
                )
                .padding(bottom = 32.dp),
            contentAlignment = Alignment.Center,
        ) { centered() }
        return
    }

    val loading = active.status == KategoriSatuanLoadStatus.LOADING
    val visible = if (loading) emptyList() else state.visibleItems
    val searching = state.isSearching
    val highlight = state.highlight?.takeIf { it.tab == tab }
    val highlightFocus = remember { FocusRequester() }
    val showLabel = loading || !isTablet || searching
    val leading = (if (showLabel) 1 else 0) + (if (isTablet && !loading && visible.isNotEmpty()) 1 else 0)

    LaunchedEffect(highlight?.nonce) {
        val target = highlight ?: return@LaunchedEffect
        val index = visible.indexOfFirst { it.id == target.id }
        if (index < 0) return@LaunchedEffect
        val listIndex = index + leading
        val info = listState.layoutInfo
        val shown = info.visibleItemsInfo.any { it.index == listIndex && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        if (!shown) listState.scrollToItem(listIndex)
        runCatching { highlightFocus.requestFocus() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("kategori-satuan-list"),
        contentPadding = PaddingValues(
            start = gutter,
            end = gutter,
            top = if (isTablet) 24.dp else 16.dp,
            bottom = if (isTablet) KategoriSatuanDimens.tabletListBottom else KategoriSatuanDimens.phoneListBottom,
        ),
    ) {
        if (showLabel) {
            item(key = "label") {
                val total = active.items.size
                val (left, right) = when {
                    loading -> "Memuat ${tab.one}…" to null
                    searching -> "${visible.size} dari $total ${tab.one}" to null
                    else -> "Semua ${tab.one}" to "A–Z"
                }
                KategoriSatuanListLabel(left = left, right = right, colors = colors)
            }
        }
        when {
            loading -> items(count = 6, key = { "sk$it" }) { index ->
                KategoriSatuanSkeletonRow(
                    index = index,
                    isTablet = isTablet,
                    isFirst = index == 0,
                    isLast = index == 5,
                    reduceMotion = reduceMotion,
                    colors = colors,
                )
            }
            visible.isEmpty() -> item(key = "not-found") {
                KategoriSatuanNotFoundState(
                    tab = tab,
                    query = state.query,
                    colors = colors,
                    modifier = Modifier.padding(
                        top = if (isTablet) KategoriSatuanDimens.notFoundTopTablet else KategoriSatuanDimens.notFoundTopPhone,
                    ),
                )
            }
            else -> {
                // Kolom "Dipakai di" hanya bila server mengirim jumlah produk (server lama: tanpa kolom).
                val showUsage = kategoriSatuanHasUsage(active.items)
                if (isTablet) {
                    item(key = "thead-${tab.key}") {
                        KategoriSatuanTableHeader(tab = tab, showUsage = showUsage, colors = colors)
                    }
                }
                itemsIndexed(visible, key = { _, item -> item.id }) { index, item ->
                    val isHighlighted = highlight?.id == item.id
                    KategoriSatuanRow(
                        item = item,
                        query = state.query,
                        isTablet = isTablet,
                        showUsageColumn = showUsage,
                        isFirst = !isTablet && index == 0,
                        isLast = index == visible.lastIndex,
                        highlightNonce = if (isHighlighted) highlight?.nonce else null,
                        reduceMotion = reduceMotion,
                        colors = colors,
                        onClick = { actions.onEdit(item) },
                        onHighlightFinished = actions.onConsumeHighlight,
                        modifier = if (isHighlighted) Modifier.focusRequester(highlightFocus) else Modifier,
                    )
                }
            }
        }
    }
}

/**
 * Lembar tambah/ubah dan dialog hapus. Dialog menggantikan lembar selama tampil; Batal/Mengerti
 * membuka lembar lagi dengan fokus di tulisan Hapus.
 */
@Composable
private fun KategoriSatuanOverlays(
    state: KategoriSatuanUiState,
    actions: KategoriSatuanActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    val form = state.form
    val dialog = state.deleteDialog
    var reopenedFromDialog by remember { mutableStateOf(false) }
    LaunchedEffect(dialog != null, form != null) {
        if (dialog != null) reopenedFromDialog = true
        if (form == null) reopenedFromDialog = false
    }
    if (form != null && dialog == null) {
        KategoriSatuanFormSheet(
            form = form,
            isTablet = isTablet,
            colors = colors,
            focusDeleteOnOpen = reopenedFromDialog,
            onNameChange = actions.onNameChange,
            onSymbolChange = actions.onSymbolChange,
            onSubmit = actions.onSubmit,
            onDismiss = actions.onDismissForm,
            onRequestDelete = actions.onRequestDelete,
        )
    }
    if (dialog != null) {
        KategoriSatuanDeleteDialogView(
            dialog = dialog,
            colors = colors,
            onConfirm = actions.onConfirmDelete,
            onDismiss = actions.onDismissDeleteDialog,
        )
    }
}

@Preview(name = "HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun KategoriSatuanPhoneLightPreview() {
    KategoriSatuanScreen(state = sampleKategoriSatuanUiState(), actions = KategoriSatuanActions(), colors = LightDagaraColors)
}

@Preview(name = "HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun KategoriSatuanPhoneDarkPreview() {
    KategoriSatuanScreen(
        state = sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN),
        actions = KategoriSatuanActions(),
        colors = DarkDagaraColors,
    )
}

@Preview(name = "Tablet tegak terang", widthDp = 820, heightDp = 1180)
@Composable
internal fun KategoriSatuanTabletPortraitLightPreview() {
    KategoriSatuanScreen(
        state = sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN),
        actions = KategoriSatuanActions(),
        sidebar = KategoriSatuanSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = LightDagaraColors,
    )
}

@Preview(name = "Tablet mendatar gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun KategoriSatuanTabletLandscapeDarkPreview() {
    KategoriSatuanScreen(
        state = sampleKategoriSatuanUiState(),
        actions = KategoriSatuanActions(),
        sidebar = KategoriSatuanSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
