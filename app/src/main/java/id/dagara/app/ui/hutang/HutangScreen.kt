package id.dagara.app.ui.hutang

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.ActiveFilterChipsRow
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.KeuanganSearchRow
import id.dagara.app.ui.keuangan.shared.KeuanganSpeedDialFab
import id.dagara.app.ui.keuangan.shared.KeuanganSpeedDialOption
import id.dagara.app.ui.keuangan.shared.KeuanganTabBar
import id.dagara.app.ui.keuangan.shared.KeuanganTabletHeaderActions
import id.dagara.app.ui.keuangan.shared.KeuanganTabletMoreItem
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.hutang.batal.HutangCancelPaymentDialog
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheet
import id.dagara.app.ui.keuangan.shared.TagihanPartyRow
import id.dagara.app.ui.keuangan.shared.TagihanPaymentDetailSheet
import id.dagara.app.ui.keuangan.shared.TagihanPaymentFilterSheet
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentRow
import id.dagara.app.ui.keuangan.shared.TagihanPaymentStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanPersonOption
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatPeriodChipLabel
import id.dagara.app.ui.keuangan.shared.uncertainCancellationNotices
import id.dagara.app.ui.keuangan.shared.uncertainPaymentNotices
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.RegisterShellSyncLayer
import id.dagara.app.ui.statussinkron.SyncButtonLayer
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.delay

