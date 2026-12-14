package id.dagara.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.R

enum class BackofficeSection(@param:StringRes val labelRes: Int) {
    HOME(R.string.nav_home),
    TRANSACTIONS(R.string.nav_transactions),
    FINANCE(R.string.nav_finance),
    STOCK(R.string.nav_stock),
    MENU(R.string.nav_menu)
}

internal enum class BackofficeNavigationMode { BOTTOM_BAR, RAIL, DRAWER }

internal val OwnerCompactSidebarWidth = 76.dp
internal val OwnerExpandedSidebarWidth = 204.dp

@Stable
internal class BackofficeSidebarState(initiallyCollapsed: Boolean = false) {
    var isCollapsed by mutableStateOf(initiallyCollapsed)
        private set

    fun toggle() {
        isCollapsed = !isCollapsed
    }

    companion object {
        val Saver = Saver<BackofficeSidebarState, Boolean>(
            save = { it.isCollapsed },
            restore = { BackofficeSidebarState(it) },
        )
    }
}

@Composable
internal fun rememberBackofficeSidebarState(): BackofficeSidebarState =
    rememberSaveable(saver = BackofficeSidebarState.Saver) { BackofficeSidebarState() }

internal val LocalBackofficeSidebarState = staticCompositionLocalOf { BackofficeSidebarState() }

internal fun backofficeNavigationMode(widthDp: Float, heightDp: Float): BackofficeNavigationMode = when {
    minOf(widthDp, heightDp) < 600f -> BackofficeNavigationMode.BOTTOM_BAR
    widthDp < 900f -> BackofficeNavigationMode.RAIL
    else -> BackofficeNavigationMode.DRAWER
}

private data class BackofficeNavigationItem(
    val section: BackofficeSection,
    val icon: ImageVector
)

private val backofficeNavigationItems = listOf(
    BackofficeNavigationItem(BackofficeSection.HOME, Icons.Outlined.Home),
    BackofficeNavigationItem(BackofficeSection.TRANSACTIONS, Icons.AutoMirrored.Outlined.ReceiptLong),
    BackofficeNavigationItem(BackofficeSection.FINANCE, Icons.Outlined.AccountBalanceWallet),
    BackofficeNavigationItem(BackofficeSection.STOCK, Icons.Outlined.Inventory2),
    BackofficeNavigationItem(BackofficeSection.MENU, Icons.Outlined.GridView)
)

/** Navigation persona is role based; individual entries remain permission based. */
internal fun isOwnerPersona(role: String?): Boolean = role?.trim()?.equals("owner", ignoreCase = true) == true

internal fun visibleBackofficeSections(role: String): List<BackofficeSection> =
    if (!AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) emptyList()
    else listOf(
        BackofficeSection.HOME,
        BackofficeSection.TRANSACTIONS,
        BackofficeSection.FINANCE,
        BackofficeSection.STOCK,
        BackofficeSection.MENU,
    )

internal data class BackofficePageNavigation(val title: String? = null, val onBack: (() -> Unit)? = null)
internal val LocalBackofficePageNavigation = staticCompositionLocalOf { BackofficePageNavigation() }

