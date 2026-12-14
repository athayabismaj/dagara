package id.dagara.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineConnectionStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.components.notifications.StatusBannerHost
import id.dagara.app.ui.theme.TbBackground
import id.dagara.app.ui.theme.TbGreenDark
import id.dagara.app.ui.theme.TbGreenLight
import id.dagara.app.ui.theme.TbSurfaceMuted
import id.dagara.app.ui.theme.TbText
import id.dagara.app.ui.theme.TbterminalappTheme

/**
 * TopBar ramping untuk layar anak (child destination: form, detail, audit).
 * Minimalis, tinggi minimal 48dp, target sentuh tombol kembali 48dp,
 * judul 16sp semibold satu baris, tanpa border kaku atau subtitle panjang.
 */
@Composable
fun CompactBackofficeTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(
        color = TbBackground,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("topbar-back-button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TbSurfaceMuted,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Kembali",
                                    tint = TbText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TbText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions
            )
        }
    }
}

/**
 * Legacy compatibility alias delegating to the unified [StatusBannerHost].
 */
@Composable
fun BackofficeGlobalStatusBanner(
    offlineStatus: OfflineStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoginScreen: Boolean = false,
) {
    StatusBannerHost(
        offlineStatus = offlineStatus,
        isLoginScreen = isLoginScreen,
        onBannerClick = onClick,
        applyStatusBarsPadding = false,
        modifier = modifier,
    )
}

internal data class RoleStatusBadgeSpec(
    val text: String,
    val dotColor: Color,
    val textColor: Color,
)

internal fun resolveRoleStatusBadge(
    offlineStatus: OfflineStatus,
    onlineLabel: String,
): RoleStatusBadgeSpec {
    return when {
        !offlineStatus.isInternetOnline -> RoleStatusBadgeSpec(
            text = "Offline · Mode lokal",
            dotColor = Color(0xFFD97706),
            textColor = Color(0xFF9A6A00),
        )
        offlineStatus.backendStatus == BackendStatus.UNREACHABLE -> RoleStatusBadgeSpec(
            text = "Server Terputus",
            dotColor = Color(0xFFB3123F),
            textColor = Color(0xFFB3123F),
        )
        offlineStatus.failedSyncCount > 0 || offlineStatus.connectionStatus == OfflineConnectionStatus.SYNC_FAILED ->
            RoleStatusBadgeSpec(
                text = if (offlineStatus.failedSyncCount > 0) {
                    "Sync Gagal (${offlineStatus.failedSyncCount})"
                } else {
                    "Sync Gagal"
                },
                dotColor = Color(0xFFB3123F),
                textColor = Color(0xFFB3123F),
            )
        offlineStatus.totalSyncBadgeCount > 0 -> RoleStatusBadgeSpec(
            text = "Antrean Sync (${offlineStatus.totalSyncBadgeCount})",
            dotColor = Color(0xFFD97706),
            textColor = Color(0xFF9A6A00),
        )
        else -> RoleStatusBadgeSpec(
            text = onlineLabel,
            dotColor = Color(0xFF10B981),
            textColor = Color(0xFF047857),
        )
    }
}

/**
 * Avatar ringkas untuk baris atas Dashboard (Admin & Owner).
 * Memiliki target sentuh minimal 48dp, lingkaran visual 36dp berlatar tonal,
 * menampilkan inisial pengguna, dan membuka sheet Akun saat diketuk.
 */
@Composable
fun BackofficeAvatarButton(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "backoffice-avatar-btn"
) {
    val initial = name.trim().take(1).uppercase().ifEmpty { "U" }
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = TbGreenLight,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = initial,
                    color = TbGreenDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// PREVIEWS
// ═════════════════════════════════════════════════════════════════════════════

@Preview(name = "BackofficeAvatarButton", showBackground = true)
@Composable
private fun BackofficeAvatarButtonPreview() {
    TbterminalappTheme {
        BackofficeAvatarButton(
            name = "Admin",
            onClick = {}
        )
    }
}

@Preview(name = "CompactBackofficeTopBar - Child Screen Form", showBackground = true)
@Composable
private fun CompactBackofficeTopBarPreview() {
    TbterminalappTheme {
        CompactBackofficeTopBar(
            title = "Tambah Produk Baru",
            onBack = {},
            actions = {
                IconButton(
                    onClick = {},
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = "Simpan",
                        tint = TbGreenDark
                    )
                }
            }
        )
    }
}

@Preview(name = "Global Status Banner - Offline", showBackground = true)
@Composable
private fun BackofficeGlobalStatusBannerOfflinePreview() {
    TbterminalappTheme {
        BackofficeGlobalStatusBanner(
            offlineStatus = OfflineStatus(
                isInternetOnline = false,
                backendStatus = BackendStatus.UNREACHABLE
            ),
            onClick = {}
        )
    }
}

@Preview(name = "Global Status Banner - Pending Queue", showBackground = true)
@Composable
private fun BackofficeGlobalStatusBannerPendingPreview() {
    TbterminalappTheme {
        BackofficeGlobalStatusBanner(
            offlineStatus = OfflineStatus(
                isInternetOnline = true,
                backendStatus = BackendStatus.CONNECTED,
                pendingSyncCount = 5
            ),
            onClick = {}
        )
    }
}
