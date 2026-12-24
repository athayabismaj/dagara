package id.dagara.app.ui.produk.mutasi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.OutletChoiceButton
import id.dagara.app.ui.produk.shared.PagedListEffects
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.ProdukToast
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.components.TransaksiPeriodeSheet
import id.dagara.app.ui.transaksi.riwayat.RiwayatLoadMoreFooter
import java.time.LocalDate

internal data class MutasiStokActions(
    val onBack: () -> Unit = {},
    val onAdjustStock: () -> Unit = {},
    val onSelectOutlet: (String) -> Unit = {},
    val onSelectPeriod: (KeuanganPeriodPreset, LocalDate, LocalDate) -> Unit = { _, _, _ -> },
    val onShowAllPeriods: () -> Unit = {},
    val onLoadNextPage: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissError: () -> Unit = {},
)

@Composable
internal fun MutasiStokScreen(
    state: MutasiStokUiState,
    actions: MutasiStokActions,
    modifier: Modifier = Modifier,
    outlets: List<OutletSummary> = emptyList(),
    sidebar: ProdukSidebarModel? = null,
    toast: ProfileToastState? = null,
    onConsumeToast: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var picksPeriod by rememberSaveable { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<String?>(null) }
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    ProdukPageShell(sidebar = sidebar, colors = colors, modifier = modifier.testTag("mutasi-stok-screen")) { isTablet ->
        Column(modifier = Modifier.fillMaxSize()) {
            ProdukBackHeader("Mutasi stok", isTablet, isScrolled, colors, actions.onBack)
            RefreshableContent(
                isRefreshing = state.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                MutasiList(
                    state = state,
                    actions = actions,
                    outlets = outlets,
                    isTablet = isTablet,
                    listState = listState,
                    reduceMotion = reduceMotion,
                    colors = colors,
                    onPickPeriod = { picksPeriod = true },
                    onOpenMutation = { openedId = it },
                )
            }
            if (state.card != null) AdjustBar(isTablet, colors, actions.onAdjustStock)
        }
        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat mutasi",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.isRefreshing,
            onAction = actions.onRefresh,
            onDismiss = actions.onDismissError,
            visible = state.error != null && state.mutations.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        )
        ProdukToast(toast, isTablet, reduceMotion, colors, "mutasi-stok-pesan", onConsumeToast)
        if (picksPeriod) {
            TransaksiPeriodeSheet(
                isTablet = isTablet,
                initialPeriod = state.period.preset,
                initialStart = state.period.customStart,
                initialEnd = state.period.customEnd,
                today = state.today,
                colors = colors,
                onDismiss = { picksPeriod = false },
                onApply = { preset, start, end ->
                    picksPeriod = false
                    actions.onSelectPeriod(preset, start, end)
                },
            )
        }
        state.mutations.firstOrNull { it.id == openedId }?.let { mutation ->
            MutationDetailSheet(mutation, state.unitName, state.zone, isTablet, colors, onDismiss = { openedId = null })
        }
    }
}

@Composable
private fun MutasiList(
    state: MutasiStokUiState,
    actions: MutasiStokActions,
    outlets: List<OutletSummary>,
    isTablet: Boolean,
    listState: LazyListState,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onPickPeriod: () -> Unit,
    onOpenMutation: (String) -> Unit,
) {
    val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
    val gap = if (isTablet) 28.dp else 24.dp
    PagedListEffects(
        listState = listState,
        contentToken = state.contentToken,
        loadedCount = state.mutations.size,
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
                bottom = if (isTablet) 48.dp else 32.dp,
            ),
            modifier = Modifier
                .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                .fillMaxSize()
                .testTag("mutasi-stok-list"),
        ) {
            if (state.note != null) {
                item(key = "note", contentType = "note") {
                    Text(
                        text = state.note,
                        style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp).testTag("mutasi-stok-keterangan"),
                    )
                }
            }
            if (state.card != null) {
                item(key = "head", contentType = "head") {
                    MutasiProductHead(state, state.card, colors)
                }
            }
            if (outlets.size > 1) {
                item(key = "outlet", contentType = "outlet") {
                    Box(modifier = Modifier.padding(top = if (state.card != null) 8.dp else 0.dp)) {
                        OutletChoiceButton(
                            outlets, state.effectiveOutletId, isTablet, "mutasi-stok", colors, actions.onSelectOutlet,
                        )
                    }
                }
            }
            if (state.card != null) {
                item(key = "stock", contentType = "stock") {
                    StockNowCard(
                        state = state,
                        card = state.card,
                        isTablet = isTablet,
                        colors = colors,
                        modifier = Modifier.padding(top = if (outlets.size > 1) 4.dp else gap),
                    )
                }
                item(key = "summary", contentType = "summary") {
                    Column(modifier = Modifier.padding(top = gap, bottom = 16.dp)) {
                        MutationSummary(state, colors, onPickPeriod)
                        LedgerCheckLine(state, colors)
                    }
                }
            }
            when {
                state.isLoading -> item(key = "loading", contentType = "loading") {
                    Box(modifier = Modifier.testTag("mutasi-stok-kerangka")) {
                        SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                    }
                }
                state.mutations.isEmpty() -> emptyContent(state, actions, colors)
                else -> mutationRows(state, actions, isTablet, reduceMotion, colors, onOpenMutation)
            }
        }
    }
}

