package id.dagara.app.ui.kasharian

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.kasharian.components.ActiveFilterChipsRow
import id.dagara.app.ui.kasharian.components.DayGroupStickyHeader
import id.dagara.app.ui.kasharian.components.EmptyStateBlock
import id.dagara.app.ui.kasharian.components.ExpenseDetailSheet
import id.dagara.app.ui.kasharian.components.ExpenseRow
import id.dagara.app.ui.kasharian.components.ForceCloseShiftDialog
import id.dagara.app.ui.kasharian.components.KasHarianFilterSheet
import id.dagara.app.ui.kasharian.components.ListCard
import id.dagara.app.ui.kasharian.components.ShiftDetailSheet
import id.dagara.app.ui.kasharian.components.ShiftRow
import id.dagara.app.ui.kasharian.components.SkeletonCard
import id.dagara.app.ui.kasharian.components.SummaryOneRow
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun KasHarianScreen(
    state: KasHarianUiState,
    onBack: () -> Unit,
    onSelectTab: (KasHarianTab) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onApplyShiftFilter: (ShiftFilterState) -> Unit,
    onApplyExpenseFilter: (ExpenseFilterState) -> Unit,
    onRemoveShiftChip: (String) -> Unit,
    onRemoveExpenseChip: (String) -> Unit,
    onResetActiveFilter: () -> Unit,
    onShowAllDates: () -> Unit,
    onShiftClick: (CashSession) -> Unit,
    onExpenseClick: (CashExpense) -> Unit,
    onOpenShiftById: (String) -> Unit,
    onOpenExpensesForShift: (CashSession) -> Unit,
    onCloseDetailSheets: () -> Unit,
    onRequestForceClose: (CashSession) -> Unit,
    onDismissForceClose: () -> Unit,
    onConfirmForceClose: (BigDecimal, String?) -> Unit,
    onPrintShiftReport: (CashSession) -> Unit,
    onDismissFeedback: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var filterOpen by remember { mutableStateOf(false) }

    val shiftListState = rememberLazyListState()
    val expenseListState = rememberLazyListState()
    val activeListState = if (state.activeTab == KasHarianTab.SHIFT) shiftListState else expenseListState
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
            .testTag("kas-harian-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Header putih + tab bergaris bawah; daftarkan obstacle agar tombol bundar sinkron 12dp di bawah tab.
            Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                KasHarianHeader(
                    state = state,
                    isTablet = isTablet,
                    gutter = gutter,
                    isScrolled = isScrolled,
                    reduceMotion = reduceMotion,
                    colors = colors,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onQueryChange = onQueryChange,
                    onOpenFilter = { filterOpen = true },
                    onSelectTab = onSelectTab,
                )
            }

            // Area isi dengan gesture geser kiri/kanan di HP untuk ganti tab.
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
                                    if (dragAccum < -120f && state.activeTab == KasHarianTab.SHIFT) {
                                        onSelectTab(KasHarianTab.PENGELUARAN)
                                    } else if (dragAccum > 120f && state.activeTab == KasHarianTab.PENGELUARAN) {
                                        onSelectTab(KasHarianTab.SHIFT)
                                    }
                                    dragAccum = 0f
                                },
                            )
                        }
                    } else Modifier
                )

            Box(modifier = bodyModifier) {
                val listContent: @Composable () -> Unit = {
                    if (state.activeTab == KasHarianTab.SHIFT) {
                        ShiftTabContent(
                            state = state,
                            gutter = gutter,
                            isTablet = isTablet,
                            listState = shiftListState,
                            colors = colors,
                            reduceMotion = reduceMotion,
                            onRemoveChip = onRemoveShiftChip,
                            onResetFilter = onResetActiveFilter,
                            onShowAllDates = onShowAllDates,
                            onShiftClick = onShiftClick,
                        )
                    } else {
                        ExpenseTabContent(
                            state = state,
                            gutter = gutter,
                            isTablet = isTablet,
                            listState = expenseListState,
                            colors = colors,
                            reduceMotion = reduceMotion,
                            onRemoveChip = onRemoveExpenseChip,
                            onResetFilter = onResetActiveFilter,
                            onShowAllDates = onShowAllDates,
                            onExpenseClick = onExpenseClick,
                        )
                    }
                }
                if (onRefresh != null) {
                    val refreshing = if (state.activeTab == KasHarianTab.SHIFT) {
                        state.shiftLoading && state.allPeriodShifts.isNotEmpty()
                    } else {
                        state.expenseLoading && state.allPeriodExpenses.isNotEmpty()
                    }
                    RefreshableContent(
                        isRefreshing = refreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) { listContent() }
                } else {
                    listContent()
                }
            }
        }

        // Toast feedback
        if (!state.feedbackMessage.isNullOrBlank()) {
            Surface(
                color = colors.toast,
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (isTablet) 40.dp else 56.dp, start = 16.dp, end = 16.dp)
                    .testTag("kas-harian-toast"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Check,
                        contentDescription = null,
                        tint = colors.toastIkonSukses,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = state.feedbackMessage,
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksToast),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        LocalSyncButtonController.current?.let { syncController ->
            RegisterShellSyncLayer(syncController)
            SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
        }

        if (filterOpen) {
            KasHarianFilterSheet(
                isTablet = isTablet,
                isShiftTab = state.activeTab == KasHarianTab.SHIFT,
                today = state.today,
                initialShiftFilter = state.shiftFilter,
                initialExpenseFilter = state.expenseFilter,
                allShifts = state.allPeriodShifts,
                allExpenses = state.allPeriodExpenses,
                shiftFullyLoaded = state.shiftFullyLoaded,
                expenseFullyLoaded = state.expenseFullyLoaded,
                cashiers = state.cashiers,
                colors = colors,
                onDismiss = { filterOpen = false },
                onApplyShift = { next ->
                    filterOpen = false
                    onApplyShiftFilter(next)
                },
                onApplyExpense = { next ->
                    filterOpen = false
                    onApplyExpenseFilter(next)
                },
            )
        }

        state.selectedShift?.let { shift ->
            ShiftDetailSheet(
                session = shift,
                today = state.today,
                isTablet = isTablet,
                isPrinting = state.isPrintingShift,
                colors = colors,
                onDismiss = onCloseDetailSheets,
                onOpenExpensesForShift = onOpenExpensesForShift,
                onPrintReport = onPrintShiftReport,
                onRequestForceClose = onRequestForceClose,
            )
        }

        state.selectedExpense?.let { expense ->
            ExpenseDetailSheet(
                expense = expense,
                today = state.today,
                isTablet = isTablet,
                colors = colors,
                onDismiss = onCloseDetailSheets,
                onOpenShift = onOpenShiftById,
            )
        }

        state.forceCloseTarget?.let { target ->
            ForceCloseShiftDialog(
                session = target,
                isClosing = state.isForceClosing,
                errorMessage = state.forceCloseError,
                colors = colors,
                onDismiss = onDismissForceClose,
                onConfirm = onConfirmForceClose,
            )
        }
    }
}

