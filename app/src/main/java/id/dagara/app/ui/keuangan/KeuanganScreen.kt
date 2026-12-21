package id.dagara.app.ui.keuangan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.OwnerBerandaShell
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.components.KeuanganSummarySection
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Halaman hub Keuangan pemilik. Stateless; data & navigasi dari [KeuanganRoute].
 * Shell, header putih, sidebar, rel, dan bilah bawah memakai shell Beranda.
 */
@Composable
internal fun KeuanganScreen(
    state: KeuanganUiState,
    onAction: (KeuanganActionId) -> Unit,
    modifier: Modifier = Modifier,
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onSwitchTenant: (() -> Unit)? = null,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLockScreenClick: (() -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    onLogoutConfirm: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onDismissError: () -> Unit = {},
    onRetryError: () -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    initialDrawerOpen: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    // SPESIFIKASI Perilaku: judul kecil muncul di header setelah gulir 24dp.
    val collapsedTitleThresholdPx = with(density) { 24.dp.toPx() }

    OwnerBerandaShell(
        userName = state.userName,
        role = state.role,
        storeName = state.storeName,
        activeSidebarItem = OwnerSidebarActiveItem.KEUANGAN,
        activeBottomTab = DashboardNavDestination.KEUANGAN,
        headerTitle = "Keuangan",
        headerSubtitleTablet = null,
        isScrolled = scrollState.value > shadowThresholdPx,
        showCollapsedTitleOnPhone = scrollState.value > collapsedTitleThresholdPx,
        isPrinterConfigured = state.isPrinterConfigured,
        hasUnreadNotifications = false,
        showPrimaryAddAction = false,
        isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
        onAddClick = {},
        onSwitchTenant = onSwitchTenant,
        onSelectPrimaryTab = onSelectPrimaryTab,
        onSettingsClick = onSettingsClick,
        onLockScreenClick = onLockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogoutConfirm,
        colors = colors,
        initialDrawerOpen = initialDrawerOpen,
        modifier = modifier.testTag("keuangan-screen"),
        showNotificationBell = false,
        overlayContent = {
            AppAlert(
                type = AlertType.Error,
                title = "Gagal memuat keuangan",
                message = state.error.orEmpty(),
                actionLabel = "Coba lagi",
                isRetrying = state.loading,
                onAction = onRetryError,
                onDismiss = onDismissError,
                visible = !state.error.isNullOrBlank(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            )
        },
    ) { layoutMode, _ ->
        val body: @Composable () -> Unit = {
            KeuanganBody(
                state = state,
                layoutMode = layoutMode,
                scrollState = scrollState,
                colors = colors,
                reduceMotion = reduceMotion,
                onAction = onAction,
            )
        }
        if (onRefresh != null) {
            RefreshableContent(
                isRefreshing = state.loading && state.hasLoadedCash && state.hasLoadedDashboard,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) { body() }
        } else {
            body()
        }
    }
}

@Composable
private fun KeuanganBody(
    state: KeuanganUiState,
    layoutMode: OwnerBerandaLayoutMode,
    scrollState: ScrollState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onAction: (KeuanganActionId) -> Unit,
) {
    val groups = remember(state.capabilities) { buildKeuanganMenuGroups(state.capabilities) }
    val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE

    if (isPhone) {
        KeuanganPhoneBody(
            state = state,
            groups = groups,
            scrollState = scrollState,
            colors = colors,
            reduceMotion = reduceMotion,
            onAction = onAction,
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .testTag("keuangan-isi-tablet"),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = KeuanganDimens.lebarIsiMaks + KeuanganDimens.tepiTablet * 2)
                    .fillMaxWidth()
                    .padding(
                        start = KeuanganDimens.tepiTablet,
                        end = KeuanganDimens.tepiTablet,
                        top = KeuanganDimens.isiAtasTablet,
                        bottom = KeuanganDimens.isiBawahTablet,
                    ),
                verticalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakBagianTablet),
            ) {
                KeuanganSummarySection(
                    state = state,
                    isTablet = true,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onCardClick = onAction,
                )
                if (layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE && groups.size == 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakKolomMendatar),
                        verticalAlignment = Alignment.Top,
                    ) {
                        groups.forEach { group ->
                            KeuanganMenuGroup(
                                group = group,
                                isTablet = true,
                                colors = colors,
                                onRowClick = onAction,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    groups.forEach { group ->
                        KeuanganMenuGroup(
                            group = group,
                            isTablet = true,
                            colors = colors,
                            onRowClick = onAction,
                        )
                    }
                }
            }
        }
    }
}

/**
 * HP: bila isi muat di layar (`bodyHeight <= viewportHeight - 12dp`), rentang gulir dibatasi
 * sejauh `introHeight - 12dp` sehingga judul besar masuk ke balik header lalu isi menempel 12dp
 * di bawah header (snap ke penuh/atas bila dilepas di tengah). Bila isi lebih tinggi (mis. strip
 * Offline aktif atau font diperbesar), gulir berjalan normal.
 */
