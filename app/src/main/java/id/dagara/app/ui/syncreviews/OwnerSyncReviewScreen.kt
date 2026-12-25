package id.dagara.app.ui.syncreviews

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.ActiveFilterChipsRow
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganTabBar
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.syncreviews.components.ReviewNotice
import id.dagara.app.ui.syncreviews.components.ReviewNoticeTone
import id.dagara.app.ui.syncreviews.components.ReviewOutlinedButton
import id.dagara.app.ui.syncreviews.components.SyncReviewDetailSheet
import id.dagara.app.ui.syncreviews.components.SyncReviewFilterSheet
import id.dagara.app.ui.syncreviews.components.SyncReviewRow
import id.dagara.app.ui.syncreviews.components.SyncReviewSheetActions
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate
import kotlinx.coroutines.delay

internal enum class SyncReviewTab(val status: String, val label: String) {
    PENDING("PENDING", "Menunggu"),
    ACCEPTED("ACCEPTED", "Diterima"),
    DISMISSED("DISMISSED", "Tidak dicatat"),
}

internal data class SyncReviewListActions(
    val onBack: () -> Unit = {},
    val onSelectStatus: (String) -> Unit = {},
    val onApplyFilter: (OwnerSyncReviewFilter) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenReview: (OwnerSyncReviewItem) -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

@Composable
internal fun OwnerSyncReviewScreen(
    state: OwnerSyncReviewUiState,
    actions: SyncReviewListActions,
    sheetActions: SyncReviewSheetActions,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var filterOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4 }
    }

    BackHandler(onBack = actions.onBack)
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(TOAST_MILLIS)
            actions.onMessageShown()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(colors.latar).testTag("owner-sync-review-screen")) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

        Column(Modifier.fillMaxSize()) {
            ReviewHeader(state, isTablet, gutter, isScrolled, reduceMotion, colors, actions, onOpenFilter = { filterOpen = true })
            RefreshableContent(
                isRefreshing = state.isLoading && state.reviews.isNotEmpty(),
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().testTag("sync-review-list"),
                    contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = if (isTablet) 48.dp else 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { reviewList(state, today, isTablet, gutter, reduceMotion, colors, actions) }
            }
        }
        state.message?.let {
            KeuanganToast(it, isTablet, colors, "sync-review-toast", Modifier.align(Alignment.TopCenter))
        }
        if (filterOpen) {
            SyncReviewFilterSheet(
                initial = state.filter,
                cashiers = state.availableCashiers,
                today = today,
                isTablet = isTablet,
                colors = colors,
                onDismiss = { filterOpen = false },
                onApply = {
                    filterOpen = false
                    actions.onApplyFilter(it)
                },
            )
        }
        state.detail?.let { SyncReviewDetailSheet(it, isTablet, colors, sheetActions) }
    }
}

@Composable
private fun ReviewHeader(
    state: OwnerSyncReviewUiState,
    isTablet: Boolean,
    gutter: Dp,
    isScrolled: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    actions: SyncReviewListActions,
    onOpenFilter: () -> Unit,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                    .padding(start = if (isTablet) gutter - 10.dp else 6.dp, end = if (isTablet) gutter else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HeaderIconButton(
                    icon = KeuanganIcons.ChevronLeft,
                    description = "Kembali",
                    tint = colors.teks,
                    colors = colors,
                    onClick = actions.onBack,
                    testTag = "sync-review-back",
                )
                Text(
                    "Perlu ditinjau",
                    style = keuanganTextStyle(
                        fontSize = if (isTablet) 20.sp else 17.sp,
                        lineHeight = if (isTablet) 28.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = if (isTablet) 4.dp else 0.dp).semantics { heading() },
                )
                HeaderIconButton(
                    icon = KeuanganIcons.Sliders,
                    description = if (state.filter.isActive) "Filter, ada filter aktif" else "Filter",
                    tint = colors.teks,
                    colors = colors,
                    showDot = state.filter.isActive,
                    onClick = onOpenFilter,
                    testTag = "sync-review-filter",
                )
            }
            KeuanganTabBar(
                tabs = SyncReviewTab.entries,
                activeTab = SyncReviewTab.entries.firstOrNull { it.status == state.selectedStatus } ?: SyncReviewTab.PENDING,
                labelOf = SyncReviewTab::label,
                keyOf = { it.status.lowercase() },
                testTagPrefix = "sync-review",
                isTablet = isTablet,
                gutter = gutter,
                reduceMotion = reduceMotion,
                colors = colors,
                onSelect = { actions.onSelectStatus(it.status) },
            )
        }
    }
}

