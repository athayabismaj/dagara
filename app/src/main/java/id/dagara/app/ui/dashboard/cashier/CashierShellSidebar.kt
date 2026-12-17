package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.dashboard.RoleHeaderDropdownItem
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.offline.OfflineStatusIndicatorHost
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite

private val CashierSidebarBackground = SurfaceWhite
private val CashierSidebarTextPrimary = OwnerTextPrimary
private val CashierSidebarTextSecondary = OwnerTextMuted
private val CashierSidebarLine = OwnerLine
private val CashierSidebarTeal = OwnerGreenInk
private val CashierSidebarSelected = OwnerIconTintSoft

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun CashierShellSidebar(
    userName: String,
    role: String,
    storeName: String = "",
    activeDestination: CashierDestination,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onStockCheckClick: () -> Unit = {},
    onCustomersClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onReceivablePaymentsClick: () -> Unit,
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onSyncDataClick: () -> Unit = {},
    syncBadgeCount: Int = 0,
    onLogout: () -> Unit,
    onLockClick: () -> Unit = {},
    onTerminalInfoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CashierSidebarBackground)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = CashierSidebarLine,
                    start = Offset(size.width - strokePx / 2f, 0f),
                    end = Offset(size.width - strokePx / 2f, size.height),
                    strokeWidth = strokePx
                )
            }
            .statusBarsPadding()
    ) {
        CashierSidebarBrand(
            storeName = storeName,
            onTerminalInfoClick = onTerminalInfoClick,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CashierSidebarSectionHeader("TRANSAKSI")
            CashierShellSidebarItem(
                icon = OwnerIcons.Cart,
                text = "POS",
                isActive = activeDestination == CashierDestination.Pos,
                onClick = onPosClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.Receipt,
                text = "Riwayat Transaksi",
                isActive = activeDestination == CashierDestination.TransactionHistory,
                onClick = onTransactionHistoryClick
            )

            Spacer(modifier = Modifier.height(14.dp))
            CashierSidebarSectionHeader("PELANGGAN & PIUTANG")
            CashierShellSidebarItem(
                icon = OwnerIcons.Wallet,
                text = "Piutang Pelanggan",
                isActive = activeDestination == CashierDestination.Receivables,
                onClick = onReceivablesClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.CreditCard,
                text = "Pembayaran Piutang",
                isActive = activeDestination == CashierDestination.ReceivablePayments,
                onClick = onReceivablePaymentsClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.Customers,
                text = "Pelanggan",
                isActive = activeDestination == CashierDestination.Customers,
                onClick = onCustomersClick
            )

            Spacer(modifier = Modifier.height(14.dp))
            CashierSidebarSectionHeader("SHIFT & SISTEM")
            CashierShellSidebarItem(
                icon = OwnerIcons.Banknote,
                text = "Kas Harian & Shift",
                isActive = activeDestination == CashierDestination.CashSession,
                onClick = onCashSessionClick
            )
            CashierShellSidebarItem(
                icon = OwnerIcons.SyncArrows,
                text = "Sinkron Data",
                isActive = activeDestination == CashierDestination.SyncData,
                badgeCount = syncBadgeCount,
                onClick = onSyncDataClick
            )
        }
        OfflineStatusIndicatorHost(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            onClick = onSyncDataClick,
        )
        HorizontalDivider(color = OwnerDivider)
        CashierSidebarProfileSection(
            userName = userName,
            role = role,
            storeName = storeName,
            onProfileClick = onProfileClick,
            onSettingsClick = onSettingsClick,
            onLogout = onLogout,
            onLockClick = onLockClick
        )
    }
}

@Composable
private fun CashierSidebarSectionHeader(title: String) {
    Text(
        text = title,
        style = ownerTextStyle(
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = CashierSidebarTextSecondary,
            letterSpacing = 0.6.sp
        ),
        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp)
    )
}

@Composable
private fun CashierSidebarBrand(
    storeName: String = "",
    onTerminalInfoClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTerminalInfoClick)
            .padding(start = 18.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(40.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(11.dp))
                    .background(OwnerHeroGreen),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Storefront,
                    tint = OnBrand,
                    size = 20.dp
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .background(SurfaceWhite, CircleShape)
                    .padding(1.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(OwnerOnlineDot)
                )
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = storeName.trim().ifBlank { AppBranding.PRODUCT_NAME },
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Terminal Kasir",
                style = ownerTextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
        }
    }
}

@Composable
private fun CashierShellSidebarItem(
    icon: ImageVector,
    text: String,
    isActive: Boolean = false,
    tint: Color = CashierSidebarTextPrimary,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val contentColor = if (isActive) CashierSidebarTeal else tint

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) CashierSidebarSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = if (isActive) CashierSidebarTeal else CashierSidebarTextSecondary,
            contentDescription = text,
            size = 20.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(OwnerAmberBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = ownerTextStyle(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = OwnerAmberInk,
                        tabularNumbers = true
                    )
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun CashierSidebarProfileSection(
    userName: String,
    role: String,
    storeName: String = "",
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
    onLockClick: () -> Unit = {}
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        if (trimmed.isEmpty() || trimmed.equals("kasir", ignoreCase = true)) {
            "Kasir"
        } else {
            trimmed
        }
    }
    val userInitial = remember(displayName) {
        displayName.firstOrNull()?.uppercase() ?: "K"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (expanded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OwnerBorder),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Person,
                        label = "Profil Saya",
                        textColor = Ink,
                        iconColor = Muted,
                        onClick = {
                            expanded = false
                            onProfileClick()
                        }
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Settings,
                        label = "Pengaturan",
                        textColor = Ink,
                        iconColor = Muted,
                        onClick = {
                            expanded = false
                            onSettingsClick()
                        }
                    )
                    HorizontalDivider(
                        color = OwnerDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.Outlined.Lock,
                        label = "Kunci Layar (PIN)",
                        textColor = Ink,
                        iconColor = Muted,
                        trailingBadge = "Shift",
                        onClick = {
                            expanded = false
                            onLockClick()
                        }
                    )
                    RoleHeaderDropdownItem(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        label = "Keluar",
                        textColor = FieldErrorColor,
                        iconColor = FieldErrorColor,
                        onClick = {
                            expanded = false
                            onLogout()
                        }
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(BrandTint),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userInitial,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = OwnerGreenInk
                    )
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = storeName.trim().takeIf(String::isNotBlank)?.let { "KASIR · ${it.uppercase()}" } ?: "KASIR",
                    style = ownerTextStyle(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = if (expanded) OwnerGreenInk else Muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
