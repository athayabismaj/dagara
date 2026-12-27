package id.dagara.app.ui.piutang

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
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ReceivablePaymentHistory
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
import id.dagara.app.ui.keuangan.shared.KeuanganTabBar
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatPeriodChipLabel
import id.dagara.app.ui.keuangan.shared.uncertainCancellationNotices
import id.dagara.app.ui.keuangan.shared.uncertainPaymentNotices
import id.dagara.app.ui.piutang.batal.CashSource
import id.dagara.app.ui.piutang.components.PiutangCancelPaymentDialog
import id.dagara.app.ui.piutang.components.PiutangCustomerRow
import id.dagara.app.ui.piutang.components.PiutangPaymentDetailSheet
import id.dagara.app.ui.piutang.components.PiutangPaymentFilterSheet
import id.dagara.app.ui.piutang.components.PiutangPaymentRow
import id.dagara.app.ui.piutang.components.PiutangSpeedDialFab
import id.dagara.app.ui.piutang.components.PiutangStaleNotice
import id.dagara.app.ui.piutang.components.PiutangTabletHeaderActions
import id.dagara.app.ui.piutang.components.PiutangTagihanFilterSheet
import id.dagara.app.ui.piutang.components.PiutangWhatsAppSheet
import id.dagara.app.ui.piutang.components.PiutangWhatsAppTarget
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
import java.math.BigDecimal
import kotlinx.coroutines.delay

