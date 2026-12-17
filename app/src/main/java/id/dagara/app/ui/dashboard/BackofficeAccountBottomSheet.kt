package id.dagara.app.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.LocalCashierSyncNavigator
import id.dagara.app.ui.auth.DevServerConfigDialog
import id.dagara.app.ui.auth.LocalDevServerConfigStore
import id.dagara.app.ui.auth.LocalLogoutAllDevices
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.dashboard.owner.FilterModalScrimColor
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.settings.ProfileLogoutConfirmDialog
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.dashboard.owner.cssLineBoxHeight
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerSyncDot
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import kotlin.math.roundToInt

val LocalBackofficeAccountSheet = staticCompositionLocalOf<(() -> Unit)?> { null }

private val AccountPopoverTabletBreakpoint = 600.dp
private val TabletDropdownScrimColor = Color(0x1F14201B) // #14201B ~12% agar konteks dashboard tetap terang
private val SheetHandleColor = id.dagara.app.ui.dashboard.owner.FilterSheetHandleColor
private val SyncErrorBg = Color(0xFFFDF0F3)
private val SyncErrorBorder = Color(0xFFF5C6D3)
private val SyncAmberBorder = Color(0xFFEBD39E)

@Immutable
internal data class AccountMenuItem(
    val tag: String,
    val icon: ImageVector,
    val label: String,
    val statusText: String? = null,
    val statusDotColor: Color? = null,
    val statusTextColor: Color = Muted,
    val onClick: () -> Unit
)

