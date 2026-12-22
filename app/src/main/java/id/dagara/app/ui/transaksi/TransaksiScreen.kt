package id.dagara.app.ui.transaksi

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.OwnerBerandaShell
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.dashboard.owner.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.KeuanganTabBar
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.components.TransaksiPurchaseRow
import id.dagara.app.ui.transaksi.components.TransaksiSaleRow

@Composable
internal fun TransaksiScreen(
    state: TransaksiUiState,
    onSelectTab: (TransaksiTab) -> Unit,
    onToggleHideAmounts: () -> Unit,
    onViewSalesHistory: () -> Unit,
    onViewPurchasesHistory: () -> Unit,
    onSaleClick: (String) -> Unit,
    onPurchaseClick: (String) -> Unit,
    onAddIncomingGoods: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    onRetryError: () -> Unit = {},
    onDismissError: () -> Unit = {},
    toastMessage: String? = null,
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLockScreenClick: (() -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    onLogoutConfirm: () -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    val activeTab = if (!state.canViewPurchases) TransaksiTab.PENJUALAN else state.selectedTab
    val showBarangMasukAction = state.canViewPurchases && activeTab == TransaksiTab.PEMBELIAN
    val activeError = if (activeTab == TransaksiTab.PENJUALAN) state.salesError else state.purchasesError
    val activeLoading = if (activeTab == TransaksiTab.PENJUALAN) state.salesLoading else state.purchasesLoading

    OwnerBerandaShell(
        userName = state.userName,
        role = state.role,
        storeName = state.storeName,
        activeSidebarItem = OwnerSidebarActiveItem.TRANSAKSI,
        activeBottomTab = DashboardNavDestination.TRANSAKSI,
        headerTitle = "Transaksi",
        headerSubtitleTablet = null,
        isScrolled = scrollState.value > shadowThresholdPx,
        showCollapsedTitleOnPhone = true,
        isPrinterConfigured = state.isPrinterConfigured,
        hasUnreadNotifications = false,
        showPrimaryAddAction = showBarangMasukAction,
        phoneFloatingActionBottomPadding = 12.dp, // 12dp di atas bilah bawah 84dp = 96dp dari bawah layar
        isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
        onAddClick = onAddIncomingGoods,
        onSwitchTenant = onSwitchTenant,
        onSelectPrimaryTab = onSelectPrimaryTab,
        onSettingsClick = onSettingsClick,
        onLockScreenClick = onLockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogoutConfirm,
        colors = colors,
        showNotificationBell = false,
        headerTrailingActions = {
            EyeToggleHeaderButton(
                hidden = state.hideAmounts,
                colors = colors,
                onClick = onToggleHideAmounts,
            )
        },
        headerBottomContent = {
            val tabs = if (state.canViewPurchases) TransaksiTab.entries else listOf(TransaksiTab.PENJUALAN)
            val isPhoneHeader = false
            TransaksiTabBarHost(
                tabs = tabs,
                activeTab = activeTab,
                reduceMotion = reduceMotion,
                colors = colors,
                onSelect = onSelectTab,
            )
            @Suppress("UNUSED_VARIABLE") val unused = isPhoneHeader
        },
        tabletAddAction = {
            Button(
                onClick = onAddIncomingGoods,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.tombolHijau,
                    contentColor = colors.teksTombolHijau,
                ),
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("transaksi-header-barang-masuk-btn"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Barang masuk",
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teksTombolHijau),
                )
            }
        },
        phoneFloatingAction = {
            BarangMasukExtendedFab(
                colors = colors,
                onClick = onAddIncomingGoods,
            )
        },
        overlayContent = { layoutMode ->
            if (!toastMessage.isNullOrBlank()) {
                KeuanganToast(
                    message = toastMessage,
                    isTablet = layoutMode != OwnerBerandaLayoutMode.PHONE,
                    colors = colors,
                    testTag = "transaksi-toast",
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            AppAlert(
                type = AlertType.Error,
                title = "Gagal memuat transaksi",
                message = activeError.orEmpty(),
                actionLabel = "Coba lagi",
                isRetrying = activeLoading,
                onAction = onRetryError,
                onDismiss = onDismissError,
                visible = !activeError.isNullOrBlank(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            )
        },
        modifier = modifier.testTag("transaksi-screen"),
    ) { layoutMode, contentBottomPadding ->
        val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
        val gutter = if (isPhone) 16.dp else 32.dp

        val bodyContent: @Composable () -> Unit = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopStart,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 944.dp)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(
                            top = if (isPhone) 16.dp else 24.dp,
                            bottom = if (isPhone && showBarangMasukAction) 120.dp else contentBottomPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    if (activeTab == TransaksiTab.PENJUALAN) {
                        TransaksiSalesTabBody(
                            state = state,
                            isTablet = !isPhone,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onViewHistory = onViewSalesHistory,
                            onSaleClick = onSaleClick,
                        )
                    } else {
                        TransaksiPurchasesTabBody(
                            state = state,
                            isTablet = !isPhone,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onViewHistory = onViewPurchasesHistory,
                            onPurchaseClick = onPurchaseClick,
                        )
                    }
                }
            }
        }

        if (onRefresh != null) {
            RefreshableContent(
                isRefreshing = activeLoading && (
                    if (activeTab == TransaksiTab.PENJUALAN) state.salesLoaded else state.purchasesLoaded
                    ),
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) { bodyContent() }
        } else {
            bodyContent()
        }
    }
}