@Composable
private fun KeuanganPhoneBody(
    state: KeuanganUiState,
    groups: List<KeuanganMenuGroupModel>,
    scrollState: ScrollState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onAction: (KeuanganActionId) -> Unit,
) {
    val density = LocalDensity.current
    val stickGapPx = with(density) { 12.dp.roundToPx() }
    var introHeightPx by remember { mutableIntStateOf(0) }
    var bodyHeightPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeightPx = with(density) { maxHeight.roundToPx() }
        val bodyFits = bodyHeightPx > 0 && introHeightPx > 0 &&
            bodyHeightPx <= (viewportHeightPx - stickGapPx)
        val collapseRangePx = (introHeightPx - stickGapPx).coerceAtLeast(0)
        val bottomSpacerDp = if (bodyFits) {
            with(density) { (viewportHeightPx - bodyHeightPx - stickGapPx).coerceAtLeast(0).toDp() }
        } else {
            KeuanganDimens.ruangBawahHP
        }

        // Snap bila jari dilepas di tengah antara judul penuh dan judul menempel.
        LaunchedEffect(scrollState.isScrollInProgress, bodyFits, collapseRangePx, reduceMotion) {
            if (!bodyFits || collapseRangePx <= 0 || scrollState.isScrollInProgress) return@LaunchedEffect
            val y = scrollState.value
            if (y in 1 until collapseRangePx) {
                val target = if (y < collapseRangePx / 2) 0 else collapseRangePx
                if (reduceMotion) {
                    scrollState.scrollTo(target)
                } else {
                    scrollState.animateScrollTo(target)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .testTag("keuangan-isi"),
        ) {
            Text(
                text = "Keuangan",
                style = keuanganTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    letterSpacing = (-0.02).em,
                ),
                modifier = Modifier
                    .onSizeChanged { introHeightPx = it.height }
                    .padding(
                        start = KeuanganDimens.tepiHP,
                        end = KeuanganDimens.tepiHP,
                        top = 4.dp,
                        bottom = 16.dp,
                    )
                    .clearAndSetSemantics { testTag = "keuangan-judul-besar" },
            )
            Column(
                modifier = Modifier
                    .onSizeChanged { bodyHeightPx = it.height }
                    .padding(horizontal = KeuanganDimens.tepiHP),
                verticalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakBagianHP),
            ) {
                KeuanganSummarySection(
                    state = state,
                    isTablet = false,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onCardClick = onAction,
                )
                groups.forEach { group ->
                    KeuanganMenuGroup(
                        group = group,
                        isTablet = false,
                        colors = colors,
                        onRowClick = onAction,
                    )
                }
            }
            Spacer(modifier = Modifier.height(bottomSpacerDp))
        }
    }
}

@Composable
internal fun KeuanganMenuGroup(
    group: KeuanganMenuGroupModel,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onRowClick: (KeuanganActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().testTag("keuangan-grup-${group.key}")) {
        Text(
            text = group.title,
            style = keuanganTextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
            modifier = Modifier
                .padding(bottom = 12.dp)
                .semantics { heading() },
        )
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(KeuanganDimens.sudutKartu),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                group.rows.forEachIndexed { index, row ->
                    if (index > 0) {
                        HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    }
                    KeuanganMenuRow(
                        row = row,
                        isTablet = isTablet,
                        colors = colors,
                        onClick = { onRowClick(row.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun KeuanganMenuRow(
    row: KeuanganMenuRowModel,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (isTablet) KeuanganDimens.tinggiBarisTablet else KeuanganDimens.tinggiBarisHP)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = 12.dp,
                bottom = 12.dp,
            )
            .testTag("keuangan-baris-${row.id.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = row.icon,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(KeuanganDimens.ikonBaris),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = keuanganTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = row.subtitle,
                style = keuanganTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.teksKedua,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = KeuanganIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Preview(name = "Keuangan - HP terang (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun KeuanganPhoneLightPreview() {
    KeuanganScreen(state = sampleKeuanganUiState(), onAction = {}, colors = LightDagaraColors)
}

@Preview(name = "Keuangan - HP gelap (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun KeuanganPhoneDarkPreview() {
    KeuanganScreen(state = sampleKeuanganUiState(), onAction = {}, colors = DarkDagaraColors)
}

@Preview(name = "Keuangan - HP semua shift tutup (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun KeuanganPhoneAllClosedPreview() {
    KeuanganScreen(
        state = sampleKeuanganUiState().copy(
            openShiftCount = 0,
            openCashTotal = 0L,
            receivablesOverdueCount = 0L,
            payablesOverdueCount = 0L,
        ),
        onAction = {},
        colors = LightDagaraColors,
    )
}

@Preview(name = "Keuangan - tablet tegak terang (820x1180)", widthDp = 820, heightDp = 1180)
@Composable
internal fun KeuanganTabletPortraitLightPreview() {
    KeuanganScreen(state = sampleKeuanganUiState(), onAction = {}, colors = LightDagaraColors)
}

@Preview(name = "Keuangan - tablet mendatar gelap (1180x820)", widthDp = 1180, heightDp = 820)
@Composable
internal fun KeuanganTabletLandscapeDarkPreview() {
    KeuanganScreen(state = sampleKeuanganUiState(), onAction = {}, colors = DarkDagaraColors)
}
