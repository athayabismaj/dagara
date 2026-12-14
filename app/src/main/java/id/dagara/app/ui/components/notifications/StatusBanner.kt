package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.DataSourceStatus
import id.dagara.app.data.sync.OfflineConnectionStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.NotificationTheme

/**
 * Resolves at most 2 status banners sorted from most severe to least severe.
 * Login/auth screens only show disconnected internet/server banners.
 */
fun resolveStatusBanners(
    offlineStatus: OfflineStatus,
    isLoginScreen: Boolean = false,
): List<StatusBannerItem> {
    val items = buildList {
        val hasFailedSync = !isLoginScreen && (
            offlineStatus.failedSyncCount > 0 ||
                offlineStatus.connectionStatus == OfflineConnectionStatus.SYNC_FAILED
            )
        if (hasFailedSync) {
            val failedCount = offlineStatus.failedSyncCount.coerceAtLeast(1)
            add(
                StatusBannerItem(
                    id = "sync_failed",
                    kind = StatusBannerKind.SYNC_FAILED,
                    tone = NotificationTone.ERROR,
                    message = "$failedCount transaksi gagal sinkron.",
                    priority = 0,
                )
            )
        }

        if (!offlineStatus.isInternetOnline) {
            add(
                StatusBannerItem(
                    id = "offline_internet",
                    kind = StatusBannerKind.OFFLINE_INTERNET,
                    tone = NotificationTone.WARNING,
                    message = "Tidak ada koneksi internet. Data tersimpan di perangkat.",
                    priority = 1,
                )
            )
        } else if (offlineStatus.backendStatus == BackendStatus.UNREACHABLE) {
            add(
                StatusBannerItem(
                    id = "server_disconnected",
                    kind = StatusBannerKind.SERVER_DISCONNECTED,
                    tone = NotificationTone.WARNING,
                    message = "Server terputus. Data tersimpan di perangkat.",
                    priority = 1,
                )
            )
        }

        if (!isLoginScreen && offlineStatus.dataSourceStatus == DataSourceStatus.LOCAL_ONLY) {
            add(
                StatusBannerItem(
                    id = "local_cash_mode",
                    kind = StatusBannerKind.LOCAL_CASH_MODE,
                    tone = NotificationTone.WARNING,
                    message = "Mode kas lokal aktif",
                    priority = 2,
                )
            )
        }

        val totalPending = offlineStatus.totalSyncBadgeCount.coerceAtLeast(offlineStatus.pendingSyncCount)
        if (!isLoginScreen &&
            offlineStatus.isInternetOnline &&
            offlineStatus.backendStatus != BackendStatus.UNREACHABLE &&
            totalPending > 0
        ) {
            add(
                StatusBannerItem(
                    id = "sync_pending",
                    kind = StatusBannerKind.SYNC_PENDING,
                    tone = NotificationTone.WARNING,
                    message = "$totalPending data menunggu sinkronisasi.",
                    priority = 3,
                )
            )
        }

        if (!isLoginScreen && offlineStatus.otherUsersPendingSyncCount > 0) {
            add(
                StatusBannerItem(
                    id = "other_users_pending",
                    kind = StatusBannerKind.OTHER_USERS_PENDING,
                    tone = NotificationTone.WARNING,
                    message = "${offlineStatus.otherUsersPendingSyncCount} data kasir lain menunggu login akun terkait.",
                    priority = 4,
                )
            )
        }
    }

    return items
        .sortedBy { it.priority }
        .take(2)
}

@Composable
fun StatusBanner(
    item: StatusBannerItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NotificationTheme.colors
    val iconTint = when (item.tone) {
        NotificationTone.ERROR -> colors.error
        NotificationTone.WARNING -> colors.warning
        NotificationTone.SUCCESS -> colors.success
        NotificationTone.INFO -> colors.textSecondary
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                liveRegion = if (item.tone == NotificationTone.ERROR) {
                    LiveRegionMode.Assertive
                } else {
                    LiveRegionMode.Polite
                }
            }
            .testTag("status-banner-${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (item.kind) {
                StatusBannerKind.SYNC_FAILED,
                StatusBannerKind.SYNC_PENDING,
                StatusBannerKind.OTHER_USERS_PENDING -> {
                    NotificationRefreshCwIcon(
                        tint = iconTint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                StatusBannerKind.OFFLINE_INTERNET,
                StatusBannerKind.SERVER_DISCONNECTED,
                StatusBannerKind.LOCAL_CASH_MODE -> {
                    NotificationCloudOffIcon(
                        tint = iconTint,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Text(
                text = sanitizeNotificationCopy(item.message),
                fontFamily = KawanSans,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            NotificationChevronRightIcon(
                tint = colors.iconMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}

@Composable
fun StatusBannerHost(
    offlineStatus: OfflineStatus,
    onBannerClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoginScreen: Boolean = false,
    applyStatusBarsPadding: Boolean = false,
) {
    val colors = NotificationTheme.colors
    val banners = remember(offlineStatus, isLoginScreen) {
        resolveStatusBanners(offlineStatus = offlineStatus, isLoginScreen = isLoginScreen)
    }

    if (banners.isEmpty()) return

    val statusPaddingModifier = if (applyStatusBarsPadding) {
        Modifier.statusBarsPadding()
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .then(statusPaddingModifier)
            .testTag("backoffice-global-status-banner"),
    ) {
        banners.forEach { item ->
            StatusBanner(
                item = item,
                onClick = onBannerClick,
            )
        }
    }
}
