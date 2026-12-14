package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.DataSourceStatus
import id.dagara.app.data.sync.OfflineConnectionStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.NotificationTheme

private data class MicroIndicatorSpec(
    val label: String,
    val isFailed: Boolean,
)

@Composable
fun OfflineMicroIndicator(
    offlineStatus: OfflineStatus = LocalOfflineStatus.current,
    isLocalModeFallback: Boolean = false,
    onClick: (() -> Unit)? = LocalStatusDetailNavigator.current,
    iconOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val spec = when {
        offlineStatus.failedSyncCount > 0 ||
            offlineStatus.connectionStatus == OfflineConnectionStatus.SYNC_FAILED ->
            MicroIndicatorSpec(label = "Sync gagal", isFailed = true)
        !offlineStatus.isInternetOnline ->
            MicroIndicatorSpec(label = "Offline", isFailed = false)
        offlineStatus.backendStatus == BackendStatus.UNREACHABLE ->
            MicroIndicatorSpec(label = "Terputus", isFailed = false)
        offlineStatus.dataSourceStatus == DataSourceStatus.LOCAL_ONLY || isLocalModeFallback ->
            MicroIndicatorSpec(label = "Lokal", isFailed = false)
        else -> return
    }

    val colors = NotificationTheme.colors
    val iconTint = if (spec.isFailed) colors.error else colors.warning
    val clickModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    if (iconOnly) {
        Box(
            modifier = modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.surface.copy(alpha = 0.88f))
                .border(width = 1.dp, color = colors.border, shape = CircleShape)
                .then(clickModifier)
                .semantics { contentDescription = spec.label }
                .testTag("offline-micro-indicator"),
            contentAlignment = Alignment.Center,
        ) {
            if (spec.isFailed) {
                NotificationRefreshCwIcon(
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                NotificationCloudOffIcon(
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        return
    }

    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .heightIn(min = 26.dp)
            .clip(shape)
            .background(colors.surface.copy(alpha = 0.92f))
            .border(width = 1.dp, color = colors.border, shape = shape)
            .then(clickModifier)
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .testTag("offline-micro-indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (spec.isFailed) {
            NotificationRefreshCwIcon(
                tint = iconTint,
                modifier = Modifier.size(13.dp),
            )
        } else {
            NotificationCloudOffIcon(
                tint = iconTint,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = spec.label,
            fontFamily = KawanSans,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.text,
            maxLines = 1,
        )
    }
}

fun resolveHeaderStatusDotColor(
    offlineStatus: OfflineStatus,
    synced: Boolean,
    onlineColor: Color,
    warningColor: Color,
    errorColor: Color,
): Color = when {
    offlineStatus.failedSyncCount > 0 ||
        offlineStatus.connectionStatus == OfflineConnectionStatus.SYNC_FAILED -> errorColor
    !offlineStatus.isInternetOnline ||
        offlineStatus.backendStatus == BackendStatus.UNREACHABLE ||
        offlineStatus.dataSourceStatus == DataSourceStatus.LOCAL_ONLY ||
        !synced -> warningColor
    else -> onlineColor
}