@Composable
internal fun PiutangScreen(
    state: PiutangUiState,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSelectTab: (PiutangTab) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onApplyTagihanFilter: (PiutangTagihanFilterState) -> Unit,
    onRemoveTagihanChip: (String) -> Unit,
    onResetTagihanFilter: () -> Unit,
    onApplyPaymentFilter: (PiutangPaymentFilterState) -> Unit,
    onRemovePaymentChip: (String) -> Unit,
    onResetPaymentFilter: () -> Unit,
    onShowAllPaymentDates: () -> Unit,
    onRetryAging: () -> Unit,
    onCustomerClick: (CustomerReceivableSummary) -> Unit,
    onPaymentClick: (ReceivablePaymentHistory) -> Unit,
    onClosePaymentDetail: () -> Unit,
    onRequestCancelPayment: (ReceivablePaymentHistory) -> Unit,
    onDismissCancelDialog: () -> Unit,
    onConfirmCancelPayment: (String) -> Unit,
    onChooseCashSource: (CashSource) -> Unit = {},
    onReloadCashSources: () -> Unit = {},
    onCheckCancelAgain: () -> Unit = {},
    onOpenUncertainCancellation: (paymentId: String) -> Unit = {},
    onPrintPaymentReceipt: (ReceivablePaymentHistory) -> Unit,
    onOpenQuickBill: () -> Unit,
    onCloseQuickBill: () -> Unit,
    onLoadQuickBillCustomer: (String) -> Unit,
    onAddAdjustment: () -> Unit,
    onAddOpeningBalance: () -> Unit,
    onShowFeedback: (String) -> Unit,
    onDismissFeedback: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    onOpenPayment: (partyId: String) -> Unit = {},
    colors: DagaraColorTokens = rememberDagaraColors(),
    autoFocusSearch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }

    var filterOpen by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val tagihanListState = rememberLazyListState()
    val paymentListState = rememberLazyListState()
    val activeListState = if (state.activeTab == PiutangTab.TAGIHAN) tagihanListState else paymentListState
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

    val visibleTabs = remember(state.capabilities.canViewPaymentsTab) {
        if (state.capabilities.canViewPaymentsTab) PiutangTab.entries else listOf(PiutangTab.TAGIHAN)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("piutang-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint

        Row(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxSize()) {
                val contentWidth = maxWidth
                val gutter = if (isTablet) maxOf(32.dp, (contentWidth - 880.dp) / 2) else 16.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                        PiutangHeader(
                            state = state,
                            visibleTabs = visibleTabs,
                            showBackButton = showBackButton,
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
                            onQuickBillClick = onOpenQuickBill,
                            onToggleMoreMenu = { moreMenuExpanded = !moreMenuExpanded },
                            onDismissMoreMenu = { moreMenuExpanded = false },
                            onAdjustmentClick = onAddAdjustment,
                            onOpeningBalanceClick = onAddOpeningBalance,
                        )
                    }

                    var dragAccum by remember { mutableFloatStateOf(0f) }
                    val bodyModifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (!isTablet && visibleTabs.size > 1) {
                                Modifier.pointerInput(state.activeTab) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragAccum = 0f },
                                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                        onDragEnd = {
                                            if (dragAccum < -120f && state.activeTab == PiutangTab.TAGIHAN) {
                                                onSelectTab(PiutangTab.PEMBAYARAN)
                                            } else if (dragAccum > 120f && state.activeTab == PiutangTab.PEMBAYARAN) {
                                                onSelectTab(PiutangTab.TAGIHAN)
                                            }
                                            dragAccum = 0f
                                        },
                                    )
                                }
                            } else Modifier
                        )

                    val loadedAt = state.customersLoadedAt
                    if (state.capabilities.isCashier && state.tagihanError != null && loadedAt != null) {
                        PiutangStaleNotice(loadedAt, colors, Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 12.dp))
                    }
                    Box(modifier = bodyModifier) {
                        val content: @Composable () -> Unit = {
                            if (state.activeTab == PiutangTab.TAGIHAN) {
                                PiutangTagihanContent(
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
                                    onRetry = onRefresh ?: onResetTagihanFilter,
                                    onRetryAging = onRetryAging,
                                    onCustomerClick = onCustomerClick,
                                )
                            } else {
                                PiutangPembayaranContent(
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
                            val refreshing = if (state.activeTab == PiutangTab.TAGIHAN) {
                                state.tagihanLoading && state.customers.isNotEmpty()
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

                // FAB HP ( kanan 16dp, bawah 42dp )
                if (!isTablet) {
                    PiutangSpeedDialFab(
                        canManage = state.capabilities.canManageReceivables,
                        expanded = fabExpanded,
                        bottomPadding = 42.dp,
                        reduceMotion = reduceMotion,
                        colors = colors,
                        onToggle = { fabExpanded = !fabExpanded },
                        onQuickBill = {
                            fabExpanded = false
                            onOpenQuickBill()
                        },
                        onAdjustment = {
                            fabExpanded = false
                            onAddAdjustment()
                        },
                        onOpeningBalance = {
                            fabExpanded = false
                            onAddOpeningBalance()
                        },
                    )
                }

                // Toast feedback
                if (!state.feedbackMessage.isNullOrBlank()) {
                    KeuanganToast(
                        message = state.feedbackMessage,
                        isTablet = isTablet,
                        colors = colors,
                        testTag = "piutang-toast",
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }

                LocalSyncButtonController.current?.let { syncController ->
                    RegisterShellSyncLayer(syncController)
                    SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
                }
            }
        }

        if (filterOpen) {
            if (state.activeTab == PiutangTab.TAGIHAN) {
                PiutangTagihanFilterSheet(
                    isTablet = isTablet,
                    today = state.today,
                    initialFilter = state.tagihanFilter,
                    customers = state.customers,
                    colors = colors,
                    onDismiss = { filterOpen = false },
                    onApply = { next ->
                        filterOpen = false
                        onApplyTagihanFilter(next)
                    },
                )
            } else {
                PiutangPaymentFilterSheet(
                    isTablet = isTablet,
                    today = state.today,
                    initialFilter = state.paymentFilter,
                    allPayments = state.allPeriodPayments,
                    paymentsFullyLoaded = state.paymentsFullyLoaded,
                    receivers = state.receivers,
                    colors = colors,
                    onDismiss = { filterOpen = false },
                    onApply = { next ->
                        filterOpen = false
                        onApplyPaymentFilter(next)
                    },
                )
            }
        }

        val cancel = state.cancel
        val selectedPayment = state.selectedPayment
        if (cancel != null) {
            PiutangCancelPaymentDialog(
                state = cancel,
                colors = colors,
                onDismiss = onDismissCancelDialog,
                onConfirm = onConfirmCancelPayment,
                onChooseSource = onChooseCashSource,
                onReloadSources = onReloadCashSources,
                onCheckAgain = onCheckCancelAgain,
            )
        } else if (selectedPayment != null) {
            PiutangPaymentDetailSheet(
                payment = selectedPayment,
                today = state.today,
                isTablet = isTablet,
                canCancel = state.capabilities.canManageReceivables,
                isReturnedOutsideDrawer = selectedPayment.id in state.outsideDrawerIds,
                cancelNote = "Hanya pemilik yang bisa membatalkan pembayaran.".takeIf { state.capabilities.isCashier },
                colors = colors,
                onDismiss = onClosePaymentDetail,
                onRequestCancel = onRequestCancelPayment,
                onPrintReceipt = onPrintPaymentReceipt,
            )
        }

        if (state.quickBillOpen) {
            val targets = remember(state.customers, state.quickBillInvoicesByCustomer) {
                state.customers
                    // Rincian yang termuat kosong berarti piutangnya baru saja lunas.
                    .filter { it.totalRemaining > BigDecimal.ZERO && state.quickBillInvoicesByCustomer[it.customerId]?.isEmpty() != true }
                    .sortedByDescending { it.totalRemaining }
                    .map { cust ->
                        // Rincian yang baru dimuat lebih baru daripada ringkasannya, jadi angkanya diambil dari sana.
                        val notes = state.quickBillInvoicesByCustomer[cust.customerId]?.takeIf { it.isNotEmpty() }
                        PiutangWhatsAppTarget(
                            customerId = cust.customerId,
                            customerName = cust.customerName,
                            customerPhone = cust.customerPhone,
                            totalRemaining = notes?.sumOf { it.remainingAmount.toLong() } ?: cust.totalRemaining.toLong().coerceAtLeast(0L),
                            unpaidCount = notes?.size?.toLong() ?: cust.unpaidCount,
                            nearestDueDate = notes?.firstOrNull()?.dueDate ?: cust.nearestDueDate,
                            unpaidInvoices = notes.orEmpty(),
                        )
                    }
            }
            PiutangWhatsAppSheet(
                targets = targets,
                today = state.today,
                isTablet = isTablet,
                isLoadingInvoices = state.quickBillLoadingCustomerId != null,
                hasInvoiceProblem = state.quickBillFailedCustomerId != null,
                phoneHint = MISSING_PHONE_HINT.takeIf { state.capabilities.isCashier },
                colors = colors,
                onSelectCustomer = onLoadQuickBillCustomer,
                onCopied = { onShowFeedback("Pesan disalin.") },
                onSent = { phone ->
                    onShowFeedback(
                        if (phone.isNotBlank()) "Membuka WhatsApp ke $phone." else "Membuka WhatsApp."
                    )
                },
                onDismiss = onCloseQuickBill,
            )
        }
    }
}

@Composable
private fun PiutangHeader(
    state: PiutangUiState,
    visibleTabs: List<PiutangTab>,
    showBackButton: Boolean,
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
    onSelectTab: (PiutangTab) -> Unit,
    onQuickBillClick: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onAdjustmentClick: () -> Unit,
    onOpeningBalanceClick: () -> Unit,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().testTag("piutang-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (state.searchOpen) {
                KeuanganSearchRow(
                    isTablet = isTablet,
                    gutter = gutter,
                    query = state.query,
                    placeholder = "Cari pelanggan",
                    testTagPrefix = "piutang",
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
                            start = if (isTablet) {
                                if (showBackButton) gutter - 10.dp else gutter
                            } else {
                                if (showBackButton) 6.dp else 16.dp
                            },
                            end = if (isTablet) gutter else 8.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showBackButton) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali ke Keuangan",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "piutang-back",
                        )
                    }
                    Text(
                        text = "Piutang pelanggan",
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
                            .padding(start = if (isTablet && showBackButton) 4.dp else 0.dp)
                            .semantics { heading() },
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Search,
                        description = "Cari pelanggan",
                        tint = colors.teksKedua,
                        colors = colors,
                        onClick = onOpenSearch,
                        testTag = "piutang-search-open",
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Sliders,
                        description = if (state.activeHasFilterDot) "Filter, ada filter aktif" else "Filter",
                        tint = colors.teks,
                        colors = colors,
                        showDot = state.activeHasFilterDot,
                        dotTestTag = "piutang-filter-dot",
                        onClick = onOpenFilter,
                        testTag = "piutang-filter-btn",
                    )
                    if (isTablet) {
                        Spacer(modifier = Modifier.padding(start = 4.dp))
                        PiutangTabletHeaderActions(
                            canManage = state.capabilities.canManageReceivables,
                            moreMenuExpanded = moreMenuExpanded,
                            colors = colors,
                            onQuickBillClick = onQuickBillClick,
                            onToggleMoreMenu = onToggleMoreMenu,
                            onDismissMoreMenu = onDismissMoreMenu,
                            onAdjustmentClick = onAdjustmentClick,
                            onOpeningBalanceClick = onOpeningBalanceClick,
                        )
                    }
                }
            }

            if (visibleTabs.size > 1) {
                KeuanganTabBar(
                    tabs = visibleTabs,
                    activeTab = state.activeTab,
                    labelOf = { it.label },
                    keyOf = { it.key },
                    testTagPrefix = "piutang",
                    isTablet = isTablet,
                    gutter = gutter,
                    reduceMotion = reduceMotion,
                    colors = colors,
                    onSelect = onSelectTab,
                )
            } else {
                HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
            }
        }
    }
}

