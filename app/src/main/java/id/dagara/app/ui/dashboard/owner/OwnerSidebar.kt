package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.DagaraColorTokens

internal enum class OwnerSidebarActiveItem {
    BERANDA,
    TRANSAKSI,
    KEUANGAN,
    STOK,
    PENGATURAN,
}

private enum class OwnerSidebarStoreData(
    val label: String,
    val icon: ImageVector,
    val capability: AppCapability,
    val destination: AdminDestination,
) {
    CUSTOMERS("Pelanggan", OwnerIcons.Customers, AppCapability.CUSTOMERS, AdminDestination.Customers),
    SUPPLIERS("Supplier", OwnerIcons.SupplierTruck, AppCapability.SUPPLIERS, AdminDestination.Suppliers),
    QUOTATIONS("Penawaran", OwnerIcons.DocumentReport, AppCapability.QUOTATIONS, AdminDestination.Quotations),
}

@Composable
internal fun OwnerSidebarPanel(
    userName: String,
    role: String,
    storeName: String,
    activeItem: OwnerSidebarActiveItem,
    isPrinterConfigured: Boolean,
    colors: DagaraColorTokens,
    isPhone: Boolean,
    isRail: Boolean,
    showPrimaryTabs: Boolean,
    onToggleOrClose: () -> Unit,
    onSwitchTenant: (() -> Unit)?,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit,
    onSettingsClick: () -> Unit,
    onLockScreenClick: (() -> Unit)?,
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Membuka Pelanggan, Supplier, atau Penawaran; `null` = kelompoknya tidak tampil. */
    onOpenDestination: ((AdminDestination) -> Unit)? = LocalAdminDestinationNavigator.current,
) {
    val capabilities = effectiveCapabilitiesFor(role)
    fun can(capability: AppCapability) = AppAccessPolicy.can(capabilities, capability)
    val displayUserName = normalizeOwnerDisplayName(userName)
    val displayStoreName = storeName.trim().ifEmpty { "Toko Utama" }
    val storeInitials = remember(displayStoreName) { formatStoreInitials(displayStoreName) }
    val userInitial = displayUserName.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    val showPrinterDot = !isPrinterConfigured && can(AppCapability.DEVICE_SETTINGS)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.headerSidebarBilahBawah)
            .then(
                if (!isPhone) {
                    Modifier.border(width = 0.dp, color = Color.Transparent)
                } else {
                    Modifier
                }
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. Logo Dagara + tutup / ciutkan
        SidebarHeaderRow(
            colors = colors,
            isPhone = isPhone,
            isRail = isRail,
            onToggleOrClose = onToggleOrClose,
        )

        // 2. Blok usaha
        SidebarBusinessBlock(
            storeInitials = storeInitials,
            storeName = displayStoreName,
            isRail = isRail,
            colors = colors,
            enabled = onSwitchTenant != null,
            onClick = { onSwitchTenant?.invoke() },
        )

        // Konten utama dapat digulir saat tinggi sempit
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
        ) {
            // 3. Utama (HANYA tablet) + garis (hanya tablet)
            if (showPrimaryTabs) {
                if (!isRail) {
                    Text(
                        text = "Utama",
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teksKedua,
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                val tabs = buildList {
                    add(
                        Triple(
                            OwnerSidebarActiveItem.BERANDA,
                            "Beranda" to OwnerIcons.Home,
                            DashboardNavDestination.BERANDA,
                        )
                    )
                    if (can(AppCapability.ALL_TRANSACTIONS)) {
                        add(
                            Triple(
                                OwnerSidebarActiveItem.TRANSAKSI,
                                "Transaksi" to OwnerIcons.Receipt,
                                DashboardNavDestination.TRANSAKSI,
                            )
                        )
                    }
                    if (can(AppCapability.FINANCIAL_ANALYTICS) ||
                        can(AppCapability.CASH_SESSIONS) ||
                        can(AppCapability.RECEIVABLES)
                    ) {
                        add(
                            Triple(
                                OwnerSidebarActiveItem.KEUANGAN,
                                "Keuangan" to OwnerIcons.Wallet,
                                DashboardNavDestination.KEUANGAN,
                            )
                        )
                    }
                    if (can(AppCapability.STOCK) ||
                        can(AppCapability.PRODUCTS)
                    ) {
                        add(
                            Triple(
                                OwnerSidebarActiveItem.STOK,
                                "Produk" to OwnerIcons.Box,
                                DashboardNavDestination.STOK,
                            )
                        )
                    }
                }
                tabs.forEach { (itemKey, labelAndIcon, destination) ->
                    SidebarNavItemRow(
                        label = labelAndIcon.first,
                        icon = labelAndIcon.second,
                        selected = activeItem == itemKey,
                        isRail = isRail,
                        colors = colors,
                        showStatusDot = false,
                        isDanger = false,
                        onClick = { onSelectPrimaryTab(destination) },
                        testTag = "owner-sidebar-${itemKey.name}",
                    )
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.garis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            // 4. Data toko
            val storeData = OwnerSidebarStoreData.entries.filter { can(it.capability) }
            if (onOpenDestination != null && storeData.isNotEmpty()) {
                if (!isRail) {
                    Text(
                        text = "Data toko",
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teksKedua,
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                storeData.forEach { item ->
                    SidebarNavItemRow(
                        label = item.label,
                        icon = item.icon,
                        selected = false,
                        isRail = isRail,
                        colors = colors,
                        showStatusDot = false,
                        isDanger = false,
                        onClick = { onOpenDestination(item.destination) },
                        testTag = "owner-sidebar-${item.name}",
                    )
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.garis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            // 5. Pengaturan
            SidebarNavItemRow(
                label = "Pengaturan",
                icon = Icons.Outlined.Settings,
                selected = activeItem == OwnerSidebarActiveItem.PENGATURAN,
                isRail = isRail,
                colors = colors,
                showStatusDot = showPrinterDot,
                isDanger = false,
                onClick = onSettingsClick,
                testTag = "owner-sidebar-SETTINGS",
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = colors.garis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )

            // 6. Kunci layar
            if (onLockScreenClick != null) {
                SidebarNavItemRow(
                    label = "Kunci layar",
                    icon = Icons.Outlined.Lock,
                    selected = false,
                    isRail = isRail,
                    colors = colors,
                    showStatusDot = false,
                    isDanger = false,
                    onClick = onLockScreenClick,
                    testTag = "owner-sidebar-LOCK",
                )
            }
        }

        // 7. Kaki tetap: profil + tombol keluar merah
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        SidebarFooter(
            userName = displayUserName,
            userInitial = userInitial,
            isRail = isRail,
            colors = colors,
            onProfileClick = onProfileClick,
            onLogoutClick = onLogoutClick,
        )
    }
}

@Composable
internal fun SidebarHeaderRow(
    colors: DagaraColorTokens,
    isPhone: Boolean,
    isRail: Boolean,
    onToggleOrClose: () -> Unit,
    toggleTestTag: String = "owner-sidebar-toggle",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(
                start = if (isRail) 16.dp else 20.dp,
                end = 12.dp,
                top = 12.dp,
                bottom = 8.dp,
            ),
        horizontalArrangement = if (isRail) Arrangement.Center else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isRail) {
            DagaraSidebarBrandMark(colors = colors)
        }
        val toggleIcon = when {
            isRail -> Icons.Outlined.Menu
            isPhone -> Icons.Outlined.Close
            else -> Icons.AutoMirrored.Outlined.ViewSidebar
        }
        val toggleDesc = when {
            isRail -> "Buka menu"
            isPhone -> "Tutup menu"
            else -> "Ciutkan menu"
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onToggleOrClose)
                .semantics { contentDescription = toggleDesc }
                .testTag(toggleTestTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = toggleIcon,
                contentDescription = toggleDesc,
                tint = colors.teksKedua,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DagaraSidebarBrandMark(colors: DagaraColorTokens) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val markColor = if (colors.isDark) colors.teks else colors.hijau
        val wordColor = colors.teks
        Canvas(modifier = Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            val body = Path().apply {
                moveTo(w * 0.16f, h * 0.42f)
                lineTo(w * 0.50f, h * 0.42f)
                lineTo(w * 0.50f, h * 0.12f)
                cubicTo(w * 0.88f, h * 0.12f, w * 0.92f, h * 0.88f, w * 0.50f, h * 0.88f)
                lineTo(w * 0.16f, h * 0.88f)
                close()
            }
            drawPath(body, color = markColor)
            val corner = Path().apply {
                moveTo(w * 0.44f, h * 0.12f)
                lineTo(w * 0.16f, h * 0.36f)
                lineTo(w * 0.44f, h * 0.36f)
                close()
            }
            drawPath(corner, color = markColor)
        }
        Text(
            text = "dagara",
            style = berandaTextStyle(
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = wordColor,
                letterSpacing = (-0.4).sp,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SidebarBusinessBlock(
    storeInitials: String,
    storeName: String,
    isRail: Boolean,
    colors: DagaraColorTokens,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val block: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(
                    if (isRail) Modifier
                    else Modifier.border(1.dp, colors.garis, RoundedCornerShape(12.dp))
                )
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = if (isRail) 6.dp else 12.dp, vertical = 10.dp)
                .testTag("owner-sidebar-business"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isRail) Arrangement.Center else Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.tombol),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = storeInitials,
                    style = berandaTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teksTombol,
                    ),
                )
            }
            if (!isRail) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = storeName,
                        style = berandaTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Pemilik · Pindah usaha",
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.teksKedua,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (enabled) {
                    Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (isRail) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
            tooltip = { PlainTooltip { Text("Pindah usaha ($storeName)") } },
            state = rememberTooltipState(),
        ) {
            block()
        }
    } else {
        block()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SidebarNavItemRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    isRail: Boolean,
    colors: DagaraColorTokens,
    showStatusDot: Boolean,
    isDanger: Boolean,
    onClick: () -> Unit,
    testTag: String,
    /** Jumlah yang menunggu, mis. data belum terkirim; di rel cukup titiknya. */
    badgeCount: Int = 0,
) {
    val contentRow: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            if (selected) {
                // Penanda aktif putaran 12: garis hijau tegak 3x24 di tepi kiri sidebar (tanpa latar kotak)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = 3.dp, height = 24.dp)
                        .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                        .background(colors.grafikDanPenandaAktif)
                        .testTag("${testTag}-active-bar"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .semantics {
                        this.selected = selected
                        contentDescription = label
                    }
                    .testTag(testTag)
                    .padding(horizontal = if (isRail) 0.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isRail) Arrangement.Center else Arrangement.spacedBy(12.dp),
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = when {
                            isDanger -> colors.merah
                            selected -> colors.grafikDanPenandaAktif
                            else -> colors.teksKedua
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    if (isRail && (showStatusDot || badgeCount > 0)) {
                        Box(
                            modifier = Modifier
                                .offset(x = 3.dp, y = (-2).dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.headerSidebarBilahBawah)
                                .padding(1.dp)
                                .clip(CircleShape)
                                .background(colors.titikLonceng)
                                .testTag("${testTag}-dot"),
                        )
                    }
                }
                if (!isRail) {
                    Text(
                        text = label,
                        style = berandaTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isDanger) colors.merah else colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (badgeCount > 0) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            style = berandaTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teksPeringatan,
                                tabularNumbers = true,
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.latarKuning)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("${testTag}-badge"),
                        )
                    }
                    if (showStatusDot) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.titikLonceng)
                                .testTag("${testTag}-dot"),
                        )
                    }
                }
            }
        }
    }

    if (isRail) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState(),
        ) {
            contentRow()
        }
    } else {
        contentRow()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SidebarFooter(
    userName: String,
    userInitial: String,
    isRail: Boolean,
    colors: DagaraColorTokens,
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    profileCaption: String = "Lihat profil",
    testTagPrefix: String = "owner-sidebar",
) {
    if (isRail) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
                tooltip = { PlainTooltip { Text("$userName · Lihat profil") } },
                state = rememberTooltipState(),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onProfileClick)
                        .testTag("$testTagPrefix-profile"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.latarProfil),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = userInitial,
                            style = berandaTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                            ),
                        )
                    }
                }
            }

            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
                tooltip = { PlainTooltip { Text("Keluar dari akun") } },
                state = rememberTooltipState(),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onLogoutClick)
                        .testTag("$testTagPrefix-logout"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = OwnerIcons.Logout,
                        contentDescription = "Keluar dari akun",
                        tint = colors.merah,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onProfileClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("$testTagPrefix-profile"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.latarProfil),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = userInitial,
                        style = berandaTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName,
                        style = berandaTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = profileCaption,
                        style = berandaTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.teksKedua,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onLogoutClick)
                    .testTag("$testTagPrefix-logout"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = OwnerIcons.Logout,
                    contentDescription = "Keluar dari akun",
                    tint = colors.merah,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
