package id.dagara.app.ui.kasir.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.SidebarFooter
import id.dagara.app.ui.dashboard.owner.SidebarHeaderRow
import id.dagara.app.ui.dashboard.owner.SidebarNavItemRow
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.dashboard.owner.formatStoreInitials
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private val KasirMenu.icon: ImageVector
    get() = when (this) {
        KasirMenu.KASIR -> OwnerIcons.Cart
        KasirMenu.NOTIFIKASI -> OwnerIcons.Bell
        KasirMenu.LAPORAN -> KeuanganIcons.ChartUp
        KasirMenu.PENGATURAN -> Icons.Outlined.Settings
        KasirMenu.KAS_SHIFT -> OwnerIcons.Banknote
        KasirMenu.KUNCI_LAYAR -> OwnerIcons.LockClosed
    }

/** Sidebar kasir: toko, menu berkelompok, lalu profil dan Keluar di kaki. */
@Composable
internal fun KasirSidebar(
    userName: String,
    storeName: String,
    storeCaption: String,
    groups: List<List<KasirSidebarItem>>,
    activeMenu: KasirMenu?,
    isPhone: Boolean,
    isRail: Boolean,
    onToggleOrClose: () -> Unit,
    onMenuClick: (KasirMenu) -> Unit,
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val displayName = userName.trim().ifEmpty { "Kasir" }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.headerSidebarBilahBawah)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SidebarHeaderRow(
            colors = colors,
            isPhone = isPhone,
            isRail = isRail,
            onToggleOrClose = onToggleOrClose,
            toggleTestTag = "kasir-sidebar-toggle",
        )
        KasirStoreBlock(
            storeName = storeName,
            caption = storeCaption,
            isRail = isRail,
            colors = colors,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            groups.forEachIndexed { index, group ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colors.garis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                group.forEach { item ->
                    SidebarNavItemRow(
                        label = item.menu.label,
                        icon = item.menu.icon,
                        selected = item.menu == activeMenu,
                        isRail = isRail,
                        colors = colors,
                        showStatusDot = item.hasDot,
                        isDanger = false,
                        onClick = { onMenuClick(item.menu) },
                        testTag = "kasir-sidebar-${item.menu.name}",
                        badgeCount = item.badgeCount,
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        SidebarFooter(
            userName = displayName,
            userInitial = displayName.first().uppercase(),
            isRail = isRail,
            colors = colors,
            onProfileClick = onProfileClick,
            onLogoutClick = onLogoutClick,
            profileCaption = "Kasir · Lihat profil",
            testTagPrefix = "kasir-sidebar",
        )
    }
}

@Composable
private fun KasirStoreBlock(
    storeName: String,
    caption: String,
    isRail: Boolean,
    colors: DagaraColorTokens,
) {
    val initials = remember(storeName) { formatStoreInitials(storeName) }
    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (isRail) Modifier else Modifier.border(1.dp, colors.garis, RoundedCornerShape(12.dp)))
            .padding(horizontal = if (isRail) 6.dp else 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("kasir-sidebar-store"),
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
                text = initials,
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
                    text = caption,
                    style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.teksKedua),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview(widthDp = 304, heightDp = 720)
@Composable
private fun KasirSidebarPreview() {
    DagaraTheme {
        KasirSidebar(
            userName = "Kasir",
            storeName = "Nama toko",
            storeCaption = "Pusat · Kasir 04",
            groups = buildKasirSidebar(
                AppAccessPolicy.defaultCapabilitiesForRole("KASIR"),
                KasirSidebarSignals(isPrinterConfigured = false, isShiftOpen = true, unsentCount = 2),
            ),
            activeMenu = KasirMenu.KASIR,
            isPhone = true,
            isRail = false,
            onToggleOrClose = {},
            onMenuClick = {},
            onProfileClick = {},
            onLogoutClick = {},
            modifier = Modifier.width(OwnerBerandaDimens.sidebarHP),
        )
    }
}