@Composable
private fun PiutangTagihanContent(
    state: PiutangUiState,
    gutter: Dp,
    isTablet: Boolean,
    bottomInset: Dp,
    listState: LazyListState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onRemoveChip: (String) -> Unit,
    onResetFilter: () -> Unit,
    onRetry: () -> Unit,
    onRetryAging: () -> Unit,
    onCustomerClick: (CustomerReceivableSummary) -> Unit,
    onOpenPayment: (String) -> Unit,
    onOpenUncertainCancellation: (String) -> Unit,
) {
    val filter = state.tagihanFilter
    val rowsNoQuery = remember(state.customers, filter, state.today) {
        filterTagihanCustomers(state.customers, filter, "", state.today)
    }
    val list = remember(state.customers, filter, state.query, state.today, state.noteMatches) {
        filterTagihanCustomers(state.customers, filter, state.query, state.today, state.noteMatches)
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.status != PiutangStatusFilter.SEMUA) add("status" to filter.status.label)
            if (filter.due != PiutangDueFilter.SEMUA) add("due" to filter.due.label)
        }
    }
    val summary = remember(list, state.serverTotal, state.customerCount) { state.tagihanSummary(list) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = bottomInset),
    ) {
        uncertainPaymentNotices(
            notices = state.uncertainPayments,
            unknownName = "Pelanggan",
            gutter = gutter,
            colors = colors,
            testTagPrefix = "piutang",
            onOpen = onOpenPayment,
        )
        uncertainCancellationNotices(state.uncertainCancellations, gutter, colors, onOpenUncertainCancellation)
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
            state.tagihanLoading && state.customers.isEmpty() -> {
                item(key = "tagihan-skeleton") {
                    SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                }
            }
            !state.tagihanError.isNullOrBlank() && state.customers.isEmpty() -> {
                item(key = "tagihan-error") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Alert,
                        title = "Piutang belum bisa dimuat",
                        message = state.tagihanError,
                        actionLabel = "Coba lagi",
                        onAction = onRetry,
                        colors = colors,
                        actionTestTag = "piutang-empty-action",
                    )
                }
            }
            state.customers.isEmpty() -> {
                item(key = "tagihan-empty") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Inbox,
                        title = "Tidak ada piutang",
                        message = "Semua pelanggan sudah lunas. Penjualan tempo akan muncul di sini.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                        actionTestTag = "piutang-empty-action",
                    )
                }
            }
            rowsNoQuery.isEmpty() -> {
                item(key = "tagihan-filter-empty") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada pelanggan yang cocok",
                        message = "Coba ganti atau hapus filternya.",
                        actionLabel = "Hapus filter",
                        onAction = onResetFilter,
                        colors = colors,
                        actionTestTag = "piutang-empty-action",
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
                        actionTestTag = "piutang-empty-action",
                    )
                }
            }
            else -> {
                item(key = "tagihan-summary") {
                    SummaryOneRow(
                        leftLabel = "Total piutang",
                        leftSub = "Posisi ${formatDateWithYear(state.today)}",
                        rightAmount = formatRupiahFull(summary.totalRemaining),
                        rightSub = "${summary.noteCount} nota · ${summary.customerCount} pelanggan",
                        gutter = gutter,
                        colors = colors,
                        testTag = "piutang-tagihan-summary",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                item(key = "tagihan-list") {
                    Box(modifier = Modifier.padding(horizontal = gutter)) {
                        ListCard(colors = colors) {
                            list.forEachIndexed { idx, summary ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                PiutangCustomerRow(
                                    summary = summary,
                                    today = state.today,
                                    isTablet = isTablet,
                                    colors = colors,
                                    onClick = { onCustomerClick(summary) },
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
private fun PiutangPembayaranContent(
    state: PiutangUiState,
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
    onPaymentClick: (ReceivablePaymentHistory) -> Unit,
    onOpenPayment: (String) -> Unit,
    onOpenUncertainCancellation: (String) -> Unit,
) {
    val filter = state.paymentFilter
    val rowsNoQuery = remember(state.allPeriodPayments, filter) {
        filterPayments(state.allPeriodPayments, filter, "")
    }
    val list = remember(state.allPeriodPayments, filter, state.query) {
        filterPayments(state.allPeriodPayments, filter, state.query)
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.period != KeuanganPeriodPreset.BULAN_INI) {
                add("period" to formatPeriodChipLabel(filter.period, filter.startDate, filter.endDate))
            }
            if (filter.method != PiutangPaymentMethodFilter.SEMUA) {
                add("method" to filter.method.label)
            }
            if (filter.status != PiutangPaymentStatusFilter.SEMUA) {
                add("status" to filter.status.label)
            }
            if (filter.receiverUserId != null) {
                add("receiver" to (filter.receiverName ?: "Penerima"))
            }
        }
    }
    val validPayments = rowsNoQuery.filter { !it.isReversed }
    val cancelledCount = rowsNoQuery.size - validPayments.size
    val totalReceived = validPayments.sumOf { it.amount.toLong() }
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
            unknownName = "Pelanggan",
            gutter = gutter,
            colors = colors,
            testTagPrefix = "piutang",
            onOpen = onOpenPayment,
        )
        uncertainCancellationNotices(state.uncertainCancellations, gutter, colors, onOpenUncertainCancellation)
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
                        actionTestTag = "piutang-empty-action",
                    )
                }
            }
            rowsNoQuery.isEmpty() -> {
                item(key = "pay-empty") {
                    val hasOtherFilter = filter.method != PiutangPaymentMethodFilter.SEMUA ||
                        filter.status != PiutangPaymentStatusFilter.SEMUA ||
                        filter.receiverUserId != null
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
                            "Cicilan dan pelunasan dari pelanggan muncul di sini."
                        },
                        actionLabel = actionLabel,
                        onAction = {
                            if (hasOtherFilter) onResetFilter() else onShowAllDates()
                        },
                        colors = colors,
                        actionTestTag = "piutang-empty-action",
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
                        actionTestTag = "piutang-empty-action",
                    )
                }
            }
            else -> {
                item(key = "pay-summary") {
                    SummaryOneRow(
                        leftLabel = "Total diterima",
                        leftSub = rangeLabel,
                        rightAmount = formatRupiahFull(totalReceived),
                        rightSub = summaryMeta,
                        gutter = gutter,
                        colors = colors,
                        testTag = "piutang-pembayaran-summary",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                item(key = "pay-list") {
                    Box(modifier = Modifier.padding(horizontal = gutter)) {
                        ListCard(colors = colors) {
                            list.forEachIndexed { idx, payment ->
                                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                PiutangPaymentRow(
                                    payment = payment,
                                    isReturnedOutsideDrawer = payment.id in state.outsideDrawerIds,
                                    today = state.today,
                                    isTablet = isTablet,
                                    showCustomerName = true,
                                    colors = colors,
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

@Preview(name = "Piutang Tagihan - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangTagihanPhoneLightPreview() {
    PiutangScreen(
        state = samplePiutangUiState(PiutangTab.TAGIHAN),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
        onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
        onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
        onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
        colors = LightDagaraColors,
    )
}

@Preview(name = "Piutang Pembayaran - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangPembayaranPhoneDarkPreview() {
    PiutangScreen(
        state = samplePiutangUiState(PiutangTab.PEMBAYARAN),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
        onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
        onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
        onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
        onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
        colors = DarkDagaraColors,
    )
}