@Composable
private fun TransaksiTabBarHost(
    tabs: List<TransaksiTab>,
    activeTab: TransaksiTab,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: (TransaksiTab) -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) 32.dp else 16.dp
        KeuanganTabBar(
            tabs = tabs,
            activeTab = activeTab,
            labelOf = { it.label },
            keyOf = { it.key },
            testTagPrefix = "transaksi",
            isTablet = isTablet,
            gutter = gutter,
            reduceMotion = reduceMotion,
            colors = colors,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun TransaksiSalesTabBody(
    state: TransaksiUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onViewHistory: () -> Unit,
    onSaleClick: (String) -> Unit,
) {
    val summaryAmount = formatSummaryAmountOrHidden(state.salesSummary, state.isOffline, state.hideAmounts)
    val summarySub = when {
        state.salesSummary != null && !state.isOffline -> formatHistoryCountSubtitle(
            count = state.salesSummary.transactionCount,
            unit = "struk",
            voidedCount = state.salesSummary.voidedCount,
        )
        state.salesCountFallback != null -> formatHistoryCountSubtitle(state.salesCountFallback, "struk")
        else -> ""
    }

    SummaryOneRow(
        leftLabel = "Penjualan hari ini",
        leftSub = formatDateWithYear(state.today),
        rightAmount = summaryAmount ?: "",
        rightSub = summarySub,
        gutter = gutter,
        colors = colors,
        testTag = "transaksi-sales-summary",
        isLoading = state.salesLoading && !state.salesLoaded,
        leftSubIsLoading = false,
        reduceMotion = reduceMotion,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RecentSectionHeader(
            title = "Transaksi terbaru",
            showViewHistory = state.recentSales.isNotEmpty() || state.salesLoaded,
            gutter = gutter,
            colors = colors,
            onViewHistory = onViewHistory,
            testTag = "transaksi-view-sales-history",
        )
        when {
            state.salesLoading && !state.salesLoaded -> SkeletonCard(
                count = 4,
                gutter = gutter,
                colors = colors,
                reduceMotion = reduceMotion,
            )
            state.recentSales.isEmpty() -> EmptyStateBlock(
                icon = Icons.Outlined.ReceiptLong,
                title = "Belum ada penjualan",
                message = "Struk muncul di sini setelah kasir mencatat transaksi.",
                actionLabel = null,
                onAction = null,
                colors = colors,
            )
            else -> Box(modifier = Modifier.padding(horizontal = gutter)) {
                ListCard(colors = colors) {
                    state.recentSales.forEachIndexed { index, tx ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        TransaksiSaleRow(
                            transaction = tx,
                            today = state.today,
                            showDateTile = true,
                            isTablet = isTablet,
                            colors = colors,
                            onClick = { onSaleClick(tx.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransaksiPurchasesTabBody(
    state: TransaksiUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onViewHistory: () -> Unit,
    onPurchaseClick: (String) -> Unit,
) {
    val summaryAmount = formatSummaryAmountOrHidden(state.purchasesSummary, state.isOffline, state.hideAmounts)
    val summarySub = when {
        state.purchasesSummary != null && !state.isOffline -> formatHistoryCountSubtitle(
            count = state.purchasesSummary.transactionCount,
            unit = "nota",
            voidedCount = state.purchasesSummary.voidedCount,
        )
        state.purchasesCountFallback != null -> formatHistoryCountSubtitle(state.purchasesCountFallback, "nota")
        else -> ""
    }
    val monthRangeLabel = formatDateRangeLabel(
        period = KeuanganPeriodPreset.BULAN_INI,
        customStart = state.today.withDayOfMonth(1),
        customEnd = state.today,
        today = state.today,
    )

    SummaryOneRow(
        leftLabel = "Pembelian bulan ini",
        leftSub = monthRangeLabel,
        rightAmount = summaryAmount ?: "",
        rightSub = summarySub,
        gutter = gutter,
        colors = colors,
        testTag = "transaksi-purchases-summary",
        isLoading = state.purchasesLoading && !state.purchasesLoaded,
        leftSubIsLoading = false,
        reduceMotion = reduceMotion,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RecentSectionHeader(
            title = "Pembelian terbaru",
            showViewHistory = state.recentPurchases.isNotEmpty() || state.purchasesLoaded,
            gutter = gutter,
            colors = colors,
            onViewHistory = onViewHistory,
            testTag = "transaksi-view-purchases-history",
        )
        when {
            state.purchasesLoading && !state.purchasesLoaded -> SkeletonCard(
                count = 4,
                gutter = gutter,
                colors = colors,
                reduceMotion = reduceMotion,
            )
            state.recentPurchases.isEmpty() -> EmptyStateBlock(
                icon = Icons.Outlined.LocalShipping,
                title = "Belum ada pembelian",
                message = "Nota barang masuk muncul di sini setelah dicatat.",
                actionLabel = null,
                onAction = null,
                colors = colors,
            )
            else -> Box(modifier = Modifier.padding(horizontal = gutter)) {
                ListCard(colors = colors) {
                    state.recentPurchases.forEachIndexed { index, purchase ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        TransaksiPurchaseRow(
                            purchase = purchase,
                            today = state.today,
                            showDateTile = true,
                            isTablet = isTablet,
                            colors = colors,
                            onClick = { onPurchaseClick(purchase.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSectionHeader(
    title: String,
    showViewHistory: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    onViewHistory: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = gutter + 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        if (showViewHistory) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onViewHistory)
                    .padding(start = 6.dp, top = 4.dp, bottom = 4.dp, end = 2.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Lihat riwayat",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                )
                Icon(
                    imageVector = KeuanganIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun EyeToggleHeaderButton(
    hidden: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val description = if (hidden) "Tampilkan angka" else "Sembunyikan angka"
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag("transaksi-eye-toggle"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = null,
            tint = if (pressed) colors.tautan else colors.teks,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun BarangMasukExtendedFab(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    Surface(
        color = colors.tombolHijau,
        contentColor = colors.teksTombolHijau,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .height(52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Catat barang masuk" }
            .testTag("transaksi-fab-barang-masuk"),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = colors.teksTombolHijau,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "Barang masuk",
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teksTombolHijau),
                maxLines = 1,
            )
        }
    }
}
