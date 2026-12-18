package id.dagara.app.ui.produk

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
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
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Halaman Produk pemilik (dulu Stok). Stateless; data dan navigasi dari [ProdukRoute].
 * Header, sidebar, rel, dan bilah bawah memakai shell Beranda.
 */
@Composable
internal fun ProdukScreen(
    state: ProdukUiState,
    onAction: (ProdukActionId) -> Unit,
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
    initialKategoriSatuanOpen: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    val collapsedTitleThresholdPx = with(density) { 48.dp.toPx() }
    var showKategoriSatuan by rememberSaveable { mutableStateOf(initialKategoriSatuanOpen) }

    val handleAction: (ProdukActionId) -> Unit = { action ->
        if (action == ProdukActionId.CATEGORIES_AND_UNITS) {
            showKategoriSatuan = true
        } else {
            onAction(action)
        }
    }

    OwnerBerandaShell(
        userName = state.userName,
        role = state.role,
        storeName = state.storeName,
        activeSidebarItem = OwnerSidebarActiveItem.STOK,
        activeBottomTab = DashboardNavDestination.STOK,
        headerTitle = "Produk",
        headerSubtitleTablet = null,
        isScrolled = scrollState.value > shadowThresholdPx,
        showCollapsedTitleOnPhone = scrollState.value > collapsedTitleThresholdPx,
        isPrinterConfigured = state.isPrinterConfigured,
        hasUnreadNotifications = false,
        showPrimaryAddAction = true,
        isLandscapeSidebarCollapsed = isLandscapeSidebarCollapsed,
        onToggleLandscapeSidebarCollapsed = onToggleLandscapeSidebarCollapsed,
        onAddClick = { onAction(ProdukActionId.ADD_PRODUCT) },
        onSwitchTenant = onSwitchTenant,
        onSelectPrimaryTab = onSelectPrimaryTab,
        onSettingsClick = onSettingsClick,
        onLockScreenClick = onLockScreenClick,
        onProfileClick = onProfileClick,
        onLogoutConfirm = onLogoutConfirm,
        colors = colors,
        initialDrawerOpen = initialDrawerOpen,
        modifier = modifier.testTag("produk-screen"),
        showNotificationBell = false,
        tabletAddAction = {
            ProdukAddProductButton(colors = colors, onClick = { onAction(ProdukActionId.ADD_PRODUCT) })
        },
        phoneFloatingAction = {
            ProdukAddProductFab(colors = colors, onClick = { onAction(ProdukActionId.ADD_PRODUCT) })
        },
        overlayContent = { layoutMode ->
            val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
            AppAlert(
                type = AlertType.Error,
                title = "Gagal memuat produk",
                message = state.error.orEmpty(),
                actionLabel = "Coba lagi",
                isRetrying = state.loading,
                onAction = onRetryError,
                onDismiss = onDismissError,
                visible = !state.error.isNullOrBlank(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    // HP: di atas bilah bawah 64 + FAB 56 + jarak 16 + 16.
                    .padding(start = 16.dp, end = 16.dp, bottom = if (isPhone) 152.dp else 24.dp),
            )
            ProdukKategoriSatuanSheet(
                visible = showKategoriSatuan,
                isPhone = isPhone,
                colors = colors,
                onDismiss = { showKategoriSatuan = false },
                onSelect = onAction,
            )
        },
    ) { layoutMode, _ ->
        val body: @Composable () -> Unit = {
            ProdukBody(
                state = state,
                layoutMode = layoutMode,
                scrollState = scrollState,
                colors = colors,
                reduceMotion = reduceMotion,
                onAction = handleAction,
            )
        }
        if (onRefresh != null) {
            RefreshableContent(
                isRefreshing = state.loading && !state.summaryLoading,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) { body() }
        } else {
            body()
        }
    }
}

@Composable
private fun ProdukBody(
    state: ProdukUiState,
    layoutMode: OwnerBerandaLayoutMode,
    scrollState: ScrollState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onAction: (ProdukActionId) -> Unit,
) {
    val groups = remember { buildProdukMenuGroups() }
    val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .testTag("produk-isi"),
    ) {
        if (isPhone) {
            // Judul besar ikut tergulir; disembunyikan dari pembaca layar karena judul header sudah dibacakan.
            Text(
                text = "Produk",
                style = produkTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    letterSpacing = (-0.02).em,
                ),
                modifier = Modifier
                    .padding(start = ProdukDimens.tepiHP, end = ProdukDimens.tepiHP, top = 4.dp, bottom = 16.dp)
                    // Hanya tag uji yang tersisa; pembaca layar tidak membacanya.
                    .clearAndSetSemantics { testTag = "produk-judul-besar" },
            )
            Column(
                modifier = Modifier.padding(
                    start = ProdukDimens.tepiHP,
                    end = ProdukDimens.tepiHP,
                    bottom = ProdukDimens.ruangBawahHP,
                ),
                verticalArrangement = Arrangement.spacedBy(ProdukDimens.jarakBagianHP),
            ) {
                ProdukSummaryCard(
                    state = state,
                    isTablet = false,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onCellClick = onAction,
                )
                groups.forEach { group ->
                    ProdukMenuGroup(group = group, isTablet = false, colors = colors, onRowClick = onAction)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                    .fillMaxWidth()
                    .padding(
                        start = ProdukDimens.tepiTablet,
                        end = ProdukDimens.tepiTablet,
                        top = ProdukDimens.isiAtasTablet,
                        bottom = ProdukDimens.isiBawahTablet,
                    )
                    .testTag("produk-isi-tablet"),
                verticalArrangement = Arrangement.spacedBy(ProdukDimens.jarakBagianTablet),
            ) {
                ProdukSummaryCard(
                    state = state,
                    isTablet = true,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onCellClick = onAction,
                )
                if (layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ProdukDimens.jarakKolomMendatar),
                        verticalAlignment = Alignment.Top,
                    ) {
                        groups.forEach { group ->
                            ProdukMenuGroup(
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
                        ProdukMenuGroup(group = group, isTablet = true, colors = colors, onRowClick = onAction)
                    }
                }
            }
        }
    }
}

