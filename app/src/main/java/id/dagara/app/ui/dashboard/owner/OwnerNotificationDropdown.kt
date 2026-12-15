package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun OwnerNotificationDropdownOverlay(
    visible: Boolean,
    anchorBounds: IntRect?,
    notifications: List<OwnerNotificationItem>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (OwnerNotificationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val density = LocalDensity.current

    // Tanpa lapisan gelap (sesuai SPESIFIKASI.md & beranda-dagara.html)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(15f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .onPreviewKeyEvent { ev ->
                if (ev.key == Key.Escape) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .testTag("owner-notification-overlay"),
    ) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
        val screenHeightPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(1)
        val widthDp = minOf(360.dp, maxWidth - 16.dp)
        val widthPx = with(density) { widthDp.toPx() }.toInt()
        val marginPx = with(density) { 8.dp.toPx() }.toInt()
        val gapTopPx = with(density) { 6.dp.toPx() }.toInt()
        val bottomMarginDp = 24.dp

        val xPx = if (anchorBounds != null) {
            (anchorBounds.right - widthPx).coerceIn(marginPx, (screenWidthPx - widthPx - marginPx).coerceAtLeast(marginPx))
        } else {
            (screenWidthPx - widthPx - marginPx).coerceAtLeast(marginPx)
        }
        val yPx = if (anchorBounds != null) {
            anchorBounds.bottom + gapTopPx
        } else {
            with(density) { 88.dp.toPx() }.toInt()
        }
        val availableHeightDp = with(density) {
            (screenHeightPx - yPx).coerceAtLeast(200).toDp()
        } - bottomMarginDp

        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.garis),
            shadowElevation = 10.dp,
            modifier = Modifier
                .offset { IntOffset(xPx, yPx) }
                .width(widthDp)
                .heightIn(max = availableHeightDp.coerceAtLeast(180.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("owner-notification-dropdown"),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Notifikasi",
                        style = berandaTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                    )
                    Text(
                        text = "Tandai sudah dibaca",
                        style = berandaTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.hijau,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button, onClick = onMarkAllRead)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("owner-notif-mark-all-read"),
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.garis)

                if (notifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Semua aman. Belum ada notifikasi baru.",
                            style = berandaTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.teksKedua,
                            ),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                    ) {
                        notifications.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            }
                            OwnerNotificationRow(
                                item = item,
                                colors = colors,
                                onClick = { onNotificationClick(item) },
                            )
                        }
                    }
                }
                // "Lihat semua notifikasi" disembunyikan karena halaman belum tersedia.
            }
        }
    }
}

@Composable
private fun OwnerNotificationRow(
    item: OwnerNotificationItem,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val severityColor = when (item.severity) {
        OwnerNotificationSeverity.URGENT -> colors.merah
        OwnerNotificationSeverity.OVERDUE -> colors.kuning
        OwnerNotificationSeverity.INFO -> colors.titikHijauSesi
        OwnerNotificationSeverity.SETTINGS -> colors.teksKedua
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .testTag("owner-notif-item-${item.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .alpha(if (item.isRead) 0f else 1f)
                .clip(CircleShape)
                .background(colors.titikLonceng)
                .testTag("owner-notif-dot-${item.id}"),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.SemiBold,
                    color = colors.teks,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.severity.label,
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = severityColor,
                    ),
                )
                Text(
                    text = " · ${item.subtitle}",
                    style = berandaTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = colors.teksKedua,
                    ),
                )
            }
        }
    }
}
