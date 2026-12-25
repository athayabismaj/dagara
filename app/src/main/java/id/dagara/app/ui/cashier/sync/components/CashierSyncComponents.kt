package id.dagara.app.ui.cashier.sync.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.CashierClockWarning
import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.sync.v1.SyncDeadEnd
import id.dagara.app.ui.cashier.sync.rawSyncPayload
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.cashier.sync.CashierSyncUiState
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeaderGlass
import id.dagara.app.ui.theme.OwnerHeaderGlassBorder
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerPositiveGreen
import id.dagara.app.ui.theme.SurfaceWhite
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CashierClockWarningBanner(
    warning: CashierClockWarning,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cashier-sync-clock-warning"),
        shape = RoundedCornerShape(14.dp),
        color = OwnerAmberBg,
        border = BorderStroke(1.dp, LocalDagaraColors.current.kuning.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = OwnerAmberInk,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp),
            )
            Text(
                text = warning.message,
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerAmberInk,
                ),
            )
        }
    }
}

@Composable
internal fun CashierSyncStatusCard(
    uiState: CashierSyncUiState,
    onSyncNowClick: () -> Unit,
    onRefreshServerStatus: () -> Unit,
    onDismissFeedback: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = OwnerHeroGreen,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
        ) {
            DotsPattern(
                dotRadius = 1.5.dp,
                step = 20.dp,
                maskAtBottomRight = true,
                modifier = Modifier.matchParentSize()
            )
            RingsPattern(
                radii = listOf(56.dp, 98.dp, 140.dp),
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(OwnerHeaderGlass)
                                .border(1.dp, OwnerHeaderGlassBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            OwnerVectorIcon(
                                imageVector = if (uiState.isServerOnline) OwnerIcons.CheckCircle else OwnerIcons.AlertCircle,
                                tint = OnBrand,
                                size = 20.dp,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Status Server",
                                    style = ownerTextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnBrand,
                                    ),
                                )
                                ServerStatusBadge(isOnline = uiState.isServerOnline)
                            }
                            Text(
                                text = formatLastSyncText(
                                    timestampMillis = uiState.lastSuccessfulSyncAtMillis,
                                    blockedCount = uiState.blockedCount,
                                ),
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = OwnerOnGreenMuted,
                                ),
                            )
                            uiState.debugClockInfo?.takeIf(String::isNotBlank)?.let { debugInfo ->
                                Text(
                                    text = debugInfo,
                                    style = ownerTextStyle(
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = OwnerOnGreenMuted,
                                    ),
                                    modifier = Modifier.testTag("cashier-sync-debug-clock-info"),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onRefreshServerStatus,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(OwnerHeaderGlass)
                            .testTag("cashier-sync-refresh-health"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Cek status server",
                            tint = OnBrand,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (!uiState.isServerOnline) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OwnerHeaderGlass,
                        border = BorderStroke(1.dp, OwnerHeaderGlassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (!uiState.isInternetOnline) {
                                "Perangkat tidak terhubung internet. Data tetap aman tersimpan di perangkat."
                            } else {
                                "Server belum terjangkau saat ini. Data akan dikirim otomatis begitu server kembali online."
                            },
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Normal,
                                color = OnBrand,
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }

                Button(
                    onClick = onSyncNowClick,
                    enabled = !uiState.isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceWhite,
                        contentColor = OwnerGreenInk,
                        disabledContainerColor = OwnerHeaderGlass,
                        disabledContentColor = OwnerOnGreenMuted,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cashier-sync-now-button"),
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = OnBrand,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Sedang sinkron…",
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                            ),
                        )
                    } else {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.SyncArrows,
                            tint = OwnerGreenInk,
                            size = 18.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Sinkronkan sekarang",
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OwnerGreenInk,
                            ),
                        )
                    }
                }

                val feedback = uiState.feedbackMessage
                if (!feedback.isNullOrBlank()) {
                    val feedbackBg = when {
                        uiState.isFeedbackError -> LocalDagaraColors.current.latarMerah
                        uiState.isSyncing -> BrandTint
                        else -> SurfaceWhite
                    }
                    val feedbackFg = when {
                        uiState.isFeedbackError -> FieldErrorColor
                        else -> OwnerGreenInk
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = feedbackBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cashier-sync-feedback"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = feedback,
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = feedbackFg,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            if (!uiState.isSyncing) {
                                IconButton(
                                    onClick = onDismissFeedback,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Tutup pesan",
                                        tint = feedbackFg,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.otherUsersPendingSyncCount > 0) {
                    Text(
                        text = "${uiState.otherUsersPendingSyncCount} data milik kasir lain di perangkat ini menunggu login akun terkait.",
                        style = ownerTextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = OwnerOnGreenMuted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerStatusBadge(isOnline: Boolean) {
    val bg = OwnerHeaderGlass
    val dot = if (isOnline) OwnerPositiveGreen else LocalDagaraColors.current.kuning
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, OwnerHeaderGlassBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Text(
                text = if (isOnline) "Online" else "Offline",
                style = ownerTextStyle(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                ),
            )
        }
    }
}

@Composable
internal fun CashierSyncSummarySection(
    pendingCount: Int,
    sendingCount: Int,
    failedCount: Int,
    needsCheckCount: Int,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val cards = listOf(
        SummaryMetric("Menunggu", pendingCount, OwnerAmberInk),
        SummaryMetric("Sedang dikirim", sendingCount, Brand),
        SummaryMetric("Gagal", failedCount, FieldErrorColor),
        SummaryMetric("Perlu dicek", needsCheckCount, OwnerAmberInk),
    )

    if (compact) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cards.chunked(2).forEach { rowCards ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowCards.forEach { metric ->
                        SummaryMetricCard(metric = metric, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            cards.forEach { metric ->
                SummaryMetricCard(metric = metric, modifier = Modifier.weight(1f))
            }
        }
    }
}

private data class SummaryMetric(
    val label: String,
    val count: Int,
    val accentColor: Color,
)

@Composable
private fun SummaryMetricCard(
    metric: SummaryMetric,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(metric.accentColor),
                )
                Text(
                    text = metric.label,
                    style = ownerTextStyle(
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = metric.count.toString(),
                style = ownerTextStyle(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    tabularNumbers = true,
                ),
            )
        }
    }
}

@Composable
internal fun CashierSyncItemRow(
    item: CashierSyncItemUi,
    modifier: Modifier = Modifier,
    onShareData: ((CashierSyncItemUi) -> Unit)? = null,
    onShareRawPayload: ((CashierSyncItemUi) -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ChipBg)
                    .border(1.dp, OwnerBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.kind.icon(),
                    contentDescription = null,
                    tint = OwnerGreenInk,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.summary,
                    style = ownerTextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            CashierSyncStatusBadge(status = item.status)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = listOfNotNull(
                    formatTimestamp(item.createdAtMillis),
                    item.documentNumber?.takeIf(String::isNotBlank),
                    item.errorCode?.takeIf(String::isNotBlank)?.let { "Kode $it" },
                ).joinToString(" · "),
                style = ownerTextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true,
                ),
            )
        }

        if (item.blockingCount > 0) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = OwnerAmberBg,
                modifier = Modifier.padding(start = 50.dp),
            ) {
                Text(
                    text = "Menahan ${item.blockingCount} data lain",
                    style = ownerTextStyle(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerAmberInk,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        if (!item.blockedByLabel.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ChipBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 50.dp),
            ) {
                Text(
                    text = "Tertahan oleh: ${item.blockedByLabel}",
                    style = ownerTextStyle(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (item.isConflict || item.isDeadEnd || !item.failureReason.isNullOrBlank()) {
            val isAttention = item.status == CashierSyncItemStatus.FAILED ||
                item.status == CashierSyncItemStatus.NEEDS_CHECK
            val boxBg = when (item.status) {
                CashierSyncItemStatus.FAILED -> LocalDagaraColors.current.latarMerah
                CashierSyncItemStatus.NEEDS_CHECK -> OwnerAmberBg
                else -> ChipBg
            }
            val textColor = when (item.status) {
                CashierSyncItemStatus.FAILED -> FieldErrorColor
                CashierSyncItemStatus.NEEDS_CHECK -> OwnerAmberInk
                else -> Muted
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = boxBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 50.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.AlertCircle,
                        tint = if (isAttention) textColor else Muted,
                        size = 15.dp,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (item.isConflict) {
                            Text(
                                text = "Perlu dicek. Hubungi pemilik.",
                                style = ownerTextStyle(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                ),
                            )
                        }
                        if (item.isDeadEnd) {
                            Text(
                                text = SyncDeadEnd.TITLE,
                                style = ownerTextStyle(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                ),
                            )
                        }
                        if (item.isDeadEnd || !item.failureReason.isNullOrBlank()) {
                            Text(
                                text = if (item.isDeadEnd) SyncDeadEnd.CASHIER_ADVICE else item.failureReason.orEmpty(),
                                style = ownerTextStyle(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = textColor,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (onShareData != null && item.isShareable()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { onShareData(item) }) {
                    Text("Bagikan ringkasan", color = OwnerGreenInk)
                }
                if (onShareRawPayload != null && rawSyncPayload(item) != null) {
                    TextButton(onClick = { onShareRawPayload(item) }) {
                        Text("Data mentah (pengembang)", color = Muted)
                    }
                }
            }
        }
    }
}

private fun CashierSyncItemUi.isShareable(): Boolean = queueId != null &&
    (isDeadEnd || status == CashierSyncItemStatus.FAILED || status == CashierSyncItemStatus.WAITING_OWNER ||
        status == CashierSyncItemStatus.NEEDS_CHECK)

@Composable
private fun CashierSyncStatusBadge(status: CashierSyncItemStatus) {
    val (label, bg, fg) = when (status) {
        CashierSyncItemStatus.PENDING -> Triple("Menunggu", OwnerAmberBg, OwnerAmberInk)
        CashierSyncItemStatus.SENDING -> Triple("Sedang dikirim", BrandTint, OwnerGreenInk)
        CashierSyncItemStatus.FAILED -> Triple("Gagal", LocalDagaraColors.current.latarMerah, FieldErrorColor)
        CashierSyncItemStatus.NEEDS_CHECK -> Triple("Perlu dicek", OwnerAmberBg, OwnerAmberInk)
        CashierSyncItemStatus.WAITING_OWNER -> Triple("Menunggu pemilik", OwnerAmberBg, OwnerAmberInk)
        CashierSyncItemStatus.NOT_RECORDED -> Triple("Tidak dicatat", ChipBg, Muted)
        CashierSyncItemStatus.SYNCED -> Triple("Tersinkron", BrandTint, OwnerGreenInk)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = ownerTextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun CashierSyncEmptyCard(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(BrandTint),
                contentAlignment = Alignment.Center,
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.CheckPlain,
                    tint = OwnerGreenInk,
                    size = 24.dp,
                )
            }
            Text(
                text = "Semua data sudah tersinkron",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                ),
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Transaksi offline, buka/tutup shift, dan mutasi kas yang menunggu pengiriman akan muncul di sini.",
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp),
            )
        }
    }
}

private fun CashierSyncItemKind.icon(): ImageVector = when (this) {
    CashierSyncItemKind.TRANSACTION,
    CashierSyncItemKind.ONLINE_CHECKOUT -> OwnerIcons.Cart
    CashierSyncItemKind.OPEN_CASH_SESSION,
    CashierSyncItemKind.CLOSE_CASH_SESSION -> Icons.Outlined.LockOpen
    CashierSyncItemKind.CASH_EXPENSE,
    CashierSyncItemKind.CASH_IN -> OwnerIcons.Banknote
    CashierSyncItemKind.PAY_DEBT,
    CashierSyncItemKind.RECEIVABLE_PAYMENT,
    CashierSyncItemKind.SUPPLIER_PAYMENT -> OwnerIcons.Wallet
    CashierSyncItemKind.VOID_TRANSACTION,
    CashierSyncItemKind.REFUND_TRANSACTION,
    CashierSyncItemKind.CUSTOMER,
    CashierSyncItemKind.PURCHASE -> OwnerIcons.Receipt
    CashierSyncItemKind.STOCK_ADJUSTMENT -> OwnerIcons.Box
    CashierSyncItemKind.OTHER_SUBMISSION -> OwnerIcons.SyncArrows
}

private fun formatLastSyncText(
    timestampMillis: Long?,
    blockedCount: Int = 0,
): String {
    val base = if (timestampMillis == null || timestampMillis <= 0L) {
        "Belum pernah sinkron"
    } else {
        "Sinkron terakhir: ${formatTimestamp(timestampMillis)}"
    }
    return if (blockedCount > 0) {
        "$base · $blockedCount data tertahan"
    } else {
        base
    }
}

private fun formatTimestamp(timestampMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))
    return Instant.ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