/**
 * Menu akun Owner/Admin adaptif berstandar industri:
 * - Ponsel (< 600dp): modal bottom sheet ringkas dari tepi bawah.
 * - Tablet (>= 600dp): floating dropdown popover ramping tertambat di bawah sisi kanan hero avatar.
 * Header profil berfungsi langsung sebagai pintasan Profil Saya untuk memangkas teks & duplikasi baris.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun BackofficeAccountBottomSheet(
    userName: String,
    role: String,
    offlineStatus: OfflineStatus,
    devicePreferences: DevicePreferences,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSyncCenterClick: (() -> Unit)? = null,
    onSyncDataClick: (() -> Unit)? = null,
    onReportsClick: (() -> Unit)? = null,
    onStoreSettingsClick: (() -> Unit)? = null,
    onDeviceSettingsClick: (() -> Unit)? = null,
    onReceiptSettingsClick: (() -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    onLogout: () -> Unit,
    anchorBounds: IntRect? = null,
    modifier: Modifier = Modifier,
) {
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var showDevServerDialog by remember { mutableStateOf(false) }
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val logoutAllClick = LocalLogoutAllDevices.current
    val devServerStore = LocalDevServerConfigStore.current

    if (!showLogoutConfirmDialog) {
        val displayName = remember(userName) {
            val trimmed = userName.trim()
            when {
                trimmed.isEmpty() -> "Pemilik Toko"
                trimmed.equals("owner", ignoreCase = true) || trimmed.equals("pemilik", ignoreCase = true) -> "Pemilik Toko"
                else -> trimmed
            }
        }
        val userInitial = remember(displayName) {
            displayName.firstOrNull()?.uppercase() ?: "P"
        }
        val roleLabel = remember(role) {
            when (role.trim().uppercase()) {
                "ADMIN" -> "Admin"
                else -> "Pemilik"
            }
        }
        val isNetworkHealthy = offlineStatus.isInternetOnline && offlineStatus.backendStatus == BackendStatus.CONNECTED
        val hasSyncIssues = !isNetworkHealthy || offlineStatus.totalSyncBadgeCount > 0
        val headerSubtitle = "$roleLabel · Lihat profil"
        val resolvedSyncClick = onSyncCenterClick ?: onSyncDataClick ?: LocalCashierSyncNavigator.current
        val resolvedReceiptClick = onReceiptSettingsClick ?: if (role.equals("OWNER", ignoreCase = true)) {
            onSettingsClick
        } else {
            null
        }
        val isPrinterConfigured = devicePreferences.printerBluetoothAddress.isNotBlank()

        val accountUtilityItems = buildList {
            if (onLockScreen != null) {
                add(
                    AccountMenuItem(
                        tag = "account-row-lock",
                        icon = OwnerIcons.LockClosed,
                        label = "Kunci layar",
                        onClick = {
                            onDismiss()
                            onLockScreen()
                        }
                    )
                )
            }
            if (switchTenantClick != null) {
                add(
                    AccountMenuItem(
                        tag = "account-row-switch-tenant",
                        icon = OwnerIcons.Storefront,
                        label = "Pindah usaha",
                        onClick = {
                            onDismiss()
                            switchTenantClick()
                        }
                    )
                )
            }
            if (logoutAllClick != null) {
                add(
                    AccountMenuItem(
                        tag = "account-row-logout-all",
                        icon = OwnerIcons.LockClosed,
                        label = "Keluar semua perangkat",
                        onClick = {
                            onDismiss()
                            logoutAllClick()
                        }
                    )
                )
            }
            if (BuildConfig.DEBUG && devServerStore?.isRuntimeOverrideEnabled == true) {
                add(
                    AccountMenuItem(
                        tag = "account-row-dev-server",
                        icon = Icons.Outlined.Settings,
                        label = "Server Dev",
                        onClick = { showDevServerDialog = true },
                    )
                )
            }
        }
        val storeSettingsItems = buildList {
            if (onStoreSettingsClick != null) {
                add(
                    AccountMenuItem(
                        tag = "account-row-store-settings",
                        icon = OwnerIcons.Storefront,
                        label = "Identitas toko",
                        onClick = {
                            onDismiss()
                            onStoreSettingsClick()
                        }
                    )
                )
            }
            add(
                AccountMenuItem(
                    tag = "account-row-device-settings",
                    icon = if (isPrinterConfigured) OwnerIcons.Printer else OwnerIcons.PrinterOff,
                    label = "Perangkat & printer",
                    statusText = if (isPrinterConfigured) "Siap" else "Atur",
                    statusDotColor = if (isPrinterConfigured) OwnerSyncDot else OwnerAmberInk,
                    statusTextColor = if (isPrinterConfigured) Muted else OwnerAmberInk,
                    onClick = {
                        onDismiss()
                        (onDeviceSettingsClick ?: onSettingsClick)()
                    }
                )
            )
            if (resolvedReceiptClick != null) {
                add(
                    AccountMenuItem(
                        tag = "account-row-receipt-settings",
                        icon = OwnerIcons.Receipt,
                        label = "Tampilan struk",
                        onClick = {
                            onDismiss()
                            resolvedReceiptClick()
                        }
                    )
                )
            }
        }

        AdaptiveAccountPopoverDialog(
            displayName = displayName,
            userInitial = userInitial,
            headerSubtitle = headerSubtitle,
            isNetworkHealthy = isNetworkHealthy,
            hasSyncIssues = hasSyncIssues,
            offlineStatus = offlineStatus,
            onDismiss = onDismiss,
            onProfileClick = {
                onDismiss()
                onProfileClick()
            },
            onSyncClick = resolvedSyncClick?.let { click ->
                {
                    onDismiss()
                    click()
                }
            },
            accountUtilityItems = accountUtilityItems,
            storeSettingsItems = storeSettingsItems,
            onRequestLogout = { showLogoutConfirmDialog = true },
            anchorBounds = anchorBounds,
            animateEntrance = true,
            sheetTestTag = "backoffice-account-bottom-sheet",
            modifier = modifier
        )
    } else {
        val pendingCount = offlineStatus.pendingSyncCount
        val warningMessage = if (pendingCount > 0) {
            "Ada $pendingCount data belum tersinkron ke server. Data tetap aman di perangkat ini."
        } else {
            null
        }
        ProfileLogoutConfirmDialog(
            isBusy = false,
            warningMessage = warningMessage,
            colors = rememberDagaraColors(),
            onDismiss = { showLogoutConfirmDialog = false },
            onConfirm = {
                showLogoutConfirmDialog = false
                onDismiss()
                onLogout()
            }
        )
    }

    if (BuildConfig.DEBUG && showDevServerDialog && devServerStore?.isRuntimeOverrideEnabled == true) {
        DevServerConfigDialog(
            store = devServerStore,
            onDismiss = { showDevServerDialog = false },
        )
    }
}

@Composable
internal fun BackofficeAccountPopoverOverlay(
    userName: String,
    role: String,
    offlineStatus: OfflineStatus,
    devicePreferences: DevicePreferences,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSyncCenterClick: (() -> Unit)? = null,
    onSyncDataClick: (() -> Unit)? = null,
    onStoreSettingsClick: (() -> Unit)? = null,
    onDeviceSettingsClick: (() -> Unit)? = null,
    onReceiptSettingsClick: (() -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    onRequestLogout: () -> Unit,
    anchorBounds: IntRect? = null,
    animateEntrance: Boolean = false,
    modifier: Modifier = Modifier
) {
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        when {
            trimmed.isEmpty() -> "Pemilik Toko"
            trimmed.equals("owner", ignoreCase = true) || trimmed.equals("pemilik", ignoreCase = true) -> "Pemilik Toko"
            else -> trimmed
        }
    }
    val userInitial = remember(displayName) {
        displayName.firstOrNull()?.uppercase() ?: "P"
    }
    val roleLabel = remember(role) {
        when (role.trim().uppercase()) {
            "ADMIN" -> "Admin"
            else -> "Pemilik"
        }
    }

    val isNetworkHealthy = offlineStatus.isInternetOnline && offlineStatus.backendStatus == BackendStatus.CONNECTED
    val hasSyncIssues = !isNetworkHealthy || offlineStatus.totalSyncBadgeCount > 0
    val headerSubtitle = "$roleLabel · Lihat profil"

    val resolvedSyncClick = onSyncCenterClick ?: onSyncDataClick ?: LocalCashierSyncNavigator.current
    val resolvedReceiptClick = onReceiptSettingsClick ?: if (role.equals("OWNER", ignoreCase = true)) {
        onSettingsClick
    } else {
        null
    }

    val isPrinterConfigured = devicePreferences.printerBluetoothAddress.isNotBlank()

    val accountUtilityItems = buildList {
        if (onLockScreen != null) {
            add(
                AccountMenuItem(
                    tag = "account-row-lock",
                    icon = OwnerIcons.LockClosed,
                    label = "Kunci layar",
                    onClick = {
                        onDismiss()
                        onLockScreen()
                    }
                )
            )
        }
    }

    val storeSettingsItems = buildList {
        if (onStoreSettingsClick != null) {
            add(
                AccountMenuItem(
                    tag = "account-row-store-settings",
                    icon = OwnerIcons.Storefront,
                    label = "Identitas toko",
                    onClick = {
                        onDismiss()
                        onStoreSettingsClick()
                    }
                )
            )
        }
        add(
            AccountMenuItem(
                tag = "account-row-device-settings",
                icon = if (isPrinterConfigured) OwnerIcons.Printer else OwnerIcons.PrinterOff,
                label = "Perangkat & printer",
                statusText = if (isPrinterConfigured) "Siap" else "Atur",
                statusDotColor = if (isPrinterConfigured) OwnerSyncDot else OwnerAmberInk,
                statusTextColor = if (isPrinterConfigured) Muted else OwnerAmberInk,
                onClick = {
                    onDismiss()
                    (onDeviceSettingsClick ?: onSettingsClick)()
                }
            )
        )
        if (resolvedReceiptClick != null) {
            add(
                AccountMenuItem(
                    tag = "account-row-receipt-settings",
                    icon = OwnerIcons.Receipt,
                    label = "Tampilan struk",
                    onClick = {
                        onDismiss()
                        resolvedReceiptClick()
                    }
                )
            )
        }
    }

    AdaptiveAccountPopoverOverlay(
        displayName = displayName,
        userInitial = userInitial,
        headerSubtitle = headerSubtitle,
        isNetworkHealthy = isNetworkHealthy,
        hasSyncIssues = hasSyncIssues,
        offlineStatus = offlineStatus,
        onDismiss = onDismiss,
        onProfileClick = {
            onDismiss()
            onProfileClick()
        },
        onSyncClick = resolvedSyncClick?.let { click ->
            {
                onDismiss()
                click()
            }
        },
        accountUtilityItems = accountUtilityItems,
        storeSettingsItems = storeSettingsItems,
        onRequestLogout = onRequestLogout,
        anchorBounds = anchorBounds,
        animateEntrance = animateEntrance,
        sheetTestTag = "backoffice-account-bottom-sheet",
        modifier = modifier
    )
}

@Composable
internal fun AdaptiveAccountPopoverDialog(
    displayName: String,
    userInitial: String,
    headerSubtitle: String,
    isNetworkHealthy: Boolean,
    hasSyncIssues: Boolean,
    offlineStatus: OfflineStatus,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onSyncClick: (() -> Unit)?,
    accountUtilityItems: List<AccountMenuItem>,
    storeSettingsItems: List<AccountMenuItem>,
    onRequestLogout: () -> Unit,
    anchorBounds: IntRect? = null,
    animateEntrance: Boolean = true,
    sheetTestTag: String = "backoffice-account-bottom-sheet",
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }

        val screenCoords = remember { IntArray(2) }
        var overlayScreenOrigin by remember { mutableStateOf(IntOffset.Zero) }

        val localAnchor = remember(anchorBounds, overlayScreenOrigin) {
            anchorBounds?.let { anchor ->
                IntRect(
                    left = anchor.left - overlayScreenOrigin.x,
                    top = anchor.top - overlayScreenOrigin.y,
                    right = anchor.right - overlayScreenOrigin.x,
                    bottom = anchor.bottom - overlayScreenOrigin.y
                )
            }
        }

        AdaptiveAccountPopoverOverlay(
            displayName = displayName,
            userInitial = userInitial,
            headerSubtitle = headerSubtitle,
            isNetworkHealthy = isNetworkHealthy,
            hasSyncIssues = hasSyncIssues,
            offlineStatus = offlineStatus,
            onDismiss = onDismiss,
            onProfileClick = onProfileClick,
            onSyncClick = onSyncClick,
            accountUtilityItems = accountUtilityItems,
            storeSettingsItems = storeSettingsItems,
            onRequestLogout = onRequestLogout,
            anchorBounds = localAnchor,
            animateEntrance = animateEntrance,
            sheetTestTag = sheetTestTag,
            modifier = modifier.onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                dialogView.getLocationOnScreen(screenCoords)
                val rootBounds = coords.boundsInRoot()
                val nextOrigin = IntOffset(
                    x = screenCoords[0] + rootBounds.left.roundToInt(),
                    y = screenCoords[1] + rootBounds.top.roundToInt()
                )
                if (nextOrigin != overlayScreenOrigin) {
                    overlayScreenOrigin = nextOrigin
                }
            }
        )
    }
}

@Composable
internal fun AdaptiveAccountPopoverOverlay(
    displayName: String,
    userInitial: String,
    headerSubtitle: String,
    isNetworkHealthy: Boolean,
    hasSyncIssues: Boolean,
    offlineStatus: OfflineStatus,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onSyncClick: (() -> Unit)?,
    accountUtilityItems: List<AccountMenuItem>,
    storeSettingsItems: List<AccountMenuItem>,
    onRequestLogout: () -> Unit,
    anchorBounds: IntRect? = null,
    animateEntrance: Boolean = false,
    sheetTestTag: String = "backoffice-account-bottom-sheet",
    modifier: Modifier = Modifier
) {
    val transitionState = remember(animateEntrance) {
        MutableTransitionState(!animateEntrance).apply { targetState = true }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= AccountPopoverTabletBreakpoint
        val scrimColor = if (isTablet) TabletDropdownScrimColor else FilterModalScrimColor

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onDismiss
                )
                .semantics { contentDescription = "Tutup menu akun" }
                .testTag("account-popover-scrim")
        )

        if (isTablet) {
            TabletFloatingAccountPopover(
                containerWidthPx = constraints.maxWidth,
                containerHeightPx = constraints.maxHeight,
                anchorBounds = anchorBounds,
                transitionState = transitionState,
                displayName = displayName,
                userInitial = userInitial,
                headerSubtitle = headerSubtitle,
                isNetworkHealthy = isNetworkHealthy,
                hasSyncIssues = hasSyncIssues,
                offlineStatus = offlineStatus,
                onProfileClick = onProfileClick,
                onSyncClick = onSyncClick,
                accountUtilityItems = accountUtilityItems,
                storeSettingsItems = storeSettingsItems,
                onRequestLogout = onRequestLogout,
                sheetTestTag = sheetTestTag
            )
        } else {
            MobileAccountBottomSheetSurface(
                transitionState = transitionState,
                displayName = displayName,
                userInitial = userInitial,
                headerSubtitle = headerSubtitle,
                isNetworkHealthy = isNetworkHealthy,
                hasSyncIssues = hasSyncIssues,
                offlineStatus = offlineStatus,
                onProfileClick = onProfileClick,
                onSyncClick = onSyncClick,
                accountUtilityItems = accountUtilityItems,
                storeSettingsItems = storeSettingsItems,
                onRequestLogout = onRequestLogout,
                sheetTestTag = sheetTestTag,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun MobileAccountBottomSheetSurface(
    transitionState: MutableTransitionState<Boolean>,
    displayName: String,
    userInitial: String,
    headerSubtitle: String,
    isNetworkHealthy: Boolean,
    hasSyncIssues: Boolean,
    offlineStatus: OfflineStatus,
    onProfileClick: () -> Unit,
    onSyncClick: (() -> Unit)?,
    accountUtilityItems: List<AccountMenuItem>,
    storeSettingsItems: List<AccountMenuItem>,
    onRequestLogout: () -> Unit,
    sheetTestTag: String,
    modifier: Modifier = Modifier
) {
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    AnimatedVisibility(
        visibleState = transitionState,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            initialOffsetY = { it / 3 }
        ) + fadeIn(animationSpec = tween(durationMillis = 140)),
        exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut(animationSpec = tween(100)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(sheetShape)
                .background(SurfaceWhite)
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag(sheetTestTag)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SheetHandleColor)
                    .testTag("account-sheet-handle")
            )

            AccountMenuContent(
                displayName = displayName,
                userInitial = userInitial,
                headerSubtitle = headerSubtitle,
                isNetworkHealthy = isNetworkHealthy,
                hasSyncIssues = hasSyncIssues,
                offlineStatus = offlineStatus,
                onProfileClick = onProfileClick,
                onSyncClick = onSyncClick,
                accountUtilityItems = accountUtilityItems,
                storeSettingsItems = storeSettingsItems,
                onRequestLogout = onRequestLogout,
                horizontalPaddingDp = 20,
                rowMinHeightDp = 50,
                isTabletCompact = false
            )
        }
    }
}

@Composable
private fun TabletFloatingAccountPopover(
    containerWidthPx: Int,
    containerHeightPx: Int,
    anchorBounds: IntRect?,
    transitionState: MutableTransitionState<Boolean>,
    displayName: String,
    userInitial: String,
    headerSubtitle: String,
    isNetworkHealthy: Boolean,
    hasSyncIssues: Boolean,
    offlineStatus: OfflineStatus,
    onProfileClick: () -> Unit,
    onSyncClick: (() -> Unit)?,
    accountUtilityItems: List<AccountMenuItem>,
    storeSettingsItems: List<AccountMenuItem>,
    onRequestLogout: () -> Unit,
    sheetTestTag: String
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeInsets = WindowInsets.safeDrawing

    val leftInsetPx = safeInsets.getLeft(density, layoutDirection)
    val rightInsetPx = safeInsets.getRight(density, layoutDirection)
    val topInsetPx = safeInsets.getTop(density)
    val bottomInsetPx = safeInsets.getBottom(density)

    val sideMarginPx = with(density) { 16.dp.roundToPx() }
    val topMarginPx = topInsetPx + with(density) { 12.dp.roundToPx() }
    val bottomMarginPx = bottomInsetPx + with(density) { 16.dp.roundToPx() }
    val anchorGapPx = with(density) { 8.dp.roundToPx() }
    val fallbackTopPx = topInsetPx + with(density) { 64.dp.roundToPx() }

    val minX = leftInsetPx + sideMarginPx
    val maxRight = (containerWidthPx - rightInsetPx - sideMarginPx).coerceAtLeast(minX + 1)
    val availableWidthPx = (maxRight - minX).coerceAtLeast(1)
    val cardWidthPx = with(density) { 284.dp.roundToPx() }.coerceAtMost(availableWidthPx)
    val maxCardHeightPx = (containerHeightPx - topMarginPx - bottomMarginPx)
        .coerceAtLeast(with(density) { 200.dp.roundToPx() })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, _ ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = cardWidthPx,
                        maxWidth = cardWidthPx,
                        minHeight = 0,
                        maxHeight = maxCardHeightPx
                    )
                )
                val desiredX = if (anchorBounds != null) {
                    anchorBounds.right - placeable.width
                } else {
                    maxRight - placeable.width
                }
                val clampedX = desiredX.coerceIn(
                    minimumValue = minX,
                    maximumValue = (maxRight - placeable.width).coerceAtLeast(minX)
                )
                val desiredY = if (anchorBounds != null) {
                    val belowY = anchorBounds.bottom + anchorGapPx
                    val fitsBelow = belowY + placeable.height <= containerHeightPx - bottomMarginPx
                    val aboveY = anchorBounds.top - anchorGapPx - placeable.height
                    if (!fitsBelow && aboveY >= topMarginPx) aboveY else belowY
                } else {
                    fallbackTopPx
                }
                val maxTop = (containerHeightPx - bottomMarginPx - placeable.height)
                    .coerceAtLeast(topMarginPx)
                val clampedY = desiredY.coerceIn(
                    minimumValue = topMarginPx,
                    maximumValue = maxTop
                )
                layout(containerWidthPx, containerHeightPx) {
                    placeable.place(clampedX, clampedY)
                }
            }
    ) {
        val cardShape = RoundedCornerShape(16.dp)
        AnimatedVisibility(
            visibleState = transitionState,
            enter = scaleIn(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                initialScale = 0.94f,
                transformOrigin = TransformOrigin(0.92f, 0f)
            ) + fadeIn(animationSpec = tween(durationMillis = 120)),
            exit = scaleOut(
                targetScale = 0.94f,
                transformOrigin = TransformOrigin(0.92f, 0f)
            ) + fadeOut(animationSpec = tween(90))
        ) {
            Column(
                modifier = Modifier
                    .shadow(elevation = 8.dp, shape = cardShape, clip = false)
                    .clip(cardShape)
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, cardShape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag(sheetTestTag)
                    .padding(bottom = 4.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                AccountMenuContent(
                    displayName = displayName,
                    userInitial = userInitial,
                    headerSubtitle = headerSubtitle,
                    isNetworkHealthy = isNetworkHealthy,
                    hasSyncIssues = hasSyncIssues,
                    offlineStatus = offlineStatus,
                    onProfileClick = onProfileClick,
                    onSyncClick = onSyncClick,
                    accountUtilityItems = accountUtilityItems,
                    storeSettingsItems = storeSettingsItems,
                    onRequestLogout = onRequestLogout,
                    horizontalPaddingDp = 16,
                    rowMinHeightDp = 48,
                    isTabletCompact = true
                )
            }
        }
    }
}

@Composable
private fun AccountMenuContent(
    displayName: String,
    userInitial: String,
    headerSubtitle: String,
    isNetworkHealthy: Boolean,
    hasSyncIssues: Boolean,
    offlineStatus: OfflineStatus,
    onProfileClick: () -> Unit,
    onSyncClick: (() -> Unit)?,
    accountUtilityItems: List<AccountMenuItem>,
    storeSettingsItems: List<AccountMenuItem>,
    onRequestLogout: () -> Unit,
    horizontalPaddingDp: Int,
    rowMinHeightDp: Int,
    isTabletCompact: Boolean
) {
    val avatarSize = if (isTabletCompact) 38.dp else 42.dp
    val avatarTextSize = if (isTabletCompact) 15.sp else 16.sp
    val verticalHeaderPadding = if (isTabletCompact) 12.dp else 14.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$displayName, $headerSubtitle"
            }
            .clickable(
                role = Role.Button,
                onClick = onProfileClick
            )
            .padding(horizontal = horizontalPaddingDp.dp, vertical = verticalHeaderPadding)
            .testTag("account-row-profile"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(avatarSize)) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(BrandTint)
                    .border(1.dp, Brand.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userInitial,
                    style = ownerTextStyle(
                        fontSize = avatarTextSize,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Brand
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(if (isNetworkHealthy) OwnerSyncDot else FieldBorder)
                    .border(width = 2.dp, color = SurfaceWhite, shape = CircleShape)
                    .testTag("account-popover-sync-dot")
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = displayName,
                style = ownerTextStyle(
                    fontSize = 15.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Text(
                text = headerSubtitle,
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = Muted,
            size = 18.dp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )

    if (hasSyncIssues) {
        AccountSyncAlertPill(
            offlineStatus = offlineStatus,
            isNetworkHealthy = isNetworkHealthy,
            onClick = onSyncClick,
            horizontalPaddingDp = horizontalPaddingDp
        )
    }

    if (accountUtilityItems.isNotEmpty()) {
        Spacer(modifier = Modifier.height(4.dp))
        accountUtilityItems.forEach { item ->
            AccountMenuRow(
                item = item,
                horizontalPaddingDp = horizontalPaddingDp,
                minHeightDp = rowMinHeightDp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )
    }

    Spacer(modifier = Modifier.height(4.dp))

    storeSettingsItems.forEach { item ->
        AccountMenuRow(
            item = item,
            horizontalPaddingDp = horizontalPaddingDp,
            minHeightDp = rowMinHeightDp
        )
    }

    Spacer(modifier = Modifier.height(4.dp))

    if (isTabletCompact) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )
    } else {
        // Jeda visual lembut pada ponsel mencegah salah ketuk tombol keluar saat memilih menu terbawah.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(ChipBg)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(
                role = Role.Button,
                onClick = onRequestLogout
            )
            .padding(horizontal = horizontalPaddingDp.dp, vertical = 12.dp)
            .testTag("account-sheet-logout-btn"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Logout,
                tint = FieldErrorColor,
                size = 20.dp
            )
        }
        Text(
            text = "Keluar dari akun",
            style = ownerTextStyle(
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = FieldErrorColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Composable
private fun AccountSyncAlertPill(
    offlineStatus: OfflineStatus,
    isNetworkHealthy: Boolean,
    onClick: (() -> Unit)?,
    horizontalPaddingDp: Int
) {
    val isError = offlineStatus.failedSyncCount > 0
    val bannerBg = if (isError) SyncErrorBg else OwnerAmberBg
    val bannerBorder = if (isError) SyncErrorBorder else SyncAmberBorder
    val bannerTint = if (isError) FieldErrorColor else OwnerAmberInk
    val label = when {
        offlineStatus.failedSyncCount > 0 -> "${offlineStatus.failedSyncCount} gagal sinkron"
        offlineStatus.pendingSyncCount > 0 && !isNetworkHealthy -> "Offline · ${offlineStatus.pendingSyncCount} antrean"
        offlineStatus.pendingSyncCount > 0 -> "${offlineStatus.pendingSyncCount} antrean sinkron"
        else -> "Mode offline"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPaddingDp.dp, top = 10.dp, end = horizontalPaddingDp.dp)
    ) {
        val pillShape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(pillShape)
                .background(bannerBg)
                .border(1.dp, bannerBorder, pillShape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClick = onClick
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("account-row-sync-data"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.SyncArrows,
                tint = bannerTint,
                size = 18.dp
            )
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = bannerTint,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onClick != null) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronRight,
                    tint = bannerTint,
                    size = 18.dp
                )
            }
        }
    }
}

@Composable
private fun AccountMenuRow(
    item: AccountMenuItem,
    horizontalPaddingDp: Int,
    minHeightDp: Int
) {
    val description = if (item.statusText != null) "${item.label}, ${item.statusText}" else item.label
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(
                role = Role.Button,
                onClick = item.onClick
            )
            .padding(horizontal = horizontalPaddingDp.dp, vertical = 11.dp)
            .testTag(item.tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = item.icon,
                tint = Ink,
                size = 20.dp
            )
        }

        Text(
            text = item.label,
            style = ownerTextStyle(
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(20.dp)
        )

        if (item.statusText != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (item.statusDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(item.statusDotColor)
                    )
                }
                Text(
                    text = item.statusText,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = item.statusTextColor
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = Muted,
            size = 18.dp
        )
    }
}

@Preview(name = "Bottom Sheet Akun Owner - Phone Online", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun BackofficeAccountBottomSheetPhonePreview() {
    DagaraTheme {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF6F7F6))) {
            BackofficeAccountPopoverOverlay(
                userName = "Pemilik Toko",
                role = "OWNER",
                offlineStatus = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED),
                devicePreferences = DevicePreferences(
                    paperSize = "80mm",
                    printerBluetoothName = "Epson TM-T82",
                    printerBluetoothAddress = "00:11:22:33:44:55"
                ),
                onDismiss = {},
                onProfileClick = {},
                onSettingsClick = {},
                onSyncCenterClick = {},
                onStoreSettingsClick = {},
                onDeviceSettingsClick = {},
                onReceiptSettingsClick = {},
                onRequestLogout = {}
            )
        }
    }
}

@Preview(name = "Floating Popover Akun Owner - Tablet Offline", showBackground = true, widthDp = 1024, heightDp = 768)
@Composable
private fun BackofficeAccountFloatingPopoverTabletPreview() {
    val density = LocalDensity.current
    val tabletHeroAnchor = with(density) {
        IntRect(
            left = 452.dp.roundToPx(),
            top = 48.dp.roundToPx(),
            right = 492.dp.roundToPx(),
            bottom = 88.dp.roundToPx()
        )
    }
    DagaraTheme {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF6F7F6))) {
            BackofficeAccountPopoverOverlay(
                userName = "Pemilik Toko",
                role = "OWNER",
                offlineStatus = OfflineStatus(
                    isInternetOnline = false,
                    backendStatus = BackendStatus.UNREACHABLE,
                    pendingSyncCount = 5
                ),
                devicePreferences = DevicePreferences(paperSize = "58mm"),
                onDismiss = {},
                onProfileClick = {},
                onSettingsClick = {},
                onSyncCenterClick = {},
                onStoreSettingsClick = {},
                onDeviceSettingsClick = {},
                onReceiptSettingsClick = {},
                onRequestLogout = {},
                anchorBounds = tabletHeroAnchor
            )
        }
    }
}
