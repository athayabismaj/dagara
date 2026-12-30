package id.dagara.app.ui.transaksi.riwayat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.ActiveFilterChipsRow
import id.dagara.app.ui.keuangan.shared.DayGroupStickyHeader
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.dateIn
import id.dagara.app.ui.keuangan.shared.formatDayHeading
import id.dagara.app.ui.offline.LocalPendingTransactionsCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.TransaksiStatusDisplay
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.SalesHistoryFilterSheet
import id.dagara.app.ui.transaksi.components.TransaksiPeriodeSheet
import id.dagara.app.ui.transaksi.components.TransaksiSaleRow
import id.dagara.app.ui.transaksi.formatDailyHeaderTrailing
import id.dagara.app.ui.transaksi.formatPeriodButtonLabel
import id.dagara.app.ui.transaksi.resolveSaleStatusDisplay
import id.dagara.app.ui.transaksi.toStatusDisplay
import java.time.LocalDate

/** Tambahan halaman kasir pada layar yang dipakai bersama pemilik. */
@Immutable
internal class KasirRiwayatExtras(
    val phoneRows: Map<String, PhoneSaleState> = emptyMap(),
    /** Pengganti nama periode, misalnya saat mencari di semua tanggal. */
    val periodLabel: String? = null,
    val emptySearchMessage: String? = null,
    val notices: (@Composable () -> Unit)? = null,
)