@Composable
internal fun HutangScreen(
    state: HutangUiState,
    onBack: () -> Unit,
    onSelectTab: (HutangTab) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onApplyTagihanFilter: (HutangTagihanFilterState) -> Unit,
    onRemoveTagihanChip: (String) -> Unit,
    onResetTagihanFilter: () -> Unit,
    onApplyPaymentFilter: (HutangPaymentFilterState) -> Unit,
    onRemovePaymentChip: (String) -> Unit,
    onResetPaymentFilter: () -> Unit,
    onShowAllPaymentDates: () -> Unit,
    onRetryAging: () -> Unit,
    onRetryTagihan: () -> Unit,
    onSupplierClick: (SupplierPayableSummary) -> Unit,
    onPaymentClick: (SupplierPaymentEntry) -> Unit,
    onClosePaymentDetail: () -> Unit,
    onRequestCancelPayment: (SupplierPaymentEntry) -> Unit,
    onDismissCancelDialog: () -> Unit,
    onConfirmCancelPayment: (String) -> Unit,
    onPrintPaymentReceipt: (SupplierPaymentEntry) -> Unit,
    onRecordBillClick: () -> Unit,
    onAdjustmentClick: () -> Unit,
    onDismissFeedback: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    onOpenPayment: (partyId: String) -> Unit = {},
    onOpenUncertainCancellation: (paymentId: String) -> Unit = {},
    onCheckCancelAgain: () -> Unit = {},
    initialFabExpanded: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
    autoFocusSearch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }

    var filterOpen by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(initialFabExpanded) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val tagihanListState = rememberLazyListState()
    val paymentListState = rememberLazyListState()
    val activeListState = if (state.activeTab == HutangTab.TAGIHAN) tagihanListState else paymentListState
    val isScrolled by remember {
        derivedStateOf { activeListState.firstVisibleItemIndex > 0 || activeListState.firstVisibleItemScrollOffset > 4 }
    }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    LaunchedEffect(state.feedbackMessage) {
        if (!state.feedbackMessage.isNullOrBlank()) {
            delay(2600L)
            onDismissFeedback()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("hutang-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                HutangHeader(
                    state = state,
                    isTablet = isTablet,
                    gutter = gutter,
                    isScrolled = isScrolled,
                    reduceMotion = reduceMotion,
                    moreMenuExpanded = moreMenuExpanded,
                    autoFocusSearch = autoFocusSearch,
                    colors = colors,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onQueryChange = onQueryChange,
                    onOpenFilter = { filterOpen = true },
                    onSelectTab = {
                        fabExpanded = false
                        onSelectTab(it)
                    },
                    onRecordBillClick = onRecordBillClick,
                    onToggleMoreMenu = { moreMenuExpanded = !moreMenuExpanded },
                    onDismissMoreMenu = { moreMenuExpanded = false },
                    onAdjustmentClick = onAdjustmentClick,
                )
            }

            var dragAccum by remember { mutableFloatStateOf(0f) }
            val bodyModifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(
                    if (!isTablet) {
                        Modifier.pointerInput(state.activeTab) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                onDragEnd = {
                                    if (dragAccum < -120f && state.activeTab == HutangTab.TAGIHAN) {
                                        onSelectTab(HutangTab.PEMBAYARAN)
                                    } else if (dragAccum > 120f && state.activeTab == HutangTab.PEMBAYARAN) {
                                        onSelectTab(HutangTab.TAGIHAN)
                                    }
                                    dragAccum = 0f
                                },
                            )
                        }
                    } else Modifier
                )

            Box(modifier = bodyModifier) {
                val content: @Composable () -> Unit = {
                    if (state.activeTab == HutangTab.TAGIHAN) {
                        HutangTagihanContent(
                            onOpenPayment = onOpenPayment,
                            onOpenUncertainCancellation = onOpenUncertainCancellation,
                            state = state,
                            gutter = gutter,
                            isTablet = isTablet,
                            bottomInset = if (isTablet) 48.dp else 112.dp,
                            listState = tagihanListState,
                            colors = colors,
                            reduceMotion = reduceMotion,
                            onRemoveChip = onRemoveTagihanChip,
                            onResetFilter = onResetTagihanFilter,
                            onRetryAging = onRetryAging,
                            onRetryTagihan = onRetryTagihan,
                            onSupplierClick = onSupplierClick,
                        )
                    } else {
                        HutangPembayaranContent(
                            onOpenPayment = onOpenPayment,
                            onOpenUncertainCancellation = onOpenUncertainCancellation,
                            state = state,
                            gutter = gutter,
                            isTablet = isTablet,
                            bottomInset = if (isTablet) 48.dp else 112.dp,
                            listState = paymentListState,
                            colors = colors,
                            reduceMotion = reduceMotion,
                            onRemoveChip = onRemovePaymentChip,
                            onResetFilter = onResetPaymentFilter,
                            onRetry = onRefresh ?: onResetPaymentFilter,
                            onShowAllDates = onShowAllPaymentDates,
                            onPaymentClick = onPaymentClick,
                        )
                    }
                }

                if (onRefresh != null) {
                    val refreshing = if (state.activeTab == HutangTab.TAGIHAN) {
                        state.tagihanLoading && state.suppliers.isNotEmpty()
                    } else {
                        state.paymentsLoading && state.allPeriodPayments.isNotEmpty()
                    }
                    RefreshableContent(
                        isRefreshing = refreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) { content() }
                } else {
                    content()
                }
            }
        }

        // FAB HP: speed dial 2 opsi ("Catat tagihan" + "Penyesuaian") mengikuti pola Piutang
        if (!isTablet && state.capabilities.canManagePayables) {
            KeuanganSpeedDialFab(
                options = listOf(
                    KeuanganSpeedDialOption(
                        label = "Penyesuaian",
                        icon = KeuanganIcons.Sliders,
                        testTag = "hutang-fab-adjustment",
                        onClick = {
                            fabExpanded = false
                            onAdjustmentClick()
                        },
                    ),
                    KeuanganSpeedDialOption(
                        label = "Catat tagihan",
                        icon = KeuanganIcons.Plus,
                        testTag = "hutang-fab-record-bill",
                        onClick = {
                            fabExpanded = false
                            onRecordBillClick()
                        },
                    ),
                ),
                singleActionIcon = KeuanganIcons.Plus,
                fabContentDescription = "Tambah: catat tagihan, penyesuaian",
                expanded = fabExpanded,
                bottomPadding = 42.dp,
                reduceMotion = reduceMotion,
                colors = colors,
                fabTestTag = "hutang-fab",
                scrimTestTag = "hutang-fab-scrim",
                onToggle = { fabExpanded = !fabExpanded },
                onSingleAction = onRecordBillClick,
            )
        }

        if (!state.feedbackMessage.isNullOrBlank()) {
            KeuanganToast(
                message = state.feedbackMessage,
                isTablet = isTablet,
                colors = colors,
                testTag = "hutang-toast",
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        LocalSyncButtonController.current?.let { syncController ->
            RegisterShellSyncLayer(syncController)
            SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
        }

        if (filterOpen) {
            if (state.activeTab == HutangTab.TAGIHAN) {
                TagihanFilterSheet(
                    title = "Filter hutang",
                    partyUnit = "supplier",
                    sheetTestTag = "hutang-filter-sheet",
                    isTablet = isTablet,
                    initialStatus = state.tagihanFilter.status,
                    initialDue = state.tagihanFilter.due,
                    initialSort = state.tagihanFilter.sort,
                    countFor = { status, due ->
                        filterTagihanSuppliers(
                            suppliers = state.suppliers,
                            filter = HutangTagihanFilterState(
                                status = status,
                                due = due,
                                sort = state.tagihanFilter.sort,
                            ),
                            query = "",
                            today = state.today,
                        ).size
                    },
                    colors = colors,
                    onDismiss = { filterOpen = false },
                    onApply = { status, due, sort ->
                        filterOpen = false
                        onApplyTagihanFilter(HutangTagihanFilterState(status = status, due = due, sort = sort))
                    },
                )
            } else {
                val effectiveActors = remember(state.actors, state.allPeriodPayments) {
                    val byId = LinkedHashMap<String, TagihanPersonOption>()
                    state.actors.forEach { byId[it.userId] = it }
                    state.allPeriodPayments.forEach { p ->
                        if (p.createdBy.isNotBlank() && !byId.containsKey(p.createdBy)) {
                            byId[p.createdBy] = TagihanPersonOption(
                                userId = p.createdBy,
                                name = p.createdByName.ifBlank { p.createdBy.take(8) },
                                isActive = true,
                            )
                        }
                    }
                    byId.values.sortedBy { it.name.lowercase() }
                }
                val pf = state.paymentFilter
                TagihanPaymentFilterSheet(
                    actorSectionTitle = "Dibayar oleh",
                    sheetTestTag = "hutang-payment-filter-sheet",
                    isTablet = isTablet,
                    today = state.today,
                    initialPeriod = pf.period,
                    initialStartDate = pf.startDate,
                    initialEndDate = pf.endDate,
                    initialMethod = pf.method,
                    initialStatus = pf.status,
                    initialActorId = pf.actorUserId,
                    initialActorName = pf.actorName,
                    initialSort = pf.sort,
                    paymentsFullyLoaded = state.paymentsFullyLoaded,
                    actorOptions = effectiveActors,
                    countFor = { method, status, actorId ->
                        filterSupplierPayments(
                            payments = state.allPeriodPayments,
                            filter = pf.copy(method = method, status = status, actorUserId = actorId),
                            query = "",
                        ).size
                    },
                    actorCountsFor = { method, status ->
                        filterSupplierPayments(
                            payments = state.allPeriodPayments,
                            filter = pf.copy(method = method, status = status, actorUserId = null),
                            query = "",
                        ).groupingBy { it.createdBy }.eachCount()
                    },
                    colors = colors,
                    onDismiss = { filterOpen = false },
                    onApply = { period, startDate, endDate, method, status, actorId, actorName, sort ->
                        filterOpen = false
                        onApplyPaymentFilter(
                            HutangPaymentFilterState(
                                period = period,
                                startDate = startDate,
                                endDate = endDate,
                                method = method,
                                status = status,
                                actorUserId = actorId,
                                actorName = actorName,
                                sort = sort,
                            )
                        )
                    },
                )
            }
        }

        val cancel = state.cancel
        val selectedPayment = state.selectedPayment
        if (cancel != null) {
            HutangCancelPaymentDialog(cancel, colors, onDismissCancelDialog, onConfirmCancelPayment, onCheckCancelAgain)
        } else if (selectedPayment != null) {
            TagihanPaymentDetailSheet(
                model = selectedPayment.toPaymentDetailModel(),
                isPaidFull = supplierPaymentIsPaidFull(selectedPayment),
                today = state.today,
                isTablet = isTablet,
                canCancel = state.capabilities.canManagePayables,
                colors = colors,
                testTagPrefix = "hutang",
                onDismiss = onClosePaymentDetail,
                onRequestCancel = { onRequestCancelPayment(selectedPayment) },
                onPrintReceipt = { onPrintPaymentReceipt(selectedPayment) },
            )
        }
    }
}

