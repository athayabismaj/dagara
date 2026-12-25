package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.RegisterShellSyncLayer
import id.dagara.app.ui.statussinkron.SyncButtonLayer
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlin.math.roundToInt

internal enum class OwnerBerandaLayoutMode {
    PHONE,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE,
}

internal fun resolveOwnerBerandaLayoutMode(widthDp: Dp): OwnerBerandaLayoutMode = when {
    widthDp < OwnerBerandaDimens.hpBreakpoint -> OwnerBerandaLayoutMode.PHONE
    widthDp < OwnerBerandaDimens.tabletLandscapeBreakpoint -> OwnerBerandaLayoutMode.TABLET_PORTRAIT
    else -> OwnerBerandaLayoutMode.TABLET_LANDSCAPE
}

@Composable
internal fun OwnerBerandaShell(
    userName: String,
    role: String,
    storeName: String,
    activeSidebarItem: OwnerSidebarActiveItem,
    activeBottomTab: DashboardNavDestination?,
    headerTitle: String,
    headerSubtitleTablet: String?,
    isScrolled: Boolean,
    showCollapsedTitleOnPhone: Boolean,
    isPrinterConfigured: Boolean,
    hasUnreadNotifications: Boolean,
    showPrimaryAddAction: Boolean,
    isLandscapeSidebarCollapsed: Boolean,
    onToggleLandscapeSidebarCollapsed: () -> Unit,
    onBellClick: () -> Unit = {},
    onBellAnchorChanged: (IntRect) -> Unit = {},
    onAddClick: () -> Unit,
    onSwitchTenant: (() -> Unit)?,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit,
    onSettingsClick: () -> Unit,
    onLockScreenClick: (() -> Unit)?,
    onProfileClick: () -> Unit,
    onLogoutConfirm: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
    initialDrawerOpen: Boolean = false,
    modifier: Modifier = Modifier,
    showNotificationBell: Boolean = true,
    /** Pengganti tombol tambah bawaan di header tablet (mis. "Tambah produk"). */
    tabletAddAction: (@Composable () -> Unit)? = null,
    /** Pengganti FAB bawaan di HP; diletakkan kanan bawah, 16 dari tepi dan [phoneFloatingActionBottomPadding] di atas bilah bawah. */
    phoneFloatingAction: (@Composable () -> Unit)? = null,
    phoneFloatingActionBottomPadding: Dp = 16.dp,
    headerTrailingActions: (@Composable RowScope.() -> Unit)? = null,
    headerBottomContent: (@Composable () -> Unit)? = null,
    overlayContent: @Composable BoxScope.(layoutMode: OwnerBerandaLayoutMode) -> Unit = {},
    content: @Composable (layoutMode: OwnerBerandaLayoutMode, contentBottomPadding: Dp) -> Unit,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    var overlayDrawerOpen by rememberSaveable(initialDrawerOpen) { mutableStateOf(initialDrawerOpen) }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    val destinationNavigator = LocalAdminDestinationNavigator.current

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar),
    ) {
        val layoutMode = resolveOwnerBerandaLayoutMode(maxWidth)
        val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
        val animMillis = if (reduceMotion) 0 else 220

        if (!isPhone && layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE && overlayDrawerOpen) {
            overlayDrawerOpen = false
        }

        BackHandler(enabled = (layoutMode != OwnerBerandaLayoutMode.TABLET_LANDSCAPE) && overlayDrawerOpen) {
            overlayDrawerOpen = false
        }

        val closeDrawerThen: (() -> Unit) -> () -> Unit = { action ->
            {
                overlayDrawerOpen = false
                action()
            }
        }

        val drawerWidth = when (layoutMode) {
            OwnerBerandaLayoutMode.PHONE -> minOf(OwnerBerandaDimens.sidebarHP, maxWidth * 0.84f)
            OwnerBerandaLayoutMode.TABLET_PORTRAIT -> OwnerBerandaDimens.sidebarTabletTegak
            OwnerBerandaLayoutMode.TABLET_LANDSCAPE -> OwnerBerandaDimens.sidebarTabletMendatar
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // Rel permanen di tablet tegak & sidebar ciut/penuh di tablet mendatar
            if (layoutMode == OwnerBerandaLayoutMode.TABLET_PORTRAIT) {
                OwnerSidebarPanel(
                    userName = userName,
                    role = role,
                    storeName = storeName,
                    activeItem = activeSidebarItem,
                    isPrinterConfigured = isPrinterConfigured,
                    colors = colors,
                    isPhone = false,
                    isRail = true,
                    showPrimaryTabs = true,
                    onToggleOrClose = { overlayDrawerOpen = true },
                    onSwitchTenant = onSwitchTenant,
                    onSelectPrimaryTab = onSelectPrimaryTab,
                    onSettingsClick = onSettingsClick,
                    onLockScreenClick = onLockScreenClick,
                    onProfileClick = onProfileClick,
                    onLogoutClick = { showLogoutDialog = true },
                    modifier = Modifier
                        .width(OwnerBerandaDimens.relTablet)
                        .testTag("owner-sidebar-rail"),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.garis)
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_START),
                )
            } else if (layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE) {
                val sidebarWidth by animateDpAsState(
                    targetValue = if (isLandscapeSidebarCollapsed) OwnerBerandaDimens.relTablet else OwnerBerandaDimens.sidebarTabletMendatar,
                    animationSpec = tween(durationMillis = animMillis),
                    label = "landscape_sidebar_width",
                )
                OwnerSidebarPanel(
                    userName = userName,
                    role = role,
                    storeName = storeName,
                    activeItem = activeSidebarItem,
                    isPrinterConfigured = isPrinterConfigured,
                    colors = colors,
                    isPhone = false,
                    isRail = isLandscapeSidebarCollapsed,
                    showPrimaryTabs = true,
                    onToggleOrClose = onToggleLandscapeSidebarCollapsed,
                    onSwitchTenant = onSwitchTenant,
                    onSelectPrimaryTab = onSelectPrimaryTab,
                    onSettingsClick = onSettingsClick,
                    onLockScreenClick = onLockScreenClick,
                    onProfileClick = onProfileClick,
                    onLogoutClick = { showLogoutDialog = true },
                    modifier = Modifier
                        .width(sidebarWidth)
                        .testTag(
                            if (isLandscapeSidebarCollapsed) "owner-sidebar-rail" else "owner-sidebar-full"
                        ),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.garis)
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_START),
                )
            }

            // Area kanan: header tetap + isi + bilah bawah HP
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                        OwnerBerandaTopHeader(
                            title = headerTitle,
                            tabletSubtitle = headerSubtitleTablet,
                            isPhone = isPhone,
                            isScrolled = isScrolled,
                            showCollapsedTitle = showCollapsedTitleOnPhone,
                            hasUnreadNotifications = hasUnreadNotifications,
                            showPrimaryAddAction = showPrimaryAddAction,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onMenuClick = { overlayDrawerOpen = true },
                            onBellClick = onBellClick,
                            onBellAnchorChanged = onBellAnchorChanged,
                            onAddClick = onAddClick,
                            showNotificationBell = showNotificationBell,
                            tabletAddAction = tabletAddAction,
                            trailingActions = headerTrailingActions,
                            bottomContent = headerBottomContent,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val contentBottomPadding = if (isPhone && showPrimaryAddAction) 88.dp else 24.dp
                        content(layoutMode, contentBottomPadding)

                        if (isPhone && showPrimaryAddAction) {
                            if (phoneFloatingAction != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = phoneFloatingActionBottomPadding)
                                        .syncButtonObstacle(SyncObstacleKind.FAB),
                                ) {
                                    phoneFloatingAction()
                                }
                            } else {
                                OwnerAddFloatingActionButton(
                                    colors = colors,
                                    onClick = onAddClick,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = phoneFloatingActionBottomPadding)
                                        .syncButtonObstacle(SyncObstacleKind.FAB),
                                )
                            }
                        }
                    }

                    if (isPhone) {
                        Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)) {
                            OwnerRedesignedBottomNav(
                                activeDestination = activeBottomTab,
                                colors = colors,
                                onNavSelect = onSelectPrimaryTab,
                            )
                        }
                    }
                }
            }
        }

        // Dropdown & overlay dari beranda (di atas isi tapi di bawah modal konfirmasi/laci jika terbuka)
        overlayContent(layoutMode)

        // Tombol bundar sinkron di atas isi, di bawah lapisan redup dan laci.
        LocalSyncButtonController.current?.let { syncController ->
            RegisterShellSyncLayer(syncController)
            SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
        }

        // Laci menimpa konten pada HP & Tablet tegak (tanpa swipe-from-left-edge untuk membuka)
        if (layoutMode != OwnerBerandaLayoutMode.TABLET_LANDSCAPE) {
            AnimatedVisibility(
                visible = overlayDrawerOpen,
                enter = fadeIn(tween(animMillis)),
                exit = fadeOut(tween(animMillis)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(20f),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.lapisanGelap)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { overlayDrawerOpen = false },
                        )
                        .testTag("owner-sidebar-scrim"),
                )
            }

            AnimatedVisibility(
                visible = overlayDrawerOpen,
                enter = slideInHorizontally(tween(animMillis)) { -it },
                exit = slideOutHorizontally(tween(animMillis)) { -it },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .zIndex(21f),
            ) {
                var dragAccum by remember { mutableFloatStateOf(0f) }
                Surface(
                    color = colors.headerSidebarBilahBawah,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .width(drawerWidth)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragAccum += dragAmount
                                    if (dragAccum < -48f) {
                                        overlayDrawerOpen = false
                                    }
                                },
                            )
                        }
                        .testTag("owner-sidebar-drawer"),
                ) {
                    OwnerSidebarPanel(
                        userName = userName,
                        role = role,
                        storeName = storeName,
                        activeItem = activeSidebarItem,
                        isPrinterConfigured = isPrinterConfigured,
                        colors = colors,
                        isPhone = isPhone,
                        isRail = false,
                        showPrimaryTabs = !isPhone,
                        onToggleOrClose = { overlayDrawerOpen = false },
                        onSwitchTenant = onSwitchTenant?.let { closeDrawerThen(it) },
                        onSelectPrimaryTab = { dest ->
                            overlayDrawerOpen = false
                            onSelectPrimaryTab(dest)
                        },
                        onSettingsClick = closeDrawerThen(onSettingsClick),
                        onLockScreenClick = onLockScreenClick?.let { closeDrawerThen(it) },
                        onProfileClick = closeDrawerThen(onProfileClick),
                        onLogoutClick = {
                            overlayDrawerOpen = false
                            showLogoutDialog = true
                        },
                        onOpenDestination = destinationNavigator?.let { open ->
                            { destination ->
                                overlayDrawerOpen = false
                                open(destination)
                            }
                        },
                    )
                }
            }
        }

        if (showLogoutDialog) {
            OwnerConfirmActionDialog(
                title = "Keluar dari akun?",
                message = "Kamu perlu masuk lagi untuk memakai Dagara di perangkat ini.",
                confirmLabel = "Keluar",
                isDanger = true,
                colors = colors,
                onDismiss = { showLogoutDialog = false },
                onConfirm = {
                    showLogoutDialog = false
                    onLogoutConfirm()
                },
            )
        }
    }
}