private fun KasirRiwayatExtras?.statusOf(sale: CashTransaction, colors: DagaraColorTokens): TransaksiStatusDisplay =
    this?.phoneRows?.get(sale.id)?.toStatusDisplay(colors) ?: resolveSaleStatusDisplay(sale.status, colors)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RiwayatPenjualanScreen(
    state: RiwayatPenjualanUiState,
    canViewReviewFlags: Boolean,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onApplyPeriod: (KeuanganPeriodPreset, LocalDate, LocalDate) -> Unit,
    onSeeAllDates: () -> Unit,
    onApplyFilter: (SalesHistoryFilterDraft) -> Unit,
    onRemoveFilterChip: (String) -> Unit,
    onResetFilters: () -> Unit,
    onFilterDraftChanged: (SalesHistoryFilterDraft) -> Unit,
    onFilterSheetDismissed: () -> Unit = {},
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onRefresh: (() -> Unit)?,
    onDismissError: () -> Unit,
    onSaleClick: (String) -> Unit,
    onSyncLocalClick: ((Long) -> Unit)? = null,
    onSyncAllLocalClick: (() -> Unit)? = null,
    onQuotationsClick: (() -> Unit)? = null,
    autoFocusSearch: Boolean = true,
    /** Khusus kasir: nota yang masih di HP dan keterangannya. */
    kasir: KasirRiwayatExtras? = null,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showPeriodeSheet by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    // Muat bertahap otomatis saat mendekati ~240dp (≤ 3 baris tersisa) dari bawah.
    val shouldLoadMore by remember(state.hasMore, state.isLoading, state.isLoadingMore, state.loadMoreError) {
        derivedStateOf {
            if (!state.hasMore || state.isLoading || state.isLoadingMore || state.loadMoreError != null) {
                false
            } else {
                val info = listState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
                val totalItems = info.totalItemsCount
                totalItems > 0 && lastVisible >= totalItems - 4
            }
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadNextPage()
    }

    BackHandler(enabled = isSearchExpanded) {
        isSearchExpanded = false
        if (state.query.isNotEmpty()) onSearchQueryChange("")
    }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    val activeChips = remember(state.filter) { state.filter.activeChips() }
    val groupByDay = state.filter.sort == SalesHistorySort.TERBARU
    val zone = LocalBusinessZone.current
    val groupedByDay = remember(state.items, groupByDay, zone) {
        if (!groupByDay) emptyList()
        else {
            val result = mutableListOf<Pair<LocalDate?, MutableList<CashTransaction>>>()
            state.items.forEach { tx ->
                val day = dateIn(zone, tx.createdAt)
                val last = result.lastOrNull()
                if (last != null && last.first == day) {
                    last.second.add(tx)
                } else {
                    result.add(day to mutableListOf(tx))
                }
            }
            result
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("riwayat-penjualan-screen"),
    ) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) 32.dp else 16.dp
        val periodLabel = kasir?.periodLabel ?: formatPeriodButtonLabel(state.period, state.customStart, state.customEnd, state.today)

        Column(modifier = Modifier.fillMaxSize()) {
            RiwayatTopHeader(
                title = "Riwayat penjualan",
                searchPlaceholder = "Cari pelanggan atau nomor struk",
                isTablet = isTablet,
                isScrolled = isScrolled,
                showBackButton = showBackButton,
                isSearchExpanded = isSearchExpanded,
                searchQuery = state.query,
                hasActiveFilterDot = state.filter.hasActiveNonPeriodFilter,
                colors = colors,
                testTagPrefix = "riwayat-penjualan",
                onBack = onBack,
                onOpenSearch = { isSearchExpanded = true },
                onSearchQueryChange = onSearchQueryChange,
                onCloseSearch = {
                    isSearchExpanded = false
                    if (state.query.isNotEmpty()) onSearchQueryChange("")
                },
                onOpenFilter = { showFilterSheet = true },
                extraTrailingIcon = onQuotationsClick?.let { Icons.Outlined.Description },
                extraTrailingDescription = onQuotationsClick?.let { "Penawaran (RAB)" },
                onExtraTrailingClick = onQuotationsClick,
                extraTrailingTestTag = "cashier-history-quotations",
                autoFocusSearch = autoFocusSearch,
            )

            val listContent: @Composable () -> Unit = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = 32.dp),
                        modifier = Modifier.widthIn(max = 944.dp).fillMaxSize(),
                    ) {
                        if (!state.offlineDataLabel.isNullOrBlank()) {
                            item(key = "offline-label") {
                                Text(
                                    text = state.offlineDataLabel,
                                    style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                                    modifier = Modifier
                                        .padding(horizontal = gutter + 4.dp, vertical = 4.dp)
                                        .testTag("sales-history-offline-label"),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        if (state.localPendingTransactions.isNotEmpty()) {
                            item(key = "pending-local") {
                                Box(modifier = Modifier.padding(horizontal = gutter, vertical = 4.dp)) {
                                    LocalPendingTransactionsCard(
                                        transactions = state.localPendingTransactions,
                                        message = state.localSyncMessage,
                                        messageIsSuccess = state.localSyncSucceeded,
                                        bulkProgressMessage = state.bulkSyncProgressMessage,
                                        isBulkSyncing = state.isBulkSyncing,
                                        onSyncClick = onSyncLocalClick,
                                        onSyncAllClick = onSyncAllLocalClick,
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        if (activeChips.isNotEmpty()) {
                            item(key = "active-chips") {
                                ActiveFilterChipsRow(
                                    chips = activeChips,
                                    gutter = gutter,
                                    colors = colors,
                                    onRemove = onRemoveFilterChip,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        item(key = "summary") {
                            RiwayatSummarySection(
                                title = "Total penjualan",
                                periodLabel = periodLabel,
                                unitLabel = "transaksi",
                                summary = state.summary,
                                totalCountFallback = state.totalCount,
                                isOffline = state.isOfflineData,
                                isLoading = state.isLoading,
                                gutter = gutter,
                                colors = colors,
                                testTagPrefix = "riwayat-penjualan",
                                onPeriodClick = { showPeriodeSheet = true },
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        if (kasir?.notices != null) {
                            item(key = "kasir-notices") {
                                Box(modifier = Modifier.padding(horizontal = gutter)) { kasir.notices.invoke() }
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        when {
                            state.isLoading -> item(key = "loading") {
                                SkeletonCard(count = 5, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                            }
                            // Belum tentu kosong: daftarnya gagal dimuat.
                            kasir != null && state.items.isEmpty() && state.error != null -> Unit
                            state.items.isEmpty() -> item(key = "empty") {
                                val hasFilterOrSearch = state.filter.hasActiveNonPeriodFilter || state.query.isNotBlank()
                                when {
                                    hasFilterOrSearch && state.query.isNotBlank() -> EmptyStateBlock(
                                        icon = Icons.Outlined.Search,
                                        title = "Tidak ada hasil untuk \"${state.query.trim()}\"",
                                        message = kasir?.emptySearchMessage ?: "Periksa ejaannya atau cari dengan kata lain.",
                                        actionLabel = "Hapus filter",
                                        onAction = onResetFilters,
                                        colors = colors,
                                        actionTestTag = "riwayat-penjualan-empty-reset",
                                    )
                                    hasFilterOrSearch -> EmptyStateBlock(
                                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        title = "Tidak ada transaksi yang cocok",
                                        message = "Coba ganti atau hapus filternya.",
                                        actionLabel = "Hapus filter",
                                        onAction = onResetFilters,
                                        colors = colors,
                                        actionTestTag = "riwayat-penjualan-empty-reset",
                                    )
                                    state.period != KeuanganPeriodPreset.SEMUA -> EmptyStateBlock(
                                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        title = "Belum ada penjualan di periode ini",
                                        message = "Ganti periode di atas, atau lihat semua riwayat.",
                                        actionLabel = "Lihat semua",
                                        onAction = onSeeAllDates,
                                        colors = colors,
                                        actionTestTag = "riwayat-penjualan-empty-all",
                                    )
                                    else -> EmptyStateBlock(
                                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        title = "Belum ada penjualan",
                                        message = "Struk muncul di sini setelah kasir mencatat transaksi.",
                                        actionLabel = null,
                                        onAction = null,
                                        colors = colors,
                                    )
                                }
                            }
                            groupByDay -> {
                                groupedByDay.forEachIndexed { groupIdx, (day, rows) ->
                                    val dateKey = day?.toString() ?: "unknown-$groupIdx"
                                    val headerLabel = day?.let { formatDayHeading(it, state.today) } ?: "Tanggal tidak diketahui"
                                    val trailing = formatDailyHeaderTrailing(
                                        dailyTotal = day?.toString()?.let { state.dailyTotals[it] },
                                        unit = "transaksi",
                                        isOffline = state.isOfflineData,
                                    )
                                    stickyHeader(key = "day-$dateKey") {
                                        DayGroupStickyHeader(
                                            label = headerLabel,
                                            trailing = trailing,
                                            gutter = gutter,
                                            colors = colors,
                                        )
                                    }
                                    item(key = "rows-$dateKey") {
                                        Column(modifier = Modifier.padding(horizontal = gutter)) {
                                            ListCard(colors = colors) {
                                                rows.forEachIndexed { idx, tx ->
                                                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                                    TransaksiSaleRow(
                                                        transaction = tx,
                                                        today = state.today,
                                                        showDateTile = false,
                                                        isTablet = isTablet,
                                                        colors = colors,
                                                        onClick = { onSaleClick(tx.id) },
                                                        status = kasir.statusOf(tx, colors),
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(12.dp))
                                        }
                                    }
                                }
                            }
                            else -> item(key = "flat-list") {
                                Box(modifier = Modifier.padding(horizontal = gutter)) {
                                    ListCard(colors = colors) {
                                        state.items.forEachIndexed { idx, tx ->
                                            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                            TransaksiSaleRow(
                                                transaction = tx,
                                                today = state.today,
                                                showDateTile = true,
                                                isTablet = isTablet,
                                                colors = colors,
                                                onClick = { onSaleClick(tx.id) },
                                                status = kasir.statusOf(tx, colors),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!state.isLoading && state.items.isNotEmpty()) {
                            item(key = "footer") {
                                RiwayatLoadMoreFooter(
                                    isLoadingMore = state.isLoadingMore,
                                    loadMoreError = state.loadMoreError,
                                    hasMore = state.hasMore,
                                    loadedCount = state.items.size,
                                    unitLabel = "transaksi",
                                    gutter = gutter,
                                    reduceMotion = reduceMotion,
                                    colors = colors,
                                    onRetry = onRetryLoadMore,
                                )
                            }
                        }
                    }
                }
            }

            if (onRefresh != null) {
                RefreshableContent(
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { listContent() }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) { listContent() }
            }
        }

        AppAlert(
            type = AlertType.Error,
            title = "Gagal memuat riwayat",
            message = state.error.orEmpty(),
            actionLabel = "Coba lagi",
            isRetrying = state.isLoading,
            onAction = { onRefresh?.invoke() },
            onDismiss = onDismissError,
            visible = !state.error.isNullOrBlank(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
        )

        if (showPeriodeSheet) {
            TransaksiPeriodeSheet(
                isTablet = isTablet,
                initialPeriod = state.period,
                initialStart = state.customStart,
                initialEnd = state.customEnd,
                today = state.today,
                colors = colors,
                onDismiss = { showPeriodeSheet = false },
                onApply = { preset, start, end ->
                    showPeriodeSheet = false
                    onApplyPeriod(preset, start, end)
                },
            )
        }

        if (showFilterSheet) {
            SalesHistoryFilterSheet(
                isTablet = isTablet,
                initialDraft = state.filter,
                canViewReviewFlags = canViewReviewFlags,
                previewState = if (state.isOfflineData) FilterPreviewState.Unavailable else state.previewState,
                colors = colors,
                onDraftChanged = onFilterDraftChanged,
                onDismiss = {
                    showFilterSheet = false
                    onFilterSheetDismissed()
                },
                onApply = { draft ->
                    showFilterSheet = false
                    onApplyFilter(draft)
                },
                showShiftFilter = kasir != null,
            )
        }
    }
}