@Composable
private fun KasHarianHeader(
    state: KasHarianUiState,
    isTablet: Boolean,
    gutter: Dp,
    isScrolled: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onSelectTab: (KasHarianTab) -> Unit,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().testTag("kas-harian-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (state.searchOpen) {
                KasHarianSearchRow(
                    isTablet = isTablet,
                    gutter = gutter,
                    query = state.query,
                    colors = colors,
                    onQueryChange = onQueryChange,
                    onClose = onCloseSearch,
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
                        testTag = "kas-harian-back",
                    )
                    Text(
                        text = "Kas harian",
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
                        description = "Cari kasir atau pengeluaran",
                        tint = colors.teksKedua,
                        colors = colors,
                        onClick = onOpenSearch,
                        testTag = "kas-harian-search-open",
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Sliders,
                        description = if (state.activeHasFilterDot) "Filter, ada filter aktif" else "Filter",
                        tint = colors.teks,
                        colors = colors,
                        showDot = state.activeHasFilterDot,
                        onClick = onOpenFilter,
                        testTag = "kas-harian-filter-btn",
                    )
                }
            }

            // Tab bergaris bawah 48dp
            Box(modifier = Modifier.fillMaxWidth().height(49.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.garisHeader),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = gutter),
                    horizontalArrangement = if (isTablet) Arrangement.spacedBy(28.dp) else Arrangement.Start,
                ) {
                    KasHarianTab.entries.forEach { tab ->
                        KasHarianTabItem(
                            tab = tab,
                            selected = state.activeTab == tab,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onSelect = { onSelectTab(tab) },
                            onSwitch = { onSelectTab(tab.other) },
                            modifier = if (isTablet) Modifier else Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KasHarianSearchRow(
    isTablet: Boolean,
    gutter: Dp,
    query: String,
    colors: DagaraColorTokens,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
            .padding(horizontal = gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) colors.fokus else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                )
                .testTag("kas-harian-search-field"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = KeuanganIcons.Search,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.padding(start = 12.dp).size(20.dp),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                interactionSource = interactionSource,
                textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
                cursorBrush = SolidColor(colors.fokus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp)
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            onClose()
                            true
                        } else false
                    }
                    .testTag("kas-harian-search-input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Cari kasir atau pengeluaran",
                                style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Tutup pencarian" }
                    .testTag("kas-harian-search-close"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KeuanganIcons.Close,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun KasHarianTabItem(
    tab: KasHarianTab,
    selected: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: () -> Unit,
    onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 200),
        label = "kas_harian_tab_indicator",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            )
            .onPreviewKeyEvent { event ->
                val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                if (event.type == KeyEventType.KeyDown && arrow) {
                    onSwitch()
                    true
                } else false
            }
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 2.dp)
            .testTag("kas-harian-tab-${tab.key}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tab.label,
            style = keuanganTextStyle(
                15.sp,
                22.sp,
                FontWeight.SemiBold,
                if (selected || pressed) colors.teks else colors.teksKedua,
            ),
            maxLines = 1,
        )
        Box(
            modifier = Modifier.matchParentSize().offset(y = 1.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .graphicsLayer {
                        scaleX = scale
                        transformOrigin = TransformOrigin.Center
                    }
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(colors.tautan),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShiftTabContent(
    state: KasHarianUiState,
    gutter: Dp,
    isTablet: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onRemoveChip: (String) -> Unit,
    onResetFilter: () -> Unit,
    onShowAllDates: () -> Unit,
    onShiftClick: (CashSession) -> Unit,
) {
    val filter = state.shiftFilter
    val filteredNoQuery = remember(state.allPeriodShifts, filter) {
        filterShifts(state.allPeriodShifts, filter, "")
    }
    val list = remember(state.allPeriodShifts, filter, state.query) {
        filterShifts(state.allPeriodShifts, filter, state.query)
    }
    val isGrouped = filter.sort == ShiftSortOrder.TERBARU
    val groups = remember(list, state.today, isGrouped) {
        if (isGrouped) groupShiftsByDay(list, state.today) else emptyList()
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.period != KasPeriodPreset.BULAN_INI) {
                add("period" to formatPeriodChipLabel(filter.period, filter.startDate, filter.endDate))
            }
            if (filter.status != ShiftStatusFilter.SEMUA) {
                add("status" to filter.status.label)
            }
            if (filter.cashierUserId != null) {
                add("cashier" to (filter.cashierName ?: "Kasir"))
            }
        }
    }
    val openCount = filteredNoQuery.count { it.isOpenShift() }
    val shortCount = filteredNoQuery.count { !it.isOpenShift() && it.differenceAmount() < 0L }
    val totalCash = filteredNoQuery.sumOf { it.displayCashAmount() }
    val rangeLabel = formatDateRangeLabel(filter.period, filter.startDate, filter.endDate, state.today)
    val summaryMeta = buildString {
        append("${filteredNoQuery.size} shift")
        if (openCount > 0) append(" · $openCount buka")
        if (shortCount > 0) append(" · $shortCount kurang")
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = if (isTablet) 48.dp else 32.dp),
    ) {
        if (activeChips.isNotEmpty()) {
            item(key = "shift-chips") {
                ActiveFilterChipsRow(
                    chips = activeChips,
                    gutter = gutter,
                    colors = colors,
                    onRemove = onRemoveChip,
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
        when {
            state.shiftLoading && state.allPeriodShifts.isEmpty() -> {
                item(key = "shift-skeleton") {
                    SkeletonCard(count = 3, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                }
            }
            !state.shiftError.isNullOrBlank() && state.allPeriodShifts.isEmpty() -> {
                item(key = "shift-error") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Alert,
                        title = "Shift belum bisa dimuat",
                        message = state.shiftError,
                        actionLabel = "Coba lagi",
                        onAction = onResetFilter,
                        colors = colors,
                    )
                }
            }
            filteredNoQuery.isEmpty() -> {
                item(key = "shift-empty") {
                    val hasOtherFilter = filter.hasActiveChips()
                    val title = when {
                        hasOtherFilter -> "Tidak ada shift yang cocok"
                        filter.period == KasPeriodPreset.HARI_INI -> "Belum ada shift hari ini"
                        else -> "Belum ada shift"
                    }
                    val message = if (hasOtherFilter) "Coba ganti atau hapus filternya."
                    else "Shift muncul di sini setelah kasir membuka shift di aplikasi kasir."
                    val actionLabel = when {
                        filter.status != ShiftStatusFilter.SEMUA || filter.cashierUserId != null -> "Hapus filter"
                        filter.period != KasPeriodPreset.SEMUA -> "Lihat semua tanggal"
                        else -> null
                    }
                    EmptyStateBlock(
                        icon = KeuanganIcons.ClipCheck,
                        title = title,
                        message = message,
                        actionLabel = actionLabel,
                        onAction = {
                            if (filter.status != ShiftStatusFilter.SEMUA || filter.cashierUserId != null) onResetFilter()
                            else onShowAllDates()
                        },
                        colors = colors,
                    )
                }
            }
            list.isEmpty() -> {
                item(key = "shift-no-hit") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada hasil untuk \"${state.query.trim()}\"",
                        message = "Periksa ejaannya atau cari dengan kata lain.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                    )
                }
            }
            else -> {
                item(key = "shift-summary") {
                    SummaryOneRow(
                        leftLabel = "Total kas",
                        leftSub = rangeLabel,
                        rightAmount = formatRupiahFull(totalCash),
                        rightSub = summaryMeta,
                        gutter = gutter,
                        colors = colors,
                        testTag = "kas-harian-shift-summary",
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if (isGrouped) {
                    groups.forEach { group ->
                        stickyHeader(key = "shift-day-${group.dateKey}") {
                            DayGroupStickyHeader(
                                label = group.label,
                                trailing = group.trailingLabel,
                                gutter = gutter,
                                colors = colors,
                            )
                        }
                        item(key = "shift-group-card-${group.dateKey}") {
                            Box(modifier = Modifier.padding(horizontal = gutter).padding(bottom = 16.dp)) {
                                ListCard(colors = colors) {
                                    group.items.forEachIndexed { idx, session ->
                                        if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                        ShiftRow(
                                            session = session,
                                            grouped = true,
                                            today = state.today,
                                            isTablet = isTablet,
                                            colors = colors,
                                            onClick = { onShiftClick(session) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "shift-flat-list") {
                        Box(modifier = Modifier.padding(horizontal = gutter)) {
                            ListCard(colors = colors) {
                                list.forEachIndexed { idx, session ->
                                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                    ShiftRow(
                                        session = session,
                                        grouped = false,
                                        today = state.today,
                                        isTablet = isTablet,
                                        colors = colors,
                                        onClick = { onShiftClick(session) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (!state.shiftFullyLoaded) {
                    item(key = "shift-partial-note") {
                        Text(
                            text = "Menampilkan ${state.allPeriodShifts.size} dari ${state.shiftTotalFromServer} shift.",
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpenseTabContent(
    state: KasHarianUiState,
    gutter: Dp,
    isTablet: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onRemoveChip: (String) -> Unit,
    onResetFilter: () -> Unit,
    onShowAllDates: () -> Unit,
    onExpenseClick: (CashExpense) -> Unit,
) {
    val filter = state.expenseFilter
    val filteredNoQuery = remember(state.allPeriodExpenses, filter) {
        filterExpenses(state.allPeriodExpenses, filter, "")
    }
    val list = remember(state.allPeriodExpenses, filter, state.query) {
        filterExpenses(state.allPeriodExpenses, filter, state.query)
    }
    val isGrouped = filter.sort == ExpenseSortOrder.TERBARU
    val groups = remember(list, state.today, isGrouped) {
        if (isGrouped) groupExpensesByDay(list, state.today) else emptyList()
    }
    val activeChips = remember(filter) {
        buildList {
            if (filter.period != KasPeriodPreset.BULAN_INI) {
                add("period" to formatPeriodChipLabel(filter.period, filter.startDate, filter.endDate))
            }
            if (filter.category != null) {
                add("category" to filter.category)
            }
            if (filter.cashierUserId != null) {
                add("cashier" to (filter.cashierName ?: "Kasir"))
            }
            if (filter.sessionId != null) {
                add("session" to (filter.sessionLabel ?: "Shift"))
            }
        }
    }
    val totalAmount = filteredNoQuery.fold(BigDecimal.ZERO) { acc, e -> acc.add(e.amount) }.toLong()
    val rangeLabel = formatDateRangeLabel(filter.period, filter.startDate, filter.endDate, state.today)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = if (isTablet) 24.dp else 16.dp, bottom = if (isTablet) 48.dp else 32.dp),
    ) {
        if (activeChips.isNotEmpty()) {
            item(key = "exp-chips") {
                ActiveFilterChipsRow(
                    chips = activeChips,
                    gutter = gutter,
                    colors = colors,
                    onRemove = onRemoveChip,
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
        when {
            state.expenseLoading && state.allPeriodExpenses.isEmpty() -> {
                item(key = "exp-skeleton") {
                    SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                }
            }
            !state.expenseError.isNullOrBlank() && state.allPeriodExpenses.isEmpty() -> {
                item(key = "exp-error") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Alert,
                        title = "Pengeluaran belum bisa dimuat",
                        message = state.expenseError,
                        actionLabel = "Coba lagi",
                        onAction = onResetFilter,
                        colors = colors,
                    )
                }
            }
            filteredNoQuery.isEmpty() -> {
                item(key = "exp-empty") {
                    val hasOtherFilter = filter.hasActiveChips()
                    val title = when {
                        hasOtherFilter -> "Tidak ada pengeluaran yang cocok"
                        filter.period == KasPeriodPreset.HARI_INI -> "Belum ada pengeluaran hari ini"
                        else -> "Belum ada pengeluaran"
                    }
                    val message = if (hasOtherFilter) "Coba ganti atau hapus filternya."
                    else "Pengeluaran dicatat kasir dari shift yang sedang buka."
                    val actionLabel = when {
                        filter.category != null || filter.cashierUserId != null || filter.sessionId != null -> "Hapus filter"
                        filter.period != KasPeriodPreset.SEMUA -> "Lihat semua tanggal"
                        else -> null
                    }
                    EmptyStateBlock(
                        icon = KeuanganIcons.Wallet,
                        title = title,
                        message = message,
                        actionLabel = actionLabel,
                        onAction = {
                            if (filter.category != null || filter.cashierUserId != null || filter.sessionId != null) {
                                onResetFilter()
                            } else {
                                onShowAllDates()
                            }
                        },
                        colors = colors,
                    )
                }
            }
            list.isEmpty() -> {
                item(key = "exp-no-hit") {
                    EmptyStateBlock(
                        icon = KeuanganIcons.Search,
                        title = "Tidak ada hasil untuk \"${state.query.trim()}\"",
                        message = "Periksa ejaannya atau cari dengan kata lain.",
                        actionLabel = null,
                        onAction = null,
                        colors = colors,
                    )
                }
            }
            else -> {
                item(key = "exp-summary") {
                    SummaryOneRow(
                        leftLabel = "Total pengeluaran",
                        leftSub = rangeLabel,
                        rightAmount = formatRupiahFull(totalAmount),
                        rightSub = "${filteredNoQuery.size} catatan",
                        gutter = gutter,
                        colors = colors,
                        testTag = "kas-harian-expense-summary",
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if (isGrouped) {
                    groups.forEach { group ->
                        stickyHeader(key = "exp-day-${group.dateKey}") {
                            DayGroupStickyHeader(
                                label = group.label,
                                trailing = group.trailingLabel,
                                gutter = gutter,
                                colors = colors,
                            )
                        }
                        item(key = "exp-group-card-${group.dateKey}") {
                            Box(modifier = Modifier.padding(horizontal = gutter).padding(bottom = 16.dp)) {
                                ListCard(colors = colors) {
                                    group.items.forEachIndexed { idx, expense ->
                                        if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                        ExpenseRow(
                                            expense = expense,
                                            grouped = true,
                                            today = state.today,
                                            isTablet = isTablet,
                                            colors = colors,
                                            onClick = { onExpenseClick(expense) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "exp-flat-list") {
                        Box(modifier = Modifier.padding(horizontal = gutter)) {
                            ListCard(colors = colors) {
                                list.forEachIndexed { idx, expense ->
                                    if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                    ExpenseRow(
                                        expense = expense,
                                        grouped = false,
                                        today = state.today,
                                        isTablet = isTablet,
                                        colors = colors,
                                        onClick = { onExpenseClick(expense) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (!state.expenseFullyLoaded) {
                    item(key = "exp-partial-note") {
                        Text(
                            text = "Menampilkan ${state.allPeriodExpenses.size} dari ${state.expenseTotalFromServer} catatan.",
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

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    colors: DagaraColorTokens,
    showDot: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(colors.headerSidebarBilahBawah)
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(colors.tautan)
                    .testTag("kas-harian-filter-dot"),
            )
        }
    }
}

@Preview(name = "Kas harian Shift - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun KasHarianShiftPhoneLightPreview() {
    KasHarianScreen(
        state = sampleKasHarianUiState(),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
        onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
        onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
        onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
        onPrintShiftReport = {}, onDismissFeedback = {}, colors = LightDagaraColors,
    )
}

@Preview(name = "Kas harian Pengeluaran - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun KasHarianExpensePhoneDarkPreview() {
    KasHarianScreen(
        state = sampleKasHarianUiState().copy(activeTab = KasHarianTab.PENGELUARAN),
        onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
        onApplyShiftFilter = {}, onApplyExpenseFilter = {}, onRemoveShiftChip = {}, onRemoveExpenseChip = {},
        onResetActiveFilter = {}, onShowAllDates = {}, onShiftClick = {}, onExpenseClick = {},
        onOpenShiftById = {}, onOpenExpensesForShift = {}, onCloseDetailSheets = {},
        onRequestForceClose = {}, onDismissForceClose = {}, onConfirmForceClose = { _, _ -> },
        onPrintShiftReport = {}, onDismissFeedback = {}, colors = DarkDagaraColors,
    )
}