@Composable
private fun HutangHeader(
    state: HutangUiState,
    isTablet: Boolean,
    gutter: Dp,
    isScrolled: Boolean,
    reduceMotion: Boolean,
    moreMenuExpanded: Boolean,
    autoFocusSearch: Boolean,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onSelectTab: (HutangTab) -> Unit,
    onRecordBillClick: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onAdjustmentClick: () -> Unit,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().testTag("hutang-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (state.searchOpen) {
                KeuanganSearchRow(
                    isTablet = isTablet,
                    gutter = gutter,
                    query = state.query,
                    placeholder = "Cari supplier",
                    testTagPrefix = "hutang",
                    colors = colors,
                    onQueryChange = onQueryChange,
                    onClose = onCloseSearch,
                    autoFocus = autoFocusSearch,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                        .padding(
                            start = if (isTablet) gutter - 10.dp else 6.dp,
                            end = if (isTablet) gutter else 8.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HeaderIconButton(
                        icon = KeuanganIcons.ChevronLeft,
                        description = "Kembali ke Keuangan",
                        tint = colors.teks,
                        colors = colors,
                        onClick = onBack,
                        testTag = "hutang-back",
                    )
                    Text(
                        text = "Hutang supplier",
                        style = keuanganTextStyle(
                            fontSize = if (isTablet) 20.sp else 17.sp,
                            lineHeight = if (isTablet) 28.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (isTablet) 4.dp else 0.dp)
                            .semantics { heading() },
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Search,
                        description = "Cari supplier",
                        tint = colors.teksKedua,
                        colors = colors,
                        onClick = onOpenSearch,
                        testTag = "hutang-search-open",
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Sliders,
                        description = if (state.activeHasFilterDot) "Filter, ada filter aktif" else "Filter",
                        tint = colors.teks,
                        colors = colors,
                        showDot = state.activeHasFilterDot,
                        dotTestTag = "hutang-filter-dot",
                        onClick = onOpenFilter,
                        testTag = "hutang-filter-btn",
                    )
                    if (isTablet && state.capabilities.canManagePayables) {
                        Spacer(modifier = Modifier.padding(start = 4.dp))
                        KeuanganTabletHeaderActions(
                            primaryLabel = "Catat tagihan",
                            primaryIcon = KeuanganIcons.Plus,
                            primaryTestTag = "hutang-header-record-bill",
                            moreItems = listOf(
                                KeuanganTabletMoreItem(
                                    label = "Penyesuaian",
                                    icon = KeuanganIcons.Sliders,
                                    testTag = "hutang-menu-adjustment",
                                    onClick = onAdjustmentClick,
                                ),
                            ),
                            moreMenuExpanded = moreMenuExpanded,
                            moreButtonTestTag = "hutang-header-more",
                            colors = colors,
                            onPrimaryClick = onRecordBillClick,
                            onToggleMoreMenu = onToggleMoreMenu,
                            onDismissMoreMenu = onDismissMoreMenu,
                        )
                    }
                }
            }

            KeuanganTabBar(
                tabs = HutangTab.entries,
                activeTab = state.activeTab,
                labelOf = { it.label },
                keyOf = { it.key },
                testTagPrefix = "hutang",
                isTablet = isTablet,
                gutter = gutter,
                reduceMotion = reduceMotion,
                colors = colors,
                onSelect = onSelectTab,
            )
        }
    }
}