/** FAB HP: bundar 56, ikon + 24, latar tombol hijau, bayangan; dibacakan "Tambah produk". */
@Composable
internal fun ProdukAddProductFab(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Tambah produk",
    testTag: String = "produk-fab",
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(ProdukDimens.fab)
            .shadow(elevation = 6.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ProdukIcons.Plus,
            contentDescription = null,
            tint = colors.teksTombolHijau,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Tombol tablet: tampak tinggi 44 sudut 10, isi 12/16, ikon 20 jarak 6, 15/22 tebal 600; area sentuh 48. */
@Composable
internal fun ProdukAddProductButton(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("produk-tambah-tablet"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(ProdukDimens.tombolTambahTablet)
                .clip(RoundedCornerShape(10.dp))
                .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
                .padding(start = 12.dp, end = 16.dp)
                .testTag("produk-tambah-tablet-tampak"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = ProdukIcons.Plus,
                contentDescription = null,
                tint = colors.teksTombolHijau,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Tambah produk",
                style = produkTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teksTombolHijau,
                ),
                maxLines = 1,
            )
        }
    }
}

@Preview(name = "Produk - HP terang (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun ProdukPhoneLightPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = LightDagaraColors)
}

@Preview(name = "Produk - HP gelap (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun ProdukPhoneDarkPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = DarkDagaraColors)
}

@Preview(name = "Produk - HP memuat (390x844)", widthDp = 390, heightDp = 844)
@Composable
internal fun ProdukPhoneLoadingPreview() {
    ProdukScreen(
        state = sampleProdukUiState().copy(activeProductsCount = null, lowStockCount = null, loading = true),
        onAction = {},
        colors = LightDagaraColors,
    )
}

@Preview(name = "Produk - tablet tegak terang (820x1180)", widthDp = 820, heightDp = 1180)
@Composable
internal fun ProdukTabletPortraitLightPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = LightDagaraColors)
}

@Preview(name = "Produk - tablet tegak gelap (820x1180)", widthDp = 820, heightDp = 1180)
@Composable
internal fun ProdukTabletPortraitDarkPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = DarkDagaraColors)
}

@Preview(name = "Produk - tablet mendatar terang (1180x820)", widthDp = 1180, heightDp = 820)
@Composable
internal fun ProdukTabletLandscapeLightPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = LightDagaraColors)
}

@Preview(name = "Produk - tablet mendatar gelap (1180x820)", widthDp = 1180, heightDp = 820)
@Composable
internal fun ProdukTabletLandscapeDarkPreview() {
    ProdukScreen(state = sampleProdukUiState(), onAction = {}, colors = DarkDagaraColors)
}