@Composable
internal fun OwnerBerandaTopHeader(
    title: String,
    tabletSubtitle: String?,
    isPhone: Boolean,
    isScrolled: Boolean,
    showCollapsedTitle: Boolean,
    hasUnreadNotifications: Boolean,
    showPrimaryAddAction: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onMenuClick: () -> Unit,
    onBellClick: () -> Unit,
    onBellAnchorChanged: (IntRect) -> Unit,
    onAddClick: () -> Unit,
    showNotificationBell: Boolean = true,
    tabletAddAction: (@Composable () -> Unit)? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null,
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val titleVisible = !isPhone || showCollapsedTitle
    val headerTitleAlpha by animateFloatAsState(
        targetValue = if (titleVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "header_title_alpha",
    )
    // Judul kecil HP: pudar sambil naik 4 (desain: translateY(4px) -> 0, 0,15 detik).
    val headerTitleOffset by animateDpAsState(
        targetValue = if (titleVisible) 0.dp else 4.dp,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "header_title_offset",
    )

    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(5f)
            .testTag("owner-beranda-header"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .then(
                        if (isPhone) {
                            // Desain: isi kiri 6 ke tombol menu 44. Area sentuh 48 dipusatkan, jadi isi kiri 4.
                            Modifier
                                .height(OwnerBerandaDimens.headerTinggiHP)
                                .padding(start = 4.dp, end = 8.dp)
                        } else {
                            Modifier
                                .heightIn(min = OwnerBerandaDimens.headerTinggiMinTablet)
                                .padding(horizontal = 32.dp, vertical = 16.dp)
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isPhone) 4.dp else 12.dp),
            ) {
                if (isPhone) {
                    OwnerHeaderMenuButton(
                        colors = colors,
                        onClick = onMenuClick,
                    )
                    Text(
                        text = title,
                        style = berandaTextStyle(
                            fontSize = 17.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            // Desain: jarak 4 + isi kiri judul 4 dari tombol 44 (tombol di sini 48 karena area sentuh).
                            .padding(start = 2.dp)
                            .offset(y = headerTitleOffset)
                            .alpha(headerTitleAlpha)
                            .testTag("owner-header-title"),
                    )
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = berandaTextStyle(
                                fontSize = 24.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                                letterSpacing = (-0.2).sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("owner-header-title"),
                        )
                        if (!tabletSubtitle.isNullOrBlank()) {
                            Text(
                                text = tabletSubtitle,
                                style = berandaTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = colors.teksKedua,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("owner-header-subtitle"),
                            )
                        }
                    }
                }

                if (showNotificationBell) Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInRoot()
                            onBellAnchorChanged(
                                IntRect(
                                    left = b.left.roundToInt(),
                                    top = b.top.roundToInt(),
                                    right = b.right.roundToInt(),
                                    bottom = b.bottom.roundToInt(),
                                )
                            )
                        }
                        .clickable(role = Role.Button, onClick = onBellClick)
                        .testTag("owner-header-bell-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = if (hasUnreadNotifications) {
                                "Notifikasi, ada yang baru"
                            } else {
                                "Notifikasi"
                            },
                            tint = colors.teks,
                            modifier = Modifier.size(24.dp),
                        )
                        if (hasUnreadNotifications) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-1).dp, y = 1.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors.headerSidebarBilahBawah)
                                    .padding(1.dp)
                                    .clip(CircleShape)
                                    .background(colors.titikLonceng)
                                    .testTag("owner-header-bell-dot"),
                            )
                        }
                    }
                }

                if (trailingActions != null) {
                    trailingActions()
                }

                if (!isPhone && showPrimaryAddAction && tabletAddAction != null) {
                    tabletAddAction()
                } else if (!isPhone && showPrimaryAddAction) {
                    Button(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.tombol,
                            contentColor = colors.teksTombol,
                        ),
                        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .height(44.dp)
                            .testTag("owner-header-add-btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tambah",
                            style = berandaTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teksTombol,
                            ),
                        )
                    }
                }
            }

            if (bottomContent != null) {
                bottomContent()
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = colors.garisHeader,
                modifier = Modifier.testTag("owner-header-divider"),
            )
        }
    }
}