private fun LazyListScope.reviewList(
    state: OwnerSyncReviewUiState,
    today: LocalDate,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    actions: SyncReviewListActions,
) {
    val chips = filterChips(state)
    if (chips.isNotEmpty()) {
        item(key = "chips") {
            ActiveFilterChipsRow(chips, gutter, colors) { actions.onApplyFilter(state.filter.without(it)) }
        }
    }
    val isPendingTab = state.selectedStatus == SyncReviewTab.PENDING.status
    if (state.reviews.isEmpty()) {
        item(key = "placeholder") {
            when {
                state.isLoading -> SkeletonCard(3, gutter, colors, reduceMotion)
                state.error != null -> EmptyStateBlock(
                    KeuanganIcons.Alert, "Data belum bisa dimuat", state.error, "Coba lagi", actions.onRefresh, colors, "sync-review-retry",
                )
                state.filter.isActive -> EmptyStateBlock(
                    KeuanganIcons.Sliders, "Tidak ada data yang cocok", "Coba ganti atau hapus filternya.", "Hapus filter",
                    { actions.onApplyFilter(OwnerSyncReviewFilter()) }, colors, "sync-review-clear-filter",
                )
                isPendingTab -> EmptyStateBlock(
                    KeuanganIcons.Check, "Tidak ada yang perlu ditinjau", "Data kasir yang butuh keputusanmu akan muncul di sini.",
                    null, null, colors,
                )
                else -> EmptyStateBlock(
                    KeuanganIcons.Inbox, "Belum ada data", "Data yang sudah kamu putuskan akan muncul di sini.", null, null, colors,
                )
            }
        }
        return
    }
    if (state.error != null) {
        item(key = "stale") {
            ReviewNotice(null, state.error, ReviewNoticeTone.WARNING, colors, "sync-review-stale", Modifier.padding(horizontal = gutter))
        }
    }
    item(key = "count") {
        Text(
            if (isPendingTab) "${state.total} data menunggu keputusanmu" else "${state.total} data",
            style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
            modifier = Modifier.padding(horizontal = gutter + 4.dp).testTag("sync-review-count"),
        )
    }
    item(key = "rows") {
        Box(Modifier.padding(horizontal = gutter)) {
            ListCard(colors) {
                state.reviews.forEachIndexed { index, review ->
                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    SyncReviewRow(review, today, isTablet, colors) { actions.onOpenReview(review) }
                }
            }
        }
    }
    if (state.page < state.totalPages) {
        item(key = "more") {
            Box(Modifier.padding(horizontal = gutter)) {
                ReviewOutlinedButton(
                    label = if (state.isLoadingMore) "Memuat…" else "Muat lebih banyak",
                    color = colors.teks,
                    enabled = !state.isLoadingMore,
                    colors = colors,
                    testTag = "sync-review-more",
                    onClick = actions.onLoadMore,
                )
            }
        }
    }
    item(key = "end") { Spacer(Modifier.height(1.dp)) }
}

private fun filterChips(state: OwnerSyncReviewUiState): List<Pair<String, String>> {
    val filter = state.filter
    val start = parseLocalDate(filter.startDate)
    val end = parseLocalDate(filter.endDate)
    return listOfNotNull(
        filter.kind.takeIf(String::isNotEmpty)?.let { "kind" to SyncReviewKind.of(it).label },
        filter.cashierId.takeIf(String::isNotEmpty)
            ?.let { id -> "cashier" to (state.availableCashiers.firstOrNull { it.id == id }?.name ?: "Kasir") },
        if (start == null || end == null) null
        else "date" to if (start == end) formatDateWithYear(start) else "${formatDateWithYear(start)}–${formatDateWithYear(end)}",
    )
}

private fun OwnerSyncReviewFilter.without(key: String): OwnerSyncReviewFilter = when (key) {
    "kind" -> copy(kind = "")
    "cashier" -> copy(cashierId = "")
    else -> copy(startDate = "", endDate = "")
}

private const val TOAST_MILLIS = 2600L

@Preview(name = "Perlu ditinjau HP terang", widthDp = 360, heightDp = 800)
@Composable
private fun SyncReviewPhonePreview() {
    OwnerSyncReviewScreen(sampleSyncReviewList(), SyncReviewListActions(), SyncReviewSheetActions(), colors = LightDagaraColors)
}

@Preview(name = "Perlu ditinjau tablet gelap", widthDp = 1024, heightDp = 768)
@Composable
private fun SyncReviewTabletPreview() {
    OwnerSyncReviewScreen(sampleSyncReviewList(), SyncReviewListActions(), SyncReviewSheetActions(), colors = DarkDagaraColors)
}
