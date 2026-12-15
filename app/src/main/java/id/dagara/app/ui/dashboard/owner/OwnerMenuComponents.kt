package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.components.notifications.resolveHeaderStatusDotColor
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.NotificationTheme
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerTabletLine
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.util.Locale

private val MenuChevronColor = Color(0xFF3A3D3B)

@Immutable
internal data class OwnerMenuUiState(
    val userName: String = "Pemilik Toko",
    val role: String = "OWNER",
    val storeName: String = "",
    // TODO: Muat foto profil melingkar saat UserProfile menyediakan URL foto.
    val photoUrl: String? = null,
    val synced: Boolean = true,
    val syncSubtitle: String = "Status sinkronisasi aktif",
    val pendingSyncReviewCount: Int = 0,
) {
    val roleLabel: String
        get() = formatMenuRoleLabel(role)

    val initial: String
        get() = userName.trim().firstOrNull()?.uppercase() ?: "P"
}

internal fun sampleReferenceMenuState(
    role: String = "OWNER",
    userName: String = "Pemilik Toko"
): OwnerMenuUiState = OwnerMenuUiState(
    userName = userName,
    role = role,
    storeName = "",
    photoUrl = null,
    synced = true,
    syncSubtitle = "Status sinkronisasi aktif"
)

internal fun formatMenuRoleLabel(role: String?): String {
    return when (role?.trim()?.lowercase(Locale.ROOT)) {
        "owner" -> "Owner"
        "kasir" -> "Kasir"
        else -> {
            val cleaned = role?.trim().orEmpty()
            if (cleaned.isEmpty()) "Owner"
            else cleaned.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }
}

internal fun buildOwnerMenuGroups(
    role: String?,
    syncSubtitle: String,
    pendingSyncReviewCount: Int = 0,
    onDestinationClick: (AdminDestination) -> Unit
): List<OwnerPlainMenuGroup> {
    val storeItems = buildList {
        if (AppAccessPolicy.can(role, AppCapability.CUSTOMERS)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-customers",
                    title = "Pelanggan",
                    subtitle = "Data & riwayat belanja pelanggan",
                    icon = OwnerIcons.Customers,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.Customers) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.ALL_TRANSACTIONS)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-quotations",
                    title = "Penawaran",
                    subtitle = "Daftar penawaran harga pelanggan",
                    icon = OwnerIcons.DocumentReport,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.Quotations) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.SUPPLIERS)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-suppliers",
                    title = "Supplier",
                    subtitle = "Kontak & riwayat pembelian",
                    icon = OwnerIcons.SupplierTruck,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.Suppliers) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.USER_MANAGEMENT)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-users",
                    title = "Pengguna & akses",
                    subtitle = "Kasir, peran, dan PIN",
                    icon = OwnerIcons.UserSingle,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.UserManagement) }
                )
            )
        }
    }

    val systemItems = buildList {
        if (AppAccessPolicy.can(role, AppCapability.SYNC)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-sync",
                    title = "Sinkronisasi",
                    subtitle = syncSubtitle,
                    icon = OwnerIcons.SyncArrows,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.SyncCenter) }
                )
            )
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-sync-reviews",
                    title = "Perlu ditinjau",
                    subtitle = if (pendingSyncReviewCount > 0) {
                        "$pendingSyncReviewCount item menunggu keputusan owner"
                    } else {
                        "Tinjau konflik sinkronisasi kasir"
                    },
                    icon = OwnerIcons.Bell,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.SyncReviews) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.FINANCIAL_ANALYTICS)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-export",
                    title = "Ekspor data",
                    subtitle = "Unduh laporan dalam format CSV",
                    icon = OwnerIcons.Download,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.ExportData) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.MANAGE_INVENTORY)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-import",
                    title = "Impor data",
                    subtitle = "Impor produk, pelanggan, supplier & saldo awal CSV",
                    icon = OwnerIcons.Plus,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.ImportData) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.AUDIT)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-activity",
                    title = "Riwayat aktivitas",
                    subtitle = "Catatan perubahan data",
                    icon = OwnerIcons.ActivityClock,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.OperationalAudit) }
                )
            )
        }
        if (AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
            add(
                OwnerPlainMenuItem(
                    tag = "owner-menu-item-active-sessions",
                    title = "Sesi login aktif",
                    subtitle = "Kelola perangkat masuk & cabut akses",
                    icon = OwnerIcons.SecurityShieldCheck,
                    iconTint = OwnerGreenInk,
                    onClick = { onDestinationClick(AdminDestination.ActiveSessions) }
                )
            )
        }
    }

    return buildList {
        if (storeItems.isNotEmpty()) {
            add(OwnerPlainMenuGroup(title = "Kelola toko", items = storeItems))
        }
        if (systemItems.isNotEmpty()) {
            add(OwnerPlainMenuGroup(title = "Sistem & keamanan", items = systemItems))
        }
    }
}