@Composable
fun BackofficeAdaptiveShell(
    userName: String,
    role: String,
    activeSection: BackofficeSection,
    onSectionSelected: (BackofficeSection) -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
    pageTitle: String? = null,
    pageSubtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onSettingsClick: () -> Unit = {},
    onSyncCenterClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    showPageHeader: Boolean = true,
    showProfileMenu: Boolean = true,
    showBottomBar: Boolean = true,
    isRootDestination: Boolean = false,
    topBarActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageNavigation = LocalBackofficePageNavigation.current
    val sidebarState = LocalBackofficeSidebarState.current
    val effectiveTitle = pageTitle ?: pageNavigation.title ?: activeSection.defaultRootTitle()
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val effectiveSubtitle = pageSubtitle ?: storeName.ifBlank { activeSection.defaultRootSubtitle() }
    val effectiveBack = onBack ?: pageNavigation.onBack
    val effectiveShowProfileMenu = showProfileMenu && effectiveBack == null
    var showSystemInfoSheet by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val app = context.applicationContext as? TbTerminalApplication
    val appContainer = app?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (offlineStatusFlow?.collectAsState(initial = OfflineStatus()) ?: remember { mutableStateOf(OfflineStatus()) })
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(appContainer) {
        devicePreferences = appContainer?.localAppSettingsDataSource?.getDevicePreferences() ?: DevicePreferences()
    }
    val isRootScreen = isRootDestination && effectiveBack == null

    CompositionLocalProvider(
        LocalBackofficeAccountSheet provides { showAccountSheet = true }
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val navigationMode = backofficeNavigationMode(maxWidth.value, maxHeight.value)
        val expandedNavigation = navigationMode == BackofficeNavigationMode.DRAWER
        val navigationItems = backofficeNavigationItems.filter { item ->
            item.section in visibleBackofficeSections(role)
        }
        if (navigationMode == BackofficeNavigationMode.BOTTOM_BAR) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    if (!isRootScreen && showPageHeader) {
                        CompactBackofficeTopBar(
                            title = effectiveTitle,
                            onBack = effectiveBack,
                            actions = topBarActions
                        )
                    }
                },
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val stroke = 1.dp.toPx()
                                    drawLine(
                                        color = Color(0xFFE2E8F0), 
                                        start = Offset(0f, 0f), 
                                        end = Offset(size.width, 0f), 
                                        strokeWidth = stroke
                                    )
                                },
                            containerColor = Color.White,
                            tonalElevation = 0.dp
                        ) {
                            navigationItems.forEach { item ->
                                val selected = item.section == activeSection
                                NavigationBarItem(
                                    modifier = Modifier.testTag("nav-${item.section.name}"),
                                    icon = { 
                                        Icon(
                                            item.icon, 
                                            contentDescription = null, 
                                            modifier = Modifier.size(24.dp)
                                        ) 
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.section.labelRes),
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
                                        )
                                    },
                                    selected = selected,
                                    onClick = { onSectionSelected(item.section) },
                                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF1B5E3C),
                                        selectedTextColor = Color(0xFF1B5E3C),
                                        indicatorColor = Color(0xFFEEF7F2),
                                        unselectedIconColor = Color(0xFF94A3B8),
                                        unselectedTextColor = Color(0xFF64748B)
                                    )
                                )
                            }
                        }
                    }
                }
            ) { paddingValues ->
                val baseModifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)

                if (isRootScreen) {
                    Column(
                        modifier = baseModifier.statusBarsPadding()
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            content(Modifier.fillMaxSize())
                        }
                    }
                } else {
                    content(baseModifier)
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                OwnerNavigationPanel(
                    expanded = expandedNavigation && !sidebarState.isCollapsed,
                    canToggle = expandedNavigation,
                    activeSection = activeSection,
                    onSectionSelected = onSectionSelected,
                    onToggle = sidebarState::toggle,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (showPageHeader) Modifier else Modifier.statusBarsPadding())
                ) {
                    if (showPageHeader) {
                        BackofficeTopBar(
                            userName = userName,
                            role = role,
                            pageTitle = effectiveTitle,
                            pageSubtitle = effectiveSubtitle,
                            offlineStatus = offlineStatus,
                            onBack = effectiveBack,
                            showProfileMenu = effectiveShowProfileMenu,
                            onSystemInfoClick = { showSystemInfoSheet = true },
                            onProfileClick = onProfileClick,
                            onSettingsClick = onSettingsClick,
                            onSyncCenterClick = onSyncCenterClick,
                            onReportsClick = onReportsClick,
                            onLogout = onLogout,
                            actions = topBarActions
                        )
                    }
                    content(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }

        if (showSystemInfoSheet) {
            BackofficeSystemInfoModalSheet(
                userName = userName,
                role = role,
                onSecondaryActionClick = onReportsClick,
                onDismiss = { showSystemInfoSheet = false },
            )
        }

        if (showAccountSheet) {
            BackofficeAccountBottomSheet(
                userName = userName,
                role = role,
                offlineStatus = offlineStatus,
                devicePreferences = devicePreferences,
                onDismiss = { showAccountSheet = false },
                onProfileClick = onProfileClick,
                onSettingsClick = onSettingsClick,
                onSyncCenterClick = onSyncCenterClick,
                onReportsClick = onReportsClick,
                onStoreSettingsClick = {
                    destinationNavigator?.invoke(AdminDestination.StoreSettings) ?: onSettingsClick()
                },
                onDeviceSettingsClick = {
                    destinationNavigator?.invoke(AdminDestination.DeviceSettings) ?: onSettingsClick()
                },
                onReceiptSettingsClick = {
                    destinationNavigator?.invoke(AdminDestination.ReceiptSettings) ?: onSettingsClick()
                },
                onLogout = onLogout,
            )
        }
    }
}
}

private fun BackofficeSection.defaultRootTitle(): String = when (this) {
    BackofficeSection.HOME -> "Dashboard"
    BackofficeSection.TRANSACTIONS -> "Transaksi"
    BackofficeSection.FINANCE -> "Keuangan"
    BackofficeSection.STOCK -> "Stok"
    BackofficeSection.MENU -> "Menu"
}

private fun BackofficeSection.defaultRootSubtitle(): String = ""

