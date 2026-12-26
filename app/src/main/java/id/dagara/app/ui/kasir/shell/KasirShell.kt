package id.dagara.app.ui.kasir.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.auth.LogoutConfirmation
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.displayTerminalLabel
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.LocalBackofficeSidebarState
import id.dagara.app.ui.dashboard.cashier.CashierQuickPinLockHostOverlay
import id.dagara.app.ui.dashboard.cashier.rememberCashierQuickPinLockHostState
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.resolveOwnerBerandaLayoutMode
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.RegisterShellSyncLayer
import id.dagara.app.ui.statussinkron.SyncButtonLayer
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Sidebar atau relnya sedang tampil di samping isi, jadi halaman tidak perlu tombol menu. */
internal val LocalKasirHasRail = compositionLocalOf { false }

/** Laci sidebar di HP dan tablet tegak. */
@Stable
internal class KasirDrawerState(initialOpen: Boolean = false) {
    var isOpen by mutableStateOf(initialOpen)
        private set

    fun open() {
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    companion object {
        val Saver = Saver<KasirDrawerState, Boolean>(save = { it.isOpen }, restore = { KasirDrawerState(it) })
    }
}

@Composable
internal fun rememberKasirDrawerState(initialOpen: Boolean = false): KasirDrawerState =
    rememberSaveable(saver = KasirDrawerState.Saver) { KasirDrawerState(initialOpen) }

/**
 * Kerangka semua halaman kasir: sidebar, konfirmasi keluar, pop up notifikasi, tombol sinkron, dan kunci layar.
 * HP memakai laci yang dibuka dari header Kasir; tablet tegak rel dan laci; tablet mendatar sidebar yang bisa dilipat.
 */
@Composable
internal fun KasirShell(
    userName: String,
    role: String,
    activeMenu: KasirMenu?,
    /** Pembeda kunci layar antarhalaman. */
    lockKey: String,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    drawer: KasirDrawerState = rememberKasirDrawerState(),
    /** Pengunci milik halaman; `null` = kerangka yang mengunci dan menampilkan papan PIN. */
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
    /** `false` menahan pindah halaman dan keluar akun, misalnya selama pembayaran sedang disimpan. */
    canLeave: () -> Boolean = { true },
    signals: KasirSidebarSignals = LocalKasirSidebarSignals.current,
    colors: DagaraColorTokens = rememberDagaraColors(),
    content: @Composable BoxScope.() -> Unit,
) {
    val navigator = LocalKasirNavigator.current
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val terminalLabel = LocalTerminalIdentity.current.displayTerminalLabel("")
    val capabilities = effectiveCapabilitiesFor(role)
    val groups = remember(capabilities, signals) { buildKasirSidebar(capabilities, signals) }
    val lockHost = rememberCashierQuickPinLockHostState(
        keySuffix = lockKey,
        onLockScreen = onLockScreen,
        pinUnlockService = pinUnlockService,
    )
    val collapse = LocalBackofficeSidebarState.current
    val context = LocalContext.current
    val animMillis = remember(context) { if (isReduceMotionEnabled(context)) 0 else DRAWER_ANIM_MILLIS }
    var showLogout by rememberSaveable { mutableStateOf(false) }
    var showNotice by rememberSaveable { mutableStateOf(false) }

    fun openMenu(menu: KasirMenu) {
        drawer.close()
        if (menu != KasirMenu.KUNCI_LAYAR && menu != KasirMenu.NOTIFIKASI && !canLeave()) return
        when (menu) {
            KasirMenu.KASIR -> navigator?.invoke(KasirTujuan.KASIR)
            KasirMenu.NOTIFIKASI -> showNotice = true
            KasirMenu.LAPORAN -> navigator?.invoke(KasirTujuan.LAPORAN)
            KasirMenu.PENGATURAN -> navigator?.invoke(KasirTujuan.PENGATURAN)
            KasirMenu.KAS_SHIFT -> navigator?.invoke(KasirTujuan.KAS_SHIFT)
            KasirMenu.KUNCI_LAYAR -> lockHost.onLock()
        }
    }

    val sidebar: @Composable (isPhone: Boolean, isRail: Boolean, onToggle: () -> Unit, Modifier) -> Unit =
        { isPhone, isRail, onToggle, sidebarModifier ->
            KasirSidebar(
                userName = userName,
                storeName = storeName,
                storeCaption = kasirStoreCaption(signals.outletName, terminalLabel),
                groups = groups,
                activeMenu = activeMenu,
                isPhone = isPhone,
                isRail = isRail,
                onToggleOrClose = onToggle,
                onMenuClick = ::openMenu,
                onProfileClick = {
                    drawer.close()
                    if (canLeave()) navigator?.invoke(KasirTujuan.PROFIL)
                },
                onLogoutClick = {
                    drawer.close()
                    if (canLeave()) showLogout = true
                },
                colors = colors,
                modifier = sidebarModifier,
            )
        }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val mode = resolveOwnerBerandaLayoutMode(maxWidth)
        val isPhone = mode == OwnerBerandaLayoutMode.PHONE
        val isLandscape = mode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE

        // Laci tidak dipakai di tablet mendatar; tutup saat layar diputar.
        LaunchedEffect(isLandscape) { if (isLandscape) drawer.close() }

        Row(modifier = Modifier.fillMaxSize()) {
            if (!isPhone) {
                val isRail = !isLandscape || collapse.isCollapsed
                val width by animateDpAsState(
                    targetValue = if (isRail) OwnerBerandaDimens.relTablet else OwnerBerandaDimens.sidebarTabletMendatar,
                    animationSpec = tween(animMillis),
                    label = "kasir_sidebar_width",
                )
                sidebar(
                    false,
                    isRail,
                    if (isLandscape) collapse::toggle else drawer::open,
                    Modifier
                        .width(width)
                        .testTag(if (isRail) "kasir-sidebar-rail" else "kasir-sidebar-full"),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.garis)
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_START),
                )
            }
            CompositionLocalProvider(LocalKasirHasRail provides !isPhone) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), content = content)
            }
        }

        // Tombol bundar sinkron di atas isi, di bawah laci dan kunci layar.
        LocalSyncButtonController.current?.let { controller ->
            RegisterShellSyncLayer(controller)
            SyncButtonLayer(controller = controller, colors = colors, reduceMotion = animMillis == 0)
        }

        if (!isLandscape) {
            KasirDrawer(
                drawer = drawer,
                width = if (isPhone) {
                    minOf(OwnerBerandaDimens.sidebarHP, maxWidth * 0.84f)
                } else {
                    OwnerBerandaDimens.sidebarTabletTegak
                },
                animMillis = animMillis,
                colors = colors,
            ) {
                sidebar(true, false, drawer::close, Modifier)
            }
        }

        AppAlert(
            type = if (signals.sync.needsAttention) AlertType.Warning else AlertType.Success,
            title = if (signals.sync.needsAttention) "Perlu perhatian sinkronisasi" else "Semua sistem normal",
            message = if (signals.sync.needsAttention) {
                signals.sync.message
            } else {
                "Tidak ada notifikasi baru. Status sinkronisasi kasir aktif."
            },
            actionLabel = if (signals.sync.needsAttention) "Lihat" else null,
            onAction = {
                showNotice = false
                if (canLeave()) navigator?.invoke(KasirTujuan.SINKRON)
            },
            onDismiss = { showNotice = false },
            visible = showNotice,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (isPhone) 96.dp else 24.dp),
        )

        if (showLogout) {
            LogoutConfirmation(onDismiss = { showLogout = false }, onLogout = { if (canLeave()) onLogout() else showLogout = false }, colors = colors)
        }

        CashierQuickPinLockHostOverlay(
            userName = userName,
            enabled = onLockScreen == null,
            lockHost = lockHost,
        )
    }
}