/**
 * Tombol lonceng notifikasi di top bar hijau Menu (area visual 44dp, area sentuh 48dp).
 */
@Composable
internal fun OwnerMenuNotificationButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(width = 44.dp, height = 48.dp)
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(align = Alignment.Center, unbounded = true)
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .semantics { contentDescription = "Notifikasi" }
                .testTag("owner-menu-notification-btn"),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Bell,
                tint = OnBrand,
                size = 22.dp
            )
        }
    }
}

/**
 * Kartu profil kaca pada hero hijau Menu (radius 20dp, latar putih 12%, border putih 14%):
 * - HP: avatar 52dp, judul nama 18sp Bold, badge peran + nama toko.
 * - Tablet: avatar 56dp, judul nama 19sp Bold, ditambatkan di bagian bawah panel hijau.
 */
@Composable
internal fun OwnerMenuProfileCard(
    state: OwnerMenuUiState,
    isTablet: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(20.dp)
    val avatarSize = if (isTablet) 56.dp else 52.dp
    val initialFontSize = if (isTablet) 22.sp else 21.sp
    val nameFontSize = if (isTablet) 19.sp else 18.sp
    val syncLabel = if (state.synced) "tersinkron" else "offline"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .reportOwnerAvatarAnchor(LocalOwnerAccountAnchorReporter.current)
            .clip(cardShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.14f), shape = cardShape)
            .semantics(mergeDescendants = true) {
                contentDescription = "Akun ${state.userName}, $syncLabel"
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(start = 16.dp, top = 16.dp, end = 14.dp, bottom = 16.dp)
            .testTag("owner-menu-avatar-btn"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.size(avatarSize)) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(SurfaceWhite),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.initial,
                    style = ownerTextStyle(
                        fontSize = initialFontSize,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OwnerHeroGreen
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            val menuSyncDotColor = resolveHeaderStatusDotColor(
                offlineStatus = LocalOfflineStatus.current,
                synced = state.synced,
                onlineColor = OwnerOnlineDot,
                warningColor = NotificationTheme.colors.warning,
                errorColor = NotificationTheme.colors.error,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(menuSyncDotColor)
                    .border(width = 2.5.dp, color = OwnerHeroGreen, shape = CircleShape)
                    .testTag("owner-menu-sync-dot")
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = state.userName,
                style = ownerTextStyle(
                    fontSize = nameFontSize,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner-menu-profile-name")
            )

            OwnerProfileMetadataWrapRow {
                OwnerRoleBadgePill(
                    roleLabel = state.roleLabel,
                    modifier = Modifier.testTag("owner-menu-role-badge")
                )

                if (state.storeName.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.testTag("owner-menu-store-name")
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.StoreBuilding,
                            tint = OnBrand,
                            size = 14.dp
                        )
                        Text(
                            text = state.storeName,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.88f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = OnBrand,
            size = 22.dp
        )
    }
}

@Composable
private fun OwnerProfileMetadataWrapRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val hGap = 8.dp.roundToPx()
        val vGap = 6.dp.roundToPx()

        if (placeables.size == 2) {
            val first = placeables[0]
            val second = placeables[1]
            val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else first.width + hGap + second.width
            val singleLine = first.width + hGap + second.width <= maxW
            if (singleLine) {
                val height = maxOf(first.height, second.height)
                layout(maxW, height) {
                    first.placeRelative(0, (height - first.height) / 2)
                    second.placeRelative(first.width + hGap, (height - second.height) / 2)
                }
            } else {
                val height = first.height + vGap + second.height
                layout(maxW, height) {
                    first.placeRelative(0, 0)
                    second.placeRelative(0, first.height + vGap)
                }
            }
        } else {
            val width = placeables.maxOfOrNull { it.width } ?: 0
            val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else width
            val height = placeables.sumOf { it.height }
            layout(maxW, height) {
                var y = 0
                placeables.forEach {
                    it.placeRelative(0, y)
                    y += it.height
                }
            }
        }
    }
}