@Suppress("UNUSED_PARAMETER")
@Composable
private fun BackofficeTopBar(
    userName: String,
    role: String,
    pageTitle: String,
    pageSubtitle: String,
    offlineStatus: OfflineStatus = OfflineStatus(),
    onBack: (() -> Unit)?,
    showProfileMenu: Boolean = true,
    onSystemInfoClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSyncCenterClick: () -> Unit,
    onReportsClick: () -> Unit,
    onLogout: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        when {
            trimmed.isEmpty() -> "Pemilik Toko"
            trimmed.equals("owner", ignoreCase = true) || trimmed.equals("pemilik", ignoreCase = true) -> "Pemilik Toko"
            else -> trimmed
        }
    }

    val menuItems = buildList<RoleHeaderMenuItem> {
        add(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Person,
                label = "Profil Saya",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF475569),
                iconBgColor = Color(0xFFF1F5F9),
                onClick = onProfileClick,
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Storefront,
                label = "Identitas Toko",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF475569),
                iconBgColor = Color(0xFFF1F5F9),
                onClick = { destinationNavigator?.invoke(AdminDestination.StoreSettings) ?: onSettingsClick() },
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Print,
                label = "Perangkat & Printer",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF475569),
                iconBgColor = Color(0xFFF1F5F9),
                onClick = { destinationNavigator?.invoke(AdminDestination.DeviceSettings) ?: onSettingsClick() },
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                label = "Tampilan Struk",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF475569),
                iconBgColor = Color(0xFFF1F5F9),
                onClick = { destinationNavigator?.invoke(AdminDestination.ReceiptSettings) ?: onSettingsClick() },
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Assessment,
                label = "Laporan Bisnis",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF64748B),
                onClick = onReportsClick,
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.Outlined.Storefront,
                label = "Info Sistem & Toko",
                textColor = Color(0xFF334155),
                iconColor = Color(0xFF64748B),
                onClick = onSystemInfoClick,
            )
        )
        add(
            RoleHeaderMenuItem(
                icon = Icons.AutoMirrored.Outlined.Logout,
                label = "Keluar",
                textColor = Color(0xFFE11D48),
                iconColor = Color(0xFFE11D48),
                showDividerBefore = true,
                onClick = onLogout,
            )
        )
    }

    val storeName = LocalStoreIdentity.current.displayStoreName()
    val roleSubtitle = if (storeName.isNotBlank()) "PEMILIK · ${storeName.uppercase()}" else "PEMILIK TOKO"
    val statusBadge = remember(offlineStatus) {
        resolveRoleStatusBadge(offlineStatus = offlineStatus, onlineLabel = "Online · Akses Penuh")
    }
    BrandedRoleTopBar(
        displayName = displayName,
        defaultInitial = "P",
        roleSubtitle = roleSubtitle,
        statusBadgeText = statusBadge.text,
        statusBadgeDotColor = statusBadge.dotColor,
        statusBadgeTextColor = statusBadge.textColor,
        title = pageTitle,
        subtitle = pageSubtitle,
        onBackClick = onBack,
        onBrandClick = onSystemInfoClick,
        pillAvatarBgColor = Color(0xFFDCFCE7),
        pillAvatarTextColor = Color(0xFF166534),
        showProfileMenu = showProfileMenu,
        actions = { actions() },
        menuItems = menuItems,
    )
}

@Composable
internal fun OwnerNavigationPanel(
    expanded: Boolean,
    canToggle: Boolean,
    activeSection: BackofficeSection,
    onSectionSelected: (BackofficeSection) -> Unit,
    onToggle: () -> Unit,
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val sections = listOf(
        BackofficeSection.HOME,
        BackofficeSection.TRANSACTIONS,
        BackofficeSection.FINANCE,
        BackofficeSection.STOCK,
        BackofficeSection.MENU,
    )
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .width(if (expanded) OwnerExpandedSidebarWidth else OwnerCompactSidebarWidth)
                .fillMaxHeight()
                .testTag("owner-navigation-panel")
                .statusBarsPadding()
                .drawBehind {
                    val stroke = 0.75.dp.toPx()
                    drawLine(
                        color = dividerColor,
                        start = Offset(size.width - stroke / 2f, 0f),
                        end = Offset(size.width - stroke / 2f, size.height),
                        strokeWidth = stroke,
                    )
                }
                .padding(horizontal = if (expanded) 8.dp else 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OwnerSidebarBrand(
                expanded = expanded,
                canToggle = canToggle,
                onToggle = onToggle,
            )
            Spacer(Modifier.height(if (expanded) 16.dp else 12.dp))
            sections.forEach { section ->
                val item = backofficeNavigationItems.first { it.section == section }
                OwnerSidebarItem(
                    section = section,
                    icon = item.icon,
                    selected = activeSection == section,
                    expanded = expanded,
                    onClick = { onSectionSelected(section) },
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun OwnerSidebarBrand(
    expanded: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = if (expanded) 6.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
    ) {
        if (!expanded && canToggle) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.size(44.dp).testTag("owner-sidebar-toggle"),
            ) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = "Perbesar sidebar",
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(11.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.Storefront,
                        contentDescription = "TB Terminal",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (expanded) {
            Spacer(Modifier.width(10.dp))
            Text(
                "TB Terminal",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (canToggle) {
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(40.dp).testTag("owner-sidebar-toggle"),
                ) {
                    Icon(
                        Icons.Outlined.ChevronLeft,
                        contentDescription = "Perkecil sidebar",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerSidebarItem(
    section: BackofficeSection,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = stringResource(section.labelRes)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (expanded) 48.dp else 56.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .testTag("nav-${section.name}"),
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(12.dp),
    ) {
        if (expanded) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal fun String.toBackofficeRoleLabel(): String = when (lowercase()) {
    "owner" -> "Pemilik"
    "kasir", "cashier" -> "Kasir"
    else -> replaceFirstChar(Char::uppercase)
}