@Composable
private fun BoxScope.KasirDrawer(
    drawer: KasirDrawerState,
    width: Dp,
    animMillis: Int,
    colors: DagaraColorTokens,
    content: @Composable () -> Unit,
) {
    BackHandler(enabled = drawer.isOpen, onBack = drawer::close)
    AnimatedVisibility(
        visible = drawer.isOpen,
        enter = fadeIn(tween(animMillis)),
        exit = fadeOut(tween(animMillis)),
        modifier = Modifier.fillMaxSize().zIndex(20f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.lapisanGelap)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Tutup menu",
                    onClick = drawer::close,
                )
                .testTag("kasir-sidebar-scrim"),
        )
    }
    AnimatedVisibility(
        visible = drawer.isOpen,
        enter = slideInHorizontally(tween(animMillis)) { -it },
        exit = slideOutHorizontally(tween(animMillis)) { -it },
        modifier = Modifier.align(Alignment.CenterStart).zIndex(21f),
    ) {
        var dragged by remember { mutableFloatStateOf(0f) }
        Surface(
            color = colors.headerSidebarBilahBawah,
            shadowElevation = 12.dp,
            modifier = Modifier
                .width(width)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onHorizontalDrag = { _, amount ->
                            dragged += amount
                            if (dragged < -DRAWER_CLOSE_DRAG_PX) drawer.close()
                        },
                    )
                }
                .testTag("kasir-sidebar-drawer"),
        ) { content() }
    }
}

private const val DRAWER_ANIM_MILLIS = 220
private const val DRAWER_CLOSE_DRAG_PX = 48f