@Composable
internal fun OwnerRoleBadgePill(
    roleLabel: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.18f))
            .padding(start = 7.dp, top = 3.dp, end = 9.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.Shield,
            tint = OnBrand,
            size = 13.dp
        )
        Text(
            text = roleLabel,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Seksi daftar Menu adaptif mengikuti desain referensi HP & Tablet:
 * - HP: judul 17sp (padding kiri 21dp), ikon polos 26dp, tinggi baris min 78dp, garis pemisah dari teks (75dp).
 * - Tablet: judul 16sp, ikon 19dp dalam lingkaran 40dp #E4F1E9, tinggi baris min 72dp, garis pemisah dari teks (52dp).
 */
@Composable
internal fun OwnerMenuSection(
    group: OwnerPlainMenuGroup,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = group.title,
            style = ownerTextStyle(
                fontSize = if (isTablet) 16.sp else 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier
                .then(
                    if (isTablet) {
                        Modifier.padding(bottom = 4.dp)
                    } else {
                        Modifier.padding(start = 21.dp, end = 21.dp, bottom = 8.dp)
                    }
                )
                .semantics { heading() }
        )

        group.items.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isTablet) 52.dp else 75.dp,
                            end = if (isTablet) 0.dp else 21.dp
                        )
                        .height(1.dp)
                        .background(if (isTablet) OwnerTabletLine else OwnerLine)
                )
            }
            OwnerMenuRow(
                item = item,
                isTablet = isTablet
            )
        }
    }
}

@Composable
private fun OwnerMenuRow(
    item: OwnerPlainMenuItem,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val description = if (item.subtitle != null) "${item.title}, ${item.subtitle}" else item.title

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isTablet) 72.dp else 78.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = item.onClick
            )
            .padding(
                start = if (isTablet) 0.dp else 28.dp,
                end = if (isTablet) 0.dp else 16.dp,
                top = 14.dp,
                bottom = 14.dp
            )
            .testTag(item.tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isTablet) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(OwnerIconTintSoft),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = item.icon,
                    tint = item.iconTint,
                    size = 19.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            OwnerVectorIcon(
                imageVector = item.icon,
                tint = item.iconTint,
                size = 26.dp
            )
            Spacer(modifier = Modifier.width(21.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 3.dp else 6.dp)
        ) {
            Text(
                text = item.title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle != null) {
                Text(
                    text = item.subtitle,
                    style = ownerTextStyle(
                        fontSize = if (isTablet) 13.sp else 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerTextMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = MenuChevronColor,
            size = if (isTablet) 20.dp else 22.dp
        )
    }
}

internal fun formatMenuSyncSubtitle(
    offlineStatus: OfflineStatus,
    syncSnapshot: SyncMonitoringSnapshot,
    synced: Boolean,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (syncSnapshot.totalSyncing > 0) {
        return "Sedang menyinkronkan..."
    }
    val failed = maxOf(syncSnapshot.totalFailed, offlineStatus.failedSyncCount)
    if (failed > 0) {
        return "$failed item gagal sinkron"
    }
    val pending = maxOf(syncSnapshot.totalPending, offlineStatus.pendingSyncCount)
    if (pending > 0) {
        return "$pending antrean menunggu"
    }
    val latestSyncedAt = syncSnapshot.queueItems
        .asSequence()
        .filter { it.syncStatus == SyncStatus.SYNCED }
        .maxOfOrNull { it.updatedAt }
    if (latestSyncedAt != null && latestSyncedAt > 0L) {
        val elapsedMinutes = ((nowMillis - latestSyncedAt) / 60_000L).coerceAtLeast(0L)
        return when {
            elapsedMinutes < 1L -> "Terakhir baru saja"
            elapsedMinutes < 60L -> "Terakhir $elapsedMinutes menit lalu"
            elapsedMinutes < 24L * 60L -> "Terakhir ${elapsedMinutes / 60L} jam lalu"
            else -> "Terakhir ${elapsedMinutes / (24L * 60L)} hari lalu"
        }
    }
    return when {
        synced -> "Semua data tersinkron"
        !offlineStatus.isInternetOnline -> "Menunggu koneksi internet"
        else -> "Status sinkronisasi aktif"
    }
}