private fun LazyListScope.mutationRows(
    state: MutasiStokUiState,
    actions: MutasiStokActions,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onOpen: (String) -> Unit,
) {
    itemsIndexed(state.mutations, key = { _, item -> item.id }, contentType = { _, _ -> "mutation" }) { index, item ->
        MutationRow(
            mutation = item,
            state = state,
            isFirst = index == 0,
            isLast = index == state.mutations.lastIndex,
            isTablet = isTablet,
            colors = colors,
            onClick = { onOpen(item.id) },
        )
    }
    item(key = "footer", contentType = "footer") {
        RiwayatLoadMoreFooter(
            isLoadingMore = state.isLoadingMore,
            loadMoreError = state.loadMoreError,
            hasMore = state.hasMore,
            loadedCount = state.mutations.size,
            unitLabel = "catatan",
            gutter = 0.dp,
            reduceMotion = reduceMotion,
            colors = colors,
            onRetry = actions.onLoadNextPage,
        )
    }
}

private fun LazyListScope.emptyContent(
    state: MutasiStokUiState,
    actions: MutasiStokActions,
    colors: DagaraColorTokens,
) = item(key = "empty", contentType = "empty") {
    val isAllPeriods = state.period.preset == KeuanganPeriodPreset.SEMUA
    when {
        state.error != null -> EmptyStateBlock(
            icon = ProdukIcons.Package,
            title = "Mutasi belum bisa dimuat",
            message = state.error,
            actionLabel = "Coba lagi",
            onAction = actions.onRetry,
            colors = colors,
            actionTestTag = "mutasi-stok-coba-lagi",
        )
        isAllPeriods -> EmptyStateBlock(
            icon = ProdukIcons.Clipboard,
            title = "Belum ada mutasi",
            message = "Penjualan, barang masuk, dan opname barang ini akan tercatat di sini.",
            actionLabel = null,
            onAction = null,
            colors = colors,
        )
        else -> EmptyStateBlock(
            icon = ProdukIcons.Clipboard,
            title = "Belum ada mutasi pada periode ini",
            message = "Pilih periode lain atau lihat semua catatannya.",
            actionLabel = "Lihat semua",
            onAction = actions.onShowAllPeriods,
            colors = colors,
            actionTestTag = "mutasi-stok-lihat-semua",
        )
    }
}

@Composable
private fun AdjustBar(isTablet: Boolean, colors: DagaraColorTokens, onClick: () -> Unit) {
    val side = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.permukaan)
            .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        PrimarySheetButton(
            label = "Sesuaikan stok",
            enabled = true,
            colors = colors,
            onClick = onClick,
            testTag = "mutasi-stok-sesuaikan",
            icon = ProdukIcons.PlusMinus,
            height = 52.dp,
            cornerRadius = 12.dp,
            isPageAction = true,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(
                    start = side,
                    end = side,
                    top = if (isTablet) 14.dp else 12.dp,
                    bottom = if (isTablet) 20.dp else 12.dp,
                )
                .widthIn(max = ProdukDimens.lebarIsiMaks),
        )
    }
}

@Preview(name = "Mutasi stok - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun MutasiStokPhonePreview() {
    MutasiStokScreen(sampleMutasiStokState(), MutasiStokActions(), colors = LightDagaraColors)
}

@Preview(name = "Mutasi stok - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun MutasiStokTabletPreview() {
    MutasiStokScreen(
        state = sampleMutasiStokState(),
        actions = MutasiStokActions(),
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