@Composable
private fun HutangTagihanContent(
    state: HutangUiState,
    gutter: Dp,
    isTablet: Boolean,
    bottomInset: Dp,
    listState: LazyListState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onRemoveChip: (String) -> Unit,
    onResetFilter: () -> Unit,
    onRetryAging: () -> Unit,
    onRetryTagihan: () -> Unit,
    onSupplierClick: (SupplierPayableSummary) -> Unit,
    onOpenPayment: (String) -> Unit,
    onOpenUncertainCancellation: (String) -> Unit,
) {
    val filter = state.tagihanFilter
    val rowsNoQuery = remember(state.suppliers, filter, state.today) {
        filterTagihanSuppliers(state.suppliers, filter, "", state.today)
    }
    val list = remember(state.suppliers, filter, state.query, state.today) {
        filterTagihanSuppliers(state.suppliers, filter, state.query, state.today)
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.status != TagihanStatusFilter.SEMUA) add("status" to filter.status.label)
            if (filter.due != TagihanDueFilter.SEMUA) add("due" to filter.due.label)
        }
    }
    val totalRemaining = list.sumOf { it.outstandingAmount.toLong().coerceAtLeast(0L) }
    val totalNotas = list.sumOf { it.unpaidCount }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = bottomInset),
    ) {
        uncertainPaymentNotices(
            notices = state.uncertainPayments,
            unknownName = "Supplier",
            gutter = gutter,
            colors = colors,
            testTagPrefix = "hutang",
            onOpen = onOpenPayment,
        )
        uncertainCancellationNotices(state.uncertainCancellations, gutter, colors, onOpenUncertainCancellation, "hutang")
        if (activeChips.isNotEmpty()) {
            item(key = "tagihan-chips") {
                ActiveFilterChipsRow(
                    chips = activeChips,
                    gutter = gutter,
                    colors = colors,
                    onRemove = onRemoveChip,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        when {
            state.tagihanLoading && state.suppliers.isEmpty() -> {
                item(key = "tagihan-skeleton") {
                    SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                }
            }
            !state.tagihanError.isNullOrBlank() && state.suppliers.isEmpty() -> {
                item(key = "tagihan-error") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Alert,
                        title = "Hutang belum bisa dimuat",
                        message = state.tagihanError,
                        actionLabel = "Coba lagi",
                        onAction = onRetryTagihan,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            state.suppliers.isEmpty() -> {
                item(key = "tagihan-empty") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Outbox,
                        title = "Tidak ada hutang",
                        message = "Semua tagihan supplier sudah dibayar.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            rowsNoQuery.isEmpty() -> {
                item(key = "tagihan-filter-empty") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada supplier yang cocok",
                        message = "Coba ganti atau hapus filternya.",
                        actionLabel = "Hapus filter",
                        onAction = onResetFilter,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            list.isEmpty() -> {
                item(key = "tagihan-no-hit") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada hasil untuk \"${state.query.trim()}\"",
                        message = "Periksa ejaannya atau cari dengan kata lain.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            else -> {
                item(key = "tagihan-summary") {
                    SummaryOneRow(
                        leftLabel = "Total hutang",
                        leftSub = "Posisi ${formatDateWithYear(state.today)}",
                        rightAmount = formatRupiahFull(totalRemaining),
                        rightSub = "$totalNotas nota · ${list.size} supplier",
                        gutter = gutter,
                        colors = colors,
                        testTag = "hutang-tagihan-summary",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                item(key = "tagihan-list") {
                    Box(modifier = Modifier.padding(horizontal = gutter)) {
                        ListCard(colors = colors) {
                            list.forEachIndexed { idx, summary ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                TagihanPartyRow(
                                    model = summary.toPartyRowModel(state.today),
                                    isTablet = isTablet,
                                    colors = colors,
                                    testTag = "hutang-supplier-row-${summary.supplierId}",
                                    onClick = { onSupplierClick(summary) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HutangPembayaranContent(
    state: HutangUiState,
    gutter: Dp,
    isTablet: Boolean,
    bottomInset: Dp,
    listState: LazyListState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onRemoveChip: (String) -> Unit,
    onResetFilter: () -> Unit,
    onRetry: () -> Unit,
    onShowAllDates: () -> Unit,
    onPaymentClick: (SupplierPaymentEntry) -> Unit,
    onOpenPayment: (String) -> Unit,
    onOpenUncertainCancellation: (String) -> Unit,
) {
    val filter = state.paymentFilter
    val rowsNoQuery = remember(state.allPeriodPayments, filter) {
        filterSupplierPayments(state.allPeriodPayments, filter, "")
    }
    val list = remember(state.allPeriodPayments, filter, state.query) {
        filterSupplierPayments(state.allPeriodPayments, filter, state.query)
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.period != KeuanganPeriodPreset.BULAN_INI) {
                add("period" to formatPeriodChipLabel(filter.period, filter.startDate, filter.endDate))
            }
            if (filter.method != TagihanPaymentMethodFilter.SEMUA) {
                add("method" to filter.method.label)
            }
            if (filter.status != TagihanPaymentStatusFilter.SEMUA) {
                add("status" to filter.status.label)
            }
            if (filter.actorUserId != null) {
                add("actor" to (filter.actorName ?: "Pembayar"))
            }
        }
    }
    val validPayments = rowsNoQuery.filter { !it.isReversed }
    val cancelledCount = rowsNoQuery.size - validPayments.size
    val totalPaid = validPayments.sumOf { it.amount.toLong() }
    val rangeLabel = formatDateRangeLabel(filter.period, filter.startDate, filter.endDate, state.today)
    val summaryMeta = buildString {
        append("${validPayments.size} pembayaran")
        if (cancelledCount > 0) append(" · $cancelledCount dibatalkan")
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = bottomInset),
    ) {
        uncertainPaymentNotices(
            notices = state.uncertainPayments,
            unknownName = "Supplier",
            gutter = gutter,
            colors = colors,
            testTagPrefix = "hutang",
            onOpen = onOpenPayment,
        )
        uncertainCancellationNotices(state.uncertainCancellations, gutter, colors, onOpenUncertainCancellation, "hutang")
        if (activeChips.isNotEmpty()) {
            item(key = "pay-chips") {
                ActiveFilterChipsRow(
                    chips = activeChips,
                    gutter = gutter,
                    colors = colors,
                    onRemove = onRemoveChip,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        when {
            state.paymentsLoading && state.allPeriodPayments.isEmpty() -> {
                item(key = "pay-skeleton") {
                    SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                }
            }
            !state.paymentsError.isNullOrBlank() && state.allPeriodPayments.isEmpty() -> {
                item(key = "pay-error") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Alert,
                        title = "Pembayaran belum bisa dimuat",
                        message = state.paymentsError,
                        actionLabel = "Coba lagi",
                        onAction = onRetry,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            rowsNoQuery.isEmpty() -> {
                item(key = "pay-empty") {
                    val hasOtherFilter = filter.method != TagihanPaymentMethodFilter.SEMUA ||
                        filter.status != TagihanPaymentStatusFilter.SEMUA ||
                        filter.actorUserId != null
                    val actionLabel = when {
                        hasOtherFilter -> "Hapus filter"
                        filter.period != KeuanganPeriodPreset.SEMUA -> "Lihat semua tanggal"
                        else -> null
                    }
                    EmptyStateBlock(
                        icon = KeuanganIcons.Wallet,
                        title = if (filter.hasActiveChips()) "Tidak ada pembayaran yang cocok" else "Belum ada pembayaran",
                        message = if (filter.hasActiveChips()) {
                            "Coba ganti atau hapus filternya."
                        } else {
                            "Pembayaran ke supplier muncul di sini."
                        },
                        actionLabel = actionLabel,
                        onAction = {
                            if (hasOtherFilter) onResetFilter() else onShowAllDates()
                        },
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            list.isEmpty() -> {
                item(key = "pay-no-hit") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada hasil untuk \"${state.query.trim()}\"",
                        message = "Periksa ejaannya atau cari dengan kata lain.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                        actionTestTag = "hutang-empty-action",
                    )
                }
            }
            else -> {
                item(key = "pay-summary") {
                    SummaryOneRow(
                        leftLabel = "Total dibayar",
                        leftSub = rangeLabel,
                        rightAmount = formatRupiahFull(totalPaid),
                        rightSub = summaryMeta,
                        gutter = gutter,
                        colors = colors,
                        testTag = "hutang-pembayaran-summary",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                item(key = "pay-list") {
                    Box(modifier = Modifier.padding(horizontal = gutter)) {
                        ListCard(colors = colors) {
                            list.forEachIndexed { idx, payment ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                TagihanPaymentRow(
                                    model = payment.toPaymentRowModel(),
                                    today = state.today,
                                    isTablet = isTablet,
                                    showPartyName = true,
                                    colors = colors,
                                    testTag = "hutang-payment-row-${payment.id}",
                                    onClick = { onPaymentClick(payment) },
                                )
                            }
                        }
                    }
                }
                if (!state.paymentsFullyLoaded && state.paymentsTotalFromServer > state.allPeriodPayments.size) {
                    item(key = "pay-partial") {
                        Text(
                            text = "Menampilkan ${state.allPeriodPayments.size} dari ${state.paymentsTotalFromServer} pembayaran.",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = gutter, end = gutter),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Hutang Tagihan - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun HutangTagihanPhoneLightPreview() {
    HutangScreen(
        state = sampleHutangUiState(HutangTab.TAGIHAN),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
        onRetryAging = {}, onRetryTagihan = {}, onSupplierClick = {}, onPaymentClick = {},
        onClosePaymentDetail = {}, onRequestCancelPayment = {}, onDismissCancelDialog = {},
        onConfirmCancelPayment = {}, onPrintPaymentReceipt = {}, onRecordBillClick = {},
        onAdjustmentClick = {}, onDismissFeedback = {}, colors = LightDagaraColors,
    )
}

@Preview(name = "Hutang Pembayaran - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun HutangPembayaranPhoneDarkPreview() {
    HutangScreen(
        state = sampleHutangUiState(HutangTab.PEMBAYARAN),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
        onRetryAging = {}, onRetryTagihan = {}, onSupplierClick = {}, onPaymentClick = {},
        onClosePaymentDetail = {}, onRequestCancelPayment = {}, onDismissCancelDialog = {},
        onConfirmCancelPayment = {}, onPrintPaymentReceipt = {}, onRecordBillClick = {},
        onAdjustmentClick = {}, onDismissFeedback = {}, colors = DarkDagaraColors,
    )
}