/**
 * Tombol menu header HP: tampak 44 (sudut 12, latar disentuh saat ditekan), area sentuh 48.
 */
@Composable
internal fun OwnerHeaderMenuButton(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Buka menu" }
            .testTag("owner-header-menu-btn"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(OwnerBerandaDimens.tombolIkon)
                .clip(RoundedCornerShape(12.dp))
                .background(if (pressed) colors.disentuh else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = OwnerIcons.MenuLines,
                contentDescription = null,
                tint = colors.teks,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
internal fun OwnerAddFloatingActionButton(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.tombol,
        contentColor = colors.teksTombol,
        shadowElevation = 6.dp,
        modifier = modifier
            .size(OwnerBerandaDimens.fabUkuran)
            .semantics { contentDescription = "Tambah" }
            .testTag("owner-beranda-add-fab"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Tambah",
                tint = colors.teksTombol,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
internal fun OwnerRedesignedBottomNav(
    activeDestination: DashboardNavDestination?,
    colors: DagaraColorTokens,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.headerSidebarBilahBawah),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(OwnerBerandaDimens.bilahBawahTinggi)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ownerNavEntries.forEach { entry ->
                val selected = entry.destination == activeDestination
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onNavSelect(entry.destination) },
                        )
                        .testTag(entry.backofficeTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    OwnerVectorIcon(
                        imageVector = entry.icon,
                        tint = if (selected) colors.hijau else colors.teksKedua,
                        size = 24.dp,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.label,
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colors.hijau else colors.teksKedua,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OwnerConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDanger: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    dismissLabel: String = "Batal",
    isBusy: Boolean = false,
    errorMessage: String? = null,
) {
    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .testTag("owner-confirm-dialog"),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    style = berandaTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = colors.teksKedua,
                    ),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage,
                        style = berandaTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.merah,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.garis),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("owner-confirm-cancel"),
                    ) {
                        Text(
                            text = dismissLabel,
                            style = berandaTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teks,
                            ),
                        )
                    }
                    val btnContainer = if (isDanger) colors.merah else colors.tombol
                    val btnContent = if (isDanger) {
                        if (colors.isDark) colors.teksTombol else Color.White
                    } else {
                        colors.teksTombol
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = btnContainer,
                            contentColor = btnContent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("owner-confirm-accept"),
                    ) {
                        Text(
                            text = if (isBusy) "Memproses…" else confirmLabel,
                            style = berandaTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = btnContent,
                            ),
                        )
                    }
                }
            }
        }
    }
}
